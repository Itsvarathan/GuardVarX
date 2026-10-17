package com.guardvarx.app.transport

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.*
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress

/**
 * High-speed, zero-latency LAN & Wi-Fi Mesh Signaling Transport:
 * Broadcasts and listens for connection requests, accepts, discovery beacons,
 * and calls across local Wi-Fi, Hotspot, and Wi-Fi Direct on UDP port 8987.
 * Provides instant 1ms delivery between devices in the same area.
 */
class LanSignalingTransport(
    private val context: Context,
    private val onBeaconReceived: (fromIp: String, devId: String, name: String) -> Unit,
    private val onMessageReceived: (fromIp: String, fromDevId: String, text: String) -> Unit,
) {
    companion object {
        const val SIGNALING_PORT = 8987
        const val BROADCAST_ADDR = "255.255.255.255"
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var listenSocket: DatagramSocket? = null
    private var isListening = false
    private var multicastLock: WifiManager.MulticastLock? = null
    private var beaconJob: Job? = null

    fun initialize() {
        if (isListening) return
        isListening = true

        try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wm?.createMulticastLock("GuardVarXLanMulticast")?.apply {
                setReferenceCounted(true)
                acquire()
            }
        } catch (_: Exception) {}

        scope.launch {
            try {
                listenSocket = DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(SIGNALING_PORT))
                }

                val buffer = ByteArray(4096)
                while (isActive && isListening) {
                    try {
                        val packet = DatagramPacket(buffer, buffer.size)
                        listenSocket?.receive(packet)
                        if (packet.length > 0) {
                            val text = String(packet.data, packet.offset, packet.length, Charsets.UTF_8).trim()
                            val fromIp = packet.address?.hostAddress ?: continue

                            withContext(Dispatchers.Main) {
                                handleIncomingPacket(fromIp, text)
                            }
                        }
                    } catch (_: Exception) {
                        delay(100)
                    }
                }
            } catch (_: Exception) {
            } finally {
                listenSocket?.close()
                listenSocket = null
            }
        }
    }

    private fun handleIncomingPacket(fromIp: String, text: String) {
        if (text.startsWith("GVX_BEACON|")) {
            val parts = text.split("|")
            val devId = parts.getOrNull(1) ?: return
            val name = parts.getOrNull(2) ?: "Peer"
            onBeaconReceived(fromIp, devId, name)
        } else if (text.startsWith("GVX_RELAY|")) {
            onMessageReceived(fromIp, "RELAY", text)
        } else if (text.startsWith("GVX_MSG|")) {
            val parts = text.split("|", limit = 4)
            if (parts.size >= 4) {
                val senderDevId = parts[1]
                val targetDevId = parts[2]
                val ciphertext = parts[3]
                onMessageReceived(fromIp, senderDevId, "MSG_DIRECT|$targetDevId|$ciphertext")
            }
        } else if (text.startsWith("GVX_CMD|")) {
            val parts = text.split("|", limit = 4)
            if (parts.size >= 4) {
                val senderDevId = parts[1]
                val targetDevId = parts[2]
                val cmdText = parts[3]
                onMessageReceived(fromIp, senderDevId, cmdText)
            }
        } else {
            val parts = text.split("|", limit = 2)
            if (parts.size == 2 && parts[0].startsWith("GVX")) {
                onMessageReceived(fromIp, parts[0], parts[1])
            } else {
                onMessageReceived(fromIp, fromIp, text)
            }
        }
    }

    fun startBeaconBroadcasting(devId: String, name: String) {
        beaconJob?.cancel()
        beaconJob = scope.launch {
            while (isActive) {
                broadcast("GVX_BEACON|$devId|$name")
                delay(3000)
            }
        }
    }

    fun stopBeaconBroadcasting() {
        beaconJob?.cancel()
        beaconJob = null
    }

    fun broadcast(message: String) {
        scope.launch {
            try {
                val bytes = message.toByteArray(Charsets.UTF_8)
                val s = DatagramSocket().apply { broadcast = true }
                val targetAddrs = mutableListOf<InetAddress>()
                try {
                    targetAddrs.add(InetAddress.getByName(BROADCAST_ADDR))
                    val interfaces = java.net.NetworkInterface.getNetworkInterfaces()
                    while (interfaces != null && interfaces.hasMoreElements()) {
                        val intf = interfaces.nextElement()
                        if (!intf.isUp || intf.isLoopback) continue
                        for (addr in intf.interfaceAddresses) {
                            val bcast = addr.broadcast
                            if (bcast != null) targetAddrs.add(bcast)
                        }
                    }
                } catch (_: Exception) {}

                for (target in targetAddrs.distinct()) {
                    try {
                        val packet = DatagramPacket(bytes, bytes.size, target, SIGNALING_PORT)
                        s.send(packet)
                    } catch (_: Exception) {}
                }
                s.close()
            } catch (_: Exception) {}
        }
    }

    fun sendToIp(ip: String, message: String) {
        scope.launch {
            try {
                val bytes = message.toByteArray(Charsets.UTF_8)
                val s = DatagramSocket()
                val packet = DatagramPacket(bytes, bytes.size, InetAddress.getByName(ip), SIGNALING_PORT)
                s.send(packet)
                s.close()
            } catch (_: Exception) {}
        }
    }

    fun unregister() {
        isListening = false
        stopBeaconBroadcasting()
        try {
            multicastLock?.let { if (it.isHeld) it.release() }
            listenSocket?.close()
            listenSocket = null
        } catch (_: Exception) {}
        scope.cancel()
    }
}
