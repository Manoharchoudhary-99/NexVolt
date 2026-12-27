package com.example.domain.engine

import com.example.domain.model.ChargingStation
import com.example.domain.model.EvRoutePlan
import com.example.domain.model.EvVehicle
import com.example.domain.model.GeoPoint
import com.example.domain.model.PreferredSpeed
import com.example.domain.model.RawRoute
import com.example.domain.model.RecommendedStop
import com.example.domain.model.RouteStyle
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Transparent client-side EV route & charging stop scoring engine.
 * Google Routes API does not predict EV battery SoC; NexVolt computes estimates locally
 * with explicit safety margins so terrain, traffic, AC, and driving style disclaimers are clear.
 */
object EvRouteEngine {

    const val DEFAULT_SAFETY_FACTOR = 0.92
    const val DEFAULT_MIN_ARRIVAL_SOC = 15

    fun usableEnergyKwh(vehicle: EvVehicle, socPercent: Int): Double {
        return vehicle.batteryCapacityKwh * (socPercent.coerceIn(0, 100) / 100.0)
    }

    fun estimatedRangeKm(
        vehicle: EvVehicle,
        socPercent: Int,
        safetyFactor: Double = DEFAULT_SAFETY_FACTOR,
    ): Double {
        return usableEnergyKwh(vehicle, socPercent) * vehicle.efficiencyKmPerKwh * safetyFactor
    }

    fun energyRequiredKwh(
        distanceKm: Double,
        vehicle: EvVehicle,
        safetyFactor: Double = DEFAULT_SAFETY_FACTOR,
    ): Double {
        val effectiveEfficiency = (vehicle.efficiencyKmPerKwh * safetyFactor).coerceAtLeast(1.0)
        return distanceKm / effectiveEfficiency
    }

    fun evaluateRoutes(
        rawRoutes: List<RawRoute>,
        stations: List<ChargingStation>,
        vehicle: EvVehicle,
        startSocPercent: Int,
        minArrivalSocPercent: Int = DEFAULT_MIN_ARRIVAL_SOC,
        preferredSpeed: PreferredSpeed = PreferredSpeed.ALL,
        forcedStopIds: Set<String> = emptySet(),
        excludedStopIds: Set<String> = emptySet(),
    ): List<EvRoutePlan> {
        if (rawRoutes.isEmpty()) return emptyList()

        val plans = rawRoutes.mapIndexed { idx, raw ->
            val style = when (idx) {
                0 -> RouteStyle.RECOMMENDED
                1 -> RouteStyle.FASTEST
                else -> RouteStyle.ECONOMY
            }
            buildPlan(
                raw = raw,
                style = style,
                stations = stations,
                vehicle = vehicle,
                startSocPercent = startSocPercent.coerceIn(5, 100),
                minArrivalSocPercent = minArrivalSocPercent.coerceIn(5, 50),
                preferredSpeed = preferredSpeed,
                forcedStopIds = forcedStopIds,
                excludedStopIds = excludedStopIds,
            )
        }

        // Re-assign style tags meaningfully if multiple routes exist
        if (plans.size >= 2) {
            val fastest = plans.minByOrNull { it.totalMinutes }?.routeId
            val cheapest = plans.minByOrNull { it.estimatedCostInr }?.routeId
            val best = plans.minByOrNull { it.totalMinutes + (it.estimatedCostInr * 0.04) }?.routeId
            return plans.map { plan ->
                val resolvedStyle = when (plan.routeId) {
                    best -> RouteStyle.RECOMMENDED
                    fastest -> RouteStyle.FASTEST
                    cheapest -> RouteStyle.ECONOMY
                    else -> plan.style
                }
                plan.copy(style = resolvedStyle, title = resolvedStyle.label)
            }
        }
        return plans
    }

    private fun buildPlan(
        raw: RawRoute,
        style: RouteStyle,
        stations: List<ChargingStation>,
        vehicle: EvVehicle,
        startSocPercent: Int,
        minArrivalSocPercent: Int,
        preferredSpeed: PreferredSpeed,
        forcedStopIds: Set<String>,
        excludedStopIds: Set<String>,
    ): EvRoutePlan {
        val totalDistanceKm = raw.distanceKm.coerceAtLeast(0.5)
        val totalEnergyKwh = energyRequiredKwh(totalDistanceKm, vehicle)
        val startEnergyKwh = usableEnergyKwh(vehicle, startSocPercent)
        val minReserveKwh = usableEnergyKwh(vehicle, minArrivalSocPercent)
        val usableRangeKm = estimatedRangeKm(vehicle, startSocPercent)

        val candidateAlongRoute = findStationsAlongRoute(
            routePoints = raw.points,
            totalRouteKm = totalDistanceKm,
            stations = stations,
            vehicle = vehicle,
            preferredSpeed = preferredSpeed,
            excludedStopIds = excludedStopIds,
            forcedStopIds = forcedStopIds,
        )

        val reachableDirectSoc = (((startEnergyKwh - totalEnergyKwh) / vehicle.batteryCapacityKwh) * 100.0)
            .roundToInt()

        val selectedStops = mutableListOf<RecommendedStop>()
        var currentKm = 0.0
        var currentEnergyKwh = startEnergyKwh
        var extraDetourMinutes = 0
        var totalChargeMinutes = 0
        var totalChargeCostInr = 0.0

        // Include user-forced stops in travel order first if any
        val forcedCandidates = candidateAlongRoute
            .filter { it.station.id in forcedStopIds }
            .sortedBy { it.progressKm }

        val needsAutomaticStop = (startEnergyKwh - totalEnergyKwh) < minReserveKwh

        if (forcedCandidates.isNotEmpty() || needsAutomaticStop) {
            val stopPool = if (forcedCandidates.isNotEmpty() && !needsAutomaticStop) {
                forcedCandidates
            } else {
                // Greedy corridor planning
                val remaining = candidateAlongRoute.sortedBy { it.progressKm }.toMutableList()
                val chosen = mutableListOf<ScoredCandidate>()
                var simulatedKm = 0.0
                var simulatedEnergy = startEnergyKwh

                // Always keep forced stops
                for (fc in forcedCandidates) {
                    chosen.add(fc)
                }

                var safetyIter = 0
                while (safetyIter < 6) {
                    safetyIter++
                    val distLeft = (totalDistanceKm - simulatedKm).coerceAtLeast(0.0)
                    val energyLeftNeeded = energyRequiredKwh(distLeft, vehicle)
                    if (simulatedEnergy - energyLeftNeeded >= minReserveKwh) break

                    val maxLegKm = ((simulatedEnergy - minReserveKwh * 0.5).coerceAtLeast(2.0)) *
                        vehicle.efficiencyKmPerKwh * DEFAULT_SAFETY_FACTOR
                    val reachKm = simulatedKm + maxLegKm

                    val next = remaining
                        .filter { it.progressKm in (simulatedKm + 1.5)..(reachKm + 2.0) }
                        .maxByOrNull { it.score }
                        ?: remaining.firstOrNull { it.progressKm > simulatedKm }
                        ?: break

                    if (chosen.none { it.station.id == next.station.id }) {
                        chosen.add(next)
                    }
                    simulatedKm = next.progressKm
                    simulatedEnergy = usableEnergyKwh(vehicle, 80)
                    remaining.removeAll { it.progressKm <= simulatedKm }
                }
                chosen.sortedBy { it.progressKm }
            }

            for (candidate in stopPool) {
                val legDist = (candidate.progressKm - currentKm).coerceAtLeast(0.0) + candidate.detourKm
                val legEnergy = energyRequiredKwh(legDist, vehicle)
                val arrivalEnergy = (currentEnergyKwh - legEnergy).coerceAtLeast(0.0)
                val arrivalSoc = ((arrivalEnergy / vehicle.batteryCapacityKwh) * 100.0)
                    .roundToInt()
                    .coerceIn(0, 100)

                val remainingAfterStopKm = (totalDistanceKm - candidate.progressKm).coerceAtLeast(0.0)
                val neededForFinishKwh = energyRequiredKwh(remainingAfterStopKm, vehicle) + minReserveKwh
                val desiredEnergyKwh = min(
                    usableEnergyKwh(vehicle, 85),
                    max(neededForFinishKwh, usableEnergyKwh(vehicle, 65))
                )
                val energyToAdd = (desiredEnergyKwh - arrivalEnergy).coerceAtLeast(
                    if (candidate.station.id in forcedStopIds) vehicle.batteryCapacityKwh * 0.25 else 0.0
                ).coerceAtMost((vehicle.batteryCapacityKwh - arrivalEnergy).coerceAtLeast(0.0))

                val targetSoc = (((arrivalEnergy + energyToAdd) / vehicle.batteryCapacityKwh) * 100.0)
                    .roundToInt()
                    .coerceIn(arrivalSoc, 100)

                val matchingConnector = candidate.station.connectors
                    .filter { it.type == vehicle.connectorEnum() }
                    .maxByOrNull { it.maxPowerKw }
                    ?: candidate.station.connectors.maxByOrNull { it.maxPowerKw }

                val effectiveChargeKw = min(
                    vehicle.maxDcPowerKw,
                    matchingConnector?.maxPowerKw ?: if (vehicle.isTwoWheeler) 3.3 else 30.0
                ).coerceAtLeast(if (vehicle.isTwoWheeler) 0.7 else 7.0) * 0.85 // taper & efficiency factor

                val chargeMinutes = ((energyToAdd / effectiveChargeKw) * 60.0).roundToInt().coerceAtLeast(5)
                val tariff = matchingConnector?.pricePerKwhInr ?: candidate.station.minPricePerKwh
                val cost = energyToAdd * tariff
                val detourMinutes = (candidate.detourKm * 2.4).roundToInt()

                selectedStops.add(
                    RecommendedStop(
                        station = candidate.station,
                        distanceFromStartKm = candidate.progressKm,
                        detourDistanceKm = candidate.detourKm,
                        detourMinutes = detourMinutes,
                        arrivalSocPercent = arrivalSoc,
                        targetSocPercent = targetSoc,
                        energyAddedKwh = energyToAdd,
                        chargingMinutes = chargeMinutes,
                        estimatedCostInr = cost,
                        score = candidate.score,
                        compatible = candidate.compatible,
                        manuallyAdded = candidate.station.id in forcedStopIds,
                    )
                )

                currentKm = candidate.progressKm
                currentEnergyKwh = arrivalEnergy + energyToAdd
                extraDetourMinutes += detourMinutes
                totalChargeMinutes += chargeMinutes
                totalChargeCostInr += cost
            }
        }

        val finalLegKm = (totalDistanceKm - currentKm).coerceAtLeast(0.0)
        val finalArrivalEnergy = (currentEnergyKwh - energyRequiredKwh(finalLegKm, vehicle))
            .coerceAtLeast(0.0)
        val finalArrivalSoc = ((finalArrivalEnergy / vehicle.batteryCapacityKwh) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)

        // When no stop is required, also show energy cost estimate at home/avg Pune tariff ₹14/kWh
        val estimatedCost = if (selectedStops.isNotEmpty()) {
            totalChargeCostInr
        } else {
            totalEnergyKwh * 14.0
        }

        val warning = when {
            finalArrivalSoc < 10 -> "Critical arrival battery ($finalArrivalSoc%). Lower speed or add a fast DC stop."
            finalArrivalSoc < minArrivalSocPercent && selectedStops.isEmpty() ->
                "Projected arrival ($finalArrivalSoc%) is below your $minArrivalSocPercent% reserve."
            usableRangeKm < totalDistanceKm && selectedStops.isEmpty() ->
                "No compatible station found on this corridor. Consider topping up before departure."
            else -> null
        }

        val drivingMinutes = raw.durationMinutes + extraDetourMinutes

        return EvRoutePlan(
            routeId = raw.id,
            style = style,
            title = style.label,
            summary = raw.summary,
            distanceKm = totalDistanceKm + selectedStops.sumOf { it.detourDistanceKm },
            drivingMinutes = drivingMinutes,
            chargingMinutes = totalChargeMinutes,
            totalMinutes = drivingMinutes + totalChargeMinutes,
            energyRequiredKwh = totalEnergyKwh,
            estimatedCostInr = estimatedCost,
            arrivalSocPercent = if (selectedStops.isEmpty()) reachableDirectSoc.coerceIn(0, 100) else finalArrivalSoc,
            startSocPercent = startSocPercent,
            stops = selectedStops,
            points = raw.points,
            instructions = raw.instructions,
            fromLiveApi = raw.fromLiveApi,
            reachableWithoutStop = reachableDirectSoc >= minArrivalSocPercent,
            rangeWarning = warning,
        )
    }

    private data class ScoredCandidate(
        val station: ChargingStation,
        val progressKm: Double,
        val detourKm: Double,
        val compatible: Boolean,
        val score: Double,
    )

    private fun findStationsAlongRoute(
        routePoints: List<GeoPoint>,
        totalRouteKm: Double,
        stations: List<ChargingStation>,
        vehicle: EvVehicle,
        preferredSpeed: PreferredSpeed,
        excludedStopIds: Set<String>,
        forcedStopIds: Set<String>,
    ): List<ScoredCandidate> {
        if (routePoints.size < 2) return emptyList()
        val cumDist = DoubleArray(routePoints.size)
        for (i in 1 until routePoints.size) {
            cumDist[i] = cumDist[i - 1] + haversineKm(routePoints[i - 1], routePoints[i])
        }
        val polyTotal = cumDist.last().coerceAtLeast(0.1)

        return stations.mapNotNull { station ->
            if (station.id in excludedStopIds && station.id !in forcedStopIds) return@mapNotNull null
            val forced = station.id in forcedStopIds
            val compatible = station.supports(vehicle.connectorEnum())
            if (!forced && station.maxPowerKw < preferredSpeed.minKw) return@mapNotNull null

            var bestDist = Double.MAX_VALUE
            var bestPolyKm = 0.0
            for (i in routePoints.indices) {
                val d = haversineKm(routePoints[i], station.location)
                if (d < bestDist) {
                    bestDist = d
                    bestPolyKm = cumDist[i]
                }
            }
            val corridorLimitKm = if (forced) 25.0 else 4.5
            if (bestDist > corridorLimitKm) return@mapNotNull null

            val progressKm = (bestPolyKm / polyTotal) * totalRouteKm
            val score = (if (compatible) 40.0 else 0.0) +
                (station.maxPowerKw.coerceAtMost(120.0) * 0.3) +
                (station.reliabilityScore * 0.25) +
                (if (station.availableChargers > 0) 15.0 else -10.0) -
                (bestDist * 8.0) -
                (station.minPricePerKwh * 0.6)

            ScoredCandidate(
                station = station,
                progressKm = progressKm,
                detourKm = (bestDist * 2.0).coerceAtLeast(0.2),
                compatible = compatible,
                score = score,
            )
        }
    }

    fun haversineKm(a: GeoPoint, b: GeoPoint): Double {
        val r = 6371.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLng / 2).pow(2)
        return 2 * r * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    fun decodePolyline(encoded: String): List<GeoPoint> {
        val poly = mutableListOf<GeoPoint>()
        var index = 0
        val len = encoded.length
        var lat = 0
        var lng = 0
        while (index < len) {
            var b: Int
            var shift = 0
            var result = 0
            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20 && index < len)
            val dLat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lat += dLat

            shift = 0
            result = 0
            do {
                if (index >= len) break
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20 && index < len)
            val dLng = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lng += dLng

            poly.add(GeoPoint(lat / 1e5, lng / 1e5))
        }
        return poly
    }

    fun buildIntermediatePoints(start: GeoPoint, end: GeoPoint, curveOffset: Double = 0.0, steps: Int = 18): List<GeoPoint> {
        val dx = end.longitude - start.longitude
        val dy = end.latitude - start.latitude
        val norm = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-6)
        val perpLat = -dx / norm
        val perpLng = dy / norm
        return (0..steps).map { i ->
            val t = i.toDouble() / steps
            val bulge = sin(t * Math.PI) * curveOffset
            GeoPoint(
                latitude = start.latitude + dy * t + perpLat * bulge,
                longitude = start.longitude + dx * t + perpLng * bulge,
            )
        }
    }

    fun formatDuration(minutes: Int): String {
        val m = minutes.coerceAtLeast(0)
        val hrs = m / 60
        val rem = m % 60
        return when {
            hrs > 0 && rem > 0 -> "${hrs}h ${rem}m"
            hrs > 0 -> "${hrs}h"
            else -> "${rem}m"
        }
    }

    fun bearingDegrees(from: GeoPoint, to: GeoPoint): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLng = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLng) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }
}
