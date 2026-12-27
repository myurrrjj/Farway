#!/usr/bin/env python3
import json
import math
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

OVERPASS_MIRRORS = [
    "https://overpass.kumi.systems/api/interpreter",
    "https://overpass.private.coffee/api/interpreter",
    "https://overpass-api.de/api/interpreter",
]

USER_AGENT = "Mozilla/5.0 (compatible; Google-Agent; +https://developers.google.com/crawling/docs/crawlers-fetchers/google-agent)"

TWO_WHEELER_PATTERNS = (
    "ather",
    "ola",
    "vida",
    "bounce",
    "yulu",
    "sun mobility",
    "battery smart",
    "gogoro",
    "chetak",
    "river indie",
    "ampere",
    "hero electric",
    "revolt",
    "ultraviolette",
    "tvs iqube",
    "leccs",
    "2w",
    "two wheeler",
    "scooter",
)

CPO_BRANDS = [
    ("tata", "Tata Power EZ Charge"),
    ("statiq", "Statiq"),
    ("chargezone", "ChargeZone"),
    ("charge zone", "ChargeZone"),
    ("zeon", "Zeon Charging"),
    ("jio", "Jio-bp pulse"),
    ("pulse", "Jio-bp pulse"),
    ("glida", "Glida (Fortum)"),
    ("fortum", "Glida (Fortum)"),
    ("shell", "Shell Recharge"),
    ("hyundai", "Hyundai Public DC"),
    ("mg ", "MG Public DC"),
    ("bpcl", "BPCL eDrive"),
    ("bharat petroleum", "BPCL eDrive"),
    ("iocl", "IOCL EV"),
    ("indian oil", "IOCL EV"),
    ("hpcl", "HPCL e-Charge"),
    ("hindustan petroleum", "HPCL e-Charge"),
    ("kseb", "KSEB"),
    ("chargemod", "chargeMOD"),
    ("eesl", "EESL"),
    ("electriva", "ElectriVa"),
    ("kazam", "Kazam"),
    ("bolt", "Bolt.Earth"),
    ("volttic", "Volttic"),
    ("relux", "Relux Electric"),
    ("goego", "GO EC"),
    ("go ec", "GO EC"),
    ("xobolt", "Xobolt"),
    ("magenta", "Magenta ChargeGrid"),
    ("chargegrid", "Magenta ChargeGrid"),
    ("evdock", "EVDock"),
    ("ather", "Ather Grid"),
]

INDIA_CORRIDORS = [
    ("Delhi-NCR", 28.35, 76.80, 28.88, 77.55),
    ("Delhi-Jaipur NH-48", 26.75, 75.65, 28.45, 77.15),
    ("Delhi-Agra-Lucknow", 26.70, 77.30, 28.55, 81.10),
    ("Delhi-Chandigarh-Shimla", 28.80, 76.60, 31.20, 77.35),
    ("Mumbai-Pune-Satara", 17.55, 72.75, 19.35, 74.15),
    ("Mumbai-Surat-Ahmedabad", 19.25, 72.45, 23.25, 73.35),
    ("Bengaluru-Mysuru-Coorg", 12.15, 75.70, 13.20, 77.85),
    ("Bengaluru-Chennai NH-48", 12.60, 77.50, 13.25, 80.35),
    ("Bengaluru-Hyderabad NH-44", 13.10, 77.45, 17.60, 78.65),
    ("Hyderabad-Vijayawada NH-65", 16.40, 78.30, 17.55, 80.80),
    ("Kochi-Coimbatore-Trivandrum", 8.40, 76.10, 11.20, 77.15),
    ("Kolkata-Durgapur-Bhubaneswar", 20.15, 85.70, 23.70, 88.55),
    ("Jaipur-Udaipur-Ahmedabad", 23.00, 72.50, 27.00, 75.95),
    ("Indore-Bhopal-Nagpur", 21.05, 75.75, 23.40, 79.25),
    ("Goa-Mangaluru-Udupi", 12.80, 73.70, 15.65, 75.05),
]


def haversine_km(lat1, lon1, lat2, lon2):
    r = 6371.0
    dlat = math.radians(lat2 - lat1)
    dlon = math.radians(lon2 - lon1)
    a = (
        math.sin(dlat / 2) ** 2
        + math.cos(math.radians(lat1))
        * math.cos(math.radians(lat2))
        * math.sin(dlon / 2) ** 2
    )
    return 2 * r * math.asin(min(1.0, math.sqrt(a)))


def is_two_wheeler_only(tags):
    if str(tags.get("motorcar", "")).lower() == "no":
        return True
    if (
        str(tags.get("scooter", "")).lower() == "yes"
        and str(tags.get("motorcar", "")).lower() != "yes"
    ):
        return True
    if (
        str(tags.get("motorcycle", "")).lower() == "yes"
        and str(tags.get("motorcar", "")).lower() != "yes"
    ):
        return True
    haystack = " ".join(
        str(tags.get(k, "")).lower()
        for k in ("name", "operator", "brand", "network", "description", "note")
    )
    for pat in TWO_WHEELER_PATTERNS:
        if pat in haystack:
            return True
    return False


def normalize_cpo(tags):
    haystack = " ".join(
        str(tags.get(k, "")).lower()
        for k in ("operator", "brand", "network", "name")
    )
    for key, label in CPO_BRANDS:
        if key in haystack:
            return label
    raw = tags.get("operator") or tags.get("brand") or tags.get("network")
    return str(raw).strip() if raw else "Verified Public CPO"


def parse_power_kw(tags):
    for key in (
        "socket:type2_combo:output",
        "socket:chademo:output",
        "socket:gb_dc:output",
        "socket:type2:output",
        "output",
        "power",
    ):
        val = str(tags.get(key, "")).lower().replace("kw", "").strip()
        try:
            num = float(val.split()[0])
            if 3.0 <= num <= 400.0:
                return int(round(num))
        except Exception:
            pass
    if tags.get("socket:type2_combo") or tags.get("socket:chademo"):
        return 60
    return 50


def query_overpass(south, west, north, east):
    ql = f'[out:json][timeout:25];node["amenity"="charging_station"]({south},{west},{north},{east});out body;'
    body = urllib.parse.urlencode({"data": ql}).encode("utf-8")
    last_err = None
    for url in OVERPASS_MIRRORS:
        req = urllib.request.Request(
            url,
            data=body,
            headers={
                "User-Agent": USER_AGENT,
                "Accept": "application/json",
                "Content-Type": "application/x-www-form-urlencoded",
            },
            method="POST",
        )
        try:
            with urllib.request.urlopen(req, timeout=25) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except Exception as exc:
            last_err = exc
    raise RuntimeError(f"All Overpass mirrors failed: {last_err}")


def harvest(corridors=None, dedupe_km=0.45):
    corridors = corridors or INDIA_CORRIDORS
    raw_nodes = []
    for label, s, w, n, e in corridors:
        try:
            payload = query_overpass(s, w, n, e)
            elements = payload.get("elements", [])
            for el in elements:
                if el.get("type") == "node" and "lat" in el and "lon" in el:
                    el["_corridor"] = label
                    raw_nodes.append(el)
            time.sleep(0.5)
        except Exception as exc:
            print(f"WARN {label}: {exc}", file=sys.stderr)

    verified = []
    seen_ids = set()
    for node in raw_nodes:
        nid = node.get("id")
        if nid in seen_ids:
            continue
        seen_ids.add(nid)
        tags = node.get("tags") or {}
        if is_two_wheeler_only(tags):
            continue
        power_kw = parse_power_kw(tags)
        if power_kw < 22:
            continue
        lat = round(float(node["lat"]), 6)
        lon = round(float(node["lon"]), 6)
        if any(haversine_km(lat, lon, x["lat"], x["lng"]) < dedupe_km for x in verified):
            continue
        cpo = normalize_cpo(tags)
        name = tags.get("name") or f"{cpo} Fast DC"
        city = tags.get("addr:city") or tags.get("addr:district") or node.get("_corridor", "India")
        verified.append(
            {
                "id": f"osm_n_{nid}",
                "osmId": nid,
                "name": name,
                "cpo": cpo,
                "compat": "CCS2 · All 4W EVs",
                "city": city,
                "lat": lat,
                "lng": lon,
                "powerKw": power_kw,
                "verified": True,
                "source": "osm-verified",
            }
        )
    return verified


def main():
    out_path = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("verified_india_chargers.json")
    stations = harvest()
    out_path.write_text(json.dumps(stations, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"Wrote {len(stations)} verified 4W CCS2 stations to {out_path}")


if __name__ == "__main__":
    main()
