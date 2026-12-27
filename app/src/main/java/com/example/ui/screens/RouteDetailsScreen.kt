package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.engine.ElectricityTariffPreset
import com.example.domain.engine.EvRouteEngine
import com.example.domain.engine.TripCostEstimator
import com.example.domain.model.ChargingStation
import com.example.domain.model.EvRoutePlan
import com.example.domain.model.EvVehicle
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MetricChip
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestCanopy
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.OnDarkMuted
import com.example.ui.theme.OnDarkPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteDetailsScreen(
    plan: EvRoutePlan?,
    activeVehicle: EvVehicle,
    allStations: List<ChargingStation>,
    originLabel: String,
    destinationLabel: String,
    onBack: () -> Unit,
    onAddStop: (String) -> Unit,
    onRemoveStop: (String) -> Unit,
    onOpenStation: (String) -> Unit,
    onBookStation: (String) -> Unit,
    onOpenCostEstimator: (Double) -> Unit = {},
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Route Details") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("route_details_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (plan == null) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
                EmptyStatePanel(
                    icon = Icons.Rounded.Route,
                    title = "No active route calculated",
                    subtitle = "Head back to the Route Planner to select a destination.",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
            }
            return@Scaffold
        }

        val currentStopIds = plan.stops.map { it.station.id }.toSet()
        val addableStations = allStations.filter { it.id !in currentStopIds }.take(4)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Hero Route Summary Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = ForestDeep),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusPill(
                                text = plan.title,
                                containerColor = ForestCanopy,
                                contentColor = ElectricGreen,
                            )
                            StatusPill(
                                text = if (plan.fromLiveApi) "Live Route" else "Best Route",
                                containerColor = ForestCanopy,
                                contentColor = OnDarkPrimary,
                            )
                        }
                        Text(
                            text = "$originLabel → $destinationLabel",
                            style = MaterialTheme.typography.titleLarge,
                            color = OnDarkPrimary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            DarkMetric("Distance", "%.1f km".format(plan.distanceKm))
                            DarkMetric("Total Time", EvRouteEngine.formatDuration(plan.totalMinutes))
                            DarkMetric("Energy", "%.1f kWh".format(plan.energyRequiredKwh))
                            DarkMetric("Arrival", "${plan.arrivalSocPercent}%")
                        }
                        Text(
                            text = "${activeVehicle.name.substringBefore("(").trim()} · Start ${plan.startSocPercent}% · ₹${"%.0f".format(plan.estimatedCostInr)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = OnDarkMuted,
                        )
                    }
                }
            }

            // Inline EV vs Petrol Cost Comparison Card
            item {
                val quickCost = TripCostEstimator.estimate(
                    distanceKmOneWay = plan.distanceKm,
                    roundTrip = false,
                    evEfficiencyKmPerKwh = activeVehicle.efficiencyKmPerKwh,
                    electricityRatePerKwhInr = ElectricityTariffPreset.HOME.ratePerKwhInr,
                    petrolPricePerLitreInr = TripCostEstimator.DEFAULT_PETROL_PRICE_PUNE_INR,
                    petrolMileageKmPerL = TripCostEstimator.defaultPetrolMileage(activeVehicle),
                )
                Surface(
                    color = ElectricGreenSoft,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, DeepEmerald.copy(alpha = 0.25f)),
                    onClick = { onOpenCostEstimator(plan.distanceKm) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("route_details_cost_estimator_card"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(ForestDeep),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Calculate, "Cost comparison", tint = ElectricGreen, modifier = Modifier.size(19.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "EV ₹${"%.0f".format(quickCost.evCostInr)} vs Petrol ₹${"%.0f".format(quickCost.petrolCostInr)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ForestDeep,
                            )
                            Text(
                                text = if (quickCost.isEvCheaper) "Save ₹${"%.0f".format(quickCost.savingsPerTripInr)} (${quickCost.savingsPercent}%) · Tap to customize"
                                else "Tap to compare home vs fast DC rates",
                                style = MaterialTheme.typography.bodySmall,
                                color = DeepEmerald,
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Open estimator", tint = ForestDeep)
                    }
                }
            }

            // Recommended Stops in Travel Order
            item {
                Text(
                    text = "Charging Stops (${plan.stops.size})",
                    style = MaterialTheme.typography.titleLarge,
                )
            }

            if (plan.stops.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Rounded.Bolt,
                        title = "Direct route · No stop needed",
                        subtitle = "Arrival ${plan.arrivalSocPercent}%",
                    )
                }
            } else {
                items(plan.stops, key = { it.station.id }) { stop ->
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = stop.station.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        if (stop.compatible) {
                                            StatusPill("Match", ElectricGreenSoft, ForestDeep)
                                        }
                                    }
                                    Text(
                                        text = "${stop.station.operator} · ${stop.station.locality}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveStop(stop.station.id) },
                                    modifier = Modifier.testTag("remove_stop_${stop.station.id}"),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, "Remove charging stop", tint = AlertCoral)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                MetricChip("At KM", "%.1f".format(stop.distanceFromStartKm))
                                MetricChip("Detour", "+${"%.1f".format(stop.detourDistanceKm)} km")
                                MetricChip("Charge", "${stop.chargingMinutes} min")
                                MetricChip("Cost", "₹%.0f".format(stop.estimatedCostInr))
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "Battery at stop: ${stop.arrivalSocPercent}% → ${stop.targetSocPercent}% (+${"%.1f".format(stop.energyAddedKwh)} kWh)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepEmerald,
                                    )
                                    Text(
                                        "${stop.station.maxPowerKw.toInt()} kW · ₹${stop.station.minPricePerKwh}/kWh",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (stop.targetSocPercent / 100f).coerceIn(0f, 1f) },
                                    color = ElectricGreen,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onOpenStation(stop.station.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Station Info")
                                }
                                Button(
                                    onClick = { onBookStation(stop.station.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = DeepEmerald),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Book Slot")
                                }
                            }
                        }
                    }
                }
            }

            // Add another station stop
            item {
                Spacer(Modifier.height(4.dp))
                Text("Add a Charging Stop", style = MaterialTheme.typography.titleLarge)
            }
            items(addableStations, key = { "add_${it.id}" }) { stn ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stn.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${stn.locality} · ${stn.maxPowerKw.toInt()} kW · ₹${stn.minPricePerKwh}/kWh",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = { onAddStop(stn.id) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("add_stop_${stn.id}"),
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                }
            }

            // Turn-by-turn route summary
            item {
                Spacer(Modifier.height(4.dp))
                Text("Turn-by-Turn Summary", style = MaterialTheme.typography.titleLarge)
            }
            items(plan.instructions) { step ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(ElectricGreenSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Navigation, null, tint = DeepEmerald, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = step.instruction,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = step.distanceText,
                            style = MaterialTheme.typography.labelMedium,
                            color = DeepEmerald,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DarkMetric(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = OnDarkMuted)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = OnDarkPrimary)
    }
}
