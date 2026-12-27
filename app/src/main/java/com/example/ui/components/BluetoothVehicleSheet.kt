package com.example.ui.components

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.bluetooth.BluetoothUiState
import com.example.data.bluetooth.BluetoothVehicleDevice
import com.example.data.bluetooth.BluetoothVehicleManager
import com.example.data.bluetooth.BtConnectionState
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.OnDarkMuted
import com.example.ui.theme.OnDarkPrimary
import com.example.ui.theme.OnElectric

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BluetoothVehicleSheet(
    manager: BluetoothVehicleManager,
    state: BluetoothUiState,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        manager.refreshStatus()
        if (manager.hasRequiredPermissions() && manager.state.value.isEnabled) {
            manager.startScan()
        }
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        manager.refreshStatus()
        if (manager.hasRequiredPermissions() && manager.state.value.isEnabled) {
            manager.startScan()
        }
    }

    LaunchedEffect(Unit) {
        manager.refreshStatus()
    }

    ModalBottomSheet(
        onDismissRequest = {
            manager.stopScan()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (state.connectionState == BtConnectionState.CONNECTED) ElectricGreen
                                else ElectricGreenSoft
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = when {
                                state.connectionState == BtConnectionState.CONNECTED -> Icons.Rounded.BluetoothConnected
                                state.isScanning -> Icons.Rounded.BluetoothSearching
                                !state.isEnabled -> Icons.Rounded.BluetoothDisabled
                                else -> Icons.Rounded.Bluetooth
                            },
                            contentDescription = "Bluetooth",
                            tint = ForestDeep,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Vehicle Bluetooth",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = state.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = {
                        manager.stopScan()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("bt_sheet_close"),
                ) {
                    Icon(Icons.Rounded.Close, "Close")
                }
            }

            // Connected vehicle banner
            if (state.connectionState == BtConnectionState.CONNECTED && state.connectedDevice != null) {
                Surface(
                    color = ForestDeep,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.connectedDevice.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = OnDarkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${state.connectedDevice.address} · Connected",
                                style = MaterialTheme.typography.bodySmall,
                                color = ElectricGreen,
                            )
                        }
                        OutlinedButton(
                            onClick = { manager.disconnect(clearSaved = false) },
                            border = BorderStroke(1.dp, AlertCoral),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.height(48.dp).testTag("bt_disconnect_button"),
                        ) {
                            Icon(Icons.Rounded.LinkOff, null, tint = AlertCoral, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Disconnect", color = AlertCoral, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            } else if (!state.savedDeviceName.isNullOrBlank() && state.isEnabled && state.hasPermission) {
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
                            Text("Last vehicle adapter", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(state.savedDeviceName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = state.savedDeviceMac ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepEmerald,
                        )
                    }
                }
            }

            // State-specific action buttons
            when {
                !state.isSupported -> {
                    EmptyStatePanel(
                        icon = Icons.Rounded.BluetoothDisabled,
                        title = "Bluetooth unavailable",
                        subtitle = "This device does not support Bluetooth vehicle connections.",
                    )
                }

                !state.hasPermission -> {
                    Button(
                        onClick = { permissionLauncher.launch(manager.requiredPermissions()) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricGreen, contentColor = OnElectric),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("bt_grant_permission_button"),
                    ) {
                        Icon(Icons.Rounded.Bluetooth, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Allow Bluetooth Access", fontWeight = FontWeight.Bold)
                    }
                }

                !state.isEnabled -> {
                    Button(
                        onClick = {
                            runCatching {
                                enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricGreen, contentColor = OnElectric),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("bt_enable_button"),
                    ) {
                        Icon(Icons.Rounded.Bluetooth, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Turn On Bluetooth", fontWeight = FontWeight.Bold)
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                if (state.isScanning) manager.stopScan() else manager.startScan()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isScanning) ForestDeep else ElectricGreen,
                                contentColor = if (state.isScanning) ElectricGreen else OnElectric,
                            ),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("bt_scan_button"),
                        ) {
                            if (state.isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = ElectricGreen,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Stop Scan", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan EV Devices", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    val allDevices = buildList {
                        addAll(state.pairedDevices)
                        val pairedMacs = state.pairedDevices.map { it.address }.toSet()
                        addAll(state.nearbyDevices.filterNot { it.address in pairedMacs })
                    }

                    if (allDevices.isEmpty() && !state.isScanning) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("No devices found yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Power on your vehicle or OBD-II Bluetooth adapter and tap Scan EV Devices.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(allDevices, key = { it.address }) { dev ->
                                val isConnected = state.connectionState == BtConnectionState.CONNECTED &&
                                    state.connectedDevice?.address == dev.address
                                val isConnecting = state.connectionState == BtConnectionState.CONNECTING &&
                                    state.connectedDevice?.address == dev.address

                                BluetoothDeviceRow(
                                    device = dev,
                                    isConnected = isConnected,
                                    isConnecting = isConnecting,
                                    onClick = {
                                        if (isConnected) manager.disconnect(clearSaved = false)
                                        else manager.connect(dev)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BluetoothDeviceRow(
    device: BluetoothVehicleDevice,
    isConnected: Boolean,
    isConnecting: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isConnected) ElectricGreenSoft else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isConnected) 1.5.dp else 1.dp,
            color = if (isConnected) DeepEmerald else MaterialTheme.colorScheme.outline,
        ),
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bt_device_${device.address.replace(":", "")}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = if (isConnected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                    contentDescription = null,
                    tint = if (isConnected) DeepEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(if (device.isPaired) "Paired" else "Nearby")
                            append(" · ")
                            append(if (device.isBle) "BLE" else "Classic")
                            if (device.rssi != null) append(" · ${device.rssi} dBm")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (isConnecting) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = DeepEmerald)
            } else {
                StatusPill(
                    text = if (isConnected) "Connected" else "Connect",
                    containerColor = if (isConnected) ForestDeep else ElectricGreenSoft,
                    contentColor = if (isConnected) ElectricGreen else ForestDeep,
                )
            }
        }
    }
}
