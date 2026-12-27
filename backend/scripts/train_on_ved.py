from __future__ import annotations
import argparse
from pathlib import Path
import glob

import lightgbm as lgb
import numpy as np
import pandas as pd
from sklearn.metrics import mean_absolute_error, root_mean_squared_error
from sklearn.model_selection import GroupKFold

from backend.core.data_adapters import aggregate_ved_to_macro_segments
from backend.core.physics import SegmentInput, VEHICLE_PRESETS, compute_segment_physics

def load_ved_folder(ved_dir: Path) -> pd.DataFrame:
    files = sorted(glob.glob(str(ved_dir / "*.csv")))
    if not files:
        raise FileNotFoundError(f"No .csv files found in {ved_dir}")
    frames = []
    for f in files:
        df = pd.read_csv(f)

        col_map = {
            "Trip": "trip_id",
            "Timestamp(ms)": "timestamp_ms",
            "Vehicle Speed[km/h]": "speed_kmh",
            "Elevation[m]": "elevation_m",
            "HV Battery Voltage[V]": "hv_voltage_v",
            "HV Battery Current[A]": "hv_current_a",
            "OAT[DegC]": "ambient_temp_c",
        }
        df = df.rename(columns={k: v for k, v in col_map.items() if k in df.columns})
        if "timestamp_ms" in df.columns and "timestamp_s" not in df.columns:
            df["timestamp_s"] = df["timestamp_ms"] / 1000.0
        needed = ["trip_id", "timestamp_s", "speed_kmh", "elevation_m", "hv_voltage_v", "hv_current_a", "ambient_temp_c"]
        if all(c in df.columns for c in needed):
            frames.append(df[needed].dropna())
    if not frames:
        raise ValueError("No valid EV telemetry CSV files with HV Battery columns were found.")
    return pd.concat(frames, ignore_index=True)

def run_training(ved_dir: Path, out_model: Path, vehicle_id: str = "nexon_ev_lr") -> None:
    raw = load_ved_folder(ved_dir)
    segs = aggregate_ved_to_macro_segments(raw, segment_km=2.0)
    veh = VEHICLE_PRESETS[vehicle_id]

    rows = []
    for s in segs:
        phys = compute_segment_physics(
            SegmentInput(
                index=s.segment_idx,
                distance_m=s.distance_km * 1000.0,
                speed_mps=max(2.0, s.mean_speed_kmh / 3.6),
                grade_ratio=s.mean_grade_pct / 100.0,
                headwind_mps=0.0,
                ambient_temp_c=s.ambient_temp_c,
                elevation_m=250.0,
                lat=0.0,
                lng=0.0,
            ),
            veh,
        )
        rows.append({
            "trip_id": s.trip_id,
            "speed_kmh": s.mean_speed_kmh,
            "grade_pct": s.mean_grade_pct,
            "ambient_temp_c": s.ambient_temp_c,
            "physics_wh_km": phys.wh_per_km,
            "measured_wh_km": s.measured_wh_per_km,
            "residual_wh_km": s.measured_wh_per_km - phys.wh_per_km,
        })

    ds = pd.DataFrame(rows)
    features = ["speed_kmh", "grade_pct", "ambient_temp_c", "physics_wh_km"]
    X = ds[features]
    y_meas = ds["measured_wh_km"].to_numpy()
    y_phys = ds["physics_wh_km"].to_numpy()
    y_res = ds["residual_wh_km"].to_numpy()
    groups = ds["trip_id"].to_numpy()

    gkf = GroupKFold(n_splits=min(5, ds["trip_id"].nunique()))
    oof_direct = np.zeros_like(y_meas)
    oof_hybrid = np.zeros_like(y_meas)

    for tr_idx, va_idx in gkf.split(X, y_meas, groups):
        m_direct = lgb.LGBMRegressor(n_estimators=120, learning_rate=0.05, num_leaves=23, random_state=42, verbosity=-1)
        m_direct.fit(X.iloc[tr_idx], y_meas[tr_idx])
        oof_direct[va_idx] = m_direct.predict(X.iloc[va_idx])

        m_res = lgb.LGBMRegressor(n_estimators=120, learning_rate=0.05, num_leaves=23, random_state=42, verbosity=-1)
        m_res.fit(X.iloc[tr_idx], y_res[tr_idx])
        oof_hybrid[va_idx] = y_phys[va_idx] + m_res.predict(X.iloc[va_idx])

    final_model = lgb.LGBMRegressor(n_estimators=120, learning_rate=0.05, num_leaves=23, random_state=42, verbosity=-1)
    final_model.fit(X, y_res)
    out_model.parent.mkdir(parents=True, exist_ok=True)
    final_model.booster_.save_model(str(out_model))

    print("\n### Raw VED 5-Fold Route-Grouped CV Results (Thesis Appendix C)")
    print("| Model | MAE (Wh/km) | RMSE (Wh/km) |")
    print("|---|---:|---:|")
    print(f"| Physics-Only | {mean_absolute_error(y_meas, y_phys):.2f} | {root_mean_squared_error(y_meas, y_phys):.2f} |")
    print(f"| Direct LightGBM | {mean_absolute_error(y_meas, oof_direct):.2f} | {root_mean_squared_error(y_meas, oof_direct):.2f} |")
    print(f"| **Hybrid Physics + LightGBM Residual** | **{mean_absolute_error(y_meas, oof_hybrid):.2f}** | **{root_mean_squared_error(y_meas, oof_hybrid):.2f}** |")
    print(f"\nSaved trained VED residual model to: {out_model}")

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Train VoltRoute Hybrid LightGBM Residual on raw VED CSVs")
    parser.add_argument("--ved-dir", type=Path, required=True)
    parser.add_argument("--out-model", type=Path, default=Path("backend/data/ved_lgbm_residual.txt"))
    parser.add_argument("--vehicle-id", type=str, default="nexon_ev_lr")
    args = parser.parse_args()
    run_training(args.ved_dir, args.out_model, args.vehicle_id)
