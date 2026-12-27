package com.example.data.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.local.UserPreferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class BtConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    FAILED,
}

data class BluetoothVehicleDevice(
    val name: String,
    val address: String,
    val isPaired: Boolean,
    val isBle: Boolean,
    val rssi: Int? = null,
)

data class BluetoothUiState(
    val isSupported: Boolean = false,
    val isEnabled: Boolean = false,
    val hasPermission: Boolean = false,
    val isScanning: Boolean = false,
    val pairedDevices: List<BluetoothVehicleDevice> = emptyList(),
    val nearbyDevices: List<BluetoothVehicleDevice> = emptyList(),
    val connectionState: BtConnectionState = BtConnectionState.DISCONNECTED,
    val connectedDevice: BluetoothVehicleDevice? = null,
    val savedDeviceMac: String? = null,
    val savedDeviceName: String? = null,
    val statusMessage: String = "Connect your EV or OBD-II Bluetooth adapter",
)

/**
 * Real Android Bluetooth & BLE manager for pairing/connecting an EV vehicle adapter.
 * Uses BluetoothManager / BluetoothLeScanner / BluetoothGatt with SPP fallback for OBD-II dongles.
 */
class BluetoothVehicleManager(
    private val context: Context,
    private val preferences: UserPreferencesDataStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val btManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = btManager?.adapter

    private val _state = MutableStateFlow(BluetoothUiState())
    val state: StateFlow<BluetoothUiState> = _state.asStateFlow()

    private var activeGatt: BluetoothGatt? = null
    private var activeSocket: BluetoothSocket? = null
    private var scanStopJob: Job? = null
    private var connectJob: Job? = null

    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")

    private val bleScanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (!hasRequiredPermissions()) return
            val device = result.device ?: return
            val address = device.address ?: return
            val name = try {
                device.name?.takeIf { it.isNotBlank() }
                    ?: result.scanRecord?.deviceName?.takeIf { it.isNotBlank() }
                    ?: "Bluetooth Device"
            } catch (_: SecurityException) {
                "Bluetooth Device"
            }
            val item = BluetoothVehicleDevice(
                name = name,
                address = address,
                isPaired = try {
                    device.bondState == BluetoothDevice.BOND_BONDED
                } catch (_: SecurityException) {
                    false
                },
                isBle = true,
                rssi = result.rssi,
            )
            _state.update { current ->
                val updated = current.nearbyDevices
                    .filterNot { it.address == address }
                    .plus(item)
                    .sortedWith(
                        compareByDescending<BluetoothVehicleDevice> { it.name != "Bluetooth Device" }
                            .thenByDescending { it.rssi ?: -120 }
                    )
                    .take(25)
                current.copy(nearbyDevices = updated)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _state.update {
                it.copy(
                    isScanning = false,
                    statusMessage = "Scan could not start (error $errorCode). Ensure Bluetooth is on.",
                )
            }
        }
    }

    init {
        refreshStatus()
        scope.launch {
            val saved = preferences.pairedBluetoothDevice.firstOrNull()
            if (saved != null) {
                _state.update {
                    it.copy(savedDeviceMac = saved.first, savedDeviceName = saved.second)
                }
            }
        }
    }

    fun requiredPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
        )
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun hasRequiredPermissions(): Boolean = requiredPermissions().all { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun refreshStatus() {
        val btAdapter = adapter
        val supported = btAdapter != null
        val permitted = hasRequiredPermissions()
        val enabled = try {
            btAdapter?.isEnabled == true
        } catch (_: SecurityException) {
            false
        }
        val paired = if (supported && enabled && permitted) {
            try {
                btAdapter?.bondedDevices.orEmpty().map { dev ->
                    val type = try { dev.type } catch (_: SecurityException) { BluetoothDevice.DEVICE_TYPE_UNKNOWN }
                    BluetoothVehicleDevice(
                        name = try { dev.name?.takeIf { it.isNotBlank() } ?: "Paired Device" } catch (_: SecurityException) { "Paired Device" },
                        address = dev.address,
                        isPaired = true,
                        isBle = type == BluetoothDevice.DEVICE_TYPE_LE || type == BluetoothDevice.DEVICE_TYPE_DUAL,
                    )
                }.sortedBy { it.name.lowercase() }
            } catch (_: SecurityException) {
                emptyList()
            }
        } else {
            emptyList()
        }

        _state.update { current ->
            val msg = when {
                !supported -> "Bluetooth is not available on this device"
                !permitted -> "Allow Bluetooth access to connect your vehicle"
                !enabled -> "Turn on Bluetooth to find your vehicle"
                current.connectionState == BtConnectionState.CONNECTED && current.connectedDevice != null ->
                    "Connected to ${current.connectedDevice.name}"
                current.isScanning -> "Scanning nearby Bluetooth devices…"
                paired.isNotEmpty() -> "${paired.size} paired device${if (paired.size == 1) "" else "s"} ready"
                else -> "Tap Scan to find your EV or OBD-II adapter"
            }
            current.copy(
                isSupported = supported,
                hasPermission = permitted,
                isEnabled = enabled,
                pairedDevices = paired,
                statusMessage = msg,
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        refreshStatus()
        val btAdapter = adapter ?: return
        if (!hasRequiredPermissions()) {
            _state.update { it.copy(statusMessage = "Bluetooth permission required") }
            return
        }
        if (!btAdapter.isEnabled) {
            _state.update { it.copy(isEnabled = false, statusMessage = "Turn on Bluetooth first") }
            return
        }

        stopScan()
        _state.update {
            it.copy(
                isScanning = true,
                nearbyDevices = emptyList(),
                statusMessage = "Scanning nearby Bluetooth devices…",
            )
        }

        try {
            val scanner = btAdapter.bluetoothLeScanner
            if (scanner != null) {
                val settings = ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build()
                scanner.startScan(null, settings, bleScanCallback)
            } else {
                _state.update {
                    it.copy(
                        isScanning = false,
                        statusMessage = "Select a paired device below",
                    )
                }
                return
            }
        } catch (e: SecurityException) {
            _state.update { it.copy(isScanning = false, statusMessage = "Bluetooth permission denied") }
            return
        } catch (e: Exception) {
            _state.update { it.copy(isScanning = false, statusMessage = "Scan unavailable: ${e.message}") }
            return
        }

        scanStopJob = scope.launch {
            delay(10_000L)
            stopScan()
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanStopJob?.cancel()
        scanStopJob = null
        try {
            if (hasRequiredPermissions() && adapter?.isEnabled == true) {
                adapter?.bluetoothLeScanner?.stopScan(bleScanCallback)
            }
        } catch (_: Exception) {
        }
        _state.update { current ->
            if (!current.isScanning) current
            else current.copy(
                isScanning = false,
                statusMessage = when {
                    current.connectionState == BtConnectionState.CONNECTED && current.connectedDevice != null ->
                        "Connected to ${current.connectedDevice.name}"
                    current.nearbyDevices.isNotEmpty() ->
                        "Found ${current.nearbyDevices.size} nearby device${if (current.nearbyDevices.size == 1) "" else "s"}"
                    current.pairedDevices.isNotEmpty() ->
                        "No new BLE devices found. Select a paired device."
                    else ->
                        "No nearby Bluetooth devices found. Ensure vehicle adapter is powered on."
                },
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(deviceInfo: BluetoothVehicleDevice) {
        val btAdapter = adapter ?: return
        if (!hasRequiredPermissions() || !btAdapter.isEnabled) {
            refreshStatus()
            return
        }

        stopScan()
        disconnect(clearSaved = false)

        val btDevice = try {
            btAdapter.getRemoteDevice(deviceInfo.address)
        } catch (_: Exception) {
            _state.update {
                it.copy(
                    connectionState = BtConnectionState.FAILED,
                    statusMessage = "Invalid Bluetooth address",
                )
            }
            return
        }

        _state.update {
            it.copy(
                connectionState = BtConnectionState.CONNECTING,
                connectedDevice = deviceInfo,
                statusMessage = "Connecting to ${deviceInfo.name}…",
            )
        }

        if (deviceInfo.isBle) {
            try {
                activeGatt = btDevice.connectGatt(
                    context,
                    false,
                    object : BluetoothGattCallback() {
                        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                            scope.launch {
                                if (newState == BluetoothProfile.STATE_CONNECTED) {
                                    preferences.setPairedBluetoothDevice(deviceInfo.address, deviceInfo.name)
                                    _state.update {
                                        it.copy(
                                            connectionState = BtConnectionState.CONNECTED,
                                            connectedDevice = deviceInfo,
                                            savedDeviceMac = deviceInfo.address,
                                            savedDeviceName = deviceInfo.name,
                                            statusMessage = "Connected to ${deviceInfo.name}",
                                        )
                                    }
                                    try { gatt.discoverServices() } catch (_: SecurityException) {}
                                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                                    activeGatt?.close()
                                    activeGatt = null
                                    _state.update {
                                        it.copy(
                                            connectionState = if (it.connectionState == BtConnectionState.CONNECTING) {
                                                BtConnectionState.FAILED
                                            } else {
                                                BtConnectionState.DISCONNECTED
                                            },
                                            connectedDevice = null,
                                            statusMessage = if (it.connectionState == BtConnectionState.CONNECTING) {
                                                "Could not reach ${deviceInfo.name}. Check power & range."
                                            } else {
                                                "Disconnected from ${deviceInfo.name}"
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    },
                    BluetoothDevice.TRANSPORT_LE,
                )
            } catch (e: SecurityException) {
                _state.update {
                    it.copy(
                        connectionState = BtConnectionState.FAILED,
                        connectedDevice = null,
                        statusMessage = "Bluetooth connect permission denied",
                    )
                }
            }
        } else {
            connectJob = scope.launch(Dispatchers.IO) {
                try {
                    val socket = btDevice.createRfcommSocketToServiceRecord(sppUuid)
                    activeSocket = socket
                    socket.connect()
                    preferences.setPairedBluetoothDevice(deviceInfo.address, deviceInfo.name)
                    _state.update {
                        it.copy(
                            connectionState = BtConnectionState.CONNECTED,
                            connectedDevice = deviceInfo,
                            savedDeviceMac = deviceInfo.address,
                            savedDeviceName = deviceInfo.name,
                            statusMessage = "Connected to ${deviceInfo.name}",
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    runCatching { activeSocket?.close() }
                    activeSocket = null
                    _state.update {
                        it.copy(
                            connectionState = BtConnectionState.FAILED,
                            connectedDevice = null,
                            statusMessage = "Could not connect to ${deviceInfo.name}. Make sure it supports OBD/SPP.",
                        )
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect(clearSaved: Boolean = false) {
        connectJob?.cancel()
        connectJob = null
        try {
            activeGatt?.disconnect()
            activeGatt?.close()
        } catch (_: Exception) {
        }
        activeGatt = null

        try {
            activeSocket?.close()
        } catch (_: Exception) {
        }
        activeSocket = null

        if (clearSaved) {
            scope.launch { preferences.setPairedBluetoothDevice(null, null) }
        }
        _state.update {
            it.copy(
                connectionState = BtConnectionState.DISCONNECTED,
                connectedDevice = null,
                savedDeviceMac = if (clearSaved) null else it.savedDeviceMac,
                savedDeviceName = if (clearSaved) null else it.savedDeviceName,
                statusMessage = "Disconnected",
            )
        }
    }
}
