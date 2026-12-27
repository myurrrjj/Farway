from __future__ import annotations
from typing import List, Dict
import numpy as np

def charging_power_kw(soc_frac: float, station_max_kw: float, vehicle_max_kw: float, ambient_temp_c: float = 25.0) -> float:
    s = max(0.0, min(1.0, float(soc_frac)))
    p_peak = min(station_max_kw, vehicle_max_kw)

    soc_knots = np.array([0.00, 0.10, 0.55, 0.70, 0.80, 0.90, 0.96, 1.00])
    mult_knots = np.array([0.78, 0.94, 0.92, 0.68, 0.49, 0.34, 0.21, 0.14])
    mult = float(np.interp(s, soc_knots, mult_knots))

    temp_factor = 1.0
    if ambient_temp_c < 10.0:
        temp_factor = max(0.70, 1.0 - 0.02 * (10.0 - ambient_temp_c))
    elif ambient_temp_c > 42.0:
        temp_factor = max(0.82, 1.0 - 0.025 * (ambient_temp_c - 42.0))

    return max(3.5, p_peak * mult * temp_factor)

def compute_charge_time_min(
    start_soc_pct: float,
    target_soc_pct: float,
    battery_kwh: float,
    station_max_kw: float,
    vehicle_max_kw: float,
    ambient_temp_c: float = 25.0,
    steps: int = 200,
) -> float:
    s1 = max(0.0, min(1.0, start_soc_pct / 100.0))
    s2 = max(0.0, min(1.0, target_soc_pct / 100.0))
    if s2 <= s1:
        return 0.0

    grid = np.linspace(s1, s2, steps)
    inv_p = np.array(
        [1.0 / charging_power_kw(float(s), station_max_kw, vehicle_max_kw, ambient_temp_c) for s in grid]
    )
    hours = battery_kwh * float(np.trapezoid(inv_p, grid))
    return round(hours * 60.0, 2)

def sample_charging_curve(
    battery_kwh: float,
    station_max_kw: float,
    vehicle_max_kw: float,
    ambient_temp_c: float = 25.0,
) -> List[Dict[str, float]]:
    points = []
    for soc in range(5, 101, 5):
        p = charging_power_kw(soc / 100.0, station_max_kw, vehicle_max_kw, ambient_temp_c)
        t_from_10 = compute_charge_time_min(10.0, float(soc), battery_kwh, station_max_kw, vehicle_max_kw, ambient_temp_c) if soc >= 10 else 0.0
        points.append({"soc_pct": soc, "power_kw": round(p, 1), "cum_min_from_10": t_from_10})
    return points
