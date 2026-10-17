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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardvarx.app.core.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.guardvarx.app.data.Cap
import com.guardvarx.app.data.GvStore
import com.guardvarx.app.data.Perm

@Composable
fun Home(s: GvStore) {
    val connected = s.peers.count { it.connected }
    val ready = s.bt && s.perms["nearby"] == Perm.Granted
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val greeting = when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }

    // Top Header Bar
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Logo(34.dp)
        Column(
            Modifier
                .weight(1f)
                .padding(start = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(greeting, style = GVType.Small.copy(fontSize = 11.sp, color = GV.Mute))
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (ready) GV.Green else GV.Amber)
                )
            }
            Text(
                s.profile.name.ifEmpty { "Guardian" },
                style = GVType.H2.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
            )
        }
        // Micro diagnostic status pill
        Box(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.04f))
                .border(1.dp, GV.Line, RoundedCornerShape(10.dp))
                .clickable { s.go("diagnostics") }
                .padding(horizontal = 9.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.MonitorHeart,
                    contentDescription = "Diagnostics",
                    tint = GV.Cyan,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "DIAG",
                    fontFamily = GVFonts.Mono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = GV.Cyan
                )
            }
        }
    }

    Body(bottomPad = 100.dp) {
        // Tactical Glassmorphic Hero HUD Card
        val glowColor = if (ready) GV.Green else GV.Amber
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFF131826),
                            Color(0xFF0C0E14)
                        )
                    )
                )
                .border(
                    BorderStroke(
                        1.dp,
                        Brush.linearGradient(
                            listOf(
                                glowColor.copy(alpha = 0.40f),
                                Color(0x14FFFFFF)
                            )
                        )
                    ),
                    RoundedCornerShape(18.dp)
                )
                .padding(14.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Tactical Status Badge
                Row(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(glowColor.copy(alpha = 0.12f))
                        .border(1.dp, glowColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(glowColor))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (ready) "MESH ONLINE" else "ACTION REQUIRED",
                        color = glowColor,
                        fontFamily = GVFonts.Mono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Security Protocol Badge
                Row(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.04f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Lock,
                        null,
                        tint = GV.Mute,
                        modifier = Modifier.size(10.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        "AES-256-GCM",
                        style = GVType.Mono.copy(fontSize = 9.sp, color = GV.Mute)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                if (ready) "Reachable Offline via BLE Mesh" else "Configure Local Mesh Permissions",
                fontFamily = GVFonts.Display,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = GV.Text
            )
            Text(
                if (ready) "Local P2P radio active. Direct encrypted mesh routing." else "Bluetooth & nearby scan access required for offline discovery.",
                style = GVType.Small.copy(fontSize = 11.5.sp, lineHeight = 15.sp, color = GV.Mute),
                modifier = Modifier.padding(top = 2.dp)
            )

            Spacer(Modifier.height(12.dp))

            // 3 Compact Tactical Stat Capsules
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CompactStatPill("${s.peers.size}", "Discovered", GV.Cyan, Modifier.weight(1f))
                CompactStatPill("$connected", "Connected", GV.Green, Modifier.weight(1f))
                CompactStatPill("${s.peers.count { Cap.Relay in it.caps }}", "Relays", GV.Violet, Modifier.weight(1f))
            }

            Spacer(Modifier.height(12.dp))

            // Compact Action Button
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (ready) GV.Surface2 else GV.Blue)
                    .border(1.dp, if (ready) GV.Line else Color.Transparent, RoundedCornerShape(10.dp))
                    .clickable { s.go(if (ready) "connectivity" else "permissions") },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    if (ready) Icons.Default.SettingsInputAntenna else Icons.Default.CheckCircle,
                    null,
                    tint = if (ready) GV.Cyan else Color.White,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (ready) "Connectivity & Transports" else "Fix Nearby Setup",
                    fontFamily = GVFonts.Body,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (ready) GV.Text else Color.White
                )
            }
        }

        // Ultra-Premium Dark Red Emergency Distress Beacon Bar
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF2C050E),
                            Color(0xFF150307),
                            Color(0xFF0C0204)
                        )
                    )
                )
                .border(
                    1.dp,
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF8B0018).copy(alpha = 0.7f),
                            Color(0xFF4A020B).copy(alpha = 0.35f)
                        )
                    ),
                    RoundedCornerShape(14.dp)
                )
                .clickable { s.go("sos") }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .shadow(8.dp, CircleShape, spotColor = Color(0xFF8B0018))
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                Color(0xFFA80E26),
                                Color(0xFF5A0310)
                            )
                        )
                    )
                    .border(
                        1.2.dp,
                        Brush.sweepGradient(
                            listOf(
                                Color(0xFFFF3B5C),
                                Color(0xFF4A020B),
                                Color(0xFFFF3B5C)
                            )
                        ),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "SOS",
                    fontFamily = GVFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 1.2.sp,
                    color = Color.White
                )
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            ) {
                Text(
                    "Emergency Distress Beacon",
                    fontFamily = GVFonts.Body,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Text(
                    "Broadcast immediate high-priority alert",
                    style = GVType.Small.copy(fontSize = 10.5.sp, color = Color(0xFFA88B92))
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                null,
                tint = Color(0xFFFF3B5C),
                modifier = Modifier.size(18.dp)
            )
        }

        // Quick Navigation Tiles - 2 columns, compact horizontal cards
        val tiles = listOf(
            Tile("nearby", Icons.Default.Radar, "Nearby", if (s.discovering) "Scanning..." else "${s.peers.size} devices", GV.Cyan),
            Tile("network", Icons.Default.Hub, "Guard Network", "Topology", GV.Blue),
            Tile("community", Icons.Default.Groups, "Community", "${s.groups.size} local group", GV.Violet),
            Tile("safety", Icons.Default.VerifiedUser, "Safety tools", "Safe Walk", GV.Green),
            Tile("map", Icons.Default.Map, "Safety Radar", "Local map", GV.Amber),
            Tile("conversations", Icons.Default.Bolt, "Messages", "Offline chats", GV.Blue),
        )

        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { t ->
                    CompactNavTile(
                        tile = t,
                        modifier = Modifier.weight(1f),
                        onClick = { s.go(t.id) }
                    )
                }
            }
        }

        // Recent Activity Section
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "RECENT LOCAL ACTIVITY",
                style = GVType.Mono.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp, color = GV.Mute),
                modifier = Modifier.weight(1f)
            )
            Text(
                "${s.activity.size} events",
                style = GVType.Mono.copy(fontSize = 9.5.sp, color = GV.Mute.copy(alpha = 0.7f))
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(GV.Surface)
                .border(1.dp, GV.Line, RoundedCornerShape(14.dp))
        ) {
            if (s.activity.isEmpty()) {
                Text(
                    "No recent local mesh activity recorded",
                    fontSize = 11.5.sp,
                    color = GV.Mute,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                )
            } else {
                s.activity.take(4).forEachIndexed { idx, a ->
                    if (idx > 0) HorizontalDivider(color = GV.Line, thickness = 0.5.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(a.tone.color)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            a.text,
                            fontFamily = GVFonts.Body,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = GV.Text,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            a.t,
                            fontFamily = GVFonts.Mono,
                            fontSize = 10.sp,
                            color = GV.Mute
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactStatPill(n: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.035f))
            .border(1.dp, GV.Line, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            n,
            color = color,
            fontFamily = GVFonts.Mono,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
        Text(
            label,
            fontFamily = GVFonts.Body,
            fontSize = 9.5.sp,
            color = GV.Mute
        )
    }
}

@Composable
private fun CompactNavTile(tile: Tile, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(GV.Surface2.copy(alpha = 0.7f), GV.Surface)))
            .border(1.dp, GV.Line, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(tile.c.copy(alpha = 0.12f))
                .border(1.dp, tile.c.copy(alpha = 0.25f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(tile.icon, null, tint = tile.c, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                tile.t,
                fontFamily = GVFonts.Body,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = GV.Text,
                maxLines = 1
            )
            Text(
                tile.s,
                fontFamily = GVFonts.Body,
                fontSize = 10.sp,
                color = GV.Mute,
                maxLines = 1
            )
        }
    }
}

private data class Tile(val id: String, val icon: ImageVector, val t: String, val s: String, val c: Color)

@Composable
fun Connectivity(s: GvStore) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var checking by remember { mutableStateOf(false) }
    val conn = s.peers.firstOrNull { it.connected }
    val nearbyOk = s.perms["nearby"] == Perm.Granted
    Header("Connectivity", "Local transports", onBack = { s.back() })
    Body {
        if (!s.bt) Notice(Tone.Red, "Bluetooth is off", "Nearby discovery cannot run without Bluetooth.", "Turn on Bluetooth") { s.requestEnableBluetooth(context) }
        ListGroup {
            ListRow("Bluetooth LE", if (s.bt) "On · advertising" else "Off", Icons.Default.Bluetooth, if (s.bt) Tone.Blue else Tone.Red,
                right = {
                    Chip(if (s.bt) "On" else "Off", if (s.bt) Tone.Green else Tone.Red, dot = true) {
                        if (!s.bt) s.requestEnableBluetooth(context) else s.openBluetoothSettings(context)
                    }
                })
            ListRow("Wi-Fi Direct", if (s.wifi) "Available · high-bandwidth calls" else "Off · calls unavailable", Icons.Default.Wifi, if (s.wifi) Tone.Cyan else Tone.Amber,
                right = {
                    Chip(if (s.wifi) "On" else "Off", if (s.wifi) Tone.Green else Tone.Amber, dot = true) {
                        s.openWifiSettings(context)
                    }
                })
            ListRow("Nearby discovery", if (s.discovering) "Discovering..." else "Stopped", Icons.Default.Radar, Tone.Cyan)
            ListRow("Permissions", if (nearbyOk) "Nearby devices allowed" else "Nearby devices not allowed", Icons.Default.Shield, if (nearbyOk) Tone.Green else Tone.Amber) { s.go("permissions") }
        }
        Section("Current local connection")
        if (conn == null) Text("No active connection.", style = GVType.Small)
        else ListGroup { ListRow(conn.name, "${conn.devId} · ~${conn.dist} m", leading = { Avatar(conn.name, conn.color, photoUri = conn.photoUri) }) { s.go("connection", mapOf("id" to conn.id)) } }
        if (!nearbyOk) Text("Start discovery requires nearby-device permission.", style = GVType.Small)
        GvButton(if (s.discovering) "Stop discovery" else "Start discovery", {
            if (s.discovering) { s.stopDiscoveryPhase2(); s.notify("Discovery stopped") } else s.startDiscoveryPhase2()
        }, enabled = s.bt && nearbyOk)
        ButtonRow {
            GvButton(if (checking) "Checking..." else "Refresh status", {
                checking = true
                s.syncHardwareStates(context)
                s.later(800) { checking = false; s.notify("Hardware status updated", Tone.Green) }
            }, Modifier.weight(1f), BtnVariant.Secondary, enabled = !checking)
            GvButton("Android settings", { s.openAppSettings(context) }, Modifier.weight(1f), BtnVariant.Secondary)
        }
    }
}



@Composable
fun SafetyMap(s: GvStore) {
    var selected by remember { mutableStateOf<String?>(null) }
    Header("Safety Radar", "Offline schematic radar", onBack = { s.back() })
    Body {
        val shown = s.peers
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            RadarScope(shown, scanning = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp), onPeer = { s.go("device", mapOf("id" to it.id)) })
            Column(Modifier.align(Alignment.BottomEnd).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                IconBtn(Icons.Default.MyLocation, "Your location", { s.notify("Map recentered") })
                IconBtn(Icons.Default.Refresh, "Rotate map", { s.notify("Map recentered") })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Peer with signal", Tone.Cyan, true); Chip("Mesh link", Tone.Green, true) }
        ListGroup {
            shown.forEach { p ->
                ListRow(p.name, "~${p.dist} m", leading = { Avatar(p.name, p.color, 32.dp, photoUri = p.photoUri) }, right = { Text("Details", color = GV.Cyan, fontSize = 13.sp) }) { selected = p.id; s.go("device", mapOf("id" to p.id)) }
            }
        }
    }
}

@Composable
fun SafetyHub(s: GvStore) {
    Header("Safety tools", onBack = { s.back() })
    Body {
        ListGroup {
            ListRow("Safe Walk", if (s.walk.active) "Session active" else "Timed check-ins while you travel", Icons.AutoMirrored.Filled.DirectionsWalk, Tone.Green) { s.go("safewalk") }
            ListRow("Safety check-in", "Tell trusted peers you are OK", Icons.Default.CheckCircle, Tone.Cyan) { s.go("checkin") }
            ListRow("Trusted contacts", "Peers who receive your check-ins", Icons.Default.VerifiedUser, Tone.Blue) { s.go("trusted") }
            ListRow("Safety Radar", "Local map and nearby markers", Icons.Default.Map, Tone.Amber) { s.go("map") }
            ListRow("SOS history", "Past emergency events", Icons.Default.History, Tone.Red) { s.go("sosHistory") }
        }
    }
}
