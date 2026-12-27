# Farway

**Predictive EV highway trip planner, physics-informed ML energy engine, and charging route optimizer for Android, Android Auto, and Python.**

Farway combines longitudinal vehicle physics, LightGBM residual energy modeling, Erlang-C stochastic queueing, and multi-state Dijkstra graph optimization to find the fastest door-to-door highway route for four-wheeler electric vehicles across India.

## Screenshots

| Planner | Chargers | Insights | Garage |
| :---: | :---: | :---: | :---: |
| <img src="assets/screenshots/1.png" width="210" alt="Planner"> | <img src="assets/screenshots/2.png" width="210" alt="Chargers"> | <img src="assets/screenshots/3.png" width="210" alt="Insights"> | <img src="assets/screenshots/4.png" width="210" alt="Garage"> |

## Modeling, ML & Optimization Highlights

- **Physics-Informed Hybrid Residual ML (`backend/core/residual_ml.py`, `backend/core/physics.py`):** Pairs a first-principles longitudinal dynamics model (rolling resistance, aerodynamic drag, SRTM road grade, regenerative braking, payload mass, and thermal battery derating) with a **LightGBM** regressor trained on 10 physical and environmental features (`speed_mps`, `speed_sq`, `grade_ratio`, `headwind_mps`, `ambient_temp_c`, `elevation_m`, `temp_deviation_c`, `battery_kwh`, `mass_kg`, `physics_wh_km`) to predict real-world consumption residuals (`Wh/km`).
- **Real-World Telemetry Pipeline (`backend/core/data_adapters.py`, `backend/scripts/train_on_ved.py`):** Ingests high-frequency Vehicle Energy Dataset (VED) CSV logs, integrates HV battery voltage-current telemetry into 2 km macro-segments, and evaluates MAE/RMSE using leak-free **GroupKFold** cross-validation grouped by trip.
- **Stochastic Queueing & Numerical Charging Integration (`backend/core/queueing.py`, `backend/core/charging.py`):** Models time-varying highway station congestion with an **Erlang-C (M/M/c)** queueing model driven by bimodal morning/evening arrival-rate curves and weekend surge factors, alongside trapezoidal numerical integration (`numpy.trapezoid`) of piecewise CC-CV DC fast-charging taper curves.
- **Multi-State Graph Optimization (`backend/core/optimizer.py`):** Solves a joint `(station, SoC)` Dijkstra shortest-path problem that trades off driving time, nonlinear charging taper above 80% SoC, predicted queue waits, and highway detours while honoring arrival reserve constraints.
- **Geospatial Charger ETL (`backend/scripts/harvest_verified_chargers.py`, `backend/core/india_chargers.py`):** Harvests, normalizes, and spatially deduplicates 4W CCS2 highway charging stations across OpenStreetMap Overpass (3-mirror failover), OpenChargeMap, and BEE EV-Yatra schemas while excluding 2-wheeler and 3-wheeler chargers.

## Mobile & Automotive Highlights

- **Standalone Native Android App:** Built in Kotlin and Jetpack Compose with Material 3 Expressive UI, `osmdroid` interactive maps, and an on-device Kotlin port of the physics, queueing, and Dijkstra engine so the app runs without requiring a local server.
- **28 Indian EV Profiles & 209 Verified CCS2 Hubs:** Ships with calibrated specs across Tata, MG, Mahindra, Hyundai, Kia, BYD, Citroen, Volvo, and BMW models plus 209 verified 4W CCS2 highway hubs enriched with live Overpass discovery.
- **Active Navigation Cockpit & Simulation:** Live GPS tracking with SoC drift and off-corridor replan triggers, voice guidance, manual live SoC calibration, speed-controlled route simulation, and one-tap charger outage rerouting.
- **Native Android Auto Support:** Built-in `CarAppService` (`VoltRouteCarService`) syncs planned charging stops directly to Android Auto head units.

## Repository Architecture

```text
Farway/
├── app/                                      # Native Android + Android Auto app (Kotlin / Compose)
│   └── src/main/kotlin/in/dtu/voltroute/
│       ├── MainActivity.kt                   # Edge-to-edge activity host & permissions
│       ├── VoltRouteCarService.kt            # Android Auto CarAppService
│       ├── data/VoltRouteModels.kt           # Domain models, presets & catalog repository
│       ├── engine/VoltRouteEngine.kt         # On-device physics, CC-CV taper & Dijkstra solver
│       ├── network/LiveHighwayClient.kt      # Direct Ktor clients (OSRM, Open-Meteo, Photon, Overpass)
│       ├── location/HighwayGpsTracker.kt     # Fused GPS monitor with SoC drift & deviation triggers
│       ├── theme/ExpressiveTheme.kt          # Material 3 Expressive color tokens, type & capsule slider
│       └── ui/                               # StateFlow store, Planner, Cockpit, Chargers, Insights & Garage
├── backend/                                  # Python Data Science, ML & FastAPI modeling backend
│   ├── main.py                               # FastAPI inference & trip-planning REST service
│   ├── core/
│   │   ├── physics.py                        # Longitudinal EV dynamics & thermal derating
│   │   ├── residual_ml.py                    # LightGBM hybrid residual energy model
│   │   ├── charging.py                       # CC-CV charging curve & trapezoidal integration
│   │   ├── queueing.py                       # Time-of-day arrival forecast & Erlang-C (M/M/c) queue model
│   │   ├── optimizer.py                      # Multi-state (station, SoC) Dijkstra optimizer
│   │   ├── live_routing.py                   # OSRM geometry alignment & 2 km elevation resampling
│   │   ├── data_adapters.py                  # VED telemetry macro-segmenter & OCM station normalizer
│   │   └── india_chargers.py                 # Pan-India highway backbone & spatial deduplication
│   ├── scripts/
│   │   ├── train_on_ved.py                   # GroupKFold LightGBM training pipeline on VED telemetry
│   │   └── harvest_verified_chargers.py      # 3-mirror Overpass 4W CCS2 charger ETL script
│   └── tests/test_pipeline.py                # Automated pytest suite for physics, ML, ETL & API
├── assets/screenshots/                       # App screenshots (1.png - 4.png)
├── Dockerfile                                # Containerized FastAPI deployment
└── render.yaml                               # Render deployment blueprint
```

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Data Science & ML (Python)** | Python 3, LightGBM, scikit-learn, NumPy, SciPy, Pandas, FastAPI, Pydantic v2, Uvicorn, HTTPX, Pytest |
| **Android & Automotive** | Kotlin 2.5.0, Jetpack Compose (BOM 2025.04.00), Material 3 (1.5.0), osmdroid 6.1.20, Ktor OkHttp 3.1.2, Android for Cars App Library 1.8.0 |
| **Live Geospatial APIs** | OSRM (routing), Esri ArcGIS (map tiles), Open-Meteo (weather & elevation), Photon & Nominatim (geocoding), OpenStreetMap Overpass (chargers) |
| **Build & Deployment** | Gradle 9.9.4, AGP 9.5.3 (`compileSdk 37`, `minSdk 26`, JDK 17), Docker, Render |

## Getting Started

### Android App

1. Clone the repository:

```bash
git clone https://github.com/myurrrjj/Farway.git
cd Farway
```

2. Open the project in **Android Studio** with JDK 17 configured.
3. Let Gradle sync and run `:app` on a physical Android device or emulator (API 26+).
4. *(Optional)* Connect the Android Auto Desktop Head Unit (DHU) over ADB to test `VoltRouteCarService`.

### Python ML & FastAPI Backend

1. Create a virtual environment and install dependencies:

```bash
python3 -m venv .venv
source .venv/bin/activate
pip install -r backend/requirements.txt
```

2. Run the FastAPI server locally:

```bash
uvicorn backend.main:app --reload --port 8000
```

3. Train and evaluate the LightGBM residual model on a local VED telemetry CSV directory:

```bash
python3 -m backend.scripts.train_on_ved --ved-dir /path/to/ved_csvs
```

## Testing

Run the Python modeling, ETL, and API test suite:

```bash
pytest backend/tests/test_pipeline.py
```

Run the Android and Android Auto unit tests:

```bash
./gradlew testDebugUnitTest
```