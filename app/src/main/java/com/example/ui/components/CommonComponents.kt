package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.R
import com.example.domain.model.ChargingStation
import com.example.domain.model.ConnectorType
import com.example.domain.model.EvVehicle
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.RouteEcoAmber
import com.example.ui.theme.RouteEcoAmberSoft

@DrawableRes
fun vehicleImageRes(vehicle: EvVehicle): Int {
    val key = "${vehicle.id} ${vehicle.name} ${vehicle.make}".lowercase()
    return when {
        "revolt" in key || "rv400" in key || "ultraviolette" in key || "tork" in key || "kratos" in key || "bike" in key || "motorcycle" in key ->
            R.drawable.img_ev_motorcycle_1798351870041
        vehicle.isTwoWheeler || "ather" in key || "ola" in key || "iqube" in key || "chetak" in key || "scooter" in key || "vida" in key ->
            R.drawable.img_ev_scooter_1798351870411
        "mg" in key || "zs" in key -> R.drawable.img_mg_zs_ev_1798291306882
        "byd" in key || "atto" in key -> R.drawable.img_byd_atto3_1798291307756
        "xuv" in key || "mahindra" in key -> R.drawable.img_xuv400_ev_1798291309085
        else -> R.drawable.img_nexon_ev_car_1798291282772
    }
}

private val CardEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Smooth spring press-scale feedback that gives cards a soft, tactile feel.
 */
@Composable
fun Modifier.smoothPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.975f,
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "card_press_scale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Subtle staggered vertical glide + fade entrance for cards on screen open.
 */
@Composable
fun SmoothCardEntrance(
    index: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val alphaAnim = remember { Animatable(0f) }
    val offsetY = remember { Animatable(24f) }

    LaunchedEffect(Unit) {
        delay((index.coerceAtMost(6) * 55L))
        launch {
            alphaAnim.animateTo(1f, tween(durationMillis = 360, easing = CardEaseOut))
        }
        launch {
            offsetY.animateTo(0f, tween(durationMillis = 420, easing = CardEaseOut))
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            alpha = alphaAnim.value
            translationY = offsetY.value
        }
    ) {
        content()
    }
}

@Composable
fun DemoDataBadge(
    label: String = "Demo",
    darkSurface: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (darkSurface) RouteEcoAmber.copy(alpha = 0.22f) else RouteEcoAmberSoft,
        shape = RoundedCornerShape(50),
        border = BorderStroke(0.5.dp, RouteEcoAmber.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (darkSurface) Color(0xFFFFCA61) else Color(0xFF965E00),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(50),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun MetricChip(
    label: String,
    value: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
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
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
fun StationListCard(
    station: ChargingStation,
    vehicleConnector: ConnectorType,
    isFavourite: Boolean,
    onCardClick: () -> Unit,
    onFavouriteToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val compatible = station.supports(vehicleConnector)
    val interactionSource = remember { MutableInteractionSource() }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        onClick = onCardClick,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .smoothPressScale(interactionSource)
            .testTag("station_card_${station.id}"),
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
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (station.hasDcFast) ElectricGreenSoft else MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (station.hasDcFast) Icons.Rounded.Bolt else Icons.Rounded.EvStation,
                            contentDescription = null,
                            tint = if (station.hasDcFast) DeepEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = station.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${station.operator} · ${station.locality}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = onFavouriteToggle,
                    modifier = Modifier.testTag("fav_btn_${station.id}"),
                ) {
                    Icon(
                        imageVector = if (isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isFavourite) "Remove favourite" else "Save favourite",
                        tint = if (isFavourite) DeepEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    text = "${station.availableChargers}/${station.totalChargers} Free",
                    containerColor = if (station.availableChargers > 0) ElectricGreenSoft else MaterialTheme.colorScheme.errorContainer,
                    contentColor = if (station.availableChargers > 0) ForestDeep else MaterialTheme.colorScheme.error,
                )
                if (compatible) {
                    StatusPill(
                        text = vehicleConnector.shortLabel,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (!station.demoData) {
                    StatusPill(
                        text = "Live",
                        containerColor = ForestDeep,
                        contentColor = ElectricGreen,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetricChip(
                    label = "Speed",
                    value = "${station.maxPowerKw.toInt()} kW",
                    icon = Icons.Rounded.Speed,
                )
                MetricChip(
                    label = "Price",
                    value = "₹%.0f/kWh".format(station.minPricePerKwh),
                )
                MetricChip(
                    label = "Away",
                    value = if (station.distanceKm > 0.0) "%.1f km".format(station.distanceKm) else "Pune",
                    icon = Icons.Rounded.LocationOn,
                )
            }
        }
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(ElectricGreenSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = DeepEmerald,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                Surface(
                    color = ElectricGreen,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.clickable(onClick = onAction),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = ForestDeep,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun NexVoltSectionHeader(
    title: String,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (actionText != null && onAction != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelLarge,
                    color = DeepEmerald,
                )
            }
        }
    }
}
