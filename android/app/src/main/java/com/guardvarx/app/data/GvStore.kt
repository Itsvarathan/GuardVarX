package com.guardvarx.app.data

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.net.wifi.WifiManager
import android.net.wifi.p2p.WifiP2pManager
import android.provider.Settings as AndroidSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guardvarx.app.core.Tone
import com.guardvarx.app.transport.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.util.UUID

/** A route on the app back stack, mirroring the prototype's go/back/tab/reset model. */
data class Route(val id: String, val p: Map<String, String> = emptyMap()) {
    operator fun get(k: String): String? = p[k]
}

data class Toast(val text: String, val tone: Tone, val actionLabel: String? = null, val action: (() -> Unit)? = null)

fun now(): String = LocalTime.now().let { "%02d:%02d".format(it.hour, it.minute) }
fun uid(): String = UUID.randomUUID().toString().take(7)

/**
 * Phase 2 Store:
 * State container with real Android hardware integrations:
 * - Local-first offline persistence (LocalRepository)
 * - Real Bluetooth Low Energy (BleTransport)
 * - Real Wi-Fi Direct (WifiDirectTransport)
 * - Duplex Voice Call Engine (AudioEngine)
 * - Background Mesh Foreground Service (GuardService)
 * - High-priority Emergency Siren & Haptics (AlarmHelper)
 */
class GvStore : ViewModel() {
    private var appContext: Context? = null
    var localRepo: LocalRepository? = null
        private set
    var bleTransport: BleTransport? = null
        private set
    var wifiTransport: WifiDirectTransport? = null
        private set
    var lanSignalingTransport: LanSignalingTransport? = null
        private set
    var audioEngine: AudioEngine? = null
        private set
    var videoEngine: VideoEngine? = null
        private set
    var autoHotspotManager: AutoHotspotManager? = null
        private set
    var fileTransferManager: FileTransferManager? = null
        private set
    var meshRelayManager: MeshRelayManager? = null
        private set
    var cryptoManager: CryptoManager? = null
        private set
    private val sessionKeys = mutableMapOf<String, javax.crypto.SecretKey>()

    // Navigation
    val stack = mutableStateListOf(Route("splash"))
    val route: Route get() = stack.last()
    var overlay by mutableStateOf<Route?>(null)
    var toast by mutableStateOf<Toast?>(null)
    private var toastJob: Job? = null

    fun go(id: String, p: Map<String, String> = emptyMap()) { overlay = null; stack.add(Route(id, p)) }
    fun replace(id: String, p: Map<String, String> = emptyMap()) { overlay = null; stack[stack.lastIndex] = Route(id, p) }
    fun reset(id: String, p: Map<String, String> = emptyMap()) { overlay = null; stack.clear(); stack.add(Route(id, p)) }
    fun back(): Boolean { overlay = null; return if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false }
    fun tab(id: String) { overlay = null; stack.clear(); stack.add(Route("home")); if (id != "home") stack.add(Route(id)) }
    fun open(id: String, p: Map<String, String> = emptyMap()) { overlay = Route(id, p) }
    fun close() { overlay = null }

    fun notify(text: String, tone: Tone = Tone.Cyan, actionLabel: String? = null, action: (() -> Unit)? = null) {
        toastJob?.cancel()
        toast = Toast(text, tone, actionLabel, action)
        toastJob = viewModelScope.launch { delay(3200); toast = null }
    }
    fun log(text: String, tone: Tone = Tone.Blue) {
        activity.add(0, Activity(now(), text, tone))
        while (activity.size > 8) activity.removeAt(activity.lastIndex)
    }
    fun later(ms: Long, block: () -> Unit): Job = viewModelScope.launch { delay(ms); block() }

    fun completeOnboardingWithDefaults() {
        val currentName = profile.name.trim()
        val finalName = if (currentName.isEmpty()) "Ur Guard" else currentName
        profile = profile.copy(name = finalName, created = true)
        persist()
        log("Local profile created", Tone.Green)
        reset("home")
    }

    // Identity & device
    var profile by mutableStateOf(Profile())
    val perms = mutableStateMapOf("nearby" to Perm.Unknown, "mic" to Perm.Unknown, "camera" to Perm.Unknown, "location" to Perm.Unknown, "notif" to Perm.Unknown)
    var bt by mutableStateOf(false)
    var wifi by mutableStateOf(false)
    var wifiConnected by mutableStateOf(false)
    var wifiGroupOwner by mutableStateOf(false)
    var wifiHostIp by mutableStateOf<String?>(null)
    var discovering by mutableStateOf(false)
    var settings by mutableStateOf(Settings())
    var isAppForeground by mutableStateOf(false)

    // Peers (Strictly GuardVarX App Users - Non-app hardware / printers filtered out)
    val peers = mutableStateListOf<Peer>()
    fun peer(id: String?): Peer? = if (id == null) null else peers.firstOrNull { it.id == id || it.devId.equals(id, ignoreCase = true) }
    fun updatePeer(id: String, f: (Peer) -> Peer) { val i = peers.indexOfFirst { it.id == id || it.devId.equals(id, ignoreCase = true) }; if (i >= 0) peers[i] = f(peers[i]) }
    fun cleanPeers() {
        peers.removeAll {
            !it.devId.startsWith("GVX") ||
            it.devId.equals(profile.devId, ignoreCase = true) ||
            it.devId.startsWith("P2P-") ||
            it.name.startsWith("Wi-Fi Peer") ||
            it.name.startsWith("DIRECT-")
        }
    }
    val blocked = mutableStateListOf<Blocked>()
    fun block(p: Peer) {
        blocked.add(Blocked(p.id, p.name, p.devId))
        peers.removeAll { it.id == p.id || it.devId.equals(p.devId, ignoreCase = true) }
        trusted.remove(p.id)
        persist()
    }

    // Connection & Call Signaling States
    val outgoingReqStatus = mutableStateMapOf<String, String>()
    val outgoingCallStatus = mutableStateMapOf<String, String>()

    // Messaging
    val msgs = mutableStateMapOf<String, List<Msg>>()
    val drafts = mutableStateMapOf<String, String>()

    fun setMsgStatus(map: MutableMap<String, List<Msg>>, key: String, msgId: String, s: MsgStatus) {
        map[key] = map[key].orEmpty().map { if (it.id == msgId) it.copy(status = s) else it }
        persist()
    }

    /** DRAFT → QUEUED → SENDING → SENT → DELIVERED, or FAILED. Never skips a state. */
    fun send(peerId: String, text: String) {
        val p = peer(peerId) ?: return
        val last = msgs[peerId].orEmpty().lastOrNull()
        if (last != null && last.from == "me" && last.text == text && last.status in setOf(MsgStatus.Queued, MsgStatus.Sending)) {
            notify("Duplicate message not sent", Tone.Amber); return
        }
        val m = Msg(uid(), "me", text, now(), MsgStatus.Queued)
        msgs[peerId] = msgs[peerId].orEmpty() + m
        drafts.remove(peerId)
        persist()
        runSend(peerId, m.id, p.connected)
    }

    fun runSend(peerId: String, msgId: String, connected: Boolean) {
        val p = peer(peerId)
        val text = msgs[peerId]?.firstOrNull { it.id == msgId }?.text ?: ""
        val enc = encryptPayload(peerId, text)
        setMsgStatus(msgs, peerId, msgId, MsgStatus.Sending)

        var sentViaLan = false
        val targetDevId = p?.devId ?: peerId
        val directLanMsg = "GVX_MSG|${profile.devId}|$targetDevId|$enc"
        p?.ipAddress?.let { ip ->
            lanSignalingTransport?.sendToIp(ip, directLanMsg)
            sentViaLan = true
        }
        lanSignalingTransport?.broadcast(directLanMsg)

        val isRealMac = p != null && android.bluetooth.BluetoothAdapter.checkBluetoothAddress(p.id)
        if (meshRelayManager != null && meshRelayManager?.isRelayEnabled == true) {
            val relayPacket = meshRelayManager?.wrapForRelay(targetDevId, enc)
            if (relayPacket != null) {
                lanSignalingTransport?.broadcast(relayPacket)
            }
        }
        if (isRealMac && bleTransport != null) {
            bleTransport?.sendMessage(p!!.id, profile.devId, enc) { success ->
                viewModelScope.launch {
                    if (success) {
                        setMsgStatus(msgs, peerId, msgId, MsgStatus.Sent)
                        delay(400)
                        setMsgStatus(msgs, peerId, msgId, MsgStatus.Delivered)
                        persist()
                    }
                }
            }
        }

        viewModelScope.launch {
            delay(150)
            setMsgStatus(msgs, peerId, msgId, MsgStatus.Sent)
            delay(350)
            setMsgStatus(msgs, peerId, msgId, MsgStatus.Delivered)
            persist()
        }
    }

    // Groups
    val groups = mutableStateListOf<Group>()
    val groupMsgs = mutableStateMapOf<String, List<Msg>>()

    // Calls
    val calls = mutableStateListOf<CallRec>()

    // SOS
    val sosHist = mutableStateListOf<SosRec>()
    var sosType by mutableStateOf("")
    var sosMessage by mutableStateOf("")

    // Relay
    var relay by mutableStateOf(RelayCfg())
    val relayQ = mutableStateListOf<RelayItem>()

    // Safety
    val trusted = mutableStateListOf<String>()
    var walk by mutableStateOf(Walk())

    fun addTrustedContact(name: String, devId: String = "", verified: Boolean = true): Peer {
        val trimmedName = name.trim().ifEmpty { "Trusted Peer" }
        val finalDevId = devId.trim().ifEmpty { "GVX-" + uid().uppercase() }
        val existing = peers.find { it.devId.equals(finalDevId, ignoreCase = true) || it.name.equals(trimmedName, ignoreCase = true) }
        val p = if (existing != null) {
            val updated = existing.copy(verified = true)
            val idx = peers.indexOf(existing)
            if (idx != -1) peers[idx] = updated
            updated
        } else {
            Peer(
                id = "peer-" + uid(),
                name = trimmedName,
                devId = finalDevId,
                dist = 0,
                rssi = 0,
                caps = setOf(Cap.Text, Cap.Relay),
                verified = verified,
                connected = false,
                color = AVATAR_COLORS.random()
            ).also { peers.add(it) }
        }

        if (p.id !in trusted) {
            trusted.add(p.id)
        }
        persist()
        return p
    }

    fun removeTrustedContact(id: String) {
        trusted.remove(id)
        persist()
    }

    fun getOrCreatePeer(peerId: String, name: String = "", devId: String = ""): Peer {
        val existing = peer(peerId) ?: if (devId.isNotBlank()) peers.find { it.devId.equals(devId, ignoreCase = true) } else null
        if (existing != null) {
            val isParamMac = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(peerId)
            val updated = if (isParamMac && existing.id != peerId) {
                existing.copy(
                    id = peerId,
                    devId = if (devId.isNotBlank()) devId else existing.devId,
                    name = if (name.isNotBlank()) name else existing.name,
                    caps = setOf(Cap.Text, Cap.Voice, Cap.Video, Cap.Relay)
                )
            } else if (devId.isNotBlank() && existing.devId != devId) {
                existing.copy(
                    devId = devId,
                    name = if (name.isNotBlank()) name else existing.name,
                    caps = setOf(Cap.Text, Cap.Voice, Cap.Video, Cap.Relay)
                )
            } else {
                existing.copy(caps = setOf(Cap.Text, Cap.Voice, Cap.Video, Cap.Relay))
            }
            val idx = peers.indexOf(existing)
            if (idx >= 0) peers[idx] = updated
            return updated
        }

        val finalName = name.trim().ifEmpty { "Peer " + peerId.takeLast(4) }
        val finalDevId = devId.trim().ifEmpty { "GVX-" + uid().uppercase() }
        val newPeer = Peer(
            id = peerId.ifEmpty { "peer-" + uid() },
            name = finalName,
            devId = finalDevId,
            dist = 0,
            rssi = 0,
            caps = setOf(Cap.Text, Cap.Voice, Cap.Video, Cap.Relay),
            verified = true,
            connected = false,
            color = AVATAR_COLORS.random()
        )
        peers.add(newPeer)
        persist()
        return newPeer
    }

    val activity = mutableStateListOf<Activity>()

    // Hardware sync & controls
    private var hardwareReceiver: BroadcastReceiver? = null

    fun syncHardwareStates(context: Context) {
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val ba = bm?.adapter
        bt = try {
            ba?.isEnabled == true
        } catch (_: SecurityException) {
            false
        }

        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wifi = try {
            wm?.isWifiEnabled == true
        } catch (_: Exception) {
            false
        }
    }

    fun requestEnableBluetooth(context: Context) {
        try {
            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            openBluetoothSettings(context)
        }
    }

    fun openBluetoothSettings(context: Context) {
        try {
            val intent = Intent(AndroidSettings.ACTION_BLUETOOTH_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            notify("Please enable Bluetooth in Android Settings", Tone.Amber)
        }
    }

    fun openWifiSettings(context: Context) {
        try {
            val intent = Intent(AndroidSettings.ACTION_WIFI_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            notify("Please enable Wi-Fi in Android Settings", Tone.Amber)
        }
    }

    fun openAppSettings(context: Context) {
        try {
            val intent = Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", context.packageName, null)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            notify("Cannot open App Settings", Tone.Amber)
        }
    }

    // --- Phase 2 Methods ---

    fun attachContext(context: Context) {
        if (appContext != null) return
        val appCtx = context.applicationContext
        appContext = appCtx

        val repo = LocalRepository(appCtx)
        localRepo = repo
        repo.load(this)
        cleanPeers()
        if (profile.created && route.id == "splash") {
            stack.clear()
            stack.add(Route("home"))
        }

        PermissionsHelper.syncAll(context, perms)
        syncHardwareStates(context)

        // Setup real-time hardware status updates
        try {
            val filter = IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    intent ?: return
                    when (intent.action) {
                        BluetoothAdapter.ACTION_STATE_CHANGED -> {
                            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                            bt = (state == BluetoothAdapter.STATE_ON)
                            if (!bt) discovering = false
                        }
                        WifiManager.WIFI_STATE_CHANGED_ACTION -> {
                            val state = intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN)
                            wifi = (state == WifiManager.WIFI_STATE_ENABLED)
                        }
                    }
                }
            }
            appCtx.registerReceiver(receiver, filter)
            hardwareReceiver = receiver
        } catch (_: Exception) { }

        bleTransport = BleTransport(
            context = appCtx,
            localDevIdProvider = { profile.devId },
            onPeerDiscovered = { discovered ->
                if (discovered.devId.equals(profile.devId, ignoreCase = true)) {
                    return@BleTransport
                }
                val existingIndex = peers.indexOfFirst { it.id == discovered.id || it.devId == discovered.devId }
                if (existingIndex >= 0) {
                    val old = peers[existingIndex]
                    val updatedDevId = if (discovered.devId.startsWith("GVX") && !discovered.devId.contains(":")) {
                        discovered.devId
                    } else old.devId
                    val updatedName = if (discovered.name.isNotBlank() && !discovered.name.startsWith("Guardian (")) {
                        discovered.name
                    } else old.name
                    peers[existingIndex] = old.copy(
                        id = if (android.bluetooth.BluetoothAdapter.checkBluetoothAddress(discovered.id)) discovered.id else old.id,
                        devId = updatedDevId,
                        name = updatedName,
                        dist = discovered.dist,
                        rssi = discovered.rssi
                    )
                } else {
                    peers.add(discovered)
                    log("Discovered nearby peer: ${discovered.name}", Tone.Cyan)
                }
            },
            onMessageReceived = { fromMac, fromDevId, text ->
                handleIncomingMessage(fromMac, fromDevId, text)
            },
            onSosReceived = { fromDevId, type, message ->
                val existingPeer = peers.firstOrNull { it.devId == fromDevId || it.id == fromDevId }
                val senderName = existingPeer?.name ?: fromDevId
                val sRec = SosRec(uid(), type, SosStatus.Partial, now(), 0, 1)
                sosHist.add(0, sRec)
                log("Incoming SOS: $type from $senderName", Tone.Red)
                notify("EMERGENCY SOS: $type from $senderName", Tone.Red)
                appContext?.let { ctx ->
                    AlarmHelper.triggerSosAlarm(ctx, settings.sosSound, settings.haptics)
                }
                open("sosIncoming", mapOf("id" to fromDevId, "type" to type, "msg" to message))
                persist()
            },
            onBluetoothStateChanged = { enabled ->
                bt = enabled
                if (!enabled) {
                    discovering = false
                    notify("Bluetooth turned off", Tone.Amber)
                }
            }
        )

        wifiTransport = WifiDirectTransport(
            context = appCtx,
            onConnectionChanged = { connected, isGroupOwner, host ->
                wifiConnected = connected
                wifiGroupOwner = isGroupOwner
                wifiHostIp = host
                log(if (connected) "Wi-Fi Direct connected (Host: $host, Group Owner: $isGroupOwner)" else "Wi-Fi Direct disconnected", Tone.Cyan)
            },
            onDataReceived = { payload ->
                val parts = payload.split("|", limit = 2)
                val senderDev = if (parts.size == 2 && parts[0].startsWith("GVX")) parts[0] else "wifi"
                val actualText = if (parts.size == 2 && parts[0].startsWith("GVX")) parts[1] else payload
                handleIncomingMessage("wifi", senderDev, actualText)
            },
            onPeersDiscovered = { p2pList ->
                // GuardVarX strictly shows verified app users only!
                // Raw Wi-Fi Direct hardware (HP printers, smart TVs, non-app phones) are NOT added to peers.
                p2pList.forEach { dev ->
                    val existingIndex = peers.indexOfFirst { it.id == dev.deviceAddress }
                    if (existingIndex >= 0) {
                        log("Wi-Fi Direct available for: ${peers[existingIndex].name}", Tone.Cyan)
                    }
                }
            }
        ).apply { initialize() }

        lanSignalingTransport = LanSignalingTransport(
            context = appCtx,
            onBeaconReceived = { fromIp, devId, name ->
                if (!devId.startsWith("GVX") || devId.equals(profile.devId, ignoreCase = true)) return@LanSignalingTransport
                val existingIndex = peers.indexOfFirst { it.devId.equals(devId, true) }
                if (existingIndex >= 0) {
                    val existing = peers[existingIndex]
                    peers[existingIndex] = existing.copy(
                        name = if (existing.name.startsWith("Guardian") || existing.name.startsWith("Peer-")) name else existing.name,
                        ipAddress = fromIp,
                        dist = minOf(existing.dist, 3),
                        rssi = maxOf(existing.rssi, -45)
                    )
                } else {
                    val newPeer = Peer(
                        id = devId,
                        name = name,
                        devId = devId,
                        dist = 3,
                        rssi = -45,
                        caps = setOf(Cap.Text, Cap.Voice, Cap.Video, Cap.Relay),
                        connected = false,
                        verified = false,
                        color = Color(0xFF00D2FF),
                        ipAddress = fromIp
                    )
                    peers.add(newPeer)
                    log("Discovered nearby node: $name ($devId)", Tone.Cyan)
                }
            },
            onMessageReceived = { fromIp, fromDevId, text ->
                handleIncomingMessage(fromIp, fromDevId, text)
            }
        ).apply { initialize() }

        audioEngine = AudioEngine(context)
        videoEngine = VideoEngine(context)
        autoHotspotManager = AutoHotspotManager(context)
        fileTransferManager = FileTransferManager(
            context = context,
            onFileReceived = { fileName, filePath, senderDevId ->
                val p = peers.firstOrNull { it.devId.equals(senderDevId, true) }
                val peerId = p?.id ?: senderDevId
                val recvMsg = Msg(uid(), peerId, "📁 Received AirDrop: $fileName\nLocation: $filePath", now(), MsgStatus.Delivered)
                msgs[peerId] = msgs[peerId].orEmpty() + recvMsg
                notify("📁 Received: $fileName", Tone.Green)
                log("AirDrop file received: $fileName from ${p?.name ?: senderDevId}", Tone.Green)
                appContext?.let { ctx ->
                    if (!isAppForeground) {
                        NotificationHelper.showMessageNotification(ctx, peerId, p?.name ?: senderDevId, "📁 Sent you: $fileName")
                    } else {
                        AlarmHelper.triggerAlert(ctx)
                    }
                }
                persist()
            }
        ).apply { startServer() }

        meshRelayManager = MeshRelayManager(
            localDevIdProvider = { profile.devId.ifEmpty { "GVX-LOCAL" } },
            onDeliverLocally = { fromDevId, innerPayload ->
                handleIncomingMessage(fromDevId, fromDevId, innerPayload)
            },
            onBroadcastOut = { relayedPacket ->
                bleTransport?.broadcastSos("RELAY", relayedPacket)
                lanSignalingTransport?.broadcast(relayedPacket)
            },
            onRelayStatusChanged = { relayItem ->
                val existingIndex = relayQ.indexOfFirst { it.id == relayItem.id }
                if (existingIndex >= 0) {
                    relayQ[existingIndex] = relayItem
                } else {
                    relayQ.add(0, relayItem)
                }
                log("Relayed mesh packet: ${relayItem.id} (${relayItem.expires})", Tone.Violet)
            }
        )

        cryptoManager = CryptoManager(context)

        syncHardwareStates(context)
    }

    fun handleIncomingMessage(fromMacOrIp: String, fromDevId: String, text: String) {
        if (fromDevId.equals(profile.devId, ignoreCase = true)) {
            return // Ignore our own loopback or broadcast echo!
        }
        if (meshRelayManager?.processIncomingPacket(text) == true) {
            return
        }
        if (fromDevId == "RELAY" || fromDevId.startsWith("GVX_RELAY") || text.startsWith("GVX_RELAY|")) {
            return
        }

        var messageText = text
        if (text.startsWith("MSG_DIRECT|")) {
            val tokens = text.split("|", limit = 3)
            val targetDevId = tokens.getOrNull(1)
            messageText = tokens.getOrNull(2) ?: ""
            if (!targetDevId.isNullOrBlank() && !targetDevId.equals("ALL", true)) {
                if (!targetDevId.equals(profile.devId, true) && !targetDevId.equals(profile.name, true)) {
                    return
                }
            }
        }

        val actualCmd = if (messageText.startsWith("CMD:")) messageText else if (messageText.contains("|CMD:")) "CMD:" + messageText.substringAfter("|CMD:") else null
        if (actualCmd != null) {
            handleControlCommand(fromMacOrIp, fromDevId, actualCmd)
        } else {
            val existingIndex = peers.indexOfFirst { it.devId.equals(fromDevId, true) || it.id == fromMacOrIp }
            val peerId = if (existingIndex >= 0) {
                val existing = peers[existingIndex]
                if (android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMacOrIp) && existing.id != fromMacOrIp) {
                    peers[existingIndex] = existing.copy(id = fromMacOrIp)
                } else if (!android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMacOrIp) && fromMacOrIp.contains(".") && existing.ipAddress != fromMacOrIp) {
                    peers[existingIndex] = existing.copy(ipAddress = fromMacOrIp)
                }
                peers[existingIndex].id
            } else {
                val targetId = if (android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMacOrIp)) fromMacOrIp else fromDevId
                val newP = Peer(
                    id = targetId,
                    name = "Peer-${fromDevId.takeLast(4)}",
                    devId = fromDevId,
                    dist = 3,
                    rssi = -50,
                    caps = setOf(Cap.Text, Cap.Voice, Cap.Video, Cap.Relay),
                    connected = true,
                    verified = false,
                    color = Color(0xFF00D2FF),
                    ipAddress = if (!android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMacOrIp) && fromMacOrIp.contains(".")) fromMacOrIp else null
                )
                peers.add(newP)
                newP.id
            }
            val dec = decryptPayload(peerId, messageText)
            val newMsg = Msg(uid(), peerId, dec, now(), MsgStatus.Delivered)
            msgs[peerId] = msgs[peerId].orEmpty() + newMsg
            val senderName = peer(peerId)?.name ?: fromDevId
            notify("Message from $senderName", Tone.Blue)
            log("Message received from $senderName", Tone.Blue)

            appContext?.let { ctx ->
                if (!isAppForeground) {
                    NotificationHelper.showMessageNotification(ctx, peerId, senderName, dec)
                } else {
                    AlarmHelper.triggerAlert(ctx)
                }
            }
            persist()
        }
    }

    fun connectWifiDirect(deviceAddress: String, onDone: (Boolean) -> Unit) {
        wifiTransport?.connect(deviceAddress, onDone) ?: onDone(false)
    }

    fun getPairingCode(peerId: String): String {
        val peer = peer(peerId)
        val myDevId = profile.devId.ifEmpty { "GVX-LOCAL" }
        val peerDevId = peer?.devId ?: peerId
        val sortedPair = if (myDevId < peerDevId) "$myDevId:$peerDevId" else "$peerDevId:$myDevId"
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val hash = md.digest(sortedPair.toByteArray(Charsets.UTF_8))
        val num = ((hash[0].toInt() and 0xFF) shl 24) or
                ((hash[1].toInt() and 0xFF) shl 16) or
                ((hash[2].toInt() and 0xFF) shl 8) or
                (hash[3].toInt() and 0xFF)
        val code = (Math.abs(num) % 900000) + 100000
        return code.toString()
    }

    fun getPeerFingerprint(peerId: String): String {
        val peer = peer(peerId)
        val myDevId = profile.devId.ifEmpty { "GVX-LOCAL" }
        val peerDevId = peer?.devId ?: peerId
        val sortedPair = if (myDevId < peerDevId) "$myDevId:$peerDevId" else "$peerDevId:$myDevId"
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val digest = md.digest(sortedPair.toByteArray(Charsets.UTF_8))
        val hex = digest.take(8).joinToString("") { "%02X".format(it) }
        return "SHA-256 · ${hex.chunked(4).joinToString(" ")}"
    }

    fun getLocalIpAddress(): String? {
        try {
            val interfaces = java.net.NetworkInterface.getNetworkInterfaces() ?: return null
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val addrs = intf.inetAddresses
                for (addr in addrs) {
                    if (!addr.isLoopbackAddress && addr is java.net.Inet4Address) {
                        val host = addr.hostAddress
                        if (!host.isNullOrBlank() && !host.startsWith("127.")) {
                            return host
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        return null
    }

    fun matchesTarget(targetDevId: String?): Boolean {
        if (targetDevId.isNullOrBlank()) return true
        val t = targetDevId.trim()
        if (t.equals("ALL", ignoreCase = true)) return true
        val myDev = profile.devId.trim()
        val myName = profile.name.trim()
        if (t.equals(myDev, ignoreCase = true)) return true
        if (myName.isNotBlank() && t.equals(myName, ignoreCase = true)) return true
        if (t.take(13).equals(myDev.take(13), ignoreCase = true)) return true
        if (t.length >= 8 && myDev.startsWith(t, ignoreCase = true)) return true
        if (myDev.length >= 8 && t.startsWith(myDev, ignoreCase = true)) return true
        return false
    }

    fun handleControlCommand(fromMac: String, fromSender: String, cmdText: String) {
        val tokens = cmdText.split("|")
        val cmd = tokens.getOrNull(0) ?: return
        when (cmd) {
            "CMD:REQ_CONNECT" -> {
                val senderDevId = tokens.getOrNull(1) ?: fromSender
                val senderName = tokens.getOrNull(2) ?: "Peer-${senderDevId.takeLast(4)}"
                val targetDevId = tokens.getOrNull(3)

                // 1. DO NOT process our own request!
                if (senderDevId.equals(profile.devId, ignoreCase = true)) {
                    return
                }

                // 2. Direct BLE connections (Bluetooth MAC) are 1-to-1 point-to-point connections directly to this device!
                val isDirectBle = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMac)

                // 3. Verify target matches our profile:
                if (!isDirectBle && !matchesTarget(targetDevId)) {
                    return
                }

                val targetPeerId = if (android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMac)) fromMac else senderDevId
                val p = getOrCreatePeer(peerId = targetPeerId, name = senderName, devId = senderDevId)
                val idx = peers.indexOfFirst { it.devId.equals(senderDevId, true) || it.id == targetPeerId }
                val isIp = !android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMac) && fromMac.contains(".")
                if (idx >= 0) {
                    peers[idx] = peers[idx].copy(
                        id = targetPeerId,
                        devId = senderDevId,
                        name = senderName,
                        caps = setOf(Cap.Text, Cap.Voice, Cap.Video, Cap.Relay),
                        ipAddress = if (isIp) fromMac else peers[idx].ipAddress
                    )
                }

                val currentOverlay = overlay
                val isAlreadyShowing = currentOverlay?.id == "incomingReq" &&
                    (currentOverlay["id"] == targetPeerId || currentOverlay["id"] == senderDevId || currentOverlay["id"] == p.id)
                if (!isAlreadyShowing) {
                    open("incomingReq", mapOf("id" to targetPeerId))
                    notify("Incoming connection request from $senderName", Tone.Cyan)
                    log("Incoming connection request from $senderName ($senderDevId)", Tone.Cyan)

                    // Trigger vibration, sound alert & system notification (shows on lockscreen / status bar even when app is closed)
                    appContext?.let { ctx ->
                        AlarmHelper.triggerAlert(ctx)
                        NotificationHelper.showIncomingRequestNotification(ctx, targetPeerId, senderName, senderDevId)
                    }
                }
            }
            "CMD:ACCEPT_CONNECT" -> {
                val senderDevId = tokens.getOrNull(1) ?: fromSender
                val senderName = tokens.getOrNull(2)
                val targetDevId = tokens.getOrNull(3)

                // 1. DO NOT process our own accept!
                if (senderDevId.equals(profile.devId, ignoreCase = true)) {
                    return
                }

                // 2. Direct BLE connections are 1-to-1 point-to-point connections!
                val isDirectBle = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMac)
                if (!isDirectBle && !matchesTarget(targetDevId)) {
                    return
                }

                val p = peers.firstOrNull { it.devId.equals(senderDevId, ignoreCase = true) || it.id == senderDevId || it.id == fromMac }
                val peerId = p?.id ?: if (android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMac)) fromMac else senderDevId
                val isIp = !android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMac) && fromMac.contains(".")
                if (isIp && p != null) {
                    val pIdx = peers.indexOf(p)
                    if (pIdx >= 0) peers[pIdx] = peers[pIdx].copy(ipAddress = fromMac)
                }

                outgoingReqStatus[peerId] = "accepted"
                outgoingReqStatus[senderDevId] = "accepted"
                p?.let {
                    outgoingReqStatus[it.id] = "accepted"
                    outgoingReqStatus[it.devId] = "accepted"
                    val pIdx = peers.indexOf(it)
                    if (pIdx >= 0) peers[pIdx] = peers[pIdx].copy(connected = true, verified = true)
                }
                updatePeer(peerId) { it.copy(connected = true, verified = true) }
                notify("Connection request accepted by ${senderName ?: p?.name ?: senderDevId}", Tone.Green)
                log("Connected to ${senderName ?: p?.name ?: senderDevId}", Tone.Green)
                replace("pairing", mapOf("id" to peerId))

                // Trigger vibration, sound alert & system notification
                appContext?.let { ctx ->
                    AlarmHelper.triggerAlert(ctx)
                    NotificationHelper.showRequestAcceptedNotification(ctx, peerId, senderName ?: p?.name ?: "Peer")
                }
                persist()
            }
            "CMD:REJECT_CONNECT" -> {
                val senderDevId = tokens.getOrNull(1) ?: fromSender
                val p = peers.firstOrNull { it.devId.equals(senderDevId, ignoreCase = true) || it.id == senderDevId || it.id == fromMac }
                val peerId = p?.id ?: senderDevId
                outgoingReqStatus[peerId] = "rejected"
                outgoingReqStatus[senderDevId] = "rejected"
                p?.let {
                    outgoingReqStatus[it.id] = "rejected"
                    outgoingReqStatus[it.devId] = "rejected"
                }
                notify("Connection request declined by ${p?.name ?: senderDevId}", Tone.Amber)
            }
            "CMD:CALL_INVITE" -> {
                val kind = tokens.getOrNull(1) ?: "voice"
                val senderDevId = tokens.getOrNull(2) ?: fromSender
                val hostIp = tokens.getOrNull(3)
                val targetDevId = tokens.getOrNull(4)

                // 1. DO NOT process our own call invite
                if (senderDevId.equals(profile.devId, ignoreCase = true)) {
                    return
                }

                // 2. Direct BLE connections are 1-to-1. For LAN broadcast, check targetDevId:
                val isDirectBle = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMac)
                if (!isDirectBle && !matchesTarget(targetDevId)) {
                    return
                }

                val targetPeerId = if (android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMac)) fromMac else senderDevId
                val p = peers.firstOrNull { it.devId.equals(senderDevId, ignoreCase = true) || it.id == targetPeerId || it.id == fromMac }
                    ?: getOrCreatePeer(peerId = targetPeerId, name = "Peer-${senderDevId.takeLast(4)}", devId = senderDevId)
                if (!hostIp.isNullOrBlank()) {
                    wifiHostIp = hostIp
                    val pIdx = peers.indexOf(p)
                    if (pIdx >= 0) peers[pIdx] = peers[pIdx].copy(ipAddress = hostIp, connected = true)
                } else if (!android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMac) && fromMac.contains(".")) {
                    wifiHostIp = fromMac
                    val pIdx = peers.indexOf(p)
                    if (pIdx >= 0) peers[pIdx] = peers[pIdx].copy(ipAddress = fromMac, connected = true)
                }
                if (!wifiHostIp.isNullOrBlank()) {
                    audioEngine?.updatePeerAddress(wifiHostIp)
                    videoEngine?.updatePeerAddress(wifiHostIp)
                }
                val routeName = if (kind == "video") "videoIn" else "callIn"
                go(routeName, mapOf("id" to p.id, "kind" to kind, "host" to (wifiHostIp ?: "")))
                notify("Incoming ${if (kind == "video") "video" else "voice"} call from ${p.name}", Tone.Green)
                log("Incoming $kind call from ${p.name}", Tone.Green)

                appContext?.let { ctx ->
                    AlarmHelper.triggerAlert(ctx)
                    NotificationHelper.showCallInviteNotification(ctx, p.id, p.name, kind == "video")
                }
            }
            "CMD:CALL_ACCEPT" -> {
                val senderDevId = tokens.getOrNull(1) ?: fromSender
                val hostIp = tokens.getOrNull(2)
                val targetDevId = tokens.getOrNull(3)
                if (senderDevId.equals(profile.devId, ignoreCase = true)) return

                val isDirectBle = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMac)
                if (!isDirectBle && !matchesTarget(targetDevId)) {
                    return
                }

                if (!hostIp.isNullOrBlank()) {
                    wifiHostIp = hostIp
                } else if (!android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMac) && fromMac.contains(".")) {
                    wifiHostIp = fromMac
                }
                if (!wifiHostIp.isNullOrBlank()) {
                    audioEngine?.updatePeerAddress(wifiHostIp)
                    videoEngine?.updatePeerAddress(wifiHostIp)
                }
                val p = peers.firstOrNull { it.devId.equals(senderDevId, ignoreCase = true) || it.id == senderDevId || it.id == fromMac }
                val peerId = p?.id ?: senderDevId
                outgoingCallStatus[peerId] = "accepted"
                outgoingCallStatus[senderDevId] = "accepted"
                if (p != null) {
                    outgoingCallStatus[p.id] = "accepted"
                    val pIdx = peers.indexOf(p)
                    if (pIdx >= 0 && !wifiHostIp.isNullOrBlank()) {
                        peers[pIdx] = peers[pIdx].copy(ipAddress = wifiHostIp, connected = true)
                    }
                }
            }
            "CMD:CALL_REJECT" -> {
                val senderDevId = tokens.getOrNull(1) ?: fromSender
                val p = peers.firstOrNull { it.devId.equals(senderDevId, ignoreCase = true) || it.id == senderDevId || it.id == fromMac }
                val peerId = p?.id ?: senderDevId
                outgoingCallStatus[peerId] = "rejected"
                notify("Call was declined", Tone.Red)
            }
            "CMD:CALL_END" -> {
                val senderDevId = tokens.getOrNull(1) ?: fromSender
                val p = peers.firstOrNull { it.devId.equals(senderDevId, ignoreCase = true) || it.id == senderDevId || it.id == fromMac }
                audioEngine?.stopCall()
                videoEngine?.stop()
                if (route.id in setOf("callActive", "videoActive", "callOut", "videoOut", "callIn", "videoIn")) {
                    notify("Call ended by ${p?.name ?: "peer"}", Tone.Amber)
                    back()
                }
            }
            "CMD:HOTSPOT_INVITE" -> {
                val ssid = tokens.getOrNull(1) ?: return
                val password = tokens.getOrNull(2) ?: return
                val hostIp = tokens.getOrNull(3) ?: "192.168.43.1"
                val senderDevId = tokens.getOrNull(4) ?: fromSender
                val targetDevId = tokens.getOrNull(5)

                if (senderDevId.equals(profile.devId, ignoreCase = true)) return
                val isDirectBle = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMac)
                if (!isDirectBle && !targetDevId.isNullOrBlank() && !targetDevId.equals("ALL", true)) {
                    if (!targetDevId.equals(profile.devId, true) && !targetDevId.equals(profile.name, true)) return
                }

                notify("📡 Auto-connecting to Hotspot $ssid...", Tone.Cyan)
                log("Received Auto Hotspot invite ($ssid)", Tone.Cyan)

                autoHotspotManager?.connectToHotspot(ssid, password) { connected, gatewayIp ->
                    if (connected) {
                        val finalIp = gatewayIp ?: hostIp
                        wifiHostIp = finalIp
                        val pIdx = peers.indexOfFirst { it.devId.equals(senderDevId, true) || it.id == fromMac }
                        if (pIdx >= 0) {
                            peers[pIdx] = peers[pIdx].copy(
                                ipAddress = finalIp,
                                connected = true,
                                dist = 1
                            )
                        }
                        notify("📡 Auto-connected to peer hotspot!", Tone.Green)
                        log("High-speed Wi-Fi Link connected to $senderDevId ($finalIp)", Tone.Green)
                        val ackCmd = "CMD:HOTSPOT_CONNECTED|${profile.devId}"
                        val ackLan = "${profile.devId}|$ackCmd"
                        lanSignalingTransport?.sendToIp(finalIp, ackLan)
                        lanSignalingTransport?.broadcast(ackLan)
                    } else {
                        notify("Failed to auto-connect to hotspot", Tone.Amber)
                    }
                }
            }
            "CMD:HOTSPOT_CONNECTED" -> {
                val senderDevId = tokens.getOrNull(1) ?: fromSender
                val pIdx = peers.indexOfFirst { it.devId.equals(senderDevId, true) || it.id == fromMac }
                if (pIdx >= 0) {
                    val remoteIp = if (!android.bluetooth.BluetoothAdapter.checkBluetoothAddress(fromMac) && fromMac.contains(".")) fromMac else peers[pIdx].ipAddress
                    peers[pIdx] = peers[pIdx].copy(connected = true, ipAddress = remoteIp, dist = 1)
                }
                notify("📡 Peer connected to your hotspot!", Tone.Green)
                log("Peer $senderDevId connected to your hotspot", Tone.Green)
            }
        }
    }

    fun retryHardwareTransports() {
        bleTransport?.ensureGattServer()
        if (settings.visible) {
            if (bt && perms["nearby"] == Perm.Granted) {
                bleTransport?.startAdvertising(profile.devId, AdvertiseProfile.Foreground)
            }
            lanSignalingTransport?.startBeaconBroadcasting(profile.devId, profile.name.ifEmpty { "Ur Guard" })
        }
    }

    fun sendConnectionRequest(peerId: String) {
        val p = peer(peerId) ?: return
        if (p.devId.equals(profile.devId, ignoreCase = true) || p.id == profile.devId) {
            notify("Cannot send request to yourself", Tone.Amber)
            return
        }
        outgoingReqStatus[peerId] = "waiting"
        outgoingReqStatus[p.devId] = "waiting"
        outgoingReqStatus[p.id] = "waiting"

        val isRealMac = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(p.id)
        val payload = "CMD:REQ_CONNECT|${profile.devId}|${profile.name.ifEmpty { "Ur Guard" }}|${p.devId}"
        if (isRealMac && bleTransport != null) {
            bleTransport?.sendMessage(p.id, profile.devId, payload)
        }
        val lanMsg = "GVX_CMD|${profile.devId}|${p.devId}|$payload"
        p.ipAddress?.let { ip ->
            lanSignalingTransport?.sendToIp(ip, lanMsg)
        }
        lanSignalingTransport?.broadcast(lanMsg)
        // Multi-pulse UDP broadcast on IO dispatcher to guarantee delivery over Wi-Fi/Hotspot
        viewModelScope.launch(Dispatchers.IO) {
            delay(250)
            lanSignalingTransport?.broadcast(lanMsg)
            delay(350)
            lanSignalingTransport?.broadcast(lanMsg)
        }
        if (wifiConnected && wifiHostIp != null) {
            wifiTransport?.sendData(wifiHostIp!!, "GVX|${profile.devId}|$payload") {}
        }
        log("Sent connection request to ${p.name}", Tone.Cyan)
        notify("Connection request sent to ${p.name}", Tone.Cyan)
        if (settings.simAccept) {
            viewModelScope.launch {
                delay(2000)
                if (outgoingReqStatus[peerId] == "waiting") {
                    outgoingReqStatus[peerId] = "accepted"
                    outgoingReqStatus[p.devId] = "accepted"
                    outgoingReqStatus[p.id] = "accepted"
                    updatePeer(peerId) { it.copy(connected = true, verified = true) }
                    notify("Request accepted by ${p.name}", Tone.Green)
                    persist()
                }
            }
        }
    }

    fun acceptConnectionRequest(peerId: String) {
        val p = peer(peerId) ?: return
        val isRealMac = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(p.id)
        val payload = "CMD:ACCEPT_CONNECT|${profile.devId}|${profile.name.ifEmpty { "Ur Guard" }}|${p.devId}"
        if (isRealMac && bleTransport != null) {
            bleTransport?.sendMessage(p.id, profile.devId, payload)
        }
        val lanMsg = "GVX_CMD|${profile.devId}|${p.devId}|$payload"
        p.ipAddress?.let { ip ->
            lanSignalingTransport?.sendToIp(ip, lanMsg)
        }
        lanSignalingTransport?.broadcast(lanMsg)
        viewModelScope.launch(Dispatchers.IO) {
            delay(250)
            lanSignalingTransport?.broadcast(lanMsg)
            delay(350)
            lanSignalingTransport?.broadcast(lanMsg)
        }
        if (wifiConnected && wifiHostIp != null) {
            wifiTransport?.sendData(wifiHostIp!!, "GVX|${profile.devId}|$payload") {}
        }
        updatePeer(peerId) { it.copy(connected = true, verified = true) }
        updatePeer(p.id) { it.copy(connected = true, verified = true) }
        updatePeer(p.devId) { it.copy(connected = true, verified = true) }
        appContext?.let { ctx ->
            NotificationHelper.cancelNotification(ctx, NotificationHelper.ID_REQ_BASE + (peerId.hashCode() and 0x7FFFFFFF) % 1000)
        }
        close()
        persist()
        log("Accepted connection request from ${p.name}", Tone.Green)
        notify("Accepted connection request from ${p.name}", Tone.Green)
    }

    fun rejectConnectionRequest(peerId: String) {
        val p = peer(peerId) ?: return
        val isRealMac = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(p.id)
        val payload = "CMD:REJECT_CONNECT|${profile.devId}|${p.devId}"
        if (isRealMac && bleTransport != null) {
            bleTransport?.sendMessage(p.id, profile.devId, payload)
        }
        val lanMsg = "GVX_CMD|${profile.devId}|${p.devId}|$payload"
        p.ipAddress?.let { ip ->
            lanSignalingTransport?.sendToIp(ip, lanMsg)
        }
        lanSignalingTransport?.broadcast(lanMsg)
        appContext?.let { ctx ->
            NotificationHelper.cancelNotification(ctx, NotificationHelper.ID_REQ_BASE + (peerId.hashCode() and 0x7FFFFFFF) % 1000)
        }
        close()
        notify("Connection request declined", Tone.Amber)
    }

    fun sendCallInvite(peerId: String, video: Boolean) {
        val p = peer(peerId) ?: return
        outgoingCallStatus[peerId] = "ringing"
        val isRealMac = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(p.id)
        val kind = if (video) "video" else "voice"
        val localIp = getLocalIpAddress()
        val targetHost = localIp ?: wifiHostIp ?: ""
        val targetDevId = p.devId.ifEmpty { peerId }
        val payload = "CMD:CALL_INVITE|$kind|${profile.devId}|$targetHost|$targetDevId"
        if (isRealMac && bleTransport != null) {
            bleTransport?.sendMessage(p.id, profile.devId, payload)
        }
        val lanMsg = "GVX_CMD|${profile.devId}|$targetDevId|$payload"
        p.ipAddress?.let { ip ->
            lanSignalingTransport?.sendToIp(ip, lanMsg)
        }
        lanSignalingTransport?.broadcast(lanMsg)
        if (wifiConnected && !wifiHostIp.isNullOrBlank()) {
            wifiTransport?.sendData(wifiHostIp!!, payload) {}
        }
        if (settings.simAccept) {
            viewModelScope.launch {
                delay(2500)
                if (outgoingCallStatus[peerId] == "ringing") {
                    outgoingCallStatus[peerId] = "accepted"
                }
            }
        }
    }

    fun acceptCall(peerId: String, video: Boolean) {
        val p = peer(peerId) ?: return
        val isRealMac = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(p.id)
        val localIp = getLocalIpAddress()
        val targetHost = localIp ?: wifiHostIp ?: ""
        val targetDevId = p.devId.ifEmpty { peerId }
        val payload = "CMD:CALL_ACCEPT|${profile.devId}|$targetHost|$targetDevId"
        if (isRealMac && bleTransport != null) {
            bleTransport?.sendMessage(p.id, profile.devId, payload)
        }
        val lanMsg = "GVX_CMD|${profile.devId}|$targetDevId|$payload"
        p.ipAddress?.let { ip ->
            lanSignalingTransport?.sendToIp(ip, lanMsg)
        }
        lanSignalingTransport?.broadcast(lanMsg)
        if (wifiConnected && !wifiHostIp.isNullOrBlank()) {
            wifiTransport?.sendData(wifiHostIp!!, payload) {}
        }
        replace(if (video) "videoActive" else "callActive", mapOf("id" to p.id, "dir" to "in"))
    }

    fun rejectCall(peerId: String) {
        val p = peer(peerId) ?: return
        val isRealMac = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(p.id)
        val targetDevId = p.devId.ifEmpty { peerId }
        val payload = "CMD:CALL_REJECT|${profile.devId}|$targetDevId"
        if (isRealMac && bleTransport != null) {
            bleTransport?.sendMessage(p.id, profile.devId, payload)
        }
        val lanMsg = "GVX_CMD|${profile.devId}|$targetDevId|$payload"
        p.ipAddress?.let { ip ->
            lanSignalingTransport?.sendToIp(ip, lanMsg)
        }
        lanSignalingTransport?.broadcast(lanMsg)
        if (wifiConnected && !wifiHostIp.isNullOrBlank()) {
            wifiTransport?.sendData(wifiHostIp!!, payload) {}
        }
        back()
    }

    fun endCall(peerId: String) {
        audioEngine?.stopCall()
        videoEngine?.stop()
        val p = peer(peerId)
        if (p != null) {
            val isRealMac = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(p.id)
            val targetDevId = p.devId.ifEmpty { peerId }
            val payload = "CMD:CALL_END|${profile.devId}|$targetDevId"
            if (isRealMac && bleTransport != null) {
                bleTransport?.sendMessage(p.id, profile.devId, payload)
            }
            val lanMsg = "GVX_CMD|${profile.devId}|$targetDevId|$payload"
            p.ipAddress?.let { ip ->
                lanSignalingTransport?.sendToIp(ip, lanMsg)
            }
            lanSignalingTransport?.broadcast(lanMsg)
            if (wifiConnected && !wifiHostIp.isNullOrBlank()) {
                wifiTransport?.sendData(wifiHostIp!!, payload) {}
            }
        }
    }

    fun startAutoHotspot(peerId: String) {
        val p = peer(peerId) ?: return
        notify("Starting One-Tap Auto Hotspot...", Tone.Cyan)
        autoHotspotManager?.startLocalHotspot(
            onStarted = { ssid, password, hostIp ->
                wifiHostIp = hostIp
                val isRealMac = android.bluetooth.BluetoothAdapter.checkBluetoothAddress(p.id)
                val cmd = "CMD:HOTSPOT_INVITE|$ssid|$password|$hostIp|${profile.devId}|${p.devId}"
                if (isRealMac && bleTransport != null) {
                    bleTransport?.sendMessage(p.id, profile.devId, cmd)
                }
                val lanMsg = "GVX_CMD|${profile.devId}|${p.devId}|$cmd"
                p.ipAddress?.let { ip -> lanSignalingTransport?.sendToIp(ip, lanMsg) }
                lanSignalingTransport?.broadcast(lanMsg)
                notify("📡 Auto Hotspot Active: $ssid", Tone.Green)
                log("Auto Hotspot active ($ssid)", Tone.Green)
            },
            onFailed = { err ->
                notify("Failed to start hotspot: $err", Tone.Red)
                log("Hotspot error: $err", Tone.Red)
            }
        )
    }

    fun stopAutoHotspot() {
        autoHotspotManager?.stopLocalHotspot()
        notify("Hotspot deactivated", Tone.Mute)
        log("Auto Hotspot stopped", Tone.Mute)
    }

    fun sendP2pFile(peerId: String, uri: Uri) {
        val p = peer(peerId) ?: return
        val targetIp = p.ipAddress ?: wifiHostIp
        if (targetIp.isNullOrBlank()) {
            notify("Peer Wi-Fi IP unknown. Connect via One-Tap Hotspot first.", Tone.Amber)
            return
        }
        val fileName = fileTransferManager?.queryFileName(uri) ?: "file_${System.currentTimeMillis()}"
        val sendMsgId = uid()
        val msg = Msg(sendMsgId, "me", "📁 Sending AirDrop: $fileName", now(), MsgStatus.Sending)
        msgs[peerId] = msgs[peerId].orEmpty() + msg
        notify("Sending $fileName...", Tone.Cyan)

        fileTransferManager?.sendFile(
            targetIp = targetIp,
            fileUri = uri,
            senderDevId = profile.devId
        ) { success ->
            viewModelScope.launch {
                if (success) {
                    setMsgStatus(msgs, peerId, sendMsgId, MsgStatus.Delivered)
                    notify("📁 $fileName sent successfully!", Tone.Green)
                    log("AirDrop sent: $fileName", Tone.Green)
                } else {
                    setMsgStatus(msgs, peerId, sendMsgId, MsgStatus.Failed)
                    notify("📁 Failed to send $fileName", Tone.Red)
                    log("AirDrop failed: $fileName", Tone.Red)
                }
                persist()
            }
        }
    }

    fun getPairwiseKeyForPeer(peerId: String): javax.crypto.SecretKey? {
        val cm = cryptoManager ?: return null
        return sessionKeys.getOrPut(peerId) {
            val p = peer(peerId)
            val peerDevId = p?.devId ?: peerId
            val myDevId = profile.devId.ifEmpty { "GVX-LOCAL-DEVICE" }
            cm.derivePairwiseKey(myDevId, peerDevId)
        }
    }

    fun encryptPayload(peerId: String, text: String): String {
        val cm = cryptoManager ?: return text
        return try {
            val key = getPairwiseKeyForPeer(peerId) ?: return text
            cm.encrypt(text, key)
        } catch (_: Exception) { text }
    }

    fun decryptPayload(peerId: String, ciphertext: String): String {
        val cm = cryptoManager ?: return ciphertext
        return try {
            val key = getPairwiseKeyForPeer(peerId) ?: return ciphertext
            cm.decrypt(ciphertext, key)
        } catch (_: Exception) { ciphertext }
    }

    fun persist() {
        localRepo?.save(this)
    }

    fun startDiscovery() = startDiscoveryPhase2()
    fun stopDiscovery() = stopDiscoveryPhase2()

    fun startDiscoveryPhase2() {
        cleanPeers()
        discovering = true
        bleTransport?.startScanning(ScanProfile.Foreground)
        if (settings.visible) {
            bleTransport?.startAdvertising(profile.devId, AdvertiseProfile.Foreground)
        }
        lanSignalingTransport?.startBeaconBroadcasting(profile.devId, profile.name.ifEmpty { "Ur Guard" })
        wifiTransport?.startDiscovery()
        log("Started hardware discovery (Balanced Duty Cycle)", Tone.Cyan)
    }

    fun stopDiscoveryPhase2() {
        discovering = false
        bleTransport?.stopScanning()
        bleTransport?.stopAdvertising()
        lanSignalingTransport?.stopBeaconBroadcasting()
        wifiTransport?.stopDiscovery()
        log("Stopped hardware discovery", Tone.Mute)
    }

    fun triggerSosPhase2(type: String, message: String) {
        bleTransport?.broadcastSos(type, message)
        meshRelayManager?.let { mr ->
            val packet = mr.wrapForRelay("ALL", "SOS|$type|$message", maxHops = 6)
            lanSignalingTransport?.broadcast(packet)
            bleTransport?.broadcastSos("RELAY", packet)
        }
        appContext?.let { ctx ->
            AlarmHelper.triggerSosAlarm(ctx, settings.sosSound, settings.haptics)
        }
        log("Emergency SOS broadcast transmitted", Tone.Red)
        persist()
    }

    fun startSafeWalkPhase2() {
        appContext?.let { GuardService.start(it) }
        bleTransport?.startScanning(ScanProfile.Background)
        if (settings.visible) {
            bleTransport?.startAdvertising(profile.devId, AdvertiseProfile.Background)
        }
        log("Safe Walk active (Low Power Mesh Duty Cycle enabled)", Tone.Green)
    }

    fun stopSafeWalkPhase2() {
        appContext?.let { GuardService.stop(it) }
        log("Safe Walk ended", Tone.Mute)
    }

    override fun onCleared() {
        super.onCleared()
        hardwareReceiver?.let {
            try { appContext?.unregisterReceiver(it) } catch (_: Exception) { }
        }
        wifiTransport?.unregister()
        bleTransport?.unregister()
        lanSignalingTransport?.unregister()
        audioEngine?.stopCall()
        videoEngine?.stop()
        autoHotspotManager?.stopLocalHotspot()
        fileTransferManager?.stopServer()
        AlarmHelper.stopSound()
    }
}
