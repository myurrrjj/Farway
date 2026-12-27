from __future__ import annotations
import math
import os
import re
from typing import Any, Dict, List, Optional, Tuple

import httpx

from .live_routing import USER_AGENT, haversine_km

PAN_INDIA_NH_BACKBONE: List[Dict[str, Any]] = [

    {"id": "nh48_gurugram", "name": "ChargeZone Charging Station (Sec 18, Gurugram)", "lat": 28.4560, "lng": 77.0290, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.6, "base_lambda": 3.4, "detour_min": 3.0, "uptime_score": 0.95, "source": "nh_backbone", "gmaps_place_id": "ChIJh0vFiU4ZDTkRhqdtY5HvCmE", "gmaps_query": "ChargeZone Charging Station, Sector 18, Sarhol, Gurugram, Haryana 122015", "source": "Google Verified"},
    {"id": "nh48_neemrana", "name": "Neemrana Highway Hub", "lat": 28.0008, "lng": 76.4275, "ports": 1, "max_kw": 50.0, "mu_per_hr": 1.5, "base_lambda": 1.15, "detour_min": 2.0, "uptime_score": 0.72, "source": "nh_backbone"},
    {"id": "nh48_behror", "name": "ChargeZone Charging Station (Highway Xpress, Behror)", "lat": 27.8936, "lng": 76.3125, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 2.6, "detour_min": 4.0, "uptime_score": 0.96, "source": "nh_backbone", "gmaps_place_id": "ChIJV8-vEWNRbTkRsmjwnF4Q7fg", "gmaps_query": "ChargeZone Charging Station, Hotel Highway Xpress, NH 8, Sherpur, Behror, Rajasthan 301701", "source": "Google Verified"},
    {"id": "nh48_kotputli", "name": "Statiq x Tata.ev Charging Station (Highway King, Shahpura)", "lat": 27.7055, "lng": 76.1910, "ports": 3, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 2.2, "detour_min": 5.0, "uptime_score": 0.93, "source": "nh_backbone", "gmaps_place_id": "ChIJI3U2aGUTbTkRpOGri_rGGrQ", "gmaps_query": "Statiq x Tata.ev Charging Station, Hotel Highway King, Shahpura, Rajasthan 303119", "source": "Google Verified"},
    {"id": "nh48_jaipur_out", "name": "Tata Power Charging Station (Shree Karni Motors, Jaipur)", "lat": 26.8650, "lng": 75.7400, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.8, "detour_min": 4.0, "uptime_score": 0.94, "source": "nh_backbone", "gmaps_place_id": "ChIJefXy5UCzbTkR90B1X9260cg", "gmaps_query": "Tata Power Charging Station, Shree Karni Motors, Jhotwara, Jaipur, Rajasthan 302012", "source": "Google Verified"},
    {"id": "nh48_kishangarh", "name": "Kishangarh Highway Plaza DC", "lat": 26.5740, "lng": 74.8660, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.9, "detour_min": 3.0, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh48_bhilwara", "name": "Bhilwara Express Fast DC", "lat": 25.3407, "lng": 74.6313, "ports": 2, "max_kw": 60.0, "mu_per_hr": 1.6, "base_lambda": 1.5, "detour_min": 3.5, "uptime_score": 0.90, "source": "nh_backbone"},
    {"id": "nh48_udaipur", "name": "ChargeZone Charging Station (Wada Dheekli, Udaipur)", "lat": 24.5854, "lng": 73.7125, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.3, "detour_min": 4.0, "uptime_score": 0.95, "source": "Google Verified", "gmaps_place_id": "ChIJXXELip3mZzkRxAZiVQfSKUQ", "gmaps_query": "ChargeZone Charging Station, Plot No 5/6/7/8/9/10, Wada, Dheekli, Udaipur, Rajasthan 313001"},
    {"id": "nh48_himmatnagar", "name": "Himmatnagar NH-48 Fast DC", "lat": 23.5969, "lng": 72.9630, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.8, "detour_min": 3.0, "uptime_score": 0.92, "source": "nh_backbone"},
    {"id": "nh48_ahmedabad", "name": "ChargeZone x TATA.ev MegaCharger (Bodakdev SG Hwy, Ahmedabad)", "lat": 23.0225, "lng": 72.5714, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.2, "base_lambda": 4.0, "detour_min": 4.0, "uptime_score": 0.97, "source": "Google Verified", "gmaps_place_id": "ChIJcyGNDiKbXjkRX_gsd26VgW8", "gmaps_query": "ChargeZone x TATA.ev MegaCharger, Bodakdev, SG Highway, Ahmedabad, Gujarat 380059"},
    {"id": "nh48_vadodara", "name": "ChargeZone x TATA.ev MegaCharger (L&T Knowledge City, Vadodara)", "lat": 22.3072, "lng": 73.1812, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.6, "detour_min": 3.0, "uptime_score": 0.95, "source": "nh_backbone", "gmaps_place_id": "ChIJpbsla4jFXzkR-rIfeop0x8o", "gmaps_query": "ChargeZone x TATA.ev MegaCharger, L&T Knowledge City, NH 8, Vadodara, Gujarat 390019", "source": "Google Verified"},
    {"id": "nh48_bharuch", "name": "ChargeZone x TATA.ev MegaCharger (Shreenath Food Hub, Karjan)", "lat": 21.7051, "lng": 72.9959, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 2.0, "detour_min": 3.0, "uptime_score": 0.93, "source": "Google Verified", "gmaps_place_id": "ChIJ6xBEDQDtXzkRMZqheaf8ICo", "gmaps_query": "ChargeZone x TATA.ev MegaCharger, Shreenath Food Hub, NH 64, Karjan, Gujarat 391244"},
    {"id": "nh48_surat", "name": "ChargeZone x TATA.ev MegaCharger (Hotel Rangoli, Vesma NH-48)", "lat": 21.2690, "lng": 72.9590, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.8, "detour_min": 3.5, "uptime_score": 0.95, "source": "Google Verified", "gmaps_place_id": "ChIJVx2h9E1Z4DsR01d2E7aE3yk", "gmaps_query": "ChargeZone x TATA.ev MegaCharger, NH 48, Hotel Rangoli, Vesma, Gujarat 396475"},
    {"id": "nh48_vapi", "name": "ChargeZone x TATA.ev MegaCharger (Imran Nagar, Vapi NH-48)", "lat": 20.3893, "lng": 72.9106, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 2.2, "detour_min": 3.0, "uptime_score": 0.92, "source": "Google Verified", "gmaps_place_id": "ChIJhZX3MevP4DsRYWBMfrhR1fg", "gmaps_query": "ChargeZone x TATA.ev MegaCharger, NH 48, Imran Nagar, Vapi, Gujarat 396191"},
    {"id": "nh48_manor", "name": "Manor NH-48 Food Mall DC", "lat": 19.7260, "lng": 72.9050, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.5, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},

    {"id": "mpe_khalapur", "name": "ChargeZone x TATA.ev MegaCharger (Khalapur Food Mall)", "lat": 18.8310, "lng": 73.2890, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.2, "base_lambda": 3.8, "detour_min": 2.0, "uptime_score": 0.97, "source": "nh_backbone", "gmaps_place_id": "ChIJ-ZMBBAAH6DsRO6jeBYGbYK0", "gmaps_query": "ChargeZone x TATA.ev MegaCharger, Khalapur Food Mall, Mumbai - Pune Expy, Maharashtra 410203", "source": "Google Verified"},
    {"id": "mpe_lonavala", "name": "ChargeZone x TATA.ev MegaCharger (Mapro Garden, Lonavala)", "lat": 18.7557, "lng": 73.4091, "ports": 1, "max_kw": 50.0, "mu_per_hr": 1.5, "base_lambda": 1.4, "detour_min": 3.0, "uptime_score": 0.74, "source": "nh_backbone", "gmaps_place_id": "ChIJvaQNawAB6DsR8b0mnwyHiMM", "gmaps_query": "ChargeZone x TATA.ev MegaCharger, Mapro Garden, Valvan, Lonavala, Maharashtra 410403", "source": "Google Verified"},
    {"id": "mpe_talegaon", "name": "Talegaon Tollway Fast DC", "lat": 18.7350, "lng": 73.6750, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.4, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh48_satara", "name": "ChargeZone x TATA.ev MegaCharger (Sai Park Inn, Surur NH-48)", "lat": 17.6805, "lng": 74.0183, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 2.1, "detour_min": 3.0, "uptime_score": 0.94, "source": "Google Verified", "gmaps_place_id": "ChIJ1Yb0qsVbwjsRpbFH6ITNF1A", "gmaps_query": "ChargeZone x TATA.ev MegaCharger, Pune - Satara Rd, Hotel Sai Park Inn, Surur, Maharashtra 415517"},
    {"id": "nh48_kolhapur", "name": "Kolhapur Shiroli EV Hub", "lat": 16.7050, "lng": 74.2433, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.3, "detour_min": 3.0, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh48_belagavi", "name": "Belagavi Bypass Fast DC", "lat": 15.8497, "lng": 74.4977, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.9, "detour_min": 3.0, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh48_hubballi", "name": "Hubballi Gabbur EV Hub", "lat": 15.3647, "lng": 75.1240, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.2, "detour_min": 3.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh48_chitradurga", "name": "Zeon Charging Station (Paakashala NH-48, Chitradurga)", "lat": 14.236, "lng": 76.392, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.0, "detour_min": 2.5, "uptime_score": 0.95, "source": "Google Verified", "gmaps_place_id": "ChIJOxoADDx1ujsR0z_M0ajwNJ4", "gmaps_query": "Zeon Charging Station, Paakashala, NH 48, Gonur, Chitradurga, Karnataka 577517"},
    {"id": "nh48_tumakuru", "name": "Tumakuru Sira Road DC Hub", "lat": 13.3379, "lng": 77.1173, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.5, "detour_min": 3.0, "uptime_score": 0.95, "source": "nh_backbone"},

    {"id": "nh44_panipat", "name": "Statiq x TATA.ev MegaCharger (Haveli, GT Rd Murthal–Panipat)", "lat": 29.3900, "lng": 76.9700, "ports": 1, "max_kw": 50.0, "mu_per_hr": 1.5, "base_lambda": 1.1, "detour_min": 2.0, "uptime_score": 0.74, "source": "Google Verified", "gmaps_place_id": "ChIJt8iPktS2DTkRuSjnNlhHC7c", "gmaps_query": "Statiq x TATA.ev MegaCharger Charging Station, Haveli Restaurant, GT Rd, Sonipat, Haryana 131039"},
    {"id": "nh44_karnal", "name": "Statiq Charging Station (Neelkanth Star, NH-44 Karnal)", "lat": 29.6860, "lng": 76.9890, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 4.1, "detour_min": 3.0, "uptime_score": 0.98, "source": "Google Verified", "gmaps_place_id": "ChIJncHO2rJ3DjkRcpsvIKu9si8", "gmaps_query": "Statiq Charging Station, NH 44, in front of Neelkanth Star Karnal, Gharunda, Haryana 132037", "source": "Google Verified"},
    {"id": "nh44_ambala", "name": "Tata Power Charging Station (Altruist Citi Plaza, Ambala)", "lat": 30.3800, "lng": 76.7800, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.6, "base_lambda": 2.4, "detour_min": 3.5, "uptime_score": 0.94, "source": "Google Verified", "gmaps_place_id": "ChIJv5gwMADJDzkRxAkZPQqBY1A", "gmaps_query": "Tata Power Charging Station, Altruist Citi Plaza, Patti Mehar, Ambala, Haryana 134003"},
    {"id": "yex_jewar", "name": "Jio-bp pulse Charging Station (Tappal, Yamuna Expy)", "lat": 28.1300, "lng": 77.5500, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.65, "base_lambda": 2.4, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone", "gmaps_place_id": "ChIJoVZ26S1LczkRGEtL9SL-bmM", "gmaps_query": "Jio-bp pulse Charging Station, Tappal, Kurana, Uttar Pradesh 202165", "source": "Google Verified"},
    {"id": "yex_mathura", "name": "Tata Power Charging Station (Arruwa Banger, Yamuna Expy)", "lat": 27.5032, "lng": 77.6535, "ports": 1, "max_kw": 50.0, "mu_per_hr": 1.5, "base_lambda": 1.2, "detour_min": 3.0, "uptime_score": 0.71, "source": "nh_backbone", "gmaps_place_id": "ChIJ5RfUZn9vczkRAhLA3bgMF9k", "gmaps_query": "Tata Power Charging Station, Arruwa Banger, Yamuna Expy, Uttar Pradesh 281204", "source": "Google Verified"},

    {"id": "nh275_bidadi", "name": "Bidadi Express EV Plaza", "lat": 12.7972, "lng": 77.3860, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.5, "detour_min": 2.5, "uptime_score": 0.96, "source": "nh_backbone"},
    {"id": "nh275_maddur", "name": "Maddur Highway Fast DC", "lat": 12.5842, "lng": 77.0445, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 2.7, "detour_min": 2.5, "uptime_score": 0.96, "source": "nh_backbone"},
    {"id": "nh275_mandya", "name": "Mandya Single-Gun Stop", "lat": 12.5218, "lng": 76.8951, "ports": 1, "max_kw": 50.0, "mu_per_hr": 1.5, "base_lambda": 1.2, "detour_min": 3.0, "uptime_score": 0.73, "source": "nh_backbone"},
    {"id": "nh48_krishnagiri", "name": "Krishnagiri Highway Hub DC", "lat": 12.5186, "lng": 78.2137, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 3.2, "detour_min": 3.0, "uptime_score": 0.97, "source": "nh_backbone"},
    {"id": "nh48_vellore", "name": "Vellore Bypass FastCharge", "lat": 12.9165, "lng": 79.1325, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.4, "detour_min": 3.0, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh48_kanchipuram", "name": "Kanchipuram Tollway DC", "lat": 12.8342, "lng": 79.7036, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 2.0, "detour_min": 3.0, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh65_choutuppal", "name": "Choutuppal Highway DC", "lat": 17.2512, "lng": 78.8965, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.9, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh65_suryapet", "name": "Suryapet 7-FoodCourt EV Hub", "lat": 17.1415, "lng": 79.6236, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 3.0, "detour_min": 2.5, "uptime_score": 0.97, "source": "nh_backbone"},
    {"id": "nh65_kodad", "name": "Kodad Single-Gun Charger", "lat": 16.9985, "lng": 79.9631, "ports": 1, "max_kw": 50.0, "mu_per_hr": 1.5, "base_lambda": 1.1, "detour_min": 2.5, "uptime_score": 0.72, "source": "nh_backbone"},
    {"id": "nh44_kurnool", "name": "Kurnool NH-44 Fast DC", "lat": 15.8281, "lng": 78.0373, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.2, "detour_min": 3.0, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh44_anantapur", "name": "Anantapur Highway EV Plaza", "lat": 14.6819, "lng": 77.6006, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.1, "detour_min": 3.0, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh32_tindivanam", "name": "Tindivanam ECR/NH-32 DC", "lat": 12.2350, "lng": 79.6530, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.8, "detour_min": 3.0, "uptime_score": 0.93, "source": "nh_backbone"},

    {"id": "ne4_sohna", "name": "Sohna NE-4 Wayside DC Hub", "lat": 28.2480, "lng": 77.0650, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 2.4, "detour_min": 2.0, "uptime_score": 0.96, "source": "nh_backbone"},
    {"id": "ne4_dausa", "name": "ChargeZone x VinFast EV Charging Station (Dausa)", "lat": 26.8910, "lng": 76.3350, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 2.1, "detour_min": 2.0, "uptime_score": 0.95, "source": "nh_backbone", "gmaps_place_id": "ChIJM-fKbACNbTkRN5e2gqzDSvE", "gmaps_query": "ChargeZone x VinFast EV Charging Station, Seera Ki Dhani, Dausa, Rajasthan 303303", "source": "Google Verified"},
    {"id": "ne4_sawaimadhopur", "name": "Sawai Madhopur NE-4 Wayside DC", "lat": 26.0173, "lng": 76.3426, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.8, "detour_min": 2.0, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh52_tonk", "name": "Tonk NH-52 Highway Fast DC", "lat": 26.1664, "lng": 75.7885, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.6, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh52_kota", "name": "Kota Bypass Statiq DC Hub", "lat": 25.1825, "lng": 75.8391, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 2.2, "detour_min": 3.0, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "ne4_ratlam", "name": "Ratlam NE-4 Highway Plaza DC", "lat": 23.3315, "lng": 75.0367, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 2.0, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "ne4_dahod", "name": "Dahod Gujarat Border Fast DC", "lat": 22.8397, "lng": 74.2531, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.9, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh48_chittorgarh", "name": "ChargeZone x TATA.ev MegaCharger (Chitrakoot, Chittorgarh)", "lat": 24.8887, "lng": 74.6269, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 2.1, "detour_min": 3.0, "uptime_score": 0.96, "source": "Google Verified", "gmaps_place_id": "ChIJQb-LrWwgZjkR3M-PKHJ_OhY", "gmaps_query": "ChargeZone x TATA.ev MegaCharger, Chitrakoot Resorts, Diamond Circle NH 76-79, Chittorgarh, Rajasthan 312025"},
    {"id": "nh48_shamlaji", "name": "ChargeZone x TATA.ev MegaCharger (Shamlaji NH-48)", "lat": 23.6889, "lng": 73.3852, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 2.2, "detour_min": 2.5, "uptime_score": 0.96, "source": "Google Verified", "gmaps_place_id": "ChIJCf94CZmNXTkRKiU06maVwqI", "gmaps_query": "ChargeZone x TATA.ev MegaCharger, Ahmedabad - Udaipur Hwy, Shamlaji, Gujarat 383250"},
    {"id": "nh48_ghodbunder", "name": "Ghodbunder Xpress Inn Mega DC", "lat": 19.2610, "lng": 72.9670, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 2.9, "detour_min": 3.0, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh52_jhalawar", "name": "Jhalawar NH-52 Midway DC", "lat": 24.5973, "lng": 76.1610, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.5, "detour_min": 2.5, "uptime_score": 0.92, "source": "nh_backbone"},
    {"id": "nh52_biaora", "name": "Biaora NH-46/52 Junction DC", "lat": 23.9080, "lng": 76.9120, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.9, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh52_dewas", "name": "Dewas Bypass Tata Power DC", "lat": 22.9676, "lng": 76.0534, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.2, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh52_indore", "name": "BPCL Fast Charging Station (Scheme 54 AB Rd, Indore)", "lat": 22.7196, "lng": 75.8577, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.2, "base_lambda": 3.4, "detour_min": 3.0, "uptime_score": 0.97, "source": "Google Verified", "gmaps_place_id": "ChIJGZo-hFb9YjkRLjvsjY-oLKU", "gmaps_query": "BPCL Charging Station, Scheme No 54, AB Rd, Indore, Madhya Pradesh 452010"},
    {"id": "nh52_khalghat", "name": "Khalghat Narmada NH-52 DC", "lat": 22.1590, "lng": 75.4480, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.8, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh52_sendhwa", "name": "Sendhwa MP-MH Border Fast DC", "lat": 21.6820, "lng": 75.0980, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.0, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh52_dhule", "name": "Dhule NH-52/60 Highway Hub DC", "lat": 20.9042, "lng": 74.7749, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 2.3, "detour_min": 3.0, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh60_malegaon", "name": "Malegaon NH-60 Express DC", "lat": 20.5579, "lng": 74.5287, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.9, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh60_nashik", "name": "ChargeZone Charging Station (AIMA House, MIDC Ambad, Nashik)", "lat": 19.9517, "lng": 73.7541, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 2.6, "detour_min": 3.0, "uptime_score": 0.95, "source": "Google Verified", "gmaps_place_id": "ChIJU9s6a2ft3TsRBNXEzPUJ-bU", "gmaps_query": "ChargeZone Charging Station, AIMA House, MIDC Ambad, Nashik, Maharashtra 422010"},
    {"id": "nh60_sangamner", "name": "Sangamner Pune-Nashik Hwy DC", "lat": 19.5761, "lng": 74.2070, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.0, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh60_rajgurunagar", "name": "Rajgurunagar TATA.ev Mega DC", "lat": 18.8520, "lng": 73.8840, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 2.4, "detour_min": 2.5, "uptime_score": 0.96, "source": "nh_backbone"},
    {"id": "nh60_ahmednagar", "name": "Ahmednagar Anand Mega DC", "lat": 19.0948, "lng": 74.7480, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 2.2, "detour_min": 3.0, "uptime_score": 0.95, "source": "nh_backbone"},

    {"id": "nh44_srinagar", "name": "Srinagar Pantha Chowk EV Hub", "lat": 34.0410, "lng": 74.8880, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.5, "detour_min": 3.0, "uptime_score": 0.92, "source": "nh_backbone"},
    {"id": "nh44_qazigund", "name": "Qazigund Banihal Tunnel DC", "lat": 33.5910, "lng": 75.1640, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.4, "detour_min": 2.5, "uptime_score": 0.92, "source": "nh_backbone"},
    {"id": "nh44_udhampur", "name": "Udhampur NH-44 Highway DC", "lat": 32.9160, "lng": 75.1416, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.7, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh44_jammu", "name": "Jammu Kunjwani Bypass DC Hub", "lat": 32.6880, "lng": 74.8720, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.1, "detour_min": 3.0, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh44_pathankot", "name": "Pathankot NH-44 FastCharge", "lat": 32.2643, "lng": 75.6421, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.9, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh44_jalandhar", "name": "Jalandhar Haveli NH-44 DC Hub", "lat": 31.2810, "lng": 75.6420, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 3.1, "detour_min": 2.5, "uptime_score": 0.97, "source": "nh_backbone"},
    {"id": "nh44_ludhiana", "name": "ChargeZone x TATA.ev MegaCharger (Sahnewal, Ludhiana)", "lat": 30.8020, "lng": 76.0210, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 2.6, "detour_min": 2.5, "uptime_score": 0.96, "source": "nh_backbone", "gmaps_place_id": "ChIJIxaqMI91EDkRxhRgshtiG7Q", "gmaps_query": "ChargeZone x TATA.ev MegaCharger, Grand Trunk Rd, Sahnewal, Ludhiana, Punjab 141120", "source": "Google Verified"},
    {"id": "nh44_agra", "name": "Agra Taj Express Plaza DC", "lat": 27.1767, "lng": 78.0081, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.5, "detour_min": 3.0, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh44_gwalior", "name": "Gwalior NH-44 Bypass Fast DC", "lat": 26.2183, "lng": 78.1828, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.1, "detour_min": 3.0, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh46_shivpuri", "name": "Shivpuri NH-46 Highway DC", "lat": 25.4235, "lng": 77.6610, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.6, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh46_guna", "name": "Guna NH-46 Bypass Fast DC", "lat": 24.6470, "lng": 77.3110, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.6, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh44_jhansi", "name": "Jhansi NH-44 Toll Plaza DC", "lat": 25.4484, "lng": 78.5685, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.9, "detour_min": 3.0, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh44_lalitpur", "name": "Lalitpur NH-44 Highway DC", "lat": 24.6910, "lng": 78.4130, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.5, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh44_sagar", "name": "Sagar NH-44 Express DC Hub", "lat": 23.8388, "lng": 78.7378, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.8, "detour_min": 3.0, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh44_narsinghpur", "name": "Narsinghpur NH-44 Midway DC", "lat": 22.9465, "lng": 79.1930, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.6, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh44_seoni", "name": "Seoni Pench NH-44 Fast DC", "lat": 22.0869, "lng": 79.5435, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.8, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh44_nagpur", "name": "Nagpur Jamtha NH-44 Mega DC", "lat": 21.0280, "lng": 79.0510, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.2, "base_lambda": 3.0, "detour_min": 3.0, "uptime_score": 0.97, "source": "nh_backbone"},
    {"id": "nh44_hinganghat", "name": "Hinganghat NH-44 Express DC", "lat": 20.5506, "lng": 78.8410, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.6, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh44_adilabad", "name": "Adilabad Telangana Gate DC", "lat": 19.6641, "lng": 78.5320, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.8, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh44_nirmal", "name": "Nirmal NH-44 Food Plaza DC", "lat": 19.0964, "lng": 78.3430, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.9, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh44_kamareddy", "name": "Kamareddy NH-44 Fast DC", "lat": 18.3202, "lng": 78.3420, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.0, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh44_hyderabad", "name": "Hyderabad ORR Shamshabad DC", "lat": 17.2403, "lng": 78.4294, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.2, "base_lambda": 3.5, "detour_min": 3.0, "uptime_score": 0.97, "source": "nh_backbone"},
    {"id": "nh44_jadcherla", "name": "Jadcherla NH-44 Highway DC", "lat": 16.7620, "lng": 78.1380, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.0, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh44_chikkaballapur", "name": "Chikkaballapur Nandi Mega DC", "lat": 13.4355, "lng": 77.7315, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 2.5, "detour_min": 2.5, "uptime_score": 0.96, "source": "nh_backbone"},
    {"id": "nh44_hosur", "name": "Hosur Zeon FastCharge Hub", "lat": 12.7409, "lng": 77.8253, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 3.2, "detour_min": 2.5, "uptime_score": 0.97, "source": "nh_backbone"},
    {"id": "nh44_dharmapuri", "name": "Dharmapuri NH-44 Zeon DC", "lat": 12.1211, "lng": 78.1582, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.1, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh44_salem", "name": "Salem Omalur TATA.ev Mega DC", "lat": 11.7410, "lng": 78.0460, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 2.9, "detour_min": 2.5, "uptime_score": 0.97, "source": "nh_backbone"},
    {"id": "nh44_karur", "name": "Karur NH-44 Zeon Fast DC", "lat": 10.9601, "lng": 78.0766, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.1, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh44_dindigul", "name": "Dindigul Bypass Zeon DC", "lat": 10.3673, "lng": 77.9803, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.0, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh44_madurai", "name": "Zeon Charging Station (Hotel Temple City NH-44, Madurai)", "lat": 9.752, "lng": 77.961, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 2.7, "detour_min": 2.5, "uptime_score": 0.97, "source": "Google Verified", "gmaps_place_id": "ChIJjR36u8TVADsRoTuv-_HUBeg", "gmaps_query": "Zeon Charging Station, Hotel Temple City, NH 44, Sivarakottai, Madurai, Tamil Nadu 625706"},
    {"id": "nh44_tirunelveli", "name": "Tirunelveli NH-44 Zeon DC", "lat": 8.7139, "lng": 77.7567, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.9, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh44_kanyakumari", "name": "Kanyakumari Cape EV Fast DC", "lat": 8.0883, "lng": 77.5385, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.8, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},

    {"id": "nh19_kanpur", "name": "Kanpur Bypass Express DC", "lat": 26.4499, "lng": 80.3319, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.2, "detour_min": 3.0, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh19_prayagraj", "name": "Prayagraj Kokhraj NH-19 DC", "lat": 25.5680, "lng": 81.4640, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.0, "detour_min": 3.0, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh19_varanasi", "name": "Varanasi Ring Road Fast DC", "lat": 25.3176, "lng": 82.9739, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.3, "detour_min": 3.0, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh19_sasaram", "name": "Sasaram NH-19 Highway DC", "lat": 24.9490, "lng": 84.0310, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.6, "detour_min": 2.5, "uptime_score": 0.92, "source": "nh_backbone"},
    {"id": "nh19_dhanbad", "name": "Dhanbad Gobindpur NH-19 DC", "lat": 23.8360, "lng": 86.5170, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.9, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh19_durgapur", "name": "Durgapur Express Plaza DC", "lat": 23.5204, "lng": 87.3119, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.1, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh16_kharagpur", "name": "Kharagpur NH-16 FastCharge", "lat": 22.3460, "lng": 87.2320, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.0, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh16_balasore", "name": "Balasore NH-16 Highway DC", "lat": 21.4934, "lng": 86.9135, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.7, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh16_bhubaneswar", "name": "Bhubaneswar Pahala Mega DC", "lat": 20.3360, "lng": 85.8840, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 2.8, "detour_min": 2.5, "uptime_score": 0.96, "source": "nh_backbone"},
    {"id": "nh16_berhampur", "name": "Berhampur NH-16 Fast DC", "lat": 19.3150, "lng": 84.7941, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.7, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh16_visakhapatnam", "name": "Visakhapatnam Anakapalle DC", "lat": 17.6913, "lng": 83.0039, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 2.5, "detour_min": 2.5, "uptime_score": 0.96, "source": "nh_backbone"},
    {"id": "nh16_rajahmundry", "name": "Rajahmundry Diwancheruvu DC", "lat": 17.0430, "lng": 81.8380, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.1, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh16_vijayawada", "name": "Vijayawada Autonagar Mega DC", "lat": 16.5062, "lng": 80.6480, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 3.0, "detour_min": 2.5, "uptime_score": 0.97, "source": "nh_backbone"},
    {"id": "nh16_ongole", "name": "Ongole NH-16 Bypass Fast DC", "lat": 15.5057, "lng": 80.0499, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.0, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh16_nellore", "name": "Nellore NH-16 Zeon Fast DC", "lat": 14.4426, "lng": 79.9865, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.1, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},

    {"id": "nh52_mandsaur", "name": "Mandsaur Neemuch Hwy DC Hub", "lat": 24.0734, "lng": 75.0679, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.7, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh52_agar_malwa", "name": "Agar Malwa NH-552G Fast DC", "lat": 23.7115, "lng": 76.0150, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.5, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh52_ujjain", "name": "Ujjain Mahakal Bypass DC Hub", "lat": 23.1765, "lng": 75.7885, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 2.2, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh52_sangrur", "name": "Sangrur Patiala NH-7/52 DC", "lat": 30.2458, "lng": 75.8421, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.7, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh152d_hisar", "name": "Hisar NH-9/152D Express DC", "lat": 29.1492, "lng": 75.7217, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.8, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh152d_rohtak", "name": "Rohtak NH-9 Bypass Fast DC", "lat": 28.8955, "lng": 76.6066, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 2.0, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh46_bhopal", "name": "Bhopal Kolar Bypass Mega DC", "lat": 23.2599, "lng": 77.4126, "ports": 6, "max_kw": 120.0, "mu_per_hr": 2.1, "base_lambda": 2.8, "detour_min": 3.0, "uptime_score": 0.96, "source": "nh_backbone"},
    {"id": "nh46_betul", "name": "Betul NH-46 Satpura Fast DC", "lat": 21.9006, "lng": 77.8961, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.6, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh53_akola", "name": "Akola NH-53 Samruddhi DC", "lat": 20.7002, "lng": 77.0082, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.8, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh161_washim", "name": "Washim NH-161 Express DC", "lat": 20.1119, "lng": 77.1313, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.5, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh161_nanded", "name": "Nanded Bypass FastCharge DC", "lat": 19.1383, "lng": 77.3210, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.9, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh361_latur", "name": "Latur NH-361 Highway Fast DC", "lat": 18.4088, "lng": 76.5604, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.8, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh152d_narnaul", "name": "Narnaul NH-152D Trans-Haryana DC", "lat": 28.0444, "lng": 76.1083, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 2.0, "detour_min": 2.0, "uptime_score": 0.96, "source": "nh_backbone"},
    {"id": "nh53_khamgaon", "name": "Khamgaon NH-53 Bypass DC", "lat": 20.7096, "lng": 76.5665, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.7, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh65_solapur", "name": "ChargeZone Charging Station (Hotel Nisarg, Solapur)", "lat": 17.716, "lng": 75.815, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 2.2, "detour_min": 2.5, "uptime_score": 0.95, "source": "Google Verified", "gmaps_place_id": "ChIJVYf9bADNxTsRm0QisGWKR2o", "gmaps_query": "ChargeZone Charging Station, Pune - Solapur Rd, Hotel Nisarg, Chincholikati, Maharashtra 413255"},
    {"id": "nh150_kalaburagi", "name": "Kalaburagi NH-150 Express DC", "lat": 17.3297, "lng": 76.8343, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.8, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh150_raichur", "name": "Raichur Deccan FastCharge DC", "lat": 16.2120, "lng": 77.3439, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.6, "detour_min": 2.5, "uptime_score": 0.93, "source": "nh_backbone"},
    {"id": "nh44_gooty", "name": "Gooty NH-44 Highway Fast DC", "lat": 15.1180, "lng": 77.6380, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.8, "detour_min": 2.5, "uptime_score": 0.94, "source": "nh_backbone"},
    {"id": "nh44_kovilpatti", "name": "Kovilpatti NH-44 Zeon DC", "lat": 9.1725, "lng": 77.8715, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.8, "detour_min": 2.5, "uptime_score": 0.95, "source": "nh_backbone"},
    {"id": "nh144a_rajouri", "name": "Rajouri Mughal Rd Highway DC", "lat": 33.3780, "lng": 74.3120, "ports": 3, "max_kw": 60.0, "mu_per_hr": 1.7, "base_lambda": 1.4, "detour_min": 3.0, "uptime": 0.92, "source": "Highway Hub (Est.)"},
    {"id": "nh52_sambhajinagar", "name": "Tata Power EZ CHARGE (Hotel Antariksh, Sambhajinagar)", "lat": 19.8390, "lng": 75.2360, "ports": 4, "max_kw": 120.0, "mu_per_hr": 2.0, "base_lambda": 2.3, "detour_min": 3.0, "uptime": 0.95, "gmaps_place_id": "ChIJp8jAMQuZ2zsR5INtYdlsWDw", "gmaps_query": "Tata Power EZ CHARGE Charging Station, Hotel Antariksh, Waluj, Chhatrapati Sambhajinagar, Maharashtra 431136", "source": "Google Verified"},
    {"id": "nh52_beed", "name": "Beed NH-52 Highway Fast DC", "lat": 18.9890, "lng": 75.7560, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.7, "detour_min": 2.5, "uptime": 0.94, "source": "Highway Hub (Est.)"},
    {"id": "nh52_dharashiv", "name": "Dharashiv (Osmanabad) NH-52 DC", "lat": 18.1860, "lng": 76.0410, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.7, "detour_min": 2.5, "uptime": 0.94, "source": "Highway Hub (Est.)"},
    {"id": "nh50_vijayapura", "name": "Vijayapura NH-50 Express DC", "lat": 16.8300, "lng": 75.7100, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.8, "detour_min": 2.5, "uptime": 0.94, "source": "Highway Hub (Est.)"},
    {"id": "nh50_kushtagi", "name": "Kushtagi NH-50 Midway Fast DC", "lat": 15.7580, "lng": 76.1920, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.6, "detour_min": 2.5, "uptime": 0.93, "source": "Highway Hub (Est.)"},
    {"id": "nh50_hospet", "name": "Tata Power Charging Station (Anand Vihar NH-50, Hospet)", "lat": 15.1450, "lng": 76.3820, "ports": 4, "max_kw": 60.0, "mu_per_hr": 1.8, "base_lambda": 1.9, "detour_min": 2.5, "uptime": 0.95, "gmaps_place_id": "ChIJbRNJZgCrsDsRxjX-ivFvpXs", "gmaps_query": "Tata Power Charging Station, NH50, Hulikere, Karnataka 583218", "source": "Google Verified"},
]

def _parse_kw(val: Any, default_kw: float = 50.0) -> float:
    if val is None:
        return default_kw
    m = re.search(r"(\d+(?:\.\d+)?)", str(val))
    return float(m.group(1)) if m else default_kw

def normalize_osm_overpass_element(el: Dict[str, Any]) -> Optional[Dict[str, Any]]:
    lat = el.get("lat") or (el.get("center") or {}).get("lat")
    lng = el.get("lon") or (el.get("center") or {}).get("lon")
    if lat is None or lng is None:
        return None
    tags = el.get("tags") or {}
    name = tags.get("name") or tags.get("operator") or tags.get("brand") or "OSM EV Charging Hub"
    raw_out = (
        tags.get("socket:type2_combo:output")
        or tags.get("socket:chademo:output")
        or tags.get("maxpower")
        or tags.get("output")
    )
    has_dc_socket = bool(tags.get("socket:type2_combo") or tags.get("socket:chademo"))
    if raw_out is not None:
        kw = _parse_kw(raw_out, default_kw=0.0)
        if kw < 22.0:
            return None
    elif tags.get("socket:type2") and not has_dc_socket:
        return None
    else:
        kw = 50.0
    cap_raw = tags.get("capacity") or tags.get("socket:type2_combo") or "2"
    ports = max(1, int(_parse_kw(cap_raw, default_kw=2.0)))
    return {
        "id": f"osm_{el.get('id', 'node')}",
        "name": str(name)[:48],
        "lat": round(float(lat), 5),
        "lng": round(float(lng), 5),
        "ports": min(12, ports),
        "max_kw": max(25.0, min(240.0, kw)),
        "mu_per_hr": 1.8 if kw >= 60 else 1.5,
        "base_lambda": 2.0 if ports >= 2 else 1.1,
        "detour_min": 3.5,
        "uptime_score": 0.92 if ports >= 2 else 0.74,
        "source": "osm_overpass",
    }

def normalize_bee_evyatra_record(rec: Dict[str, Any]) -> Optional[Dict[str, Any]]:
    try:
        lat = float(rec["lat"])
        lng = float(rec["lng"])
    except (KeyError, TypeError, ValueError):
        return None
    kw = _parse_kw(rec.get("capacity_kw"), default_kw=50.0)
    if kw < 22.0:
        return None
    ports = max(1, int(rec.get("no_of_guns") or 2))
    cpo = rec.get("cpo_name") or ""
    title = rec.get("station_name") or f"{cpo} Fast Charger".strip() or "BEE Public EV Hub"
    return {
        "id": f"bee_{rec.get('id', abs(hash((title, lat, lng))) % 100000)}",
        "name": str(title)[:48],
        "lat": round(lat, 5),
        "lng": round(lng, 5),
        "ports": ports,
        "max_kw": kw,
        "mu_per_hr": 1.8 if kw >= 60 else 1.5,
        "base_lambda": 2.2 if ports >= 2 else 1.1,
        "detour_min": 3.5,
        "uptime_score": 0.93 if ports >= 2 else 0.75,
        "source": "bee_ev_yatra",
    }

def deduplicate_chargers(stations: List[Dict[str, Any]], merge_radius_km: float = 0.35) -> List[Dict[str, Any]]:
    merged: List[Dict[str, Any]] = []
    for st in stations:
        found = None
        for existing in merged:
            if haversine_km(st["lat"], st["lng"], existing["lat"], existing["lng"]) <= merge_radius_km:
                found = existing
                break
        if found is None:
            copy = dict(st)
            copy["sources"] = [st.get("source", "unknown")]
            merged.append(copy)
        else:
            found["ports"] = max(found["ports"], st["ports"])
            found["max_kw"] = max(found["max_kw"], st["max_kw"])
            found["uptime_score"] = max(found["uptime_score"], st["uptime_score"])
            src = st.get("source", "unknown")
            if src not in found["sources"]:
                found["sources"].append(src)
    return merged

def fetch_overpass_chargers_for_bbox(
    min_lat: float,
    min_lng: float,
    max_lat: float,
    max_lng: float,
    timeout_s: float = 8.0,
) -> List[Dict[str, Any]]:
    ql = (
        f"[out:json][timeout:10];"
        f'(node["amenity"="charging_station"]({min_lat:.4f},{min_lng:.4f},{max_lat:.4f},{max_lng:.4f});'
        f'way["amenity"="charging_station"]({min_lat:.4f},{min_lng:.4f},{max_lat:.4f},{max_lng:.4f}););'
        f"out center 80;"
    )
    headers = {"User-Agent": USER_AGENT, "Accept": "application/json"}
    with httpx.Client(headers=headers, timeout=timeout_s) as client:
        r = client.post("https://overpass-api.de/api/interpreter", data={"data": ql})
        r.raise_for_status()
        elements = r.json().get("elements", [])
    out = []
    for el in elements:
        norm = normalize_osm_overpass_element(el)
        if norm:
            out.append(norm)
    return out

def fetch_ocm_chargers_for_bbox(
    min_lat: float,
    min_lng: float,
    max_lat: float,
    max_lng: float,
    timeout_s: float = 8.0,
) -> List[Dict[str, Any]]:
    api_key = os.getenv("OCM_API_KEY", "").strip()
    if not api_key:
        return []
    url = (
        "https://api.openchargemap.io/v3/poi/"
        f"?output=json&countrycode=IN&boundingbox=({min_lat:.4f},{min_lng:.4f}),({max_lat:.4f},{max_lng:.4f})"
        "&minpowerkw=25&maxresults=80&compact=true&verbose=false"
    )
    headers = {"User-Agent": USER_AGENT, "X-API-Key": api_key}
    with httpx.Client(headers=headers, timeout=timeout_s) as client:
        r = client.get(url)
        r.raise_for_status()
        items = r.json()
    out = []
    for raw in items:
        addr = raw.get("AddressInfo") or {}
        conns = raw.get("Connections") or []
        dc = [c for c in conns if (c.get("PowerKW") or 0) >= 25]
        if not dc:
            continue
        max_kw = max(float(c.get("PowerKW") or 50) for c in dc)
        ports = sum(max(1, int(c.get("Quantity") or 1)) for c in dc)
        out.append({
            "id": f"ocm_{raw.get('ID')}",
            "name": str(addr.get("Title", "OpenChargeMap DC Hub"))[:48],
            "lat": round(float(addr.get("Latitude", 0.0)), 5),
            "lng": round(float(addr.get("Longitude", 0.0)), 5),
            "ports": ports,
            "max_kw": max_kw,
            "mu_per_hr": 1.8 if max_kw >= 60 else 1.5,
            "base_lambda": 2.1 if ports >= 2 else 1.1,
            "detour_min": 3.5,
            "uptime_score": 0.94 if ports >= 2 else 0.75,
            "source": "openchargemap",
        })
    return out

def _point_to_segment_projection(
    lat: float, lng: float, p1: Dict[str, float], p2: Dict[str, float]
) -> Tuple[float, float]:
    cos_lat = max(0.2, math.cos(math.radians(0.5 * (p1["lat"] + p2["lat"]))))
    ax, ay = p1["lng"] * cos_lat, p1["lat"]
    bx, by = p2["lng"] * cos_lat, p2["lat"]
    px, py = lng * cos_lat, lat
    dx, dy = bx - ax, by - ay
    denom = dx * dx + dy * dy
    t = 0.0 if denom < 1e-12 else max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / denom))
    proj_lat = p1["lat"] + t * (p2["lat"] - p1["lat"])
    proj_lng = p1["lng"] + t * (p2["lng"] - p1["lng"])
    return haversine_km(lat, lng, proj_lat, proj_lng), p1["km"] + t * (p2["km"] - p1["km"])

def project_chargers_onto_route(
    route_points: List[Dict[str, float]],
    candidates: List[Dict[str, Any]],
    max_detour_km: float = 14.0,
) -> List[Dict[str, Any]]:
    if len(route_points) < 2:
        return []
    total_km = route_points[-1]["km"]
    projected: List[Dict[str, Any]] = []

    for st in candidates:
        best_dist = float("inf")
        best_km = 0.0
        for i in range(len(route_points) - 1):
            d, pk = _point_to_segment_projection(st["lat"], st["lng"], route_points[i], route_points[i + 1])
            if d < best_dist:
                best_dist = d
                best_km = pk
        if best_dist <= max_detour_km and 12.0 <= best_km <= max(15.0, total_km - 12.0):
            copy = dict(st)
            copy["km"] = round(best_km, 1)
            copy["detour_km"] = round(best_dist, 1)
            copy["detour_min"] = round(max(st.get("detour_min", 2.5), best_dist * 1.6), 1)
            projected.append(copy)

    projected.sort(key=lambda x: x["km"])
    return projected

def fetch_overpass_chargers_for_route(
    route_points: List[Dict[str, float]],
    radius_m: int = 18000,
    timeout_s: float = 10.0,
) -> List[Dict[str, Any]]:
    if len(route_points) < 2:
        return []
    n_pts = len(route_points)
    total_km = route_points[-1]["km"]

    n_samples = max(4, min(10, int(total_km // 180) + 3))
    idxs = sorted({int(round(i * (n_pts - 1) / (n_samples - 1))) for i in range(n_samples)})
    clauses = []
    for idx in idxs:
        lat, lng = route_points[idx]["lat"], route_points[idx]["lng"]
        clauses.append(f'node["amenity"="charging_station"](around:{radius_m},{lat:.4f},{lng:.4f});')
        clauses.append(f'way["amenity"="charging_station"](around:{radius_m},{lat:.4f},{lng:.4f});')
    ql = f"[out:json][timeout:12];({''.join(clauses)});out center 160;"
    headers = {"User-Agent": USER_AGENT, "Accept": "application/json"}
    with httpx.Client(headers=headers, timeout=timeout_s) as client:
        r = client.post("https://overpass-api.de/api/interpreter", data={"data": ql})
        r.raise_for_status()
        elements = r.json().get("elements", [])
    out = []
    for el in elements:
        norm = normalize_osm_overpass_element(el)
        if norm:
            out.append(norm)
    return out

def collect_chargers_along_route(
    route_points: List[Dict[str, float]],
    use_live_sources: bool = False,
    max_detour_km: float = 14.0,
) -> Tuple[List[Dict[str, Any]], List[str]]:
    lats = [p["lat"] for p in route_points]
    lngs = [p["lng"] for p in route_points]
    pad = 0.15
    min_lat, max_lat = min(lats) - pad, max(lats) + pad
    min_lng, max_lng = min(lngs) - pad, max(lngs) + pad

    pool: List[Dict[str, Any]] = list(PAN_INDIA_NH_BACKBONE)
    sources_used = ["nh_backbone"]

    if use_live_sources:
        try:
            osm = fetch_overpass_chargers_for_route(route_points)
            if osm:
                pool.extend(osm)
                sources_used.append("osm_overpass")
        except Exception:
            pass
        try:
            ocm = fetch_ocm_chargers_for_bbox(min_lat, min_lng, max_lat, max_lng)
            if ocm:
                pool.extend(ocm)
                sources_used.append("openchargemap")
        except Exception:
            pass

    deduped = deduplicate_chargers(pool)
    eff_detour = max(max_detour_km, 18.0 if use_live_sources else (120.0 if route_points[-1]["km"] > 700 else 32.0))
    projected = project_chargers_onto_route(route_points, deduped, max_detour_km=eff_detour)
    return projected, sources_used

def build_google_maps_directions_url(
    origin_name: str,
    dest_name: str,
    stops: List[Dict[str, Any]],
) -> str:
    from urllib.parse import quote_plus

    def _wp_for_stop(st: Dict[str, Any]) -> Tuple[str, Optional[str]]:
        pid = st.get("gmaps_place_id") or st.get("placeId")
        gq = st.get("gmaps_query") or st.get("gmapsQuery")
        if pid and gq:
            return gq, pid
        if st.get("source") == "OSM Live":
            return f"{float(st['lat']):.5f},{float(st['lng']):.5f}", None
        town = str(st.get("name", "")).split()[0]
        return f"EV Charging Station, {town}, India", None

    origin_q = f"{origin_name}, India" if "india" not in origin_name.lower() else origin_name
    dest_q = f"{dest_name}, India" if "india" not in dest_name.lower() else dest_name
    url = (
        f"https://www.google.com/maps/dir/?api=1"
        f"&origin={quote_plus(origin_q)}&destination={quote_plus(dest_q)}&travelmode=driving"
    )
    if stops:
        wps, pids = [], []
        for s in stops:
            wp, pid = _wp_for_stop(s)
            wps.append(wp)
            pids.append(pid)
        url += f"&waypoints={quote_plus('|'.join(wps))}"
        if all(pids):
            url += f"&waypoint_place_ids={quote_plus('|'.join(pids))}"
    return url
