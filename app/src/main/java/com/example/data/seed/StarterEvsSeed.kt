package com.example.data.seed

import com.example.domain.model.ConnectorType
import com.example.domain.model.EvVehicle

/**
 * Starter popular Indian EV profiles confirmed by the user.
 * Specs grounded in official Indian variant data (CCS2 DC fast charging).
 */
object StarterEvsSeed {

    fun starterVehicles(userId: String): List<Pair<String, EvVehicle>> = listOf(
        "preset_nexon_ev_45" to EvVehicle(
            userId = userId,
            name = "Tata Nexon.ev LR (45)",
            make = "Tata Motors",
            batteryCapacityKwh = 45.0,
            efficiencyKmPerKwh = 7.4,
            maxDcPowerKw = 60.0,
            connectorType = ConnectorType.CCS2.name,
            currentSocPercent = 76,
            active = true,
            starterPreset = true,
        ),
        "preset_mg_zs_ev" to EvVehicle(
            userId = userId,
            name = "MG ZS EV",
            make = "MG Motor",
            batteryCapacityKwh = 50.3,
            efficiencyKmPerKwh = 7.1,
            maxDcPowerKw = 50.0,
            connectorType = ConnectorType.CCS2.name,
            currentSocPercent = 68,
            active = false,
            starterPreset = true,
        ),
        "preset_byd_atto3" to EvVehicle(
            userId = userId,
            name = "BYD Atto 3 ER",
            make = "BYD",
            batteryCapacityKwh = 60.48,
            efficiencyKmPerKwh = 7.3,
            maxDcPowerKw = 80.0,
            connectorType = ConnectorType.CCS2.name,
            currentSocPercent = 82,
            active = false,
            starterPreset = true,
        ),
        "preset_xuv400_pro" to EvVehicle(
            userId = userId,
            name = "Mahindra XUV400 EL Pro",
            make = "Mahindra",
            batteryCapacityKwh = 39.4,
            efficiencyKmPerKwh = 7.0,
            maxDcPowerKw = 50.0,
            connectorType = ConnectorType.CCS2.name,
            currentSocPercent = 62,
            active = false,
            starterPreset = true,
        ),
    )

    val defaultLocalVehicle = EvVehicle(
        id = "preset_nexon_ev_45",
        name = "Tata Nexon.ev LR (45)",
        make = "Tata Motors",
        batteryCapacityKwh = 45.0,
        efficiencyKmPerKwh = 7.4,
        maxDcPowerKw = 60.0,
        connectorType = ConnectorType.CCS2.name,
        currentSocPercent = 76,
        active = true,
        starterPreset = true,
        vehicleType = com.example.domain.model.VehicleType.CAR.name,
    )

    data class TwoWheelerPreset(
        val shortLabel: String,
        val name: String,
        val make: String,
        val batteryKwh: Double,
        val efficiencyKmPerKwh: Double,
        val maxPowerKw: Double,
        val connector: ConnectorType,
    )

    val twoWheelerPresets: List<TwoWheelerPreset> = listOf(
        TwoWheelerPreset(
            shortLabel = "Ather 450X",
            name = "Ather 450X (3.7)",
            make = "Ather Energy",
            batteryKwh = 3.7,
            efficiencyKmPerKwh = 33.8,
            maxPowerKw = 3.3,
            connector = ConnectorType.TYPE2,
        ),
        TwoWheelerPreset(
            shortLabel = "Ola S1 Pro",
            name = "Ola S1 Pro (4.0)",
            make = "Ola Electric",
            batteryKwh = 4.0,
            efficiencyKmPerKwh = 37.5,
            maxPowerKw = 3.0,
            connector = ConnectorType.TYPE2,
        ),
        TwoWheelerPreset(
            shortLabel = "TVS iQube S",
            name = "TVS iQube S (3.4)",
            make = "TVS Motor",
            batteryKwh = 3.4,
            efficiencyKmPerKwh = 29.4,
            maxPowerKw = 1.5,
            connector = ConnectorType.TYPE2,
        ),
        TwoWheelerPreset(
            shortLabel = "Bajaj Chetak",
            name = "Bajaj Chetak (3.2)",
            make = "Bajaj Auto",
            batteryKwh = 3.2,
            efficiencyKmPerKwh = 31.3,
            maxPowerKw = 1.5,
            connector = ConnectorType.TYPE2,
        ),
        TwoWheelerPreset(
            shortLabel = "Revolt RV400",
            name = "Revolt RV400 Bike",
            make = "Revolt Motors",
            batteryKwh = 3.24,
            efficiencyKmPerKwh = 35.0,
            maxPowerKw = 1.8,
            connector = ConnectorType.TYPE2,
        ),
    )
}
