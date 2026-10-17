package com.guardvarx.app.transport

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.ParcelUuid
import androidx.compose.ui.graphics.Color
import com.guardvarx.app.data.Cap
import com.guardvarx.app.data.Peer
import kotlinx.coroutines.*
import java.util.UUID
import kotlin.math.pow

enum class ScanProfile(val scanMode: Int, val windowMs: Long, val intervalMs: Long) {
    Foreground(ScanSettings.SCAN_MODE_BALANCED, 6000L, 2000L),
    Background(ScanSettings.SCAN_MODE_LOW_POWER, 4000L, 26000L),
    EmergencySos(ScanSettings.SCAN_MODE_LOW_LATENCY, Long.MAX_VALUE, 0L),
}

enum class AdvertiseProfile(val mode: Int, val txPower: Int) {
    Foreground(AdvertiseSettings.ADVERTISE_MODE_BALANCED, AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM),
    Background(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER, AdvertiseSettings.ADVERTISE_TX_POWER_LOW),
    EmergencySos(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY, AdvertiseSettings.ADVERTISE_TX_POWER_HIGH),
}

/**
 * Phase 2 BLE Transport with Battery-Optimized Duty Cycling:
 * - Duty-cycled BLE scanning (6s on / 2s pause in foreground; 4s on / 26s sleep in background)
 * - Power-optimized advertising modes (Low Power, Balanced, SOS Burst)
 * - Bluetooth hardware state BroadcastReceiver
 * - GATT Mesh communications for P2P and SOS
 */
class BleTransport(
    private val context: Context,
    private val localDevIdProvider: (() -> String)? = null,
    private val onPeerDiscovered: (Peer) -> Unit,
    private val onMessageReceived: (fromMac: String, fromDevId: String, text: String) -> Unit,
    private val onSosReceived: (fromDevId: String, type: String, message: String) -> Unit,
    private val onBluetoothStateChanged: ((enabled: Boolean) -> Unit)? = null,
) {
    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("0000183A-0000-1000-8000-00805F9B34FB")
        val CHAR_MSG_UUID: UUID = UUID.fromString("00002A37-0000-1000-8000-00805F9B34FB")
        val CHAR_SOS_UUID: UUID = UUID.fromString("00002A38-0000-1000-8000-00805F9B34FB")
        val PARCEL_SERVICE_UUID = ParcelUuid(SERVICE_UUID)
    }

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private var advertiser: BluetoothLeAdvertiser? = null
    private var scanner: BluetoothLeScanner? = null
    private var gattServer: BluetoothGattServer? = null

    private var currentProfile: ScanProfile = ScanProfile.Foreground
    private var dutyCycleJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    var isAdvertising = false
        private set
    var isScanning = false
        private set
    private var isHardwareScanning = false

    val isBluetoothEnabled: Boolean
        get() = bluetoothAdapter?.isEnabled == true

    // Real-time Bluetooth Adapter State Receiver
    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                val enabled = state == BluetoothAdapter.STATE_ON
                onBluetoothStateChanged?.invoke(enabled)
                if (enabled) {
                    startGattServer()
                } else {
                    stopScanning()
                    stopAdvertising()
                }
            }
        }
    }

    init {
        try {
            val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
            context.registerReceiver(btReceiver, filter)
            if (isBluetoothEnabled) {
                startGattServer()
            }
        } catch (_: Exception) { }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            isAdvertising = true
            android.util.Log.d("BleTransport", "BLE Advertising active")
        }

        override fun onStartFailure(errorCode: Int) {
            isAdvertising = false
            android.util.Log.e("BleTransport", "BLE Advertising failed with errorCode: $errorCode")
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            result ?: return
            val dev = result.device ?: return
            val scanRecord = result.scanRecord ?: return

            // STRICT FILTER: Only accept devices running GuardVarX with valid ServiceData
            val serviceData = scanRecord.getServiceData(PARCEL_SERVICE_UUID)
            if (serviceData == null || serviceData.isEmpty()) {
                return
            }

            val advertisedDevId = String(serviceData, Charsets.UTF_8).trim()
            if (!advertisedDevId.startsWith("GVX")) {
                return
            }

            // CRITICAL: Filter out our own device so we never discover or send requests to ourselves!
            val myDevId = localDevIdProvider?.invoke()
            if (!myDevId.isNullOrBlank() && advertisedDevId.equals(myDevId, ignoreCase = true)) {
                return
            }

            val rssi = result.rssi
            // Path Loss approximation: d = 10 ^ ((MeasuredPower - RSSI) / (10 * N))
            val dist = 10.0.pow((-58.0 - rssi) / (10.0 * 2.2)).toInt().coerceIn(1, 99)
            val devId = advertisedDevId
            val name = dev.name?.takeIf { it.isNotBlank() } ?: "Guardian (${devId.takeLast(4)})"

            val peer = Peer(
                id = dev.address,
                name = name,
                devId = devId,
                dist = dist,
                rssi = rssi,
                caps = setOf(Cap.Text, Cap.Relay, Cap.Voice, Cap.Video),
                verified = false,
                connected = false,
                color = Color(0xFF00D2FF),
            )
            onPeerDiscovered(peer)
        }

        override fun onScanFailed(errorCode: Int) {
            isHardwareScanning = false
        }
    }

    @SuppressLint("MissingPermission")
    fun startAdvertising(localDevId: String, profile: AdvertiseProfile = AdvertiseProfile.Foreground) {
        if (!isBluetoothEnabled) return
        try {
            advertiser = bluetoothAdapter?.bluetoothLeAdvertiser ?: return
            val settings = AdvertiseSettings.Builder()
                .setAdvertiseMode(profile.mode)
                .setTxPowerLevel(profile.txPower)
                .setConnectable(true)
                .setTimeout(0)
                .build()

            // 1. Primary Advertisement: DevId directly in ServiceData (20 bytes total <= 31 byte limit)
            val devIdBytes = localDevId.trim().take(13).toByteArray(Charsets.UTF_8)
            val data = AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .setIncludeTxPowerLevel(false)
                .addServiceData(PARCEL_SERVICE_UUID, devIdBytes)
                .build()

            // 2. Scan Response: Service UUID
            val scanResponse = AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .setIncludeTxPowerLevel(false)
                .addServiceUuid(PARCEL_SERVICE_UUID)
                .build()

            advertiser?.startAdvertising(settings, data, scanResponse, advertiseCallback)
            startGattServer()
        } catch (_: SecurityException) { } catch (_: Exception) { }
    }

    @SuppressLint("MissingPermission")
    fun stopAdvertising() {
        try {
            advertiser?.stopAdvertising(advertiseCallback)
            isAdvertising = false
            // Keep gattServer alive so incoming connections / messages / requests can still be received!
        } catch (_: SecurityException) { } catch (_: Exception) { }
    }

    /**
     * Starts duty-cycled battery-friendly scanning.
     */
    fun startScanning(profile: ScanProfile = ScanProfile.Foreground) {
        if (!isBluetoothEnabled) return
        currentProfile = profile
        isScanning = true
        dutyCycleJob?.cancel()

        dutyCycleJob = scope.launch {
            while (isActive && isScanning) {
                // 1. Hardware Scan Window ON
                startHardwareScan(profile.scanMode)
                if (profile.windowMs < Long.MAX_VALUE) {
                    delay(profile.windowMs)
                } else {
                    // Continuous mode for SOS
                    while (isActive && isScanning) delay(5000)
                }

                // 2. Hardware Scan Window SLEEP (saves ~80% battery)
                if (profile.intervalMs > 0) {
                    stopHardwareScan()
                    delay(profile.intervalMs)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startHardwareScan(mode: Int) {
        if (isHardwareScanning || !isBluetoothEnabled) return
        try {
            scanner = bluetoothAdapter?.bluetoothLeScanner ?: return
            val settings = ScanSettings.Builder()
                .setScanMode(mode)
                .build()

            // Pass emptyList() so OEM hardware filter masks do not drop nearby Android phone advertisements
            scanner?.startScan(emptyList(), settings, scanCallback)
            isHardwareScanning = true
        } catch (_: SecurityException) { } catch (_: Exception) { }
    }

    @SuppressLint("MissingPermission")
    private fun stopHardwareScan() {
        if (!isHardwareScanning) return
        try {
            scanner?.stopScan(scanCallback)
            isHardwareScanning = false
        } catch (_: SecurityException) { } catch (_: Exception) { }
    }

    fun stopScanning() {
        isScanning = false
        dutyCycleJob?.cancel()
        dutyCycleJob = null
        stopHardwareScan()
    }

    @SuppressLint("MissingPermission")
    fun ensureGattServer() {
        startGattServer()
    }

    @SuppressLint("MissingPermission")
    private fun startGattServer() {
        try {
            if (gattServer != null) return
            val callback = object : BluetoothGattServerCallback() {
                override fun onCharacteristicWriteRequest(
                    device: BluetoothDevice?,
                    requestId: Int,
                    characteristic: BluetoothGattCharacteristic?,
                    preparedWrite: Boolean,
                    responseNeeded: Boolean,
                    offset: Int,
                    value: ByteArray?
                ) {
                    if (responseNeeded && device != null) {
                        gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value ?: ByteArray(0))
                    }
                    val data = value?.toString(Charsets.UTF_8) ?: return
                    val senderId = device?.address ?: "Unknown"

                    if (characteristic?.uuid == CHAR_SOS_UUID) {
                        val parts = data.split("|", limit = 2)
                        onSosReceived(senderId, parts.getOrElse(0) { "Emergency" }, parts.getOrElse(1) { "" })
                    } else if (characteristic?.uuid == CHAR_MSG_UUID) {
                        val parts = data.split("|", limit = 2)
                        if (parts.size == 2 && parts[0].startsWith("GVX")) {
                            onMessageReceived(senderId, parts[0], parts[1])
                        } else {
                            onMessageReceived(senderId, senderId, data)
                        }
                    }
                }
                override fun onMtuChanged(device: BluetoothDevice?, mtu: Int) {
                    android.util.Log.d("BleTransport", "GATT Server MTU changed: $mtu for ${device?.address}")
                }
            }

            val server = bluetoothManager?.openGattServer(context, callback) ?: return
            val service = BluetoothGattService(SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)

            val msgChar = BluetoothGattCharacteristic(
                CHAR_MSG_UUID,
                BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE or BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_WRITE or BluetoothGattCharacteristic.PERMISSION_READ
            )
            val sosChar = BluetoothGattCharacteristic(
                CHAR_SOS_UUID,
                BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE or BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_WRITE or BluetoothGattCharacteristic.PERMISSION_READ
            )

            service.addCharacteristic(msgChar)
            service.addCharacteristic(sosChar)
            server.addService(service)
            gattServer = server
        } catch (_: SecurityException) { } catch (_: Exception) { }
    }

    @SuppressLint("MissingPermission")
    fun broadcastSos(type: String, message: String) {
        if (!isBluetoothEnabled) return
        try {
            advertiser?.stopAdvertising(advertiseCallback)
            val settings = AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseProfile.EmergencySos.mode)
                .setTxPowerLevel(AdvertiseProfile.EmergencySos.txPower)
                .build()

            // Keep Primary Advertisement within 31-byte legacy limit
            val advertiseData = AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .setIncludeTxPowerLevel(false)
                .addServiceUuid(PARCEL_SERVICE_UUID)
                .build()

            // Put SOS metadata inside Scan Response
            val payload = "$type|$message".toByteArray(Charsets.UTF_8).take(10).toByteArray()
            val scanResponseData = AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .addServiceData(PARCEL_SERVICE_UUID, payload)
                .build()

            advertiser?.startAdvertising(settings, advertiseData, scanResponseData, advertiseCallback)

            // Switch scanner to continuous low-latency mode
            startScanning(ScanProfile.EmergencySos)
        } catch (_: SecurityException) { } catch (_: Exception) { }
    }

    @SuppressLint("MissingPermission")
    fun sendMessage(targetAddress: String, senderDevId: String = "", text: String, onResult: ((Boolean) -> Unit)? = null) {
        if (!isBluetoothEnabled) {
            onResult?.invoke(false)
            return
        }
        if (!BluetoothAdapter.checkBluetoothAddress(targetAddress)) {
            onResult?.invoke(false)
            return
        }
        try {
            val device = bluetoothAdapter?.getRemoteDevice(targetAddress)
            if (device == null) {
                onResult?.invoke(false)
                return
            }
            val formattedPayload = if (senderDevId.isNotBlank() && !text.startsWith("GVX")) "$senderDevId|$text" else text

            val wasScanning = isHardwareScanning
            if (wasScanning) {
                stopHardwareScan()
            }

            var timeoutJob: Job? = null
            var gattRef: BluetoothGatt? = null
            var servicesDiscoveredStarted = false
            var isDone = false

            fun finish(success: Boolean) {
                if (isDone) return
                isDone = true
                timeoutJob?.cancel()
                try {
                    gattRef?.disconnect()
                    gattRef?.close()
                } catch (_: Exception) {}
                if (wasScanning && isScanning) {
                    scope.launch {
                        delay(300)
                        startHardwareScan(currentProfile.scanMode)
                    }
                }
                onResult?.invoke(success)
            }

            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        scope.launch {
                            delay(150)
                            try {
                                val mtuRequested = gatt?.requestMtu(512) ?: false
                                if (!mtuRequested) {
                                    servicesDiscoveredStarted = true
                                    gatt?.discoverServices()
                                } else {
                                    // Fallback timer: if onMtuChanged does not fire within 600ms, discover services directly
                                    delay(600)
                                    if (!servicesDiscoveredStarted) {
                                        servicesDiscoveredStarted = true
                                        gatt?.discoverServices()
                                    }
                                }
                            } catch (_: Exception) {
                                servicesDiscoveredStarted = true
                                gatt?.discoverServices()
                            }
                        }
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        finish(false)
                    }
                }

                override fun onMtuChanged(gatt: BluetoothGatt?, mtu: Int, status: Int) {
                    if (!servicesDiscoveredStarted) {
                        servicesDiscoveredStarted = true
                        scope.launch {
                            delay(100)
                            try {
                                val ok = gatt?.discoverServices() ?: false
                                if (!ok) finish(false)
                            } catch (_: Exception) {
                                finish(false)
                            }
                        }
                    }
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt?, status: Int) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        val service = gatt?.getService(SERVICE_UUID)
                        val characteristic = service?.getCharacteristic(CHAR_MSG_UUID)
                        if (characteristic != null) {
                            val payload = formattedPayload.toByteArray(Charsets.UTF_8)
                            try {
                                characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val writeStatus = gatt.writeCharacteristic(characteristic, payload, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                                    if (writeStatus != BluetoothStatusCodes.SUCCESS) {
                                        finish(false)
                                    }
                                } else {
                                    @Suppress("DEPRECATION")
                                    characteristic.value = payload
                                    @Suppress("DEPRECATION")
                                    val writeOk = gatt.writeCharacteristic(characteristic)
                                    if (!writeOk) finish(false)
                                }
                                return
                            } catch (_: Exception) {
                                finish(false)
                            }
                        }
                    }
                    finish(false)
                }

                override fun onCharacteristicWrite(gatt: BluetoothGatt?, characteristic: BluetoothGattCharacteristic?, status: Int) {
                    val success = status == BluetoothGatt.GATT_SUCCESS
                    finish(success)
                }
            }

            val gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            gattRef = gatt

            timeoutJob = scope.launch {
                delay(12000)
                finish(false)
            }
        } catch (_: SecurityException) {
            onResult?.invoke(false)
        } catch (_: Exception) {
            onResult?.invoke(false)
        }
    }

    @SuppressLint("MissingPermission")
    fun unregister() {
        stopScanning()
        stopAdvertising()
        try {
            gattServer?.close()
            gattServer = null
        } catch (_: SecurityException) {
        } catch (_: Exception) { }
        try { context.unregisterReceiver(btReceiver) } catch (_: Exception) { }
        scope.cancel()
    }
}
