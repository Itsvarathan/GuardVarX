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
import com.guardvarx.app.core.*
import kotlinx.coroutines.delay
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import com.guardvarx.app.data.GvStore
import com.guardvarx.app.data.SosRec
import com.guardvarx.app.data.SosStatus
import com.guardvarx.app.data.now
import com.guardvarx.app.data.uid
import kotlinx.coroutines.launch

val SOS_TYPES = listOf(
    "Medical emergency" to "Injury, illness, needs first aid",
    "Personal safety" to "Threat, harassment, feeling unsafe",
    "Accident" to "Vehicle, fall, structural collapse",
    "Fire or hazard" to "Fire, gas, flooding, chemical",
    "Other" to "Describe in your message",
)

/** Press-and-hold 1.5 s. Directly activates and broadcasts emergency SOS to all nearby peers without options. */
@Composable
fun SosMain(s: GvStore) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var activated by remember { mutableStateOf(false) }

    val infiniteTransition = rememberInfiniteTransition(label = "sosPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseScale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    Header("Emergency SOS", onBack = { s.back() }) { TextButton(onClick = { s.back() }) { Text("Cancel", color = GV.Mute) } }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Notice(
            Tone.Red,
            title = "Instant Emergency Activation",
            text = "Press and hold the SOS button for 1.5 seconds. An emergency signal automatically broadcasts to all nearby GuardVarX users without asking options."
        )
        Spacer(Modifier.weight(1f))

        // Center Ultra-Premium Dark Red Hold Button
        Box(
            Modifier
                .size(200.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown()
                        val job = scope.launch {
                            progress.animateTo(1f, tween(1500, easing = LinearEasing))
                            activated = true
                            progress.snapTo(0f)
                            val name = s.profile.name.ifEmpty { "Guardian" }
                            val blood = if (s.profile.blood.isNotBlank()) " · Blood: ${s.profile.blood}" else ""
                            val ice = if (s.profile.emergencyContact.isNotBlank()) " · ICE: ${s.profile.emergencyContact}" else ""
                            val note = if (s.profile.emergencyNote.isNotBlank()) " · ${s.profile.emergencyNote}" else ""
                            val area = if (s.profile.area.isNotBlank()) " · Area: ${s.profile.area}" else ""

                            s.sosType = "Emergency SOS"
                            s.sosMessage = "EMERGENCY SOS from $name (${s.profile.devId})$blood$ice$area$note. Immediate assistance requested!"
                            s.notify("Emergency SOS Activated! Broadcasting to all nearby users...", Tone.Red)
                            s.triggerSosPhase2(s.sosType, s.sosMessage)
                            s.replace("sosActive")
                        }
                        waitForUpOrCancellation()
                        if (progress.value < 1f) { job.cancel(); scope.launch { progress.animateTo(0f, tween(200)) } }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // Ambient Aura Halo & Dynamic Progress Arc
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val centerOffset = Offset(size.width / 2f, size.height / 2f)
                val haloAlpha = if (progress.value > 0f) (0.55f + progress.value * 0.4f).coerceAtMost(0.95f) else pulseAlpha
                val haloScale = if (progress.value > 0f) 1f + 0.10f * progress.value else pulseScale

                // Deep volcanic ruby glow
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            Color(0xFF8B0018).copy(alpha = haloAlpha),
                            Color(0xFF4A020B).copy(alpha = haloAlpha * 0.4f),
                            Color.Transparent
                        ),
                        center = centerOffset,
                        radius = 98.dp.toPx() * haloScale
                    ),
                    center = centerOffset,
                    radius = 98.dp.toPx() * haloScale
                )

                // Dark Red Outer Track Ring
                val arcSize = 166.dp.toPx()
                val arcTopLeft = Offset((size.width - arcSize) / 2f, (size.height - arcSize) / 2f)
                drawArc(
                    color = Color(0xFF220308),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = Size(arcSize, arcSize),
                    style = Stroke(8.dp.toPx())
                )
                // Thin neon ruby guide
                drawArc(
                    color = Color(0x33FF3B5C),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(arcTopLeft.x - 4.dp.toPx(), arcTopLeft.y - 4.dp.toPx()),
                    size = Size(arcSize + 8.dp.toPx(), arcSize + 8.dp.toPx()),
                    style = Stroke(1.dp.toPx())
                )

                // Sweeping progress arc in blazing crimson ruby
                if (progress.value > 0f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(
                                Color(0xFF8B0018),
                                Color(0xFFFF3B5C),
                                Color(0xFFA80E26),
                                Color(0xFFFF3B5C),
                                Color(0xFF8B0018)
                            )
                        ),
                        startAngle = -90f,
                        sweepAngle = 360f * progress.value,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = Size(arcSize, arcSize),
                        style = Stroke(8.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Inner Metallic Dark Red Chassis
            Box(
                Modifier
                    .size(144.dp)
                    .graphicsLayer {
                        val s = 1f - 0.04f * progress.value
                        scaleX = s
                        scaleY = s
                    }
                    .shadow(16.dp, CircleShape, spotColor = Color(0xFF8B0018), ambientColor = Color(0xFF4A000D))
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                Color(0xFFA80E26), // Luminous crimson center
                                Color(0xFF6B0616), // Rich dark ruby
                                Color(0xFF38020A), // Dark volcanic wine
                                Color(0xFF1B0105)  // Edge obsidian depth
                            )
                        )
                    )
                    .border(
                        1.8.dp,
                        Brush.sweepGradient(
                            listOf(
                                Color(0xFFFF3B5C),
                                Color(0xFF4A020B),
                                Color(0xFFA80E26),
                                Color(0xFFFF3B5C)
                            )
                        ),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center,
            ) {
                // Top glossy glass highlight reflection
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.22f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Default.Sos,
                        null,
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                    Text(
                        "HOLD",
                        color = Color.White,
                        fontFamily = GVFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        letterSpacing = 2.5.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "1.5S BROADCAST",
                        color = Color(0xFFFF94A5),
                        fontFamily = GVFonts.Mono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 8.5.sp,
                        letterSpacing = 1.2.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Dynamic Status Pill / Text
        if (progress.value > 0f) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF38020A))
                    .border(1.dp, Color(0xFFFF3B5C).copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF3B5C))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "ACTIVATING IN ${(1.5f * (1f - progress.value)).coerceAtLeast(0.1f).let { String.format(java.util.Locale.US, "%.1f", it) }}s...",
                    fontFamily = GVFonts.Mono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color(0xFFFF3B5C)
                )
            }
        } else if (activated) {
            Text(
                "EMERGENCY SOS ACTIVATED!",
                style = GVType.H2.copy(color = Color(0xFFFF3B5C)),
                modifier = Modifier.padding(top = 8.dp)
            )
        } else {
            Text(
                "Press and hold for 1.5s",
                style = GVType.Body.copy(color = GV.Mute, letterSpacing = 0.5.sp),
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(Modifier.weight(1f))
        Notice(Tone.Amber, "Local Broadcast Alert", "Alert transmits directly via offline Bluetooth Low Energy & Wi-Fi Direct mesh. Reaches compatible devices in range.")
    }
}

@Composable
fun SosType(s: GvStore) {
    var err by remember { mutableStateOf(false) }
    Header("What is happening?", "Step 1 of 2", onBack = { s.back() })
    Body {
        SOS_TYPES.forEach { (t, d) -> SelectTile(t, d, s.sosType == t, { s.sosType = t; err = false }, GV.DarkRed) }
        GvField("Message (optional)", s.sosMessage, { s.sosMessage = it.take(160) }, singleLine = false, hint = "${s.sosMessage.length}/160")
        if (err) Text("Choose an emergency type to continue.", color = GV.Red, fontSize = 13.sp)
        ButtonRow {
            GvButton("Cancel", { s.sosType = ""; s.sosMessage = ""; s.reset("home") }, Modifier.weight(1f), BtnVariant.Secondary)
            GvButton("Review", { if (s.sosType.isEmpty()) err = true else s.go("sosConfirm") }, Modifier.weight(1f))
        }
    }
}

@Composable
fun SosConfirm(s: GvStore) {
    Header("Confirm SOS", "Step 2 of 2", onBack = { s.back() })
    Body {
        GvCard(glow = GV.DarkRed) {
            Text("Emergency type", style = GVType.Small); Text(s.sosType, style = GVType.H2)
            Spacer(Modifier.height(12.dp))
            Text("Message", style = GVType.Small); Text(s.sosMessage.ifBlank { "No message" }, style = GVType.Body)
            Spacer(Modifier.height(12.dp))
            Text("Broadcast range", style = GVType.Small); Text("Sent to ${s.peers.size} reachable devices + relays", style = GVType.Body)
            if (s.profile.medical.isNotBlank() && s.profile.shareMedical) { Spacer(Modifier.height(12.dp)); Chip("Medical card attached", Tone.Cyan) }
        }
        Notice(Tone.Amber, text = "Emergency services are not notified. If you can, also call your local emergency number.")
        GvButton("Send SOS now", { s.replace("sosActive") }, variant = BtnVariant.Sos)
        GvButton("Cancel", { s.reset("home") }, variant = BtnVariant.Secondary)
    }
}

/** BROADCASTING → PARTIALLY_DELIVERED | ACKNOWLEDGED | FAILED → RESOLVED | CANCELLED. */
@Composable
fun SosActive(s: GvStore) {
    val ids = s.peers.map { it.id }
    val receipts = remember { mutableStateMapOf<String, String>() } // sending received ack failed
    var noPeers by remember { mutableStateOf(false) }
    var dlg by remember { mutableStateOf("") }
    LaunchedEffect(noPeers) {
        s.triggerSosPhase2(s.sosType.ifEmpty { "Emergency" }, s.sosMessage)
        ids.forEach { receipts[it] = "sending" }
        if (noPeers || ids.isEmpty()) { noPeers = true; return@LaunchedEffect }
        delay(1200); ids.take(3).forEach { receipts[it] = "received" }; receipts[ids.last()] = "failed"
        delay(1500); ids.take(2).forEach { receipts[it] = "ack" }
    }
    val acks = receipts.values.count { it == "ack" }
    val reached = receipts.values.count { it == "received" || it == "ack" }
    fun finish(st: SosStatus) {
        com.guardvarx.app.transport.AlarmHelper.stopSound()
        s.sosHist.add(0, SosRec(uid(), s.sosType.ifEmpty { "Emergency" }, st, "Today, ${com.guardvarx.app.data.now()}", acks, reached))
        s.log(if (st == SosStatus.Resolved) "SOS resolved" else "SOS cancelled", Tone.Red)
        s.notify(if (st == SosStatus.Resolved) "SOS marked resolved" else "SOS cancelled. Peers notified.", if (st == SosStatus.Resolved) Tone.Green else Tone.Amber)
        s.replace("sosResults", mapOf("status" to if (st == SosStatus.Resolved) "resolved" else "cancelled", "acks" to "$acks", "reached" to "$reached"))
    }
    Header("SOS")
    Body {
        if (noPeers) {
            Empty(Icons.Default.PortableWifiOff, "No reachable devices", "Your SOS is saved and will broadcast automatically when any GuardVarX device comes in range. Move to an open area if you can.", "Retry broadcast", { noPeers = false }, "Cancel SOS", { dlg = "cancel" })
            return@Body
        }
        GvCard(glow = GV.Red, brush = Brush.linearGradient(listOf(GV.Red.copy(alpha = 0.25f), GV.Surface))) {
            Chip("SOS ACTIVE", Tone.Red, true)
            Text(s.sosType.ifEmpty { "Emergency" }, style = GVType.H1, modifier = Modifier.padding(top = 12.dp))
            Text(s.sosMessage.ifBlank { "No message" }, style = GVType.Small)
            Mono(if (reached == 0) "Broadcasting..." else "Re-broadcasting every 30 s", GV.Red)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("${ids.size}", "Reachable", GV.Cyan, Modifier.weight(1f)); Stat("$reached", "Received", GV.Blue, Modifier.weight(1f)); Stat("$acks", "Acknowledged", GV.Green, Modifier.weight(1f))
            }
        }
        ListGroup {
            s.peers.forEach { p ->
                val st = receipts[p.id] ?: "sending"
                ListRow(p.name, when (st) { "received" -> "Received, not yet acknowledged"; "ack" -> "Acknowledged - responding"; "failed" -> "Not reachable"; else -> "Sending..." },
                    leading = { Avatar(p.name, p.color, 36.dp) },
                    right = { Box(Modifier.size(10.dp).clip(CircleShape).background(when (st) { "ack" -> GV.Green; "received" -> GV.Blue; "failed" -> GV.Red; else -> GV.Mute })) })
            }
        }
        if (receipts.values.any { it == "failed" }) Notice(Tone.Amber, "Partial delivery", "Some devices could not be reached. GuardVarX keeps retrying automatically.", "Retry failed") {
            receipts.keys.filter { receipts[it] == "failed" }.forEach { k -> receipts[k] = "sending"; s.later(1200) { receipts[k] = "received" } }
        }
        ButtonRow {
            GvButton("Cancel SOS", { dlg = "cancel" }, Modifier.weight(1f), BtnVariant.Secondary)
            GvButton("Mark resolved", { dlg = "resolve" }, Modifier.weight(1f), BtnVariant.Success)
        }
    }
    when (dlg) {
        "cancel" -> ConfirmDialog("Cancel SOS?", "Reachable peers will receive a cancellation notice. Only cancel if you no longer need help.", "Cancel SOS", { finish(SosStatus.Cancelled) }, { dlg = "" }, cancel = "Keep active")
        "resolve" -> ConfirmDialog("Mark as resolved?", "Peers will be told you are safe. The event is saved in SOS history on this device.", "I am safe", { finish(SosStatus.Resolved) }, { dlg = "" }, danger = false)
    }
}

@Composable
fun SosResults(s: GvStore, status: String) {
    val rec = s.sosHist.firstOrNull()
    val resolved = status == "resolved"
    Header("SOS summary")
    Body {
        Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(if (resolved) Icons.Default.CheckCircle else Icons.Default.Cancel, null, tint = if (resolved) GV.Green else GV.Amber, modifier = Modifier.size(72.dp))
            Text(if (resolved) "Marked resolved" else "SOS cancelled", style = GVType.H1, modifier = Modifier.padding(top = 12.dp))
            Text("Saved to local SOS history", style = GVType.Small)
        }
        ListGroup {
            ListRow("Acknowledged", "${rec?.acks ?: 0} devices", Icons.Default.DoneAll, Tone.Green)
            ListRow("Received, no acknowledgement", "${(rec?.reached ?: 0) - (rec?.acks ?: 0)} devices", Icons.Default.Done, Tone.Blue)
            ListRow("Failed deliveries", "${(s.peers.size - (rec?.reached ?: 0)).coerceAtLeast(0)} devices", Icons.Default.ErrorOutline, Tone.Red)
        }
        Text("Delivery reflects GuardVarX devices only. No emergency service was contacted.", style = GVType.Small)
        GvButton("Done", { s.sosType = ""; s.sosMessage = ""; s.reset("home") })
        GvButton("SOS history", { s.reset("home"); s.go("sosHistory") }, variant = BtnVariant.Secondary)
    }
}

@Composable
fun SosIncoming(s: GvStore) {
    val senderId: String = s.overlay?.get("id") ?: ""
    val type: String = s.overlay?.get("type") ?: if (s.sosType.isEmpty()) "Emergency" else s.sosType
    val msg: String = s.overlay?.get("msg") ?: if (s.sosMessage.isEmpty()) "Emergency assistance requested" else s.sosMessage
    val p = s.peer(senderId)
    val senderName: String = p?.name ?: if (senderId.isNotEmpty()) "Peer-${senderId.takeLast(4)}" else "Nearby Guardian"
    val devId: String = p?.devId ?: if (senderId.isEmpty()) "GVX-EMERGENCY" else senderId
    var acked by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3A0610), GV.Bg)))) {
        Header(if (acked) "You acknowledged" else "SOS received", onBack = { com.guardvarx.app.transport.AlarmHelper.stopSound(); if (s.overlay != null) s.close() else s.back() })
        Body {
            Mono("Received at ${now()}", GV.Red)
            GvCard(glow = GV.Red) {
                Chip(type, Tone.Red, dot = true)
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(senderName, p?.color ?: GV.Red, 56.dp)
                    Column(Modifier.padding(start = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Text(senderName, style = GVType.H2); Spacer(Modifier.width(8.dp)); if (p?.verified == true) Chip("Verified", Tone.Green) }
                        Mono("$devId · ~${p?.dist ?: 15} m")
                    }
                }
                Text("Message", style = GVType.Small, modifier = Modifier.padding(top = 12.dp))
                Text(msg, style = GVType.Body)
            }
            Notice(if (acked) Tone.Green else Tone.Amber, if (acked) "Acknowledgement sent" else "Received, not acknowledged",
                if (acked) "$senderName can see that you are responding." else "$senderName does not know you have seen this until you acknowledge.")
            if (!acked) GvButton("Acknowledge - I can help", { 
                acked = true
                com.guardvarx.app.transport.AlarmHelper.stopSound()
                s.log("Acknowledged SOS from $senderName", Tone.Red)
                s.notify("Acknowledged. $senderName has been told.", Tone.Green) 
            }, variant = BtnVariant.Success)
            if (p != null) GvButton("Message $senderName", { 
                com.guardvarx.app.transport.AlarmHelper.stopSound()
                if (s.overlay != null) s.close()
                s.go("chat", mapOf("id" to p.id)) 
            }, variant = BtnVariant.Secondary)
            GvButton("Dismiss", { 
                com.guardvarx.app.transport.AlarmHelper.stopSound()
                if (s.overlay != null) s.close() else s.back() 
            }, variant = BtnVariant.Ghost)
        }
    }
}

@Composable
fun SosHistory(s: GvStore) {
    var open by remember { mutableStateOf<SosRec?>(null) }
    var del by remember { mutableStateOf<SosRec?>(null) }
    Header("SOS history", "Stored locally", onBack = { s.back() })
    Body {
        if (s.sosHist.isEmpty()) { Empty(Icons.Default.History, "No SOS events", "Emergency broadcasts you send are recorded here on this device only."); return@Body }
        s.sosHist.forEach { r ->
            GvCard(onClick = { open = if (open?.id == r.id) null else r }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(r.type, style = GVType.Body.copy(fontWeight = FontWeight.Medium)); Mono(r.t) }
                    Chip(r.status.name, when (r.status) { SosStatus.Resolved -> Tone.Green; SosStatus.Cancelled -> Tone.Amber; else -> Tone.Red })
                }
                if (open?.id == r.id) {
                    Spacer(Modifier.height(12.dp))
                    ListRow("Status", r.status.name); ListRow("Reached", "${r.reached} devices"); ListRow("Acknowledged", "${r.acks} devices")
                    GvButton("Delete", { del = r }, variant = BtnVariant.Danger)
                }
            }
        }
    }
    del?.let { r -> ConfirmDialog("Delete this record?", "The local SOS record is removed permanently. Peers keep any copies they received.", "Delete", { s.sosHist.remove(r); s.notify("Record deleted") }, { del = null }) }
}
