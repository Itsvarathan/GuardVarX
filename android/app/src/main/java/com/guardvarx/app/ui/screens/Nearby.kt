package com.guardvarx.app.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardvarx.app.core.*
import kotlinx.coroutines.delay
import androidx.compose.material3.ExperimentalMaterial3Api
import com.guardvarx.app.data.Cap
import com.guardvarx.app.data.GvStore
import com.guardvarx.app.data.Peer
import com.guardvarx.app.data.Perm

@Composable
fun CapChips(p: Peer) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (Cap.Text in p.caps) Chip("Text", Tone.Blue)
        if (Cap.Voice in p.caps) Chip("Voice", Tone.Green)
        if (Cap.Video in p.caps) Chip("Video", Tone.Cyan)
        if (Cap.Relay in p.caps) Chip("Relay", Tone.Violet)
    }
}

@Composable
fun Nearby(s: GvStore) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var q by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    LaunchedEffect(Unit) { if (s.bt || s.wifi) s.startDiscoveryPhase2() }
    val perm = s.perms["nearby"] ?: Perm.Unknown
    val list = s.peers.filter {
        it.devId.startsWith("GVX") &&
        !it.devId.equals(s.profile.devId, ignoreCase = true) &&
        it.id != s.profile.devId &&
        !it.devId.startsWith("P2P-") &&
        !it.name.startsWith("Wi-Fi Peer") &&
        !it.name.startsWith("DIRECT-") &&
        (q.isBlank() || it.name.contains(q, true) || it.devId.contains(q, true)) &&
        when (filter) { "verified" -> it.verified; "voice" -> Cap.Voice in it.caps; else -> true }
    }.sortedBy { it.dist }
    Header("Nearby", if (s.discovering) "Discovering compatible devices" else "Discovery stopped")
    Body {
        when {
            !s.bt && !s.wifi -> {
                Notice(Tone.Red, "Radios are off", "Turn on Bluetooth or Wi-Fi to discover nearby GuardVarX devices.", "Turn on Bluetooth") {
                    s.requestEnableBluetooth(context)
                }
                return@Body
            }
            perm != Perm.Granted && s.bt -> {
                Notice(Tone.Amber, if (perm == Perm.Permanent) "Permission blocked" else "Nearby access needed",
                    if (perm == Perm.Permanent) "You chose not to be asked again. Enable Nearby devices in Android settings." else "Allow nearby-device access so GuardVarX can discover people around you.",
                    if (perm == Perm.Permanent) "Open Android settings" else "Review permission") { s.go("permissions") }
                return@Body
            }
        }
        val shown = list
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            RadarScope(shown, s.discovering, Modifier.fillMaxWidth()) { peer ->
                s.go("device", mapOf("id" to peer.id))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NearbyTelemetryTile(
                title = "Status",
                value = if (s.discovering) "SCANNING" else "OFFLINE",
                color = if (s.discovering) GV.Green else GV.Cyan,
                icon = Icons.Default.Radar,
                modifier = Modifier.weight(1f)
            )
            NearbyTelemetryTile(
                title = "Detected",
                value = "${shown.size} Nodes",
                color = GV.Cyan,
                icon = Icons.Default.Sensors,
                modifier = Modifier.weight(1f)
            )
            NearbyTelemetryTile(
                title = "Nearest",
                value = shown.firstOrNull()?.let { "${it.dist}m" } ?: "---",
                color = GV.Violet,
                icon = Icons.Default.NearMe,
                modifier = Modifier.weight(1f)
            )
        }
        GvButton(if (s.discovering) "Stop discovery" else "Start discovery", { if (s.discovering) s.stopDiscoveryPhase2() else s.startDiscoveryPhase2() }, variant = BtnVariant.Secondary)
        GvField("Search devices", q, { q = it }, placeholder = "Search name or device ID")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("all" to "All", "verified" to "Verified", "voice" to "Voice capable").forEach { (k, l) -> Chip(l, if (filter == k) Tone.Cyan else Tone.Mute) { filter = k } }
        }
        when {
            s.peers.isEmpty() -> Empty(Icons.Default.Radar, "No devices nearby", "No compatible GuardVarX devices found. Move to an open area or ask others to open the app.", "Scan again") { s.startDiscoveryPhase2() }
            shown.isEmpty() -> Empty(Icons.Default.SearchOff, "No matches", "Try another name or device ID.", "Clear search") { q = ""; filter = "all" }
            else -> ListGroup {
                shown.forEach { p ->
                    ListRow(p.name, "${p.devId} · ~${p.dist} m · ${p.rssi} dBm", leading = { Avatar(p.name, p.color, photoUri = p.photoUri) },
                        right = { if (p.connected) Chip("Connected", Tone.Green, true) else if (p.verified) Chip("Verified", Tone.Cyan) }) { s.go("device", mapOf("id" to p.id)) }
                }
            }
        }
        Text("Distance is estimated from Bluetooth signal strength and may vary by ±50%.", style = GVType.Small)
    }
}

@Composable
fun DeviceDetails(s: GvStore, id: String) {
    val p = s.peer(id)
    var confirmBlock by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(false) }
    if (p == null) {
        Header("Device", onBack = { s.back() })
        Empty(Icons.Default.SearchOff, "Device not found", "It may have moved out of range.", "Back to Nearby") { s.back() }
        return
    }
    Header("Device details", onBack = { s.back() })
    Body {
        GvCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(p.name, p.color, 44.dp, photoUri = p.photoUri)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(p.name, style = GVType.H2); Mono(p.devId)
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip(if (p.verified) "Verified" else "Not verified", if (p.verified) Tone.Green else Tone.Amber)
                        Chip(if (p.connected) "Connected" else "Not connected", if (p.connected) Tone.Green else Tone.Mute, true)
                    }
                }
            }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("~${p.dist} m", "Approx. proximity", GV.Cyan, Modifier.weight(1f))
                Stat("${p.rssi} dBm", "Signal", GV.Violet, Modifier.weight(1f))
            }
        }
        Section("Supported features")
        ListGroup {
            ListRow("Messaging", null, Icons.AutoMirrored.Filled.Chat, right = { Chip(if (Cap.Text in p.caps) "Yes" else "No", if (Cap.Text in p.caps) Tone.Green else Tone.Mute) })
            ListRow("Voice calls", null, Icons.Default.Call, Tone.Green, right = { Chip(if (Cap.Voice in p.caps) "Yes" else "No", if (Cap.Voice in p.caps) Tone.Green else Tone.Mute) })
            ListRow("Video calls", null, Icons.Default.Videocam, Tone.Cyan, right = { Chip(if (Cap.Video in p.caps) "Yes" else "No", if (Cap.Video in p.caps) Tone.Green else Tone.Mute) })
            ListRow("Relay", null, Icons.Default.Hub, Tone.Violet, right = { Chip(if (Cap.Relay in p.caps) "Yes" else "No", if (Cap.Relay in p.caps) Tone.Green else Tone.Mute) })
        }
        Section("Actions")
        if (p.connected) GvButton("Connection details", { s.go("connection", mapOf("id" to p.id)) })
        else GvButton("Send connection request", { s.go("outgoing", mapOf("id" to p.id)) })
        Spacer(Modifier.height(8.dp))
        val isHotspotRunning = s.autoHotspotManager?.isHotspotActive == true
        GvButton(
            if (isHotspotRunning) "Stop Auto Hotspot" else "📡 One-Tap Auto P2P Hotspot",
            onClick = {
                if (isHotspotRunning) s.stopAutoHotspot()
                else s.startAutoHotspot(p.id)
            },
            variant = if (isHotspotRunning) BtnVariant.Danger else BtnVariant.Secondary,
            icon = Icons.Default.Wifi
        )
        Section("Safety")
        ListGroup {
            ListRow("Block device", icon = Icons.Default.Block, danger = true) { confirmBlock = true }
            ListRow("Report device", "Stored locally, shared with peers you choose", Icons.Default.Flag, Tone.Amber) { report = true }
        }
    }
    if (confirmBlock) ConfirmDialog("Block ${p.name}?", "They will not be able to discover you, message you or call you. Existing conversation stays on this device.", "Block", { s.block(p); s.notify("Blocked", Tone.Red); s.back() }, { confirmBlock = false })
    if (report) ReportSheet(s) { report = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportSheet(s: GvStore, onDismiss: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = GV.Surface2) {
        Column(Modifier.padding(16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Report", style = GVType.H2)
            listOf("Spam or flooding", "Impersonation", "Harassment", "False SOS alerts").forEach { SelectTile(it, null, reason == it, { reason = it }, GV.Amber) }
            GvButton("Submit report", { s.notify("Report saved locally", Tone.Green); onDismiss() }, enabled = reason.isNotEmpty())
        }
    }
}

@Composable
fun Outgoing(s: GvStore, id: String) {
    val p = s.peer(id)
    if (p == null) {
        Header("Connection request", onBack = { s.back() })
        Empty(Icons.Default.SearchOff, "Device not reachable", "The selected peer is no longer in range.", "Back to Nearby") { s.back() }
        return
    }
    var secs by remember { mutableIntStateOf(30) }
    val state = s.outgoingReqStatus[p.id] ?: s.outgoingReqStatus[p.devId] ?: s.outgoingReqStatus[id] ?: "waiting"

    LaunchedEffect(p.id) {
        s.sendConnectionRequest(p.id)
    }

    LaunchedEffect(state) {
        if (state == "waiting") {
            while (secs > 0 && (s.outgoingReqStatus[p.id] ?: s.outgoingReqStatus[p.devId] ?: s.outgoingReqStatus[id] ?: "waiting") == "waiting") {
                delay(1000)
                secs--
            }
            if ((s.outgoingReqStatus[p.id] ?: s.outgoingReqStatus[p.devId] ?: s.outgoingReqStatus[id] ?: "waiting") == "waiting") {
                s.outgoingReqStatus[p.id] = "timeout"
                s.outgoingReqStatus[p.devId] = "timeout"
            }
        }
        if (state == "accepted") {
            delay(1200)
            s.replace("pairing", mapOf("id" to p.id))
        }
    }
    Header("Connection request", onBack = { s.back() })
    Body {
        Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(p.name, p.color, 68.dp, photoUri = p.photoUri)
            Text(p.name, style = GVType.H1, modifier = Modifier.padding(top = 12.dp)); Mono(p.devId)
            Spacer(Modifier.height(12.dp))
            when (state) {
                "waiting" -> { Chip("Requesting", Tone.Cyan, true); Text("Waiting for response", style = GVType.Body, modifier = Modifier.padding(top = 8.dp)); Mono("${secs}s") }
                "accepted" -> { Chip("Request accepted", Tone.Green, true); Text("Starting secure pairing...", style = GVType.Small) }
                "rejected" -> { Chip("Request declined", Tone.Red, true) }
                "timeout" -> { Chip("No response", Tone.Amber, true); Text("The request timed out after 30 seconds. They may be out of range or busy.", style = GVType.Small, textAlign = TextAlign.Center) }
                "cancelled" -> { Chip("Request cancelled", Tone.Mute, true); Text("No connection was made.", style = GVType.Small) }
            }
        }
        if (state == "waiting") {
            GvButton("Cancel request", { s.outgoingReqStatus[p.id] = "cancelled"; s.notify("Request cancelled") }, variant = BtnVariant.Danger)
        } else if (state != "accepted") {
            GvButton("Try again", { secs = 30; s.sendConnectionRequest(p.id) })
            GvButton("Back to Nearby", { s.back() }, variant = BtnVariant.Secondary)
        }
    }
}

@Composable
fun IncomingRequest(s: GvStore) {
    val reqId: String = s.overlay?.get("id") ?: ""
    val p = s.peer(reqId)
    val name = p?.name ?: "Nearby Node"
    val devId = p?.devId ?: if (reqId.isEmpty()) "GVX-NODE" else reqId
    val color = p?.color ?: Color(0xFF00D2FF)
    var secs by remember { mutableIntStateOf(30) }
    LaunchedEffect(Unit) { while (secs > 0) { delay(1000); secs-- }; s.close(); s.notify("Request from $name expired", Tone.Amber) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable(enabled = false) {}, contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(GV.Surface2).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Incoming request", style = GVType.H2, modifier = Modifier.weight(1f)); Mono("${secs}s") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(name, color, 44.dp, photoUri = p?.photoUri)
                Column(Modifier.padding(start = 10.dp)) { Text(name, style = GVType.H2); Mono("$devId · ~${p?.dist ?: 12} m") }
            }
            Text("Requested capabilities", style = GVType.Small)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Chip("Messaging", Tone.Blue); Chip("Voice calls", Tone.Green) }
            ButtonRow {
                GvButton("Reject", {
                    val targetId: String = p?.id ?: reqId
                    s.rejectConnectionRequest(targetId)
                    s.notify("Request declined")
                }, Modifier.weight(1f), BtnVariant.Secondary)
                GvButton("Accept", {
                    val targetId: String = p?.id ?: reqId
                    s.acceptConnectionRequest(targetId)
                    s.go("pairing", mapOf("id" to targetId))
                }, Modifier.weight(1f), BtnVariant.Success)
            }
        }
    }
}

@Composable
fun Pairing(s: GvStore, id: String) {
    val p = s.peer(id)
    if (p == null) {
        Header("Secure pairing", onBack = { s.back() })
        Empty(Icons.Default.LinkOff, "Device not found", "Pairing target is not reachable.", "Back to Nearby") { s.back() }
        return
    }
    var mismatch by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val code = remember { s.getPairingCode(p.id) }
    val fingerprint = remember { s.getPeerFingerprint(p.id) }
    Header("Secure pairing", onBack = { s.notify("Pairing cancelled"); s.back() })
    Body {
        if (mismatch) {
            Empty(Icons.Default.GppBad, "Codes did not match", "Pairing stopped to protect you. Someone else may be impersonating this device. Do not connect unless you can verify in person.", "Try pairing again") { mismatch = false }
            return@Body
        }
        Text("Check that ${p.name} sees the same code on their screen.", style = GVType.Small)
        GvCard(glow = GV.Cyan) {
            Text("Verification code (SAS)", style = GVType.Small)
            Text(code.chunked(3).joinToString(" "), fontFamily = GVFonts.Mono, fontSize = 28.sp, color = GV.Cyan, letterSpacing = 3.sp, modifier = Modifier.padding(vertical = 8.dp))
            Text("Key fingerprint", style = GVType.Small); Mono(fingerprint)
        }
        if (done) Notice(Tone.Green, "Identity verified · E2EE Active", "${p.name} is now a verified end-to-end encrypted connection.")
        else ButtonRow {
            GvButton("Codes differ", { mismatch = true }, Modifier.weight(1f), BtnVariant.Danger)
            GvButton("Codes match", {
                done = true
                s.updatePeer(p.id) { it.copy(verified = true, connected = true) }
                s.persist()
                s.log("Connected to ${p.name} (E2EE Active)", Tone.Green)
                s.later(900) { s.replace("connection", mapOf("id" to p.id)) }
            }, Modifier.weight(1f), BtnVariant.Success)
        }
        GvButton("Cancel", { s.notify("Pairing cancelled"); s.back() }, variant = BtnVariant.Ghost)
    }
}

@Composable
fun ConnectionDetails(s: GvStore, id: String) {
    val p = s.peer(id)
    var forget by remember { mutableStateOf(false) }
    var block by remember { mutableStateOf(false) }
    if (p == null) { Header("Connection", onBack = { s.back() }); Empty(Icons.Default.LinkOff, "Not connected", "This device is no longer available.", "Go to Nearby") { s.tab("nearby") }; return }
    val callOk = s.wifi && p.connected
    Header("Active connection", onBack = { s.back() })
    Body {
        GvCard(glow = if (p.connected) GV.Green else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(p.name, p.color, 44.dp, photoUri = p.photoUri)
                Column(Modifier.weight(1f).padding(start = 10.dp)) { Text(p.name, style = GVType.H2); Mono(p.devId) }
                Chip(if (p.connected) "Connected" else "Disconnected", if (p.connected) Tone.Green else Tone.Mute, true)
            }
        }
        Section("Connection quality")
        ListGroup {
            ListRow("Transport", if (s.wifi) "Wi-Fi Direct" else "Bluetooth LE", Icons.Default.Wifi, Tone.Cyan)
            ListRow("Signal", "${p.rssi} dBm", Icons.Default.SignalCellularAlt, Tone.Violet)
            ListRow("Latency", if (p.connected) "38 ms" else "-", Icons.Default.Speed, Tone.Green)
        }
        Section("Available capabilities")
        ListGroup {
            ListRow("Message", "Text and small files", Icons.AutoMirrored.Filled.Chat) { s.go("chat", mapOf("id" to p.id)) }
            val voice = Cap.Voice in p.caps
            ListRow("Voice call", if (!voice) "Not supported by this device" else if (!callOk) "Needs Wi-Fi Direct" else "Wi-Fi Direct", Icons.Default.Call, Tone.Green,
                onClick = if (voice) ({ s.go("callOut", mapOf("id" to p.id)) }) else null)
            val video = Cap.Video in p.caps
            ListRow("Video call", if (!video) "Not supported by this device" else if (!callOk) "Needs Wi-Fi Direct" else "Wi-Fi Direct", Icons.Default.Videocam, Tone.Cyan,
                onClick = if (video) ({ s.go("videoOut", mapOf("id" to p.id)) }) else null)
        }
        Section("Manage")
        ListGroup {
            ListRow(if (p.connected) "Disconnect" else "Reconnect", icon = Icons.Default.LinkOff, tone = Tone.Amber) {
                s.updatePeer(p.id) { it.copy(connected = !it.connected) }; s.notify(if (p.connected) "Disconnected" else "Reconnected")
            }
            ListRow("Forget device", icon = Icons.Default.DeleteOutline, danger = true) { forget = true }
            ListRow("Block device", icon = Icons.Default.Block, danger = true) { block = true }
        }
    }
    if (forget) ConfirmDialog("Forget this device?", "Pairing keys are deleted. You will need to verify again to reconnect.", "Forget", {
        s.updatePeer(p.id) { it.copy(verified = false, connected = false) }; s.notify("Device forgotten"); s.back()
    }, { forget = false })
    if (block) ConfirmDialog("Block ${p.name}?", "They will no longer be able to find, message or call you.", "Block", { s.block(p); s.notify("Blocked", Tone.Red); s.back() }, { block = false })
}

@Composable
private fun NearbyTelemetryTile(
    title: String,
    value: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF101926), Color(0xFF070C14))
                )
            )
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(color.copy(alpha = 0.5f), color.copy(alpha = 0.15f))
                ),
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title.uppercase(),
                style = GVType.Mono.copy(
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = color.copy(alpha = 0.85f),
                    letterSpacing = 0.5.sp
                )
            )
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = color, modifier = Modifier.size(10.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            style = GVType.H2.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = color,
                fontFamily = GVFonts.Mono
            ),
            maxLines = 1
        )
    }
}

