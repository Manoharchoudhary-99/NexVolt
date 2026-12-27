package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ElectricScooter
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.data.seed.StarterEvsSeed
import com.example.domain.engine.EvRouteEngine
import com.example.domain.model.ChargingSessionRecord
import com.example.domain.model.ConnectorType
import com.example.domain.model.EvVehicle
import com.example.domain.model.FavouriteStation
import com.example.domain.model.PreferredSpeed
import com.example.domain.model.UserProfile
import com.example.domain.model.VehicleType
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOutFromNexVolt
import com.example.ui.components.StatusPill
import com.example.ui.components.vehicleImageRes
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.OnDarkMuted
import com.example.ui.theme.OnDarkPrimary
import com.example.ui.theme.OnElectric
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun ProfileGarageScreen(
    profile: UserProfile?,
    isGuestMode: Boolean,
    vehicles: List<EvVehicle>,
    favourites: List<FavouriteStation>,
    sessions: List<ChargingSessionRecord>,
    minArrivalSoc: Int,
    preferredSpeed: PreferredSpeed,
    onSelectActiveVehicle: (EvVehicle) -> Unit,
    onAddVehicle: (String, String, Double, Double, Double, ConnectorType, Int, VehicleType) -> Unit,
    onDeleteVehicle: (String) -> Unit,
    onMinArrivalSocChange: (Int) -> Unit,
    onPreferredSpeedChange: (PreferredSpeed) -> Unit,
    onStationClick: (String) -> Unit,
    onOpenBookings: () -> Unit,
    onSignedInFromGuest: () -> Unit,
    contentPadding: PaddingValues,
    btConnected: Boolean = false,
    btDeviceName: String? = null,
    onOpenBluetooth: () -> Unit = {},
    onBeforeSignOut: suspend () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var showAddDialog by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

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
        // Screen Title
        item {
            Text(
                text = "Profile",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        // Statiq-inspired Clean User Details Card
        item {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = ForestDeep),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(ElectricGreen),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "User avatar",
                                tint = ForestDeep,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = if (isGuestMode) "Guest" else (profile?.displayName?.takeIf { it.isNotBlank() } ?: "Driver"),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = OnDarkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (isGuestMode) "Sign in to sync" else (profile?.email?.takeIf { it.isNotBlank() } ?: "Account active"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = OnDarkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!isGuestMode) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        onBeforeSignOut()
                                        signOutFromNexVolt(credentialManager, scope)
                                    }
                                },
                                modifier = Modifier.testTag("profile_sign_out_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, "Sign out", tint = ElectricGreen)
                            }
                        }
                    }

                    if (isGuestMode) {
                        Button(
                            onClick = {
                                authError = null
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = onSignedInFromGuest,
                                    onAuthError = { authError = it },
                                    scope = scope,
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricGreen,
                                contentColor = OnElectric,
                            ),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("profile_google_sign_in_button"),
                        ) {
                            Text("Sign in with Google", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        if (!authError.isNullOrBlank()) {
                            Text(authError ?: "", style = MaterialTheme.typography.bodySmall, color = AlertCoral)
                        }
                    }
                }
            }
        }

        // Bluetooth Vehicle Connection Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, if (btConnected) DeepEmerald else MaterialTheme.colorScheme.outline),
                onClick = onOpenBluetooth,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_bluetooth_card"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (btConnected) ElectricGreen else ElectricGreenSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (btConnected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                            contentDescription = "Vehicle Bluetooth",
                            tint = ForestDeep,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Vehicle Bluetooth",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = when {
                                btConnected && !btDeviceName.isNullOrBlank() -> "Connected · $btDeviceName"
                                !btDeviceName.isNullOrBlank() -> "Saved · $btDeviceName"
                                else -> "Pair EV or OBD-II adapter"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    StatusPill(
                        text = if (btConnected) "Connected" else "Connect",
                        containerColor = if (btConnected) ForestDeep else ElectricGreenSoft,
                        contentColor = if (btConnected) ElectricGreen else ForestDeep,
                    )
                }
            }
        }

        // My Vehicles — Only the added vehicles
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "My Vehicles",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    color = ElectricGreenSoft,
                    shape = RoundedCornerShape(50),
                    onClick = { showAddDialog = true },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("profile_add_vehicle_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = ForestDeep, modifier = Modifier.size(18.dp))
                        Text("Add", style = MaterialTheme.typography.labelLarge, color = ForestDeep, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        items(vehicles, key = { it.id }) { ev ->
            val range = EvRouteEngine.estimatedRangeKm(ev, ev.currentSocPercent).roundToInt()
            val imgRes = vehicleImageRes(ev)
            val previewPainter = if (LocalInspectionMode.current) painterResource(imgRes) else null

            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    width = if (ev.active) 2.dp else 1.dp,
                    color = if (ev.active) DeepEmerald else MaterialTheme.colorScheme.outline,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = if (ev.active) 2.dp else 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectActiveVehicle(ev) }
                    .testTag("profile_vehicle_${ev.id}"),
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ForestDeep),
                    ) {
                        AsyncImage(
                            model = imgRes,
                            contentDescription = ev.name,
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 7.5f),
                        )
                        if (ev.active) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(12.dp),
                            ) {
                                StatusPill(
                                    text = "Selected",
                                    containerColor = ElectricGreen,
                                    contentColor = OnElectric,
                                    icon = Icons.Rounded.CheckCircle,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = ev.name.substringBefore("(").trim(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                StatusPill(
                                    text = ev.vehicleTypeEnum().shortLabel,
                                    containerColor = ElectricGreenSoft,
                                    contentColor = ForestDeep,
                                )
                            }
                            Text(
                                text = "${ev.connectorEnum().shortLabel} · ${ev.currentSocPercent}% · $range km",
                                style = MaterialTheme.typography.bodySmall,
                                color = DeepEmerald,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        if (!ev.active && vehicles.size > 1) {
                            IconButton(
                                onClick = { onDeleteVehicle(ev.id) },
                                modifier = Modifier.testTag("profile_delete_vehicle_${ev.id}"),
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, "Remove vehicle", tint = AlertCoral)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddVehicleDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, make, cap, eff, dcKw, conn, soc, vType ->
                onAddVehicle(name, make, cap, eff, dcKw, conn, soc, vType)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun AddVehicleDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Double, Double, Double, ConnectorType, Int, VehicleType) -> Unit,
) {
    var vehicleType by remember { mutableStateOf(VehicleType.CAR) }
    var name by remember { mutableStateOf("") }
    var make by remember { mutableStateOf("") }
    var capacity by remember { mutableStateOf("45.0") }
    var efficiency by remember { mutableStateOf("7.2") }
    var maxDc by remember { mutableStateOf("60") }
    var soc by remember { mutableStateOf("80") }
    var connector by remember { mutableStateOf(ConnectorType.CCS2) }
    var selectedPreset by remember { mutableStateOf<String?>(null) }

    fun switchType(type: VehicleType) {
        if (vehicleType == type) return
        vehicleType = type
        selectedPreset = null
        if (type == VehicleType.TWO_WHEELER) {
            capacity = "3.7"
            efficiency = "33.8"
            maxDc = "3.3"
            connector = ConnectorType.TYPE2
        } else {
            capacity = "45.0"
            efficiency = "7.2"
            maxDc = "60"
            connector = ConnectorType.CCS2
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (vehicleType == VehicleType.TWO_WHEELER) "Add EV 2-Wheeler" else "Add EV Car",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = vehicleType == VehicleType.CAR,
                        onClick = { switchType(VehicleType.CAR) },
                        leadingIcon = {
                            Icon(Icons.Rounded.DirectionsCar, null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("EV Car") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ForestDeep,
                            selectedLabelColor = ElectricGreen,
                            selectedLeadingIconColor = ElectricGreen,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_vehicle_type_car"),
                    )
                    FilterChip(
                        selected = vehicleType == VehicleType.TWO_WHEELER,
                        onClick = { switchType(VehicleType.TWO_WHEELER) },
                        leadingIcon = {
                            Icon(Icons.Rounded.ElectricScooter, null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("2-Wheeler") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ForestDeep,
                            selectedLabelColor = ElectricGreen,
                            selectedLeadingIconColor = ElectricGreen,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_vehicle_type_2w"),
                    )
                }

                if (vehicleType == VehicleType.TWO_WHEELER) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Quick presets",
                            style = MaterialTheme.typography.labelMedium,
                            color = DeepEmerald,
                            fontWeight = FontWeight.SemiBold,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(StarterEvsSeed.twoWheelerPresets, key = { it.shortLabel }) { preset ->
                                FilterChip(
                                    selected = selectedPreset == preset.shortLabel,
                                    onClick = {
                                        selectedPreset = preset.shortLabel
                                        name = preset.name
                                        make = preset.make
                                        capacity = preset.batteryKwh.toString()
                                        efficiency = preset.efficiencyKmPerKwh.toString()
                                        maxDc = preset.maxPowerKw.toString()
                                        connector = preset.connector
                                    },
                                    label = { Text(preset.shortLabel) },
                                    modifier = Modifier.testTag("preset_${preset.shortLabel.lowercase().replace(" ", "_")}"),
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (vehicleType == VehicleType.TWO_WHEELER) "Scooter / bike name" else "Car name") },
                    placeholder = { Text(if (vehicleType == VehicleType.TWO_WHEELER) "e.g. Ather 450X" else "e.g. Tata Punch EV") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_vehicle_name_input"),
                )
                OutlinedTextField(
                    value = make,
                    onValueChange = { make = it },
                    label = { Text("Brand") },
                    placeholder = { Text(if (vehicleType == VehicleType.TWO_WHEELER) "e.g. Ather, Ola, TVS" else "e.g. Tata, MG") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = capacity,
                        onValueChange = { capacity = it },
                        label = { Text("Battery kWh") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = efficiency,
                        onValueChange = { efficiency = it },
                        label = { Text("km/kWh") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maxDc,
                        onValueChange = { maxDc = it },
                        label = { Text(if (vehicleType == VehicleType.TWO_WHEELER) "Charger kW" else "Max kW") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = soc,
                        onValueChange = { soc = it },
                        label = { Text("Battery %") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ConnectorType.entries) { c ->
                        FilterChip(
                            selected = connector == c,
                            onClick = { connector = c },
                            label = { Text(c.shortLabel) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val is2W = vehicleType == VehicleType.TWO_WHEELER
                    onSave(
                        name.ifBlank { if (is2W) "My EV Scooter" else "My EV" },
                        make.ifBlank { "EV" },
                        (capacity.toDoubleOrNull() ?: if (is2W) 3.7 else 45.0).coerceIn(0.5, 200.0),
                        (efficiency.toDoubleOrNull() ?: if (is2W) 32.0 else 7.0).coerceIn(1.0, 80.0),
                        (maxDc.toDoubleOrNull() ?: if (is2W) 3.3 else 50.0).coerceIn(0.5, 500.0),
                        connector,
                        soc.toIntOrNull()?.coerceIn(0, 100) ?: 80,
                        vehicleType,
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = DeepEmerald),
                modifier = Modifier.testTag("add_vehicle_save_button"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
