package com.example.domain.engine

import com.example.domain.model.EvVehicle
import com.example.domain.model.VehicleType
import kotlin.math.max
import kotlin.math.roundToInt

data class CorridorRoutePreset(
    val id: String,
    val from: String,
    val to: String,
    val roadDistanceKm: Double,
    val typicalMinutes: Int,
) {
    val label: String get() = "$from → $to"
}

enum class ElectricityTariffPreset(
    val label: String,
    val subtitle: String,
    val ratePerKwhInr: Double,
) {
    HOME("Home AC", "₹8.5/kWh", 8.5),
    OFFICE("Office / Society", "₹11/kWh", 11.0),
    FAST_DC("Public DC", "₹18/kWh", 18.0),
}

data class TripCostEstimate(
    val oneWayDistanceKm: Double,
    val effectiveDistanceKm: Double,
    val roundTrip: Boolean,
    val energyKwh: Double,
    val petrolLitres: Double,
    val evCostInr: Double,
    val petrolCostInr: Double,
    val evCostPerKmInr: Double,
    val petrolCostPerKmInr: Double,
    val savingsPerTripInr: Double,
    val savingsPercent: Int,
    val monthlySavingsInr: Double,
    val yearlySavingsInr: Double,
    val co2SavedKgPerTrip: Double,
    val co2SavedKgPerYear: Double,
    val commuteDaysPerMonth: Int,
    val isEvCheaper: Boolean,
)

/**
 * Pure EV electricity vs petrol trip cost calculator tuned for Pune ↔ PCMC commutes.
 * Uses realistic road distances across Pune/PCMC corridors and auto-adjusts petrol mileage
 * defaults depending on whether the selected EV is a 4-wheeler car or a 2-wheeler scooter/bike.
 */
object TripCostEstimator {

    const val DEFAULT_PETROL_PRICE_PUNE_INR = 104.5
    const val DEFAULT_CAR_PETROL_KM_PER_L = 14.0
    const val DEFAULT_TWO_WHEELER_PETROL_KM_PER_L = 45.0
    const val DEFAULT_COMMUTE_DAYS_PER_MONTH = 22

    // Emission factors: petrol tailpipe ~2.31 kg CO2/L, India grid avg ~0.71 kg CO2/kWh
    private const val PETROL_CO2_KG_PER_L = 2.31
    private const val INDIA_GRID_CO2_KG_PER_KWH = 0.71

    val puneOrigins = listOf(
        "Shivajinagar",
        "Kothrud",
        "Baner",
        "Aundh",
        "Kharadi",
        "Hadapsar",
        "Swargate",
        "Viman Nagar",
    )

    val pcmcDestinations = listOf(
        "Hinjewadi Phase 2",
        "Wakad",
        "Pimpri",
        "Chinchwad",
        "Bhosari",
        "Akurdi",
        "Nigdi",
        "Pimple Saudagar",
    )

    // Realistic approximate road distances (km) between Pune origins and PCMC hubs
    private val corridorDistanceMap: Map<Pair<String, String>, Pair<Double, Int>> = mapOf(
        ("Shivajinagar" to "Hinjewadi Phase 2") to (19.0 to 48),
        ("Shivajinagar" to "Wakad") to (15.5 to 38),
        ("Shivajinagar" to "Pimpri") to (14.5 to 36),
        ("Shivajinagar" to "Chinchwad") to (17.5 to 42),
        ("Shivajinagar" to "Bhosari") to (15.0 to 38),
        ("Shivajinagar" to "Akurdi") to (19.5 to 46),
        ("Shivajinagar" to "Nigdi") to (22.0 to 50),
        ("Shivajinagar" to "Pimple Saudagar") to (12.0 to 30),

        ("Kothrud" to "Hinjewadi Phase 2") to (16.5 to 42),
        ("Kothrud" to "Wakad") to (13.5 to 34),
        ("Kothrud" to "Pimpri") to (17.0 to 42),
        ("Kothrud" to "Chinchwad") to (19.0 to 46),
        ("Kothrud" to "Bhosari") to (21.5 to 52),
        ("Kothrud" to "Akurdi") to (20.5 to 48),
        ("Kothrud" to "Nigdi") to (22.5 to 52),
        ("Kothrud" to "Pimple Saudagar") to (15.0 to 38),

        ("Baner" to "Hinjewadi Phase 2") to (10.5 to 28),
        ("Baner" to "Wakad") to (7.5 to 20),
        ("Baner" to "Pimpri") to (12.5 to 30),
        ("Baner" to "Chinchwad") to (14.5 to 34),
        ("Baner" to "Bhosari") to (17.5 to 42),
        ("Baner" to "Akurdi") to (16.0 to 38),
        ("Baner" to "Nigdi") to (18.0 to 42),
        ("Baner" to "Pimple Saudagar") to (9.5 to 24),

        ("Aundh" to "Hinjewadi Phase 2") to (14.0 to 35),
        ("Aundh" to "Wakad") to (9.5 to 25),
        ("Aundh" to "Pimpri") to (10.5 to 26),
        ("Aundh" to "Chinchwad") to (13.0 to 32),
        ("Aundh" to "Bhosari") to (13.5 to 34),
        ("Aundh" to "Akurdi") to (15.0 to 36),
        ("Aundh" to "Nigdi") to (17.5 to 42),
        ("Aundh" to "Pimple Saudagar") to (6.5 to 18),

        ("Kharadi" to "Hinjewadi Phase 2") to (28.5 to 68),
        ("Kharadi" to "Wakad") to (24.5 to 58),
        ("Kharadi" to "Pimpri") to (20.5 to 50),
        ("Kharadi" to "Chinchwad") to (23.0 to 56),
        ("Kharadi" to "Bhosari") to (17.0 to 42),
        ("Kharadi" to "Akurdi") to (25.5 to 60),
        ("Kharadi" to "Nigdi") to (27.0 to 64),
        ("Kharadi" to "Pimple Saudagar") to (19.5 to 48),

        ("Hadapsar" to "Hinjewadi Phase 2") to (28.0 to 70),
        ("Hadapsar" to "Wakad") to (25.0 to 62),
        ("Hadapsar" to "Pimpri") to (23.5 to 56),
        ("Hadapsar" to "Chinchwad") to (26.0 to 62),
        ("Hadapsar" to "Bhosari") to (21.5 to 52),
        ("Hadapsar" to "Akurdi") to (28.5 to 68),
        ("Hadapsar" to "Nigdi") to (30.5 to 72),
        ("Hadapsar" to "Pimple Saudagar") to (22.0 to 54),

        ("Swargate" to "Hinjewadi Phase 2") to (22.5 to 56),
        ("Swargate" to "Wakad") to (18.5 to 46),
        ("Swargate" to "Pimpri") to (17.5 to 44),
        ("Swargate" to "Chinchwad") to (20.5 to 50),
        ("Swargate" to "Bhosari") to (18.0 to 46),
        ("Swargate" to "Akurdi") to (22.5 to 54),
        ("Swargate" to "Nigdi") to (24.5 to 58),
        ("Swargate" to "Pimple Saudagar") to (15.5 to 38),

        ("Viman Nagar" to "Hinjewadi Phase 2") to (25.5 to 62),
        ("Viman Nagar" to "Wakad") to (21.5 to 52),
        ("Viman Nagar" to "Pimpri") to (16.5 to 40),
        ("Viman Nagar" to "Chinchwad") to (19.5 to 48),
        ("Viman Nagar" to "Bhosari") to (13.0 to 34),
        ("Viman Nagar" to "Akurdi") to (22.0 to 52),
        ("Viman Nagar" to "Nigdi") to (23.5 to 56),
        ("Viman Nagar" to "Pimple Saudagar") to (16.0 to 38),
    )

    val quickCorridors: List<CorridorRoutePreset> = listOf(
        CorridorRoutePreset("shv_hnj", "Shivajinagar", "Hinjewadi Phase 2", 19.0, 48),
        CorridorRoutePreset("kth_wkd", "Kothrud", "Wakad", 13.5, 34),
        CorridorRoutePreset("bnr_pmp", "Baner", "Pimpri", 12.5, 30),
        CorridorRoutePreset("aud_chd", "Aundh", "Chinchwad", 13.0, 32),
        CorridorRoutePreset("khd_wkd", "Kharadi", "Wakad", 24.5, 58),
        CorridorRoutePreset("hdp_hnj", "Hadapsar", "Hinjewadi Phase 2", 28.0, 70),
    )

    fun roadDistanceBetween(from: String, to: String): Pair<Double, Int> {
        return corridorDistanceMap[from to to] ?: (17.5 to 42)
    }

    fun defaultPetrolMileage(vehicle: EvVehicle): Double =
        if (vehicle.vehicleTypeEnum() == VehicleType.TWO_WHEELER) {
            DEFAULT_TWO_WHEELER_PETROL_KM_PER_L
        } else {
            DEFAULT_CAR_PETROL_KM_PER_L
        }

    fun estimate(
        distanceKmOneWay: Double,
        roundTrip: Boolean,
        evEfficiencyKmPerKwh: Double,
        electricityRatePerKwhInr: Double,
        petrolPricePerLitreInr: Double,
        petrolMileageKmPerL: Double,
        commuteDaysPerMonth: Int = DEFAULT_COMMUTE_DAYS_PER_MONTH,
    ): TripCostEstimate {
        val safeOneWay = distanceKmOneWay.coerceAtLeast(1.0)
        val totalDistance = if (roundTrip) safeOneWay * 2.0 else safeOneWay
        val safeEvEff = evEfficiencyKmPerKwh.coerceAtLeast(1.0)
        val safePetrolEff = petrolMileageKmPerL.coerceAtLeast(1.0)
        val safeDays = commuteDaysPerMonth.coerceIn(1, 31)

        // Include ~6% AC charging / real-world urban loss margin
        val energyKwh = (totalDistance / safeEvEff) * 1.06
        val petrolLitres = totalDistance / safePetrolEff

        val evCost = energyKwh * electricityRatePerKwhInr.coerceAtLeast(0.0)
        val petrolCost = petrolLitres * petrolPricePerLitreInr.coerceAtLeast(0.0)

        val savings = petrolCost - evCost
        val savingsPct = if (petrolCost > 0.01) {
            ((savings / petrolCost) * 100.0).roundToInt().coerceIn(-99, 99)
        } else {
            0
        }

        val co2SavedTrip = max(0.0, (petrolLitres * PETROL_CO2_KG_PER_L) - (energyKwh * INDIA_GRID_CO2_KG_PER_KWH))
        val monthlySavings = savings * safeDays
        val yearlySavings = monthlySavings * 12.0
        val yearlyCo2 = co2SavedTrip * safeDays * 12.0

        return TripCostEstimate(
            oneWayDistanceKm = safeOneWay,
            effectiveDistanceKm = totalDistance,
            roundTrip = roundTrip,
            energyKwh = energyKwh,
            petrolLitres = petrolLitres,
            evCostInr = evCost,
            petrolCostInr = petrolCost,
            evCostPerKmInr = evCost / totalDistance,
            petrolCostPerKmInr = petrolCost / totalDistance,
            savingsPerTripInr = savings,
            savingsPercent = savingsPct,
            monthlySavingsInr = monthlySavings,
            yearlySavingsInr = yearlySavings,
            co2SavedKgPerTrip = co2SavedTrip,
            co2SavedKgPerYear = yearlyCo2,
            commuteDaysPerMonth = safeDays,
            isEvCheaper = savings >= 0.0,
        )
    }
}
