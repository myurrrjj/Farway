package `in`.dtu.voltroute.location

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.google.android.gms.location.*
import kotlin.math.*

data class DriveTelemetrySnapshot(
    val lat: Double,
    val lng: Double,
    val speedKmh: Double,
    val distanceCoveredKm: Double,
    val shouldTriggerReplan: Boolean,
    val triggerReason: String? = null
)

class HighwayGpsTracker(
    context: Context,
    private val socDriftThresholdPct: Double = 3.0,
    private val routeDeviationThresholdKm: Double = 1.5
) {
    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)
    private var callback: LocationCallback? = null
    private var lastLat: Double? = null
    private var lastLng: Double? = null
    private var cumulativeKm: Double = 0.0

    @SuppressLint("MissingPermission")
    fun startTracking(
        expectedSocAtKm: (Double) -> Double,
        liveSocProvider: () -> Double,
        minDistToCorridorKm: (Double, Double) -> Double,
        onSnapshot: (DriveTelemetrySnapshot) -> Unit
    ) {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5_000L)
            .setMinUpdateDistanceMeters(150f)
            .build()

        callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                val prevLat = lastLat
                val prevLng = lastLng
                if (prevLat != null && prevLng != null) {
                    cumulativeKm += haversineKm(prevLat, prevLng, loc.latitude, loc.longitude)
                }
                lastLat = loc.latitude
                lastLng = loc.longitude

                val predictedSoc = expectedSocAtKm(cumulativeKm)
                val liveSoc = liveSocProvider()
                val socDrift = predictedSoc - liveSoc
                val offRouteKm = minDistToCorridorKm(loc.latitude, loc.longitude)

                val (replan, reason) = when {
                    socDrift > socDriftThresholdPct -> true to "SoC dropped ${socDrift.toInt()}% faster than predicted"
                    offRouteKm > routeDeviationThresholdKm -> true to "Detoured ${"%.1f".format(offRouteKm)} km off corridor"
                    else -> false to null
                }

                onSnapshot(
                    DriveTelemetrySnapshot(
                        lat = loc.latitude,
                        lng = loc.longitude,
                        speedKmh = (loc.speed * 3.6).toDouble(),
                        distanceCoveredKm = cumulativeKm,
                        shouldTriggerReplan = replan,
                        triggerReason = reason
                    )
                )
            }
        }
        fusedClient.requestLocationUpdates(request, callback!!, Looper.getMainLooper())
    }

    fun stopTracking() {
        callback?.let { fusedClient.removeLocationUpdates(it) }
        callback = null
    }

    companion object {
        fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6371.0
            val p1 = Math.toRadians(lat1)
            val p2 = Math.toRadians(lat2)
            val dp = Math.toRadians(lat2 - lat1)
            val dl = Math.toRadians(lon2 - lon1)
            val a = sin(dp / 2).pow(2) + cos(p1) * cos(p2) * sin(dl / 2).pow(2)
            return 2 * r * asin(sqrt(a))
        }
    }
}
