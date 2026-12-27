from __future__ import annotations
import json
import math
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

import httpx

from .physics import SegmentInput

USER_AGENT = "VoltRoute/27.0 (EV trip planner, DTU)"
CACHE_PATH = Path(__file__).resolve().parent.parent / "data" / "real_corridors_cache.json"

def haversine_km(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    r = 6371.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp = math.radians(lat2 - lat1)
    dl = math.radians(lon2 - lon1)
    a = math.sin(dp / 2.0) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2.0) ** 2
    return 2.0 * r * math.asin(math.sqrt(min(1.0, max(0.0, a))))

def align_road_distance(points: List[Dict[str, float]], distance_km: float) -> List[Dict[str, float]]:
    if not points or not math.isfinite(distance_km) or distance_km <= 0 or points[-1]["km"] <= 0:
        raise ValueError("A road route must have a positive length")
    scaled = [{**p, "km": p["km"] / points[-1]["km"] * distance_km} for p in points]
    scaled[-1]["km"] = distance_km
    return scaled


def load_cached_corridors() -> Dict[str, Any]:
    if CACHE_PATH.exists():
        routes = json.loads(CACHE_PATH.read_text())
        for route in routes.values():
            route["points"] = align_road_distance(route["points"], route["osrm_distance_km"])
        return routes
    return {}

def fetch_live_osrm_and_elevation(
    origin: Tuple[float, float],
    dest: Tuple[float, float],
    timeout_s: float = 8.0,
) -> Dict[str, Any]:
    headers = {"User-Agent": USER_AGENT}
    olat, olng = origin
    dlat, dlng = dest

    with httpx.Client(headers=headers, timeout=timeout_s) as client:
        r_osrm = client.get(
            f"https://router.project-osrm.org/route/v1/driving/{olng},{olat};{dlng},{dlat}"
            "?overview=simplified&geometries=geojson&steps=true"
        )
        r_osrm.raise_for_status()
        route = r_osrm.json()["routes"][0]
        coords = route["geometry"]["coordinates"]

        step = max(1, len(coords) // 45)
        sampled = coords[::step]
        if sampled[-1] != coords[-1]:
            sampled.append(coords[-1])

        lats = ",".join(f"{c[1]:.5f}" for c in sampled)
        lons = ",".join(f"{c[0]:.5f}" for c in sampled)
        r_elev = client.get(f"https://api.open-meteo.com/v1/elevation?latitude={lats}&longitude={lons}")
        r_elev.raise_for_status()
        elevs = r_elev.json()["elevation"]

        n_wx = min(6, len(sampled))
        wx_indices = [round(i * (len(sampled) - 1) / max(1, n_wx - 1)) for i in range(n_wx)]
        wx_lats = ",".join(f"{sampled[idx][1]:.4f}" for idx in wx_indices)
        wx_lons = ",".join(f"{sampled[idx][0]:.4f}" for idx in wx_indices)
        r_wx = client.get(
            f"https://api.open-meteo.com/v1/forecast?latitude={wx_lats}&longitude={wx_lons}"
            "&current=temperature_2m,wind_speed_10m"
        )
        route_temps: List[float] = []
        route_winds: List[float] = []
        if r_wx.status_code == 200:
            raw_wx = r_wx.json()
            for item in (raw_wx if isinstance(raw_wx, list) else [raw_wx]):
                cur = item.get("current", {})
                route_temps.append(float(cur.get("temperature_2m", 30.0)))
                route_winds.append(float(cur.get("wind_speed_10m", 7.2)))
        wx = {
            "temperature_2m": round(sum(route_temps) / len(route_temps), 1) if route_temps else 30.0,
            "wind_speed_10m": round(sum(route_winds) / len(route_winds), 1) if route_winds else 7.2,
            "route_temp_profile_c": route_temps or [30.0],
        }

    points: List[Dict[str, float]] = []
    cum_km = 0.0
    for idx, (c, el) in enumerate(zip(sampled, elevs)):
        if idx > 0:
            cum_km += haversine_km(sampled[idx - 1][1], sampled[idx - 1][0], c[1], c[0])
        points.append({
            "lat": round(float(c[1]), 5),
            "lng": round(float(c[0]), 5),
            "elev_m": round(float(el), 1),
            "km": round(cum_km, 2),
        })

    road_km = round(route["distance"] / 1000.0, 2)
    points = align_road_distance(points, road_km)
    return {
        "source": "live_osrm_open_meteo",
        "osrm_distance_km": road_km,
        "osrm_duration_min": round(route["duration"] / 60.0, 1),
        "live_temp_c": float(wx.get("temperature_2m", 30.0)),
        "route_temp_profile_c": wx.get("route_temp_profile_c", [float(wx.get("temperature_2m", 30.0))]),
        "live_wind_mps": round(float(wx.get("wind_speed_10m", 7.2)) / 3.6, 2),
        "points": points,
    }

def resample_points_to_2km_segments(
    points: List[Dict[str, float]],
    cruise_speed_kmh: float,
    ambient_temp_c: float,
    headwind_mps: float,
    segment_km: float = 2.0,
    temp_profile_c: Optional[List[float]] = None,
    traffic_factor: float = 1.0,
) -> List[SegmentInput]:
    if len(points) < 2:
        return []
    total_km = points[-1]["km"]
    if total_km <= 0:
        return []

    def interp(km: float) -> Tuple[float, float, float]:
        for i in range(len(points) - 1):
            if points[i]["km"] <= km <= points[i + 1]["km"]:
                span = max(1e-6, points[i + 1]["km"] - points[i]["km"])
                f = (km - points[i]["km"]) / span
                lat = points[i]["lat"] + f * (points[i + 1]["lat"] - points[i]["lat"])
                lng = points[i]["lng"] + f * (points[i + 1]["lng"] - points[i]["lng"])
                el = points[i]["elev_m"] + f * (points[i + 1]["elev_m"] - points[i]["elev_m"])
                return lat, lng, el
        last = points[-1]
        return last["lat"], last["lng"], last["elev_m"]

    if not math.isfinite(segment_km) or segment_km <= 0:
        raise ValueError("Segment length must be positive")
    n_segs = max(1, int(round(total_km / segment_km)))
    d_km = total_km / n_segs
    speed_mps = max(5.0, cruise_speed_kmh / 3.6)
    segments: List[SegmentInput] = []

    for idx in range(n_segs):
        lat1, lng1, el1 = interp(idx * d_km)
        lat2, lng2, el2 = interp((idx + 1) * d_km)
        grade_ratio = (el2 - el1) / (d_km * 1000.0)
        seg_temp = ambient_temp_c
        if temp_profile_c and len(temp_profile_c) >= 2:
            pos = (idx / max(1, n_segs - 1)) * (len(temp_profile_c) - 1)
            lo = int(math.floor(pos))
            hi = min(len(temp_profile_c) - 1, lo + 1)
            seg_temp = temp_profile_c[lo] + (pos - lo) * (temp_profile_c[hi] - temp_profile_c[lo])
        eff_speed_mps = max(5.0, speed_mps / max(0.5, traffic_factor))
        segments.append(
            SegmentInput(
                index=idx,
                distance_m=d_km * 1000.0,
                speed_mps=eff_speed_mps,
                grade_ratio=grade_ratio,
                headwind_mps=headwind_mps,
                ambient_temp_c=seg_temp,
                elevation_m=0.5 * (el1 + el2),
                lat=0.5 * (lat1 + lat2),
                lng=0.5 * (lng1 + lng2),
            )
        )
    return segments

def build_ev_navigation_maneuvers(
    origin_name: str,
    dest_name: str,
    total_km: float,
    charging_legs: List[Dict[str, Any]],
    osrm_steps: List[Dict[str, Any]] | None = None,
) -> List[Dict[str, Any]]:
    maneuvers: List[Dict[str, Any]] = [
        {
            "km": 0.0,
            "type": "depart",
            "instruction": f"Depart {origin_name} toward {dest_name}",
            "road_name": "Highway Corridor",
            "is_charging_stop": False,
        }
    ]
    if osrm_steps:
        cum_km = 0.0
        for st in osrm_steps[:16]:
            dist_km = round(float(st.get("distance", 0.0)) / 1000.0, 1)
            m = st.get("maneuver", {})
            m_type = m.get("type", "continue")
            mod = m.get("modifier", "")
            road = st.get("name") or "National Highway"
            if dist_km >= 2.0 and m_type not in ("depart", "arrive"):
                action = f"{m_type.title()} {mod}".strip()
                maneuvers.append({
                    "km": round(cum_km, 1),
                    "type": mod or m_type,
                    "instruction": f"{action} onto {road}",
                    "road_name": road,
                    "is_charging_stop": False,
                })
            cum_km += dist_km
    for leg in charging_legs:
        stop_km = round(float(leg.get("station_km", total_km * 0.5)), 1)
        st_name = leg.get("station_name") or "Fast Charging Hub"
        arr_s = int(round(float(leg.get("arrival_soc_pct", 20))))
        dep_s = int(round(float(leg.get("depart_soc_pct", 70))))
        maneuvers.append({
            "km": stop_km,
            "type": "charge",
            "instruction": f"Stop & charge at {st_name} ({arr_s}% → {dep_s}%)",
            "road_name": st_name,
            "is_charging_stop": True,
        })
    maneuvers.append({
        "km": round(float(total_km), 1),
        "type": "arrive",
        "instruction": f"Arrive at {dest_name}",
        "road_name": dest_name,
        "is_charging_stop": False,
    })
    maneuvers.sort(key=lambda x: x["km"])
    return maneuvers
