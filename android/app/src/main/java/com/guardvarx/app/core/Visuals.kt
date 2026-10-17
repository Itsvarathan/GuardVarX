package com.guardvarx.app.core

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import com.guardvarx.app.data.Cap
import com.guardvarx.app.data.Peer
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Cyan mesh shield drawn from the web prototype SVG (viewBox 64×64). */
@Composable
fun Logo(size: Dp = 40.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width / 64f
        val gradient = Brush.linearGradient(listOf(GV.Cyan, GV.Blue))
        val shield = Path().apply {
            moveTo(32 * s, 4 * s); lineTo(56 * s, 14 * s); lineTo(56 * s, 32 * s)
            cubicTo(56 * s, 46 * s, 45 * s, 56 * s, 32 * s, 60 * s)
            cubicTo(19 * s, 56 * s, 8 * s, 46 * s, 8 * s, 32 * s)
            lineTo(8 * s, 14 * s); close()
        }
        drawPath(shield, gradient, alpha = 0.15f)
        drawPath(shield, gradient, style = Stroke(2.5f * s))
        val a = Offset(32 * s, 22 * s)
        val b = Offset(20 * s, 38 * s)
        val c = Offset(44 * s, 38 * s)
        drawLine(GV.Cyan, a, b, 2f * s)
        drawLine(GV.Cyan, b, c, 2f * s)
        drawLine(GV.Cyan, c, a, 2f * s)
        drawCircle(GV.Cyan, 4f * s, a)
        drawCircle(GV.Blue, 4f * s, b)
        drawCircle(GV.Blue, 4f * s, c)
        drawCircle(GV.Red, 3f * s, Offset(32 * s, 33 * s))
    }
}

data class NavTab(val id: String, val label: String, val icon: ImageVector)
val NAV_TABS = listOf(
    NavTab("home", "Home", Icons.Filled.Home), NavTab("nearby", "Nearby", Icons.Filled.Radar),
    NavTab("community", "Community", Icons.Filled.Groups), NavTab("profile", "Profile", Icons.Filled.Person),
)

/** Floating glass nav bar with a centre notch cradling the raised SOS button. */
@Composable
fun GvBottomNav(active: String, onTab: (String) -> Unit, onSos: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 8.dp).height(84.dp)) {
        Canvas(Modifier.fillMaxWidth().height(60.dp).align(Alignment.BottomCenter)) {
            val w = size.width; val h = size.height; val r = 20.dp.toPx()
            val cx = w / 2; val notchR = 33.dp.toPx()
            val p = Path().apply {
                moveTo(r, 0f)
                lineTo(cx - notchR - 12.dp.toPx(), 0f)
                cubicTo(cx - notchR, 0f, cx - notchR, notchR * 0.9f, cx, notchR * 0.9f)
                cubicTo(cx + notchR, notchR * 0.9f, cx + notchR, 0f, cx + notchR + 12.dp.toPx(), 0f)
                lineTo(w - r, 0f); quadraticTo(w, 0f, w, r)
                lineTo(w, h - r); quadraticTo(w, h, w - r, h)
                lineTo(r, h); quadraticTo(0f, h, 0f, h - r)
                lineTo(0f, r); quadraticTo(0f, 0f, r, 0f); close()
            }
            drawPath(p, Brush.verticalGradient(listOf(Color(0xD11E2638), Color(0xE60E121B))))
            drawPath(p, GV.Cyan.copy(alpha = 0.22f), style = Stroke(1.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth().height(60.dp).align(Alignment.BottomCenter), verticalAlignment = Alignment.CenterVertically) {
            NAV_TABS.take(2).forEach { TabItem(it, active == it.id, Modifier.weight(1f)) { onTab(it.id) } }
            Spacer(Modifier.width(72.dp))
            NAV_TABS.drop(2).forEach { TabItem(it, active == it.id, Modifier.weight(1f)) { onTab(it.id) } }
        }
        val inf = rememberInfiniteTransition(label = "bottomSosPulse")
        val haloScale by inf.animateFloat(
            initialValue = 1f,
            targetValue = 1.15f,
            animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "haloScale"
        )
        val haloAlpha by inf.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.75f,
            animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "haloAlpha"
        )

        // Pulsing Dark Red Halo
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .size(54.dp)
                .graphicsLayer {
                    scaleX = haloScale
                    scaleY = haloScale
                    alpha = haloAlpha
                }
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF8B0018).copy(alpha = 0.55f), Color.Transparent)))
        )

        // Ultra-Premium Dark Red SOS Core Button
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .size(52.dp)
                .shadow(16.dp, CircleShape, spotColor = Color(0xFF8B0018), ambientColor = Color(0xFF4A000D))
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            Color(0xFFA80E26), // Luminous crimson center
                            Color(0xFF6B0616), // Deep rich dark ruby
                            Color(0xFF38020A)  // Dark volcanic wine edge
                        )
                    )
                )
                .border(
                    1.5.dp,
                    Brush.sweepGradient(
                        listOf(
                            Color(0xFFFF3B5C),
                            Color(0xFF4A020B),
                            Color(0xFFFF3B5C)
                        )
                    ),
                    CircleShape
                )
                .clickable(onClick = onSos),
            contentAlignment = Alignment.Center,
        ) {
            // Subtle top highlight reflection
            Box(
                Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.16f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Text(
                "SOS",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = GVFonts.Display,
                fontSize = 14.sp,
                letterSpacing = 2.sp
            )
        }
    }
}

@Composable
private fun TabItem(t: NavTab, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(CircleShape).clickable(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(t.icon, t.label, tint = if (active) GV.Cyan else GV.Mute, modifier = Modifier.size(19.dp))
        Text(t.label, fontFamily = GVFonts.Body, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, fontSize = 9.5.sp, color = if (active) GV.Text else GV.Mute.copy(alpha = 0.6f))
        Box(Modifier.padding(top = 2.dp).size(3.5.dp).clip(CircleShape).background(if (active) GV.Cyan else Color.Transparent))
    }
}

/**
 * Ultra-Premium High-Tech Tactical Radar Scope.
 * Features:
 * - Interactive tap detection on detected peers (invokes onPeer callback)
 * - Azimuth compass ticks with cardinal heading markers (N, E, S, W)
 * - Concentric range rings with distance telemetry markers (25M, 50M, 75M, 100M)
 * - Rotating phosphor sweep beam with laser head & trail
 * - Expanding sonar ping wave ripple
 * - Connected data link lines with animated flowing packet particles
 * - High-tech targeting brackets, pulsing aura, and floating peer labels
 */
@Composable
fun RadarScope(
    peers: List<Peer>,
    scanning: Boolean,
    modifier: Modifier = Modifier,
    maxRange: Int = 100,
    selectedPeerId: String? = null,
    onPeer: (Peer) -> Unit = {}
) {
    val inf = rememberInfiniteTransition(label = "radarAnim")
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

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Tactical Micro-HUD Bar (100% visible, zero clipping)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Live Status Pill
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF09121E).copy(alpha = 0.95f))
                    .border(1.dp, if (scanning) GV.Green.copy(alpha = 0.45f) else GV.Cyan.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (scanning) GV.Green else GV.Cyan)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (scanning) "SCANNING 360°" else "MESH STANDBY",
                        style = GVType.Mono.copy(
                            fontSize = 11.sp,
                            color = if (scanning) GV.Green else GV.Cyan,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            // Target Count Pill
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF09121E).copy(alpha = 0.95f))
                    .border(1.dp, GV.Cyan.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    "TARGETS: ${peers.size} NODES",
                    style = GVType.Mono.copy(
                        fontSize = 11.sp,
                        color = if (peers.isNotEmpty()) GV.Green else GV.Mute,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Center Radar Circular Scope
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(CircleShape)
                .border(
                    1.5.dp,
                    Brush.sweepGradient(listOf(GV.Cyan.copy(alpha = 0.6f), Color(0x1800E5FF), GV.Cyan.copy(alpha = 0.6f))),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(peers) {
                    detectTapGestures { tapOffset ->
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val rMax = (minOf(size.width, size.height) / 2f) * 0.82f
                        var touchedPeer: Peer? = null
                        var minDist = Float.MAX_VALUE

                        peers.forEachIndexed { i, p ->
                            val angleDeg = (i * 360.0 / peers.size.coerceAtLeast(1) - 90.0)
                            val a = Math.toRadians(angleDeg)
                            val d = rMax * (p.dist.coerceIn(10, maxRange) / maxRange.toFloat()).coerceAtLeast(0.30f)
                            val nodePos = Offset(c.x + (d * cos(a)).toFloat(), c.y + (d * sin(a)).toFloat())

                            val dx = tapOffset.x - nodePos.x
                            val dy = tapOffset.y - nodePos.y
                            val dist = sqrt((dx * dx + dy * dy).toDouble()).toFloat()

                            if (dist <= 42.dp.toPx() && dist < minDist) {
                                minDist = dist
                                touchedPeer = p
                            }
                        }

                        touchedPeer?.let { onPeer(it) }
                    }
                }
        ) {
            val c = center
            val w = size.width
            val h = size.height
            val R = (minOf(w, h) / 2f) * 0.82f

            // 1. Deep Cyber Radial Background
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFF0F1E2E), Color(0xFF070C14), Color(0xFF030508)),
                    c,
                    R * 1.15f
                ),
                radius = R * 1.15f,
                center = c
            )

            // 2. Azimuth Compass Rim Ticks (every 30°) & Cardinal Markers (N, E, S, W)
            for (deg in 0 until 360 step 30) {
                val rad = Math.toRadians(deg.toDouble())
                val isCardinal = deg % 90 == 0
                val tickInner = if (isCardinal) R * 0.95f else R * 0.99f
                val tickOuter = R * 1.05f
                val pStart = Offset(c.x + (tickInner * cos(rad)).toFloat(), c.y + (tickInner * sin(rad)).toFloat())
                val pEnd = Offset(c.x + (tickOuter * cos(rad)).toFloat(), c.y + (tickOuter * sin(rad)).toFloat())

                drawLine(
                    color = if (isCardinal) GV.Cyan else GV.Cyan.copy(alpha = 0.25f),
                    start = pStart,
                    end = pEnd,
                    strokeWidth = if (isCardinal) 2.dp.toPx() else 1.dp.toPx()
                )
            }

            // 3. Concentric Range Rings (25m, 50m, 75m, 100m)
            for (i in 1..4) {
                val ringR = R * (i / 4f)
                drawCircle(
                    color = GV.Cyan.copy(alpha = if (i == 4) 0.18f else 0.08f),
                    radius = ringR,
                    center = c,
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                )
            }

            // 4. Tactical Crosshairs (Horizontal, Vertical, & 45° Diagonals)
            drawLine(
                color = GV.Cyan.copy(alpha = 0.09f),
                start = Offset(c.x - R, c.y),
                end = Offset(c.x + R, c.y),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = GV.Cyan.copy(alpha = 0.09f),
                start = Offset(c.x, c.y - R),
                end = Offset(c.x, c.y + R),
                strokeWidth = 1.dp.toPx()
            )

            // 5. Expanding Sonar Wave Ping
            if (scanning) {
                val waveRadius = R * sonarWave
                val waveAlpha = (1f - sonarWave) * 0.35f
                drawCircle(
                    color = GV.Cyan.copy(alpha = waveAlpha),
                    radius = waveRadius,
                    center = c,
                    style = Stroke(width = 1.8.dp.toPx())
                )
            }

            // 6. Rotating Phosphor Sweep Beam
            if (scanning || peers.isEmpty()) {
                rotate(sweepAngle, c) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(Color.Transparent, Color.Transparent, GV.Cyan.copy(alpha = 0.26f)),
                            c
                        ),
                        startAngle = -55f,
                        sweepAngle = 55f,
                        useCenter = true,
                        topLeft = Offset(c.x - R, c.y - R),
                        size = Size(R * 2, R * 2)
                    )
                    // Razor-sharp leading line
                    drawLine(
                        color = GV.Cyan.copy(alpha = 0.85f),
                        start = c,
                        end = Offset(c.x + R, c.y),
                        strokeWidth = 1.8.dp.toPx()
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 2.5.dp.toPx(),
                        center = Offset(c.x + R, c.y)
                    )
                }
            }

            // 7. Tactical Paints for HUD and Typography
            val textPaint = android.graphics.Paint().apply {
                color = android.graphics.Color.argb(235, 245, 247, 255)
                textSize = 9.sp.toPx()
                typeface = android.graphics.Typeface.MONOSPACE
                isAntiAlias = true
            }

            val rangeLabelPaint = android.graphics.Paint().apply {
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

            // Draw Compass Cardinal Letters (N, E, S, W) & Range Labels
            drawIntoCanvas { canvas ->
                // Cardinal Headings
                canvas.nativeCanvas.drawText("N", c.x, c.y - R * 1.05f - 2.dp.toPx(), northPaint)
                canvas.nativeCanvas.drawText("S", c.x, c.y + R * 1.05f + 8.dp.toPx(), cardinalPaint)
                canvas.nativeCanvas.drawText("E", c.x + R * 1.05f + 6.dp.toPx(), c.y + 3.dp.toPx(), cardinalPaint)
                canvas.nativeCanvas.drawText("W", c.x - R * 1.05f - 6.dp.toPx(), c.y + 3.dp.toPx(), cardinalPaint)

                // Range Labels along Axis
                for (i in 1..4) {
                    val ringR = R * (i / 4f)
                    canvas.nativeCanvas.drawText(
                        "${(i * maxRange) / 4}m",
                        c.x + 5.dp.toPx(),
                        c.y - ringR + 3.dp.toPx(),
                        rangeLabelPaint
                    )
                }
            }

            peers.forEachIndexed { i, p ->
                val angleDeg = (i * 360.0 / peers.size.coerceAtLeast(1) - 90.0)
                val a = Math.toRadians(angleDeg)
                val d = R * (p.dist.coerceIn(10, maxRange) / maxRange.toFloat()).coerceAtLeast(0.30f)
                val nodePos = Offset(c.x + (d * cos(a)).toFloat(), c.y + (d * sin(a)).toFloat())

                val isConnected = p.connected
                val isRelay = Cap.Relay in p.caps
                val isSelected = p.id == selectedPeerId

                val col = when {
                    isConnected -> GV.Green
                    isRelay -> GV.Violet
                    else -> p.color
                }

                // Connection Link Line to Host
                drawLine(
                    color = col.copy(alpha = if (isConnected) 0.6f else 0.2f),
                    start = c,
                    end = nodePos,
                    strokeWidth = if (isConnected) 2.dp.toPx() else 1.dp.toPx(),
                    pathEffect = if (isConnected) null else PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )

                // Animated Data Packet Particle along connection line
                if (isConnected || isRelay) {
                    val packetT = (packetProgress + (i * 0.33f)) % 1f
                    val packetPos = Offset(
                        c.x + (nodePos.x - c.x) * packetT,
                        c.y + (nodePos.y - c.y) * packetT
                    )
                    drawCircle(
                        color = col,
                        radius = 2.5.dp.toPx(),
                        center = packetPos
                    )
                }

                // Outer Pulsing Target Halo
                drawCircle(
                    color = col.copy(alpha = 0.25f * (if (isSelected) 1.6f else pulse)),
                    radius = (if (isSelected) 22.dp else 15.dp).toPx(),
                    center = nodePos
                )

                // Tactical Reticle / Brackets around Target
                val reticleR = (if (isSelected) 14.dp else 9.dp).toPx()
                drawCircle(
                    color = col.copy(alpha = 0.8f),
                    radius = reticleR,
                    center = nodePos,
                    style = Stroke(
                        width = 1.2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                    )
                )

                // Glowing Solid Core
                drawCircle(
                    color = col,
                    radius = (if (isSelected) 6.dp else 4.5.dp).toPx(),
                    center = nodePos
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.dp.toPx(),
                    center = nodePos
                )

                // Micro-HUD Peer Label Tag with sleek dark backdrop pill
                drawIntoCanvas { canvas ->
                    val tag = "${p.name.take(8)} · ${p.dist}m"
                    val tagW = textPaint.measureText(tag)
                    val tagH = textPaint.textSize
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
                        textPaint
                    )
                }
            }

            // 8. Central Host Node (YOU)
            // Host Pulse Halo
            drawCircle(
                color = GV.Cyan.copy(alpha = 0.18f * pulse),
                radius = 22.dp.toPx() * pulse,
                center = c
            )
            // Host Radial Core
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
    }

    Spacer(Modifier.height(8.dp))

        // Bottom Tap Action Prompt (100% visible, zero clipping, crystal clear)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF09121E).copy(alpha = 0.95f))
                .border(1.dp, GV.Cyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.TouchApp,
                    contentDescription = null,
                    tint = GV.Cyan,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "TAP ANY NODE TO OPEN DETAILS",
                    style = GVType.Mono.copy(
                        fontSize = 10.5.sp,
                        color = GV.Cyan,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                )
            }
        }
    }
}
