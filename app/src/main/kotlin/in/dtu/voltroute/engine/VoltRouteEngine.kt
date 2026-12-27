package `in`.dtu.voltroute.engine

import `in`.dtu.voltroute.data.*
import java.util.Calendar
import java.util.PriorityQueue
import kotlin.math.*

data class PlannerParams(
    val vehicle: EvVehicle,
    val startSocPct: Double = 80.0,
    val minReserveSocPct: Double = 15.0,
    val cruiseSpeedKmh: Double = 88.0,
    val drivingStyleMultiplier: Double = 1.0,
    val passengerCount: Int = 1,
    val luggageKg: Double = 0.0,
    val ambientTempC: Double = 32.0,
    val rainMm: Double = 0.0,
    val trafficMode: TrafficMode = TrafficMode.AUTO,
    val avoidSingleGun: Boolean = true,
    val isRoundTrip: Boolean = false,
    val offlineStationIds: Set<String> = emptySet(),
    val tariffPerKwhInr: Double = 20.0
)

data class LiveRouteBundle(
    val polyline: List<GeoCoord>,
    val distanceKm: Double,
    val durationMin: Double,
    val segmentSpeedsKmh: List<Double>,
    val steps: List<RouteStep>,
    val elevationsM: List<Double>,
    val ambientTempC: Double,
    val rainMm: Double
)

object VoltRouteEngine {
    private const val EARTH_RADIUS_KM = 6371.0
    private const val G = 9.80665

    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return 2.0 * EARTH_RADIUS_KM * asin(min(1.0, sqrt(a)))
    }

    fun thermalCapacityFactor(tempC: Double): Double = when {
        tempC < 10.0 -> (1.0 - (10.0 - tempC) * 0.0085).coerceAtLeast(0.76)
        tempC > 40.0 -> (1.0 - (tempC - 40.0) * 0.0045).coerceAtLeast(0.88)
        else -> 1.0
    }

    fun thermalChargeDerating(tempC: Double): Double = when {
        tempC < 10.0 -> 0.78
        tempC > 42.0 -> 0.86
        else -> 1.0
    }

    fun estimatedRealRangeKm(vehicle: EvVehicle, params: PlannerParams): Double {
        val effBat = vehicle.battery * thermalCapacityFactor(params.ambientTempC)
        val e = computeSegmentEnergyKwh(1.0, 0.0, params.cruiseSpeedKmh, 220.0, params.copy(vehicle = vehicle))
        val kwhPerKm = e[5].coerceAtLeast(0.08)
        return (effBat / kwhPerKm).coerceIn(80.0, 900.0)
    }

    fun istTrafficMultiplier(mode: TrafficMode, rainMm: Double): Double {
        mode.multiplier?.let { return it }
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val isWeekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
        val rush = when {
            !isWeekend && (hour in 8.0..11.0 || hour in 17.5..21.0) -> 1.24
            isWeekend && hour in 11.0..19.5 -> 1.15
            hour in 23.0..24.0 || hour in 0.0..5.5 -> 0.96
            else -> 1.06
        }
        val rainBoost = if (rainMm >= 2.0) 1.12 else if (rainMm > 0.2) 1.05 else 1.0
        return (rush * rainBoost).coerceIn(0.95, 1.48)
    }

    fun chargingPowerKw(socPct: Double, vehicleMaxKw: Double, stationMaxKw: Double, tempC: Double): Double {
        val peak = min(vehicleMaxKw, stationMaxKw) * thermalChargeDerating(tempC)
        val taper = when {
            socPct < 15.0 -> 0.86
            socPct < 60.0 -> 1.00
            socPct < 80.0 -> 1.00 - (socPct - 60.0) * 0.022
            socPct < 90.0 -> 0.56 - (socPct - 80.0) * 0.028
            else -> (0.28 - (socPct - 90.0) * 0.018).coerceAtLeast(0.08)
        }
        return max(3.3, peak * taper)
    }

    fun chargingTimeMin(
        fromSocPct: Double,
        toSocPct: Double,
        vehicle: EvVehicle,
        stationMaxKw: Double,
        tempC: Double
    ): Double {
        if (toSocPct <= fromSocPct) return 0.0
        val steps = 20
        val dSoc = (toSocPct - fromSocPct) / steps
        val effectiveBattery = vehicle.battery * thermalCapacityFactor(tempC)
        var totalHours = 0.0
        for (i in 0 until steps) {
            val midSoc = fromSocPct + (i + 0.5) * dSoc
            val kwh = effectiveBattery * (dSoc / 100.0)
            val kw = chargingPowerKw(midSoc, vehicle.maxKw, stationMaxKw, tempC)
            totalHours += kwh / kw
        }
        return totalHours * 60.0 + 3.0
    }

    fun erlangCWaitMin(ports: Int, arrivalRatePerHr: Double, serviceRatePerHr: Double): Double {
        val c = max(1, ports)
        val mu = max(0.5, serviceRatePerHr)
        val lam = arrivalRatePerHr.coerceAtLeast(0.1)
        val a = lam / mu
        val rho = (a / c).coerceAtMost(0.94)
        if (rho <= 0.15) return 0.5
        var sum = 0.0
        var fact = 1.0
        for (k in 0 until c) {
            if (k > 0) fact *= k
            sum += a.pow(k) / fact
        }
        val cFact = fact * c
        val last = (a.pow(c) / cFact) * (1.0 / (1.0 - rho))
        val pWait = (last / (sum + last)).coerceIn(0.0, 1.0)
        val waitHours = pWait / (c * mu - lam).coerceAtLeast(0.25)
        return (waitHours * 60.0).coerceIn(0.5, 45.0)
    }

    fun computeSegmentEnergyKwh(
        distKm: Double,
        grade: Double,
        speedKmh: Double,
        elevationM: Double,
        params: PlannerParams
    ): DoubleArray {
        val v = params.vehicle
        val totalMass = v.mass + params.passengerCount * 75.0 + params.luggageKg
        val speedMs = (speedKmh / 3.6).coerceAtLeast(5.0)
        val distM = distKm * 1000.0
        val clippedGrade = grade.coerceIn(-0.15, 0.15)
        val theta = atan(clippedGrade)
        val pressureRatio = exp(-elevationM.coerceAtLeast(0.0) / 8434.5)
        val rhoAir = 1.225 * pressureRatio * (288.15 / (273.15 + params.ambientTempC).coerceAtLeast(240.0))

        val fRoll = totalMass * G * v.crr * cos(theta)
        val fAero = 0.5 * rhoAir * v.cd * v.area * speedMs * speedMs
        val fGrade = totalMass * G * sin(theta)

        val style = params.drivingStyleMultiplier.coerceIn(0.85, 1.25)
        val eRollKwh = ((fRoll * distM) / 3_600_000.0 / v.eta) * style
        val eAeroKwh = ((fAero * distM) / 3_600_000.0 / v.eta) * style
        val rawGradeKwh = (fGrade * distM) / 3_600_000.0
        val eGradeKwh = if (rawGradeKwh >= 0) rawGradeKwh / v.eta else 0.0
        val regenSavedKwh = if (rawGradeKwh < 0) abs(rawGradeKwh) * v.regen * v.eta else 0.0

        val hvacDelta = abs(params.ambientTempC - 22.0) * 0.065
        val auxKw = v.aux + hvacDelta
        val eAuxKwh = auxKw * (distKm / speedKmh.coerceAtLeast(15.0))

        val netKwh = (eRollKwh + eAeroKwh + eGradeKwh + eAuxKwh - regenSavedKwh).coerceAtLeast(distKm * 0.04)
        return doubleArrayOf(eRollKwh, eAeroKwh, eGradeKwh, eAuxKwh, regenSavedKwh, netKwh)
    }

    fun projectStationsOntoRoute(
        stations: List<ChargingStation>,
        polyline: List<GeoCoord>,
        outboundDistKm: Double,
        isRoundTrip: Boolean,
        corridorHalfWidthKm: Double = 14.0
    ): List<ProjectedStation> {
        if (polyline.size < 2) return emptyList()
        val sampleCount = min(140, polyline.size)
        val step = max(1, polyline.size / sampleCount)
        val sampled = mutableListOf<Pair<Double, GeoCoord>>()
        var cumKm = 0.0
        for (i in polyline.indices) {
            if (i > 0) cumKm += haversineKm(polyline[i - 1].lat, polyline[i - 1].lng, polyline[i].lat, polyline[i].lng)
            if (i % step == 0 || i == polyline.lastIndex) {
                sampled.add(cumKm to polyline[i])
            }
        }
        val scale = if (cumKm > 0.1) outboundDistKm / cumKm else 1.0
        val projected = mutableListOf<ProjectedStation>()

        for (st in stations) {
            var bestDist = Double.MAX_VALUE
            var bestKm = 0.0
            for ((km, pt) in sampled) {
                val d = haversineKm(st.lat, st.lng, pt.lat, pt.lng)
                if (d < bestDist) {
                    bestDist = d
                    bestKm = km * scale
                }
            }
            if (bestDist <= corridorHalfWidthKm && bestKm > 5.0 && bestKm < outboundDistKm - 5.0) {
                val wait = erlangCWaitMin(st.ports, st.baseLam, st.mu)
                projected.add(ProjectedStation(st, bestKm, bestDist, isReturnLeg = false, estWaitMin = wait))
                if (isRoundTrip) {
                    val returnKm = outboundDistKm + (outboundDistKm - bestKm)
                    projected.add(ProjectedStation(st, returnKm, bestDist, isReturnLeg = true, estWaitMin = wait))
                }
            }
        }
        return projected.sortedBy { it.kmAlongRoute }
    }

    fun optimizeTrip(
        origin: PlacePoint,
        destination: PlacePoint,
        route: LiveRouteBundle,
        allStations: List<ChargingStation>,
        params: PlannerParams
    ): TripPlanResult {
        val outboundKm = route.distanceKm.coerceAtLeast(1.0)
        val totalKm = if (params.isRoundTrip) outboundKm * 2.0 else outboundKm
        val trafficMult = istTrafficMultiplier(params.trafficMode, route.rainMm)
        val effectiveSpeed = (params.cruiseSpeedKmh / trafficMult).coerceIn(28.0, 120.0)
        val effectiveBattery = params.vehicle.battery * thermalCapacityFactor(route.ambientTempC)

        val outboundElev = if (route.elevationsM.size >= 2) route.elevationsM else List(24) { 220.0 }
        val fullElev = if (params.isRoundTrip) outboundElev + outboundElev.reversed() else outboundElev
        val segCount = max(10, (totalKm / 2.0).roundToInt())
        val segKm = totalKm / segCount

        val cumEnergyKwh = DoubleArray(segCount + 1)
        var rollTot = 0.0
        var aeroTot = 0.0
        var gradeTot = 0.0
        var auxTot = 0.0
        var regenTot = 0.0

        val effectiveParams = params.copy(ambientTempC = route.ambientTempC, rainMm = route.rainMm)
        for (i in 0 until segCount) {
            val idx0 = ((i.toDouble() / segCount) * (fullElev.size - 1)).toInt().coerceIn(0, fullElev.lastIndex)
            val idx1 = (((i + 1).toDouble() / segCount) * (fullElev.size - 1)).toInt().coerceIn(0, fullElev.lastIndex)
            val elev0 = fullElev[idx0]
            val elev1 = fullElev[idx1]
            val grade = (elev1 - elev0) / (segKm * 1000.0)
            val e = computeSegmentEnergyKwh(segKm, grade, effectiveSpeed, (elev0 + elev1) / 2.0, effectiveParams)
            rollTot += e[0]
            aeroTot += e[1]
            gradeTot += e[2]
            auxTot += e[3]
            regenTot += e[4]
            cumEnergyKwh[i + 1] = cumEnergyKwh[i] + e[5]
        }

        fun energyBetweenKm(kmA: Double, kmB: Double): Double {
            val fa = (kmA / totalKm).coerceIn(0.0, 1.0) * segCount
            val fb = (kmB / totalKm).coerceIn(0.0, 1.0) * segCount
            val ia = fa.toInt().coerceIn(0, segCount - 1)
            val ib = fb.toInt().coerceIn(0, segCount - 1)
            val ea = cumEnergyKwh[ia] + (fa - ia) * (cumEnergyKwh[ia + 1] - cumEnergyKwh[ia])
            val eb = cumEnergyKwh[ib] + (fb - ib) * (cumEnergyKwh[ib + 1] - cumEnergyKwh[ib])
            return (eb - ea).coerceAtLeast(0.0)
        }

        val projectedAll = projectStationsOntoRoute(allStations, route.polyline, outboundKm, params.isRoundTrip)
        val activeCandidates = projectedAll.filter { ps ->
            ps.station.id !in params.offlineStationIds &&
                (!params.avoidSingleGun || ps.station.ports >= 2)
        }.take(26)

        val nodes = mutableListOf<Pair<Double, ProjectedStation?>>()
        nodes.add(0.0 to null)
        activeCandidates.forEach { nodes.add(it.kmAlongRoute to it) }
        nodes.add(totalKm to null)

        val socStep = 5
        val startBucket = (params.startSocPct / socStep).roundToInt().coerceIn(0, 20)
        val minReserveBucket = (params.minReserveSocPct / socStep).roundToInt().coerceIn(1, 16)

        data class StateKey(val nodeIdx: Int, val socBucket: Int)
        data class QueueEntry(val costMin: Double, val key: StateKey)
        data class PrevLink(val prev: StateKey, val chargeToBucket: Int, val arriveSoc: Double, val chargeMin: Double, val waitMin: Double, val detourMin: Double)

        val distMap = HashMap<StateKey, Double>()
        val prevMap = HashMap<StateKey, PrevLink>()
        val pq = PriorityQueue<QueueEntry>(compareBy { it.costMin })

        val startKey = StateKey(0, startBucket)
        distMap[startKey] = 0.0
        pq.add(QueueEntry(0.0, startKey))

        val endIdx = nodes.lastIndex
        var bestEndKey: StateKey? = null
        var bestEndCost = Double.MAX_VALUE

        while (pq.isNotEmpty()) {
            val cur = pq.poll() ?: break
            val known = distMap[cur.key] ?: Double.MAX_VALUE
            if (cur.costMin > known + 1e-6) continue
            if (cur.key.nodeIdx == endIdx) {
                if (cur.costMin < bestEndCost) {
                    bestEndCost = cur.costMin
                    bestEndKey = cur.key
                }
                break
            }

            val fromKm = nodes[cur.key.nodeIdx].first
            val fromSoc = cur.key.socBucket * socStep.toDouble()

            for (nextIdx in (cur.key.nodeIdx + 1) until nodes.size) {
                val toKm = nodes[nextIdx].first
                val kwhNeeded = energyBetweenKm(fromKm, toKm)
                val socDrop = (kwhNeeded / effectiveBattery) * 100.0
                val arriveSoc = fromSoc - socDrop
                if (arriveSoc < params.minReserveSocPct) continue

                val driveMinSeg = ((toKm - fromKm) / effectiveSpeed) * 60.0
                val ps = nodes[nextIdx].second

                if (ps == null) {
                    val endBucket = (arriveSoc / socStep).toInt().coerceIn(minReserveBucket, 20)
                    val nextKey = StateKey(nextIdx, endBucket)
                    val candCost = cur.costMin + driveMinSeg
                    if (candCost < (distMap[nextKey] ?: Double.MAX_VALUE)) {
                        distMap[nextKey] = candCost
                        prevMap[nextKey] = PrevLink(cur.key, endBucket, arriveSoc, 0.0, 0.0, 0.0)
                        pq.add(QueueEntry(candCost, nextKey))
                    }
                } else {
                    val detourMin = (ps.detourKm * 2.0 / 35.0) * 60.0
                    val waitMin = ps.estWaitMin
                    val startTarget = max(((arriveSoc / socStep).toInt() + 1) * socStep, 40)
                    var target = startTarget
                    while (target <= 95) {
                        val cMin = chargingTimeMin(arriveSoc, target.toDouble(), params.vehicle, ps.station.maxKw, route.ambientTempC)
                        val totalAdd = driveMinSeg + detourMin + waitMin + cMin
                        val nextKey = StateKey(nextIdx, target / socStep)
                        val candCost = cur.costMin + totalAdd
                        if (candCost < (distMap[nextKey] ?: Double.MAX_VALUE)) {
                            distMap[nextKey] = candCost
                            prevMap[nextKey] = PrevLink(cur.key, target / socStep, arriveSoc, cMin, waitMin, detourMin)
                            pq.add(QueueEntry(candCost, nextKey))
                        }
                        target += 10
                    }
                }
            }
        }

        val stops = mutableListOf<ChargingStopPlan>()
        val reachable = bestEndKey != null
        var arrivalSoc = params.startSocPct - (cumEnergyKwh.last() / effectiveBattery) * 100.0

        if (bestEndKey != null) {
            var cursor: StateKey? = bestEndKey
            val linkChain = mutableListOf<Pair<StateKey, PrevLink>>()
            while (cursor != null) {
                val link = prevMap[cursor] ?: break
                linkChain.add(cursor to link)
                cursor = link.prev
            }
            linkChain.reverse()
            arrivalSoc = linkChain.lastOrNull()?.second?.arriveSoc ?: arrivalSoc
            for ((stateKey, link) in linkChain) {
                val ps = nodes[stateKey.nodeIdx].second ?: continue
                val departSoc = link.chargeToBucket * socStep.toDouble()
                val addedKwh = ((departSoc - link.arriveSoc) / 100.0) * effectiveBattery
                stops.add(
                    ChargingStopPlan(
                        station = ps.station,
                        kmAlongRoute = ps.kmAlongRoute,
                        arriveSocPct = link.arriveSoc.coerceIn(0.0, 100.0),
                        departSocPct = departSoc.coerceIn(0.0, 100.0),
                        chargeMin = link.chargeMin,
                        waitMin = link.waitMin,
                        detourMin = link.detourMin,
                        energyAddedKwh = addedKwh.coerceAtLeast(0.0),
                        costInr = addedKwh.coerceAtLeast(0.0) * params.tariffPerKwhInr,
                        isReturnLeg = ps.isReturnLeg
                    )
                )
            }
        }

        val driveMin = (totalKm / effectiveSpeed) * 60.0
        val chargeMin = stops.sumOf { it.chargeMin }
        val waitMin = stops.sumOf { it.waitMin }
        val detourMin = stops.sumOf { it.detourMin }
        val totalMin = driveMin + chargeMin + waitMin + detourMin

        val conventionalChargeMin = stops.sumOf {
            chargingTimeMin(it.arriveSocPct, 98.0, params.vehicle, it.station.maxKw, route.ambientTempC)
        }
        val conventionalTotalMin = if (stops.isEmpty()) totalMin else driveMin + conventionalChargeMin + waitMin + detourMin
        val timeSavedMin = (conventionalTotalMin - totalMin).coerceAtLeast(0.0)

        val socProfile = mutableListOf<SocPoint>()
        var curSoc = params.startSocPct
        var stopPtr = 0
        for (i in 0..segCount) {
            val km = i * segKm
            if (i > 0) {
                val dKwh = cumEnergyKwh[i] - cumEnergyKwh[i - 1]
                curSoc -= (dKwh / effectiveBattery) * 100.0
            }
            while (stopPtr < stops.size && stops[stopPtr].kmAlongRoute <= km + segKm * 0.5) {
                val st = stops[stopPtr]
                socProfile.add(SocPoint(st.kmAlongRoute, st.arriveSocPct, fullElev[(i.toDouble() / segCount * (fullElev.size - 1)).toInt().coerceIn(0, fullElev.lastIndex)]))
                curSoc = st.departSocPct
                stopPtr++
            }
            val elev = fullElev[(i.toDouble() / segCount * (fullElev.size - 1)).toInt().coerceIn(0, fullElev.lastIndex)]
            socProfile.add(SocPoint(km, curSoc.coerceIn(0.0, 100.0), elev))
        }

        val trafficSegments = buildTrafficSegments(route.polyline, route.segmentSpeedsKmh, trafficMult, params.isRoundTrip)
        val returnPoly = if (params.isRoundTrip) route.polyline.reversed() else emptyList()
        val netKwh = cumEnergyKwh.last()
        val breakdown = EnergyBreakdown(
            rollingKwh = rollTot,
            aeroKwh = aeroTot,
            gradeKwh = gradeTot,
            hvacAuxKwh = auxTot,
            regenSavedKwh = regenTot,
            netTotalKwh = netKwh,
            whPerKm = (netKwh * 1000.0) / totalKm
        )

        val warning = if (!reachable) {
            "Route cannot be completed with ${params.minReserveSocPct.toInt()}% reserve using current chargers. Try raising Start SoC, lowering reserve, or allowing 1-gun chargers."
        } else null

        return TripPlanResult(
            origin = origin,
            destination = destination,
            isRoundTrip = params.isRoundTrip,
            totalDistanceKm = totalKm,
            outboundDistanceKm = outboundKm,
            driveMin = driveMin,
            chargeMin = chargeMin,
            waitMin = waitMin,
            detourMin = detourMin,
            totalMin = totalMin,
            conventionalTotalMin = conventionalTotalMin,
            timeSavedMin = timeSavedMin,
            arrivalSocPct = arrivalSoc.coerceIn(0.0, 100.0),
            totalCostInr = stops.sumOf { it.costInr },
            co2SavedKg = totalKm * 0.145,
            ambientTempC = route.ambientTempC,
            rainMm = route.rainMm,
            trafficMultiplier = trafficMult,
            stops = stops,
            corridorChargers = projectedAll,
            polyline = route.polyline,
            returnPolyline = returnPoly,
            trafficSegments = trafficSegments,
            steps = route.steps,
            socProfile = socProfile,
            energyBreakdown = breakdown,
            reachable = reachable,
            warningMessage = warning
        )
    }

    private fun buildTrafficSegments(
        polyline: List<GeoCoord>,
        speedsKmh: List<Double>,
        trafficMult: Double,
        isRoundTrip: Boolean
    ): List<TrafficSegment> {
        if (polyline.size < 2) return emptyList()
        val segments = mutableListOf<TrafficSegment>()
        val chunkSize = max(2, polyline.size / 24)
        var i = 0
        while (i < polyline.lastIndex) {
            val end = min(polyline.lastIndex, i + chunkSize)
            val slice = polyline.subList(i, end + 1)
            val baseSpeed = if (i < speedsKmh.size) speedsKmh[i] else 72.0
            val adjSpeed = baseSpeed / trafficMult
            val level = when {
                adjSpeed < 34.0 -> TrafficLevel.HEAVY
                adjSpeed < 56.0 -> TrafficLevel.MODERATE
                else -> TrafficLevel.FREE
            }
            segments.add(TrafficSegment(slice, level, isReturnLeg = false))
            i = end
        }
        if (isRoundTrip) {
            segments.add(TrafficSegment(polyline.reversed(), TrafficLevel.MODERATE, isReturnLeg = true))
        }
        return segments
    }
}
