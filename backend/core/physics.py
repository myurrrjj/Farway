from __future__ import annotations
import math
from dataclasses import dataclass
from typing import List, Dict, Any

G = 9.81
MAX_GRADE_RATIO = 0.15
PASSENGER_MASS_KG = 75.0

@dataclass(frozen=True)
class VehicleSpec:
    id: str
    name: str
    battery_kwh: float
    mass_kg: float
    cd: float
    frontal_area_m2: float
    c_rr: float
    drivetrain_eff: float
    regen_eff: float
    aux_power_kw_base: float
    max_charge_kw: float

VEHICLE_PRESETS: Dict[str, VehicleSpec] = {
    "tiago_ev_mr": VehicleSpec(
        id="tiago_ev_mr",
        name="Tata Tiago.ev MR (19.2 kWh)",
        battery_kwh=19.2,
        mass_kg=1180.0,
        cd=0.34,
        frontal_area_m2=2.15,
        c_rr=0.011,
        drivetrain_eff=0.87,
        regen_eff=0.6,
        aux_power_kw_base=0.9,
        max_charge_kw=19.0,
    ),
    "tiago_ev_lr": VehicleSpec(
        id="tiago_ev_lr",
        name="Tata Tiago.ev LR (24.0 kWh)",
        battery_kwh=24.0,
        mass_kg=1235.0,
        cd=0.34,
        frontal_area_m2=2.15,
        c_rr=0.011,
        drivetrain_eff=0.87,
        regen_eff=0.6,
        aux_power_kw_base=0.95,
        max_charge_kw=25.0,
    ),
    "punch_ev_mr": VehicleSpec(
        id="punch_ev_mr",
        name="Tata Punch.ev MR (25.0 kWh)",
        battery_kwh=25.0,
        mass_kg=1295.0,
        cd=0.34,
        frontal_area_m2=2.34,
        c_rr=0.011,
        drivetrain_eff=0.88,
        regen_eff=0.61,
        aux_power_kw_base=1.0,
        max_charge_kw=30.0,
    ),
    "punch_ev_lr": VehicleSpec(
        id="punch_ev_lr",
        name="Tata Punch.ev LR (35.0 kWh)",
        battery_kwh=35.0,
        mass_kg=1360.0,
        cd=0.34,
        frontal_area_m2=2.34,
        c_rr=0.011,
        drivetrain_eff=0.88,
        regen_eff=0.62,
        aux_power_kw_base=1.05,
        max_charge_kw=50.0,
    ),
    "nexon_ev_mr": VehicleSpec(
        id="nexon_ev_mr",
        name="Tata Nexon.ev MR (30.0 kWh)",
        battery_kwh=30.0,
        mass_kg=1340.0,
        cd=0.33,
        frontal_area_m2=2.38,
        c_rr=0.011,
        drivetrain_eff=0.88,
        regen_eff=0.61,
        aux_power_kw_base=1.05,
        max_charge_kw=35.0,
    ),
    "nexon_ev_lr": VehicleSpec(
        id="nexon_ev_lr",
        name="Tata Nexon.ev LR (40.5 kWh)",
        battery_kwh=40.5,
        mass_kg=1400.0,
        cd=0.33,
        frontal_area_m2=2.38,
        c_rr=0.011,
        drivetrain_eff=0.88,
        regen_eff=0.62,
        aux_power_kw_base=1.1,
        max_charge_kw=50.0,
    ),
    "nexon_ev_45": VehicleSpec(
        id="nexon_ev_45",
        name="Tata Nexon.ev 45 (45.0 kWh)",
        battery_kwh=45.0,
        mass_kg=1455.0,
        cd=0.33,
        frontal_area_m2=2.38,
        c_rr=0.0108,
        drivetrain_eff=0.89,
        regen_eff=0.63,
        aux_power_kw_base=1.1,
        max_charge_kw=60.0,
    ),
    "curvv_ev_45": VehicleSpec(
        id="curvv_ev_45",
        name="Tata Curvv.ev 45 (45.0 kWh)",
        battery_kwh=45.0,
        mass_kg=1650.0,
        cd=0.29,
        frontal_area_m2=2.44,
        c_rr=0.01,
        drivetrain_eff=0.9,
        regen_eff=0.65,
        aux_power_kw_base=1.15,
        max_charge_kw=60.0,
    ),
    "curvv_ev_55": VehicleSpec(
        id="curvv_ev_55",
        name="Tata Curvv.ev 55 (55.0 kWh)",
        battery_kwh=55.0,
        mass_kg=1725.0,
        cd=0.29,
        frontal_area_m2=2.44,
        c_rr=0.01,
        drivetrain_eff=0.9,
        regen_eff=0.66,
        aux_power_kw_base=1.2,
        max_charge_kw=70.0,
    ),
    "mg_comet_ev": VehicleSpec(
        id="mg_comet_ev",
        name="MG Comet EV (17.3 kWh)",
        battery_kwh=17.3,
        mass_kg=815.0,
        cd=0.35,
        frontal_area_m2=2.05,
        c_rr=0.0115,
        drivetrain_eff=0.87,
        regen_eff=0.58,
        aux_power_kw_base=0.8,
        max_charge_kw=7.4,
    ),
    "windsor_ev": VehicleSpec(
        id="windsor_ev",
        name="MG Windsor EV (38.0 kWh)",
        battery_kwh=38.0,
        mass_kg=1566.0,
        cd=0.31,
        frontal_area_m2=2.52,
        c_rr=0.0105,
        drivetrain_eff=0.89,
        regen_eff=0.64,
        aux_power_kw_base=1.15,
        max_charge_kw=45.0,
    ),
    "windsor_ev_pro": VehicleSpec(
        id="windsor_ev_pro",
        name="MG Windsor EV Pro (52.9 kWh)",
        battery_kwh=52.9,
        mass_kg=1659.0,
        cd=0.31,
        frontal_area_m2=2.52,
        c_rr=0.0105,
        drivetrain_eff=0.89,
        regen_eff=0.65,
        aux_power_kw_base=1.2,
        max_charge_kw=60.0,
    ),
    "mg_zs_ev": VehicleSpec(
        id="mg_zs_ev",
        name="MG ZS EV (50.3 kWh)",
        battery_kwh=50.3,
        mass_kg=1620.0,
        cd=0.32,
        frontal_area_m2=2.45,
        c_rr=0.0105,
        drivetrain_eff=0.89,
        regen_eff=0.65,
        aux_power_kw_base=1.2,
        max_charge_kw=76.0,
    ),
    "xuv400_ec": VehicleSpec(
        id="xuv400_ec",
        name="Mahindra XUV400 EC Pro (34.5 kWh)",
        battery_kwh=34.5,
        mass_kg=1550.0,
        cd=0.34,
        frontal_area_m2=2.44,
        c_rr=0.011,
        drivetrain_eff=0.88,
        regen_eff=0.62,
        aux_power_kw_base=1.15,
        max_charge_kw=50.0,
    ),
    "xuv400_el": VehicleSpec(
        id="xuv400_el",
        name="Mahindra XUV400 EL Pro (39.4 kWh)",
        battery_kwh=39.4,
        mass_kg=1600.0,
        cd=0.34,
        frontal_area_m2=2.44,
        c_rr=0.011,
        drivetrain_eff=0.88,
        regen_eff=0.62,
        aux_power_kw_base=1.15,
        max_charge_kw=50.0,
    ),
    "mahindra_be_6_59": VehicleSpec(
        id="mahindra_be_6_59",
        name="Mahindra BE 6 (59 kWh) (59.0 kWh)",
        battery_kwh=59.0,
        mass_kg=1940.0,
        cd=0.29,
        frontal_area_m2=2.56,
        c_rr=0.0096,
        drivetrain_eff=0.91,
        regen_eff=0.69,
        aux_power_kw_base=1.25,
        max_charge_kw=140.0,
    ),
    "mahindra_be_6": VehicleSpec(
        id="mahindra_be_6",
        name="Mahindra BE 6 (79 kWh) (79.0 kWh)",
        battery_kwh=79.0,
        mass_kg=2070.0,
        cd=0.29,
        frontal_area_m2=2.56,
        c_rr=0.0095,
        drivetrain_eff=0.91,
        regen_eff=0.7,
        aux_power_kw_base=1.3,
        max_charge_kw=175.0,
    ),
    "mahindra_xev_9e_59": VehicleSpec(
        id="mahindra_xev_9e_59",
        name="Mahindra XEV 9e (59 kWh) (59.0 kWh)",
        battery_kwh=59.0,
        mass_kg=2010.0,
        cd=0.29,
        frontal_area_m2=2.62,
        c_rr=0.0096,
        drivetrain_eff=0.91,
        regen_eff=0.69,
        aux_power_kw_base=1.3,
        max_charge_kw=140.0,
    ),
    "mahindra_xev_9e_79": VehicleSpec(
        id="mahindra_xev_9e_79",
        name="Mahindra XEV 9e (79 kWh) (79.0 kWh)",
        battery_kwh=79.0,
        mass_kg=2140.0,
        cd=0.29,
        frontal_area_m2=2.62,
        c_rr=0.0095,
        drivetrain_eff=0.91,
        regen_eff=0.7,
        aux_power_kw_base=1.35,
        max_charge_kw=175.0,
    ),
    "creta_ev_42": VehicleSpec(
        id="creta_ev_42",
        name="Hyundai Creta Electric 42 (42.0 kWh)",
        battery_kwh=42.0,
        mass_kg=1610.0,
        cd=0.3,
        frontal_area_m2=2.42,
        c_rr=0.0102,
        drivetrain_eff=0.89,
        regen_eff=0.65,
        aux_power_kw_base=1.15,
        max_charge_kw=50.0,
    ),
    "creta_ev_51": VehicleSpec(
        id="creta_ev_51",
        name="Hyundai Creta Electric 51.4 (51.4 kWh)",
        battery_kwh=51.4,
        mass_kg=1690.0,
        cd=0.3,
        frontal_area_m2=2.42,
        c_rr=0.0102,
        drivetrain_eff=0.89,
        regen_eff=0.66,
        aux_power_kw_base=1.15,
        max_charge_kw=50.0,
    ),
    "ioniq_5": VehicleSpec(
        id="ioniq_5",
        name="Hyundai Ioniq 5 (72.6 kWh)",
        battery_kwh=72.6,
        mass_kg=1985.0,
        cd=0.288,
        frontal_area_m2=2.64,
        c_rr=0.0095,
        drivetrain_eff=0.91,
        regen_eff=0.7,
        aux_power_kw_base=1.3,
        max_charge_kw=150.0,
    ),
    "e_vitara_49": VehicleSpec(
        id="e_vitara_49",
        name="Maruti e Vitara 49 (49.0 kWh)",
        battery_kwh=49.0,
        mass_kg=1700.0,
        cd=0.3,
        frontal_area_m2=2.44,
        c_rr=0.0102,
        drivetrain_eff=0.89,
        regen_eff=0.65,
        aux_power_kw_base=1.15,
        max_charge_kw=70.0,
    ),
    "e_vitara_61": VehicleSpec(
        id="e_vitara_61",
        name="Maruti e Vitara 61 (61.0 kWh)",
        battery_kwh=61.0,
        mass_kg=1795.0,
        cd=0.3,
        frontal_area_m2=2.44,
        c_rr=0.01,
        drivetrain_eff=0.9,
        regen_eff=0.66,
        aux_power_kw_base=1.2,
        max_charge_kw=85.0,
    ),
    "byd_atto_3_50": VehicleSpec(
        id="byd_atto_3_50",
        name="BYD Atto 3 Dynamic (49.92 kWh)",
        battery_kwh=49.92,
        mass_kg=1680.0,
        cd=0.29,
        frontal_area_m2=2.48,
        c_rr=0.0098,
        drivetrain_eff=0.9,
        regen_eff=0.67,
        aux_power_kw_base=1.2,
        max_charge_kw=70.0,
    ),
    "byd_atto_3": VehicleSpec(
        id="byd_atto_3",
        name="BYD Atto 3 Superior (60.48 kWh)",
        battery_kwh=60.48,
        mass_kg=1750.0,
        cd=0.29,
        frontal_area_m2=2.48,
        c_rr=0.0098,
        drivetrain_eff=0.9,
        regen_eff=0.68,
        aux_power_kw_base=1.2,
        max_charge_kw=80.0,
    ),
    "byd_seal_82": VehicleSpec(
        id="byd_seal_82",
        name="BYD Seal Premium (82.56 kWh)",
        battery_kwh=82.56,
        mass_kg=2055.0,
        cd=0.219,
        frontal_area_m2=2.38,
        c_rr=0.009,
        drivetrain_eff=0.92,
        regen_eff=0.72,
        aux_power_kw_base=1.25,
        max_charge_kw=150.0,
    ),
    "kia_ev6": VehicleSpec(
        id="kia_ev6",
        name="Kia EV6 GT-Line (77.4 kWh)",
        battery_kwh=77.4,
        mass_kg=2090.0,
        cd=0.28,
        frontal_area_m2=2.6,
        c_rr=0.0095,
        drivetrain_eff=0.91,
        regen_eff=0.71,
        aux_power_kw_base=1.3,
        max_charge_kw=240.0,
    ),
}

@dataclass
class SegmentInput:
    index: int
    distance_m: float
    speed_mps: float
    grade_ratio: float
    headwind_mps: float
    ambient_temp_c: float
    elevation_m: float
    lat: float
    lng: float

@dataclass
class SegmentPhysicsResult:
    f_roll_n: float
    f_aero_n: float
    f_grade_n: float
    f_tot_n: float
    e_tractive_wh: float
    e_aux_wh: float
    e_physics_wh: float
    wh_per_km: float
    clipped_grade: float

def compute_extra_payload_kg(passenger_count: int = 1, luggage_kg: float = 0.0) -> float:
    extra_people = max(0, passenger_count - 1)
    return extra_people * PASSENGER_MASS_KG + max(0.0, luggage_kg)

def compute_effective_mass_kg(vehicle: VehicleSpec, passenger_count: int = 1, luggage_kg: float = 0.0) -> float:
    return vehicle.mass_kg + compute_extra_payload_kg(passenger_count=passenger_count, luggage_kg=luggage_kg)

def compute_battery_thermal_multiplier(ambient_temp_c: float) -> float:
    if ambient_temp_c < 20.0:
        return min(1.30, 1.0 + 0.009 * (20.0 - ambient_temp_c))
    if ambient_temp_c > 32.0:
        return min(1.15, 1.0 + 0.006 * (ambient_temp_c - 32.0))
    return 1.0

def compute_air_density(temp_c: float, elevation_m: float) -> float:
    temp_k = max(220.0, temp_c + 273.15)
    pressure_pa = 101325.0 * math.pow(max(0.1, 1.0 - 2.25577e-5 * elevation_m), 5.25588)
    return pressure_pa / (287.058 * temp_k)

def compute_aux_power_kw(base_kw: float, ambient_temp_c: float) -> float:
    if ambient_temp_c > 26.0:
        return base_kw + 0.095 * (ambient_temp_c - 26.0)
    if ambient_temp_c < 14.0:
        return base_kw + 0.14 * (14.0 - ambient_temp_c)
    return base_kw

def compute_segment_physics(
    seg: SegmentInput,
    vehicle: VehicleSpec,
    extra_mass_kg: float = 0.0,
) -> SegmentPhysicsResult:
    clipped_grade = max(-MAX_GRADE_RATIO, min(MAX_GRADE_RATIO, seg.grade_ratio))
    theta = math.atan(clipped_grade)
    rho = compute_air_density(seg.ambient_temp_c, seg.elevation_m)
    eff_mass_kg = vehicle.mass_kg + max(0.0, extra_mass_kg)

    f_roll = vehicle.c_rr * eff_mass_kg * G * math.cos(theta)
    v_rel = seg.speed_mps + seg.headwind_mps
    f_aero = 0.5 * rho * vehicle.cd * vehicle.frontal_area_m2 * (v_rel * abs(v_rel))
    f_grade = eff_mass_kg * G * math.sin(theta)
    f_tot = f_roll + f_aero + f_grade

    if f_tot >= 0.0:
        e_tractive_j = (f_tot * seg.distance_m) / vehicle.drivetrain_eff
    else:
        e_tractive_j = (f_tot * seg.distance_m) * vehicle.regen_eff

    e_tractive_wh = e_tractive_j / 3600.0
    duration_h = seg.distance_m / max(1.0, seg.speed_mps) / 3600.0
    e_aux_wh = compute_aux_power_kw(vehicle.aux_power_kw_base, seg.ambient_temp_c) * 1000.0 * duration_h
    thermal_mult = compute_battery_thermal_multiplier(seg.ambient_temp_c)
    e_physics_wh = (e_tractive_wh + e_aux_wh) * thermal_mult
    wh_per_km = e_physics_wh / max(1e-6, seg.distance_m / 1000.0)

    return SegmentPhysicsResult(
        f_roll_n=f_roll,
        f_aero_n=f_aero,
        f_grade_n=f_grade,
        f_tot_n=f_tot,
        e_tractive_wh=e_tractive_wh,
        e_aux_wh=e_aux_wh,
        e_physics_wh=e_physics_wh,
        wh_per_km=wh_per_km,
        clipped_grade=clipped_grade,
    )

def segmentize_corridor(
    waypoints: List[Dict[str, Any]],
    cruise_speed_kmh: float = 85.0,
    ambient_temp_c: float = 32.0,
    headwind_mps: float = 1.5,
    segment_length_m: float = 2000.0,
) -> List[SegmentInput]:
    segments: List[SegmentInput] = []
    seg_idx = 0
    base_speed_mps = max(5.0, cruise_speed_kmh / 3.6)

    for i in range(len(waypoints) - 1):
        w0, w1 = waypoints[i], waypoints[i + 1]
        leg_km = max(0.5, w1["km"] - w0["km"])
        n_segs = max(1, int(round((leg_km * 1000.0) / segment_length_m)))
        actual_d = (leg_km * 1000.0) / n_segs

        for j in range(n_segs):
            t0 = j / n_segs
            t1 = (j + 1) / n_segs
            tm = 0.5 * (t0 + t1)

            lat = w0["lat"] + (w1["lat"] - w0["lat"]) * tm
            lng = w0["lng"] + (w1["lng"] - w0["lng"]) * tm

            undul0 = 5.5 * math.sin(0.18 * (w0["km"] + leg_km * t0))
            undul1 = 5.5 * math.sin(0.18 * (w0["km"] + leg_km * t1))
            elev0 = w0["elev_m"] + (w1["elev_m"] - w0["elev_m"]) * t0 + undul0
            elev1 = w0["elev_m"] + (w1["elev_m"] - w0["elev_m"]) * t1 + undul1
            grade = (elev1 - elev0) / actual_d

            weather_bucket = int((w0["km"] + leg_km * tm) // 25.0)
            local_temp = ambient_temp_c + 1.0 * math.sin(weather_bucket * 0.9)
            local_wind = headwind_mps + 0.6 * math.cos(weather_bucket * 1.1)

            segments.append(
                SegmentInput(
                    index=seg_idx,
                    distance_m=actual_d,
                    speed_mps=base_speed_mps,
                    grade_ratio=grade,
                    headwind_mps=local_wind,
                    ambient_temp_c=local_temp,
                    elevation_m=0.5 * (elev0 + elev1),
                    lat=lat,
                    lng=lng,
                )
            )
            seg_idx += 1

    return segments
