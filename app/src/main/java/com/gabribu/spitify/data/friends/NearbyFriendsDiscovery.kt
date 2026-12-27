package com.gabribu.spitify.data.friends

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.charset.StandardCharsets
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class NearbyFriendPeer(
    val id: String,
    val username: String,
    val displayName: String,
    val totalMinutes: Long = 0L,
    val via: String = "wifi",
)

/**
 * Discovers nearby Spitify users over local Wi-Fi (NSD `_spitify._tcp.`) and,
 * when Bluetooth runtime permissions are granted, Bluetooth LE beacons.
 */
@Singleton
class NearbyFriendsDiscovery @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val TAG = "NearbyFriends"
        private const val NSD_TYPE = "_spitify._tcp."
        private const val NSD_PORT = 41729
        private val BLE_SERVICE_UUID: UUID = UUID.fromString("6f504954-4946-5900-8000-00805f9b34fb")
    }

    private val _peers = MutableStateFlow<List<NearbyFriendPeer>>(emptyList())
    val peers: StateFlow<List<NearbyFriendPeer>> = _peers.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val nsdManager: NsdManager? by lazy {
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    }

    private var localServiceName: String? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var bleAdvertiseCallback: AdvertiseCallback? = null
    private var bleScanCallback: ScanCallback? = null

    fun requiredBluetoothPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.NEARBY_WIFI_DEVICES,
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT,
        )
        else -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun hasBluetoothScanPermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    fun hasBluetoothAdvertisePermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

    fun start(myUsername: String, myDisplayName: String, myMinutes: Long) {
        if (_isScanning.value) return
        _isScanning.value = true
        _peers.value = emptyList()
        val safeUser = normalizeFriendId(myUsername).take(16)
        val safeName = myDisplayName.trim().ifBlank { myUsername }.take(24)
        startNsd(safeUser, safeName, myMinutes.coerceAtLeast(0L))
        startBleIfPermitted(safeUser, safeName, myMinutes.coerceAtLeast(0L))
    }

    fun stop() {
        if (!_isScanning.value) return
        _isScanning.value = false
        stopNsd()
        stopBle()
    }

    private fun recordPeer(peer: NearbyFriendPeer, mySafeUser: String) {
        if (peer.id == mySafeUser || peer.username.equals(mySafeUser, ignoreCase = true)) return
        _peers.update { list ->
            val filtered = list.filterNot { it.id == peer.id }
            filtered + peer
        }
    }

    private fun startNsd(myUser: String, myDisplayName: String, myMinutes: Long) {
        val manager = nsdManager ?: return
        val advertisedName = "spitify_${myUser}"
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = advertisedName
            serviceType = NSD_TYPE
            port = NSD_PORT
            setAttribute("u", myUser)
            setAttribute("n", myDisplayName)
            setAttribute("m", myMinutes.toString())
        }
        val regListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                localServiceName = info.serviceName
            }
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.w(TAG, "NSD register failed: $errorCode")
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = regListener
        runCatching {
            manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, regListener)
        }.onFailure { Log.w(TAG, "NSD register error", it) }

        val discListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit
            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType != NSD_TYPE && !service.serviceType.startsWith("_spitify._tcp")) return
                if (service.serviceName == localServiceName || service.serviceName == advertisedName) return
                runCatching {
                    @Suppress("DEPRECATION")
                    manager.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val attrs = info.attributes
                            val u = attrs["u"]?.toString(StandardCharsets.UTF_8)?.trim().orEmpty()
                                .ifBlank { info.serviceName.removePrefix("spitify_") }
                            val n = attrs["n"]?.toString(StandardCharsets.UTF_8)?.trim().orEmpty().ifBlank { u }
                            val m = attrs["m"]?.toString(StandardCharsets.UTF_8)?.toLongOrNull() ?: 0L
                            recordPeer(
                                NearbyFriendPeer(
                                    id = normalizeFriendId(u),
                                    username = u,
                                    displayName = n,
                                    totalMinutes = m,
                                    via = "wifi",
                                ),
                                mySafeUser = myUser,
                            )
                        }
                    })
                }
            }
            override fun onServiceLost(service: NsdServiceInfo) {
                val lostId = normalizeFriendId(service.serviceName.removePrefix("spitify_"))
                _peers.update { list -> list.filterNot { it.id == lostId && it.via == "wifi" } }
            }
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "NSD discovery failed: $errorCode")
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        discoveryListener = discListener
        runCatching {
            manager.discoverServices(NSD_TYPE, NsdManager.PROTOCOL_DNS_SD, discListener)
        }.onFailure { Log.w(TAG, "NSD discover error", it) }
    }

    private fun stopNsd() {
        val manager = nsdManager ?: return
        discoveryListener?.let { listener ->
            runCatching { manager.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
        registrationListener?.let { listener ->
            runCatching { manager.unregisterService(listener) }
        }
        registrationListener = null
        localServiceName = null
    }

    @SuppressLint("MissingPermission")
    private fun startBleIfPermitted(myUser: String, myDisplayName: String, myMinutes: Long) {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return
        val adapter: BluetoothAdapter = btManager.adapter ?: return
        if (!adapter.isEnabled) return
        val serviceParcel = ParcelUuid(BLE_SERVICE_UUID)

        if (hasBluetoothAdvertisePermission()) {
            val advertiser = adapter.bluetoothLeAdvertiser
            if (advertiser != null) {
                val settings = AdvertiseSettings.Builder()
                    .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
                    .setConnectable(false)
                    .setTimeout(0)
                    .build()
                val payload = "$myUser|${myDisplayName.take(10)}|$myMinutes".toByteArray(StandardCharsets.UTF_8).take(22).toByteArray()
                val data = AdvertiseData.Builder()
                    .addServiceUuid(serviceParcel)
                    .addServiceData(serviceParcel, payload)
                    .build()
                val cb = object : AdvertiseCallback() {
                    override fun onStartFailure(errorCode: Int) {
                        Log.w(TAG, "BLE advertise failed: $errorCode")
                    }
                }
                bleAdvertiseCallback = cb
                runCatching { advertiser.startAdvertising(settings, data, cb) }
                    .onFailure { Log.w(TAG, "BLE advertise error", it) }
            }
        }

        if (hasBluetoothScanPermission()) {
            val scanner = adapter.bluetoothLeScanner ?: return
            val filter = ScanFilter.Builder().setServiceUuid(serviceParcel).build()
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
                .build()
            val cb = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val raw = result.scanRecord?.getServiceData(serviceParcel) ?: return
                    val parts = String(raw, StandardCharsets.UTF_8).split("|")
                    val u = parts.getOrNull(0)?.trim().orEmpty()
                    if (u.isEmpty()) return
                    val n = parts.getOrNull(1)?.trim().orEmpty().ifBlank { u }
                    val m = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                    recordPeer(
                        NearbyFriendPeer(
                            id = normalizeFriendId(u),
                            username = u,
                            displayName = n,
                            totalMinutes = m,
                            via = "bluetooth",
                        ),
                        mySafeUser = myUser,
                    )
                }
            }
            bleScanCallback = cb
            runCatching { scanner.startScan(listOf(filter), settings, cb) }
                .onFailure { Log.w(TAG, "BLE scan error", it) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopBle() {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return
        val adapter = btManager.adapter ?: return
        bleScanCallback?.let { cb ->
            if (hasBluetoothScanPermission()) {
                runCatching { adapter.bluetoothLeScanner?.stopScan(cb) }
            }
        }
        bleScanCallback = null
        bleAdvertiseCallback?.let { cb ->
            if (hasBluetoothAdvertisePermission()) {
                runCatching { adapter.bluetoothLeAdvertiser?.stopAdvertising(cb) }
            }
        }
        bleAdvertiseCallback = null
    }
}
