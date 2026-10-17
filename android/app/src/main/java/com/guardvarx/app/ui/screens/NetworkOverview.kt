package com.guardvarx.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardvarx.app.core.*
import com.guardvarx.app.data.Cap
import com.guardvarx.app.data.GvStore
import com.guardvarx.app.data.Peer
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Premium Tactical Guard Network Screen
 * Decentralized Mesh Topology & Telemetry Monitor
 */
@Composable
fun NetworkOverview(s: GvStore) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var selectedId by remember { mutableStateOf<String?>(null) }
    var filterMode by remember { mutableStateOf("all") } // all, connected, relay, discovered
    var showArchitectureDialog by remember { mutableStateOf(false) }

    val validPeers = s.peers.filter {
        it.devId.startsWith("GVX") &&
        !it.devId.equals(s.profile.devId, ignoreCase = true) &&
        it.id != s.profile.devId &&
        !it.devId.startsWith("P2P-") &&
        !it.name.startsWith("Wi-Fi Peer") &&
        !it.name.startsWith("DIRECT-")
    }
    val connectedPeers = validPeers.filter { it.connected }
    val relayPeers = validPeers.filter { Cap.Relay in it.caps }
    val discoveredPeers = validPeers.filter { !it.connected }

    val filteredPeers = when (filterMode) {
        "connected" -> connectedPeers
        "relay" -> relayPeers
        "discovered" -> discoveredPeers
        else -> validPeers
    }

    val selectedPeer = validPeers.find { it.id == selectedId }

    // Top Header with Live Tactical Status
    Header(
        title = "Guard Network",
        sub = "Decentralized Mesh Topology",
        onBack = { s.back() },
        actions = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Live Mode Pill
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (s.discovering) GV.Green.copy(alpha = 0.15f) else GV.Cyan.copy(alpha = 0.12f))
                        .border(1.dp, if (s.discovering) GV.Green.copy(alpha = 0.4f) else GV.Cyan.copy(alpha = 0.3f), CircleShape)
                        .clickable {
                            if (s.discovering) s.stopDiscovery() else s.startDiscovery()
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (s.discovering) GV.Green else GV.Cyan)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (s.discovering) "RADAR SCAN" else "IDLE MESH",
                            style = GVType.Mono.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (s.discovering) GV.Green else GV.Cyan
                            )
                        )
                    }
                }
                IconBtn(
                    icon = Icons.Default.Info,
                    label = "Mesh architecture info",
                    onClick = { showArchitectureDialog = true },
                    tint = GV.Mute
                )
            }
        }
    )

    Body {
        // 1. Mesh Telemetry HUD (4 Glass Stat Tiles)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MeshHudTile(
                modifier = Modifier.weight(1f),
                title = "ACTIVE LINKS",
                value = "${connectedPeers.size}",
                sub = if (connectedPeers.isNotEmpty()) "Direct P2P" else "Standby",
                tone = if (connectedPeers.isNotEmpty()) Tone.Green else Tone.Mute,
                icon = Icons.Default.Link
            )
            MeshHudTile(
                modifier = Modifier.weight(1f),
                title = "RELAY NODES",
                value = "${relayPeers.size}",
                sub = "Multi-Hop",
                tone = if (relayPeers.isNotEmpty()) Tone.Violet else Tone.Mute,
                icon = Icons.Default.Hub
            )
            MeshHudTile(
                modifier = Modifier.weight(1f),
                title = "RADIO BAND",
                value = "2.4 GHz",
                sub = "BLE 5.2",
                tone = Tone.Cyan,
                icon = Icons.Default.Bluetooth
            )
            MeshHudTile(
                modifier = Modifier.weight(1f),
                title = "MAX DEPTH",
                value = "4 Hops",
                sub = "Store & Fwd",
                tone = Tone.Amber,
                icon = Icons.AutoMirrored.Filled.AltRoute
            )
        }

        // 2. Interactive Tactical Mesh Topology Radar Canvas
        TacticalTopologyCard(
            peers = validPeers,
            selectedPeerId = selectedId,
            isScanning = s.discovering,
            hostDevId = s.profile.devId,
            onSelectPeer = { id ->
                selectedId = id
                s.go("device", mapOf("id" to id))
            }
        )

        // 3. Quick Tactical Inspector for Selected Peer
        AnimatedVisibility(
            visible = selectedPeer != null,
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut() + slideOutVertically()
        ) {
            selectedPeer?.let { p ->
                TacticalPeerInspector(
                    peer = p,
                    onClose = { selectedId = null },
                    onChat = { s.go("chat", mapOf("id" to p.id)) },
                    onCall = { s.go("callOut", mapOf("id" to p.id)) },
                    onInspect = { s.go("device", mapOf("id" to p.id)) }
                )
            }
        }

        // 4. Host Device Identity Card (Your Node)
        HostNodeCard(
            s = s,
            onCopyDevId = {
                clipboard.setText(AnnotatedString(s.profile.devId))
                s.notify("Device ID copied to clipboard", Tone.Cyan)
            }
        )

        // 5. Topology Filter Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TopologyFilterChip("All (${validPeers.size})", filterMode == "all") { filterMode = "all" }
            TopologyFilterChip("Connected (${connectedPeers.size})", filterMode == "connected", Tone.Green) { filterMode = "connected" }
            TopologyFilterChip("Relays (${relayPeers.size})", filterMode == "relay", Tone.Violet) { filterMode = "relay" }
            TopologyFilterChip("Discovered (${discoveredPeers.size})", filterMode == "discovered", Tone.Cyan) { filterMode = "discovered" }
        }

        // 6. Mesh Node List or Standby State
        Section("Mesh Nodes (${filteredPeers.size})")

        if (filteredPeers.isEmpty()) {
            if (validPeers.isEmpty()) {
                // High-Tech Standby Card
                MeshStandbyCard(
                    isDiscovering = s.discovering,
                    onStartDiscovery = {
                        s.startDiscovery()
                        s.go("nearby")
                    },
                    onLearnMore = { showArchitectureDialog = true }
                )
            } else {
                GvCard(padding = 20.dp) {
                    Text(
                        "No nodes matching the '$filterMode' filter.",
                        style = GVType.Body.copy(color = GV.Mute),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            ListGroup {
                filteredPeers.forEach { p ->
                    TacticalPeerRow(
                        peer = p,
                        isSelected = p.id == selectedId,
                        onSelect = { selectedId = if (selectedId == p.id) null else p.id },
                        onChat = { s.go("chat", mapOf("id" to p.id)) },
                        onInspect = { s.go("device", mapOf("id" to p.id)) }
                    )
                }
            }
        }

        // 7. Tactical Quick Actions
        Section("Mesh Actions")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GvButton(
                text = if (s.discovering) "Stop Scanning" else "Scan Mesh Beacons",
                onClick = {
                    if (s.discovering) s.stopDiscovery() else {
                        s.startDiscovery()
                        s.notify("Mesh radar scanning started", Tone.Green)
                    }
                },
                modifier = Modifier.weight(1f),
                variant = if (s.discovering) BtnVariant.Secondary else BtnVariant.Primary,
                icon = Icons.Default.Radar
            )
            GvButton(
                text = "Nearby Radar",
                onClick = { s.go("nearby") },
                modifier = Modifier.weight(1f),
                variant = BtnVariant.Secondary,
                icon = Icons.Default.NearMe
            )
        }
    }

    // Architecture Explainer Dialog
    if (showArchitectureDialog) {
        MeshArchitectureDialog(onDismiss = { showArchitectureDialog = false })
    }
}

// -------------------------------------------------------------
// UI SUBCOMPONENTS
// -------------------------------------------------------------

@Composable
private fun MeshHudTile(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    sub: String,
    tone: Tone,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    val col = tone.color
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF101826), Color(0xFF070B12))
                )
            )
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(col.copy(alpha = 0.45f), col.copy(alpha = 0.12f))
                ),
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 6.dp, vertical = 7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                style = GVType.Mono.copy(
                    fontSize = 7.8.sp,
                    fontWeight = FontWeight.Bold,
                    color = col.copy(alpha = 0.85f),
                    letterSpacing = 0.4.sp
                ),
                maxLines = 1
            )
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(col.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = col, modifier = Modifier.size(10.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            style = GVType.H2.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (tone == Tone.Mute) GV.Text else col,
                fontFamily = GVFonts.Mono
            )
        )
        Spacer(Modifier.height(1.dp))
        Text(
            sub,
            style = GVType.Small.copy(fontSize = 8.8.sp, color = GV.Mute),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TacticalTopologyCard(
    peers: List<Peer>,
    selectedPeerId: String?,
    isScanning: Boolean,
    hostDevId: String,
    onSelectPeer: (String) -> Unit
) {
    val inf = rememberInfiniteTransition(label = "meshAnim")
    val sweepAngle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing)),
        label = "radarSweep"
    )
    val pulse by inf.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "radarPulse"
    )
    val sonarWave by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "sonarWave"
    )
    val packetProgress by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing)),
        label = "packetFlow"
    )
    val reticleAngle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "reticleSpin"
    )

    GvCard(padding = 0.dp) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(315.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF0E1A2B), Color(0xFF070B13), Color(0xFF030508))
                    )
                )
                .border(
                    1.dp,
                    Brush.sweepGradient(listOf(GV.Cyan.copy(alpha = 0.4f), Color(0x1800E5FF), GV.Cyan.copy(alpha = 0.4f))),
                    RoundedCornerShape(22.dp)
                )
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(peers) {
                        detectTapGestures { tapOffset ->
                            val c = Offset(size.width / 2f, size.height / 2f)
                            val minDim = minOf(size.width, size.height).toFloat()
                            val rMax = minDim * 0.40f
                            var touchedPeer: Peer? = null
                            var minDist = Float.MAX_VALUE

                            // Find tapped peer
                            peers.forEachIndexed { i, p ->
                                val angleDeg = (i * 360.0 / peers.size.coerceAtLeast(1) - 90.0)
                                val a = Math.toRadians(angleDeg)
                                val d = rMax * (p.dist.coerceIn(10, 100) / 100f).coerceAtLeast(0.32f)
                                val nodePos = Offset(c.x + (d * cos(a)).toFloat(), c.y + (d * sin(a)).toFloat())
                                val dx = tapOffset.x - nodePos.x
                                val dy = tapOffset.y - nodePos.y
                                val dist = sqrt((dx * dx + dy * dy).toDouble()).toFloat()
                                if (dist <= 42.dp.toPx() && dist < minDist) {
                                    minDist = dist
                                    touchedPeer = p
                                }
                            }

                            touchedPeer?.let { onSelectPeer(it.id) }
                        }
                    }
            ) {
                val c = center
                val rMax = size.minDimension * 0.40f

                // 1. Azimuth Compass Rim Ticks (every 30°)
                for (deg in 0 until 360 step 30) {
                    val rad = Math.toRadians(deg.toDouble())
                    val isCardinal = deg % 90 == 0
                    val tickInner = if (isCardinal) rMax * 0.95f else rMax * 0.98f
                    val tickOuter = rMax * 1.05f
                    val pStart = Offset(c.x + (tickInner * cos(rad)).toFloat(), c.y + (tickInner * sin(rad)).toFloat())
                    val pEnd = Offset(c.x + (tickOuter * cos(rad)).toFloat(), c.y + (tickOuter * sin(rad)).toFloat())

                    drawLine(
                        color = if (isCardinal) GV.Cyan else GV.Cyan.copy(alpha = 0.25f),
                        start = pStart,
                        end = pEnd,
                        strokeWidth = if (isCardinal) 2.dp.toPx() else 1.dp.toPx()
                    )
                }

                // 2. Concentric Range Rings (25m, 50m, 75m, 100m)
                for (i in 1..4) {
                    val ringR = rMax * (i / 4f)
                    drawCircle(
                        color = GV.Cyan.copy(alpha = if (i == 4) 0.16f else 0.08f),
                        radius = ringR,
                        center = c,
                        style = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                    )
                }

                // 3. Tactical Crosshair Lines (Horizontal, Vertical, & 45°)
                drawLine(
                    color = GV.Cyan.copy(alpha = 0.08f),
                    start = Offset(c.x - rMax * 1.05f, c.y),
                    end = Offset(c.x + rMax * 1.05f, c.y),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = GV.Cyan.copy(alpha = 0.08f),
                    start = Offset(c.x, c.y - rMax * 1.05f),
                    end = Offset(c.x, c.y + rMax * 1.05f),
                    strokeWidth = 1.dp.toPx()
                )

                // 4. Expanding Sonar Wave Ping
                if (isScanning) {
                    val waveRadius = rMax * sonarWave
                    val waveAlpha = (1f - sonarWave) * 0.35f
                    drawCircle(
                        color = GV.Cyan.copy(alpha = waveAlpha),
                        radius = waveRadius,
                        center = c,
                        style = Stroke(width = 1.8.dp.toPx())
                    )
                }

                // 5. Rotating Sweep Beam with Laser Edge
                if (isScanning || peers.isEmpty()) {
                    rotate(sweepAngle, c) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(Color.Transparent, Color.Transparent, GV.Cyan.copy(alpha = 0.25f)),
                                c
                            ),
                            startAngle = -55f,
                            sweepAngle = 55f,
                            useCenter = true,
                            topLeft = Offset(c.x - rMax, c.y - rMax),
                            size = Size(rMax * 2, rMax * 2)
                        )
                        drawLine(
                            color = GV.Cyan.copy(alpha = 0.85f),
                            start = c,
                            end = Offset(c.x + rMax, c.y),
                            strokeWidth = 1.8.dp.toPx()
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 2.5.dp.toPx(),
                            center = Offset(c.x + rMax, c.y)
                        )
                    }
                }

                // 6. Draw Inter-Peer Mesh Links (Relay Backbone)
                val relayNodes = peers.filter { Cap.Relay in it.caps }
                if (relayNodes.size >= 2) {
                    for (i in 0 until relayNodes.size - 1) {
                        val p1 = relayNodes[i]
                        val p2 = relayNodes[i + 1]
                        val idx1 = peers.indexOf(p1)
                        val idx2 = peers.indexOf(p2)
                        val a1 = Math.toRadians(idx1 * 360.0 / peers.size - 90.0)
                        val a2 = Math.toRadians(idx2 * 360.0 / peers.size - 90.0)
                        val d1 = rMax * (p1.dist.coerceIn(10, 100) / 100f).coerceAtLeast(0.32f)
                        val d2 = rMax * (p2.dist.coerceIn(10, 100) / 100f).coerceAtLeast(0.32f)
                        val o1 = Offset(c.x + (d1 * cos(a1)).toFloat(), c.y + (d1 * sin(a1)).toFloat())
                        val o2 = Offset(c.x + (d2 * cos(a2)).toFloat(), c.y + (d2 * sin(a2)).toFloat())

                        drawLine(
                            color = GV.Violet.copy(alpha = 0.45f),
                            start = o1,
                            end = o2,
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    }
                }

                // Paints for canvas text
                val labelPaint = android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(235, 245, 247, 255)
                    textSize = 9.sp.toPx()
                    typeface = android.graphics.Typeface.MONOSPACE
                    isAntiAlias = true
                }
                val rangePaint = android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(125, 0, 229, 255)
                    textSize = 8.sp.toPx()
                    typeface = android.graphics.Typeface.MONOSPACE
                    isAntiAlias = true
                }
                val cardinalPaint = android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(200, 0, 229, 255)
                    textSize = 8.5.sp.toPx()
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    textAlign = android.graphics.Paint.Align.CENTER
                    isAntiAlias = true
                }
                val northPaint = android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(240, 0, 255, 170)
                    textSize = 9.sp.toPx()
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    textAlign = android.graphics.Paint.Align.CENTER
                    isAntiAlias = true
                }
                val tagBgPaint = android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(215, 6, 12, 22)
                    style = android.graphics.Paint.Style.FILL
                    isAntiAlias = true
                }
                val tagBorderPaint = android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(120, 0, 229, 255)
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = 1.dp.toPx()
                    isAntiAlias = true
                }

                // Draw Distance Numbers along Axis & Cardinal Headings
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText("N", c.x, c.y - rMax * 1.05f - 2.dp.toPx(), northPaint)
                    canvas.nativeCanvas.drawText("S", c.x, c.y + rMax * 1.05f + 8.dp.toPx(), cardinalPaint)
                    canvas.nativeCanvas.drawText("E", c.x + rMax * 1.05f + 6.dp.toPx(), c.y + 3.dp.toPx(), cardinalPaint)
                    canvas.nativeCanvas.drawText("W", c.x - rMax * 1.05f - 6.dp.toPx(), c.y + 3.dp.toPx(), cardinalPaint)

                    for (i in 1..4) {
                        val ringR = rMax * (i / 4f)
                        canvas.nativeCanvas.drawText(
                            "${i * 25}m",
                            c.x + 5.dp.toPx(),
                            c.y - ringR + 3.dp.toPx(),
                            rangePaint
                        )
                    }
                }

                // 7. Draw Host -> Peer Links & Nodes
                peers.forEachIndexed { i, p ->
                    val angleDeg = (i * 360.0 / peers.size - 90.0)
                    val a = Math.toRadians(angleDeg)
                    val d = rMax * (p.dist.coerceIn(10, 100) / 100f).coerceAtLeast(0.32f)
                    val nodePos = Offset(c.x + (d * cos(a)).toFloat(), c.y + (d * sin(a)).toFloat())

                    val isConnected = p.connected
                    val isRelay = Cap.Relay in p.caps
                    val isSelected = p.id == selectedPeerId

                    val linkCol = when {
                        isConnected -> GV.Green
                        isRelay -> GV.Violet
                        else -> GV.Cyan
                    }

                    // Dynamic Link Line
                    drawLine(
                        color = linkCol.copy(alpha = if (isConnected) 0.65f else 0.22f),
                        start = c,
                        end = nodePos,
                        strokeWidth = if (isConnected) 2.dp.toPx() else 1.dp.toPx(),
                        pathEffect = if (isConnected) null else PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )

                    // Animated Packet Flow Dot
                    if (isConnected || isRelay) {
                        val packetT = (packetProgress + (i * 0.3f)) % 1f
                        val packetPos = Offset(
                            c.x + (nodePos.x - c.x) * packetT,
                            c.y + (nodePos.y - c.y) * packetT
                        )
                        drawCircle(
                            color = linkCol,
                            radius = 2.5.dp.toPx(),
                            center = packetPos
                        )
                    }

                    // Peer Outer Halo
                    drawCircle(
                        color = linkCol.copy(alpha = 0.25f * (if (isSelected) 1.6f else pulse)),
                        radius = (if (isSelected) 22.dp else 15.dp).toPx(),
                        center = nodePos
                    )

                    // Tactical Reticle / Brackets
                    val reticleR = (if (isSelected) 15.dp else 9.dp).toPx()
                    drawCircle(
                        color = linkCol.copy(alpha = 0.85f),
                        radius = reticleR,
                        center = nodePos,
                        style = Stroke(
                            width = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                        )
                    )

                    // Glowing Solid Core
                    drawCircle(
                        color = linkCol,
                        radius = (if (isSelected) 6.5.dp else 5.dp).toPx(),
                        center = nodePos
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 2.dp.toPx(),
                        center = nodePos
                    )

                    // If Selected: Tactical Targeting Lock Brackets
                    if (isSelected) {
                        rotate(reticleAngle, nodePos) {
                            drawCircle(
                                color = GV.Cyan,
                                radius = 22.dp.toPx(),
                                center = nodePos,
                                style = Stroke(
                                    width = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                )
                            )
                        }
                    }

                    // Peer Floating Tag (Name & Distance) with dark backdrop pill
                    drawIntoCanvas { canvas ->
                        val tag = "${p.name.take(8)} · ${p.dist}m"
                        val tagW = labelPaint.measureText(tag)
                        val tagH = labelPaint.textSize
                        val pillLeft = nodePos.x + 8.dp.toPx()
                        val pillTop = nodePos.y - tagH - 2.dp.toPx()
                        val pillRight = pillLeft + tagW + 8.dp.toPx()
                        val pillBottom = nodePos.y + 4.dp.toPx()
                        val cornerR = 3.dp.toPx()

                        canvas.nativeCanvas.drawRoundRect(pillLeft, pillTop, pillRight, pillBottom, cornerR, cornerR, tagBgPaint)
                        canvas.nativeCanvas.drawRoundRect(pillLeft, pillTop, pillRight, pillBottom, cornerR, cornerR, tagBorderPaint)
                        canvas.nativeCanvas.drawText(
                            tag,
                            pillLeft + 4.dp.toPx(),
                            nodePos.y - 1.dp.toPx(),
                            labelPaint
                        )
                    }
                }

                // 8. Central Host Node (YOU)
                drawCircle(
                    color = GV.Cyan.copy(alpha = 0.18f * pulse),
                    radius = 22.dp.toPx() * pulse,
                    center = c
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0xFF00E5FF), GV.Blue), c, 14.dp.toPx()),
                    radius = 10.dp.toPx(),
                    center = c
                )
                drawCircle(
                    color = Color.White,
                    radius = 3.5.dp.toPx(),
                    center = c
                )
            }

            // Tactical Overlay Badges (Top Left & Top Right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Host ID Monospace Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .border(1.dp, GV.Cyan.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(if (isScanning) GV.Green else GV.Cyan))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "HOST: ${hostDevId.takeLast(9)}",
                            style = GVType.Mono.copy(fontSize = 10.sp, color = GV.Cyan, fontWeight = FontWeight.Bold)
                        )
                    }
                }

                // Target Count Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .border(1.dp, GV.Cyan.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        "TARGETS: ${peers.size}",
                        style = GVType.Mono.copy(fontSize = 10.sp, color = if (peers.isNotEmpty()) GV.Green else GV.Mute, fontWeight = FontWeight.Bold)
                    )
                }
            }

            // Bottom Tap Hint
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .border(1.dp, GV.Cyan.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    "TAP ANY NODE TO OPEN DETAILS",
                    style = GVType.Mono.copy(fontSize = 8.5.sp, color = GV.Cyan, fontWeight = FontWeight.Bold)
                )
            }

            // Bottom Legend Bar
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendItem("Connected", GV.Green)
                LegendItem("Relay", GV.Violet)
                LegendItem("Discovered", GV.Cyan)
                LegendItem("Host (You)", GV.Blue)
            }
        }
    }
}

@Composable
private fun LegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(label, style = GVType.Small.copy(fontSize = 11.sp, color = GV.Text.copy(alpha = 0.85f)))
    }
}

@Composable
private fun TacticalPeerInspector(
    peer: Peer,
    onClose: () -> Unit,
    onChat: () -> Unit,
    onCall: () -> Unit,
    onInspect: () -> Unit
) {
    val isConn = peer.connected
    val isRelay = Cap.Relay in peer.caps
    val col = when {
        isConn -> GV.Green
        isRelay -> GV.Violet
        else -> GV.Cyan
    }

    GvCard(glow = col, padding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(name = peer.name, color = peer.color, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(peer.name, style = GVType.H2.copy(fontSize = 16.sp))
                    Spacer(Modifier.width(6.dp))
                    if (peer.verified) {
                        Icon(Icons.Default.VerifiedUser, "Verified", tint = GV.Green, modifier = Modifier.size(16.dp))
                    }
                }
                Text("${peer.devId} · ~${peer.dist} m", style = GVType.Mono.copy(fontSize = 12.sp, color = GV.Mute))
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, "Dismiss", tint = GV.Mute, modifier = Modifier.size(20.dp))
            }
        }

        Spacer(Modifier.height(10.dp))

        // Signal & Hop Telemetry
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.03f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Sensors, null, tint = col, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (isConn) "1-Hop Direct P2P" else if (isRelay) "2-Hop Mesh Relay" else "Discovered in BLE Range",
                    style = GVType.Body.copy(fontSize = 12.sp, color = col, fontWeight = FontWeight.Medium)
                )
            }
            Text(
                "RSSI ${peer.rssi} dBm",
                style = GVType.Mono.copy(fontSize = 11.sp, color = GV.Mute)
            )
        }

        Spacer(Modifier.height(12.dp))

        // Action Buttons Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GvButton(
                text = "Message",
                onClick = onChat,
                modifier = Modifier.weight(1f),
                variant = BtnVariant.Primary,
                icon = Icons.AutoMirrored.Filled.Chat
            )
            if (isConn && Cap.Voice in peer.caps) {
                GvButton(
                    text = "Call",
                    onClick = onCall,
                    modifier = Modifier.weight(1f),
                    variant = BtnVariant.Secondary,
                    icon = Icons.Default.Call
                )
            }
            GvButton(
                text = "Details",
                onClick = onInspect,
                modifier = Modifier.weight(0.9f),
                variant = BtnVariant.Secondary,
                icon = Icons.Default.Info
            )
        }
    }
}

@Composable
private fun HostNodeCard(
    s: GvStore,
    onCopyDevId: () -> Unit
) {
    GvCard(padding = 12.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(GV.Cyan.copy(alpha = 0.15f))
                    .border(1.dp, GV.Cyan.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Security, null, tint = GV.Cyan, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("LOCAL HOST NODE", style = GVType.Mono.copy(fontSize = 9.sp, color = GV.Cyan, fontWeight = FontWeight.Bold))
                Text(s.profile.name.ifEmpty { "Guardian Host" }, style = GVType.Body.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp))
            }
            // Copy Dev ID button
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onCopyDevId)
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(1.dp, GV.Cyan.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.profile.devId, style = GVType.Mono.copy(fontSize = 10.5.sp, color = GV.Text))
                    Spacer(Modifier.width(5.dp))
                    Icon(Icons.Default.ContentCopy, "Copy", tint = GV.Cyan, modifier = Modifier.size(12.dp))
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Hardware Radio Status Sub-row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HostRadioPill(
                label = "BLE 5.2",
                active = s.bt,
                activeDesc = "Adv Ch 37-39",
                inactiveDesc = "Radio Off",
                modifier = Modifier.weight(1f)
            )
            HostRadioPill(
                label = "Wi-Fi Direct",
                active = s.wifi,
                activeDesc = "P2P Ready",
                inactiveDesc = "Wi-Fi Off",
                modifier = Modifier.weight(1f)
            )
            HostRadioPill(
                label = "Mesh Relay",
                active = s.relay.enabled,
                activeDesc = "Forwarding On",
                inactiveDesc = "Disabled",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun HostRadioPill(
    label: String,
    active: Boolean,
    activeDesc: String,
    inactiveDesc: String,
    modifier: Modifier = Modifier
) {
    val col = if (active) GV.Green else GV.Amber
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0F1724), Color(0xFF080D14))
                )
            )
            .border(1.dp, if (active) GV.Green.copy(alpha = 0.35f) else GV.Amber.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(col))
            Spacer(Modifier.width(4.dp))
            Text(label, style = GVType.Mono.copy(fontSize = 9.2.sp, fontWeight = FontWeight.Bold, color = GV.Text))
        }
        Spacer(Modifier.height(2.dp))
        Text(
            if (active) activeDesc else inactiveDesc,
            style = GVType.Small.copy(fontSize = 8.5.sp, color = if (active) GV.Mute else col),
            maxLines = 1
        )
    }
}

@Composable
private fun TopologyFilterChip(
    text: String,
    isSelected: Boolean,
    tone: Tone = Tone.Cyan,
    onClick: () -> Unit
) {
    val col = tone.color
    val bg = if (isSelected) col.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.03f)
    val border = if (isSelected) col.copy(alpha = 0.5f) else GV.Line

    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text,
            style = GVType.Mono.copy(
                fontSize = 10.5.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) col else GV.Mute
            )
        )
    }
}

@Composable
private fun TacticalPeerRow(
    peer: Peer,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onChat: () -> Unit,
    onInspect: () -> Unit
) {
    val isConn = peer.connected
    val isRelay = Cap.Relay in peer.caps
    val col = when {
        isConn -> GV.Green
        isRelay -> GV.Violet
        else -> GV.Cyan
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
            .background(if (isSelected) col.copy(alpha = 0.08f) else Color.Transparent)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(name = peer.name, color = peer.color, size = 34.dp)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    peer.name,
                    style = GVType.Body.copy(fontWeight = FontWeight.SemiBold, color = GV.Text, fontSize = 14.sp)
                )
                Spacer(Modifier.width(6.dp))
                if (isConn) {
                    Chip("1 Hop", Tone.Green, dot = true)
                } else if (isRelay) {
                    Chip("Relay", Tone.Violet, dot = true)
                }
            }
            Text(
                "${peer.devId} · ~${peer.dist} m · ${peer.rssi} dBm",
                style = GVType.Small.copy(color = GV.Mute, fontSize = 11.sp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconBtn(
                icon = Icons.AutoMirrored.Filled.Chat,
                label = "Message",
                onClick = onChat,
                tint = GV.Cyan
            )
            IconBtn(
                icon = Icons.Default.ChevronRight,
                label = "Details",
                onClick = onInspect,
                tint = GV.Mute
            )
        }
    }
}

@Composable
private fun MeshStandbyCard(
    isDiscovering: Boolean,
    onStartDiscovery: () -> Unit,
    onLearnMore: () -> Unit
) {
    GvCard(glow = GV.Cyan, padding = 13.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(GV.Cyan.copy(alpha = 0.12f))
                    .border(1.dp, GV.Cyan.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Hub, null, tint = GV.Cyan, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Autonomous Mesh Standby", style = GVType.H2.copy(fontSize = 15.sp))
                Text(
                    "Broadcasting beacon on BLE channels 37, 38 & 39",
                    style = GVType.Small.copy(color = GV.Mute, fontSize = 11.sp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Text(
            "Your device is ready to connect with nearby GuardVarX peers without mobile signal or internet. As soon as another phone runs the app within ~100m, they will appear dynamically on the topology map above.",
            style = GVType.Body.copy(color = GV.Text.copy(alpha = 0.85f), fontSize = 12.sp)
        )

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GvButton(
                text = "Find Nearby Devices",
                onClick = onStartDiscovery,
                modifier = Modifier.weight(1.2f),
                icon = Icons.Default.NearMe
            )
            GvButton(
                text = "Mesh Protocol",
                onClick = onLearnMore,
                modifier = Modifier.weight(0.9f),
                variant = BtnVariant.Secondary,
                icon = Icons.Default.Info
            )
        }
    }
}

@Composable
private fun MeshArchitectureDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GV.Surface2,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Hub, null, tint = GV.Cyan, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text("GuardVarX Mesh Architecture", style = GVType.H2.copy(fontSize = 18.sp))
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MeshArchitecturePoint(
                    icon = Icons.Default.CellTower,
                    title = "Zero Infrastructure",
                    desc = "Does not require cellular networks, Wi-Fi routers, or central cloud servers. Communication is 100% peer-to-peer."
                )
                MeshArchitecturePoint(
                    icon = Icons.Default.Bluetooth,
                    title = "BLE 5.2 + Wi-Fi Direct",
                    desc = "Bluetooth Low Energy runs continuous low-power discovery, while Wi-Fi Direct is activated on-demand for HD audio calls."
                )
                MeshArchitecturePoint(
                    icon = Icons.AutoMirrored.Filled.AltRoute,
                    title = "Store & Forward Relays",
                    desc = "Messages and SOS alerts hop through intermediate nodes (up to 4 hops) to reach devices outside your direct physical range."
                )
                MeshArchitecturePoint(
                    icon = Icons.Default.Security,
                    title = "End-to-End Encryption",
                    desc = "Every packet is signed and encrypted with on-device cryptographic keys. Intermediary relay nodes cannot read your messages."
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Got it", color = GV.Cyan, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun MeshArchitecturePoint(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(GV.Cyan.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = GV.Cyan, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = GVType.Body.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp))
            Text(desc, style = GVType.Small.copy(fontSize = 11.sp, color = GV.Mute))
        }
    }
}
