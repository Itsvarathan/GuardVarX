package com.guardvarx.app.transport

import com.guardvarx.app.data.RelayItem
import kotlinx.coroutines.*
import java.util.Collections

/**
 * Store-and-Forward Multi-Hop Mesh Relay Engine:
 * Enables messages and emergency SOS alerts to traverse across multiple phones.
 * Phone A (0m) -> Phone B (100m) -> Phone C (200m).
 * Features:
 * - Anti-storm message deduplication (LRU set)
 * - Hop count tracking and decrementing TTL
 * - Automatic store-and-forward queue
 * - Transparent relaying over BLE and Wi-Fi LAN
 */
class MeshRelayManager(
    private val localDevIdProvider: () -> String,
    private val onDeliverLocally: (fromDevId: String, text: String) -> Unit,
    private val onBroadcastOut: (String) -> Unit,
    private val onRelayStatusChanged: (RelayItem) -> Unit
) {
    companion object {
        const val DEFAULT_MAX_HOPS = 4
        const val MAX_DEDUP_CACHE_SIZE = 500
    }

    private val seenMessageIds = Collections.synchronizedSet(LinkedHashSet<String>())
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    var isRelayEnabled = true

    fun processIncomingPacket(rawText: String): Boolean {
        if (!rawText.startsWith("GVX_RELAY|")) return false

        val tokens = rawText.split("|", limit = 7)
        if (tokens.size < 7) return false

        val msgId = tokens[1]
        val originalSender = tokens[2]
        val targetDevId = tokens[3]
        val hopCount = tokens[4].toIntOrNull() ?: 1
        val maxHops = tokens[5].toIntOrNull() ?: DEFAULT_MAX_HOPS
        val innerPayload = tokens[6]

        val myDevId = localDevIdProvider()

        // 1. Loopback / Duplicate suppression
        if (originalSender.equals(myDevId, ignoreCase = true)) return true
        if (seenMessageIds.contains(msgId)) return true

        seenMessageIds.add(msgId)
        if (seenMessageIds.size > MAX_DEDUP_CACHE_SIZE) {
            val iterator = seenMessageIds.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }

        // 2. Are we the intended recipient?
        val isForMe = targetDevId.equals(myDevId, ignoreCase = true) || targetDevId.equals("ALL", ignoreCase = true)
        if (isForMe) {
            onDeliverLocally(originalSender, innerPayload)
        }

        // 3. Multi-hop Relay Forwarding
        if (!targetDevId.equals(myDevId, ignoreCase = true) && hopCount < maxHops && isRelayEnabled) {
            val nextHop = hopCount + 1
            val relayedPacket = "GVX_RELAY|$msgId|$originalSender|$targetDevId|$nextHop|$maxHops|$innerPayload"

            val relayItem = RelayItem(
                id = msgId,
                sos = innerPayload.contains("SOS"),
                from = originalSender,
                to = targetDevId,
                expires = "Hop $nextHop of $maxHops",
                hops = nextHop,
                failed = false
            )
            onRelayStatusChanged(relayItem)

            scope.launch {
                // Jitter delay (100-300ms) to prevent collisions with other relay nodes
                delay((100L..300L).random())
                onBroadcastOut(relayedPacket)
            }
        }
        return true
    }

    fun wrapForRelay(targetDevId: String, payload: String, maxHops: Int = DEFAULT_MAX_HOPS): String {
        val msgId = "rel-${System.currentTimeMillis()}-${(1000..9999).random()}"
        val myDevId = localDevIdProvider()
        seenMessageIds.add(msgId)
        return "GVX_RELAY|$msgId|$myDevId|$targetDevId|1|$maxHops|$payload"
    }
}
