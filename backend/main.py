from __future__ import annotations
from backend.core.live_routing import build_ev_navigation_maneuvers
import time
from typing import List, Optional
from fastapi import FastAPI, HTTPException, Query
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

from .core.physics import VEHICLE_PRESETS, compute_battery_thermal_multiplier, compute_effective_mass_kg, compute_extra_payload_kg
from .core.residual_ml import HybridResidualEnergyModel
from .core.queueing import forecast_arrival_rate_lambda, erlang_c_queue
from .core.optimizer import CORRIDORS, plan_ev_trip, solve_station_soc_dijkstra
from .core.live_routing import (
    fetch_live_osrm_and_elevation,
    haversine_km,
    load_cached_corridors,
    resample_points_to_2km_segments,
)
from .core.india_chargers import collect_chargers_along_route

app = FastAPI(
    title="VoltRoute v27 | Pan-India Reliability-Aware EV Trip Planner API",
    version="27.0.0",
)

app.add_middleware(CORSMiddleware, allow_origins=["*"], allow_methods=["*"], allow_headers=["*"])
ENERGY_MODEL = HybridResidualEnergyModel()
CACHED_REAL_CORRIDORS = load_cached_corridors()

class PlanRequest(BaseModel):
    corridor_id: str = Field(default="delhi_jaipur")
    vehicle_id: str = Field(default="nexon_ev_lr")
    start_soc_pct: float = Field(default=80.0, ge=15.0, le=100.0)
    min_reserve_soc_pct: float = Field(default=15.0, ge=5.0, le=30.0)
    cruise_speed_kmh: float = Field(default=88.0, ge=40.0, le=130.0)
    ambient_temp_c: float = Field(default=34.0, ge=-5.0, le=50.0)
    headwind_mps: float = Field(default=2.0, ge=-12.0, le=15.0)
    departure_hour: float = Field(default=18.0, ge=0.0, le=23.9)
    efficiency_multiplier: float = Field(default=1.0, ge=0.8, le=1.35)
    prefer_reliable_hubs: bool = Field(default=True)
    offline_station_ids: Optional[List[str]] = None
    passenger_count: int = Field(default=1, ge=1, le=7)
    luggage_kg: float = Field(default=0.0, ge=0.0, le=200.0)

def require_distinct_points(req):
    if haversine_km(req.origin_lat, req.origin_lng, req.dest_lat, req.dest_lng) < 0.05:
        raise HTTPException(status_code=422, detail="Choose places at least 50 metres apart")


class LiveEnergyRequest(BaseModel):
    origin_lat: float = Field(default=28.6139, ge=-90, le=90)
    origin_lng: float = Field(default=77.2090, ge=-180, le=180)
    dest_lat: float = Field(default=26.9196, ge=-90, le=90)
    dest_lng: float = Field(default=75.7878, ge=-180, le=180)
    vehicle_id: str = Field(default="nexon_ev_lr")
    cruise_speed_kmh: float = Field(default=88.0, ge=40.0, le=130.0)
    efficiency_multiplier: float = Field(default=1.0, ge=0.8, le=1.35)
    fallback_corridor_id: Optional[str] = Field(default="delhi_jaipur")
    use_live_api: bool = Field(default=True)

class CustomTripRequest(BaseModel):
    origin_name: str = Field(default="Mumbai")
    origin_lat: float = Field(default=19.0760, ge=-90, le=90)
    origin_lng: float = Field(default=72.8777, ge=-180, le=180)
    dest_name: str = Field(default="Pune")
    dest_lat: float = Field(default=18.5204, ge=-90, le=90)
    dest_lng: float = Field(default=73.8567, ge=-180, le=180)
    vehicle_id: str = Field(default="nexon_ev_lr")
    start_soc_pct: float = Field(default=80.0, ge=15.0, le=100.0)
    min_reserve_soc_pct: float = Field(default=15.0, ge=5.0, le=30.0)
    cruise_speed_kmh: float = Field(default=88.0, ge=40.0, le=130.0)
    ambient_temp_c: float = Field(default=32.0, ge=-5.0, le=50.0)
    departure_hour: float = Field(default=18.0, ge=0.0, le=23.9)
    efficiency_multiplier: float = Field(default=1.0, ge=0.8, le=1.35)
    prefer_reliable_hubs: bool = Field(default=True)
    offline_station_ids: Optional[List[str]] = None
    passenger_count: int = Field(default=1, ge=1, le=7)
    luggage_kg: float = Field(default=0.0, ge=0.0, le=200.0)
    use_live_api: bool = Field(default=True)

@app.get("/health")
def health():
    return {
        "status": "ok",
        "version": "27.0.0",
        "lightgbm_ready": ENERGY_MODEL.residual_model is not None,
        "cached_real_corridors": sorted(CACHED_REAL_CORRIDORS.keys()),
    }

@app.get("/api/v1/corridors")
def list_corridors():
    return {"corridors": list(CORRIDORS.values())}

@app.get("/api/v1/corridors/{corridor_id}/chargers")
def list_corridor_chargers(
    corridor_id: str,
    hour: float = Query(default=18.0, ge=0.0, le=23.9),
):
    if corridor_id not in CORRIDORS:
        raise HTTPException(status_code=404, detail="Unknown corridor_id")
    corr = CORRIDORS[corridor_id]
    stations = corr["stations"]
    enriched = []
    for st in stations:
        lam = forecast_arrival_rate_lambda(st.get("base_lambda", 1.8), hour)
        q = erlang_c_queue(lam, st.get("mu_per_hr", 1.6), st["ports"])
        other_dists = [abs(other["km"] - st["km"]) for other in stations if other["id"] != st["id"]]
        nearest_backup_km = round(min(other_dists), 1) if other_dists else 999.0
        enriched.append({
            "id": st["id"],
            "name": st["name"],
            "km": st["km"],
            "lat": st["lat"],
            "lng": st["lng"],
            "power_kw": st["max_kw"],
            "ports": st["ports"],
            "uptime_score": st.get("uptime_score", 0.9),
            "est_wait_min": round(q.expected_wait_min, 1),
            "utilization": round(q.utilization_rho, 2),
            "nearest_backup_km": nearest_backup_km,
            "reliability_tier": "high" if (st["ports"] >= 3 and st.get("uptime_score", 0.9) >= 0.92) else (
                "medium" if st["ports"] >= 2 else "low_single_gun"
            ),
        })
    return {"corridor_id": corridor_id, "corridor_name": corr["name"], "chargers": enriched}

@app.get("/api/v1/vehicles")
def list_vehicles():
    return {"vehicles": [v.__dict__ for v in VEHICLE_PRESETS.values()]}

@app.get("/api/v1/ablation")
def get_ablation():
    return ENERGY_MODEL.ablation_report

@app.post("/api/v1/plan")
@app.post("/api/v1/replan")
def plan_trip(req: PlanRequest):
    if req.corridor_id not in CORRIDORS:
        raise HTTPException(status_code=404, detail="Unknown corridor_id")
    if req.vehicle_id not in VEHICLE_PRESETS:
        raise HTTPException(status_code=404, detail="Unknown vehicle_id")
    t0 = time.perf_counter()
    res = plan_ev_trip(
        corridor_id=req.corridor_id,
        vehicle=VEHICLE_PRESETS[req.vehicle_id],
        energy_model=ENERGY_MODEL,
        start_soc_pct=req.start_soc_pct,
        min_reserve_soc_pct=req.min_reserve_soc_pct,
        cruise_speed_kmh=req.cruise_speed_kmh,
        ambient_temp_c=req.ambient_temp_c,
        headwind_mps=req.headwind_mps,
        departure_hour=req.departure_hour,
        efficiency_multiplier=req.efficiency_multiplier,
        prefer_reliable_hubs=req.prefer_reliable_hubs,
        offline_station_ids=req.offline_station_ids,
        passenger_count=req.passenger_count,
        luggage_kg=req.luggage_kg,
    )
    if req.corridor_id in CACHED_REAL_CORRIDORS:
        res["real_polyline"] = CACHED_REAL_CORRIDORS[req.corridor_id]["points"]
    res["latency_ms"] = round((time.perf_counter() - t0) * 1000.0, 2)
    return res

def _fetch_live_route_safe(origin_lat: float, origin_lng: float, dest_lat: float, dest_lng: float, use_live: bool):
    if not use_live:
        return None
    try:
        return fetch_live_osrm_and_elevation((origin_lat, origin_lng), (dest_lat, dest_lng))
    except Exception:
        return None

@app.post("/api/v1/plan-live")
def plan_live_energy(req: LiveEnergyRequest):
    require_distinct_points(req)
    if req.vehicle_id not in VEHICLE_PRESETS:
        raise HTTPException(status_code=404, detail="Unknown vehicle_id")
    veh = VEHICLE_PRESETS[req.vehicle_id]
    t0 = time.perf_counter()
    data = _fetch_live_route_safe(req.origin_lat, req.origin_lng, req.dest_lat, req.dest_lng, req.use_live_api)

    if data is None:
        cid = req.fallback_corridor_id or "delhi_jaipur"
        if cid not in CACHED_REAL_CORRIDORS:
            raise HTTPException(status_code=503, detail="Live OSRM/Open-Meteo unavailable and no cache found")
        cached = CACHED_REAL_CORRIDORS[cid]
        start, end = cached["points"][0], cached["points"][-1]
        if (haversine_km(req.origin_lat, req.origin_lng, start["lat"], start["lng"]) > 5 or
                haversine_km(req.dest_lat, req.dest_lng, end["lat"], end["lng"]) > 5):
            raise HTTPException(status_code=503, detail="No matching saved route. Try /api/v1/plan-custom-trip for an estimate.")
        data = {
            "source": "cached_osrm_open_meteo",
            "osrm_distance_km": cached["osrm_distance_km"],
            "osrm_duration_min": cached["osrm_duration_min"],
            "live_temp_c": cached["live_temp_c"],
            "live_wind_mps": round(cached["live_wind_kmh"] / 3.6, 2),
            "points": cached["points"],
        }

    segs = resample_points_to_2km_segments(
        data["points"],
        cruise_speed_kmh=req.cruise_speed_kmh,
        ambient_temp_c=data["live_temp_c"],
        headwind_mps=data["live_wind_mps"],
    )
    _, _, total_kwh = ENERGY_MODEL.predict_segments(segs, veh, efficiency_multiplier=req.efficiency_multiplier)
    wh_per_km = (total_kwh * 1000.0) / max(1.0, data["osrm_distance_km"])
    return {
        "source": data["source"],
        "vehicle": veh.name,
        "osrm_distance_km": data["osrm_distance_km"],
        "osrm_duration_min": data["osrm_duration_min"],
        "live_temp_c": data["live_temp_c"],
        "live_wind_mps": data["live_wind_mps"],
        "macro_segment_count": len(segs),
        "predicted_total_kwh": round(total_kwh, 2),
        "predicted_wh_per_km": round(wh_per_km, 1),
        "soc_consumed_pct": round((total_kwh / veh.battery_kwh) * 100.0, 1),
        "elevation_start_m": data["points"][0]["elev_m"],
        "elevation_end_m": data["points"][-1]["elev_m"],
        "latency_ms": round((time.perf_counter() - t0) * 1000.0, 2),
    }

@app.post("/api/v1/plan-custom-trip")
def plan_custom_trip(req: CustomTripRequest):
    require_distinct_points(req)
    if req.vehicle_id not in VEHICLE_PRESETS:
        raise HTTPException(status_code=404, detail="Unknown vehicle_id")
    veh = VEHICLE_PRESETS[req.vehicle_id]
    t0 = time.perf_counter()

    route_data = _fetch_live_route_safe(req.origin_lat, req.origin_lng, req.dest_lat, req.dest_lng, req.use_live_api)

    if route_data is None:
        straight_km = haversine_km(req.origin_lat, req.origin_lng, req.dest_lat, req.dest_lng)
        road_km = round(straight_km * 1.18, 2)
        steps = 1 if road_km < 1 else max(12, min(40, int(road_km / 10)))
        pts = [
            {
                "lat": round(req.origin_lat + (i / steps) * (req.dest_lat - req.origin_lat), 5),
                "lng": round(req.origin_lng + (i / steps) * (req.dest_lng - req.origin_lng), 5),
                "elev_m": 240.0,
                "km": round((i / steps) * road_km, 2),
            }
            for i in range(steps + 1)
        ]
        route_data = {
            "source": "geodesic_fallback",
            "osrm_distance_km": road_km,
            "live_temp_c": req.ambient_temp_c,
            "live_wind_mps": 2.0,
            "points": pts,
        }

    points = route_data["points"]
    total_km = points[-1]["km"]
    segs = resample_points_to_2km_segments(
        points,
        cruise_speed_kmh=req.cruise_speed_kmh,
        ambient_temp_c=route_data["live_temp_c"],
        headwind_mps=route_data["live_wind_mps"],
        temp_profile_c=route_data.get("route_temp_profile_c"),
    )
    extra_mass = compute_extra_payload_kg(passenger_count=req.passenger_count, luggage_kg=req.luggage_kg)
    seg_details, tot_phys_kwh, tot_hybrid_kwh = ENERGY_MODEL.predict_segments(
        segs, veh, efficiency_multiplier=req.efficiency_multiplier, extra_mass_kg=extra_mass
    )
    projected, charger_sources = collect_chargers_along_route(points, use_live_sources=req.use_live_api)

    res = solve_station_soc_dijkstra(
        origin_name=req.origin_name,
        dest_name=req.dest_name,
        total_km=total_km,
        stations=projected,
        seg_details=seg_details,
        tot_phys_kwh=tot_phys_kwh,
        tot_hybrid_kwh=tot_hybrid_kwh,
        vehicle=veh,
        start_soc_pct=req.start_soc_pct,
        min_reserve_soc_pct=req.min_reserve_soc_pct,
        cruise_speed_kmh=req.cruise_speed_kmh,
        ambient_temp_c=route_data["live_temp_c"],
        departure_hour=req.departure_hour,
        prefer_reliable_hubs=req.prefer_reliable_hubs,
        offline_station_ids=req.offline_station_ids,
    )
    res["route_source"] = route_data["source"]
    res["charger_sources"] = charger_sources
    res["projected_chargers"] = projected
    res["real_polyline"] = points
    res["passenger_count"] = req.passenger_count
    res["luggage_kg"] = req.luggage_kg
    res["effective_mass_kg"] = round(compute_effective_mass_kg(veh, req.passenger_count, req.luggage_kg), 1)
    res["ambient_temp_c"] = round(route_data["live_temp_c"], 1)
    res["battery_thermal_impact_pct"] = round((compute_battery_thermal_multiplier(route_data["live_temp_c"]) - 1.0) * 100.0, 1)
    charging_legs = [lg for lg in res.get("legs", []) if lg.get("action") == "DRIVE_AND_CHARGE"]
    res["maneuvers"] = build_ev_navigation_maneuvers(
        origin_name=req.origin_name,
        dest_name=req.dest_name,
        total_km=total_km,
        charging_legs=charging_legs,
    )
    res["latency_ms"] = round((time.perf_counter() - t0) * 1000.0, 2)
    return res
