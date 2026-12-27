from __future__ import annotations
import math
from dataclasses import dataclass
from typing import List, Dict, Any

@dataclass
class ErlangCResult:
    lambda_per_hr: float
    mu_per_hr: float
    ports_c: int
    utilization_rho: float
    p_wait: float
    expected_wait_min: float
    congestion_level: str

def forecast_arrival_rate_lambda(
    base_lambda_per_hr: float,
    hour_of_day: float,
    is_weekend: bool = False,
    surge_multiplier: float = 1.0,
) -> float:
    h = hour_of_day % 24.0
    morning_peak = 0.42 * math.exp(-0.5 * ((h - 10.5) / 2.4) ** 2)
    evening_peak = 0.58 * math.exp(-0.5 * ((h - 18.5) / 2.8) ** 2)
    night_trough = -0.35 * math.exp(-0.5 * ((h - 3.0) / 2.5) ** 2)
    weekend_factor = 1.22 if is_weekend else 1.0
    lam = base_lambda_per_hr * max(0.2, 0.72 + morning_peak + evening_peak + night_trough) * weekend_factor * surge_multiplier
    return round(max(0.05, lam), 3)

def erlang_c_queue(lambda_per_hr: float, mu_per_hr: float, ports_c: int) -> ErlangCResult:
    c = max(1, int(ports_c))
    mu = max(0.1, float(mu_per_hr))
    lam = max(0.0, float(lambda_per_hr))
    rho = lam / (c * mu)

    if rho >= 0.98:
        eff_rho = min(0.985, rho)
        p_wait = 0.995
        wait_hr = p_wait / (c * mu * (1.0 - eff_rho))
        wait_min = min(90.0, wait_hr * 60.0)
        return ErlangCResult(
            lambda_per_hr=round(lam, 3),
            mu_per_hr=round(mu, 3),
            ports_c=c,
            utilization_rho=round(rho, 3),
            p_wait=round(p_wait, 4),
            expected_wait_min=round(wait_min, 2),
            congestion_level="SATURATED",
        )

    a = lam / mu
    sum_terms = sum((a ** n) / math.factorial(n) for n in range(c))
    last_term = ((a ** c) / math.factorial(c)) * (c / (c - a))
    p_wait = last_term / (sum_terms + last_term)
    wait_hr = p_wait / (c * mu - lam)
    wait_min = wait_hr * 60.0

    if wait_min >= 18.0 or rho >= 0.80:
        level = "HIGH"
    elif wait_min >= 6.0 or rho >= 0.55:
        level = "MODERATE"
    else:
        level = "LOW"

    return ErlangCResult(
        lambda_per_hr=round(lam, 3),
        mu_per_hr=round(mu, 3),
        ports_c=c,
        utilization_rho=round(rho, 3),
        p_wait=round(p_wait, 4),
        expected_wait_min=round(wait_min, 2),
        congestion_level=level,
    )

def forecast_24h_profile(base_lambda_per_hr: float, mu_per_hr: float, ports_c: int, is_weekend: bool = False) -> List[Dict[str, Any]]:
    profile = []
    for hour in range(24):
        lam = forecast_arrival_rate_lambda(base_lambda_per_hr, float(hour), is_weekend=is_weekend)
        q = erlang_c_queue(lam, mu_per_hr, ports_c)
        profile.append(
            {
                "hour": hour,
                "lambda_per_hr": q.lambda_per_hr,
                "utilization_rho": q.utilization_rho,
                "p_wait": q.p_wait,
                "expected_wait_min": q.expected_wait_min,
            }
        )
    return profile
