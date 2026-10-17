package com.guardvarx.app.transport

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.NetworkInfo
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.*
import android.os.Looper
import kotlinx.coroutines.*
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * Phase 2 Wi-Fi Direct (Wi-Fi P2P) Transport:
 * Handles high-bandwidth offline device connections, TCP data sockets, and group management.
 */
class WifiDirectTransport(
    private val context: Context,
    private val onConnectionChanged: (connected: Boolean, isGroupOwner: Boolean, hostAddress: String?) -> Unit,
    private val onDataReceived: (String) -> Unit,
    private val onPeersDiscovered: ((List<WifiP2pDevice>) -> Unit)? = null,
) {
    companion object {
        const val DATA_PORT = 8988
        const val AUDIO_PORT = 8989
    }

    private val p2pManager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var p2pChannel: WifiP2pManager.Channel? = null

    private var serverJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    var isWifiP2pEnabled = false
        private set

    var connectedHostAddress: String? = null
        private set

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent?) {
            intent ?: return
            when (intent.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                    isWifiP2pEnabled = state == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                }
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    p2pChannel?.let { ch ->
                        try {
                            p2pManager?.requestPeers(ch) { peersList ->
                                val list = peersList?.deviceList?.toList() ?: emptyList()
                                onPeersDiscovered?.invoke(list)
                            }
                        } catch (_: SecurityException) { } catch (_: Exception) { }
                    }
                }
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val networkInfo = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO, NetworkInfo::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra<NetworkInfo>(WifiP2pManager.EXTRA_NETWORK_INFO)
                    }
                    if (networkInfo?.isConnected == true) {
                        p2pManager?.requestConnectionInfo(p2pChannel) { info ->
                            val host = info.groupOwnerAddress?.hostAddress
                            connectedHostAddress = host
                            onConnectionChanged(true, info.isGroupOwner, host)
                            if (info.isGroupOwner) {
                                startServer()
                            }
                        }
                    } else {
                        connectedHostAddress = null
                        onConnectionChanged(false, false, null)
                        stopServer()
                    }
                }
            }
        }
    }

    fun initialize() {
        try {
            p2pChannel = p2pManager?.initialize(context, Looper.getMainLooper(), null)
            val intentFilter = IntentFilter().apply {
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
            }
            context.registerReceiver(receiver, intentFilter)
        } catch (_: Exception) { }
    }

    fun unregister() {
        try {
            context.unregisterReceiver(receiver)
            stopServer()
            scope.cancel()
        } catch (_: Exception) { }
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery() {
        val ch = p2pChannel ?: return
        try {
            p2pManager?.discoverPeers(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() { }
                override fun onFailure(reason: Int) { }
            })
        } catch (_: SecurityException) { } catch (_: Exception) { }
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        val ch = p2pChannel ?: return
        try {
            p2pManager?.stopPeerDiscovery(ch, null)
        } catch (_: SecurityException) { } catch (_: Exception) { }
    }

    @SuppressLint("MissingPermission")
    fun connect(deviceAddress: String, onResult: (Boolean) -> Unit) {
        val ch = p2pChannel ?: run { onResult(false); return }
        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
            wps.setup = WpsInfo.PBC
        }
        try {
            p2pManager?.connect(ch, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    onResult(true)
                }
                override fun onFailure(reason: Int) {
                    onResult(false)
                }
            })
        } catch (_: SecurityException) {
            onResult(false)
        } catch (_: Exception) {
            onResult(false)
        }
    }

    private fun startServer() {
        stopServer()
        serverJob = scope.launch {
            try {
                val ss = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(DATA_PORT))
                }
                serverSocket = ss
                while (isActive) {
                    val client = ss.accept()
                    launch { handleClient(client) }
                }
            } catch (_: Exception) { 
            } finally {
                try { serverSocket?.close() } catch (_: Exception) { }
                serverSocket = null
            }
        }
    }

    private fun stopServer() {
        try { serverSocket?.close() } catch (_: Exception) { }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
    }

    private suspend fun handleClient(socket: Socket) = withContext(Dispatchers.IO) {
        try {
            val input: InputStream = socket.getInputStream()
            val buffer = ByteArray(4096)
            var bytesRead: Int
            while (input.read(buffer).also { bytesRead = it } != -1) {
                val message = String(buffer, 0, bytesRead, Charsets.UTF_8)
                withContext(Dispatchers.Main) {
                    onDataReceived(message)
                }
            }
        } catch (_: Exception) { } finally {
            try { socket.close() } catch (_: Exception) { }
        }
    }

    fun sendData(host: String, data: String, onDone: (Boolean) -> Unit) {
        scope.launch {
            var success = false
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, DATA_PORT), 3000)
                    val output: OutputStream = socket.getOutputStream()
                    output.write(data.toByteArray(Charsets.UTF_8))
                    output.flush()
                    success = true
                }
            } catch (_: Exception) { }
            withContext(Dispatchers.Main) {
                onDone(success)
            }
        }
    }
}
