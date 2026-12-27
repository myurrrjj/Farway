package `in`.dtu.voltroute.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.Immutable
import com.google.android.gms.location.LocationServices
import `in`.dtu.voltroute.data.*
import `in`.dtu.voltroute.engine.LiveRouteBundle
import `in`.dtu.voltroute.engine.PlannerParams
import `in`.dtu.voltroute.engine.VoltRouteEngine
import `in`.dtu.voltroute.haptics.TactileCue
import `in`.dtu.voltroute.haptics.TactileEngine
import `in`.dtu.voltroute.location.HighwayGpsTracker
import `in`.dtu.voltroute.network.LiveHighwayClient
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

enum class NavMode { IDLE, SIMULATING, LIVE_GPS }

@Immutable
data class VoltRouteUiState(
    val activeTab: DriverTab = DriverTab.NAVIGATE,
    val darkTheme: Boolean = false,
    val mapLayer: MapLayerMode = MapLayerMode.STREET,
    val showTrafficOverlay: Boolean = true,
    val origin: PlacePoint = PresetRoutes.ALL.first().origin,
    val destination: PlacePoint = PresetRoutes.ALL.first().destination,
    val selectedPresetId: String? = PresetRoutes.ALL.first().id,
    val vehicles: List<EvVehicle> = emptyList(),
    val garageVehicleIds: List<String> = emptyList(),
    val selectedVehicleId: String = "nexon_ev_lr",
    val startSoc: Float = 80f,
    val minReserveSoc: Float = 15f,
    val cruiseSpeed: Float = 88f,
    val drivingStylePct: Float = 100f,
    val autoJudgeEnabled: Boolean = false,
    val passengerCount: Int = 1,
    val luggageKg: Float = 0f,
    val manualTempC: Float? = null,
    val trafficMode: TrafficMode = TrafficMode.AUTO,
    val avoidSingleGun: Boolean = true,
    val isRoundTrip: Boolean = false,
    val offlineStationIds: Set<String> = emptySet(),
    val loading: Boolean = false,
    val refreshingChargers: Boolean = false,
    val plan: TripPlanResult? = null,
    val liveStationCount: Int = 0,
    val errorMsg: String? = null,
    val searchResults: List<PlacePoint> = emptyList(),
    val searchingPlaces: Boolean = false,
    val navMode: NavMode = NavMode.IDLE,
    val simPaused: Boolean = false,
    val simSpeedMultiplier: Float = 1f,
    val navProgressKm: Double = 0.0,
    val navLiveSocPct: Double = 80.0,
    val navManualSocOverride: Boolean = false,
    val navCurrentSpeedKmh: Double = 0.0,
    val navPuckCoord: GeoCoord? = null,
    val navBannerInstruction: String = "",
    val navBannerRoad: String = "",
    val navNextManeuverDistKm: Double = 0.0,
    val navChargingActiveStop: ChargingStopPlan? = null,
    val voiceMuted: Boolean = false,
    val followPuck: Boolean = true
) {
    val selectedVehicle: EvVehicle
        get() = vehicles.firstOrNull { it.id == selectedVehicleId }
            ?: vehicles.firstOrNull()
            ?: EvVehicle("nexon_ev_lr", "Tata", "Nexon.ev LR", "Tata Nexon.ev LR", 40.5, 1400.0, 0.33, 2.42, 0.011, 0.88, 0.62, 1.1, 30.0)

    val effectiveAmbientTempC: Double
        get() = manualTempC?.toDouble() ?: plan?.ambientTempC ?: 28.0
}

class VoltRouteStateHolder(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val repo = CatalogRepository(context)
    private val liveClient = LiveHighwayClient()
    private val gpsTracker = HighwayGpsTracker(context)
    private val prefs = context.getSharedPreferences("voltroute_prefs", Context.MODE_PRIVATE)
    private val carPrefs = context.getSharedPreferences("trip", Context.MODE_PRIVATE)

    private var tts: TextToSpeech? = null
    private var builtInStations: List<ChargingStation> = emptyList()
    private var liveOverpassStations: List<ChargingStation> = emptyList()
    private var lastRouteBundle: LiveRouteBundle? = null
    private var planJob: Job? = null
    private var searchJob: Job? = null
    private var simJob: Job? = null

    private val _uiState = MutableStateFlow(VoltRouteUiState())
    val uiState: StateFlow<VoltRouteUiState> = _uiState.asStateFlow()

    init {
        val loadedVehicles = repo.loadVehicles()
        builtInStations = repo.loadVerifiedStations()
        val defaultGarage = listOf("nexon_ev_lr", "windsor_ev", "mg_zs_ev", "mahindra_be_6")
            .filter { id -> loadedVehicles.any { it.id == id } }
            .ifEmpty { loadedVehicles.take(4).map { it.id } }
        val savedGarage = prefs.getString("garage_ids", null)
            ?.split(",")
            ?.filter { id -> loadedVehicles.any { it.id == id } }
            ?.ifEmpty { defaultGarage } ?: defaultGarage
        val savedVehicleId = prefs.getString("vehicle_id", null)
            ?.takeIf { id -> loadedVehicles.any { it.id == id } }
            ?: savedGarage.firstOrNull()
            ?: loadedVehicles.firstOrNull()?.id
            ?: "nexon_ev_lr"
        val savedDark = prefs.getBoolean("dark_theme", false)

        _uiState.update {
            it.copy(
                vehicles = loadedVehicles,
                garageVehicleIds = savedGarage,
                selectedVehicleId = savedVehicleId,
                darkTheme = savedDark,
                liveStationCount = builtInStations.size
            )
        }

        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("en", "IN")
            }
        }

        planCurrentRoute(refetchGeometry = true)
    }

    fun selectTab(tab: DriverTab) {
        if (_uiState.value.activeTab == tab) return
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleDarkTheme() {
        val next = !_uiState.value.darkTheme
        prefs.edit().putBoolean("dark_theme", next).apply()
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update {
            it.copy(
                darkTheme = next,
                mapLayer = if (next) MapLayerMode.DARK else if (it.mapLayer == MapLayerMode.DARK) MapLayerMode.STREET else it.mapLayer
            )
        }
    }

    fun cycleMapLayer() {
        val order = MapLayerMode.entries
        val next = order[(order.indexOf(_uiState.value.mapLayer) + 1) % order.size]
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update { it.copy(mapLayer = next) }
    }

    fun toggleTrafficOverlay() {
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update { it.copy(showTrafficOverlay = !it.showTrafficOverlay) }
    }

    fun selectPreset(preset: PresetRoute) {
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update {
            it.copy(
                origin = preset.origin,
                destination = preset.destination,
                selectedPresetId = preset.id,
                offlineStationIds = emptySet()
            )
        }
        planCurrentRoute(refetchGeometry = true)
    }

    fun setOrigin(place: PlacePoint) {
        TactileEngine.trigger(TactileCue.CONFIRM)
        _uiState.update { it.copy(origin = place, selectedPresetId = null, searchResults = emptyList()) }
        planCurrentRoute(refetchGeometry = true)
    }

    fun setDestination(place: PlacePoint) {
        TactileEngine.trigger(TactileCue.CONFIRM)
        _uiState.update { it.copy(destination = place, selectedPresetId = null, searchResults = emptyList()) }
        planCurrentRoute(refetchGeometry = true)
    }

    fun swapEndpoints() {
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update {
            it.copy(origin = it.destination, destination = it.origin, selectedPresetId = null)
        }
        planCurrentRoute(refetchGeometry = true)
    }

    fun searchPlaces(query: String) {
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update { it.copy(searchResults = emptyList(), searchingPlaces = false) }
            return
        }
        searchJob = scope.launch {
            _uiState.update { it.copy(searchingPlaces = true) }
            delay(250)
            val hits = liveClient.searchPlaces(query)
            _uiState.update { it.copy(searchResults = hits, searchingPlaces = false) }
        }
    }

    @SuppressLint("MissingPermission")
    fun useCurrentLocationAsOrigin() {
        val fused = LocationServices.getFusedLocationProviderClient(context)
        runCatching {
            fused.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) {
                    scope.launch {
                        val place = liveClient.reverseGeocode(loc.latitude, loc.longitude)
                        setOrigin(place)
                    }
                } else {
                    _uiState.update { it.copy(errorMsg = "Enable GPS location permission to use My Location") }
                }
            }
        }
    }

    fun toggleRoundTrip() {
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update { it.copy(isRoundTrip = !it.isRoundTrip) }
        planCurrentRoute(refetchGeometry = false)
    }

    fun updateStartSoc(soc: Float) {
        val rounded = soc.roundToInt().coerceIn(15, 100).toFloat()
        if (rounded != _uiState.value.startSoc) TactileEngine.trigger(TactileCue.TICK)
        _uiState.update { it.copy(startSoc = rounded) }
        planCurrentRoute(refetchGeometry = false)
    }

    fun selectVehicle(vehicleId: String) {
        prefs.edit().putString("vehicle_id", vehicleId).apply()
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update { state ->
            val updatedGarage = if (vehicleId in state.garageVehicleIds) state.garageVehicleIds else state.garageVehicleIds + vehicleId
            prefs.edit().putString("garage_ids", updatedGarage.joinToString(",")).apply()
            state.copy(selectedVehicleId = vehicleId, garageVehicleIds = updatedGarage)
        }
        planCurrentRoute(refetchGeometry = false)
    }

    fun addVehicleToGarage(vehicleId: String) {
        selectVehicle(vehicleId)
    }

    fun removeVehicleFromGarage(vehicleId: String) {
        val current = _uiState.value.garageVehicleIds
        if (current.size <= 1) return
        val next = current.filterNot { it == vehicleId }
        val nextSel = if (_uiState.value.selectedVehicleId == vehicleId) next.first() else _uiState.value.selectedVehicleId
        prefs.edit().putString("garage_ids", next.joinToString(",")).putString("vehicle_id", nextSel).apply()
        _uiState.update { it.copy(garageVehicleIds = next, selectedVehicleId = nextSel) }
        planCurrentRoute(refetchGeometry = false)
    }

    fun updateCruiseSpeed(speed: Float) {
        _uiState.update { it.copy(cruiseSpeed = speed.roundToInt().coerceIn(70, 115).toFloat()) }
        planCurrentRoute(refetchGeometry = false)
    }

    fun updateMinReserveSoc(reserve: Float) {
        _uiState.update { it.copy(minReserveSoc = reserve.roundToInt().coerceIn(10, 25).toFloat()) }
        planCurrentRoute(refetchGeometry = false)
    }

    fun updateDrivingStyle(pct: Float) {
        _uiState.update { it.copy(drivingStylePct = pct.roundToInt().coerceIn(85, 125).toFloat()) }
        planCurrentRoute(refetchGeometry = false)
    }

    fun toggleAutoJudge() {
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update { it.copy(autoJudgeEnabled = !it.autoJudgeEnabled) }
    }

    fun updatePassengerCount(count: Int) {
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update { it.copy(passengerCount = count.coerceIn(1, 5)) }
        planCurrentRoute(refetchGeometry = false)
    }

    fun updateLuggageKg(kg: Float) {
        _uiState.update { it.copy(luggageKg = kg.roundToInt().coerceIn(0, 150).toFloat()) }
        planCurrentRoute(refetchGeometry = false)
    }

    fun setTrafficMode(mode: TrafficMode) {
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update { it.copy(trafficMode = mode) }
        planCurrentRoute(refetchGeometry = false)
    }

    fun setManualTemp(tempC: Float?) {
        _uiState.update { it.copy(manualTempC = tempC?.roundToInt()?.coerceIn(0, 48)?.toFloat()) }
        planCurrentRoute(refetchGeometry = false)
    }

    fun resetDrivingDefaults() {
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update {
            it.copy(
                cruiseSpeed = 88f,
                minReserveSoc = 15f,
                drivingStylePct = 100f,
                passengerCount = 1,
                luggageKg = 0f,
                manualTempC = null,
                trafficMode = TrafficMode.AUTO,
                autoJudgeEnabled = false,
                avoidSingleGun = true
            )
        }
        planCurrentRoute(refetchGeometry = false)
    }

    fun toggleAvoidSingleGun() {
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update { it.copy(avoidSingleGun = !it.avoidSingleGun) }
        planCurrentRoute(refetchGeometry = false)
    }

    fun toggleStationOffline(stationId: String) {
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update { state ->
            val next = if (stationId in state.offlineStationIds) state.offlineStationIds - stationId else state.offlineStationIds + stationId
            state.copy(offlineStationIds = next)
        }
        planCurrentRoute(refetchGeometry = false)
    }

    fun reportPrimaryStopDown() {
        val stop = _uiState.value.plan?.stops?.firstOrNull() ?: return
        toggleStationOffline(stop.station.id)
    }

    fun resetOfflineStations() {
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update { it.copy(offlineStationIds = emptySet()) }
        planCurrentRoute(refetchGeometry = false)
    }

    fun refreshOverpassChargers() {
        val bundle = lastRouteBundle ?: return
        scope.launch {
            _uiState.update { it.copy(refreshingChargers = true) }
            val liveOsm = liveClient.fetchLiveOverpassChargers(bundle.polyline)
            if (liveOsm.isNotEmpty()) {
                liveOverpassStations = liveOsm
                runOptimizeWithCurrentData(bundle)
            }
            _uiState.update { it.copy(refreshingChargers = false) }
        }
    }

    fun openStationInGoogleMaps(station: ChargingStation) {
        val query = station.gmapsQuery ?: "${station.lat},${station.lng}(${Uri.encode(station.name)})"
        val uri = Uri.parse("geo:${station.lat},${station.lng}?q=${Uri.encode(query)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(intent) }
    }

    fun openFullRouteInGoogleMaps() {
        val plan = _uiState.value.plan ?: return
        val originStr = "${plan.origin.lat},${plan.origin.lng}"
        val destStr = if (plan.isRoundTrip) originStr else "${plan.destination.lat},${plan.destination.lng}"
        val waypointsList = buildList {
            plan.stops.filter { !it.isReturnLeg }.forEach { add("${it.station.lat},${it.station.lng}") }
            if (plan.isRoundTrip) {
                add("${plan.destination.lat},${plan.destination.lng}")
                plan.stops.filter { it.isReturnLeg }.forEach { add("${it.station.lat},${it.station.lng}") }
            }
        }
        val wpParam = if (waypointsList.isNotEmpty()) "&waypoints=${Uri.encode(waypointsList.joinToString("|"))}" else ""
        val url = "https://www.google.com/maps/dir/?api=1&origin=$originStr&destination=$destStr$wpParam&travelmode=driving"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(intent) }
    }

    fun planCurrentRoute(refetchGeometry: Boolean = true) {
        planJob?.cancel()
        val snap = _uiState.value
        planJob = scope.launch {
            if (refetchGeometry || lastRouteBundle == null) {
                _uiState.update { it.copy(loading = true, errorMsg = null) }
                val fetched = liveClient.fetchRouteBundle(snap.origin, snap.destination)
                lastRouteBundle = fetched
                runOptimizeWithCurrentData(fetched)
                launch {
                    val liveOsm = liveClient.fetchLiveOverpassChargers(fetched.polyline)
                    if (liveOsm.isNotEmpty()) {
                        liveOverpassStations = liveOsm
                        runOptimizeWithCurrentData(fetched)
                    }
                }
            } else {
                lastRouteBundle?.let { runOptimizeWithCurrentData(it) }
            }
        }
    }

    private fun runOptimizeWithCurrentData(bundle: LiveRouteBundle) {
        val snap = _uiState.value
        val mergedStations = mergeStations(builtInStations, liveOverpassStations)
        val effectiveTemp = snap.manualTempC?.toDouble() ?: bundle.ambientTempC
        val routeWithTemp = bundle.copy(ambientTempC = effectiveTemp)
        val params = PlannerParams(
            vehicle = snap.selectedVehicle,
            startSocPct = if (snap.navMode != NavMode.IDLE) snap.navLiveSocPct else snap.startSoc.toDouble(),
            minReserveSocPct = snap.minReserveSoc.toDouble(),
            cruiseSpeedKmh = snap.cruiseSpeed.toDouble(),
            drivingStyleMultiplier = snap.drivingStylePct / 100.0,
            passengerCount = snap.passengerCount,
            luggageKg = snap.luggageKg.toDouble(),
            ambientTempC = effectiveTemp,
            rainMm = bundle.rainMm,
            trafficMode = snap.trafficMode,
            avoidSingleGun = snap.avoidSingleGun,
            isRoundTrip = snap.isRoundTrip,
            offlineStationIds = snap.offlineStationIds
        )
        val result = VoltRouteEngine.optimizeTrip(
            origin = snap.origin,
            destination = snap.destination,
            route = routeWithTemp,
            allStations = mergedStations,
            params = params
        )
        syncAndroidAutoSnapshot(result)
        _uiState.update {
            it.copy(
                loading = false,
                plan = result,
                liveStationCount = mergedStations.size,
                errorMsg = null
            )
        }
        TactileEngine.trigger(TactileCue.SUCCESS_TRIAD)
    }

    private fun mergeStations(base: List<ChargingStation>, extra: List<ChargingStation>): List<ChargingStation> {
        if (extra.isEmpty()) return base
        val merged = base.toMutableList()
        for (st in extra) {
            val dup = merged.any { VoltRouteEngine.haversineKm(it.lat, it.lng, st.lat, st.lng) < 0.45 }
            if (!dup) merged.add(st)
        }
        return merged
    }

    private fun syncAndroidAutoSnapshot(plan: TripPlanResult) {
        val arr = JSONArray()
        val stopsToSync = if (plan.stops.isNotEmpty()) {
            plan.stops.map {
                Triple(it.station, "${it.arriveSocPct.roundToInt()}% to ${it.departSocPct.roundToInt()}% · ${it.chargeMin.roundToInt()}m", it.station.maxKw.roundToInt())
            }
        } else {
            plan.corridorChargers.take(6).map {
                Triple(it.station, "${it.station.cpo} · ${it.station.compat}", it.station.maxKw.roundToInt())
            }
        }
        for ((st, detail, kw) in stopsToSync) {
            arr.put(
                JSONObject()
                    .put("name", st.name)
                    .put("lat", st.lat)
                    .put("lng", st.lng)
                    .put("kw", kw)
                    .put("detail", detail)
            )
        }
        val payload = JSONObject().put("stations", arr).toString()
        carPrefs.edit()
            .putString("plan", payload)
            .putLong("updated", System.currentTimeMillis())
            .apply()
    }

    fun startSimulation() {
        val plan = _uiState.value.plan ?: return
        simJob?.cancel()
        gpsTracker.stopTracking()
        val firstStep = plan.steps.firstOrNull()
        _uiState.update {
            it.copy(
                navMode = NavMode.SIMULATING,
                simPaused = false,
                navProgressKm = 0.0,
                navLiveSocPct = it.startSoc.toDouble(),
                navManualSocOverride = false,
                navCurrentSpeedKmh = it.cruiseSpeed.toDouble() / plan.trafficMultiplier,
                navPuckCoord = plan.polyline.firstOrNull(),
                navBannerInstruction = firstStep?.instruction ?: "Continue toward ${plan.destination.name}",
                navBannerRoad = firstStep?.roadName ?: "Highway",
                navNextManeuverDistKm = firstStep?.distanceKm ?: 1.0,
                navChargingActiveStop = null,
                followPuck = true
            )
        }
        speak("Starting simulated trip to ${plan.destination.name}.")
        runSimulationLoop()
    }

    fun startGpsNavigation() {
        val plan = _uiState.value.plan ?: return
        simJob?.cancel()
        gpsTracker.stopTracking()
        val firstStep = plan.steps.firstOrNull()
        _uiState.update {
            it.copy(
                navMode = NavMode.LIVE_GPS,
                simPaused = false,
                navProgressKm = 0.0,
                navLiveSocPct = it.startSoc.toDouble(),
                navManualSocOverride = false,
                navCurrentSpeedKmh = 0.0,
                navPuckCoord = plan.polyline.firstOrNull(),
                navBannerInstruction = firstStep?.instruction ?: "Continue toward ${plan.destination.name}",
                navBannerRoad = firstStep?.roadName ?: "Highway",
                navNextManeuverDistKm = firstStep?.distanceKm ?: 1.0,
                navChargingActiveStop = null,
                followPuck = true
            )
        }
        speak("Live navigation started to ${plan.destination.name}.")
        runCatching {
            gpsTracker.startTracking(
                expectedSocAtKm = { km ->
                    val p = _uiState.value.plan ?: return@startTracking _uiState.value.navLiveSocPct
                    val pt = p.socProfile.minByOrNull { kotlin.math.abs(it.km - km) }
                    pt?.socPct ?: _uiState.value.navLiveSocPct
                },
                liveSocProvider = { _uiState.value.navLiveSocPct },
                minDistToCorridorKm = { lat, lng ->
                    val poly = _uiState.value.plan?.polyline.orEmpty()
                    poly.minOfOrNull { VoltRouteEngine.haversineKm(lat, lng, it.lat, it.lng) } ?: 0.0
                },
                onSnapshot = { snap ->
                    val p = _uiState.value.plan ?: return@startTracking
                    val step = findActiveStep(p, snap.distanceCoveredKm)
                    _uiState.update {
                        it.copy(
                            navProgressKm = snap.distanceCoveredKm,
                            navCurrentSpeedKmh = snap.speedKmh,
                            navPuckCoord = GeoCoord(snap.lat, snap.lng),
                            navBannerInstruction = step.first,
                            navBannerRoad = step.second,
                            navNextManeuverDistKm = step.third
                        )
                    }
                    if (snap.shouldTriggerReplan) {
                        lastRouteBundle?.let { runOptimizeWithCurrentData(it) }
                    }
                }
            )
        }
    }

    fun stopNavigation() {
        simJob?.cancel()
        gpsTracker.stopTracking()
        tts?.stop()
        _uiState.update {
            it.copy(navMode = NavMode.IDLE, simPaused = false, navChargingActiveStop = null, navManualSocOverride = false)
        }
    }

    fun toggleSimPause() {
        _uiState.update { it.copy(simPaused = !it.simPaused) }
    }

    fun setSimSpeed(multiplier: Float) {
        TactileEngine.trigger(TactileCue.TICK)
        _uiState.update { it.copy(simSpeedMultiplier = multiplier) }
    }

    fun toggleVoiceMute() {
        val next = !_uiState.value.voiceMuted
        if (next) tts?.stop()
        _uiState.update { it.copy(voiceMuted = next) }
    }

    fun toggleFollowPuck() {
        _uiState.update { it.copy(followPuck = !it.followPuck) }
    }

    fun calibrateLiveSoc(socPct: Double) {
        val clamped = socPct.coerceIn(5.0, 100.0)
        _uiState.update { it.copy(navLiveSocPct = clamped, navManualSocOverride = true) }
        lastRouteBundle?.let { runOptimizeWithCurrentData(it) }
    }

    fun resetLiveSocOverride() {
        val plan = _uiState.value.plan ?: return
        val km = _uiState.value.navProgressKm
        val est = plan.socProfile.minByOrNull { kotlin.math.abs(it.km - km) }?.socPct ?: _uiState.value.startSoc.toDouble()
        _uiState.update { it.copy(navLiveSocPct = est, navManualSocOverride = false) }
        lastRouteBundle?.let { runOptimizeWithCurrentData(it) }
    }

    fun applySocDrift(deltaPct: Double = -6.0) {
        TactileEngine.trigger(TactileCue.CONGESTION_WARN)
        calibrateLiveSoc(_uiState.value.navLiveSocPct + deltaPct)
    }

    private fun runSimulationLoop() {
        simJob = scope.launch {
            val visitedStops = mutableSetOf<String>()
            var turnaroundSpoken = false
            while (isActive && _uiState.value.navMode == NavMode.SIMULATING) {
                delay(400)
                val st = _uiState.value
                val plan = st.plan ?: break
                if (st.simPaused) continue

                val chargingStop = st.navChargingActiveStop
                if (chargingStop != null) {
                    val nextSoc = min(chargingStop.departSocPct, st.navLiveSocPct + 2.5 * st.simSpeedMultiplier)
                    if (nextSoc >= chargingStop.departSocPct - 0.1) {
                        visitedStops.add("${chargingStop.station.id}_${chargingStop.isReturnLeg}")
                        speak("Charging complete at ${chargingStop.station.name}. Resuming route.")
                        _uiState.update {
                            it.copy(navLiveSocPct = chargingStop.departSocPct, navChargingActiveStop = null)
                        }
                    } else {
                        _uiState.update { it.copy(navLiveSocPct = nextSoc) }
                    }
                    continue
                }

                val stepKm = 1.6 * st.simSpeedMultiplier
                val nextKm = min(plan.totalDistanceKm, st.navProgressKm + stepKm)
                val upcomingStop = plan.stops.firstOrNull { stop ->
                    "${stop.station.id}_${stop.isReturnLeg}" !in visitedStops &&
                        stop.kmAlongRoute in st.navProgressKm..nextKm
                }

                if (upcomingStop != null) {
                    speak("Arrived at ${upcomingStop.station.name}. Charging to ${upcomingStop.departSocPct.roundToInt()} percent.")
                    _uiState.update {
                        it.copy(
                            navProgressKm = upcomingStop.kmAlongRoute,
                            navChargingActiveStop = upcomingStop,
                            navPuckCoord = GeoCoord(upcomingStop.station.lat, upcomingStop.station.lng),
                            navBannerInstruction = "Charging at ${upcomingStop.station.name}",
                            navBannerRoad = "${upcomingStop.station.cpo} · ${upcomingStop.station.maxKw.roundToInt()} kW"
                        )
                    }
                    continue
                }

                if (plan.isRoundTrip && !turnaroundSpoken && nextKm >= plan.outboundDistanceKm) {
                    turnaroundSpoken = true
                    speak("Reached ${plan.destination.name}. Beginning return leg to ${plan.origin.name}.")
                }

                val whPerKm = plan.energyBreakdown.whPerKm
                val dKwh = (stepKm * whPerKm) / 1000.0
                val effBat = st.selectedVehicle.battery * VoltRouteEngine.thermalCapacityFactor(plan.ambientTempC)
                val nextSoc = (st.navLiveSocPct - (dKwh / effBat) * 100.0).coerceAtLeast(1.0)
                val puck = interpolateCoord(plan, nextKm)
                val step = findActiveStep(plan, nextKm)

                _uiState.update {
                    it.copy(
                        navProgressKm = nextKm,
                        navLiveSocPct = nextSoc,
                        navPuckCoord = puck,
                        navBannerInstruction = step.first,
                        navBannerRoad = step.second,
                        navNextManeuverDistKm = step.third
                    )
                }

                if (nextKm >= plan.totalDistanceKm - 0.1) {
                    val endName = if (plan.isRoundTrip) plan.origin.name else plan.destination.name
                    speak("Arrived at $endName with ${nextSoc.roundToInt()} percent battery.")
                    _uiState.update { it.copy(simPaused = true) }
                    break
                }
            }
        }
    }

    private fun interpolateCoord(plan: TripPlanResult, km: Double): GeoCoord? {
        val poly = if (plan.isRoundTrip && km > plan.outboundDistanceKm) plan.returnPolyline else plan.polyline
        if (poly.isEmpty()) return null
        val legKm = if (plan.isRoundTrip && km > plan.outboundDistanceKm) km - plan.outboundDistanceKm else km
        val frac = (legKm / plan.outboundDistanceKm.coerceAtLeast(1.0)).coerceIn(0.0, 1.0)
        val idx = (frac * (poly.size - 1)).roundToInt().coerceIn(0, poly.lastIndex)
        return poly[idx]
    }

    private fun findActiveStep(plan: TripPlanResult, km: Double): Triple<String, String, Double> {
        val isRet = plan.isRoundTrip && km > plan.outboundDistanceKm
        if (isRet) {
            val rem = (plan.totalDistanceKm - km).coerceAtLeast(0.0)
            return Triple("Return leg toward ${plan.origin.name}", "Return Corridor", rem)
        }
        val nextStep = plan.steps.firstOrNull { it.cumulativeKm >= km } ?: plan.steps.lastOrNull()
        val dist = ((nextStep?.cumulativeKm ?: km) - km).coerceAtLeast(0.1)
        return Triple(
            nextStep?.instruction ?: "Continue toward ${plan.destination.name}",
            nextStep?.roadName ?: "Highway",
            dist
        )
    }

    private fun speak(text: String) {
        if (_uiState.value.voiceMuted) return
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "vr_${System.currentTimeMillis()}")
    }

    fun dispose() {
        planJob?.cancel()
        searchJob?.cancel()
        simJob?.cancel()
        gpsTracker.stopTracking()
        tts?.shutdown()
        liveClient.close()
    }
}
