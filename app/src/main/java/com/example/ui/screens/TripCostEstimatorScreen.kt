package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.ElectricScooter
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.engine.ElectricityTariffPreset
import com.example.domain.engine.TripCostEstimator
import com.example.domain.model.EvVehicle
import com.example.ui.components.SmoothCardEntrance
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestCanopy
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.ForestElevated
import com.example.ui.theme.OnDarkMuted
import com.example.ui.theme.OnDarkPrimary
import com.example.ui.theme.OnElectric
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripCostEstimatorScreen(
    vehicles: List<EvVehicle>,
    activeVehicle: EvVehicle,
    initialDistanceKm: Double? = null,
    onBack: () -> Unit,
) {
    var selectedVehicle by remember(activeVehicle.id) { mutableStateOf(activeVehicle) }
    var fromArea by remember { mutableStateOf("Shivajinagar") }
    var toArea by remember { mutableStateOf("Hinjewadi Phase 2") }
    var swappedDirection by remember { mutableStateOf(false) }
    var roundTrip by remember { mutableStateOf(true) }
    var distanceKm by remember {
        mutableDoubleStateOf(
            initialDistanceKm?.coerceIn(5.0, 60.0)
                ?: TripCostEstimator.roadDistanceBetween("Shivajinagar", "Hinjewadi Phase 2").first
        )
    }
    var tariffPreset by remember { mutableStateOf(ElectricityTariffPreset.HOME) }
    var customElectricityRate by remember { mutableDoubleStateOf(ElectricityTariffPreset.HOME.ratePerKwhInr) }
    var petrolPrice by remember { mutableDoubleStateOf(TripCostEstimator.DEFAULT_PETROL_PRICE_PUNE_INR) }
    var petrolMileage by remember(selectedVehicle.id) {
        mutableDoubleStateOf(TripCostEstimator.defaultPetrolMileage(selectedVehicle))
    }
    var commuteDays by remember { mutableIntStateOf(TripCostEstimator.DEFAULT_COMMUTE_DAYS_PER_MONTH) }

    var fromExpanded by remember { mutableStateOf(false) }
    var toExpanded by remember { mutableStateOf(false) }

    val estimate = remember(
        distanceKm,
        roundTrip,
        selectedVehicle.efficiencyKmPerKwh,
        customElectricityRate,
        petrolPrice,
        petrolMileage,
        commuteDays,
    ) {
        TripCostEstimator.estimate(
            distanceKmOneWay = distanceKm,
            roundTrip = roundTrip,
            evEfficiencyKmPerKwh = selectedVehicle.efficiencyKmPerKwh,
            electricityRatePerKwhInr = customElectricityRate,
            petrolPricePerLitreInr = petrolPrice,
            petrolMileageKmPerL = petrolMileage,
            commuteDaysPerMonth = commuteDays,
        )
    }

    val maxBarCost = maxOf(estimate.evCostInr, estimate.petrolCostInr, 1.0)
    val evBarFraction by animateFloatAsState(
        targetValue = (estimate.evCostInr / maxBarCost).toFloat().coerceIn(0.06f, 1f),
        animationSpec = tween(420),
        label = "ev_cost_bar",
    )
    val petrolBarFraction by animateFloatAsState(
        targetValue = (estimate.petrolCostInr / maxBarCost).toFloat().coerceIn(0.06f, 1f),
        animationSpec = tween(420),
        label = "petrol_cost_bar",
    )

    val displayedFrom = if (swappedDirection) toArea else fromArea
    val displayedTo = if (swappedDirection) fromArea else toArea

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Trip Cost Estimator", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("cost_estimator_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Vehicle switcher (if user has multiple EVs, e.g., Car + 2-Wheeler)
            if (vehicles.size > 1) {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(vehicles, key = { it.id }) { ev ->
                            val isSelected = selectedVehicle.id == ev.id
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedVehicle = ev },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (ev.isTwoWheeler) Icons.Rounded.ElectricScooter else Icons.Rounded.DirectionsCar,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = "${ev.name.substringBefore("(").trim()} (${ev.vehicleTypeEnum().shortLabel})",
                                        maxLines = 1,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ForestDeep,
                                    selectedLabelColor = ElectricGreen,
                                    selectedLeadingIconColor = ElectricGreen,
                                ),
                                modifier = Modifier.testTag("cost_vehicle_chip_${ev.id}"),
                            )
                        }
                    }
                }
            }

            // Hero Savings Comparison Card
            item {
                SmoothCardEntrance(index = 0) {
                    Card(
                        shape = RoundedCornerShape(26.dp),
                        colors = CardDefaults.cardColors(containerColor = ForestDeep),
                        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
                        modifier = Modifier.fillMaxWidth().testTag("cost_hero_card"),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.linearGradient(listOf(ForestDeep, ForestCanopy))),
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    StatusPill(
                                        text = "${selectedVehicle.vehicleTypeEnum().shortLabel} · ${"%.1f".format(selectedVehicle.efficiencyKmPerKwh)} km/kWh",
                                        containerColor = ForestElevated,
                                        contentColor = ElectricGreen,
                                    )
                                    StatusPill(
                                        text = if (roundTrip) "Round trip · ${"%.1f".format(estimate.effectiveDistanceKm)} km"
                                        else "One-way · ${"%.1f".format(estimate.effectiveDistanceKm)} km",
                                        containerColor = ForestElevated,
                                        contentColor = OnDarkPrimary,
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (estimate.isEvCheaper) "You save per trip" else "Petrol cheaper by",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = OnDarkMuted,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = "₹${"%.0f".format(abs(estimate.savingsPerTripInr))}",
                                            style = MaterialTheme.typography.displayMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (estimate.isEvCheaper) ElectricGreen else AlertCoral,
                                            modifier = Modifier.testTag("cost_savings_value"),
                                        )
                                        if (estimate.isEvCheaper && estimate.savingsPercent > 0) {
                                            StatusPill(
                                                text = "${estimate.savingsPercent}% cheaper",
                                                containerColor = ElectricGreen,
                                                contentColor = OnElectric,
                                                modifier = Modifier.padding(bottom = 6.dp),
                                            )
                                        }
                                    }
                                }

                                // Visual Side-by-Side Comparison Bars
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ComparisonBarRow(
                                        icon = Icons.Rounded.Bolt,
                                        label = "EV Electricity (${"%.1f".format(estimate.energyKwh)} kWh)",
                                        costText = "₹${"%.0f".format(estimate.evCostInr)}",
                                        perKmText = "₹${"%.2f".format(estimate.evCostPerKmInr)}/km",
                                        fraction = evBarFraction,
                                        barColor = ElectricGreen,
                                        iconTint = ElectricGreen,
                                    )
                                    ComparisonBarRow(
                                        icon = Icons.Rounded.LocalGasStation,
                                        label = "Petrol (${"%.2f".format(estimate.petrolLitres)} L)",
                                        costText = "₹${"%.0f".format(estimate.petrolCostInr)}",
                                        perKmText = "₹${"%.2f".format(estimate.petrolCostPerKmInr)}/km",
                                        fraction = petrolBarFraction,
                                        barColor = AlertCoral,
                                        iconTint = AlertCoral,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Monthly & Yearly Savings Summary
            item {
                SmoothCardEntrance(index = 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ImpactMetricCard(
                            label = "Monthly",
                            value = "₹${formatCompactInr(estimate.monthlySavingsInr)}",
                            sub = "$commuteDays days",
                            modifier = Modifier.weight(1f),
                        )
                        ImpactMetricCard(
                            label = "Yearly",
                            value = "₹${formatCompactInr(estimate.yearlySavingsInr)}",
                            sub = "12 months",
                            modifier = Modifier.weight(1f),
                        )
                        ImpactMetricCard(
                            label = "CO₂ Saved",
                            value = "${estimate.co2SavedKgPerYear.roundToInt()} kg",
                            sub = "per year",
                            icon = Icons.Rounded.Eco,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Pune <-> PCMC Route Selector Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Pune ↔ PCMC Route",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = !roundTrip,
                                    onClick = { roundTrip = false },
                                    label = { Text("1-way") },
                                    modifier = Modifier.testTag("cost_one_way_chip"),
                                )
                                FilterChip(
                                    selected = roundTrip,
                                    onClick = { roundTrip = true },
                                    label = { Text("Round") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ElectricGreenSoft,
                                        selectedLabelColor = ForestDeep,
                                    ),
                                    modifier = Modifier.testTag("cost_round_trip_chip"),
                                )
                            }
                        }

                        // Origin <-> Destination Pickers
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    onClick = { if (!swappedDirection) fromExpanded = true else toExpanded = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("cost_from_picker"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("From", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = displayedFrom,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Icon(Icons.Rounded.ExpandMore, null, modifier = Modifier.size(18.dp))
                                    }
                                }
                                DropdownMenu(
                                    expanded = if (!swappedDirection) fromExpanded else toExpanded,
                                    onDismissRequest = { fromExpanded = false; toExpanded = false },
                                ) {
                                    val options = if (!swappedDirection) TripCostEstimator.puneOrigins else TripCostEstimator.pcmcDestinations
                                    options.forEach { area ->
                                        DropdownMenuItem(
                                            text = { Text(area) },
                                            onClick = {
                                                if (!swappedDirection) fromArea = area else toArea = area
                                                distanceKm = TripCostEstimator.roadDistanceBetween(fromArea, toArea).first
                                                fromExpanded = false
                                                toExpanded = false
                                            },
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = { swappedDirection = !swappedDirection },
                                modifier = Modifier.testTag("cost_swap_route_button"),
                            ) {
                                Surface(
                                    color = ElectricGreenSoft,
                                    shape = CircleShape,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.SwapHoriz, "Swap direction", tint = ForestDeep, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    onClick = { if (!swappedDirection) toExpanded = true else fromExpanded = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("cost_to_picker"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("To", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = displayedTo,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Icon(Icons.Rounded.ExpandMore, null, modifier = Modifier.size(18.dp))
                                    }
                                }
                                DropdownMenu(
                                    expanded = if (!swappedDirection) toExpanded else fromExpanded,
                                    onDismissRequest = { fromExpanded = false; toExpanded = false },
                                ) {
                                    val options = if (!swappedDirection) TripCostEstimator.pcmcDestinations else TripCostEstimator.puneOrigins
                                    options.forEach { area ->
                                        DropdownMenuItem(
                                            text = { Text(area) },
                                            onClick = {
                                                if (!swappedDirection) toArea = area else fromArea = area
                                                distanceKm = TripCostEstimator.roadDistanceBetween(fromArea, toArea).first
                                                fromExpanded = false
                                                toExpanded = false
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        // Popular Corridor Chips
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(TripCostEstimator.quickCorridors, key = { it.id }) { corridor ->
                                val selected = fromArea == corridor.from && toArea == corridor.to
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) ForestDeep else MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) ElectricGreen.copy(alpha = 0.5f) else Color.Transparent,
                                    ),
                                    onClick = {
                                        fromArea = corridor.from
                                        toArea = corridor.to
                                        swappedDirection = false
                                        distanceKm = corridor.roadDistanceKm
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("corridor_${corridor.id}"),
                                ) {
                                    Text(
                                        text = "${corridor.from.substringBefore(" ")} → ${corridor.to.substringBefore(" ")}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) ElectricGreen else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }

                        // Distance fine-tune slider
                        EstimatorSliderRow(
                            label = "One-way distance",
                            valueLabel = "${"%.1f".format(distanceKm)} km",
                            value = distanceKm.toFloat(),
                            valueRange = 5f..60f,
                            onValueChange = { distanceKm = (it * 2).roundToInt() / 2.0 },
                        )
                    }
                }
            }

            // Tariff & Fuel Comparison Inputs
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Charging & Fuel Rates",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ElectricityTariffPreset.entries) { preset ->
                                val selected = tariffPreset == preset &&
                                    abs(customElectricityRate - preset.ratePerKwhInr) < 0.01
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        tariffPreset = preset
                                        customElectricityRate = preset.ratePerKwhInr
                                    },
                                    label = { Text("${preset.label} · ${preset.subtitle}") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ElectricGreenSoft,
                                        selectedLabelColor = ForestDeep,
                                    ),
                                    modifier = Modifier.testTag("tariff_${preset.name.lowercase()}"),
                                )
                            }
                        }

                        EstimatorSliderRow(
                            label = "Electricity tariff",
                            valueLabel = "₹${"%.1f".format(customElectricityRate)}/kWh",
                            value = customElectricityRate.toFloat(),
                            valueRange = 5f..25f,
                            onValueChange = { customElectricityRate = (it * 2).roundToInt() / 2.0 },
                        )

                        EstimatorSliderRow(
                            label = "Petrol price (Pune)",
                            valueLabel = "₹${"%.1f".format(petrolPrice)}/L",
                            value = petrolPrice.toFloat(),
                            valueRange = 90f..120f,
                            onValueChange = { petrolPrice = (it * 2).roundToInt() / 2.0 },
                        )

                        EstimatorSliderRow(
                            label = if (selectedVehicle.isTwoWheeler) "Petrol 2W mileage" else "Petrol car mileage",
                            valueLabel = "${"%.0f".format(petrolMileage)} km/L",
                            value = petrolMileage.toFloat(),
                            valueRange = if (selectedVehicle.isTwoWheeler) 25f..75f else 8f..25f,
                            onValueChange = { petrolMileage = it.roundToInt().toDouble() },
                        )

                        EstimatorSliderRow(
                            label = "Commute days / month",
                            valueLabel = "$commuteDays days",
                            value = commuteDays.toFloat(),
                            valueRange = 1f..30f,
                            onValueChange = { commuteDays = it.roundToInt() },
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Includes ~6% charging loss & Pune urban traffic averages. Actual costs vary by tariff slab and riding/driving style.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun ComparisonBarRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    costText: String,
    perKmText: String,
    fraction: Float,
    barColor: Color,
    iconTint: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(16.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = OnDarkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = costText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = OnDarkPrimary,
                )
                Text(
                    text = perKmText,
                    style = MaterialTheme.typography.labelSmall,
                    color = OnDarkMuted,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(ForestElevated),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(barColor),
            )
        }
    }
}

@Composable
private fun ImpactMetricCard(
    label: String,
    value: String,
    sub: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (icon != null) {
                    Icon(icon, null, tint = DeepEmerald, modifier = Modifier.size(14.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = DeepEmerald,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun EstimatorSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = DeepEmerald,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = DeepEmerald,
                activeTrackColor = ElectricGreen,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun formatCompactInr(amount: Double): String {
    val rounded = amount.roundToInt()
    val absVal = abs(rounded)
    val prefix = if (rounded < 0) "-" else ""
    return when {
        absVal >= 100000 -> "$prefix${"%.1f".format(absVal / 100000.0)}L"
        absVal >= 10000 -> "$prefix${"%.1f".format(absVal / 1000.0)}k"
        else -> "$prefix$absVal"
    }
}
