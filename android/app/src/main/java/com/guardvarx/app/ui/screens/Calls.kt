package com.guardvarx.app.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.guardvarx.app.core.*
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import com.guardvarx.app.data.CallDir
import com.guardvarx.app.data.CallRec
import com.guardvarx.app.data.Cap
import com.guardvarx.app.data.GvStore
import com.guardvarx.app.data.Perm
import com.guardvarx.app.data.uid

private fun fmt(sec: Int) = "%02d:%02d".format(sec / 60, sec % 60)

@Composable
private fun CallStage(name: String, color: Color, status: String, tone: Tone, photoUri: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0E1622), GV.Bg))).padding(horizontal = 20.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        Avatar(name, color, 80.dp, photoUri = photoUri)
        Text(name, style = GVType.H1.copy(fontSize = 20.sp), modifier = Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(6.dp)); Chip(status, tone, dot = true)
        Spacer(Modifier.weight(1f))
        content()
    }
}

@Composable
fun CallControl(icon: ImageVector, label: String, active: Boolean = false, bg: Color? = null, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(bg ?: if (active) GV.Text else Color.White.copy(alpha = 0.08f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = if (active && bg == null) GV.Bg else Color.White, modifier = Modifier.size(22.dp))
        }
        Text(label, style = GVType.Small.copy(fontSize = 10.5.sp), modifier = Modifier.padding(top = 4.dp))
    }
}

/** IDLE → capability check → OUTGOING → ACTIVE | FAILED. Calls never run over BLE alone. */
@Composable
fun CallOutgoing(s: GvStore, id: String, video: Boolean) {
    val p = s.peer(id) ?: s.peers.firstOrNull() ?: s.getOrCreatePeer(id, "Peer", id)
    var stage by remember { mutableStateOf("check") } // check ringing failed unsupported perm nolink
    val permKeys = if (video) listOf("mic", "camera") else listOf("mic")
    val callStatus = s.outgoingCallStatus[p.id]

    LaunchedEffect(stage) {
        when (stage) {
            "check" -> {
                delay(900)
                stage = when {
                    (if (video) Cap.Video else Cap.Voice) !in p.caps -> "unsupported"
                    permKeys.any { s.perms[it] != Perm.Granted } -> "perm"
                    !s.wifi && !s.bt -> "nolink"
                    else -> "ringing"
                }
            }
            "ringing" -> {
                s.sendCallInvite(p.id, video)
            }
        }
    }

    LaunchedEffect(callStatus, stage) {
        if (stage == "ringing") {
            if (callStatus == "accepted") {
                s.replace(if (video) "videoActive" else "callActive", mapOf("id" to p.id, "dir" to "out"))
            } else if (callStatus == "rejected") {
                stage = "failed"
            }
        }
    }

    fun end(label: String) {
        s.endCall(p.id)
        s.calls.add(0, CallRec(uid(), p.id, video, CallDir.Failed, null, "Just now"))
        s.notify(label)
        s.back()
    }

    val (status, tone) = when (stage) {
        "check" -> "Checking capability..." to Tone.Cyan
        "ringing" -> "Calling over Wi-Fi Direct..." to Tone.Green
        "failed" -> "Call declined or unavailable" to Tone.Red
        "unsupported" -> "Not supported" to Tone.Amber
        "perm" -> "Permission needed" to Tone.Amber
        else -> "No high-bandwidth link" to Tone.Amber
    }

    CallStage(p.name, p.color, status, tone, photoUri = p.photoUri) {
        Text(if (video) "Video call" else "Voice call", style = GVType.Small)
        Spacer(Modifier.height(16.dp))
        when (stage) {
            "nolink" -> { Notice(Tone.Amber, "Wi-Fi Direct required", "Calls cannot run over Bluetooth discovery alone. Turn on Wi-Fi and reconnect to this peer."); Spacer(Modifier.height(12.dp)); GvButton("Connectivity", { s.replace("connectivity") }, variant = BtnVariant.Secondary) }
            "perm" -> {
                Notice(Tone.Amber, if (video) "Camera and microphone needed" else "Microphone needed", "GuardVarX only uses them during the call.")
                Spacer(Modifier.height(12.dp))
                GvButton("Allow access", { permKeys.forEach { s.perms[it] = Perm.Granted }; stage = "check" })
            }
            "unsupported" -> { Notice(Tone.Amber, text = "${p.name}'s device does not support ${if (video) "video" else "voice"} calls."); Spacer(Modifier.height(12.dp)); GvButton("Message", { s.replace("chat", mapOf("id" to p.id)) }, variant = BtnVariant.Secondary) }
            "failed" -> { Notice(Tone.Red, "Could not connect", "The peer did not answer or declined the call."); Spacer(Modifier.height(12.dp)); GvButton("Try again", { s.outgoingCallStatus.remove(p.id); stage = "check" }) }
        }
        Spacer(Modifier.height(24.dp))
        CallControl(Icons.Default.CallEnd, "End", bg = GV.Red) {
            s.endCall(p.id)
            s.calls.add(0, CallRec(uid(), p.id, video, CallDir.Out, "00:00", "Just now"))
            s.notify("Cancelled")
            s.back()
        }
    }
}

@Composable
fun CallIncoming(s: GvStore, id: String, video: Boolean) {
    val p = s.peer(id) ?: run { Header("Incoming Call", onBack = { s.back() }); Empty(Icons.Default.CallEnd, "Peer unavailable", "Call ended."); return }
    var secs by remember { mutableIntStateOf(30) }
    LaunchedEffect(Unit) {
        while (secs > 0) {
            delay(1000)
            secs--
        }
        s.rejectCall(p.id)
        s.calls.add(0, CallRec(uid(), p.id, video, CallDir.Missed, null, "Just now"))
        s.back()
    }
    CallStage(p.name, p.color, if (video) "Incoming video call" else "Incoming voice call", Tone.Green, photoUri = p.photoUri) {
        Mono("Rings for ${secs}s · Wi-Fi Direct")
        Spacer(Modifier.height(32.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            CallControl(Icons.Default.CallEnd, "Reject", bg = GV.Red) {
                s.rejectCall(p.id)
                s.calls.add(0, CallRec(uid(), p.id, video, CallDir.Rejected, null, "Just now"))
                s.back()
            }
            CallControl(if (video) Icons.Default.Videocam else Icons.Default.Call, if (video) "Accept with video" else "Accept", bg = GV.Green) {
                s.acceptCall(p.id, video)
            }
        }
    }
}

@Composable
fun CallActive(s: GvStore, id: String, dir: String? = null) {
    val p = s.peer(id) ?: run { Header("Call", onBack = { s.back() }); Empty(Icons.Default.CallEnd, "Peer unavailable", "Call ended."); return }
    var sec by remember { mutableIntStateOf(0) }
    var muted by remember { mutableStateOf(false) }
    var speaker by remember { mutableStateOf(true) }
    var reconnecting by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val targetIp = p.ipAddress ?: s.wifiHostIp
        s.audioEngine?.startCall(targetIp)
        s.audioEngine?.setSpeaker(speaker)
        onDispose {
            s.audioEngine?.stopCall()
        }
    }
    LaunchedEffect(reconnecting) { while (!reconnecting) { delay(1000); sec++ } }
    fun end() {
        s.audioEngine?.stopCall()
        s.endCall(p.id)
        s.calls.add(0, CallRec(uid(), p.id, false, if (dir == "in") CallDir.In else CallDir.Out, fmt(sec), "Just now"))
        s.log("Voice call with ${p.name} - ${fmt(sec)}", Tone.Green)
        s.back()
    }
    CallStage(p.name, p.color, if (reconnecting) "Reconnecting..." else fmt(sec), if (reconnecting) Tone.Amber else Tone.Green, photoUri = p.photoUri) {
        Mono(if (reconnecting) "Link dropped · retrying" else "High-definition Duplex · Hardware AEC")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(if (speaker) "Speakerphone" else "Earpiece", Tone.Cyan)
            if (muted) Chip("Muted", Tone.Amber)
        }
        Spacer(Modifier.height(32.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            CallControl(if (muted) Icons.Default.MicOff else Icons.Default.Mic, if (muted) "Unmute" else "Mute", muted) {
                muted = !muted
                s.audioEngine?.setMute(muted)
            }
            CallControl(if (speaker) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeDown, if (speaker) "Speaker" else "Earpiece", speaker) {
                speaker = !speaker
                s.audioEngine?.setSpeaker(speaker)
            }
            CallControl(Icons.Default.CallEnd, "End", bg = GV.Red) { end() }
        }
    }
}

@Composable
fun VideoActive(s: GvStore, id: String) {
    val p = s.peer(id) ?: run { Header("Video Call", onBack = { s.back() }); Empty(Icons.Default.CallEnd, "Peer unavailable", "Call ended."); return }
    val lifecycleOwner = LocalLifecycleOwner.current
    var sec by remember { mutableIntStateOf(0) }
    var cam by remember { mutableStateOf(true) }
    var muted by remember { mutableStateOf(false) }
    var speaker by remember { mutableStateOf(true) }
    var swappedPip by remember { mutableStateOf(false) }

    val remoteBmp by s.videoEngine?.remoteBitmap ?: remember { mutableStateOf(null) }
    val localBmp by s.videoEngine?.localBitmap ?: remember { mutableStateOf(null) }

    DisposableEffect(Unit) {
        val targetIp = p.ipAddress ?: s.wifiHostIp
        s.audioEngine?.startCall(targetIp)
        s.audioEngine?.setSpeaker(true)
        s.videoEngine?.start(targetIp, lifecycleOwner)
        onDispose {
            s.audioEngine?.stopCall()
            s.videoEngine?.stop()
        }
    }
    LaunchedEffect(Unit) { while (true) { delay(1000); sec++ } }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF141E2E), Color(0xFF07080B))))) {
        val fullBmp = if (swappedPip) localBmp else remoteBmp
        val pipBmp = if (swappedPip) remoteBmp else localBmp

        // Fullscreen video layer
        if (fullBmp != null) {
            Image(
                bitmap = fullBmp.asImageBitmap(),
                contentDescription = "Live video stream",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Avatar(p.name, p.color, 120.dp, photoUri = p.photoUri)
                Spacer(Modifier.height(16.dp))
                Text(p.name, style = GVType.H2.copy(color = Color.White))
                Spacer(Modifier.height(8.dp))
                Chip("Connecting P2P CameraX Stream...", Tone.Cyan, dot = true)
                Spacer(Modifier.height(6.dp))
                Mono("IP: ${p.ipAddress ?: s.wifiHostIp ?: "Local Subnet"} · Offline direct", Color.White.copy(alpha = 0.6f))
            }
        }

        // Top info bar overlay
        Column(
            Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, style = GVType.H2.copy(color = Color.White, fontWeight = FontWeight.Bold))
                Spacer(Modifier.width(8.dp))
                Mono(fmt(sec), Color.White.copy(alpha = 0.85f))
            }
            Spacer(Modifier.height(4.dp))
            val streamQuality = if (remoteBmp != null) "CameraX Live · 20 FPS" else "P2P Offline Stream"
            val streamTone = if (remoteBmp != null) Tone.Green else Tone.Amber
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(streamQuality, streamTone, true)
                if (muted) Chip("Muted", Tone.Amber)
            }
        }

        // Local Camera PIP Window (Click to swap)
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp)
                .size(105.dp, 150.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(GV.Surface2)
                .border(1.5.dp, if (fullBmp != null) GV.Cyan else GV.Line, RoundedCornerShape(18.dp))
                .clickable { swappedPip = !swappedPip },
            contentAlignment = Alignment.Center
        ) {
            if (!cam && !swappedPip) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.VideocamOff, contentDescription = null, tint = GV.Mute)
                    Spacer(Modifier.height(4.dp))
                    Text("Cam off", style = GVType.Small, color = GV.Mute)
                }
            } else if (pipBmp != null) {
                Image(
                    bitmap = pipBmp.asImageBitmap(),
                    contentDescription = "PIP stream",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Avatar(if (swappedPip) p.name else (s.profile.name.ifEmpty { "Me" }), if (swappedPip) p.color else GV.Red, 48.dp)
            }
        }

        // Bottom Controls Bar with Glassmorphic styling
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 28.dp, start = 16.dp, end = 16.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color.Black.copy(alpha = 0.55f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(28.dp))
                .padding(vertical = 14.dp, horizontal = 12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallControl(if (muted) Icons.Default.MicOff else Icons.Default.Mic, if (muted) "Unmute" else "Mute", muted) {
                    muted = !muted
                    s.audioEngine?.setMute(muted)
                }
                CallControl(if (speaker) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeDown, if (speaker) "Speaker" else "Earpiece", speaker) {
                    speaker = !speaker
                    s.audioEngine?.setSpeaker(speaker)
                }
                CallControl(if (cam) Icons.Default.Videocam else Icons.Default.VideocamOff, if (cam) "Cam on" else "Cam off", !cam) {
                    cam = !cam
                    s.videoEngine?.setCameraPaused(!cam)
                }
                CallControl(Icons.Default.Cameraswitch, "Flip") {
                    s.videoEngine?.flipCamera(lifecycleOwner)
                }
                CallControl(Icons.Default.CallEnd, "End", bg = GV.Red) {
                    s.audioEngine?.stopCall()
                    s.videoEngine?.stop()
                    s.endCall(p.id)
                    s.calls.add(0, CallRec(uid(), p.id, true, CallDir.Out, fmt(sec), "Just now"))
                    s.log("Video call with ${p.name} - ${fmt(sec)}", Tone.Green)
                    s.back()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallHistory(s: GvStore) {
    var detail by remember { mutableStateOf<CallRec?>(null) }
    Header("Call history", onBack = { s.back() })
    Body {
        if (s.calls.isEmpty()) { Empty(Icons.Default.Call, "No calls yet", "Voice and video calls with nearby peers appear here."); return@Body }
        ListGroup {
            s.calls.forEach { c ->
                val p = s.peer(c.peer)
                val (label, tone) = when (c.dir) { CallDir.In -> "Incoming" to Tone.Green; CallDir.Out -> "Outgoing" to Tone.Blue; CallDir.Missed -> "Missed" to Tone.Red; CallDir.Rejected -> "Rejected" to Tone.Amber; CallDir.Failed -> "Failed" to Tone.Red }
                ListRow(p?.name ?: "Unknown", "$label · ${if (c.video) "Video" else "Voice"}${c.dur?.let { " · $it" } ?: ""}", if (c.video) Icons.Default.Videocam else Icons.Default.Call, tone, right = { Mono(c.t) }) { detail = c }
            }
        }
    }
    detail?.let { c ->
        val p = s.peer(c.peer)
        val canCall = p != null && p.connected && s.wifi && (if (c.video) Cap.Video else Cap.Voice) in p.caps
        ModalBottomSheet(onDismissRequest = { detail = null }, containerColor = GV.Surface2) {
            Column(Modifier.padding(16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Call details", style = GVType.H2)
                ListGroup {
                    ListRow(p?.name ?: "Unknown", c.t, leading = { Avatar(p?.name ?: "?", p?.color ?: GV.Mute, photoUri = p?.photoUri) })
                    ListRow("Duration", c.dur ?: "-", Icons.Default.Timer)
                    ListRow("Transport", "Wi-Fi Direct", Icons.Default.Wifi, Tone.Cyan)
                }
                if (!canCall) Text("Call again needs ${p?.name ?: "the peer"} connected over Wi-Fi Direct.", style = GVType.Small)
                GvButton("Call again", { detail = null; s.go(if (c.video) "videoOut" else "callOut", mapOf("id" to c.peer)) }, enabled = canCall)
            }
        }
    }
}
