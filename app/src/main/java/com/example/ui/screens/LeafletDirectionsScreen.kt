package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.engine.EvRouteEngine
import com.example.domain.model.ChargingStation
import com.example.domain.model.ConnectorType
import com.example.domain.model.GeoPoint
import com.example.ui.components.MapLibreDirectionsMap
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.OnDarkMuted
import com.example.ui.theme.OnDarkPrimary
import com.example.ui.theme.OnElectric
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

private data class NavStep(
    val instruction: String,
    val distanceText: String,
    val type: String,
    val modifier: String,
    val location: GeoPoint?,
)

private data class OsrmDirectionResult(
    val distanceKm: Double,
    val durationMinutes: Int,
    val polyline: List<GeoPoint>,
    val steps: List<NavStep>,
    val isLiveRoadRoute: Boolean,
)

private fun maneuverIcon(type: String, modifier: String): ImageVector {
    val t = type.lowercase()
    val m = modifier.lowercase()
    return when {
        t == "arrive" -> Icons.Rounded.Flag
        t.contains("roundabout") || t.contains("rotary") -> Icons.Rounded.RoundaboutRight
        m.contains("uturn") -> Icons.Rounded.UTurnLeft
        m.contains("left") -> Icons.Rounded.TurnLeft
        m.contains("right") -> Icons.Rounded.TurnRight
        else -> Icons.Rounded.Straight
    }
}

private fun formatStepDistance(meters: Double): String =
    if (meters >= 1000.0) "%.1f km".format(meters / 1000.0) else "${meters.roundToInt().coerceAtLeast(10)} m"

@Composable
fun LeafletDirectionsScreen(
    origin: GeoPoint?,
    originLabel: String,
    station: ChargingStation?,
    preferredConnector: ConnectorType,
    gpsBearing: Float = 0f,
    onBack: () -> Unit,
    onStartCharge: (ChargingStation, ConnectorType) -> Unit,
    onBookSlot: (ChargingStation) -> Unit,
    onRequestLocation: () -> Unit = {},
) {
    val context = LocalContext.current
    if (station == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Station not found", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onBack) { Text("Back") }
            }
        }
        return
    }

    var directionState by remember(station.id) { mutableStateOf<OsrmDirectionResult?>(null) }
    var lastFetchedOrigin by remember(station.id) { mutableStateOf<GeoPoint?>(null) }
    var isLoadingRoute by remember(station.id) { mutableStateOf(false) }
    var showAllSteps by remember { mutableStateOf(false) }
    var useBrightStyle by remember { mutableStateOf(false) }
    var isNavigating by remember { mutableStateOf(false) }
    var recenterSignal by remember { mutableStateOf(0) }

    // Fetch live road route initially and refresh whenever user moves > 120m
    LaunchedEffect(origin, station.id) {
        if (origin == null) return@LaunchedEffect
        val movedKm = lastFetchedOrigin?.let { EvRouteEngine.haversineKm(it, origin) } ?: Double.MAX_VALUE
        if (directionState == null || movedKm >= 0.12) {
            isLoadingRoute = directionState == null
            val res = fetchOsrmDirections(origin, station.location)
            directionState = res
            lastFetchedOrigin = origin
            isLoadingRoute = false
        }
    }

    val routeResult = directionState ?: remember(origin, station.id) {
        if (origin != null) {
            val straightKm = EvRouteEngine.haversineKm(origin, station.location).coerceAtLeast(0.1)
            OsrmDirectionResult(
                distanceKm = straightKm,
                durationMinutes = (straightKm / 26.0 * 60.0).roundToInt().coerceAtLeast(1),
                polyline = listOf(origin, station.location),
                steps = emptyList(),
                isLiveRoadRoute = false,
            )
        } else {
            OsrmDirectionResult(
                distanceKm = station.distanceKm.coerceAtLeast(0.0),
                durationMinutes = 0,
                polyline = emptyList(),
                steps = emptyList(),
                isLiveRoadRoute = false,
            )
        }
    }

    // Active maneuver step tracks closest upcoming turn from real mobile GPS
    val currentStepIndex = remember(origin, routeResult.steps) {
        if (origin == null || routeResult.steps.isEmpty()) 0
        else {
            val indexed = routeResult.steps.mapIndexedNotNull { idx, step ->
                step.location?.let { loc -> idx to EvRouteEngine.haversineKm(origin, loc) }
            }
            val closestIdx = indexed.minByOrNull { it.second }?.first ?: 0
            (closestIdx + if (closestIdx < routeResult.steps.lastIndex && (indexed.firstOrNull { it.first == closestIdx }?.second ?: 1.0) < 0.04) 1 else 0)
                .coerceIn(0, routeResult.steps.lastIndex)
        }
    }

    val activeStep = routeResult.steps.getOrNull(currentStepIndex)
    val distanceToActiveStep = remember(origin, activeStep) {
        val loc = activeStep?.location
        if (origin != null && loc != null) {
            formatStepDistance(EvRouteEngine.haversineKm(origin, loc) * 1000.0)
        } else {
            activeStep?.distanceText.orEmpty()
        }
    }

    val liveRemainingKm = remember(origin, station.location, routeResult.distanceKm) {
        if (origin != null) {
            minOf(routeResult.distanceKm, EvRouteEngine.haversineKm(origin, station.location) * 1.18)
        } else {
            routeResult.distanceKm
        }
    }
    val liveEtaMins = remember(origin, liveRemainingKm, routeResult.durationMinutes) {
        if (origin == null) 0
        else if (routeResult.durationMinutes > 0 && routeResult.distanceKm > 0.2) {
            ((liveRemainingKm / routeResult.distanceKm) * routeResult.durationMinutes).roundToInt().coerceAtLeast(1)
        } else {
            (liveRemainingKm / 26.0 * 60.0).roundToInt().coerceAtLeast(1)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFFEEF4F0))) {
        MapLibreDirectionsMap(
            origin = origin,
            station = station,
            polylinePoints = routeResult.polyline,
            isDashed = !routeResult.isLiveRoadRoute,
            useBrightStyle = useBrightStyle,
            recenterSignal = recenterSignal,
            followGpsMode = isNavigating && origin != null,
            gpsBearing = gpsBearing,
            contentPadding = PaddingValues(
                top = if (isNavigating && activeStep != null) 142.dp else 96.dp,
                bottom = 220.dp,
            ),
            modifier = Modifier
                .fillMaxSize()
                .testTag("maplibre_directions_map"),
        )

        // Google Maps–style Top Banner (Live Turn Banner during Navigation, Clean Header in Preview)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isNavigating && activeStep != null) {
                Surface(
                    color = ForestDeep,
                    shape = RoundedCornerShape(22.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ElectricGreen),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = maneuverIcon(activeStep.type, activeStep.modifier),
                                contentDescription = activeStep.instruction,
                                tint = OnElectric,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = distanceToActiveStep.ifBlank { "Ahead" },
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = ElectricGreen,
                            )
                            Text(
                                text = activeStep.instruction,
                                style = MaterialTheme.typography.titleSmall,
                                color = OnDarkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = CircleShape,
                            onClick = { isNavigating = false },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Close, "Exit navigation", tint = OnDarkPrimary)
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = CircleShape,
                        shadowElevation = 5.dp,
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("directions_back_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = ForestDeep)
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(24.dp),
                        shadowElevation = 5.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(DeepEmerald)
                            )
                            Text(
                                text = station.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (isLoadingRoute) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = DeepEmerald,
                                    strokeWidth = 2.dp,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Right-side Floating Circular Controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(end = 14.dp, bottom = 224.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = CircleShape,
                shadowElevation = 5.dp,
                onClick = { useBrightStyle = !useBrightStyle },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("directions_layer_toggle"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.Layers,
                        "Switch map style",
                        tint = if (useBrightStyle) DeepEmerald else ForestDeep,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = CircleShape,
                shadowElevation = 5.dp,
                onClick = {
                    if (origin == null) onRequestLocation()
                    recenterSignal++
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("directions_recenter_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MyLocation, "Recenter on GPS", tint = DeepEmerald, modifier = Modifier.size(22.dp))
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = CircleShape,
                shadowElevation = 5.dp,
                onClick = { openGoogleMapsNavigation(context, station) },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("directions_external_maps_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open in Google Maps", tint = ForestDeep, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Bottom Directions & Navigation Sheet
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (origin != null && liveEtaMins > 0) {
                                EvRouteEngine.formatDuration(liveEtaMins)
                            } else {
                                "Waiting for GPS"
                            },
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold,
                            color = DeepEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (origin != null) {
                                "${"%.1f".format(liveRemainingKm)} km · ${station.locality}"
                            } else {
                                "Tap GPS button to route from your phone"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (routeResult.steps.isNotEmpty()) {
                        Surface(
                            color = if (showAllSteps) ForestDeep else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(50),
                            onClick = { showAllSteps = !showAllSteps },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("directions_steps_toggle"),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) {
                                Text(
                                    text = if (showAllSteps) "Hide" else "Steps",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (showAllSteps) ElectricGreen else ForestDeep,
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = showAllSteps && routeResult.steps.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(routeResult.steps) { idx, step ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = maneuverIcon(step.type, step.modifier),
                                    contentDescription = null,
                                    tint = if (idx == currentStepIndex) DeepEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = step.instruction,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (idx == currentStepIndex) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = step.distanceText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepEmerald,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            if (origin == null) {
                                onRequestLocation()
                            } else {
                                isNavigating = !isNavigating
                                recenterSignal++
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isNavigating) ForestDeep else ElectricGreen,
                            contentColor = if (isNavigating) ElectricGreen else OnElectric,
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("directions_start_nav_button"),
                    ) {
                        Icon(
                            imageVector = if (origin == null) Icons.Rounded.MyLocation else Icons.Rounded.Navigation,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                origin == null -> "Enable GPS"
                                isNavigating -> "Overview"
                                else -> "Start"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Button(
                        onClick = { openGoogleMapsNavigation(context, station) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ForestDeep,
                            contentColor = OnDarkPrimary,
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("directions_gmaps_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = ElectricGreen, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Maps", style = MaterialTheme.typography.labelLarge, color = OnDarkPrimary)
                    }

                    Surface(
                        color = ElectricGreenSoft,
                        shape = CircleShape,
                        onClick = { onStartCharge(station, preferredConnector) },
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("directions_start_charge_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Bolt, "Charge here", tint = ForestDeep, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun openGoogleMapsNavigation(context: Context, station: ChargingStation) {
    val lat = station.location.latitude
    val lng = station.location.longitude
    val navUri = Uri.parse("google.navigation:q=$lat,$lng&mode=d")
    val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(station.name)})")
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, navUri))
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
        } catch (_: Exception) {
        }
    }
}

private suspend fun fetchOsrmDirections(origin: GeoPoint, dest: GeoPoint): OsrmDirectionResult =
    withContext(Dispatchers.IO) {
        try {
            val urlStr = "https://router.project-osrm.org/route/v1/driving/" +
                "${origin.longitude},${origin.latitude};${dest.longitude},${dest.latitude}" +
                "?overview=full&geometries=geojson&steps=true"
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "NexVoltEvApp/1.0 (Android EV Route Planner)")
            }
            try {
                if (conn.responseCode != 200) {
                    throw IllegalStateException("OSRM status ${conn.responseCode}")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(body)
                val routes = root.getJSONArray("routes")
                if (routes.length() == 0) throw IllegalStateException("No route")
                val r0 = routes.getJSONObject(0)
                val distKm = r0.getDouble("distance") / 1000.0
                val durMins = (r0.getDouble("duration") / 60.0).roundToInt().coerceAtLeast(1)

                val coords = r0.getJSONObject("geometry").getJSONArray("coordinates")
                val poly = ArrayList<GeoPoint>(coords.length())
                for (i in 0 until coords.length()) {
                    val c = coords.getJSONArray(i)
                    val lng = c.getDouble(0)
                    val lat = c.getDouble(1)
                    if (lat.isFinite() && lng.isFinite()) {
                        poly.add(GeoPoint(lat, lng))
                    }
                }

                val parsedSteps = mutableListOf<NavStep>()
                val legs = r0.optJSONArray("legs")
                if (legs != null && legs.length() > 0) {
                    val steps = legs.getJSONObject(0).optJSONArray("steps")
                    if (steps != null) {
                        for (i in 0 until minOf(steps.length(), 25)) {
                            val st = steps.getJSONObject(i)
                            val roadName = st.optString("name").trim()
                            val maneuver = st.optJSONObject("maneuver")
                            val type = maneuver?.optString("type").orEmpty()
                            val mod = maneuver?.optString("modifier").orEmpty()
                            val locArr = maneuver?.optJSONArray("location")
                            val locPt = if (locArr != null && locArr.length() >= 2) {
                                val lng = locArr.optDouble(0)
                                val lat = locArr.optDouble(1)
                                if (lat.isFinite() && lng.isFinite()) GeoPoint(lat, lng) else null
                            } else null
                            val dMeters = st.optDouble("distance", 0.0)
                            val action = when (type.lowercase()) {
                                "depart" -> "Head"
                                "arrive" -> "Arrive at charger"
                                "roundabout", "rotary" -> "Take roundabout"
                                "turn" -> "Turn ${mod.ifBlank { "" }}".trim()
                                "merge" -> "Merge ${mod.ifBlank { "" }}".trim()
                                "fork" -> "Keep ${mod.ifBlank { "" }}".trim()
                                "continue" -> "Continue"
                                else -> type.replaceFirstChar { it.uppercase() }.ifBlank { "Continue" }
                            }
                            val instruction = when {
                                type.equals("arrive", ignoreCase = true) -> "Arrive at destination"
                                roadName.isNotBlank() -> "$action onto $roadName"
                                else -> action
                            }
                            parsedSteps.add(
                                NavStep(
                                    instruction = instruction,
                                    distanceText = formatStepDistance(dMeters),
                                    type = type,
                                    modifier = mod,
                                    location = locPt,
                                )
                            )
                        }
                    }
                }

                OsrmDirectionResult(
                    distanceKm = distKm,
                    durationMinutes = durMins,
                    polyline = if (poly.size >= 2) poly else listOf(origin, dest),
                    steps = parsedSteps,
                    isLiveRoadRoute = poly.size >= 2,
                )
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            val straightKm = EvRouteEngine.haversineKm(origin, dest).coerceAtLeast(0.1)
            OsrmDirectionResult(
                distanceKm = straightKm,
                durationMinutes = (straightKm / 26.0 * 60.0).roundToInt().coerceAtLeast(1),
                polyline = listOf(origin, dest),
                steps = emptyList(),
                isLiveRoadRoute = false,
            )
        }
    }
