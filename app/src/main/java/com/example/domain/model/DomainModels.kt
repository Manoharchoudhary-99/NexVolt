package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ConnectorType(val label: String, val shortLabel: String) {
    CCS2("CCS2", "CCS2"),
    TYPE2("Type 2 AC", "T2"),
    CHADEMO("CHAdeMO", "CHA"),
    BHARAT_DC("Bharat DC-001", "DC1");

    companion object {
        fun fromRaw(raw: String?): ConnectorType =
            entries.firstOrNull { it.name == raw } ?: CCS2
    }
}

enum class VehicleType(val label: String, val shortLabel: String) {
    CAR("EV Car", "4W"),
    TWO_WHEELER("EV 2-Wheeler", "2W");

    companion object {
        fun fromRaw(raw: String?): VehicleType =
            entries.firstOrNull { it.name == raw } ?: CAR
    }
}

enum class PlugStatus {
    AVAILABLE,
    LIMITED,
    BUSY,
    NONE,
}

enum class PreferredSpeed(val label: String, val minKw: Double) {
    ALL("All speeds", 0.0),
    FAST_DC("Fast DC (30+ kW)", 30.0),
    ULTRA_FAST("Ultra-Fast (60+ kW)", 60.0);

    companion object {
        fun fromRaw(raw: String?): PreferredSpeed =
            entries.firstOrNull { it.name == raw } ?: ALL
    }
}

enum class RouteStyle(val label: String) {
    RECOMMENDED("Best EV Route"),
    FASTEST("Fastest"),
    ECONOMY("Lowest Cost")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val activeVehicleId: String = "",
    val minArrivalSoc: Int = 15,
    val preferredSpeed: String = PreferredSpeed.ALL.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class EvVehicle(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val make: String = "",
    val batteryCapacityKwh: Double = 45.0,
    val efficiencyKmPerKwh: Double = 7.4,
    val maxDcPowerKw: Double = 60.0,
    val connectorType: String = ConnectorType.CCS2.name,
    val currentSocPercent: Int = 78,
    val active: Boolean = false,
    val starterPreset: Boolean = false,
    val vehicleType: String = VehicleType.CAR.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun connectorEnum(): ConnectorType = ConnectorType.fromRaw(connectorType)
    fun vehicleTypeEnum(): VehicleType = VehicleType.fromRaw(vehicleType)
    val isTwoWheeler: Boolean get() = vehicleTypeEnum() == VehicleType.TWO_WHEELER
    fun estimatedRangeKm(safetyFactor: Double = 0.92): Double =
        (batteryCapacityKwh * (currentSocPercent.coerceIn(0, 100) / 100.0)) *
            efficiencyKmPerKwh * safetyFactor
}

@Keep
@IgnoreExtraProperties
data class FavouriteStation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val stationId: String = "",
    val name: String = "",
    val operator: String = "",
    val locality: String = "",
    val maxPowerKw: Double = 60.0,
    val pricePerKwh: Double = 18.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChargingSessionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val vehicleName: String = "",
    val stationId: String = "",
    val stationName: String = "",
    val locality: String = "",
    val connectorType: String = ConnectorType.CCS2.name,
    val startSocPercent: Int = 0,
    val endSocPercent: Int = 0,
    val energyKwh: Double = 0.0,
    val avgPowerKw: Double = 0.0,
    val durationSeconds: Int = 0,
    val estimatedCostInr: Double = 0.0,
    val demoSession: Boolean = true,
    val status: String = "COMPLETED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BookingRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val stationId: String = "",
    val stationName: String = "",
    val locality: String = "",
    val operator: String = "",
    val connectorType: String = ConnectorType.CCS2.name,
    val slotLabel: String = "",
    val estimatedKwh: Double = 20.0,
    val pricePerKwh: Double = 18.0,
    val totalCostInr: Double = 360.0,
    val upiRef: String = "",
    val invoiceNumber: String = "",
    val demoPayment: Boolean = true,
    val status: String = "CONFIRMED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
)

data class ChargerConnector(
    val type: ConnectorType,
    val maxPowerKw: Double,
    val totalCount: Int,
    val availableCount: Int,
    val pricePerKwhInr: Double,
    val isDcFast: Boolean,
)

data class ChargingStation(
    val id: String,
    val name: String,
    val operator: String,
    val locality: String,
    val address: String,
    val location: GeoPoint,
    val connectors: List<ChargerConnector>,
    val reliabilityScore: Int, // 0..100 demo reliability index
    val amenities: List<String>,
    val openHours: String,
    val bookable: Boolean,
    val demoData: Boolean = true,
    val distanceKm: Double = 0.0,
    val imageUrl: String = "",
) {
    val maxPowerKw: Double get() = connectors.maxOfOrNull { it.maxPowerKw } ?: 0.0
    val minPricePerKwh: Double get() = connectors.minOfOrNull { it.pricePerKwhInr } ?: 0.0
    val totalChargers: Int get() = connectors.sumOf { it.totalCount }
    val availableChargers: Int get() = connectors.sumOf { it.availableCount }
    val hasDcFast: Boolean get() = connectors.any { it.isDcFast }

    fun supports(connector: ConnectorType): Boolean = connectors.any { it.type == connector }

    fun availabilityOf(type: ConnectorType): Pair<Int, Int> {
        val matching = connectors.filter { it.type == type }
        if (matching.isEmpty()) return 0 to 0
        return matching.sumOf { it.availableCount } to matching.sumOf { it.totalCount }
    }

    fun plugStatusFor(type: ConnectorType): PlugStatus {
        val (avail, total) = availabilityOf(type)
        return when {
            total <= 0 -> PlugStatus.NONE
            avail <= 0 -> PlugStatus.BUSY
            avail == 1 && total >= 2 -> PlugStatus.LIMITED
            else -> PlugStatus.AVAILABLE
        }
    }

    fun overallPlugStatus(): PlugStatus {
        val total = totalChargers
        val avail = availableChargers
        return when {
            total <= 0 -> PlugStatus.NONE
            avail <= 0 -> PlugStatus.BUSY
            avail.toDouble() / total.toDouble() <= 0.4 -> PlugStatus.LIMITED
            else -> PlugStatus.AVAILABLE
        }
    }
}

data class PlaceSuggestion(
    val placeId: String,
    val primaryText: String,
    val secondaryText: String,
    val location: GeoPoint? = null,
    val fromOfflineCatalog: Boolean = false,
)

data class TurnInstruction(
    val instruction: String,
    val distanceText: String,
    val maneuver: String = "STRAIGHT",
)

data class RawRoute(
    val id: String,
    val label: String,
    val summary: String,
    val distanceKm: Double,
    val durationMinutes: Int,
    val points: List<GeoPoint>,
    val instructions: List<TurnInstruction>,
    val fromLiveApi: Boolean,
)

data class RecommendedStop(
    val station: ChargingStation,
    val distanceFromStartKm: Double,
    val detourDistanceKm: Double,
    val detourMinutes: Int,
    val arrivalSocPercent: Int,
    val targetSocPercent: Int,
    val energyAddedKwh: Double,
    val chargingMinutes: Int,
    val estimatedCostInr: Double,
    val score: Double,
    val compatible: Boolean,
    val manuallyAdded: Boolean = false,
)

data class EvRoutePlan(
    val routeId: String,
    val style: RouteStyle,
    val title: String,
    val summary: String,
    val distanceKm: Double,
    val drivingMinutes: Int,
    val chargingMinutes: Int,
    val totalMinutes: Int,
    val energyRequiredKwh: Double,
    val estimatedCostInr: Double,
    val arrivalSocPercent: Int,
    val startSocPercent: Int,
    val stops: List<RecommendedStop>,
    val points: List<GeoPoint>,
    val instructions: List<TurnInstruction>,
    val fromLiveApi: Boolean,
    val reachableWithoutStop: Boolean,
    val rangeWarning: String? = null,
)
