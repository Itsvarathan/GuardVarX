package com.guardvarx.app.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardvarx.app.core.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.automirrored.filled.*
import com.guardvarx.app.data.GvStore
import com.guardvarx.app.data.Msg
import com.guardvarx.app.data.MsgStatus
import com.guardvarx.app.data.Peer

@Composable
fun Conversations(s: GvStore) {
    var q by remember { mutableStateOf("") }
    val convs = s.msgs.entries
        .filter { it.value.isNotEmpty() }
        .map { e -> (s.peer(e.key) ?: s.getOrCreatePeer(e.key)) to e.value.last() }
        .filter { q.isBlank() || it.first.name.contains(q, true) }

    Header("Messages", "Stored on this device", onBack = { s.back() }) {
        IconBtn(Icons.Default.Search, "Search messages", { s.go("msgSearch") })
        IconBtn(Icons.Default.Edit, "New conversation", { s.go("newConv") })
    }
    Body {
        GvField("Filter conversations", q, { q = it }, placeholder = "Filter by name")
        if (convs.isEmpty()) {
            Empty(
                icon = Icons.Default.Forum,
                title = "No conversations yet",
                text = "Connect to a nearby peer or trusted contact to start messaging offline without internet.",
                action = "Start a conversation",
                onAction = { s.go("newConv") },
                secondary = "Scan nearby devices",
                onSecondary = { s.go("nearby") }
            )
        } else {
            ListGroup {
                convs.forEach { (p, m) ->
                    ListRow(
                        title = p.name,
                        sub = (if (m.from == "me") "You: " else "") + m.text,
                        leading = { Avatar(p.name, p.color, photoUri = p.photoUri) },
                        right = {
                            Column(horizontalAlignment = Alignment.End) {
                                Mono(m.t)
                                Chip(
                                    text = if (p.connected) "Connected" else "Offline",
                                    tone = if (p.connected) Tone.Green else Tone.Mute
                                )
                            }
                        }
                    ) { s.go("chat", mapOf("id" to p.id)) }
                }
            }
        }
    }
}

@Composable
fun NewConversation(s: GvStore) {
    var q by remember { mutableStateOf("") }
    var newPeerName by remember { mutableStateOf("") }
    var newPeerDevId by remember { mutableStateOf("") }
    var showManualAdd by remember { mutableStateOf(false) }

    // Combine peers and trusted contacts so any known contact is available to message!
    val allAvailablePeers = (s.peers + s.trusted.map { s.getOrCreatePeer(it) })
        .distinctBy { it.id }
        .filter { q.isBlank() || it.name.contains(q, true) || it.devId.contains(q, true) }

    Header("New conversation", onBack = { s.back() }) {
        TextButton(onClick = { s.back() }) { Text("Cancel", color = GV.Mute) }
    }

    Body {
        GvField("Search peers or contacts", q, { q = it }, placeholder = "Search by name or device ID")

        // Top Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GvButton(
                text = "Scan Nearby",
                onClick = {
                    s.startDiscovery()
                    s.go("nearby")
                },
                modifier = Modifier.weight(1f),
                variant = BtnVariant.Secondary,
                icon = Icons.Default.Radar
            )
            GvButton(
                text = if (showManualAdd) "Hide Manual" else "Enter by ID",
                onClick = { showManualAdd = !showManualAdd },
                modifier = Modifier.weight(1f),
                variant = BtnVariant.Secondary,
                icon = Icons.Default.Edit
            )
        }

        // Direct Entry Card
        if (showManualAdd) {
            GvCard(padding = 16.dp, glow = GV.Cyan) {
                Text("Start chat by Device ID", style = GVType.H2.copy(fontSize = 16.sp))
                Text(
                    "You can compose and queue offline messages to a friend or family member even before they are connected.",
                    style = GVType.Small.copy(color = GV.Mute),
                    modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
                )
                GvField("Contact name", newPeerName, { newPeerName = it }, placeholder = "e.g. Karthik, Amma, Alex")
                Spacer(Modifier.height(8.dp))
                GvField("Device ID (optional)", newPeerDevId, { newPeerDevId = it }, placeholder = "e.g. GVX-XXXX-XXXX")
                Spacer(Modifier.height(12.dp))
                GvButton(
                    text = "Open Chat",
                    onClick = {
                        if (newPeerName.isBlank()) {
                            s.notify("Please enter a name", Tone.Amber)
                            return@GvButton
                        }
                        val created = s.getOrCreatePeer("", newPeerName, newPeerDevId)
                        s.replace("chat", mapOf("id" to created.id))
                    },
                    enabled = newPeerName.isNotBlank(),
                    icon = Icons.AutoMirrored.Filled.Chat
                )
            }
        }

        if (allAvailablePeers.isEmpty()) {
            GvCard(padding = 20.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(GV.Cyan.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PersonSearch, null, tint = GV.Cyan, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("No nearby peers found yet", style = GVType.H2, textAlign = TextAlign.Center)
                    Text(
                        "GuardVarX chats work 100% offline using Bluetooth & Wi-Fi Direct. Turn on discovery to scan nearby phones, or enter a name/device ID to start a chat.",
                        style = GVType.Small,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GvButton(
                            text = "Scan Nearby",
                            onClick = {
                                s.startDiscovery()
                                s.go("nearby")
                            },
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.Radar
                        )
                        GvButton(
                            text = "Enter by ID",
                            onClick = { showManualAdd = true },
                            modifier = Modifier.weight(1f),
                            variant = BtnVariant.Secondary,
                            icon = Icons.Default.Add
                        )
                    }
                }
            }
        } else {
            Section("Select peer to message (${allAvailablePeers.size})")
            ListGroup {
                allAvailablePeers.forEach { p ->
                    ListRow(
                        title = p.name,
                        sub = "${p.devId} · ${if (p.connected) "Connected · In range" else "Offline · Messages will queue"}",
                        leading = { Avatar(p.name, p.color, photoUri = p.photoUri) },
                        right = {
                            if (p.connected) Chip("In Range", Tone.Green, dot = true)
                            else Chip("Offline", Tone.Mute)
                        }
                    ) {
                        // Tapping ANY peer opens chat directly!
                        s.replace("chat", mapOf("id" to p.id))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusIcon(st: MsgStatus) {
    val (icon, c) = when (st) {
        MsgStatus.Queued -> Icons.Default.Schedule to GV.Mute
        MsgStatus.Sending -> Icons.Default.Sync to GV.Mute
        MsgStatus.Sent -> Icons.Default.Check to GV.Mute
        MsgStatus.Delivered -> Icons.Default.DoneAll to GV.Mute
        MsgStatus.Read -> Icons.Default.DoneAll to GV.Cyan
        MsgStatus.Failed -> Icons.Default.ErrorOutline to GV.Red
    }
    Icon(icon, st.name, tint = c, modifier = Modifier.size(14.dp))
}

@Composable
fun Bubble(m: Msg, mine: Boolean, sender: String? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(14.dp, 14.dp, if (mine) 4.dp else 14.dp, if (mine) 14.dp else 4.dp))
                .background(if (mine) GV.Blue.copy(alpha = 0.9f) else GV.Surface2).clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 7.dp),
        ) {
            if (sender != null) Text(sender, color = GV.Cyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(m.text, style = GVType.Body.copy(fontSize = 12.5.sp))
            Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                Text(m.t, fontSize = 9.5.sp, color = GV.Text.copy(alpha = 0.6f))
                if (mine) { Spacer(Modifier.width(4.dp)); StatusIcon(m.status) }
            }
            if (m.status == MsgStatus.Failed) Text("Not delivered · tap to retry", color = GV.Red, fontSize = 10.sp)
        }
    }
}

@Composable
fun Composer(value: String, onChange: (String) -> Unit, placeholder: String, onAttach: (() -> Unit)?, onSend: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(GV.Bg).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onAttach != null) IconBtn(Icons.Default.AttachFile, "Attach", onAttach)
        OutlinedTextField(
            value, onChange, Modifier.weight(1f).padding(horizontal = 6.dp),
            placeholder = { Text(placeholder, color = GV.Mute, fontSize = 12.sp) },
            shape = RoundedCornerShape(18.dp), maxLines = 4,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = GV.Cyan, unfocusedBorderColor = GV.Line)
        )
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(if (value.isBlank()) GV.Surface2 else GV.Blue).clickable(enabled = value.isNotBlank(), onClick = onSend),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = Color.White, modifier = Modifier.size(17.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Chat(s: GvStore, id: String, initialSheet: String? = null) {
    val p = s.peer(id)
    if (p == null) { Header("Chat", onBack = { s.back() }); Empty(Icons.Default.SearchOff, "Peer not found", "They may have been blocked or forgotten."); return }
    val list = s.msgs[p.id].orEmpty()
    var sheet by remember { mutableStateOf(initialSheet) }
    var sel by remember { mutableStateOf<Msg?>(if (initialSheet == "actions") list.lastOrNull() else null) }
    var reportConfirm by remember { mutableStateOf(false) }
    val state = rememberLazyListState()
    LaunchedEffect(list.size) { if (list.isNotEmpty()) state.animateScrollToItem(list.lastIndex) }
    Column(Modifier.fillMaxSize()) {
    Header(p.name, if (p.connected) "Connected · Wi-Fi Direct" else "Disconnected", onBack = { s.back() }) {
        IconBtn(Icons.Default.Call, "Voice call", { s.go("callOut", mapOf("id" to p.id)) })
        IconBtn(Icons.Default.Videocam, "Video call", { s.go("videoOut", mapOf("id" to p.id)) })
        IconBtn(Icons.Default.Info, "Conversation info", { s.go("convInfo", mapOf("id" to p.id)) })
    }
    if (!p.connected) Box(Modifier.padding(horizontal = 16.dp)) {
        Notice(Tone.Amber, text = "Peer out of range. Messages will queue and send when reconnected.", action = "Nearby") { s.go("nearby") }
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Chip("End-to-end encrypted · Local only", Tone.Green)
                Text("Messages travel directly between your phones. Nothing is stored on a server.", style = GVType.Small, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            }
        }
        items(list, key = { it.id }) { m -> Bubble(m, m.from == "me") { sel = m; sheet = "actions" } }
    }
    Composer(s.drafts[p.id] ?: "", { s.drafts[p.id] = it }, "Message ${p.name}", { sheet = "attach" }) { s.send(p.id, (s.drafts[p.id] ?: "").trim()) }
    }

    if (sheet == "actions" && sel != null) {
        val m = sel!!
        ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = GV.Surface2) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Text("Message", style = GVType.H2, modifier = Modifier.padding(horizontal = 16.dp))
                Text(m.text, style = GVType.Small, modifier = Modifier.padding(16.dp))
                ListRow("Copy", icon = Icons.Default.ContentCopy) { s.notify("Copied"); sheet = null }
                if (m.status == MsgStatus.Failed) ListRow("Retry sending", icon = Icons.Default.Refresh, tone = Tone.Cyan) {
                    s.setMsgStatus(s.msgs, p.id, m.id, MsgStatus.Queued); s.runSend(p.id, m.id, p.connected); sheet = null
                }
                ListRow("Select message", icon = Icons.Default.CheckBox) { s.notify("Selection mode (1 selected)"); sheet = null }
                ListRow("Delete for me", icon = Icons.Default.DeleteOutline, danger = true) {
                    s.msgs[p.id] = list.filter { it.id != m.id }; s.notify("Message deleted for you"); sheet = null
                }
                if (m.from != "me") ListRow("Report message", icon = Icons.Default.Flag, tone = Tone.Amber) { reportConfirm = true; sheet = null }
                ListRow("Close", icon = Icons.Default.Close, tone = Tone.Mute) { sheet = null }
            }
        }
    }
    if (sheet == "attach") AttachSheet(s, p.id) { sheet = null }
    if (reportConfirm) ConfirmDialog("Report", "Report this message? It will be saved to a local report you can share with trusted peers.", "Report", { s.notify("Message reported locally", Tone.Green) }, { reportConfirm = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachSheet(s: GvStore, peerId: String, onDismiss: () -> Unit) {
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { s.sendP2pFile(peerId, it) }
    }
    val docLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { s.sendP2pFile(peerId, it) }
    }
    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { s.sendP2pFile(peerId, it) }
    }

    val transfers = s.fileTransferManager?.activeTransfers?.values?.toList().orEmpty()
    val active = transfers.lastOrNull()

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = GV.Surface2) {
        Column(Modifier.padding(16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("📁 Offline AirDrop File Transfer", style = GVType.H2)
            Text(
                "High-speed direct P2P transfer over Wi-Fi Direct & Hotspot (up to 30 MB/s). Zero internet required.",
                style = GVType.Small.copy(color = GV.Mute)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GvCard(Modifier.weight(1f), onClick = { photoLauncher.launch("image/*") }, padding = 12.dp) {
                    Icon(Icons.Default.Image, null, tint = GV.Cyan)
                    Text("Photo", style = GVType.Small.copy(color = GV.Text), modifier = Modifier.padding(top = 8.dp))
                }
                GvCard(Modifier.weight(1f), onClick = { docLauncher.launch("*/*") }, padding = 12.dp) {
                    Icon(Icons.Default.Description, null, tint = GV.Violet)
                    Text("Document", style = GVType.Small.copy(color = GV.Text), modifier = Modifier.padding(top = 8.dp))
                }
                GvCard(Modifier.weight(1f), onClick = { audioLauncher.launch("audio/*") }, padding = 12.dp) {
                    Icon(Icons.Default.Mic, null, tint = GV.Green)
                    Text("Audio", style = GVType.Small.copy(color = GV.Text), modifier = Modifier.padding(top = 8.dp))
                }
            }

            if (active != null) {
                GvCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (active.isSending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                            null,
                            tint = if (active.status == "failed") GV.Red else GV.Cyan
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Mono(active.fileName, GV.Text)
                            Text(
                                "${active.status.replaceFirstChar { it.uppercase() }} · ${(active.transferredBytes / 1024)} KB / ${(active.totalBytes / 1024)} KB",
                                style = GVType.Small.copy(color = GV.Mute)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { active.progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (active.status == "failed") GV.Red else GV.Cyan,
                        trackColor = GV.Line
                    )
                }
            }

            GvButton("Close", onDismiss, variant = BtnVariant.Secondary)
        }
    }
}

@Composable
fun MessageSearch(s: GvStore) {
    var q by remember { mutableStateOf("") }
    val hits = if (q.trim().length < 2) emptyList() else s.msgs.flatMap { (k, v) -> v.filter { it.text.contains(q.trim(), true) }.map { k to it } }
    Header("Search messages", onBack = { s.back() })
    Body {
        GvField("Search query", q, { q = it }, placeholder = "Search local messages")
        when {
            q.trim().length < 2 -> Text("Type at least 2 characters. Search runs on this device only.", style = GVType.Small)
            hits.isEmpty() -> Empty(Icons.Default.SearchOff, "No results", "Nothing matches \"$q\" on this device.", "Clear search") { q = "" }
            else -> ListGroup { hits.forEach { (pid, m) -> val p = s.peer(pid); ListRow(p?.name ?: pid, m.text, leading = { Avatar(p?.name ?: "?", p?.color ?: GV.Mute, 32.dp, photoUri = p?.photoUri) }, right = { Mono(m.t) }) { s.go("chat", mapOf("id" to pid)) } } }
        }
    }
}

@Composable
fun ConversationInfo(s: GvStore, id: String) {
    val p = s.peer(id)
    var dlg by remember { mutableStateOf("") }
    if (p == null) { Header("Conversation info", onBack = { s.back() }); Empty(Icons.Default.SearchOff, "Peer not found", "They may have been blocked."); return }
    Header("Conversation info", onBack = { s.back() })
    Body {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Avatar(p.name, p.color, 56.dp, photoUri = p.photoUri); Text(p.name, style = GVType.H1, modifier = Modifier.padding(top = 10.dp)); Mono(p.devId) }
        Section("Connection")
        ListGroup {
            ListRow("Status", if (p.connected) "Connected" else "Disconnected", Icons.Default.Link, if (p.connected) Tone.Green else Tone.Mute)
            ListRow("Verification", if (p.verified) "Codes matched" else "Not verified", Icons.Default.VerifiedUser, if (p.verified) Tone.Green else Tone.Amber)
            ListRow("Connection details", icon = Icons.Default.Info) { s.go("connection", mapOf("id" to p.id)) }
        }
        Section("Manage")
        ListGroup {
            ListRow("Clear local conversation", icon = Icons.Default.DeleteSweep, tone = Tone.Amber) { dlg = "clear" }
            ListRow("Forget peer", icon = Icons.Default.LinkOff, danger = true) { dlg = "forget" }
            ListRow("Block peer", icon = Icons.Default.Block, danger = true) { dlg = "block" }
        }
    }
    when (dlg) {
        "clear" -> ConfirmDialog("Clear conversation?", "All messages with this peer are deleted from this device. The peer keeps their copy.", "Clear", { s.msgs[p.id] = emptyList(); s.notify("Conversation cleared") }, { dlg = "" })
        "forget" -> ConfirmDialog("Forget peer?", "Pairing keys are removed. You must verify again to chat.", "Forget", { s.updatePeer(p.id) { it.copy(verified = false, connected = false) }; s.notify("Peer forgotten"); s.back() }, { dlg = "" })
        "block" -> ConfirmDialog("Block ${p.name}?", "They cannot discover, message or call you.", "Block", { s.block(p); s.notify("Blocked", Tone.Red); s.reset("home"); s.go("conversations") }, { dlg = "" })
    }
}
