package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.engine.EvRouteEngine
import com.example.domain.model.ChargingStation
import com.example.domain.model.ConnectorType
import com.example.domain.model.EvVehicle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.ui.platform.LocalContext
import com.example.domain.model.ChargingSessionRecord
import com.example.util.ReceiptBillGenerator
import com.example.util.toBillData
import com.example.ui.components.vehicleImageRes
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.ForestElevated
import com.example.ui.theme.OnDarkMuted
import com.example.ui.theme.OnDarkPrimary
import com.example.ui.theme.OnElectric
import com.example.viewmodel.ActiveChargingUiState
import kotlin.math.roundToInt

@Composable
fun ChargingSessionScreen(
    chargingState: ActiveChargingUiState,
    activeVehicle: EvVehicle,
    stations: List<ChargingStation>,
    onStartDemoAtStation: (ChargingStation, ConnectorType) -> Unit,
    onStopCharging: () -> Unit,
    onToggleChargingLimit: (Boolean) -> Unit,
    onTargetSocChanged: (Int) -> Unit,
    contentPadding: PaddingValues,
    customerName: String = "EV Driver",
) {
    val context = LocalContext.current
    val displaySoc = if (chargingState.isActive || chargingState.completedSaved) {
        chargingState.currentSocPercent.toInt()
    } else {
        activeVehicle.currentSocPercent
    }
    val rawProgress = (displaySoc / 100f).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 550),
        label = "battery_pill_progress",
    )
    val estRangeKm = EvRouteEngine.estimatedRangeKm(activeVehicle, displaySoc).roundToInt()
    val carImageRes = vehicleImageRes(activeVehicle)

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
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Minimal Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Charging",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        // Original Selected Vehicle Hero Visual
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(carImageRes)
                } else null

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(ForestDeep),
                ) {
                    AsyncImage(
                        model = carImageRes,
                        contentDescription = activeVehicle.name,
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f),
                    )
                }

                // Battery Fill Pill + Percentage
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animatedProgress.coerceAtLeast(0.22f))
                                .clip(RoundedCornerShape(14.dp))
                                .background(ElectricGreen),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = OnElectric,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = when {
                                    chargingState.isActive -> "Charging"
                                    chargingState.completedSaved -> "Complete"
                                    else -> "Ready"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = OnElectric,
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "$displaySoc%",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = activeVehicle.name.substringBefore("(").trim(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // 2x2 Clean Metric Cards
        item {
            val mins = chargingState.elapsedSeconds / 60
            val secs = chargingState.elapsedSeconds % 60
            val timeOrDuration = if (chargingState.isActive || chargingState.completedSaved) {
                "%02d:%02d".format(mins, secs)
            } else {
                "35 min"
            }
            val energyOrRange = if (chargingState.isActive || chargingState.completedSaved) {
                "%.1f kWh".format(chargingState.energyDeliveredKwh)
            } else {
                "$estRangeKm km"
            }
            val tariffValue = "₹%.0f/kWh".format(chargingState.tariffPerKwh)
            val portOrPower = if (chargingState.isActive) {
                "%.0f kW".format(chargingState.currentPowerKw)
            } else {
                activeVehicle.connectorEnum().shortLabel
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CleanMetricCard(
                        label = if (chargingState.isActive) "Time" else "Est. time",
                        value = timeOrDuration,
                        modifier = Modifier.weight(1f),
                    )
                    CleanMetricCard(
                        label = if (chargingState.isActive) "Energy" else "Range",
                        value = energyOrRange,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CleanMetricCard(
                        label = if (chargingState.isActive) "Cost" else "Price",
                        value = if (chargingState.isActive) "₹%.0f".format(chargingState.estimatedCostInr) else tariffValue,
                        modifier = Modifier.weight(1f),
                    )
                    CleanMetricCard(
                        label = if (chargingState.isActive) "Power" else "Plug",
                        value = portOrPower,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Charge Limit Row
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = DeepEmerald,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "Charge limit",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (chargingState.chargingLimitEnabled) {
                                Text(
                                    text = "${chargingState.targetSocPercent}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = DeepEmerald,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Switch(
                            checked = chargingState.chargingLimitEnabled,
                            onCheckedChange = onToggleChargingLimit,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = ElectricGreen,
                            ),
                            modifier = Modifier.testTag("charging_limit_switch"),
                        )
                    }
                    AnimatedVisibility(visible = chargingState.chargingLimitEnabled) {
                        Slider(
                            value = chargingState.targetSocPercent.toFloat(),
                            onValueChange = { onTargetSocChanged(it.roundToInt()) },
                            valueRange = 50f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = DeepEmerald,
                                activeTrackColor = ElectricGreen,
                            ),
                            modifier = Modifier.testTag("charging_limit_slider"),
                        )
                    }
                }
            }
        }

        // Power Curve when charging
        if (chargingState.powerHistory.size >= 2) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.Speed, null, tint = DeepEmerald, modifier = Modifier.size(18.dp))
                                Text("Speed", style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                text = "${"%.0f".format(chargingState.avgPowerKw)} kW avg",
                                style = MaterialTheme.typography.labelLarge,
                                color = DeepEmerald,
                            )
                        }
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                        ) {
                            val data = chargingState.powerHistory
                            val maxVal = (data.maxOrNull() ?: 60f).coerceAtLeast(10f)
                            val stepX = size.width / (data.size - 1).coerceAtLeast(1)
                            val path = Path()
                            data.forEachIndexed { idx, v ->
                                val x = idx * stepX
                                val y = size.height - ((v / maxVal) * size.height * 0.85f) - 4f
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                color = DeepEmerald,
                                style = Stroke(width = 4.5f, cap = StrokeCap.Round),
                            )
                        }
                    }
                }
            }
        }

        // Primary Start / Stop CTA
        if (chargingState.isActive) {
            item {
                Button(
                    onClick = onStopCharging,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricGreen,
                        contentColor = OnElectric,
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("stop_charging_button"),
                ) {
                    Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Stop Charging",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        } else {
            if (chargingState.completedSaved && chargingState.station != null) {
                item {
                    val bill = remember(
                        chargingState.sessionId,
                        chargingState.energyDeliveredKwh,
                        chargingState.estimatedCostInr,
                        customerName,
                    ) {
                        ChargingSessionRecord(
                            id = chargingState.sessionId ?: "SESSION",
                            vehicleId = activeVehicle.id,
                            vehicleName = activeVehicle.name,
                            stationId = chargingState.station.id,
                            stationName = chargingState.station.name,
                            locality = chargingState.station.locality,
                            connectorType = chargingState.connectorType.name,
                            startSocPercent = chargingState.startSocPercent,
                            endSocPercent = chargingState.currentSocPercent.toInt(),
                            energyKwh = chargingState.energyDeliveredKwh,
                            avgPowerKw = chargingState.avgPowerKw,
                            durationSeconds = chargingState.elapsedSeconds,
                            estimatedCostInr = chargingState.estimatedCostInr,
                            status = "COMPLETED",
                        ).toBillData(customerName = customerName, vehicle = activeVehicle)
                    }
                    Surface(
                        color = ElectricGreenSoft,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, DeepEmerald.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth().testTag("session_receipt_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Session Bill Ready",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = ForestDeep,
                                    )
                                    Text(
                                        text = "${bill.invoiceNumber} · ${"%.1f".format(bill.energyKwh)} kWh",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DeepEmerald,
                                    )
                                }
                                Text(
                                    text = "₹%.2f".format(bill.totalAmountInr),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = ForestDeep,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = { ReceiptBillGenerator.shareOnWhatsApp(context, bill) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestDeep, contentColor = ElectricGreen),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("session_share_whatsapp_button"),
                                ) {
                                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("WhatsApp", fontWeight = FontWeight.Bold)
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, DeepEmerald),
                                    onClick = { ReceiptBillGenerator.viewOrDownloadPdf(context, bill) },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("session_download_pdf_button"),
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.Download, null, tint = ForestDeep, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("PDF Bill", color = ForestDeep, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                val primary = stations.firstOrNull()
                if (primary != null) {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = ForestDeep),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = primary.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = OnDarkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = primary.locality,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnDarkMuted,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(ForestElevated),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.EvStation, null, tint = ElectricGreen, modifier = Modifier.size(20.dp))
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "₹%.0f".format(primary.minPricePerKwh),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = OnDarkPrimary,
                                    )
                                    Text(
                                        text = "/kWh",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnDarkMuted,
                                        modifier = Modifier.padding(bottom = 4.dp),
                                    )
                                }
                                Button(
                                    onClick = { onStartDemoAtStation(primary, activeVehicle.connectorEnum()) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricGreen,
                                        contentColor = OnElectric,
                                    ),
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 30.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .height(50.dp)
                                        .testTag("start_demo_at_${primary.id}"),
                                ) {
                                    Text("Start", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            if (stations.size > 1) {
                items(stations.drop(1).take(2), key = { it.id }) { stn ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stn.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${stn.maxPowerKw.toInt()} kW · ₹${"%.0f".format(stn.minPricePerKwh)}/kWh",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                color = ElectricGreenSoft,
                                shape = RoundedCornerShape(50),
                                onClick = { onStartDemoAtStation(stn, activeVehicle.connectorEnum()) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("start_demo_at_${stn.id}"),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                ) {
                                    Text(
                                        text = "Start",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ForestDeep,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CleanMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        shadowElevation = 1.dp,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
