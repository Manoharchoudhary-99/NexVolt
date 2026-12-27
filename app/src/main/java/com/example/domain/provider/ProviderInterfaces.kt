package com.example.domain.provider

import com.example.domain.model.BookingRecord
import com.example.domain.model.ChargingSessionRecord
import com.example.domain.model.ChargingStation
import com.example.domain.model.ConnectorType
import com.example.domain.model.GeoPoint
import com.example.domain.model.PlaceSuggestion
import com.example.domain.model.RawRoute
import kotlinx.coroutines.flow.Flow

/**
 * Modular, OCPI-ready provider contracts.
 * Swap demo implementations with live CPO/OCPI APIs without changing ViewModels or UI.
 */
interface ChargingStationProvider {
    suspend fun getStations(near: GeoPoint? = null): List<ChargingStation>
    suspend fun getStationById(id: String): ChargingStation?
    fun observeStations(): Flow<List<ChargingStation>>
}

interface AvailabilityProvider {
    suspend fun getAvailableConnectorCount(stationId: String, connectorType: ConnectorType): Int
    fun isLiveFeed(): Boolean
}

interface PricingProvider {
    suspend fun getTariffPerKwh(stationId: String, connectorType: ConnectorType): Double
    fun isLivePricing(): Boolean
}

interface BookingProvider {
    suspend fun createDemoBooking(
        station: ChargingStation,
        connectorType: ConnectorType,
        slotLabel: String,
        estimatedKwh: Double,
    ): Result<BookingRecord>
    suspend fun cancelBooking(bookingId: String): Result<Unit>
}

interface SessionProvider {
    suspend fun startDemoSession(
        vehicleId: String,
        vehicleName: String,
        station: ChargingStation,
        connectorType: ConnectorType,
        startSocPercent: Int,
    ): Result<String>

    suspend fun finalizeDemoSession(
        sessionId: String,
        endSocPercent: Int,
        energyKwh: Double,
        avgPowerKw: Double,
        durationSeconds: Int,
        estimatedCostInr: Double,
    ): Result<Unit>
}

interface PaymentProvider {
    suspend fun simulateUpiPayment(amountInr: Double, upiId: String): Result<String>
    fun isDemoGateway(): Boolean
}

interface RouteProvider {
    suspend fun computeRoutes(
        origin: GeoPoint,
        destination: GeoPoint,
        originLabel: String,
        destinationLabel: String,
    ): RouteFetchResult
}

data class RouteFetchResult(
    val routes: List<RawRoute>,
    val isLiveApi: Boolean,
    val statusNotice: String? = null,
)

interface PlaceSearchProvider {
    suspend fun searchPlaces(query: String, sessionToken: String): List<PlaceSuggestion>
    suspend fun resolvePlace(suggestion: PlaceSuggestion, sessionToken: String): GeoPoint?
}
