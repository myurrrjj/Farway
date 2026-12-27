from __future__ import annotations
from dataclasses import dataclass
from typing import Dict, List, Optional
import math

import pandas as pd

@dataclass(frozen=True)
class VedMacroSegment:
    trip_id: str
    segment_idx: int
    distance_km: float
    mean_speed_kmh: float
    mean_grade_pct: float
    ambient_temp_c: float
    measured_wh_per_km: float

def aggregate_ved_to_macro_segments(
    df: pd.DataFrame,
    segment_km: float = 2.0,
    min_segment_km: float = 1.0,
) -> List[VedMacroSegment]:
    required = {
        "trip_id",
        "timestamp_s",
        "speed_kmh",
        "elevation_m",
        "hv_voltage_v",
        "hv_current_a",
        "ambient_temp_c",
    }
    missing = required - set(df.columns)
    if missing:
        raise ValueError(f"VED dataframe missing required columns: {sorted(missing)}")

    segments: List[VedMacroSegment] = []
    for trip_id, grp in df.groupby("trip_id", sort=True):
        g = grp.sort_values("timestamp_s").reset_index(drop=True)
        if len(g) < 2:
            continue

        dt_s = g["timestamp_s"].diff().fillna(0.0).clip(lower=0.0, upper=10.0)
        ds_km = (g["speed_kmh"] / 3600.0) * dt_s
        cum_km = ds_km.cumsum()

        power_w = g["hv_voltage_v"] * g["hv_current_a"]
        energy_wh = (power_w * dt_s) / 3600.0

        g = g.assign(ds_km=ds_km, cum_km=cum_km, energy_wh=energy_wh)
        g["bucket"] = (g["cum_km"] // segment_km).astype(int)

        for seg_idx, b in g.groupby("bucket", sort=True):
            dist = float(b["ds_km"].sum())
            if dist < min_segment_km:
                continue
            elev_delta = float(b["elevation_m"].iloc[-1] - b["elevation_m"].iloc[0])
            grade_pct = max(-15.0, min(15.0, (elev_delta / (dist * 1000.0)) * 100.0))
            mean_speed = float(b["speed_kmh"].mean())
            mean_temp = float(b["ambient_temp_c"].mean())
            wh_per_km = float(b["energy_wh"].sum()) / dist
            if not math.isfinite(wh_per_km):
                continue
            segments.append(
                VedMacroSegment(
                    trip_id=str(trip_id),
                    segment_idx=int(seg_idx),
                    distance_km=round(dist, 3),
                    mean_speed_kmh=round(mean_speed, 2),
                    mean_grade_pct=round(grade_pct, 3),
                    ambient_temp_c=round(mean_temp, 2),
                    measured_wh_per_km=round(wh_per_km, 2),
                )
            )
    return segments

def build_open_meteo_elevation_url(coords: List[tuple[float, float]]) -> str:
    lats = ",".join(f"{lat:.5f}" for lat, _ in coords)
    lons = ",".join(f"{lon:.5f}" for _, lon in coords)
    return f"https://api.open-meteo.com/v1/elevation?latitude={lats}&longitude={lons}"

def normalize_ocm_station(raw: Dict) -> Optional[Dict]:
    addr = raw.get("AddressInfo") or {}
    conns = raw.get("Connections") or []
    dc_conns = [c for c in conns if (c.get("PowerKW") or 0) >= 25]
    if not dc_conns:
        return None
    max_kw = max(float(c.get("PowerKW") or 0) for c in dc_conns)
    ports = sum(max(1, int(c.get("Quantity") or 1)) for c in dc_conns)
    status = (raw.get("StatusType") or {}).get("IsOperational", True)
    return {
        "id": f"ocm_{raw.get('ID', 'unknown')}",
        "name": addr.get("Title", "DC Fast Charger"),
        "lat": float(addr.get("Latitude", 0.0)),
        "lon": float(addr.get("Longitude", 0.0)),
        "power_kw": max_kw,
        "ports": ports,
        "uptime_score": 0.94 if (status and ports >= 2) else (0.76 if status else 0.25),
        "operational": bool(status),
    }
