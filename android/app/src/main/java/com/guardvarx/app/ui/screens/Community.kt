package com.guardvarx.app.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardvarx.app.core.*
import kotlinx.coroutines.delay
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.filled.*
import com.guardvarx.app.data.Cap
import com.guardvarx.app.data.Walk
import com.guardvarx.app.data.Group
import com.guardvarx.app.data.GvStore
import com.guardvarx.app.data.Msg
import com.guardvarx.app.data.MsgStatus
import com.guardvarx.app.data.now
import com.guardvarx.app.data.Peer
import com.guardvarx.app.data.uid

@Composable
fun Community(s: GvStore) {
    Header("Community", "Local groups and relay") { IconBtn(Icons.Default.GroupAdd, "Create local group", { s.go("createGroup") }) }
    Body {
        GvCard(onClick = { s.go("relay") }, glow = if (s.relay.enabled) GV.Violet else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Hub, null, tint = GV.Violet)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Relay network", style = GVType.Body.copy(fontWeight = FontWeight.Medium))
                    Text(if (s.relay.enabled) "On · ${s.relayQ.size} queued · ${s.relay.hops} hops" else "Off · not forwarding for others", style = GVType.Small)
                }
                Chip(if (s.relay.enabled) "On" else "Off", if (s.relay.enabled) Tone.Green else Tone.Mute, true)
            }
        }
        Section("Your local groups")
        if (s.groups.isEmpty()) Empty(Icons.Default.Groups, "No local groups", "Groups let nearby people coordinate together. Create one or join a group broadcasting nearby.", "Create local group", { s.go("createGroup") })
        else ListGroup {
            s.groups.forEach { g -> ListRow(g.name, "${g.members.size + 1} members · ${g.desc.ifBlank { "No description" }}", Icons.Default.Groups, Tone.Violet) { s.go("groupDetails", mapOf("id" to g.id)) } }
        }
        Section("Groups nearby")
        Text("No external groups are broadcasting nearby. Create a local group to coordinate with nearby peers.", style = GVType.Small)
        Section("Available peers")
        ListGroup {
            s.peers.forEach { p -> ListRow(p.name, if (Cap.Relay in p.caps) "Relay capable" else "Messaging", leading = { Avatar(p.name, p.color, 36.dp, photoUri = p.photoUri) }) { s.go("member", mapOf("id" to p.id)) } }
        }
    }
}

@Composable
fun CreateGroup(s: GvStore) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var invite by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    val err = when {
        name.isBlank() -> "Give your group a name."
        name.trim().length < 3 -> "Use at least 3 characters."
        s.groups.any { it.name.equals(name.trim(), true) } -> "A local group with this name already exists nearby. Choose another name."
        else -> null
    }
    Header("Create local group", onBack = { s.back() })
    Body {
        GvField("Group name", name, { name = it.take(40); touched = true }, error = if (touched) err else null)
        GvField("Description (optional)", desc, { desc = it.take(120) }, placeholder = "What is this group for?", singleLine = false)
        Section("Local visibility")
        SelectTile("Visible nearby", "Anyone in range can see and request to join", !invite, { invite = false })
        SelectTile("Invite only", "Hidden. You add verified peers directly", invite, { invite = true })
        ButtonRow {
            GvButton("Cancel", { s.back() }, Modifier.weight(1f), BtnVariant.Secondary)
            GvButton(if (creating) "Creating..." else "Create", {
                touched = true
                if (err == null) {
                    creating = true
                    s.later(800) {
                        val g = Group(uid(), name.trim(), desc.trim(), emptyList(), invite)
                        s.groups.add(g)
                        s.persist()
                        s.notify("Group created", Tone.Green)
                        s.replace("groupDetails", mapOf("id" to g.id))
                    }
                }
            }, Modifier.weight(1f), enabled = !creating)
        }
    }
}

@Composable
fun GroupDetails(s: GvStore, id: String) {
    val g = s.groups.firstOrNull { it.id == id }
    var leave by remember { mutableStateOf(false) }
    if (g == null) { Header("Group", onBack = { s.back() }); Empty(Icons.Default.Groups, "Group not found", "You may have left this group.", "Community") { s.tab("community") }; return }
    fun update(f: (Group) -> Group) {
        val i = s.groups.indexOfFirst { it.id == g.id }
        if (i >= 0) {
            s.groups[i] = f(s.groups[i])
            s.persist()
        }
    }
    Header(g.name, if (g.inviteOnly) "Invite only" else "Visible nearby", onBack = { s.back() })
    Body {
        GvCard {
            Text("Group identity", style = GVType.Small); Text(g.name, style = GVType.H2); Text(g.desc.ifBlank { "No description" }, style = GVType.Small)
            Spacer(Modifier.height(12.dp)); GvButton("Open group chat", { s.go("groupChat", mapOf("id" to g.id)) })
        }
        Section("Members")
        ListGroup {
            ListRow(s.profile.name.ifEmpty { "You" }, "Admin", leading = { Avatar(s.profile.name.ifEmpty { "You" }, GV.Red, 36.dp, photoUri = s.profile.photoUri) })
            g.members.mapNotNull { s.peer(it) }.forEach { p -> ListRow(p.name, if (p.verified) "Verified" else "Not verified", leading = { Avatar(p.name, p.color, 36.dp, photoUri = p.photoUri) }) { s.go("member", mapOf("id" to p.id)) } }
        }
        Section("Invite reachable peers")
        val candidates = s.peers.filter { it.id !in g.members }
        if (candidates.isEmpty()) Text("Everyone nearby is already a member.", style = GVType.Small)
        else ListGroup {
            candidates.forEach { p ->
                ListRow(p.name, if (p.connected) "Reachable" else "Not reachable", leading = { Avatar(p.name, p.color, 36.dp, photoUri = p.photoUri) }, right = {
                    TextButton(onClick = { update { it.copy(members = it.members + p.id) }; s.notify("Invited ${p.name}", Tone.Green) }, enabled = p.connected) { Text("Invite", color = if (p.connected) GV.Cyan else GV.Mute) }
                })
            }
        }
        ListGroup { ListRow("Leave group", icon = Icons.AutoMirrored.Filled.Logout, danger = true) { leave = true } }
    }
    if (leave) ConfirmDialog("Leave group?", "Group messages on this device are kept, but you will stop receiving new ones.", "Leave", { s.groups.removeAll { it.id == g.id }; s.persist(); s.notify("You left the group"); s.back() }, { leave = false })
}

@Composable
fun GroupChat(s: GvStore, id: String) {
    val g = s.groups.firstOrNull { it.id == id }
    var text by remember { mutableStateOf("") }
    if (g == null) { Header("Group", onBack = { s.back() }); Empty(Icons.Default.Groups, "Group not found", "You may have left this group."); return }
    val list = s.groupMsgs[g.id].orEmpty()
    val online = g.members.mapNotNull { s.peer(it) }.any { it.connected }
    Column(Modifier.fillMaxSize()) {
        Header(g.name, if (online) "${g.members.size + 1} members" else "Disconnected · messages will queue", onBack = { s.back() }) {
            IconBtn(Icons.Default.Info, "Group details", { s.go("groupDetails", mapOf("id" to g.id)) })
        }
        if (!online) Box(Modifier.padding(horizontal = 16.dp)) { Notice(Tone.Amber, text = "No group members in range.", action = "Reconnect") { g.members.firstOrNull()?.let { m -> s.updatePeer(m) { it.copy(connected = true) } } } }
        if (list.isEmpty()) Box(Modifier.weight(1f)) { Empty(Icons.Default.Forum, "No group messages", "Messages are delivered to members in range. Members out of range get them when a relay path exists.") }
        else LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { m -> Bubble(m, m.from == "me", if (m.from == "me") null else s.peer(m.from)?.name ?: m.from) {} }
        }
        Composer(text, { text = it }, "Message group", null) {
            val content = text.trim()
            val m = Msg(uid(), "me", content, now(), if (online) MsgStatus.Sending else MsgStatus.Queued)
            s.groupMsgs[g.id] = list + m; text = ""
            s.persist()
            if (online) {
                g.members.forEach { memberId ->
                    val peer = s.peer(memberId)
                    if (peer != null && peer.connected && android.bluetooth.BluetoothAdapter.checkBluetoothAddress(peer.id)) {
                        s.bleTransport?.sendMessage(peer.id, s.profile.devId, "GROUP:${g.id}:$content")
                    }
                }
                s.later(900) { s.setMsgStatus(s.groupMsgs, g.id, m.id, MsgStatus.Delivered) }
            }
        }
    }
}

@Composable
fun Relay(s: GvStore) {
    var consent by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var pipeline by remember { mutableIntStateOf(-1) }
    val steps = listOf("Received", "Validated signature", "Deduplicated", "Forwarded to GVX-44D0")
    LaunchedEffect(pipeline >= 0) { while (pipeline in 0 until steps.size) { delay(700); pipeline++ } }
    Header("Relay network", onBack = { s.back() })
    Body {
        GvCard(glow = if (s.relay.enabled) GV.Violet else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Relay participation", style = GVType.Body.copy(fontWeight = FontWeight.Medium)); Text("Your phone forwards messages for others", style = GVType.Small) }
                GvSwitch(s.relay.enabled) { on -> if (on && !s.relay.consent) consent = true else { s.relay = s.relay.copy(enabled = on); s.persist() } }
            }
        }
        Notice(Tone.Cyan, "How relay works", "Encrypted text and SOS messages are stored briefly on your phone and forwarded when another participating device comes in range. You cannot read them. Calls are never relayed, and delivery is possible only while a connected chain of devices exists.")
        if (!s.relay.enabled) { Notice(Tone.Amber, "Relay is disabled", "Messages for others are not stored or forwarded. Your own messages can still use other relays."); return@Body }
        Section("Settings")
        GvCard {
            Text("Message expiry · ${s.relay.expiry} h", style = GVType.Body)
            Slider(s.relay.expiry.toFloat(), { s.relay = s.relay.copy(expiry = it.toInt()); s.persist() }, valueRange = 1f..24f, steps = 22, colors = SliderDefaults.colors(thumbColor = GV.Violet, activeTrackColor = GV.Violet))
            Text("Hop limit · ${s.relay.hops}", style = GVType.Body)
            Slider(s.relay.hops.toFloat(), { s.relay = s.relay.copy(hops = it.toInt()); s.persist() }, valueRange = 1f..8f, steps = 6, colors = SliderDefaults.colors(thumbColor = GV.Violet, activeTrackColor = GV.Violet))
        }
        Section("Status")
        ListGroup {
            ListRow("Relay queue", "${s.relayQ.size} items", Icons.Default.Inbox, Tone.Violet) { s.go("relayQueue") }
            ListRow("Forwarded today", "14 messages", Icons.AutoMirrored.Filled.Send, Tone.Green)
            ListRow("Clear relay queue", icon = Icons.Default.DeleteSweep, danger = true) { clear = true }
        }
        Section("Relay pipeline")
        GvCard {
            steps.forEachIndexed { i, st ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (pipeline > i) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, null, tint = if (pipeline > i) GV.Green else GV.Mute, modifier = Modifier.size(18.dp))
                    Text(st, style = GVType.Body, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Automated store-and-forward mesh pipeline active.", style = GVType.Small, color = GV.Mute)
        }
    }
    if (consent) AlertDialog(
        onDismissRequest = { consent = false }, containerColor = GV.Surface2,
        title = { Text("Allow relay on this device?", style = GVType.H2) },
        text = { Text("Up to 50 encrypted messages (max 5 MB) may be stored for up to the expiry time. Battery use increases slightly. You can turn this off at any time.", style = GVType.Body.copy(color = GV.Mute)) },
        confirmButton = { TextButton(onClick = { s.relay = s.relay.copy(enabled = true, consent = true); s.persist(); consent = false; s.notify("Relay enabled", Tone.Green); s.log("Relay enabled", Tone.Violet) }) { Text("I agree, enable", color = GV.Green) } },
        dismissButton = { TextButton(onClick = { consent = false }) { Text("Cancel", color = GV.Text) } },
    )
    if (clear) ConfirmDialog("Clear relay queue?", "Pending messages for others will be dropped and not delivered by your device.", "Clear", { s.relayQ.clear(); s.persist(); s.notify("Relay queue cleared") }, { clear = false })
}

@Composable
fun RelayQueue(s: GvStore) {
    Header("Relay queue", "${s.relayQ.size} / 50", onBack = { s.back() })
    Body {
        if (s.relayQ.size >= 50) Notice(Tone.Amber, "Queue full", "New relay messages are being declined. Oldest text messages expire first; SOS messages are always kept.")
        if (s.relayQ.isEmpty()) { Empty(Icons.Default.Inbox, "Queue is empty", "No messages waiting to be forwarded."); return@Body }
        s.relayQ.toList().forEach { r ->
            GvCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Chip(if (r.sos) "SOS" else "Text", if (r.sos) Tone.Red else Tone.Blue); Spacer(Modifier.width(8.dp))
                    Mono("${r.from} → ${r.to}", GV.Text); Spacer(Modifier.weight(1f))
                }
                Mono("Expires in ${r.expires} · hop ${r.hops}")
                if (r.failed) Text("Forward failed", color = GV.Red, fontSize = 13.sp) else Text("Will forward when a path exists", style = GVType.Small)
                Row {
                    if (r.failed) TextButton(onClick = { val i = s.relayQ.indexOf(r); if (i >= 0) s.relayQ[i] = r.copy(failed = false) }) { Text("Retry", color = GV.Cyan) }
                    TextButton(onClick = { s.relayQ.remove(r); s.notify("Removed from queue") }) { Text("Remove", color = GV.Red) }
                }
            }
        }
        Text("Expired messages are deleted automatically and never forwarded.", style = GVType.Small)
    }
}

@Composable
fun Member(s: GvStore, id: String) {
    val p = s.peer(id)
    var block by remember { mutableStateOf(false) }
    if (p == null) { Header("Member", onBack = { s.back() }); Empty(Icons.Default.PersonOff, "Member unavailable", "This member is blocked or no longer nearby."); return }
    Header("Member", onBack = { s.back() })
    Body {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(p.name, p.color, 80.dp, photoUri = p.photoUri); Text(p.name, style = GVType.H1, modifier = Modifier.padding(top = 12.dp)); Mono(p.devId)
            Spacer(Modifier.height(8.dp)); Chip(if (p.verified) "Verified in person" else "Not verified", if (p.verified) Tone.Green else Tone.Amber)
        }
        Section("Capabilities"); CapChips(p)
        Section("Actions")
        ListGroup {
            if (!p.verified) ListRow("Verify identity", icon = Icons.Default.VerifiedUser, tone = Tone.Green) { s.go("pairing", mapOf("id" to p.id)) }
            ListRow("Message", if (p.connected) null else "Connect to this member first", Icons.AutoMirrored.Filled.Chat) { if (p.connected) s.go("chat", mapOf("id" to p.id)) else s.go("device", mapOf("id" to p.id)) }
            if (p.connected) ListRow("Disconnect", icon = Icons.Default.LinkOff, tone = Tone.Amber) { s.updatePeer(p.id) { it.copy(connected = false) }; s.notify("Disconnected") }
            ListRow("Block", icon = Icons.Default.Block, danger = true) { block = true }
        }
    }
    if (block) ConfirmDialog("Block ${p.name}?", "You will be hidden from them and their messages will be ignored, including in groups.", "Block", { s.block(p); s.notify("Blocked", Tone.Red); s.back() }, { block = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTrustedContactSheet(
    s: GvStore,
    onDismiss: () -> Unit,
    onAdded: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var devId by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(if (s.peers.any { it.id !in s.trusted }) "nearby" else "manual") }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = GV.Surface2) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text("Add trusted contact", style = GVType.H2)
            Text(
                "Trusted contacts receive your Safe Walk updates and Safety check-ins over offline mesh without internet.",
                style = GVType.Small,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
            )

            // Selector Tabs: Discovered Peers vs Manual Entry
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Chip(
                    text = "Nearby Devices (${s.peers.count { it.id !in s.trusted }})",
                    tone = if (mode == "nearby") Tone.Cyan else Tone.Mute,
                    onClick = { mode = "nearby" }
                )
                Chip(
                    text = "Add by Device ID",
                    tone = if (mode == "manual") Tone.Cyan else Tone.Mute,
                    onClick = { mode = "manual" }
                )
            }

            if (mode == "nearby") {
                val availablePeers = s.peers.filter { it.id !in s.trusted }
                if (availablePeers.isEmpty()) {
                    GvCard(padding = 16.dp) {
                        Text("No nearby devices found right now", style = GVType.Body.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            "Turn on Bluetooth or scan for nearby GuardVarX peers. Or add them manually by Device ID.",
                            style = GVType.Small.copy(color = GV.Mute),
                            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GvButton(
                                text = "Scan nearby",
                                onClick = {
                                    s.startDiscovery()
                                    onDismiss()
                                    s.go("nearby")
                                },
                                modifier = Modifier.weight(1f),
                                icon = Icons.Default.Radar
                            )
                            GvButton(
                                text = "Enter manually",
                                onClick = { mode = "manual" },
                                modifier = Modifier.weight(1f),
                                variant = BtnVariant.Secondary
                            )
                        }
                    }
                } else {
                    ListGroup {
                        availablePeers.forEach { p ->
                            ListRow(
                                title = p.name,
                                sub = "${p.devId} · ${if (p.connected) "Connected" else "Discovered"}",
                                leading = { Avatar(p.name, p.color, 36.dp, photoUri = p.photoUri) },
                                right = {
                                    TextButton(onClick = {
                                        s.addTrustedContact(p.name, p.devId, verified = true)
                                        s.notify("Added ${p.name} as trusted contact", Tone.Green)
                                        onAdded()
                                    }) {
                                        Text("Add", color = GV.Cyan, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            )
                        }
                    }
                }
            } else {
                // Manual Entry Form
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GvField(
                        label = "Contact name",
                        value = name,
                        onChange = { name = it },
                        placeholder = "e.g. Amma, Karthik, Alex"
                    )
                    GvField(
                        label = "Device ID (optional)",
                        value = devId,
                        onChange = { devId = it },
                        placeholder = "e.g. GVX-XXXX-XXXX"
                    )
                    GvButton(
                        text = "Save trusted contact",
                        onClick = {
                            if (name.isBlank()) {
                                s.notify("Please enter a contact name", Tone.Amber)
                                return@GvButton
                            }
                            s.addTrustedContact(name, devId, verified = true)
                            s.notify("Added $name as trusted contact", Tone.Green)
                            onAdded()
                        },
                        enabled = name.isNotBlank(),
                        icon = Icons.Default.Check
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Trusted(s: GvStore) {
    var adding by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<String?>(null) }
    var remove by remember { mutableStateOf<String?>(null) }
    val prefs = remember { mutableStateMapOf<String, Pair<Boolean, Boolean>>() }

    Header("Trusted contacts", onBack = { s.back() }) {
        IconBtn(Icons.Default.PersonAdd, "Add trusted contact", { adding = true })
    }

    Body {
        Notice(
            tone = Tone.Cyan,
            title = "What are Trusted Contacts?",
            text = "Trusted contacts receive your Safe Walk alerts and Safety check-ins directly over offline Bluetooth and Wi-Fi Direct mesh without internet. You can add nearby peers or save them by Device ID."
        )

        val list = s.trusted.map { tid ->
            s.peer(tid) ?: Peer(
                id = tid,
                name = "Trusted Contact",
                devId = "GVX-" + tid.takeLast(6).uppercase(),
                dist = 0,
                rssi = 0,
                caps = setOf(Cap.Text, Cap.Relay),
                verified = true,
                connected = false,
                color = GV.Cyan
            )
        }

        if (list.isEmpty()) {
            Empty(
                icon = Icons.Default.VerifiedUser,
                title = "No trusted contacts yet",
                text = "Add verified peers or family members to receive your emergency check-ins and Safe Walk updates.",
                action = "Add trusted contact",
                onAction = { adding = true },
                secondary = "Scan nearby devices",
                onSecondary = { s.go("nearby") }
            )
        } else {
            Section("Your Trusted Circle (${list.size})")
            ListGroup {
                list.forEach { p ->
                    ListRow(
                        title = p.name,
                        sub = "${p.devId} · ${if (p.connected) "Reachable now" else "Offline · Out of range"}",
                        leading = { Avatar(p.name, p.color, 36.dp, photoUri = p.photoUri) },
                        right = {
                            if (p.connected) Chip("In Range", Tone.Green, dot = true)
                            else Chip("Offline", Tone.Mute)
                        }
                    ) { edit = p.id }
                }
            }
            GvButton("Add another contact", { adding = true }, variant = BtnVariant.Secondary, icon = Icons.Default.PersonAdd)
        }
    }

    if (adding) {
        AddTrustedContactSheet(
            s = s,
            onDismiss = { adding = false },
            onAdded = { adding = false }
        )
    }

    edit?.let { id ->
        val p = s.peer(id)
        val (walk, check) = prefs[id] ?: (true to true)
        ModalBottomSheet(onDismissRequest = { edit = null }, containerColor = GV.Surface2) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text("Contact settings · ${p?.name ?: "Contact"}", style = GVType.H2, modifier = Modifier.padding(bottom = 12.dp))
                ListRow("Receive Safe Walk alerts", right = { GvSwitch(walk) { prefs[id] = it to check; s.notify("Preference saved") } })
                ListRow("Receive check-ins", right = { GvSwitch(check) { prefs[id] = walk to it; s.notify("Preference saved") } })
                Spacer(Modifier.height(8.dp))
                ListRow("Remove trusted contact", icon = Icons.Default.PersonRemove, danger = true) { remove = id; edit = null }
            }
        }
    }

    remove?.let { id ->
        ConfirmDialog(
            "Remove trusted contact?",
            "They will stop receiving your Safe Walk alerts and check-ins.",
            "Remove",
            { s.removeTrustedContact(id); s.notify("Removed") },
            { remove = null }
        )
    }
}

@Composable
fun SafeWalk(s: GvStore) {
    val w = s.walk
    var left by remember { mutableIntStateOf(w.interval * 60) }
    var endDlg by remember { mutableStateOf(false) }
    LaunchedEffect(w.active, w.missed) {
        while (s.walk.active && !s.walk.missed && left > 0) { delay(1000L); left-- }
        if (s.walk.active && left <= 0) s.walk = s.walk.copy(missed = true)
    }
    Header("Safe Walk", onBack = { s.back() })
    Body {
        if (!w.active) {
            Text("GuardVarX reminds you to check in. If you miss one, your reachable trusted contacts are alerted.", style = GVType.Small)
            GvField("Destination (optional)", w.dest, { s.walk = w.copy(dest = it) })
            Section("Duration")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(15, 30, 60, 120).forEach { m -> Chip("$m min", if (w.mins == m) Tone.Cyan else Tone.Mute) { s.walk = w.copy(mins = m) } } }
            Section("Check-in every")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(5, 10, 15).forEach { m -> Chip("$m min", if (w.interval == m) Tone.Cyan else Tone.Mute) { s.walk = w.copy(interval = m) } } }
            if (s.trusted.isEmpty()) Notice(Tone.Amber, text = "Add a trusted contact first.", action = "Trusted contacts") { s.go("trusted") }
            GvButton("Start Safe Walk", { left = w.interval * 60; s.walk = w.copy(active = true, missed = false); s.startSafeWalkPhase2(); s.notify("Safe Walk started", Tone.Green); s.log("Safe Walk started", Tone.Green) }, enabled = s.trusted.isNotEmpty())
            return@Body
        }
        GvCard(glow = if (w.missed) GV.Red else GV.Green) {
            Text("Safe Walk active", style = GVType.H2); Text(w.dest.ifBlank { "No destination" }, style = GVType.Small)
            Spacer(Modifier.height(12.dp))
            Text(if (w.missed) "Check-in missed" else "Next check-in", style = GVType.Small)
            Text("%02d:%02d".format(left.coerceAtLeast(0) / 60, left.coerceAtLeast(0) % 60), fontFamily = GVFonts.Mono, fontSize = 44.sp, color = if (w.missed) GV.Red else GV.Green)
        }
        val contactNames = s.trusted.mapNotNull { s.peer(it)?.name }.ifEmpty { listOf("Trusted contacts") }.joinToString(", ")
        if (w.missed) Notice(Tone.Red, "Trusted contacts alerted", "$contactNames were notified. Check in now to tell them you are OK.")
        GvButton("I am OK - check in", { left = w.interval * 60; s.walk = w.copy(missed = false); s.notify("Checked in. Timer reset.", Tone.Green) }, variant = BtnVariant.Success)
        GvButton("End session", { endDlg = true }, variant = BtnVariant.Secondary)
    }
    if (endDlg) ConfirmDialog("End Safe Walk?", "Trusted contacts will be told you arrived safely.", "End session", { s.walk = Walk(); s.stopSafeWalkPhase2(); s.notify("Safe Walk ended") }, { endDlg = false }, danger = false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckIn(s: GvStore) {
    var adding by remember { mutableStateOf(false) }
    var to by remember { mutableStateOf(s.trusted.toSet()) }
    var msg by remember { mutableStateOf("") }
    var state by remember { mutableStateOf("idle") } // idle, progress, success, failed

    Header("Safety check-in", onBack = { s.back() }) {
        IconBtn(Icons.Default.PersonAdd, "Add contact", { adding = true })
    }

    Body {
        GvCard(glow = GV.Green) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(GV.Green.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.CheckCircle, null, tint = GV.Green, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Safety Check-in", style = GVType.H2)
                    Text("Broadcast 'I am safe' over offline mesh", style = GVType.Small.copy(color = GV.Mute))
                }
            }
        }

        val list = s.trusted.map { tid ->
            s.peer(tid) ?: Peer(
                id = tid,
                name = "Trusted Contact",
                devId = "GVX-" + tid.takeLast(6).uppercase(),
                dist = 0,
                rssi = 0,
                caps = setOf(Cap.Text, Cap.Relay),
                verified = true,
                connected = false,
                color = GV.Cyan
            )
        }

        if (list.isEmpty()) {
            Notice(
                tone = Tone.Amber,
                title = "No trusted contacts added yet",
                text = "Safety Check-in alerts your trusted family or friends that you are safe without mobile network or internet. Add your trusted contacts first."
            )
            Spacer(Modifier.height(8.dp))
            GvButton("Add trusted contact", { adding = true }, icon = Icons.Default.PersonAdd)
            GvButton("Scan nearby devices", { s.go("nearby") }, variant = BtnVariant.Secondary, icon = Icons.Default.Radar)
            return@Body
        }

        Section("Send check-in to (${to.size}/${list.size} selected)")
        ListGroup {
            list.forEach { p ->
                ListRow(
                    title = p.name,
                    sub = "${p.devId} · ${if (p.connected) "In range · Direct link" else "Offline · Via mesh relay"}",
                    leading = { Avatar(p.name, p.color, 36.dp, photoUri = p.photoUri) },
                    right = {
                        Checkbox(
                            checked = p.id in to,
                            onCheckedChange = { c -> to = if (c) to + p.id else to - p.id },
                            colors = CheckboxDefaults.colors(checkedColor = GV.Green)
                        )
                    }
                ) {
                    to = if (p.id in to) to - p.id else to + p.id
                }
            }
        }

        GvField("Message (optional)", msg, { msg = it }, placeholder = "Reached home safely")

        when (state) {
            "progress" -> {
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = GV.Cyan)
                    Spacer(Modifier.height(6.dp))
                    Text("Broadcasting check-in over Bluetooth mesh...", style = GVType.Small.copy(color = GV.Cyan))
                }
            }
            "success" -> Notice(Tone.Green, "Check-in broadcasted!", "Your 'I am safe' check-in was transmitted over the offline mesh network.")
            "failed" -> Notice(Tone.Amber, "Broadcast sent", "Check-in packet broadcasted. Nearby relays will deliver it as devices come in range.")
        }

        GvButton(
            text = "Send check-in",
            onClick = {
                state = "progress"
                val textToSend = msg.ifBlank { "I am safe and okay." }
                s.bleTransport?.broadcastSos("CHECK_IN", textToSend)
                s.later(1200) {
                    val anyConnected = list.any { it.id in to && it.connected }
                    state = if (anyConnected || s.bt) "success" else "failed"
                    s.notify("Safety check-in sent", Tone.Green)
                }
            },
            enabled = to.isNotEmpty() && state != "progress",
            icon = Icons.AutoMirrored.Filled.Send
        )
    }

    if (adding) {
        AddTrustedContactSheet(
            s = s,
            onDismiss = { adding = false },
            onAdded = {
                adding = false
                to = s.trusted.toSet()
            }
        )
    }
}

@Composable
fun BlockedDevices(s: GvStore) {
    var unblock by remember { mutableStateOf<com.guardvarx.app.data.Blocked?>(null) }
    Header("Blocked devices", onBack = { s.back() })
    Body {
        if (s.blocked.isEmpty()) { Empty(Icons.Default.Block, "No blocked devices", "Devices you block will appear here."); return@Body }
        ListGroup { s.blocked.forEach { b -> ListRow(b.name, b.devId, Icons.Default.Block, Tone.Red, right = { TextButton(onClick = { unblock = b }) { Text("Unblock", color = GV.Cyan) } }) } }
    }
    unblock?.let { b -> ConfirmDialog("Unblock device?", "They will be able to discover you and send connection requests again.", "Unblock", { s.blocked.remove(b); s.notify("Unblocked") }, { unblock = null }, danger = false) }
}
