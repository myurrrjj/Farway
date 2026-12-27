from __future__ import annotations
import heapq
import math
from typing import List, Dict, Any, Tuple, Optional

from .physics import VehicleSpec, compute_battery_thermal_multiplier, compute_effective_mass_kg, compute_extra_payload_kg, segmentize_corridor
from .residual_ml import HybridResidualEnergyModel
from .queueing import forecast_arrival_rate_lambda, erlang_c_queue
from .charging import compute_charge_time_min

CORRIDORS: Dict[str, Dict[str, Any]] = {
    "delhi_jaipur": {
        "id": "delhi_jaipur",
        "name": "Delhi → Jaipur (NH-48)",
        "total_km": 272.0,
        "waypoints": [
            {"name": "New Delhi", "km": 0.0, "lat": 28.6139, "lng": 77.2090, "elev_m": 216.0},
            {"name": "Gurugram", "km": 32.0, "lat": 28.4560, "lng": 77.0290, "elev_m": 237.0},
            {"name": "Neemrana", "km": 117.0, "lat": 28.0008, "lng": 76.4275, "elev_m": 275.0},
            {"name": "Behror", "km": 135.0, "lat": 27.8936, "lng": 76.3125, "elev_m": 310.0},
            {"name": "Kotputli", "km": 166.0, "lat": 27.7055, "lng": 76.1910, "elev_m": 439.0},
            {"name": "Jaipur", "km": 272.0, "lat": 26.9196, "lng": 75.7878, "elev_m": 435.0},
        ],
        "stations": [
            {"id": "nh48_gurugram", "name": "Gurugram CyberHub DC", "km": 32.0, "lat": 28.4560, "lng": 77.0290, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.6, "base_lambda": 3.8, "detour_min": 3.0, "uptime_score": 0.95},
            {"id": "nh48_neemrana", "name": "Neemrana Highway Hub", "km": 117.0, "lat": 28.0008, "lng": 76.4275, "ports": 1, "max_kw": 50.0, "mu_per_hr": 1.5, "base_lambda": 1.15, "detour_min": 2.0, "uptime_score": 0.72},
            {"id": "nh48_behror", "name": "Behror FastCharge Bay", "km": 135.0, "lat": 27.8936, "lng": 76.3125, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 2.6, "detour_min": 4.0, "uptime_score": 0.96},
            {"id": "nh48_kotputli", "name": "Kotputli Aravalli DC", "km": 166.0, "lat": 27.7055, "lng": 76.1910, "ports": 3, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 2.2, "detour_min": 5.0, "uptime_score": 0.93},
        ],
    },
    "delhi_chandigarh": {
        "id": "delhi_chandigarh",
        "name": "Delhi → Chandigarh (NH-44)",
        "total_km": 253.0,
        "waypoints": [
            {"name": "New Delhi", "km": 0.0, "lat": 28.6139, "lng": 77.2090, "elev_m": 216.0},
            {"name": "Panipat", "km": 90.0, "lat": 29.3900, "lng": 76.9700, "elev_m": 219.0},
            {"name": "Karnal", "km": 123.0, "lat": 29.6860, "lng": 76.9890, "elev_m": 252.0},
            {"name": "Ambala", "km": 198.0, "lat": 30.3800, "lng": 76.7800, "elev_m": 264.0},
            {"name": "Chandigarh", "km": 253.0, "lat": 30.7302, "lng": 76.7770, "elev_m": 321.0},
        ],
        "stations": [
            {"id": "nh44_panipat", "name": "Panipat Tollway DC", "km": 90.0, "lat": 29.3900, "lng": 76.9700, "ports": 1, "max_kw": 50.0, "mu_per_hr": 1.5, "base_lambda": 1.1, "detour_min": 2.0, "uptime_score": 0.74},
            {"id": "nh44_karnal", "name": "Karnal Haveli EV Hub", "km": 123.0, "lat": 29.6860, "lng": 76.9890, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 4.1, "detour_min": 3.0, "uptime_score": 0.98},
            {"id": "nh44_ambala", "name": "Ambala Cantt Express DC", "km": 198.0, "lat": 30.3800, "lng": 76.7800, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.6, "base_lambda": 2.4, "detour_min": 3.5, "uptime_score": 0.94},
        ],
    },
    "delhi_agra": {
        "id": "delhi_agra",
        "name": "Delhi → Agra (Yamuna Expy)",
        "total_km": 233.0,
        "waypoints": [
            {"name": "New Delhi", "km": 0.0, "lat": 28.6139, "lng": 77.2090, "elev_m": 216.0},
            {"name": "Noida", "km": 28.0, "lat": 28.5355, "lng": 77.3910, "elev_m": 200.0},
            {"name": "Jewar", "km": 82.0, "lat": 28.1300, "lng": 77.5500, "elev_m": 195.0},
            {"name": "Mathura", "km": 162.0, "lat": 27.5032, "lng": 77.6535, "elev_m": 177.0},
            {"name": "Agra", "km": 233.0, "lat": 27.1767, "lng": 78.0081, "elev_m": 173.0},
        ],
        "stations": [
            {"id": "yex_jewar", "name": "Jewar Plaza Fast DC", "km": 82.0, "lat": 28.1300, "lng": 77.5500, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.65, "base_lambda": 2.4, "detour_min": 2.5, "uptime_score": 0.95},
            {"id": "yex_mathura", "name": "Mathura Midway Hub", "km": 162.0, "lat": 27.5032, "lng": 77.6535, "ports": 1, "max_kw": 50.0, "mu_per_hr": 1.5, "base_lambda": 1.2, "detour_min": 3.0, "uptime_score": 0.71},
        ],
    },
}

def _round_down_5(val: float) -> int:
    return int(math.floor(val / 5.0) * 5)

def build_energy_prefix_lookup(seg_details: List[Dict[str, Any]], total_km: float):
    n = len(seg_details)
    if n == 0 or total_km <= 0.0:
        return lambda _a, _b: 0.0

    prefix_kwh = [0.0] * (n + 1)
    for idx, sd in enumerate(seg_details):
        prefix_kwh[idx + 1] = prefix_kwh[idx] + (sd["final_wh"] / 1000.0)
    seg_km = total_km / n

    def cum_kwh(km: float) -> float:
        clamped = max(0.0, min(total_km, km))
        pos = clamped / seg_km
        i = min(n - 1, int(pos))
        frac = pos - i
        return prefix_kwh[i] + frac * (prefix_kwh[i + 1] - prefix_kwh[i])

    return lambda km_a, km_b: max(0.0, cum_kwh(km_b) - cum_kwh(km_a))

def solve_station_soc_dijkstra(
    origin_name: str,
    dest_name: str,
    total_km: float,
    stations: List[Dict[str, Any]],
    seg_details: List[Dict[str, Any]],
    tot_phys_kwh: float,
    tot_hybrid_kwh: float,
    vehicle: VehicleSpec,
    start_soc_pct: float = 80.0,
    min_reserve_soc_pct: float = 15.0,
    cruise_speed_kmh: float = 88.0,
    ambient_temp_c: float = 34.0,
    departure_hour: float = 18.0,
    prefer_reliable_hubs: bool = True,
    offline_station_ids: Optional[List[str]] = None,
    corridor_id: Optional[str] = None,
    corridor_name: Optional[str] = None,
) -> Dict[str, Any]:
    energy_between_km = build_energy_prefix_lookup(seg_details, total_km)
    offline_set = set(offline_station_ids or [])
    active_stations = [s for s in stations if s["id"] not in offline_set]

    station_evals: List[Dict[str, Any]] = []
    for st in stations:
        is_offline = st["id"] in offline_set
        eta_hr = departure_hour + (st["km"] / max(20.0, cruise_speed_kmh))
        lam = forecast_arrival_rate_lambda(st.get("base_lambda", 2.0), eta_hr)
        q = erlang_c_queue(lam, st.get("mu_per_hr", 1.7), st["ports"])

        other_dists = [abs(st["km"] - o["km"]) for o in active_stations if o["id"] != st["id"]]
        nearest_backup_km = round(min(other_dists), 1) if other_dists else 999.0

        single_gun_penalty = 18.0 if (prefer_reliable_hubs and st["ports"] < 2) else 0.0
        uptime_penalty = round((1.0 - st.get("uptime_score", 0.9)) * 30.0, 1) if prefer_reliable_hubs else 0.0
        reliability_penalty_min = single_gun_penalty + uptime_penalty

        station_evals.append(
            {
                **st,
                "type": "STATION",
                "offline": is_offline,
                "lambda_per_hr": q.lambda_per_hr,
                "utilization_rho": q.utilization_rho,
                "p_wait": q.p_wait,
                "expected_wait_min": q.expected_wait_min,
                "congestion_level": "OFFLINE" if is_offline else q.congestion_level,
                "nearest_backup_km": nearest_backup_km,
                "backup_safe": (st["ports"] >= 2) or (nearest_backup_km <= 35.0),
                "reliability_penalty_min": reliability_penalty_min,
            }
        )

    usable_stations = [s for s in station_evals if not s["offline"]]
    nodes: List[Dict[str, Any]] = (
        [{"id": "origin", "name": origin_name, "km": 0.0, "type": "ORIGIN"}]
        + usable_stations
        + [{"id": "destination", "name": dest_name, "km": total_km, "type": "DESTINATION"}]
    )

    dest_idx = len(nodes) - 1
    exact_start_soc = max(5.0, min(100.0, float(start_soc_pct)))
    start_bucket = -1

    pq: List[Tuple[float, int, int]] = [(0.0, 0, start_bucket)]
    dist: Dict[Tuple[int, int], float] = {(0, start_bucket): 0.0}
    parent: Dict[Tuple[int, int], Tuple[Tuple[int, int], Dict[str, Any]]] = {}
    best_goal: Optional[Tuple[int, int]] = None

    while pq:
        cost, u_idx, u_soc = heapq.heappop(pq)
        if cost > dist.get((u_idx, u_soc), float("inf")) + 1e-9:
            continue
        if u_idx == dest_idx:
            best_goal = (u_idx, u_soc)
            break

        u_node = nodes[u_idx]
        actual_u_soc = exact_start_soc if (u_idx == 0 and u_soc == start_bucket) else float(u_soc)
        for v_idx in range(u_idx + 1, len(nodes)):
            v_node = nodes[v_idx]
            leg_km = max(0.0, v_node["km"] - u_node["km"])
            leg_kwh = energy_between_km(u_node["km"], v_node["km"])
            arr_soc = actual_u_soc - (leg_kwh / vehicle.battery_kwh) * 100.0
            if arr_soc < min_reserve_soc_pct:
                break

            arr_bucket = max(int(min_reserve_soc_pct), _round_down_5(arr_soc))
            travel_min = (leg_km / max(20.0, cruise_speed_kmh)) * 60.0

            if v_idx == dest_idx:
                nc = cost + travel_min
                vs = (v_idx, arr_bucket)
                if nc < dist.get(vs, float("inf")):
                    dist[vs] = nc
                    parent[vs] = (
                        (u_idx, u_soc),
                        {
                            "action": "DRIVE",
                            "from": u_node["id"],
                            "to": v_node["id"],
                            "station_name": v_node["name"],
                            "leg_km": round(leg_km, 1),
                            "leg_kwh": round(leg_kwh, 2),
                            "travel_min": round(travel_min, 1),
                            "wait_min": 0.0,
                            "charge_min": 0.0,
                            "detour_min": 0.0,
                            "arrival_soc_pct": round(arr_soc, 1),
                            "depart_soc_pct": round(arr_soc, 1),
                            "backup_safe": True,
                        },
                    )
                    heapq.heappush(pq, (nc, v_idx, arr_bucket))
            else:
                min_target = int(math.ceil((arr_soc + 5.0) / 5.0) * 5)
                target_list = list(range(min_target, 101, 5)) if min_target <= 100 else []
                kwh_to_dest = energy_between_km(v_node["km"], total_km)
                exact_dest_soc = int(math.ceil(min_reserve_soc_pct + (kwh_to_dest / vehicle.battery_kwh) * 100.0))
                if arr_soc + 2.0 < exact_dest_soc <= 100 and exact_dest_soc not in target_list:
                    target_list.append(exact_dest_soc)
                if not target_list:
                    continue
                for target_soc in target_list:
                    charge_min = compute_charge_time_min(
                        arr_soc, float(target_soc), vehicle.battery_kwh, v_node["max_kw"], vehicle.max_charge_kw, ambient_temp_c
                    )
                    edge_cost = travel_min + v_node["expected_wait_min"] + charge_min + v_node["detour_min"] + v_node["reliability_penalty_min"]
                    nc = cost + edge_cost
                    vs = (v_idx, target_soc)
                    if nc < dist.get(vs, float("inf")):
                        dist[vs] = nc
                        parent[vs] = (
                            (u_idx, u_soc),
                            {
                                "action": "DRIVE_AND_CHARGE",
                                "from": u_node["id"],
                                "to": v_node["id"],
                                "station_name": v_node["name"],
                                "ports": v_node["ports"],
                                "uptime_score": v_node.get("uptime_score", 0.9),
                                "nearest_backup_km": v_node["nearest_backup_km"],
                                "backup_safe": v_node["backup_safe"],
                                "leg_km": round(leg_km, 1),
                                "leg_kwh": round(leg_kwh, 2),
                                "travel_min": round(travel_min, 1),
                                "wait_min": round(v_node["expected_wait_min"], 1),
                                "charge_min": round(charge_min, 1),
                                "detour_min": round(v_node["detour_min"], 1),
                                "arrival_soc_pct": round(arr_soc, 1),
                                "depart_soc_pct": float(target_soc),
                            },
                        )
                        heapq.heappush(pq, (nc, v_idx, target_soc))

    if best_goal is None:
        return {
            "feasible": False,
            "corridor_name": corridor_name or f"{origin_name} → {dest_name}",
            "total_km": round(total_km, 1),
            "message": "Trip infeasible with current SoC and working chargers.",
            "stations": station_evals,
        }

    legs: List[Dict[str, Any]] = []
    cur = best_goal
    while cur in parent:
        prev, meta = parent[cur]
        legs.append(meta)
        cur = prev
    legs.reverse()

    tot_travel = round(sum(l["travel_min"] for l in legs), 1)
    tot_wait = round(sum(l["wait_min"] for l in legs), 1)
    tot_charge = round(sum(l["charge_min"] for l in legs), 1)
    tot_detour = round(sum(l["detour_min"] for l in legs), 1)
    tot_time = round(tot_travel + tot_wait + tot_charge + tot_detour, 1)

    baseline_time = tot_travel
    if tot_charge > 0 and usable_stations:
        nst = usable_stations[0]
        for st in usable_stations:
            if st["km"] >= 0.30 * total_km and start_soc_pct - (energy_between_km(0.0, st["km"]) / vehicle.battery_kwh) * 100.0 >= min_reserve_soc_pct:
                nst = st
                break
        arr_n = max(5.0, start_soc_pct - (energy_between_km(0.0, nst["km"]) / vehicle.battery_kwh) * 100.0)
        c_n = compute_charge_time_min(arr_n, 100.0, vehicle.battery_kwh, nst["max_kw"], vehicle.max_charge_kw, ambient_temp_c)
        baseline_time = round(tot_travel + nst["expected_wait_min"] + nst["detour_min"] + c_n, 1)

    saved = round(max(0.0, baseline_time - tot_time), 1)

    soc_profile: List[Dict[str, float]] = [{"km": 0.0, "soc_pct": round(exact_start_soc, 1)}]
    cum_km = 0.0
    charging_kwh_added = 0.0
    for lg in legs:
        cum_km = round(cum_km + lg["leg_km"], 1)
        soc_profile.append({"km": cum_km, "soc_pct": round(lg["arrival_soc_pct"], 1)})
        if lg["action"] == "DRIVE_AND_CHARGE" and lg["depart_soc_pct"] > lg["arrival_soc_pct"]:
            charging_kwh_added += ((lg["depart_soc_pct"] - lg["arrival_soc_pct"]) / 100.0) * vehicle.battery_kwh
            soc_profile.append({"km": cum_km, "soc_pct": round(lg["depart_soc_pct"], 1)})

    dc_tariff_inr = 20.0
    trip_economics = {
        "charging_kwh_added": round(charging_kwh_added, 2),
        "dc_tariff_inr_per_kwh": dc_tariff_inr,
        "estimated_cost_inr": round(charging_kwh_added * dc_tariff_inr),
        "co2_saved_kg": round(total_km * 0.145, 1),
    }

    return {
        "feasible": True,
        "corridor_id": corridor_id or "custom",
        "corridor_name": corridor_name or f"{origin_name} → {dest_name}",
        "total_km": round(total_km, 1),
        "soc_profile": soc_profile,
        "trip_economics": trip_economics,
        "segment_count": len(seg_details),
        "segment_resolution_m": 2000,
        "vehicle": vehicle.name,
        "energy_summary": {
            "physics_total_kwh": round(tot_phys_kwh, 2),
            "hybrid_total_kwh": round(tot_hybrid_kwh, 2),
            "avg_wh_per_km": round((tot_hybrid_kwh * 1000.0) / max(1.0, total_km), 1),
        },
        "time_breakdown": {
            "travel_min": tot_travel,
            "wait_min": tot_wait,
            "charge_min": tot_charge,
            "detour_min": tot_detour,
            "total_min": tot_time,
        },
        "baseline_comparison": {
            "naive_100pct_first_stop_min": baseline_time,
            "voltroute_optimal_min": tot_time,
            "time_saved_min": saved,
            "pct_faster": round((saved / max(1.0, baseline_time)) * 100.0, 1),
        },
        "legs": legs,
        "stations": station_evals,
    }

def plan_ev_trip(
    corridor_id: str,
    vehicle: VehicleSpec,
    energy_model: HybridResidualEnergyModel,
    start_soc_pct: float = 80.0,
    min_reserve_soc_pct: float = 15.0,
    cruise_speed_kmh: float = 88.0,
    ambient_temp_c: float = 34.0,
    headwind_mps: float = 2.0,
    departure_hour: float = 18.0,
    efficiency_multiplier: float = 1.0,
    prefer_reliable_hubs: bool = True,
    offline_station_ids: Optional[List[str]] = None,
    passenger_count: int = 1,
    luggage_kg: float = 0.0,
) -> Dict[str, Any]:
    corridor = CORRIDORS[corridor_id]
    total_km = corridor["total_km"]
    segments = segmentize_corridor(
        corridor["waypoints"],
        cruise_speed_kmh=cruise_speed_kmh,
        headwind_mps=headwind_mps,
        ambient_temp_c=ambient_temp_c,
        segment_length_m=2000.0,
    )
    extra_mass = compute_extra_payload_kg(passenger_count=passenger_count, luggage_kg=luggage_kg)
    seg_details, tot_phys_kwh, tot_hybrid_kwh = energy_model.predict_segments(
        segments, vehicle, efficiency_multiplier=efficiency_multiplier, extra_mass_kg=extra_mass
    )
    out_res = solve_station_soc_dijkstra(
        origin_name=corridor["waypoints"][0]["name"],
        dest_name=corridor["waypoints"][-1]["name"],
        total_km=total_km,
        stations=corridor["stations"],
        seg_details=seg_details,
        tot_phys_kwh=tot_phys_kwh,
        tot_hybrid_kwh=tot_hybrid_kwh,
        vehicle=vehicle,
        start_soc_pct=start_soc_pct,
        min_reserve_soc_pct=min_reserve_soc_pct,
        cruise_speed_kmh=cruise_speed_kmh,
        ambient_temp_c=ambient_temp_c,
        departure_hour=departure_hour,
        prefer_reliable_hubs=prefer_reliable_hubs,
        offline_station_ids=offline_station_ids,
        corridor_id=corridor_id,
        corridor_name=corridor["name"],
    )
    out_res["passenger_count"] = passenger_count
    out_res["luggage_kg"] = luggage_kg
    out_res["effective_mass_kg"] = round(compute_effective_mass_kg(vehicle, passenger_count, luggage_kg), 1)
    out_res["ambient_temp_c"] = round(ambient_temp_c, 1)
    out_res["battery_thermal_impact_pct"] = round((compute_battery_thermal_multiplier(ambient_temp_c) - 1.0) * 100.0, 1)
    return out_res
