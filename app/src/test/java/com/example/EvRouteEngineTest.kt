package com.example

import com.example.data.seed.PuneStationsSeed
import com.example.data.seed.StarterEvsSeed
import com.example.domain.engine.EvRouteEngine
import com.example.domain.model.GeoPoint
import com.example.domain.model.RawRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EvRouteEngineTest {

    @Test
    fun usableEnergyAndRangeCalculationMatchesFormula() {
        val nexon = StarterEvsSeed.defaultLocalVehicle // 45 kWh, 7.4 km/kWh
        val usable = EvRouteEngine.usableEnergyKwh(nexon, 50)
        assertEquals(22.5, usable, 0.01)

        val range = EvRouteEngine.estimatedRangeKm(nexon, 50, safetyFactor = 1.0)
        assertEquals(166.5, range, 0.1)
    }

    @Test
    fun longCorridorWithLowBatteryRecommendsChargingStop() {
        val ev = StarterEvsSeed.defaultLocalVehicle // 45 kWh
        val route = RawRoute(
            id = "test_lonavala",
            label = "Expressway",
            summary = "Pune to Lonavala",
            distanceKm = 85.0,
            durationMinutes = 95,
            points = EvRouteEngine.buildIntermediatePoints(
                GeoPoint(18.5308, 73.8475),
                GeoPoint(18.7557, 73.4091),
            ),
            instructions = emptyList(),
            fromLiveApi = false,
        )
        val plans = EvRouteEngine.evaluateRoutes(
            rawRoutes = listOf(route),
            stations = PuneStationsSeed.stations,
            vehicle = ev,
            startSocPercent = 25, // ~83 km raw, < reserve after 85 km
            minArrivalSocPercent = 15,
        )
        assertEquals(1, plans.size)
        val plan = plans.first()
        assertTrue("Expected at least one recommended stop", plan.stops.isNotEmpty())
        assertTrue("Expected positive charging minutes", plan.chargingMinutes > 0)
    }

    @Test
    fun shortCityTripRequiresNoStop() {
        val ev = StarterEvsSeed.defaultLocalVehicle
        val route = RawRoute(
            id = "test_city",
            label = "City",
            summary = "Shivajinagar to Baner",
            distanceKm = 11.0,
            durationMinutes = 28,
            points = EvRouteEngine.buildIntermediatePoints(
                GeoPoint(18.5308, 73.8475),
                GeoPoint(18.5590, 73.7868),
            ),
            instructions = emptyList(),
            fromLiveApi = false,
        )
        val plan = EvRouteEngine.evaluateRoutes(
            rawRoutes = listOf(route),
            stations = PuneStationsSeed.stations,
            vehicle = ev,
            startSocPercent = 75,
            minArrivalSocPercent = 15,
        ).first()

        assertTrue(plan.reachableWithoutStop)
        assertTrue(plan.stops.isEmpty())
    }
}
