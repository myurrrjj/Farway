package `in`.dtu.voltroute.data

import android.content.Context
import androidx.compose.runtime.Immutable
import `in`.dtu.voltroute.R
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Immutable
@Serializable
data class EvVehicle(
    val id: String,
    val brand: String,
    val short: String,
    val name: String,
    val battery: Double,
    val mass: Double,
    val cd: Double,
    val area: Double,
    val crr: Double,
    val eta: Double,
    val regen: Double,
    val aux: Double,
    val maxKw: Double,
    val isCustom: Boolean = false
)

@Immutable
@Serializable
data class ChargingStation(
    val id: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val ports: Int = 2,
    val maxKw: Double = 60.0,
    val mu: Double = 1.6,
    val baseLam: Double = 2.0,
    val detour: Double = 2.5,
    val uptime: Double = 0.94,
    val src: String = "OSM Verified",
    val placeId: String? = null,
    val gmapsQuery: String? = null,
    val cpo: String = "Verified Public CPO",
    val compat: String = "CCS2 · All 4W EVs",
    val osmId: Long? = null
)

@Immutable
data class PlacePoint(
    val name: String,
    val lat: Double,
    val lng: Double,
    val subtitle: String = ""
)

@Immutable
data class GeoCoord(
    val lat: Double,
    val lng: Double
)

@Immutable
data class RouteStep(
    val instruction: String,
    val roadName: String,
    val distanceKm: Double,
    val cumulativeKm: Double,
    val lat: Double,
    val lng: Double
)

enum class TrafficLevel { FREE, MODERATE, HEAVY }

@Immutable
data class TrafficSegment(
    val points: List<GeoCoord>,
    val level: TrafficLevel,
    val isReturnLeg: Boolean = false
)

@Immutable
data class ProjectedStation(
    val station: ChargingStation,
    val kmAlongRoute: Double,
    val detourKm: Double,
    val isReturnLeg: Boolean = false,
    val estWaitMin: Double = 2.0
)

@Immutable
data class ChargingStopPlan(
    val station: ChargingStation,
    val kmAlongRoute: Double,
    val arriveSocPct: Double,
    val departSocPct: Double,
    val chargeMin: Double,
    val waitMin: Double,
    val detourMin: Double,
    val energyAddedKwh: Double,
    val costInr: Double,
    val isReturnLeg: Boolean = false
)

@Immutable
data class SocPoint(
    val km: Double,
    val socPct: Double,
    val elevationM: Double
)

@Immutable
data class EnergyBreakdown(
    val rollingKwh: Double,
    val aeroKwh: Double,
    val gradeKwh: Double,
    val hvacAuxKwh: Double,
    val regenSavedKwh: Double,
    val netTotalKwh: Double,
    val whPerKm: Double
)

@Immutable
data class TripPlanResult(
    val origin: PlacePoint,
    val destination: PlacePoint,
    val isRoundTrip: Boolean,
    val totalDistanceKm: Double,
    val outboundDistanceKm: Double,
    val driveMin: Double,
    val chargeMin: Double,
    val waitMin: Double,
    val detourMin: Double,
    val totalMin: Double,
    val conventionalTotalMin: Double,
    val timeSavedMin: Double,
    val arrivalSocPct: Double,
    val totalCostInr: Double,
    val co2SavedKg: Double,
    val ambientTempC: Double,
    val rainMm: Double,
    val trafficMultiplier: Double,
    val stops: List<ChargingStopPlan>,
    val corridorChargers: List<ProjectedStation>,
    val polyline: List<GeoCoord>,
    val returnPolyline: List<GeoCoord>,
    val trafficSegments: List<TrafficSegment>,
    val steps: List<RouteStep>,
    val socProfile: List<SocPoint>,
    val energyBreakdown: EnergyBreakdown,
    val reachable: Boolean,
    val warningMessage: String? = null
)

enum class DriverTab(val label: String) {
    NAVIGATE("Planner"),
    CHARGERS("Chargers"),
    INSIGHTS("Insights"),
    GARAGE("Garage")
}

enum class MapLayerMode(val label: String) {
    STREET("Street"),
    TOPO("Topo"),
    SATELLITE("Satellite"),
    DARK("Dark")
}

enum class TrafficMode(val label: String, val multiplier: Double?) {
    AUTO("Auto", null),
    FREE("Free", 1.0),
    MOD("Mod", 1.18),
    HEAVY("Heavy", 1.38)
}

@Immutable
data class PresetRoute(
    val id: String,
    val label: String,
    val origin: PlacePoint,
    val destination: PlacePoint
)

object PresetRoutes {
    val ALL = listOf(
        PresetRoute(
            "delhi_jaipur",
            "New Delhi → Jaipur",
            PlacePoint("New Delhi", 28.6139, 77.2090, "Delhi"),
            PlacePoint("Jaipur", 26.9124, 75.7873, "Rajasthan")
        ),
        PresetRoute(
            "delhi_pune",
            "New Delhi → Pune",
            PlacePoint("New Delhi", 28.6139, 77.2090, "Delhi"),
            PlacePoint("Pune", 18.5204, 73.8567, "Maharashtra")
        ),
        PresetRoute(
            "srinagar_kanyakumari",
            "Srinagar → Kanyakumari",
            PlacePoint("Srinagar", 34.0837, 74.7973, "Jammu & Kashmir"),
            PlacePoint("Kanyakumari", 8.0883, 77.5385, "Tamil Nadu")
        ),
        PresetRoute(
            "mumbai_goa",
            "Mumbai → Goa",
            PlacePoint("Mumbai", 19.0760, 72.8777, "Maharashtra"),
            PlacePoint("Panaji, Goa", 15.4909, 73.8278, "Goa")
        ),
        PresetRoute(
            "blr_chennai",
            "Bengaluru → Chennai",
            PlacePoint("Bengaluru", 12.9716, 77.5946, "Karnataka"),
            PlacePoint("Chennai", 13.0827, 80.2707, "Tamil Nadu")
        )
    )
}

class CatalogRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = context.getSharedPreferences("voltroute_catalog", Context.MODE_PRIVATE)

    fun loadVehicles(): List<EvVehicle> {
        val builtIn = runCatching {
            val raw = context.resources.openRawResource(R.raw.vehicles).bufferedReader().use { it.readText() }
            json.decodeFromString<List<EvVehicle>>(raw)
        }.getOrDefault(emptyList())
        val custom = loadCustomVehicles()
        return builtIn + custom
    }

    fun loadVerifiedStations(): List<ChargingStation> {
        return runCatching {
            val raw = context.resources.openRawResource(R.raw.verified_chargers).bufferedReader().use { it.readText() }
            json.decodeFromString<List<ChargingStation>>(raw)
        }.getOrDefault(emptyList())
    }

    fun saveCustomVehicle(vehicle: EvVehicle) {
        val current = loadCustomVehicles().filterNot { it.id == vehicle.id } + vehicle.copy(isCustom = true)
        prefs.edit().putString("custom_vehicles", json.encodeToString(current)).apply()
    }

    fun deleteCustomVehicle(vehicleId: String) {
        val updated = loadCustomVehicles().filterNot { it.id == vehicleId }
        prefs.edit().putString("custom_vehicles", json.encodeToString(updated)).apply()
    }

    private fun loadCustomVehicles(): List<EvVehicle> {
        val stored = prefs.getString("custom_vehicles", null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<EvVehicle>>(stored) }.getOrDefault(emptyList())
    }
}
