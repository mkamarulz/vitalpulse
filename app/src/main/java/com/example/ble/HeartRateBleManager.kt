package com.example.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class BleHeartRateDevice(
    val address: String,
    val name: String,
    val rssi: Int,
)

enum class BleConnectionState {
    IDLE,
    UNAVAILABLE,
    BLUETOOTH_OFF,
    PERMISSION_REQUIRED,
    SCANNING,
    CONNECTING,
    CONNECTED,
    DISCONNECTED,
    ERROR,
}

data class BleHeartRateUiState(
    val connectionState: BleConnectionState = BleConnectionState.IDLE,
    val discoveredDevices: List<BleHeartRateDevice> = emptyList(),
    val connectedDeviceName: String? = null,
    val connectedDeviceAddress: String? = null,
    val currentBpm: Int? = null,
    val bpmHistory: List<Int> = emptyList(),
    val statusMessage: String? = null,
)

/**
 * Manages real Bluetooth Low Energy (BLE) connections to smartwatches and heart rate straps
 * implementing the standard GATT Heart Rate Service (0x180D) & Measurement Characteristic (0x2A37).
 */
class HeartRateBleManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _state = MutableStateFlow(BleHeartRateUiState())
    val state: StateFlow<BleHeartRateUiState> = _state.asStateFlow()

    private var activeGatt: BluetoothGatt? = null
    private var scanTimeoutJob: Job? = null
    private var isScanning = false

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                android.Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(
                    appContext,
                    android.Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                android.Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                android.Manifest.permission.BLUETOOTH_SCAN,
                android.Manifest.permission.BLUETOOTH_CONNECT,
            )
        } else {
            arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun refreshAvailability() {
        val adapter = bluetoothAdapter
        val hasFeature = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        when {
            !hasFeature || adapter == null -> {
                _state.update {
                    it.copy(
                        connectionState = BleConnectionState.UNAVAILABLE,
                        statusMessage = "Bluetooth LE hardware is not available on this device.",
                    )
                }
            }
            !hasBlePermissions() -> {
                _state.update {
                    it.copy(
                        connectionState = BleConnectionState.PERMISSION_REQUIRED,
                        statusMessage = "Grant Bluetooth access to scan for nearby heart rate watches.",
                    )
                }
            }
            !adapter.isEnabled -> {
                _state.update {
                    it.copy(
                        connectionState = BleConnectionState.BLUETOOTH_OFF,
                        statusMessage = "Bluetooth is turned off. Enable it to pair your smartwatch.",
                    )
                }
            }
            _state.value.connectionState in listOf(
                BleConnectionState.UNAVAILABLE,
                BleConnectionState.PERMISSION_REQUIRED,
                BleConnectionState.BLUETOOTH_OFF,
            ) -> {
                _state.update {
                    it.copy(connectionState = BleConnectionState.IDLE, statusMessage = null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val adapter = bluetoothAdapter
        val hasFeature = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        if (!hasFeature || adapter == null) {
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.UNAVAILABLE,
                    statusMessage = "Bluetooth LE is unavailable on this device. Use manual logging below.",
                )
            }
            return
        }
        if (!hasBlePermissions()) {
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.PERMISSION_REQUIRED,
                    statusMessage = "Bluetooth permissions are required to scan for smartwatches.",
                )
            }
            return
        }
        if (!adapter.isEnabled) {
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.BLUETOOTH_OFF,
                    statusMessage = "Please turn on Bluetooth in system settings first.",
                )
            }
            return
        }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.UNAVAILABLE,
                    statusMessage = "BLE scanner is unavailable.",
                )
            }
            return
        }

        stopScan()
        _state.update {
            it.copy(
                connectionState = BleConnectionState.SCANNING,
                discoveredDevices = emptyList(),
                statusMessage = "Scanning for Heart Rate Service (0x180D) devices...",
            )
        }

        // Also seed already-bonded watches if readable
        try {
            val bonded = adapter.bondedDevices.orEmpty().mapNotNull { dev ->
                val name = dev.name ?: return@mapNotNull null
                BleHeartRateDevice(address = dev.address, name = name, rssi = -55)
            }
            if (bonded.isNotEmpty()) {
                _state.update { it.copy(discoveredDevices = bonded) }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to read bonded devices: ${e.message}")
        }

        val filters = listOf(
            ScanFilter.Builder().setServiceUuid(ParcelUuid(HEART_RATE_SERVICE_UUID)).build()
        )
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        try {
            isScanning = true
            scanner.startScan(filters, settings, scanCallback)
            scanTimeoutJob = scope.launch {
                delay(SCAN_TIMEOUT_MS)
                stopScan()
                _state.update { curr ->
                    if (curr.connectionState == BleConnectionState.SCANNING) {
                        val msg = if (curr.discoveredDevices.isEmpty()) {
                            "No heart rate smartwatches found nearby. Make sure your watch is broadcasting HR."
                        } else {
                            "Tap a device below to connect."
                        }
                        curr.copy(connectionState = BleConnectionState.IDLE, statusMessage = msg)
                    } else curr
                }
            }
        } catch (e: Exception) {
            isScanning = false
            Log.e(TAG, "BLE scan failed", e)
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.ERROR,
                    statusMessage = "Scan failed: ${e.localizedMessage ?: "unknown error"}",
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        if (!isScanning) return
        isScanning = false
        try {
            if (hasBlePermissions()) {
                bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping scan: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(deviceInfo: BleHeartRateDevice) {
        if (!hasBlePermissions()) {
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.PERMISSION_REQUIRED,
                    statusMessage = "Bluetooth permission is required to connect.",
                )
            }
            return
        }
        val adapter = bluetoothAdapter ?: return
        stopScan()
        disconnect()

        _state.update {
            it.copy(
                connectionState = BleConnectionState.CONNECTING,
                connectedDeviceName = deviceInfo.name,
                connectedDeviceAddress = deviceInfo.address,
                currentBpm = null,
                bpmHistory = emptyList(),
                statusMessage = "Connecting to ${deviceInfo.name}...",
            )
        }

        try {
            val device = adapter.getRemoteDevice(deviceInfo.address)
            activeGatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(appContext, false, gattCallback)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to connect GATT", e)
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.ERROR,
                    statusMessage = "Could not connect: ${e.localizedMessage ?: "device unavailable"}",
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        try {
            activeGatt?.disconnect()
            activeGatt?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing GATT: ${e.message}")
        }
        activeGatt = null
        _state.update {
            if (it.connectionState == BleConnectionState.CONNECTED ||
                it.connectionState == BleConnectionState.CONNECTING
            ) {
                it.copy(
                    connectionState = BleConnectionState.DISCONNECTED,
                    statusMessage = "Smartwatch disconnected.",
                )
            } else it
        }
    }

    fun release() {
        stopScan()
        disconnect()
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = try {
                device.name ?: result.scanRecord?.deviceName ?: "Heart Rate Sensor"
            } catch (_: SecurityException) {
                "Heart Rate Sensor"
            }
            val item = BleHeartRateDevice(
                address = device.address,
                name = name,
                rssi = result.rssi,
            )
            _state.update { curr ->
                val updated = curr.discoveredDevices
                    .filterNot { it.address == item.address }
                    .plus(item)
                    .sortedByDescending { it.rssi }
                curr.copy(discoveredDevices = updated)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.ERROR,
                    statusMessage = "Bluetooth scan error (code $errorCode).",
                )
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                _state.update {
                    it.copy(
                        connectionState = BleConnectionState.CONNECTED,
                        statusMessage = "Connected. Subscribing to live heart rate...",
                    )
                }
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                _state.update {
                    it.copy(
                        connectionState = BleConnectionState.DISCONNECTED,
                        statusMessage = "Disconnected from smartwatch.",
                    )
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _state.update { it.copy(statusMessage = "Could not discover GATT services.") }
                return
            }
            val hrService = gatt.getService(HEART_RATE_SERVICE_UUID)
            val hrChar = hrService?.getCharacteristic(HEART_RATE_MEASUREMENT_UUID)
            if (hrChar == null) {
                _state.update {
                    it.copy(statusMessage = "Connected device does not expose Heart Rate Service (0x180D).")
                }
                return
            }
            gatt.setCharacteristicNotification(hrChar, true)
            val cccd = hrChar.getDescriptor(CCCD_UUID)
            if (cccd != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(cccd)
                }
            }
            _state.update { it.copy(statusMessage = "Receiving live BPM from smartwatch.") }
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (characteristic.uuid == HEART_RATE_MEASUREMENT_UUID) {
                @Suppress("DEPRECATION")
                val bytes = characteristic.value ?: return
                parseHeartRate(bytes)?.let(::onBpmReceived)
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (characteristic.uuid == HEART_RATE_MEASUREMENT_UUID) {
                parseHeartRate(value)?.let(::onBpmReceived)
            }
        }
    }

    private fun onBpmReceived(bpm: Int) {
        if (bpm !in 25..260) return
        _state.update { curr ->
            val history = (curr.bpmHistory + bpm).takeLast(MAX_HISTORY_POINTS)
            curr.copy(
                currentBpm = bpm,
                bpmHistory = history,
                statusMessage = "Live reading active",
            )
        }
    }

    private fun parseHeartRate(data: ByteArray): Int? {
        if (data.size < 2) return null
        val flags = data[0].toInt() and 0xFF
        val isUint16 = (flags and 0x01) != 0
        return if (isUint16 && data.size >= 3) {
            (data[1].toInt() and 0xFF) or ((data[2].toInt() and 0xFF) shl 8)
        } else {
            data[1].toInt() and 0xFF
        }
    }

    companion object {
        private const val TAG = "HeartRateBleManager"
        private const val SCAN_TIMEOUT_MS = 12_000L
        private const val MAX_HISTORY_POINTS = 36
        val HEART_RATE_SERVICE_UUID: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HEART_RATE_MEASUREMENT_UUID: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
