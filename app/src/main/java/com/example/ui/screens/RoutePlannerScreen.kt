package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.engine.EvRouteEngine
import com.example.domain.model.ChargingStation
import com.example.domain.model.ConnectorType
import com.example.domain.model.EvVehicle
import com.example.domain.model.PlaceSuggestion
import com.example.domain.model.PlugStatus
import com.example.domain.model.RouteStyle
import com.example.ui.components.DemoDataBadge
import com.example.ui.components.MapLibreRoutePlannerMap
import com.example.ui.components.StationListCard
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.AlertCoralSoft
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.OnElectric
import com.example.ui.theme.RouteEcoAmber
import com.example.ui.theme.RouteFastBlue
import com.example.ui.theme.RoutePrimaryEmerald
import com.example.viewmodel.LocationStatus
import com.example.viewmodel.RoutePlannerUiState
import kotlin.math.roundToInt

private fun routeColor(style: RouteStyle): Color = when (style) {
    RouteStyle.RECOMMENDED -> RoutePrimaryEmerald
    RouteStyle.FASTEST -> RouteFastBlue
    RouteStyle.ECONOMY -> RouteEcoAmber
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutePlannerScreen(
    state: RoutePlannerUiState,
    activeVehicle: EvVehicle,
    vehicles: List<EvVehicle>,
    stations: List<ChargingStation>,
    favouriteIds: Set<String>,
    onOpenSearch: (forOrigin: Boolean) -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSuggestionSelected: (PlaceSuggestion) -> Unit,
    onSwapLocations: () -> Unit,
    onToggleMapMode: () -> Unit,
    onSelectVehicle: (EvVehicle) -> Unit,
    onSocChanged: (Int) -> Unit,
    onSelectRoute: (String) -> Unit,
    onOpenRouteDetails: () -> Unit,
    onStationClick: (String) -> Unit,
    onFavouriteToggle: (ChargingStation) -> Unit,
    onRequestRealLocation: () -> Unit,
    contentPadding: PaddingValues,
    onOpenDirections: (String) -> Unit = onStationClick,
    locationStatus: LocationStatus = LocationStatus.LOCATING,
    isOutsidePune: Boolean = false,
    usingPuneOverride: Boolean = false,
    onUsePune: () -> Unit = {},
) {
    var vehicleMenuExpanded by remember { mutableStateOf(false) }
    var showBatterySlider by remember { mutableStateOf(false) }
    var useBrightStyle by remember { mutableStateOf(false) }
    var recenterSignal by remember { mutableStateOf(0) }
    var selectedHubId by remember { mutableStateOf<String?>(null) }
    var plugFilter by remember { mutableStateOf<ConnectorType?>(null) }

    val displayedStations = remember(stations, plugFilter) {
        if (plugFilter == null) stations else stations.filter { it.supports(plugFilter!!) }
    }
    val selectedHub = remember(selectedHubId, stations) {
        selectedHubId?.let { id -> stations.firstOrNull { it.id == id } }
    }

    val estRangeKm = EvRouteEngine.estimatedRangeKm(activeVehicle, state.socPercent).roundToInt()
    val stopCount = state.selectedPlan?.stops?.size ?: 0
    val gpsReady = locationStatus == LocationStatus.LIVE_GPS && state.originPoint != null

    Box(modifier = Modifier.fillMaxSize()) {
        if (state.mapMode) {
            MapLibreRoutePlannerMap(
                state = state,
                stations = displayedStations,
                useBrightStyle = useBrightStyle,
                recenterSignal = recenterSignal,
                selectedStationId = selectedHubId,
                plugFilter = plugFilter,
                onSelectRoute = onSelectRoute,
                onStationClick = { id -> selectedHubId = id },
                contentPadding = PaddingValues(
                    top = contentPadding.calculateTopPadding() + 148.dp,
                    bottom = contentPadding.calculateBottomPadding() + 244.dp,
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("maplibre_planner_map"),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(
                    top = contentPadding.calculateTopPadding() + 154.dp,
                    bottom = contentPadding.calculateBottomPadding() + 244.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        text = "${displayedStations.size} Chargers",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(displayedStations, key = { it.id }) { stn ->
                    StationListCard(
                        station = stn,
                        vehicleConnector = activeVehicle.connectorEnum(),
                        isFavourite = stn.id in favouriteIds,
                        onCardClick = { onStationClick(stn.id) },
                        onFavouriteToggle = { onFavouriteToggle(stn) },
                    )
                }
            }
        }

        // Top Floating Controls — Clean, Big, Easy to Read
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = contentPadding.calculateTopPadding() + 10.dp, start = 14.dp, end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        // From (Real Mobile GPS)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (!gpsReady) {
                                        recenterSignal++
                                        onRequestRealLocation()
                                    } else {
                                        onOpenSearch(true)
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 7.dp)
                                .testTag("planner_origin_field"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (gpsReady) RoutePrimaryEmerald else AlertCoral)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = when {
                                    gpsReady && state.originLabel.isNotBlank() -> state.originLabel
                                    locationStatus == LocationStatus.LOCATING -> "Tracking mobile GPS…"
                                    else -> "Tap to track mobile GPS"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (stopCount > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onOpenRouteDetails)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(ElectricGreen)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "$stopCount Charging Stop${if (stopCount > 1) "s" else ""}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DeepEmerald,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        // To (Destination)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenSearch(false) }
                                .padding(horizontal = 6.dp, vertical = 7.dp)
                                .testTag("planner_destination_field"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = AlertCoral,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = state.destinationLabel.ifBlank { "Where to?" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (state.destinationLabel.isBlank()) FontWeight.Normal else FontWeight.SemiBold,
                                color = if (state.destinationLabel.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    IconButton(
                        onClick = onSwapLocations,
                        modifier = Modifier.testTag("planner_swap_button"),
                    ) {
                        Icon(Icons.Rounded.SwapVert, "Swap start and destination", tint = DeepEmerald)
                    }
                }
            }

            // Single Clean Row: GPS Status + Plug Filters (All · CCS2 · Type 2 · CHAdeMO)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item {
                    Surface(
                        color = if (gpsReady) ElectricGreenSoft else AlertCoralSoft,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(
                            0.9.dp,
                            if (gpsReady) DeepEmerald.copy(alpha = 0.4f) else AlertCoral.copy(alpha = 0.4f)
                        ),
                        shadowElevation = 2.dp,
                        onClick = {
                            recenterSignal++
                            onRequestRealLocation()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("planner_gps_status_chip"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GpsFixed,
                                contentDescription = "Mobile GPS status",
                                tint = if (gpsReady) DeepEmerald else AlertCoral,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = when {
                                    usingPuneOverride -> "Pune"
                                    gpsReady -> "GPS Live"
                                    locationStatus == LocationStatus.LOCATING -> "GPS…"
                                    else -> "GPS Off"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (gpsReady) ForestDeep else AlertCoral,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                if (isOutsidePune) {
                    item {
                        Surface(
                            color = ForestDeep,
                            shape = RoundedCornerShape(50),
                            shadowElevation = 2.dp,
                            border = BorderStroke(0.9.dp, ElectricGreen),
                            onClick = {
                                onUsePune()
                                recenterSignal++
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("planner_use_pune_chip"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = "Switch map to Pune",
                                    tint = ElectricGreen,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Use Pune",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricGreen,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
                item {
                    val isAll = plugFilter == null
                    Surface(
                        color = if (isAll) ForestDeep else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(50),
                        shadowElevation = 2.dp,
                        border = BorderStroke(0.8.dp, if (isAll) ElectricGreen else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        onClick = { plugFilter = null },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("planner_plug_filter_all"),
                    ) {
                        Text(
                            text = "All",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isAll) ElectricGreen else MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
                items(listOf(ConnectorType.CCS2, ConnectorType.TYPE2, ConnectorType.CHADEMO), key = { it.name }) { type ->
                    val selected = plugFilter == type
                    val freeCount = stations.sumOf { it.availabilityOf(type).first }
                    val dotColor = if (freeCount > 0) Color(0xFF1FE074) else AlertCoral
                    Surface(
                        color = if (selected) ForestDeep else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(50),
                        shadowElevation = 2.dp,
                        border = BorderStroke(0.8.dp, if (selected) ElectricGreen else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        onClick = { plugFilter = if (selected) null else type },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("planner_plug_filter_${type.name.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = "${if (type == ConnectorType.TYPE2) "Type 2" else type.label} ($freeCount)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showBatterySlider) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Battery", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "${state.socPercent}% · $estRangeKm km",
                                style = MaterialTheme.typography.labelLarge,
                                color = DeepEmerald,
                            )
                        }
                        Slider(
                            value = state.socPercent.toFloat(),
                            onValueChange = { onSocChanged(it.roundToInt()) },
                            valueRange = 10f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = DeepEmerald,
                                activeTrackColor = ElectricGreen,
                            ),
                            modifier = Modifier.testTag("planner_battery_slider"),
                        )
                    }
                }
            }
        }

        // Right-side Map Control Buttons (Large 48dp touch targets)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = contentPadding.calculateBottomPadding() + 258.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = CircleShape,
                shadowElevation = 5.dp,
                onClick = onToggleMapMode,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("planner_map_list_toggle"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (state.mapMode) Icons.AutoMirrored.Rounded.List else Icons.Rounded.Map,
                        contentDescription = if (state.mapMode) "Show list" else "Show map",
                        tint = ForestDeep,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            if (state.mapMode) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = CircleShape,
                    shadowElevation = 5.dp,
                    onClick = { useBrightStyle = !useBrightStyle },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("planner_map_layer_toggle"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = "Change map view",
                            tint = if (useBrightStyle) DeepEmerald else ForestDeep,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = CircleShape,
                shadowElevation = 5.dp,
                onClick = {
                    recenterSignal++
                    onRequestRealLocation()
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("planner_my_location_fab"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MyLocation, "Track my GPS", tint = DeepEmerald, modifier = Modifier.size(22.dp))
                }
            }
        }

        // Clean Bottom Sheet
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = contentPadding.calculateBottomPadding()),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outline)
                        .align(Alignment.CenterHorizontally)
                )

                if (selectedHub != null && !state.isLoadingRoute) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = selectedHub.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (selectedHub.demoData) {
                                        DemoDataBadge("Sim")
                                    }
                                }
                                Text(
                                    text = selectedHub.locality,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { selectedHubId = null },
                                modifier = Modifier.testTag("planner_hub_close_button"),
                            ) {
                                Icon(Icons.Rounded.Close, "Close")
                            }
                        }

                        // Per-plug live status cards: CCS2, Type 2, CHAdeMO
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(ConnectorType.CCS2, ConnectorType.TYPE2, ConnectorType.CHADEMO).forEach { type ->
                                val (avail, total) = selectedHub.availabilityOf(type)
                                val status = selectedHub.plugStatusFor(type)
                                val matched = selectedHub.connectors.firstOrNull { it.type == type }
                                val accentColor = when (status) {
                                    PlugStatus.AVAILABLE -> DeepEmerald
                                    PlugStatus.LIMITED -> RouteEcoAmber
                                    PlugStatus.BUSY -> AlertCoral
                                    PlugStatus.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                val statusLabel = when (status) {
                                    PlugStatus.AVAILABLE -> "Free"
                                    PlugStatus.LIMITED -> "Limited"
                                    PlugStatus.BUSY -> "Busy"
                                    PlugStatus.NONE -> "—"
                                }
                                Surface(
                                    color = when (status) {
                                        PlugStatus.AVAILABLE -> ElectricGreenSoft.copy(alpha = 0.72f)
                                        PlugStatus.LIMITED -> Color(0xFFFEF3C7)
                                        PlugStatus.BUSY -> AlertCoralSoft
                                        PlugStatus.NONE -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.35f)),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(accentColor)
                                            )
                                            Text(
                                                text = if (type == ConnectorType.TYPE2) "Type 2" else type.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                            )
                                        }
                                        Text(
                                            text = if (total > 0) "$avail/$total $statusLabel" else "N/A",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = accentColor,
                                            maxLines = 1,
                                        )
                                        if (matched != null) {
                                            Text(
                                                text = "${matched.maxPowerKw.roundToInt()} kW",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = { onOpenDirections(selectedHub.id) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ForestDeep,
                                    contentColor = ElectricGreen,
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("planner_hub_directions_button"),
                            ) {
                                Icon(Icons.Rounded.Navigation, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Directions", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { onStationClick(selectedHub.id) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricGreen,
                                    contentColor = OnElectric,
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("planner_hub_details_button"),
                            ) {
                                Text("Open", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                } else if (state.isLoadingRoute) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = DeepEmerald, strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Finding route…", style = MaterialTheme.typography.titleSmall)
                    }
                } else if (state.selectedPlan == null) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Pune Chargers",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        val featuredHubs = remember(stations) {
                            val priority = listOf("Hinjewadi", "Wakad", "Baner", "Shivajinagar", "Pimpri", "Chinchwad")
                            priority.mapNotNull { loc -> stations.firstOrNull { it.locality.equals(loc, ignoreCase = true) } }
                        }
                        if (featuredHubs.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(featuredHubs, key = { it.id }) { hub ->
                                    Surface(
                                        color = ElectricGreenSoft,
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(0.8.dp, DeepEmerald.copy(alpha = 0.35f)),
                                        onClick = { selectedHubId = hub.id },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("planner_quick_hub_${hub.locality.lowercase()}"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Icon(Icons.Rounded.Bolt, null, tint = DeepEmerald, modifier = Modifier.size(15.dp))
                                            Text(
                                                text = hub.locality,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = ForestDeep,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = {
                                if (!gpsReady) {
                                    recenterSignal++
                                    onRequestRealLocation()
                                } else {
                                    onOpenSearch(false)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ForestDeep,
                                contentColor = ElectricGreen,
                            ),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("planner_empty_cta_button"),
                        ) {
                            Icon(
                                imageVector = if (!gpsReady) Icons.Rounded.MyLocation else Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (!gpsReady) "Track My GPS" else "Where to?",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                } else {
                    state.selectedPlan?.let { plan ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = EvRouteEngine.formatDuration(plan.totalMinutes),
                                    style = MaterialTheme.typography.displayMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "${"%.0f".format(plan.distanceKm)} km · ${plan.arrivalSocPercent}% left · ₹${"%.0f".format(plan.estimatedCostInr)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                color = ElectricGreenSoft,
                                shape = CircleShape,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (plan.rangeWarning != null) Icons.Rounded.Warning else Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = if (plan.rangeWarning != null) AlertCoral else DeepEmerald,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }

                        if (plan.rangeWarning != null) {
                            Surface(
                                color = AlertCoralSoft,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = plan.rangeWarning,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AlertCoral,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.plans, key = { it.routeId }) { alt ->
                                val selected = alt.routeId == plan.routeId
                                val tint = routeColor(alt.style)
                                Surface(
                                    color = if (selected) tint.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(if (selected) 1.5.dp else 0.dp, if (selected) tint else Color.Transparent),
                                    onClick = { onSelectRoute(alt.routeId) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("route_alt_${alt.routeId}"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(tint)
                                        )
                                        Text(
                                            text = "${alt.title.substringBefore(" ")} · ${EvRouteEngine.formatDuration(alt.totalMinutes)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                color = ElectricGreenSoft.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, DeepEmerald.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .clickable(onClick = onOpenRouteDetails),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.Bolt, null, tint = DeepEmerald, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (plan.stops.isEmpty()) "No stop" else "${plan.stops.size} stop · ${plan.chargingMinutes} min",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ForestDeep,
                                        maxLines = 1,
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    val firstStopId = plan.stops.firstOrNull()?.station?.id ?: stations.firstOrNull()?.id
                                    if (firstStopId != null) {
                                        onOpenDirections(firstStopId)
                                    } else {
                                        onOpenRouteDetails()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ForestDeep,
                                    contentColor = ElectricGreen,
                                ),
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 22.dp),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("planner_view_details_button"),
                            ) {
                                Icon(Icons.Rounded.Navigation, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Navigate", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showSearchSheet) {
        ModalBottomSheet(
            onDismissRequest = onCloseSearch,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (state.searchingOrigin) "Start Point" else "Destination",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    IconButton(onClick = onCloseSearch) {
                        Icon(Icons.Rounded.Close, "Close")
                    }
                }
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Search area or charger…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("place_search_input"),
                )
                if (state.suggestions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (state.searchQuery.trim().length < 2) "Type a place name" else "No results",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(state.suggestions, key = { it.placeId }) { sug ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSuggestionSelected(sug) }
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(ElectricGreenSoft),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.LocationOn, null, tint = DeepEmerald, modifier = Modifier.size(18.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sug.primaryText, style = MaterialTheme.typography.titleSmall)
                                    Text(sug.secondaryText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
