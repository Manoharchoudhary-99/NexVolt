package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.remote.RealLocationPhoto
import com.example.data.remote.RealStationPhotoService
import com.example.domain.model.ChargingStation
import com.example.domain.model.ConnectorType
import com.example.domain.model.EvVehicle
import com.example.ui.components.DemoDataBadge
import com.example.ui.components.MapLibreStationLocationPreview
import com.example.ui.components.StatusPill
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.OnElectric
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StationDetailsScreen(
    station: ChargingStation?,
    activeVehicle: EvVehicle,
    isFavourite: Boolean,
    onBack: () -> Unit,
    onToggleFavourite: (ChargingStation) -> Unit,
    onBookSlot: (ChargingStation) -> Unit,
    onGetDirections: (ChargingStation) -> Unit,
    onStartDemoCharge: (ChargingStation, ConnectorType) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Charging Station", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("station_details_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (station != null) {
                        IconButton(
                            onClick = { onToggleFavourite(station) },
                            modifier = Modifier.testTag("station_details_fav"),
                        ) {
                            Icon(
                                imageVector = if (isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (isFavourite) "Remove favourite" else "Save favourite",
                                tint = if (isFavourite) DeepEmerald else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (station == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("Station unavailable", style = MaterialTheme.typography.titleMedium)
            }
            return@Scaffold
        }

        val compatible = station.supports(activeVehicle.connectorEnum())
        val preferredConnector = station.connectors
            .firstOrNull { it.type == activeVehicle.connectorEnum() }?.type
            ?: station.connectors.firstOrNull()?.type
            ?: ConnectorType.CCS2

        var photos by remember(station.id) { mutableStateOf<List<RealLocationPhoto>>(emptyList()) }
        var failedUrls by remember(station.id) { mutableStateOf<Set<String>>(emptySet()) }
        var isLoadingPhotos by remember(station.id) { mutableStateOf(true) }
        var showMapPreview by remember(station.id) { mutableStateOf(false) }

        LaunchedEffect(station.id, station.location.latitude, station.location.longitude, station.imageUrl) {
            isLoadingPhotos = true
            val fetched = RealStationPhotoService.fetchPhotosForStation(station)
            photos = fetched
            isLoadingPhotos = false
            if (fetched.isEmpty()) {
                showMapPreview = true
            }
        }

        val visiblePhotos = remember(photos, failedUrls) {
            photos.filter { it.url !in failedUrls }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                val showingMap = showMapPreview || visiblePhotos.isEmpty()

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .testTag("station_hero_container"),
                ) {
                    if (showingMap) {
                        MapLibreStationLocationPreview(
                            station = station,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("station_location_map_preview"),
                        )
                        Surface(
                            color = ForestDeep.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp),
                        ) {
                            Text(
                                text = if (isLoadingPhotos) {
                                    "Loading real photos…"
                                } else {
                                    "Live map · %.4f, %.4f".format(
                                        Locale.US,
                                        station.location.latitude,
                                        station.location.longitude,
                                    )
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                        if (isLoadingPhotos) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(14.dp)
                                    .size(20.dp),
                                strokeWidth = 2.dp,
                                color = ElectricGreen,
                            )
                        }
                    } else {
                        val pagerState = rememberPagerState(pageCount = { visiblePhotos.size })
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("station_photo_pager"),
                        ) { page ->
                            val photo = visiblePhotos[page]
                            Box(modifier = Modifier.fillMaxSize()) {
                                AsyncImage(
                                    model = photo.url,
                                    contentDescription = "${station.name} — ${photo.title}",
                                    contentScale = ContentScale.Crop,
                                    onError = {
                                        failedUrls = failedUrls + photo.url
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(72.dp)
                                        .align(Alignment.BottomCenter)
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                                            )
                                        ),
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.58f),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Text(
                                            text = photo.sourceLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        )
                                    }
                                    if (visiblePhotos.size > 1) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            repeat(visiblePhotos.size) { dotIdx ->
                                                val active = pagerState.currentPage == dotIdx
                                                Box(
                                                    modifier = Modifier
                                                        .size(if (active) 7.dp else 5.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (active) ElectricGreen else Color.White.copy(alpha = 0.6f)
                                                        ),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (visiblePhotos.isNotEmpty()) {
                        Surface(
                            onClick = { showMapPreview = !showMapPreview },
                            shape = RoundedCornerShape(14.dp),
                            color = ForestDeep.copy(alpha = 0.90f),
                            border = BorderStroke(1.dp, ElectricGreen.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("station_hero_toggle"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = if (showingMap) Icons.Rounded.PhotoLibrary else Icons.Rounded.Map,
                                    contentDescription = if (showingMap) "Show location photos" else "Show station map",
                                    tint = ElectricGreen,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (showingMap) "Photos" else "Map",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusPill(
                            text = "${station.availableChargers} of ${station.totalChargers} free",
                            containerColor = ElectricGreenSoft,
                            contentColor = ForestDeep,
                        )
                        if (compatible) {
                            StatusPill(
                                text = "Fits your car",
                                containerColor = ForestDeep,
                                contentColor = ElectricGreen,
                                icon = Icons.Rounded.CheckCircle,
                            )
                        }
                        if (station.demoData) {
                            DemoDataBadge("Simulated")
                        }
                    }
                    Text(
                        text = station.name,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = station.operator,
                        style = MaterialTheme.typography.titleSmall,
                        color = DeepEmerald,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.LocationOn, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Text(
                            text = station.address,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.AccessTime, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Text(
                            text = station.openHours,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Charging Plugs
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Charging Plugs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        station.connectors.forEach { conn ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Bolt,
                                            null,
                                            tint = if (conn.isDcFast) DeepEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Column {
                                            Text(
                                                text = conn.type.label,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                text = if (station.demoData) {
                                                    "${conn.maxPowerKw.toInt()} kW · ${conn.availableCount}/${conn.totalCount} free"
                                                } else {
                                                    "${conn.maxPowerKw.toInt()} kW · ${conn.totalCount} plug${if (conn.totalCount == 1) "" else "s"}"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Text(
                                        text = "₹%.0f/kWh".format(conn.pricePerKwhInr),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepEmerald,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Facilities
            if (station.amenities.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Facilities", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            station.amenities.forEach { amenity ->
                                StatusPill(
                                    text = amenity,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            // Actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { onStartDemoCharge(station, preferredConnector) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricGreen,
                            contentColor = OnElectric,
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("station_start_charge_button"),
                    ) {
                        Icon(Icons.Rounded.Bolt, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Start Charging", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onGetDirections(station) },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("station_directions_button"),
                        ) {
                            Icon(Icons.Rounded.Directions, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Directions", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = { onBookSlot(station) },
                            colors = ButtonDefaults.buttonColors(containerColor = ForestDeep, contentColor = ElectricGreen),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("station_book_slot_button"),
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Book Slot", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}
