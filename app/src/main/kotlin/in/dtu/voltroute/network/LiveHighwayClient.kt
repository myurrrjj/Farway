package `in`.dtu.voltroute.network

import `in`.dtu.voltroute.data.*
import `in`.dtu.voltroute.engine.LiveRouteBundle
import `in`.dtu.voltroute.engine.VoltRouteEngine
import io.ktor.client.*
import io.ktor.client.engine.okhttp.*
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class LiveHighwayClient {
    private val client = HttpClient(OkHttp) {
        install(HttpTimeout) {
            connectTimeoutMillis = 7_000
            requestTimeoutMillis = 12_000
            socketTimeoutMillis = 12_000
        }
    }

    private val overpassMirrors = listOf(
        "https://overpass.kumi.systems/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://overpass-api.de/api/interpreter"
    )

    private val twoWheelerKeywords = listOf(
        "ather", "ola", "vida", "bounce", "yulu", "sun mobility",
        "battery smart", "gogoro", "chetak", "river indie", "ampere",
        "hero electric", "revolt", "ultraviolette", "tvs iqube", "leccs",
        "2w", "two wheeler", "scooter"
    )

    private val cpoMatchers = listOf(
        "tata" to "Tata Power EZ Charge",
        "statiq" to "Statiq",
        "chargezone" to "ChargeZone",
        "charge zone" to "ChargeZone",
        "zeon" to "Zeon Charging",
        "jio" to "Jio-bp pulse",
        "pulse" to "Jio-bp pulse",
        "glida" to "Glida (Fortum)",
        "fortum" to "Glida (Fortum)",
        "shell" to "Shell Recharge",
        "hyundai" to "Hyundai Public DC",
        "mg " to "MG Public DC",
        "bpcl" to "BPCL eDrive",
        "iocl" to "IOCL EV",
        "hpcl" to "HPCL e-Charge",
        "kseb" to "KSEB",
        "chargemod" to "chargeMOD",
        "eesl" to "EESL",
        "electriva" to "ElectriVa",
        "kazam" to "Kazam",
        "bolt" to "Bolt.Earth"
    )

    suspend fun searchPlaces(query: String): List<PlacePoint> = withContext(Dispatchers.IO) {
        if (query.trim().length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://photon.komoot.io/api/?q=$encoded&limit=6&lat=22.5&lon=79.0"
        runCatching {
            val body = client.get(url) {
                header(HttpHeaders.UserAgent, "VoltRoute-Android/1.0")
            }.bodyAsText()
            val features = JSONObject(body).optJSONArray("features") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until features.length()) {
                    val f = features.getJSONObject(i)
                    val coords = f.getJSONObject("geometry").getJSONArray("coordinates")
                    val props = f.getJSONObject("properties")
                    val name = props.optString("name").ifBlank { props.optString("city") }
                    if (name.isBlank()) continue
                    val state = props.optString("state")
                    val city = props.optString("city")
                    val sub = listOf(city, state).filter { it.isNotBlank() && it != name }.joinToString(", ")
                    add(PlacePoint(name = name, lat = coords.getDouble(1), lng = coords.getDouble(0), subtitle = sub))
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun reverseGeocode(lat: Double, lng: Double): PlacePoint = withContext(Dispatchers.IO) {
        val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=$lat&lon=$lng"
        runCatching {
            val body = client.get(url) {
                header(HttpHeaders.UserAgent, "VoltRoute-Android/1.0")
            }.bodyAsText()
            val obj = JSONObject(body)
            val addr = obj.optJSONObject("address")
            val name = addr?.optString("city")
                ?.ifBlank { addr.optString("town") }
                ?.ifBlank { addr.optString("suburb") }
                ?.ifBlank { obj.optString("name") }
                ?.ifBlank { "Current Location" } ?: "Current Location"
            val state = addr?.optString("state").orEmpty()
            PlacePoint(name = name, lat = lat, lng = lng, subtitle = state)
        }.getOrDefault(PlacePoint("Current Location", lat, lng, "GPS"))
    }

    suspend fun fetchRouteBundle(origin: PlacePoint, dest: PlacePoint): LiveRouteBundle = withContext(Dispatchers.IO) {
        val osrmUrl = "https://router.project-osrm.org/route/v1/driving/${origin.lng},${origin.lat};${dest.lng},${dest.lat}?overview=full&geometries=geojson&steps=true&annotations=speed"
        val osrmResult = runCatching {
            val body = client.get(osrmUrl) {
                header(HttpHeaders.UserAgent, "VoltRoute-Android/1.0")
            }.bodyAsText()
            val routes = JSONObject(body).optJSONArray("routes")
            if (routes == null || routes.length() == 0) error("No OSRM route")
            val r0 = routes.getJSONObject(0)
            val distKm = r0.getDouble("distance") / 1000.0
            val durMin = r0.getDouble("duration") / 60.0
            val coords = r0.getJSONObject("geometry").getJSONArray("coordinates")
            val poly = buildList {
                for (i in 0 until coords.length()) {
                    val c = coords.getJSONArray(i)
                    add(GeoCoord(c.getDouble(1), c.getDouble(0)))
                }
            }
            val speeds = mutableListOf<Double>()
            val steps = mutableListOf<RouteStep>()
            val legs = r0.optJSONArray("legs")
            var cumKm = 0.0
            if (legs != null && legs.length() > 0) {
                val leg0 = legs.getJSONObject(0)
                val ann = leg0.optJSONObject("annotation")?.optJSONArray("speed")
                if (ann != null) {
                    for (i in 0 until ann.length()) {
                        speeds.add((ann.optDouble(i, 18.0) * 3.6).coerceIn(10.0, 120.0))
                    }
                }
                val rawSteps = leg0.optJSONArray("steps")
                if (rawSteps != null) {
                    for (i in 0 until rawSteps.length()) {
                        val st = rawSteps.getJSONObject(i)
                        val m = st.optJSONObject("maneuver")
                        val loc = m?.optJSONArray("location")
                        val stepKm = st.optDouble("distance", 0.0) / 1000.0
                        val road = st.optString("name").ifBlank { st.optString("ref").ifBlank { "Highway" } }
                        val type = m?.optString("type").orEmpty()
                        val mod = m?.optString("modifier").orEmpty()
                        val instr = buildString {
                            append(type.replaceFirstChar { it.uppercase() }.ifBlank { "Continue" })
                            if (mod.isNotBlank()) append(" $mod")
                            if (road.isNotBlank()) append(" onto $road")
                        }
                        steps.add(
                            RouteStep(
                                instruction = instr,
                                roadName = road,
                                distanceKm = stepKm,
                                cumulativeKm = cumKm,
                                lat = loc?.optDouble(1, origin.lat) ?: origin.lat,
                                lng = loc?.optDouble(0, origin.lng) ?: origin.lng
                            )
                        )
                        cumKm += stepKm
                    }
                }
            }
            Triple(Triple(poly, distKm, durMin), speeds, steps)
        }.getOrNull()

        val poly: List<GeoCoord>
        val distKm: Double
        val durMin: Double
        val speeds: List<Double>
        val steps: List<RouteStep>

        if (osrmResult != null) {
            poly = osrmResult.first.first
            distKm = osrmResult.first.second
            durMin = osrmResult.first.third
            speeds = osrmResult.second
            steps = osrmResult.third
        } else {
            val straight = VoltRouteEngine.haversineKm(origin.lat, origin.lng, dest.lat, dest.lng)
            distKm = (straight * 1.18).coerceAtLeast(1.0)
            durMin = (distKm / 70.0) * 60.0
            poly = (0..24).map { i ->
                val t = i / 24.0
                GeoCoord(origin.lat + (dest.lat - origin.lat) * t, origin.lng + (dest.lng - origin.lng) * t)
            }
            speeds = List(poly.size) { 72.0 }
            steps = listOf(
                RouteStep("Head toward ${dest.name}", "Highway", distKm, 0.0, origin.lat, origin.lng),
                RouteStep("Arrive at ${dest.name}", dest.name, 0.0, distKm, dest.lat, dest.lng)
            )
        }

        val mid = poly[poly.size / 2]
        val weather = fetchWeather(mid.lat, mid.lng)
        val elevs = fetchElevations(poly)

        LiveRouteBundle(
            polyline = poly,
            distanceKm = distKm,
            durationMin = durMin,
            segmentSpeedsKmh = speeds,
            steps = steps,
            elevationsM = elevs,
            ambientTempC = weather.first,
            rainMm = weather.second
        )
    }

    private suspend fun fetchWeather(lat: Double, lng: Double): Pair<Double, Double> {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lng&current=temperature_2m,precipitation"
        return runCatching {
            val body = client.get(url).bodyAsText()
            val cur = JSONObject(body).getJSONObject("current")
            cur.optDouble("temperature_2m", 32.0) to cur.optDouble("precipitation", 0.0)
        }.getOrDefault(32.0 to 0.0)
    }

    private suspend fun fetchElevations(poly: List<GeoCoord>): List<Double> {
        if (poly.isEmpty()) return List(16) { 220.0 }
        val sampleN = min(20, poly.size)
        val step = max(1, poly.size / sampleN)
        val pts = poly.filterIndexed { idx, _ -> idx % step == 0 || idx == poly.lastIndex }.take(24)
        val lats = pts.joinToString(",") { "%.4f".format(it.lat) }
        val lngs = pts.joinToString(",") { "%.4f".format(it.lng) }
        val url = "https://api.open-meteo.com/v1/elevation?latitude=$lats&longitude=$lngs"
        return runCatching {
            val body = client.get(url).bodyAsText()
            val arr = JSONObject(body).getJSONArray("elevation")
            List(arr.length()) { arr.optDouble(it, 220.0) }
        }.getOrDefault(List(pts.size) { 220.0 })
    }

    suspend fun fetchLiveOverpassChargers(poly: List<GeoCoord>): List<ChargingStation> = withContext(Dispatchers.IO) {
        if (poly.size < 2) return@withContext emptyList()
        val sampleCount = min(10, max(3, poly.size / 25))
        val step = max(1, poly.size / sampleCount)
        val circles = poly.filterIndexed { idx, _ -> idx % step == 0 }.take(10)
        val clauses = circles.joinToString("") {
            "node[\"amenity\"=\"charging_station\"](around:14000,${"%.4f".format(it.lat)},${"%.4f".format(it.lng)});"
        }
        val ql = "[out:json][timeout:14];($clauses);out body;"
        val encoded = "data=" + URLEncoder.encode(ql, "UTF-8")

        for (mirror in overpassMirrors) {
            val parsed = runCatching {
                val body = client.post(mirror) {
                    header(HttpHeaders.UserAgent, "VoltRoute-Android/1.0")
                    header(HttpHeaders.Accept, "application/json")
                    contentType(ContentType.Application.FormUrlEncoded)
                    setBody(encoded)
                }.bodyAsText()
                parseOverpassStations(body)
            }.getOrNull()
            if (parsed != null) return@withContext parsed
        }
        emptyList()
    }

    private fun parseOverpassStations(rawJson: String): List<ChargingStation> {
        val elements = JSONObject(rawJson).optJSONArray("elements") ?: return emptyList()
        val seen = HashSet<Long>()
        val results = mutableListOf<ChargingStation>()
        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val id = el.optLong("id", -1L)
            if (id <= 0L || !seen.add(id)) continue
            val lat = el.optDouble("lat", Double.NaN)
            val lng = el.optDouble("lon", Double.NaN)
            if (lat.isNaN() || lng.isNaN()) continue
            val tags = el.optJSONObject("tags") ?: JSONObject()
            if (isTwoWheeler(tags)) continue
            val kw = parsePowerKw(tags)
            if (kw < 22.0) continue
            val cpo = normalizeCpo(tags)
            val name = tags.optString("name").ifBlank { "$cpo Fast DC" }
            val ports = tags.optString("capacity").toIntOrNull()?.coerceIn(1, 12) ?: 2
            results.add(
                ChargingStation(
                    id = "osm_n_$id",
                    osmId = id,
                    name = name,
                    lat = lat,
                    lng = lng,
                    ports = ports,
                    maxKw = kw,
                    src = "OSM Live Verified",
                    cpo = cpo,
                    compat = "CCS2 · All 4W EVs"
                )
            )
        }
        return results
    }

    private fun isTwoWheeler(tags: JSONObject): Boolean {
        if (tags.optString("motorcar").equals("no", true)) return true
        val scooter = tags.optString("scooter").equals("yes", true) || tags.optString("motorcycle").equals("yes", true)
        if (scooter && !tags.optString("motorcar").equals("yes", true)) return true
        val hay = listOf("name", "operator", "brand", "network", "description")
            .joinToString(" ") { tags.optString(it).lowercase() }
        return twoWheelerKeywords.any { it in hay }
    }

    private fun normalizeCpo(tags: JSONObject): String {
        val hay = listOf("operator", "brand", "network", "name")
            .joinToString(" ") { tags.optString(it).lowercase() }
        for ((key, label) in cpoMatchers) {
            if (key in hay) return label
        }
        return tags.optString("operator")
            .ifBlank { tags.optString("brand") }
            .ifBlank { "Verified Public CPO" }
    }

    private fun parsePowerKw(tags: JSONObject): Double {
        val keys = listOf("socket:type2_combo:output", "socket:chademo:output", "output", "power")
        for (k in keys) {
            val raw = tags.optString(k).lowercase().replace("kw", "").trim().split(" ").firstOrNull()
            val num = raw?.toDoubleOrNull()
            if (num != null && num in 3.0..400.0) return num.roundToInt().toDouble()
        }
        return if (tags.has("socket:type2_combo")) 60.0 else 50.0
    }

    fun close() {
        client.close()
    }
}
