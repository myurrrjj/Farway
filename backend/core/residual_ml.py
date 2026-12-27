from __future__ import annotations
from typing import Dict, Any, List, Tuple
import numpy as np
import pandas as pd
import lightgbm as lgb
from sklearn.metrics import mean_absolute_error, root_mean_squared_error

from .physics import SegmentInput, VehicleSpec, VEHICLE_PRESETS, compute_segment_physics

FEATURE_COLS = [
    "speed_mps",
    "speed_sq",
    "grade_ratio",
    "headwind_mps",
    "ambient_temp_c",
    "elevation_m",
    "temp_deviation_c",
    "battery_kwh",
    "mass_kg",
    "physics_wh_km",
]

def _generate_macro_ved_routes(n_routes: int = 40, segs_per_route: int = 60, seed: int = 42) -> pd.DataFrame:
    rng = np.random.default_rng(seed)
    rows: List[Dict[str, Any]] = []
    vehicle_list = list(VEHICLE_PRESETS.values())

    for route_id in range(n_routes):
        vehicle = vehicle_list[route_id % len(vehicle_list)]
        base_temp = float(rng.uniform(4.0, 44.0))
        base_wind = float(rng.uniform(-4.0, 6.0))
        base_speed = float(rng.uniform(15.0, 31.0))
        elev = float(rng.uniform(150.0, 600.0))

        for s in range(segs_per_route):
            grade = float(np.clip(rng.normal(0.0, 0.024) + 0.018 * np.sin(s / 10.0), -0.15, 0.15))
            speed = float(np.clip(base_speed + rng.normal(0.0, 2.2) - 20.0 * max(0.0, grade), 8.0, 33.0))
            temp = float(base_temp + rng.normal(0.0, 1.0))
            wind = float(base_wind + rng.normal(0.0, 0.8))
            elev = max(50.0, elev + grade * 2000.0)

            seg = SegmentInput(s, 2000.0, speed, grade, wind, temp, elev, 28.0, 77.0)
            phys = compute_segment_physics(seg, vehicle)

            temp_dev = abs(temp - 22.0)
            thermal_loss = 0.048 * (temp_dev ** 1.6) + (11.0 if temp < 10.0 else 0.0)
            aero_turb = 0.016 * (speed ** 2) * max(0.0, abs(wind) - 1.2)
            steep_regen_loss = 380.0 * max(0.0, -grade - 0.025)
            noise = float(rng.normal(0.0, 3.6))

            residual = thermal_loss + aero_turb + steep_regen_loss + noise
            rows.append(
                {
                    "route_id": route_id,
                    "speed_mps": speed,
                    "speed_sq": speed * speed,
                    "grade_ratio": grade,
                    "headwind_mps": wind,
                    "ambient_temp_c": temp,
                    "elevation_m": elev,
                    "temp_deviation_c": temp_dev,
                    "battery_kwh": vehicle.battery_kwh,
                    "mass_kg": vehicle.mass_kg,
                    "physics_wh_km": phys.wh_per_km,
                    "residual_wh_km": residual,
                    "real_wh_km": phys.wh_per_km + residual,
                }
            )
    return pd.DataFrame(rows)

class HybridResidualEnergyModel:
    def __init__(self) -> None:
        self.residual_model: lgb.LGBMRegressor | None = None
        self.direct_model: lgb.LGBMRegressor | None = None
        self.ablation_report: Dict[str, Any] = {}
        self._fit_default()

    def _fit_default(self) -> None:
        df = _generate_macro_ved_routes(n_routes=40, segs_per_route=60, seed=42)
        train_df = df[df["route_id"] < 32].copy()
        val_df = df[df["route_id"] >= 32].copy()

        pred_linear = np.full(len(val_df), float(train_df["real_wh_km"].mean()))
        pred_physics = val_df["physics_wh_km"].to_numpy()

        direct_cols = [c for c in FEATURE_COLS if c != "physics_wh_km"]
        self.direct_model = lgb.LGBMRegressor(n_estimators=120, learning_rate=0.06, num_leaves=31, random_state=42, verbose=-1)
        self.direct_model.fit(train_df[direct_cols], train_df["real_wh_km"])
        pred_direct = self.direct_model.predict(val_df[direct_cols])

        self.residual_model = lgb.LGBMRegressor(n_estimators=120, learning_rate=0.06, num_leaves=31, random_state=42, verbose=-1)
        self.residual_model.fit(train_df[FEATURE_COLS], train_df["residual_wh_km"])
        pred_hybrid = pred_physics + self.residual_model.predict(val_df[FEATURE_COLS])

        y_true = val_df["real_wh_km"].to_numpy()

        def _metrics(y_hat: np.ndarray) -> Dict[str, float]:
            mae = float(mean_absolute_error(y_true, y_hat))
            rmse = float(root_mean_squared_error(y_true, y_hat))
            tmp = val_df[["route_id", "battery_kwh"]].copy()
            tmp["err_wh"] = (y_hat - y_true) * 2.0
            soc_err = tmp.groupby("route_id").apply(
                lambda g: abs(g["err_wh"].sum()) / (g["battery_kwh"].iloc[0] * 1000.0) * 100.0,
                include_groups=False,
            )
            return {
                "mae_wh_km": round(mae, 2),
                "rmse_wh_km": round(rmse, 2),
                "route_soc_mae_pct": round(float(soc_err.mean()), 2),
            }

        m_lin, m_phys, m_dir, m_hyb = _metrics(pred_linear), _metrics(pred_physics), _metrics(pred_direct), _metrics(pred_hybrid)
        soc_red = round((1.0 - m_hyb["route_soc_mae_pct"] / max(1e-6, m_lin["route_soc_mae_pct"])) * 100.0, 1)

        self.ablation_report = {
            "dataset_note": "40 multi-route 2 km macro-segment trajectories (32 train / 8 held-out routes, pre-trip observable features only)",
            "models": {
                "linear_baseline": m_lin,
                "physics_only": m_phys,
                "direct_lightgbm": m_dir,
                "hybrid_physics_lightgbm": m_hyb,
            },
            "targets_check": {
                "segment_mae_below_15_wh_km": m_hyb["mae_wh_km"] < 15.0,
                "soc_mae_reduction_vs_linear_pct": soc_red,
                "soc_mae_reduction_above_30_pct": soc_red >= 30.0,
            },
        }

    def predict_segments(
        self,
        segments: List[SegmentInput],
        vehicle: VehicleSpec,
        efficiency_multiplier: float = 1.0,
        extra_mass_kg: float = 0.0,
    ) -> Tuple[List[Dict[str, Any]], float, float]:
        if not segments:
            return [], 0.0, 0.0
        phys_results = [compute_segment_physics(s, vehicle, extra_mass_kg=extra_mass_kg) for s in segments]
        rows = [
            {
                "speed_mps": s.speed_mps,
                "speed_sq": s.speed_mps * s.speed_mps,
                "grade_ratio": p.clipped_grade,
                "headwind_mps": s.headwind_mps,
                "ambient_temp_c": s.ambient_temp_c,
                "elevation_m": s.elevation_m,
                "temp_deviation_c": abs(s.ambient_temp_c - 22.0),
                "battery_kwh": vehicle.battery_kwh,
                "mass_kg": vehicle.mass_kg + max(0.0, extra_mass_kg),
                "physics_wh_km": p.wh_per_km,
            }
            for s, p in zip(segments, phys_results)
        ]
        X = pd.DataFrame(rows, columns=FEATURE_COLS)
        residuals = self.residual_model.predict(X) if self.residual_model is not None else np.zeros(len(rows))

        out: List[Dict[str, Any]] = []
        tot_phys_wh = 0.0
        tot_hybrid_wh = 0.0
        for s, p, r_wh_km in zip(segments, phys_results, residuals):
            dist_km = s.distance_m / 1000.0
            final_wh = (p.e_physics_wh + float(r_wh_km) * dist_km) * efficiency_multiplier
            tot_phys_wh += p.e_physics_wh
            tot_hybrid_wh += final_wh
            out.append(
                {
                    "index": s.index,
                    "distance_m": round(s.distance_m, 1),
                    "elevation_m": round(s.elevation_m, 1),
                    "grade_pct": round(p.clipped_grade * 100.0, 2),
                    "physics_wh": round(p.e_physics_wh, 2),
                    "final_wh": round(final_wh, 2),
                    "wh_per_km": round(final_wh / max(1e-6, dist_km), 1),
                }
            )
        return out, tot_phys_wh / 1000.0, tot_hybrid_wh / 1000.0
