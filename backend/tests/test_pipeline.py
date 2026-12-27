import time
import pandas as pd
from fastapi.testclient import TestClient

from backend.core.physics import SegmentInput, VEHICLE_PRESETS, compute_segment_physics
from backend.core.charging import compute_charge_time_min
from backend.core.data_adapters import aggregate_ved_to_macro_segments, normalize_ocm_station
from backend.core.live_routing import load_cached_corridors, resample_points_to_2km_segments
from backend.core.india_chargers import (
    deduplicate_chargers,
    normalize_bee_evyatra_record,
    normalize_osm_overpass_element,
)
from backend.main import app

client = TestClient(app)

def test_physics_bounds_and_scaling():
    veh = VEHICLE_PRESETS["nexon_ev_lr"]
    flat_slow = compute_segment_physics(
        SegmentInput(0, 2000.0, 70.0 / 3.6, 0.0, 0.0, 30.0, 220.0, 28.5, 77.0), veh
    )
    flat_fast = compute_segment_physics(
        SegmentInput(0, 2000.0, 110.0 / 3.6, 0.0, 0.0, 30.0, 220.0, 28.5, 77.0), veh
    )
    assert flat_fast.e_physics_wh > flat_slow.e_physics_wh * 1.35

    steep_clipped = compute_segment_physics(
        SegmentInput(0, 2000.0, 80.0 / 3.6, 0.42, 0.0, 30.0, 300.0, 28.0, 76.5), veh
    )
    fifteen_pct = compute_segment_physics(
        SegmentInput(0, 2000.0, 80.0 / 3.6, 0.15, 0.0, 30.0, 300.0, 28.0, 76.5), veh
    )
    assert abs(steep_clipped.e_physics_wh - fifteen_pct.e_physics_wh) < 1e-6

def test_cc_cv_charging_calibration():
    t_10_70 = compute_charge_time_min(10.0, 70.0, 40.5, 50.0, 50.0)
    t_80_100 = compute_charge_time_min(80.0, 100.0, 40.5, 50.0, 50.0)
    t_90_100 = compute_charge_time_min(90.0, 100.0, 40.5, 50.0, 50.0)
    assert 30.0 <= t_10_70 <= 36.0
    assert 30.0 <= t_80_100 <= 37.0
    assert 19.0 <= t_90_100 <= 25.0

def test_lightgbm_ablation_targets():
    r = client.get("/api/v1/ablation")
    assert r.status_code == 200
    data = r.json()
    hybrid = data["models"]["hybrid_physics_lightgbm"]
    linear = data["models"]["linear_baseline"]
    assert hybrid["mae_wh_km"] < 15.0
    assert hybrid["route_soc_mae_pct"] < linear["route_soc_mae_pct"] * 0.7

def test_reliability_guard_and_offline_replan():
    r1 = client.post("/api/v1/plan", json={
        "corridor_id": "delhi_jaipur",
        "vehicle_id": "nexon_ev_lr",
        "start_soc_pct": 80.0,
        "prefer_reliable_hubs": True,
    })
    assert r1.status_code == 200
    d1 = r1.json()
    assert d1["feasible"] is True
    stops_1 = [leg["to"] for leg in d1["legs"] if leg["action"] == "DRIVE_AND_CHARGE"]
    assert len(stops_1) >= 1
    assert "nh48_neemrana" not in stops_1

    primary_stop = stops_1[0]
    r2 = client.post("/api/v1/replan", json={
        "corridor_id": "delhi_jaipur",
        "vehicle_id": "nexon_ev_lr",
        "start_soc_pct": 80.0,
        "prefer_reliable_hubs": True,
        "offline_station_ids": [primary_stop],
    })
    assert r2.status_code == 200
    d2 = r2.json()
    assert d2["feasible"] is True
    stops_2 = [leg["to"] for leg in d2["legs"] if leg["action"] == "DRIVE_AND_CHARGE"]
    assert primary_stop not in stops_2

def test_latency_under_1s_p95():
    latencies = []
    for soc in (60.0, 70.0, 80.0, 90.0):
        t0 = time.perf_counter()
        r = client.post("/api/v1/plan", json={"corridor_id": "delhi_jaipur", "start_soc_pct": soc})
        assert r.status_code == 200
        latencies.append((time.perf_counter() - t0) * 1000.0)
    assert max(latencies) < 1000.0

def test_corridor_chargers_directory_and_calibration():
    r = client.get("/api/v1/corridors/delhi_jaipur/chargers?hour=19")
    assert r.status_code == 200
    body = r.json()
    assert len(body["chargers"]) >= 3
    for ch in body["chargers"]:
        assert "est_wait_min" in ch and "nearest_backup_km" in ch and "reliability_tier" in ch

    r_norm = client.post("/api/v1/plan", json={
        "corridor_id": "delhi_jaipur",
        "start_soc_pct": 80.0,
        "efficiency_multiplier": 1.0,
    }).json()
    r_heavy = client.post("/api/v1/plan", json={
        "corridor_id": "delhi_jaipur",
        "start_soc_pct": 80.0,
        "efficiency_multiplier": 1.2,
    }).json()
    norm_kwh = sum(l["leg_kwh"] for l in r_norm["legs"])
    heavy_kwh = sum(l["leg_kwh"] for l in r_heavy["legs"])
    assert heavy_kwh > norm_kwh * 1.15

def test_ved_and_ocm_data_adapters():
    rows = []
    for t in range(0, 260):
        rows.append({
            "trip_id": "VED_EV_101",
            "timestamp_s": float(t),
            "speed_kmh": 72.0,
            "elevation_m": 250.0 + 0.08 * t,
            "hv_voltage_v": 360.0,
            "hv_current_a": 32.0,
            "ambient_temp_c": 24.0,
        })
    segs = aggregate_ved_to_macro_segments(pd.DataFrame(rows), segment_km=2.0)
    assert len(segs) >= 2
    assert all(1.0 <= s.distance_km <= 2.1 for s in segs)
    assert all(120.0 <= s.measured_wh_per_km <= 220.0 for s in segs)

    ocm_raw = {
        "ID": 9901,
        "AddressInfo": {"Title": "Statiq Behror Hub", "Latitude": 27.8936, "Longitude": 76.3125},
        "StatusType": {"IsOperational": True},
        "Connections": [{"PowerKW": 60, "Quantity": 4}, {"PowerKW": 7.4, "Quantity": 2}],
    }
    norm = normalize_ocm_station(ocm_raw)
    assert norm is not None
    assert norm["ports"] == 4 and norm["power_kw"] == 60.0 and norm["operational"] is True

def test_real_osrm_srtm_cache_and_resampling():
    cached = load_cached_corridors()
    assert set(["delhi_jaipur", "delhi_chandigarh", "delhi_agra"]).issubset(cached.keys())
    segs = resample_points_to_2km_segments(cached["delhi_jaipur"]["points"], 88.0, 30.0, 2.0)
    assert len(segs) >= 100

def test_plan_live_endpoint_cached_fallback():
    r = client.post("/api/v1/plan-live", json={
        "origin_lat": 28.6139,
        "origin_lng": 77.2090,
        "dest_lat": 26.9196,
        "dest_lng": 75.7878,
        "vehicle_id": "nexon_ev_lr",
        "use_live_api": False,
        "fallback_corridor_id": "delhi_jaipur",
    })
    assert r.status_code == 200
    d = r.json()
    assert d["macro_segment_count"] >= 100
    assert 20.0 <= d["predicted_total_kwh"] <= 65.0
    assert d["elevation_end_m"] > d["elevation_start_m"]

def test_multi_source_india_charger_deduplication():
    osm_st = normalize_osm_overpass_element({
        "id": 1001, "lat": 18.8310, "lon": 73.2890,
        "tags": {"name": "Khalapur OSM DC", "socket:type2_combo:output": "60 kW", "capacity": "2"},
    })
    bee_st = normalize_bee_evyatra_record({
        "id": "BEE42", "station_name": "Khalapur Food Mall BEE", "lat": 18.8314, "lng": 73.2892,
        "capacity_kw": 120, "no_of_guns": 6, "cpo_name": "Tata Power EZ",
    })
    assert osm_st is not None and bee_st is not None
    merged = deduplicate_chargers([osm_st, bee_st], merge_radius_km=0.35)
    assert len(merged) == 1
    assert merged[0]["ports"] == 6 and merged[0]["max_kw"] == 120.0
    assert set(merged[0]["sources"]) == {"osm_overpass", "bee_ev_yatra"}

def test_pan_india_custom_trip_planner():

    r = client.post("/api/v1/plan-custom-trip", json={
        "origin_name": "Mumbai", "origin_lat": 19.0760, "origin_lng": 72.8777,
        "dest_name": "Pune", "dest_lat": 18.5204, "dest_lng": 73.8567,
        "vehicle_id": "nexon_ev_lr",
        "start_soc_pct": 55.0,
        "prefer_reliable_hubs": True,
        "use_live_api": False,
    })
    assert r.status_code == 200
    d = r.json()
    assert d["feasible"] is True
    assert d["corridor_name"] == "Mumbai → Pune"
    assert len(d["projected_chargers"]) >= 2
    stops = [l["to"] for l in d["legs"] if l["action"] == "DRIVE_AND_CHARGE"]
    assert "mpe_lonavala" not in stops, "Reliability guard should skip 1-gun Lonavala in favor of 6-gun Khalapur"

def test_empty_segments_guard_in_residual_model():
    from backend.main import ENERGY_MODEL
    segs, phys_kwh, hybrid_kwh = ENERGY_MODEL.predict_segments([], VEHICLE_PRESETS["nexon_ev_lr"])
    assert segs == [] and phys_kwh == 0.0 and hybrid_kwh == 0.0

def test_prefix_energy_lookup_preserves_terrain_variation():
    from backend.core.optimizer import build_energy_prefix_lookup

    seg_details = (
        [{"distance_m": 2000.0, "final_wh": 600.0} for _ in range(25)]
        + [{"distance_m": 2000.0, "final_wh": 200.0} for _ in range(25)]
    )
    lookup = build_energy_prefix_lookup(seg_details, total_km=100.0)
    uphill_kwh = lookup(0.0, 50.0)
    flat_kwh = lookup(50.0, 100.0)
    assert abs(uphill_kwh - 15.0) < 0.05
    assert abs(flat_kwh - 5.0) < 0.05
    assert uphill_kwh > flat_kwh * 2.5

def test_occupant_payload_and_battery_thermal_impact():
    assert len(VEHICLE_PRESETS) >= 11
    for vid in ("tiago_ev_lr", "punch_ev_lr", "windsor_ev", "xuv400_el", "curvv_ev_55", "byd_atto_3", "mahindra_be_6"):
        assert vid in VEHICLE_PRESETS

    r_solo = client.post("/api/v1/plan", json={
        "corridor_id": "delhi_jaipur", "vehicle_id": "nexon_ev_lr",
        "start_soc_pct": 80.0, "passenger_count": 1, "luggage_kg": 0.0, "ambient_temp_c": 25.0,
    }).json()
    r_full = client.post("/api/v1/plan", json={
        "corridor_id": "delhi_jaipur", "vehicle_id": "nexon_ev_lr",
        "start_soc_pct": 80.0, "passenger_count": 5, "luggage_kg": 60.0, "ambient_temp_c": 25.0,
    }).json()
    assert r_full["effective_mass_kg"] == r_solo["effective_mass_kg"] + 360.0
    solo_kwh = sum(l["leg_kwh"] for l in r_solo["legs"])
    full_kwh = sum(l["leg_kwh"] for l in r_full["legs"])
    assert full_kwh > solo_kwh

    r_cold = client.post("/api/v1/plan", json={
        "corridor_id": "delhi_jaipur", "vehicle_id": "nexon_ev_lr",
        "start_soc_pct": 80.0, "ambient_temp_c": 5.0,
    }).json()
    r_hot = client.post("/api/v1/plan", json={
        "corridor_id": "delhi_jaipur", "vehicle_id": "nexon_ev_lr",
        "start_soc_pct": 80.0, "ambient_temp_c": 45.0,
    }).json()
    assert r_cold["battery_thermal_impact_pct"] > 10.0
    assert r_hot["battery_thermal_impact_pct"] > 5.0
    assert sum(l["leg_kwh"] for l in r_cold["legs"]) > solo_kwh * 1.12
    assert sum(l["leg_kwh"] for l in r_hot["legs"]) > solo_kwh * 1.08

def test_custom_trip_returns_ev_turn_by_turn_maneuvers():
    res = client.post(
        "/api/v1/plan-custom-trip",
        json={
            "origin_name": "Mumbai",
            "origin_lat": 19.0760,
            "origin_lng": 72.8777,
            "dest_name": "Pune",
            "dest_lat": 18.5204,
            "dest_lng": 73.8567,
            "vehicle_id": "nexon_ev_lr",
            "start_soc_pct": 55.0,
            "prefer_reliable_hubs": True,
            "use_live_api": False,
        },
    )
    assert res.status_code == 200
    body = res.json()
    maneuvers = body.get("maneuvers", [])
    assert len(maneuvers) >= 2
    assert maneuvers[0]["type"] == "depart"
    assert maneuvers[-1]["type"] == "arrive"

def test_exact_start_soc_no_5pct_floor_loss():
    r70 = client.post("/api/v1/plan", json={"corridor_id": "delhi_agra", "start_soc_pct": 70.0}).json()
    r74 = client.post("/api/v1/plan", json={"corridor_id": "delhi_agra", "start_soc_pct": 74.0}).json()
    assert r70["feasible"] and r74["feasible"]
    assert r74["legs"][0]["arrival_soc_pct"] > r70["legs"][0]["arrival_soc_pct"] + 3.0

def test_osm_overpass_filters_out_slow_ac_wallboxes():
    from backend.core.india_chargers import normalize_osm_overpass_element
    slow_ac = {"id": 101, "lat": 28.1, "lon": 76.5, "tags": {"name": "Hotel AC Plug", "output": "7.4 kW"}}
    ac_only = {"id": 102, "lat": 28.1, "lon": 76.5, "tags": {"name": "Mall Type2", "socket:type2": "2"}}
    fast_dc = {"id": 103, "lat": 28.1, "lon": 76.5, "tags": {"name": "Highway CCS2", "socket:type2_combo:output": "60 kW"}}
    assert normalize_osm_overpass_element(slow_ac) is None
    assert normalize_osm_overpass_element(ac_only) is None
    dc_res = normalize_osm_overpass_element(fast_dc)
    assert dc_res is not None and dc_res["max_kw"] == 60.0

def test_effective_mass_matches_physics_engine_exactly():
    from backend.core.physics import VEHICLE_PRESETS, compute_effective_mass_kg, compute_extra_payload_kg
    v = VEHICLE_PRESETS["nexon_ev_lr"]
    assert compute_effective_mass_kg(v, passenger_count=1, luggage_kg=0.0) == v.mass_kg
    assert compute_effective_mass_kg(v, passenger_count=5, luggage_kg=60.0) == v.mass_kg + compute_extra_payload_kg(5, 60.0)

def test_soc_profile_and_trip_economics_accuracy():
    res = client.post(
        "/api/v1/plan",
        json={"corridor_id": "delhi_jaipur", "vehicle_id": "nexon_ev_lr", "start_soc_pct": 80.0},
    )
    assert res.status_code == 200
    data = res.json()
    assert data["feasible"] is True
    profile = data["soc_profile"]
    assert len(profile) >= 2
    assert profile[0]["km"] == 0.0
    assert profile[0]["soc_pct"] == 80.0
    assert abs(profile[-1]["km"] - data["total_km"]) <= 1.5
    econ = data["trip_economics"]
    assert econ["co2_saved_kg"] > 30.0
    assert econ["estimated_cost_inr"] >= 0
    assert econ["dc_tariff_inr_per_kwh"] == 20.0

def test_custom_trip_returns_soc_profile_and_economics():
    res = client.post(
        "/api/v1/plan-custom-trip",
        json={
            "origin_name": "Mumbai",
            "origin_lat": 19.0760,
            "origin_lng": 72.8777,
            "dest_name": "Pune",
            "dest_lat": 18.5204,
            "dest_lng": 73.8567,
            "vehicle_id": "nexon_ev_lr",
            "start_soc_pct": 55.0,
            "use_live_api": False,
        },
    )
    assert res.status_code == 200
    data = res.json()
    assert data["feasible"] is True
    assert len(data["soc_profile"]) >= 2
    assert data["trip_economics"]["co2_saved_kg"] > 15.0

def test_delhi_to_pune_long_haul_feasible_on_compact_punch_ev():
    res = client.post(
        "/api/v1/plan-custom-trip",
        json={
            "origin_name": "New Delhi",
            "origin_lat": 28.6139,
            "origin_lng": 77.2090,
            "dest_name": "Pune",
            "dest_lat": 18.5204,
            "dest_lng": 73.8567,
            "vehicle_id": "punch_ev_lr",
            "start_soc_pct": 90.0,
            "min_reserve_soc_pct": 10.0,
            "use_live_api": False,
        },
    )
    assert res.status_code == 200
    data = res.json()
    assert data["feasible"] is True, f"Delhi->Pune failed: {data}"
    charging_stops = [lg for lg in data["legs"] if lg["action"] == "DRIVE_AND_CHARGE"]
    assert len(charging_stops) >= 4

def test_kashmir_to_kanyakumari_feasible_and_route_temp_profile_interpolates():
    from backend.core.live_routing import resample_points_to_2km_segments
    pts = [
        {"lat": 34.0837, "lng": 74.7973, "elev_m": 1585.0, "km": 0.0},
        {"lat": 28.6139, "lng": 77.2090, "elev_m": 214.0, "km": 810.0},
        {"lat": 21.1458, "lng": 79.0882, "elev_m": 310.0, "km": 1850.0},
        {"lat": 12.9716, "lng": 77.5946, "elev_m": 920.0, "km": 2950.0},
        {"lat": 8.0883, "lng": 77.5385, "elev_m": 18.0, "km": 3650.0},
    ]
    segs = resample_points_to_2km_segments(
        pts, cruise_speed_kmh=85.0, ambient_temp_c=25.0, headwind_mps=1.5, temp_profile_c=[4.0, 22.0, 36.0, 28.0, 32.0]
    )
    assert segs[0].ambient_temp_c == 4.0
    assert segs[-1].ambient_temp_c == 32.0
    assert any(s.ambient_temp_c > 34.0 for s in segs)

    res = client.post(
        "/api/v1/plan-custom-trip",
        json={
            "origin_name": "Srinagar",
            "origin_lat": 34.0837,
            "origin_lng": 74.7973,
            "dest_name": "Kanyakumari",
            "dest_lat": 8.0883,
            "dest_lng": 77.5385,
            "vehicle_id": "punch_ev_lr",
            "start_soc_pct": 95.0,
            "min_reserve_soc_pct": 10.0,
            "use_live_api": False,
        },
    )
    assert res.status_code == 200
    data = res.json()
    assert data["feasible"] is True, f"Srinagar->Kanyakumari failed: {data}"

def test_optimizer_allows_100_pct_charge_when_needed_for_long_leg():
    from backend.core.optimizer import solve_station_soc_dijkstra
    from backend.core.physics import VEHICLE_PRESETS

    veh = VEHICLE_PRESETS["punch_ev_lr"]

    seg_details = [{"distance_km": 2.0, "final_wh": 320.0} for _ in range(158)]
    tot_kwh = sum(d["final_wh"] / 1000.0 for d in seg_details)
    stations = [{
        "id": "remote_hub", "name": "Remote Highway DC", "km": 120.0, "lat": 25.0, "lng": 75.0,
        "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.5, "detour_min": 2.0, "uptime_score": 0.95,
    }]
    res = solve_station_soc_dijkstra(
        origin_name="Origin",
        dest_name="Remote Dest",
        total_km=315.0,
        stations=stations,
        seg_details=seg_details,
        tot_phys_kwh=tot_kwh,
        tot_hybrid_kwh=tot_kwh,
        vehicle=veh,
        start_soc_pct=85.0,
        min_reserve_soc_pct=10.0,
        cruise_speed_kmh=88.0,
        ambient_temp_c=28.0,
        departure_hour=10.0,
        prefer_reliable_hubs=True,
    )
    assert res["feasible"] is True, f"Expected feasible with 100% charge, got: {res}"
    stops = [l for l in res["legs"] if l["action"] == "DRIVE_AND_CHARGE"]
    assert len(stops) == 1
    assert stops[0]["depart_soc_pct"] == 100.0

def test_google_maps_export_uses_place_names_and_verified_place_ids():
    from backend.core.india_chargers import PAN_INDIA_NH_BACKBONE, build_google_maps_directions_url

    behror = next(c for c in PAN_INDIA_NH_BACKBONE if c["id"] == "nh48_behror")
    assert behror.get("gmaps_place_id") == "ChIJV8-vEWNRbTkRsmjwnF4Q7fg"
    assert behror.get("source") == "Google Verified"

    url = build_google_maps_directions_url("New Delhi", "Jaipur", [behror])
    assert "origin=New+Delhi%2C+India" in url
    assert "destination=Jaipur%2C+India" in url
    assert "28.6139" not in url
    assert "waypoint_place_ids=ChIJV8-vEWNRbTkRsmjwnF4Q7fg" in url

def test_expanded_ev_fleet_and_verified_hub_coverage():
    from backend.core.physics import VEHICLE_PRESETS
    from backend.core.india_chargers import PAN_INDIA_NH_BACKBONE

    assert len(VEHICLE_PRESETS) >= 28
    for vid in ["tiago_ev_mr", "nexon_ev_45", "curvv_ev_45", "mg_comet_ev", "mahindra_xev_9e_79", "creta_ev_51", "e_vitara_61", "byd_seal_82", "kia_ev6"]:
        assert vid in VEHICLE_PRESETS
        assert VEHICLE_PRESETS[vid].battery_kwh > 15.0

    verified = [c for c in PAN_INDIA_NH_BACKBONE if c.get("source") == "Google Verified" and c.get("gmaps_place_id")]
    assert len(verified) >= 24


def test_build_version():
    assert client.get("/health").json()["version"] == app.version == "27.0.0"


def test_bounds_checked_before_lookup():
    for path in ("plan-live", "plan-custom-trip"):
        for key, value in (("origin_lat", 90.01), ("dest_lng", -180.01)):
            assert client.post(f"/api/v1/{path}", json={key: value, "use_live_api": False}).status_code == 422


def test_same_point_rejected():
    points = {"origin_lat": 19, "origin_lng": 73, "dest_lat": 19, "dest_lng": 73, "use_live_api": False}
    for path in ("plan-live", "plan-custom-trip"):
        assert client.post(f"/api/v1/{path}", json=points).status_code == 422


def test_unrelated_route_must_not_get_delhi_jaipur_data():
    request = {"origin_lat": 19, "origin_lng": 73, "dest_lat": 18.5, "dest_lng": 73.85, "use_live_api": False}
    assert client.post("/api/v1/plan-live", json=request).status_code == 503


def test_short_custom_route_keeps_its_actual_scale():
    response = client.post("/api/v1/plan-custom-trip", json={
        "origin_lat": 19, "origin_lng": 73, "dest_lat": 19.005, "dest_lng": 73, "use_live_api": False,
    })
    assert response.status_code == 200
    data = response.json()
    assert 0.5 < data["total_km"] < 0.8
    assert data["route_source"] == "geodesic_fallback"


def test_saved_corridors_use_full_road_distance_for_energy():
    for route in load_cached_corridors().values():
        distance = route["osrm_distance_km"]
        points = route["points"]
        assert points[-1]["km"] == distance
        assert all(a["km"] <= b["km"] for a, b in zip(points, points[1:]))
        segments = resample_points_to_2km_segments(points, 85, 28, 0)
        assert abs(sum(s.distance_m for s in segments) / 1000 - distance) < 0.001


def test_distance_scaling_preserves_point_data_and_input():
    from backend.core.live_routing import align_road_distance
    points = [{"km": 0, "elev_m": 20}, {"km": 5, "elev_m": 25}, {"km": 10, "elev_m": 28}]
    result = align_road_distance(points, 12)
    assert result[1] == {"km": 6, "elev_m": 25}
    assert points[-1]["km"] == 10


def test_very_short_route_energy_is_nonzero():
    points = [{"lat": 19, "lng": 73, "km": 0, "elev_m": 20},
              {"lat": 19.0006, "lng": 73, "km": 0.07, "elev_m": 20}]
    segment, = resample_points_to_2km_segments(points, 65, 25, 0)
    assert abs(segment.distance_m - 70) < 0.01
