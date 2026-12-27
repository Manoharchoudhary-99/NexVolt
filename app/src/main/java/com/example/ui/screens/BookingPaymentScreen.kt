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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.BookingRecord
import com.example.domain.model.ChargingStation
import com.example.domain.model.ConnectorType
import com.example.domain.model.EvVehicle
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusPill
import com.example.util.ReceiptBillGenerator
import com.example.util.toBillData
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.OnDarkMuted
import com.example.ui.theme.OnDarkPrimary
import com.example.ui.theme.OnElectric
import com.example.viewmodel.BookingUiState

private val bookingDays = listOf("Today", "Tomorrow")
private val dayTimeSlots = listOf("9:00 AM", "11:30 AM", "2:00 PM", "5:30 PM", "7:00 PM", "8:30 PM")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingPaymentScreen(
    station: ChargingStation?,
    activeVehicle: EvVehicle,
    bookingState: BookingUiState,
    bookings: List<BookingRecord>,
    onBack: () -> Unit,
    onSubmitDemoBooking: (ChargingStation, ConnectorType, String, Double, String) -> Unit,
    onCancelBooking: (String) -> Unit,
    onDismissLatest: () -> Unit,
    customerName: String = "EV Driver",
) {
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Schedule, 1 = Bookings
    var selectedConnector by remember(station?.id) {
        mutableStateOf(
            station?.connectors?.firstOrNull { it.type == activeVehicle.connectorEnum() }?.type
                ?: station?.connectors?.firstOrNull()?.type
                ?: ConnectorType.CCS2
        )
    }
    var selectedDay by remember { mutableStateOf(bookingDays.first()) }
    var selectedTime by remember { mutableStateOf(dayTimeSlots[3]) }
    var energyKwh by remember { mutableIntStateOf(20) }
    var invoiceToView by remember { mutableStateOf<BookingRecord?>(null) }

    val activeTariff = station?.connectors?.firstOrNull { it.type == selectedConnector }?.pricePerKwhInr
        ?: station?.minPricePerKwh
        ?: 18.5
    val totalInr = energyKwh.toDouble() * activeTariff
    val slotLabel = "$selectedDay, $selectedTime"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Book Charger", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("booking_back")) {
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
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Simple Segmented Tabs
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        listOf("Schedule", "Bookings (${bookings.size})").forEachIndexed { idx, label ->
                            val selected = activeTab == idx
                            Surface(
                                color = if (selected) ForestDeep else Color.Transparent,
                                shape = RoundedCornerShape(50),
                                onClick = { activeTab = idx },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("booking_tab_$idx"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) ElectricGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (activeTab == 0 && station != null) {
                // Selected Charger Summary Header
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = station.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = station.locality,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(
                                text = "Available",
                                containerColor = ElectricGreenSoft,
                                contentColor = ForestDeep,
                            )
                        }
                    }
                }

                // Step 1: Plug
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("1. Plug", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(station.connectors) { conn ->
                                val selected = selectedConnector == conn.type
                                Surface(
                                    color = if (selected) ElectricGreenSoft else MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) DeepEmerald else MaterialTheme.colorScheme.outline),
                                    onClick = { selectedConnector = conn.type },
                                    modifier = Modifier.height(56.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = conn.type.shortLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (selected) ForestDeep else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = "${conn.maxPowerKw.toInt()} kW · ₹${"%.0f".format(conn.pricePerKwhInr)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DeepEmerald,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Step 2: Day & Time
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("2. Time", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                bookingDays.forEach { day ->
                                    val selected = selectedDay == day
                                    Surface(
                                        color = if (selected) ForestDeep else MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(50),
                                        onClick = { selectedDay = day },
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                        ) {
                                            Text(
                                                text = day,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) ElectricGreen else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(dayTimeSlots) { slot ->
                                val selected = selectedTime == slot
                                Surface(
                                    color = if (selected) ElectricGreenSoft else MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) DeepEmerald else MaterialTheme.colorScheme.outline),
                                    onClick = { selectedTime = slot },
                                    modifier = Modifier.height(50.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Schedule,
                                            null,
                                            tint = if (selected) DeepEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = slot,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) ForestDeep else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Step 3: Energy Stepper (Super simple, no fiddly slider!)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("3. Charge Amount", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(14.dp),
                                    onClick = { if (energyKwh > 5) energyKwh -= 5 },
                                    modifier = Modifier.size(50.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Remove, "Less energy", tint = ForestDeep)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "$energyKwh kWh",
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "≈ ${energyKwh * 7} km range",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepEmerald,
                                    )
                                }
                                Surface(
                                    color = ElectricGreenSoft,
                                    shape = RoundedCornerShape(14.dp),
                                    onClick = { if (energyKwh < 60) energyKwh += 5 },
                                    modifier = Modifier.size(50.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Add, "More energy", tint = ForestDeep)
                                    }
                                }
                            }
                        }
                    }
                }

                // Summary & Confirm Button
                item {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = ForestDeep),
                        modifier = Modifier.fillMaxWidth(),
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
                                Column {
                                    Text(
                                        text = slotLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = OnDarkPrimary,
                                    )
                                    Text(
                                        text = "${selectedConnector.shortLabel} · $energyKwh kWh",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnDarkMuted,
                                    )
                                }
                                Text(
                                    text = "₹%.0f".format(totalInr),
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = ElectricGreen,
                                )
                            }

                            if (!bookingState.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = bookingState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AlertCoral,
                                )
                            }

                            Button(
                                onClick = {
                                    onSubmitDemoBooking(
                                        station,
                                        selectedConnector,
                                        slotLabel,
                                        energyKwh.toDouble(),
                                        "nexvolt.driver@upi",
                                    )
                                },
                                enabled = !bookingState.isProcessing,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricGreen,
                                    contentColor = OnElectric,
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("booking_confirm_button"),
                            ) {
                                if (bookingState.isProcessing) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = OnElectric, strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Booking…", style = MaterialTheme.typography.titleSmall)
                                } else {
                                    Text(
                                        text = "Confirm Slot",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // My Bookings Tab
                if (bookings.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Rounded.ReceiptLong,
                            title = "No bookings yet",
                            subtitle = "Pick a slot to reserve your charger.",
                            actionLabel = "Book now",
                            onAction = { activeTab = 0 },
                        )
                    }
                } else {
                    items(bookings, key = { it.id }) { bk ->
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
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bk.stationName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(bk.slotLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    StatusPill(
                                        text = if (bk.status == "CONFIRMED") "Booked" else bk.status,
                                        containerColor = if (bk.status == "CONFIRMED") ElectricGreenSoft else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (bk.status == "CONFIRMED") ForestDeep else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "₹%.0f · %.0f kWh".format(bk.totalCostInr, bk.estimatedKwh),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = DeepEmerald,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = { invoiceToView = bk },
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.height(48.dp),
                                        ) {
                                            Text("Receipt")
                                        }
                                        if (bk.status == "CONFIRMED") {
                                            TextButton(
                                                onClick = { onCancelBooking(bk.id) },
                                                modifier = Modifier.height(48.dp),
                                            ) {
                                                Text("Cancel", color = AlertCoral)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val latest = bookingState.latestBooking
    if (latest != null) {
        val latestBill = remember(latest, customerName, activeVehicle) {
            latest.toBillData(customerName = customerName, vehicle = activeVehicle)
        }
        AlertDialog(
            onDismissRequest = onDismissLatest,
            icon = { Icon(Icons.Rounded.CheckCircle, null, tint = DeepEmerald, modifier = Modifier.size(36.dp)) },
            title = { Text("Slot Confirmed", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${latest.stationName} · ${latest.slotLabel}")
                    Text(
                        "Invoice: ${latestBill.invoiceNumber} · ₹${"%.2f".format(latestBill.totalAmountInr)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = DeepEmerald,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { ReceiptBillGenerator.shareOnWhatsApp(context, latestBill) },
                            colors = ButtonDefaults.buttonColors(containerColor = ForestDeep, contentColor = ElectricGreen),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("booking_confirm_share_whatsapp"),
                        ) {
                            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("WhatsApp", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = { ReceiptBillGenerator.viewOrDownloadPdf(context, latestBill) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("booking_confirm_pdf_button"),
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF Bill", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        activeTab = 1
                        onDismissLatest()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepEmerald),
                ) { Text("View Bookings") }
            },
            dismissButton = {
                TextButton(onClick = onDismissLatest) { Text("Done") }
            },
        )
    }

    invoiceToView?.let { bk ->
        val bill = remember(bk, customerName, activeVehicle) {
            bk.toBillData(customerName = customerName, vehicle = activeVehicle)
        }
        AlertDialog(
            onDismissRequest = { invoiceToView = null },
            title = {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Tax Invoice", fontWeight = FontWeight.Bold)
                    StatusPill(
                        text = if (bk.status == "CONFIRMED") "PAID" else bk.status,
                        containerColor = ElectricGreenSoft,
                        contentColor = ForestDeep,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(bill.invoiceNumber, style = MaterialTheme.typography.labelLarge, color = DeepEmerald, fontWeight = FontWeight.Bold)
                    Text(bill.stationName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("${bill.operatorName} · ${bill.locality}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${bill.slotOrDurationLabel} · ${bill.connectorType}", style = MaterialTheme.typography.bodySmall)
                    Text("Issued: ${bill.issuedAtText}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    InvoiceRow("Energy (${"%.1f".format(bill.energyKwh)} kWh)", "₹%.2f".format(bill.baseAmountInr))
                    InvoiceRow("CGST (9%)", "₹%.2f".format(bill.cgstInr))
                    InvoiceRow("SGST (9%)", "₹%.2f".format(bill.sgstInr))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    InvoiceRow("Grand Total", "₹%.2f".format(bill.totalAmountInr), bold = true)
                    Text("Ref: ${bill.paymentRef}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { ReceiptBillGenerator.shareOnWhatsApp(context, bill) },
                            colors = ButtonDefaults.buttonColors(containerColor = ForestDeep, contentColor = ElectricGreen),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("receipt_share_whatsapp_button"),
                        ) {
                            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("WhatsApp", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = { ReceiptBillGenerator.viewOrDownloadPdf(context, bill) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("receipt_download_pdf_button"),
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF Bill", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { invoiceToView = null }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun InvoiceRow(label: String, amount: String, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        )
        Text(
            amount,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}
