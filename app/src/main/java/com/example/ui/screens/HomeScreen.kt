package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.engine.EvRouteEngine
import com.example.domain.model.ChargingSessionRecord
import com.example.domain.model.ChargingStation
import com.example.domain.model.EvVehicle
import com.example.domain.model.FavouriteStation
import com.example.domain.model.PlaceSuggestion
import com.example.domain.model.UserProfile
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NexVoltSectionHeader
import com.example.ui.components.SmoothCardEntrance
import com.example.ui.components.StationListCard
import com.example.ui.components.StatusPill
import com.example.ui.components.smoothPressScale
import com.example.ui.components.vehicleImageRes
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestCanopy
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.ForestElevated
import com.example.ui.theme.OnDarkMuted
import com.example.ui.theme.OnDarkPrimary
import com.example.ui.theme.OnElectric
import com.example.viewmodel.LocationStatus
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    profile: UserProfile?,
    activeVehicle: EvVehicle,
    socPercent: Int,
    currentLocality: String,
    locationStatus: LocationStatus,
    isLoadingStations: Boolean,
    stations: List<ChargingStation>,
    favourites: List<FavouriteStation>,
    recentStationIds: List<String>,
    sessions: List<ChargingSessionRecord>,
    activeChargingInProgress: Boolean,
    onRequestLocation: () -> Unit,
    onSearchDestinationClick: () -> Unit,
    onPlanRouteClick: () -> Unit,
    onQuickDestinationClick: (PlaceSuggestion) -> Unit,
    onStationClick: (String) -> Unit,
    onFavouriteToggle: (ChargingStation) -> Unit,
    onOpenDiscovery: () -> Unit,
    onOpenChargingSession: () -> Unit,
    onOpenProfile: () -> Unit,
    contentPadding: PaddingValues,
    isOutsidePune: Boolean = false,
    usingPuneOverride: Boolean = false,
    onUsePune: () -> Unit = {},
    onOpenVoltAi: () -> Unit = {},
    onOpenCostEstimator: () -> Unit = {},
    btConnected: Boolean = false,
    btDeviceName: String? = null,
    onOpenBluetooth: () -> Unit = {},
) {
    val firstName = profile?.displayName?.substringBefore(" ")?.takeIf { it.isNotBlank() } ?: "Driver"
    val estRangeKm = EvRouteEngine.estimatedRangeKm(activeVehicle, socPercent).roundToInt()
    val favIds = favourites.map { it.stationId }.toSet()
    val carImageRes = vehicleImageRes(activeVehicle)

    // Prioritize exact Pune & PCMC chargers sorted by GPS distance when available
    val nearbyPuneChargers = stations
        .sortedBy { if (it.distanceKm > 0.0) it.distanceKm else Double.MAX_VALUE }
        .take(4)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 14.dp,
            bottom = contentPadding.calculateBottomPadding() + 28.dp,
            start = 18.dp,
            end = 18.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Minimal Header: GPS Location Pill + Short Greeting + Profile Avatar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onRequestLocation)
                                .padding(vertical = 4.dp, horizontal = 2.dp)
                                .testTag("home_location_pill"),
                        ) {
                            if (locationStatus == LocationStatus.LOCATING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    color = DeepEmerald,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = if (locationStatus == LocationStatus.LIVE_GPS && !usingPuneOverride) Icons.Rounded.MyLocation else Icons.Rounded.LocationOn,
                                    contentDescription = "Refresh GPS",
                                    tint = DeepEmerald,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = if (currentLocality.isBlank()) "Pune" else currentLocality,
                                style = MaterialTheme.typography.labelLarge,
                                color = DeepEmerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (isOutsidePune) {
                            Surface(
                                color = ElectricGreenSoft,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(0.9.dp, DeepEmerald.copy(alpha = 0.45f)),
                                onClick = onUsePune,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_use_pune_pill"),
                            ) {
                                Text(
                                    text = "Use Pune",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ForestDeep,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = "Hi, $firstName",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        color = ElectricGreenSoft,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, DeepEmerald.copy(alpha = 0.35f)),
                        onClick = onOpenVoltAi,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_volt_ai_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Open VoltAI",
                                tint = DeepEmerald,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "VoltAI",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ForestDeep,
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenProfile,
                        modifier = Modifier.testTag("home_profile_button"),
                    ) {
                        Surface(
                            color = ForestDeep,
                            shape = CircleShape,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = "Profile",
                                    tint = ElectricGreen,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Charging Alert Banner (only when charging)
        if (activeChargingInProgress) {
            item {
                Surface(
                    color = ElectricGreen,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenChargingSession)
                        .testTag("active_charging_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.BatteryChargingFull, null, tint = OnElectric)
                            Text("Charging now", style = MaterialTheme.typography.titleMedium, color = OnElectric)
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = OnElectric)
                    }
                }
            }
        }

        // Selected EV Only Hero Card (Statiq-inspired clean minimal card)
        item {
            SmoothCardEntrance(index = 0) {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = ForestDeep),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(ForestDeep, ForestCanopy)))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    StatusPill(
                                        text = activeVehicle.connectorEnum().label,
                                        containerColor = ForestElevated,
                                        contentColor = ElectricGreen,
                                    )
                                    if (activeVehicle.isTwoWheeler) {
                                        StatusPill(
                                            text = "2W",
                                            containerColor = ElectricGreen,
                                            contentColor = OnElectric,
                                        )
                                    }
                                    Surface(
                                        color = if (btConnected) ElectricGreen else ForestElevated,
                                        shape = RoundedCornerShape(50),
                                        onClick = onOpenBluetooth,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("home_bt_vehicle_pill"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (btConnected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                                                contentDescription = "Connect vehicle via Bluetooth",
                                                tint = if (btConnected) OnElectric else ElectricGreen,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Text(
                                                text = if (btConnected) (btDeviceName?.take(8) ?: "Linked") else "BT",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (btConnected) OnElectric else OnDarkPrimary,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = activeVehicle.name.substringBefore("(").trim(),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = OnDarkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "$socPercent%",
                                    style = MaterialTheme.typography.displayMedium,
                                    color = ElectricGreen,
                                )
                                Text(
                                    text = "$estRangeKm km",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = OnDarkMuted,
                                )
                            }
                        }

                        val previewPainter = if (LocalInspectionMode.current) {
                            painterResource(carImageRes)
                        } else null

                        AsyncImage(
                            model = carImageRes,
                            contentDescription = activeVehicle.name,
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 8.5f)
                                .clip(RoundedCornerShape(18.dp)),
                        )

                        LinearProgressIndicator(
                            progress = { (socPercent / 100f).coerceIn(0f, 1f) },
                            color = ElectricGreen,
                            trackColor = ForestElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Button(
                                onClick = onPlanRouteClick,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricGreen,
                                    contentColor = OnElectric,
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("home_plan_route_button"),
                            ) {
                                Icon(Icons.Rounded.Route, null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Find Charger", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                            Surface(
                                color = ForestElevated,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, ElectricGreen.copy(alpha = 0.28f)),
                                modifier = Modifier
                                    .height(52.dp)
                                    .clickable(onClick = onOpenChargingSession)
                                    .testTag("home_demo_charge_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.Bolt, null, tint = ElectricGreen, modifier = Modifier.size(20.dp))
                                    Text("Charge", style = MaterialTheme.typography.labelLarge, color = OnDarkPrimary)
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        // Big Simple Search Bar
        item {
            val searchInteraction = remember { MutableInteractionSource() }
            SmoothCardEntrance(index = 1) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 2.dp,
                onClick = onSearchDestinationClick,
                interactionSource = searchInteraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .smoothPressScale(searchInteraction)
                    .testTag("home_search_bar"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(ElectricGreenSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search",
                            tint = DeepEmerald,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = "Where to?",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = DeepEmerald,
                    )
                }
            }
            }
        }

        // Trip Cost Estimator Card — EV vs Petrol (Pune ↔ PCMC)
        item {
            val costInteraction = remember { MutableInteractionSource() }
            SmoothCardEntrance(index = 2) {
                Surface(
                    color = ElectricGreenSoft,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, DeepEmerald.copy(alpha = 0.25f)),
                    onClick = onOpenCostEstimator,
                    interactionSource = costInteraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .smoothPressScale(costInteraction)
                        .testTag("home_cost_estimator_card"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(ForestDeep),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Calculate,
                                contentDescription = "Trip Cost Estimator",
                                tint = ElectricGreen,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = "Trip Cost Estimator",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ForestDeep,
                            )
                            Text(
                                text = "Compare EV vs Petrol · Pune ↔ PCMC",
                                style = MaterialTheme.typography.bodySmall,
                                color = DeepEmerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Open Trip Cost Estimator",
                            tint = ForestDeep,
                        )
                    }
                }
            }
        }

        // Exact Nearby Chargers in Pune
        item {
            NexVoltSectionHeader(
                title = "Nearby in Pune",
                actionText = "See all",
                onAction = onOpenDiscovery,
            )
        }

        if (isLoadingStations && nearbyPuneChargers.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = DeepEmerald, strokeWidth = 2.dp)
                        Text("Finding nearby chargers…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        } else if (nearbyPuneChargers.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.LocationOn,
                    title = "Turn on GPS",
                    subtitle = "See exact chargers near you.",
                    actionLabel = "Enable GPS",
                    onAction = onRequestLocation,
                )
            }
        } else {
            itemsIndexed(nearbyPuneChargers, key = { _, it -> it.id }) { idx, station ->
                SmoothCardEntrance(index = idx + 2) {
                    StationListCard(
                        station = station,
                        vehicleConnector = activeVehicle.connectorEnum(),
                        isFavourite = station.id in favIds,
                        onCardClick = { onStationClick(station.id) },
                        onFavouriteToggle = { onFavouriteToggle(station) },
                    )
                }
            }
        }
    }
}
