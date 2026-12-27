package com.example.data.repository

import com.example.data.seed.PuneStationsSeed
import com.example.domain.engine.EvRouteEngine
import com.example.domain.model.ChargingStation
import com.example.domain.model.ConnectorType
import com.example.domain.model.GeoPoint
import com.example.domain.provider.AvailabilityProvider
import com.example.domain.provider.ChargingStationProvider
import com.example.domain.provider.PaymentProvider
import com.example.domain.provider.PricingProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Demo implementations backing OCPI-ready provider contracts.
 * All returned availability/pricing/payment responses are transparently marked demo-only.
 */
class DemoStationRepository : ChargingStationProvider, AvailabilityProvider, PricingProvider {
    override suspend fun getStations(near: GeoPoint?): List<ChargingStation> {
        val ref = near ?: PuneStationsSeed.PUNE_CENTER
        return PuneStationsSeed.stations.map { stn ->
            stn.copy(distanceKm = EvRouteEngine.haversineKm(ref, stn.location))
        }.sortedBy { it.distanceKm }
    }

    override suspend fun getStationById(id: String): ChargingStation? =
        PuneStationsSeed.stations.firstOrNull { it.id == id }

    override fun observeStations(): Flow<List<ChargingStation>> =
        flowOf(PuneStationsSeed.stations)

    override suspend fun getAvailableConnectorCount(stationId: String, connectorType: ConnectorType): Int =
        PuneStationsSeed.stations.firstOrNull { it.id == stationId }
            ?.connectors?.filter { it.type == connectorType }?.sumOf { it.availableCount } ?: 0

    override fun isLiveFeed(): Boolean = false

    override suspend fun getTariffPerKwh(stationId: String, connectorType: ConnectorType): Double =
        PuneStationsSeed.stations.firstOrNull { it.id == stationId }
            ?.connectors?.firstOrNull { it.type == connectorType }?.pricePerKwhInr ?: 18.0

    override fun isLivePricing(): Boolean = false
}

class DemoUpiPaymentProvider : PaymentProvider {
    override suspend fun simulateUpiPayment(amountInr: Double, upiId: String): Result<String> {
        delay(900)
        if (!upiId.contains("@")) {
            return Result.failure(IllegalArgumentException("Enter a valid demo UPI ID (e.g. driver@upi)."))
        }
        return Result.success("DEMO-UPI-${(100000..999999).random()}")
    }

    override fun isDemoGateway(): Boolean = true
}
