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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardvarx.app.core.*
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.guardvarx.app.data.AVATAR_COLORS
import com.guardvarx.app.data.GvStore
import com.guardvarx.app.data.Perm
import com.guardvarx.app.data.Presence

val SKILLS = listOf("First aid", "Doctor / Nurse", "Firefighting", "Swimming rescue", "Electrician", "Driver with vehicle", "Translator")
val LANGS = listOf("English", "Tamil", "Hindi", "Telugu", "Malayalam", "Kannada")
val BLOOD = listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-")
private val PRESENCE_TONE = mapOf(Presence.Available to Tone.Green, Presence.Helping to Tone.Cyan, Presence.NeedHelp to Tone.Amber, Presence.Busy to Tone.Mute)

@Composable
fun ProfileScreen(s: GvStore) {
    val p = s.profile
    Header("Profile")
    Body {
        GvCard(glow = GV.Blue, padding = 16.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(p.name.ifEmpty { "Ur Guard" }, AVATAR_COLORS.getOrElse(p.avatar) { AVATAR_COLORS[0] }, 64.dp, photoUri = p.photoUri)
                Text(p.name.ifEmpty { "Ur Guard" }, style = GVType.H1.copy(fontSize = 18.sp), modifier = Modifier.padding(top = 10.dp))
                Mono(p.devId, GV.Cyan)
                if (p.skills.isNotEmpty() || p.blood.isNotBlank()) {
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        p.skills.take(2).forEach { Chip(it, Tone.Cyan) }
                        if (p.blood.isNotBlank()) Chip(p.blood, Tone.Red)
                    }
                }
                if (p.emergencyContact.isNotBlank()) {
                    Text("ICE: ${p.emergencyContact}", style = GVType.Small.copy(color = GV.Red), modifier = Modifier.padding(top = 6.dp))
                }
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    listOf(
                        s.peers.count { it.verified }.toString() to "Verified",
                        s.msgs.size.toString() to "Chats",
                        s.peers.size.toString() to "Nearby",
                    ).forEach { (n, label) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(n, style = GVType.H2.copy(fontSize = 16.sp, fontFamily = GVFonts.Mono, fontWeight = FontWeight.Bold))
                            Text(label, style = GVType.Small.copy(fontSize = 10.sp))
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                GvButton("Edit profile", { s.go("editProfile") }, variant = BtnVariant.Secondary, icon = Icons.Default.Edit)
            }
        }
        Section("Account")
        ListGroup {
            ListRow("Privacy and security", icon = Icons.Default.Shield, tone = Tone.Green) { s.go("privacy") }
            ListRow("App settings", icon = Icons.Default.Settings, tone = Tone.Blue) { s.go("settings") }
            ListRow("Call history", icon = Icons.Default.Call, tone = Tone.Green) { s.go("callHistory") }
            ListRow("Messages", icon = Icons.Default.Forum, tone = Tone.Blue) { s.go("conversations") }
            ListRow("SOS history", icon = Icons.Default.History, tone = Tone.Red) { s.go("sosHistory") }
            ListRow("About GuardVarX", icon = Icons.Default.Info, tone = Tone.Mute) { s.go("about") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditProfile(s: GvStore) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val orig = s.profile
    var d by remember { mutableStateOf(orig) }
    var avatarDlg by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var cropTargetUri by remember { mutableStateOf<String?>(null) }

    val photoPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            val localPath = copyUriToTempFile(context, uri)
            if (localPath != null) {
                cropTargetUri = localPath
            }
        }
    }

    if (cropTargetUri != null) {
        ImageCropDialog(
            imageSource = cropTargetUri!!,
            onDismiss = { cropTargetUri = null },
            onCropSaved = { croppedPath ->
                d = d.copy(photoUri = croppedPath)
                cropTargetUri = null
                s.notify("Photo cropped & updated!", Tone.Green)
            }
        )
    }

    val existingParts = remember(orig.emergencyContact) {
        orig.emergencyContact.split(" · ", ", ").map { it.trim().filter { c -> c.isDigit() } }
    }
    var contact1 by remember { mutableStateOf(existingParts.getOrNull(0) ?: "") }
    var contact2 by remember { mutableStateOf(existingParts.getOrNull(1) ?: "") }
    var contact3 by remember { mutableStateOf(existingParts.getOrNull(2) ?: "") }

    val dirty = d != orig || contact1 != (existingParts.getOrNull(0) ?: "") || contact2 != (existingParts.getOrNull(1) ?: "") || contact3 != (existingParts.getOrNull(2) ?: "")
    val nameErr = validateName(d.name)
    val contact1Err = if (contact1.length < 5) "Primary emergency contact (min 5 digits) is required." else null
    val strength = listOf(
        d.name.isNotBlank(),
        d.blood.isNotBlank(),
        contact1.isNotBlank(),
        d.medical.isNotBlank(),
        d.area.isNotBlank(),
        d.emergencyNote.isNotBlank()
    ).count { it } / 6f
    val leave: () -> Unit = { if (dirty) { discard = true } else { s.back() } }
    Header("Edit profile", if (dirty) "Unsaved changes" else "Up to date", onBack = leave)
    Body {
        GvCard(brush = Brush.linearGradient(listOf(GV.Surface2, GV.Surface)), padding = 13.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clickable { avatarDlg = true }) {
                    Avatar(d.name.ifEmpty { "Ur Guard" }, AVATAR_COLORS.getOrElse(d.avatar) { AVATAR_COLORS[0] }, 56.dp, photoUri = d.photoUri)
                    Box(Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape).background(GV.Cyan), contentAlignment = Alignment.Center) { Icon(Icons.Default.Edit, "Change avatar", tint = GV.Bg, modifier = Modifier.size(12.dp)) }
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(d.name.ifEmpty { "Your name" }, style = GVType.H2); Mono(d.devId)
                    Text("Emergency readiness ${(strength * 100).toInt()}%", style = GVType.Small, modifier = Modifier.padding(top = 4.dp))
                    LinearProgressIndicator(progress = { strength }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = if (strength >= 1f) GV.Green else GV.Cyan, trackColor = GV.Line)
                }
            }
            Text(if (strength >= 1f) "100% Ready. Responders receive full emergency medical data during SOS." else "Fill emergency contact and blood group to reach 100% readiness.", style = GVType.Small, modifier = Modifier.padding(top = 8.dp))
        }
        Section("Identity & Photo")
        GvField("Display name", d.name, { d = d.copy(name = it) }, error = nameErr, hint = "Shown when you connect")
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GvButton(if (d.photoUri != null) "Change Photo" else "Upload Own Photo", { photoPicker.launch("image/*") }, Modifier.weight(1f), BtnVariant.Secondary, icon = Icons.Default.CameraAlt)
            if (d.photoUri != null) {
                GvButton("Crop / Edit", { cropTargetUri = d.photoUri }, Modifier.weight(1f), BtnVariant.Secondary, icon = Icons.Default.Crop)
                GvButton("Remove", { d = d.copy(photoUri = null) }, Modifier.weight(0.7f), BtnVariant.Ghost)
            }
        }
        GvField("Area / landmark (required for SOS)", d.area, { d = d.copy(area = it) })
        ListRow("Share area with peers", right = { GvSwitch(d.shareArea) { d = d.copy(shareArea = it) } })
        Section("Emergency Contacts (1 Required, 2 Optional)")
        GvField("Emergency Contact 1 (ICE Primary) *", contact1, { contact1 = it.filter { c -> c.isDigit() }.take(15) }, number = true, hint = "Numbers only (e.g. 9876543210)", error = contact1Err)
        GvField("Emergency Contact 2 (ICE Secondary - Optional)", contact2, { contact2 = it.filter { c -> c.isDigit() }.take(15) }, number = true, hint = "Numbers only (Optional)")
        GvField("Emergency Contact 3 (ICE Backup - Optional)", contact3, { contact3 = it.filter { c -> c.isDigit() }.take(15) }, number = true, hint = "Numbers only (Optional)")
        GvField("Emergency SOS Note / Instruction", d.emergencyNote, { d = d.copy(emergencyNote = it) }, singleLine = false, hint = "e.g. Please bring asthma inhaler / family contact")
        Section("Status")
        Presence.entries.forEach { st -> SelectTile(st.label, st.sub, d.status == st, { d = d.copy(status = st) }, (PRESENCE_TONE[st] ?: Tone.Green).color) }
        Text("For emergencies use SOS. This status is not broadcast as an alert.", style = GVType.Small)
        Section("About")
        GvField("Short bio", d.bio, { d = d.copy(bio = it.take(140)) }, singleLine = false, hint = "${d.bio.length}/140")
        ListRow("Share bio", right = { GvSwitch(d.shareBio) { d = d.copy(shareBio = it) } })
        Section("Skills I can offer")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SKILLS.forEach { sk -> Chip(sk, if (sk in d.skills) Tone.Cyan else Tone.Mute) { d = d.copy(skills = if (sk in d.skills) d.skills - sk else d.skills + sk) } }
        }
        ListRow("Share skills", "Matched to nearby SOS alerts", right = { GvSwitch(d.shareSkills) { d = d.copy(shareSkills = it) } })
        Section("Languages")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LANGS.forEach { l -> Chip(l, if (l in d.languages) Tone.Blue else Tone.Mute) { d = d.copy(languages = if (l in d.languages) d.languages - l else d.languages + l) } }
        }
        if (d.languages.isEmpty()) Text("Select at least one language.", color = GV.Red, fontSize = 13.sp)
        Section("Emergency medical card")
        Text("Blood group", style = GVType.Small)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BLOOD.forEach { b -> Chip(b, if (d.blood == b) Tone.Red else Tone.Mute) { d = d.copy(blood = if (d.blood == b) "" else b) } }
        }
        GvField("Allergies, conditions, medication", d.medical, { d = d.copy(medical = it) }, singleLine = false)
        ListRow("Share medical card", "Attached to SOS you send", right = { GvSwitch(d.shareMedical) { d = d.copy(shareMedical = it) } })
        Text(if (d.shareMedical) "Shared only inside SOS broadcasts you send. Never shown on your public profile." else "Private. Stored encrypted on this device and not sent with SOS.", style = GVType.Small)
        ButtonRow {
            GvButton("Reset changes", { d = orig }, Modifier.weight(1f), BtnVariant.Secondary, enabled = dirty)
            GvButton(if (dirty) "Save changes" else "No changes", {
                val combinedContacts = listOf(contact1, contact2, contact3).filter { it.isNotBlank() }.joinToString(" · ")
                s.profile = d.copy(emergencyContact = combinedContacts)
                s.persist()
                s.notify("Profile saved. Peers see changes on next connection.", Tone.Green)
                s.back()
            }, Modifier.weight(1f), enabled = dirty && nameErr == null && contact1Err == null && d.languages.isNotEmpty())
        }
    }
    if (avatarDlg) AlertDialog(
        onDismissRequest = { avatarDlg = false }, containerColor = GV.Surface2,
        title = { Text("Choose avatar or photo", style = GVType.H2) },
        text = {
            Column {
                AvatarPicker(d.avatar, d.name) { d = d.copy(avatar = it); avatarDlg = false }
                Spacer(Modifier.height(14.dp))
                GvButton("Choose custom photo", { avatarDlg = false; photoPicker.launch("image/*") }, Modifier.fillMaxWidth(), BtnVariant.Secondary, icon = Icons.Default.CameraAlt)
                if (d.photoUri != null) {
                    Spacer(Modifier.height(8.dp))
                    GvButton("Crop / Edit current photo", { avatarDlg = false; cropTargetUri = d.photoUri }, Modifier.fillMaxWidth(), BtnVariant.Secondary, icon = Icons.Default.Crop)
                    Spacer(Modifier.height(8.dp))
                    GvButton("Remove custom photo", { d = d.copy(photoUri = null); avatarDlg = false }, Modifier.fillMaxWidth(), BtnVariant.Ghost)
                }
            }
        },
        confirmButton = { TextButton(onClick = { avatarDlg = false }) { Text("Done", color = GV.Cyan) } },
    )
    if (discard) ConfirmDialog("Discard changes?", "Your edits to this profile will be lost.", "Discard", { s.back() }, { discard = false }, cancel = "Keep editing")
}

@Composable
fun Privacy(s: GvStore) {
    val st = s.settings
    Header("Privacy and security", onBack = { s.back() })
    Body {
        Section("Discovery")
        ListGroup {
            ListRow("Visible to nearby devices", if (st.visible) "Others can find you" else "Hidden - you can still find others", Icons.Default.Visibility, Tone.Cyan,
                right = { GvSwitch(st.visible) { s.settings = st.copy(visible = it); s.notify(if (it) "You are visible" else "You are hidden") } })
            ListRow("Auto-accept verified peers", "Skip requests from peers you verified", Icons.Default.VerifiedUser, Tone.Green, right = { GvSwitch(st.autoAccept) { s.settings = st.copy(autoAccept = it) } })
        }
        Section("Controls")
        ListGroup {
            ListRow("Permissions", icon = Icons.Default.AdminPanelSettings) { s.go("permissions") }
            ListRow("Blocked devices", "${s.blocked.size} blocked", Icons.Default.Block, Tone.Red) { s.go("blocked") }
            ListRow("Local storage", icon = Icons.Default.Storage, tone = Tone.Violet) { s.go("storage") }
        }
        Section("Security")
        Notice(Tone.Green, "How your data is protected", "Messages are end-to-end encrypted with keys created on this device. Nothing is uploaded; there are no accounts or servers.")
    }
}

private val PERM_ROWS = listOf(
    Triple("nearby", "Nearby devices & Bluetooth", Icons.Default.Bluetooth), Triple("mic", "Microphone", Icons.Default.Mic),
    Triple("camera", "Camera", Icons.Default.Videocam), Triple("location", "Location", Icons.Default.LocationOn), Triple("notif", "Notifications", Icons.Default.Notifications),
)

@Composable
fun PermissionsScreen(s: GvStore) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) {
        com.guardvarx.app.transport.PermissionsHelper.syncAll(context, s.perms)
        s.persist()
    }
    val allGranted = PERM_ROWS.all { s.perms[it.first] == Perm.Granted }
    val ungrantedCount = PERM_ROWS.count { s.perms[it.first] != Perm.Granted }

    Header("Permissions", onBack = { s.back() })
    Body {
        ListGroup {
            PERM_ROWS.forEach { (k, t, ic) ->
                val st = s.perms[k] ?: Perm.Unknown
                ListRow(t, when (st) { Perm.Granted -> "Allowed"; Perm.Denied -> "Denied"; Perm.Permanent -> "Blocked"; Perm.Unknown -> "Not requested" }, ic,
                    when (st) { Perm.Granted -> Tone.Green; Perm.Unknown -> Tone.Mute; Perm.Denied -> Tone.Amber; Perm.Permanent -> Tone.Red },
                    right = {
                        if (st != Perm.Granted) TextButton(onClick = {
                            if (st == Perm.Permanent) {
                                val intent = android.content.Intent(
                                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.fromParts("package", context.packageName, null)
                                )
                                context.startActivity(intent)
                            } else {
                                val manifestList = com.guardvarx.app.transport.PermissionsHelper.getManifestPermissions(k)
                                if (manifestList.isNotEmpty()) {
                                    launcher.launch(manifestList.toTypedArray())
                                } else {
                                    s.perms[k] = Perm.Granted
                                    s.notify("Permission granted", Tone.Green)
                                }
                            }
                        }) { Text(if (st == Perm.Permanent) "Open system settings" else "Allow", color = GV.Cyan, fontSize = 13.sp) }
                    })
            }
        }
        Text("Location is requested only for Safety Radar, or where Android requires it for Wi-Fi Direct scanning.", style = GVType.Small)
    }
}

@Composable
fun Storage(s: GvStore) {
    val items = listOf("msgs" to ("Messages and media" to "9.8 MB"), "calls" to ("Call history" to "0.4 MB"), "sos" to ("SOS history" to "0.2 MB"), "relay" to ("Relay queue" to "4.1 MB"))
    var sel by remember { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf(false) }
    Header("Local storage", "14.5 MB used", onBack = { s.back() })
    Body {
        Section("Select data to clear")
        ListGroup {
            items.forEach { (k, v) ->
                ListRow(v.first, v.second, right = { Checkbox(k in sel, { c -> sel = if (c) sel + k else sel - k }, colors = CheckboxDefaults.colors(checkedColor = GV.Red)) }) { sel = if (k in sel) sel - k else sel + k }
            }
        }
        Text("Profile and pairing keys are not affected.", style = GVType.Small)
        GvButton("Clear selected", { confirm = true }, variant = BtnVariant.Danger, enabled = sel.isNotEmpty())
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false; s.notify("Deletion cancelled") }, containerColor = GV.Surface2,
        title = { Text("Delete ${sel.size} item(s)?", style = GVType.H2) },
        text = { Text("This data is permanently removed from this device and cannot be recovered.", style = GVType.Body.copy(color = GV.Mute)) },
        confirmButton = { TextButton(onClick = {
            if ("msgs" in sel) s.msgs.clear(); if ("calls" in sel) s.calls.clear(); if ("sos" in sel) s.sosHist.clear(); if ("relay" in sel) s.relayQ.clear()
            sel = emptySet(); confirm = false; s.notify("Selected data deleted", Tone.Green)
        }) { Text("Delete", color = GV.Red) } },
        dismissButton = { TextButton(onClick = { confirm = false; s.notify("Deletion cancelled") }) { Text("Cancel", color = GV.Text) } },
    )
}

@Composable
fun AppSettings(s: GvStore) {
    val st = s.settings
    var langOpen by remember { mutableStateOf(false) }
    Header("App settings", onBack = { s.back() })
    Body {
        Section("General")
        ListGroup {
            ListRow("Theme", "Dark - high contrast", Icons.Default.DarkMode, Tone.Violet)
            ListRow("Language", st.lang, Icons.Default.Language, Tone.Blue) { langOpen = true }
            ListRow("Haptic feedback", icon = Icons.Default.Vibration, tone = Tone.Cyan, right = { GvSwitch(st.haptics) { s.settings = st.copy(haptics = it); s.persist() } })
        }
        Section("Notifications")
        ListGroup {
            ListRow("Messages and calls", icon = Icons.Default.Notifications, right = { GvSwitch(st.notif) { s.settings = st.copy(notif = it); s.persist() } })
            ListRow("SOS alarm sound", "Plays even in silent mode where Android allows", Icons.Default.NotificationsActive, Tone.Red, right = { GvSwitch(st.sosSound) { s.settings = st.copy(sosSound = it); s.persist() } })
        }
        Section("Network")
        ListGroup {
            ListRow("Discovery preferences", if (st.visible) "Visible" else "Hidden", Icons.Default.Radar, Tone.Cyan) { s.go("privacy") }
            ListRow("Relay participation", if (s.relay.enabled) "On" else "Off", Icons.Default.Hub, Tone.Violet) { s.go("relay") }
            ListRow("Offline diagnostics", icon = Icons.Default.MonitorHeart, tone = Tone.Green) { s.go("diagnostics") }
        }
        Section("More")
        ListGroup {
            ListRow("Privacy", icon = Icons.Default.Shield, tone = Tone.Green) { s.go("privacy") }
            ListRow("About", icon = Icons.Default.Info, tone = Tone.Mute) { s.go("about") }
        }
    }
    if (langOpen) AlertDialog(
        onDismissRequest = { langOpen = false }, containerColor = GV.Surface2, title = { Text("Language", style = GVType.H2) },
        text = { Column { LANGS.forEach { l -> SelectTile(l, null, st.lang == l, { s.settings = st.copy(lang = l); s.persist(); langOpen = false }) ; Spacer(Modifier.height(6.dp)) } } },
        confirmButton = {},
    )
}

@Composable
fun Diagnostics(s: GvStore) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var running by remember { mutableStateOf(true) }
    LaunchedEffect(running) {
        if (running) {
            s.syncHardwareStates(context)
            delay(1000)
            running = false
        }
    }
    val nearbyOk = s.perms["nearby"] == Perm.Granted
    val connCount = s.peers.count { it.connected }
    val hardwareOk = s.bt && s.wifi && nearbyOk
    val issuesCount = (if (!s.bt) 1 else 0) + (if (!s.wifi) 1 else 0) + (if (!nearbyOk) 1 else 0)

    val checks = listOf(
        Triple("Bluetooth", if (s.bt) "On · BLE hardware ready" else "Off · Hardware disabled", if (s.bt) Tone.Green else Tone.Red),
        Triple("Wi-Fi Direct", if (s.wifi) "Available · Wi-Fi enabled" else "Wi-Fi is off", if (s.wifi) Tone.Green else Tone.Amber),
        Triple("Permissions", if (nearbyOk) "Nearby devices allowed" else "Nearby devices missing", if (nearbyOk) Tone.Green else Tone.Amber),
        Triple("Peer connection", if (connCount > 0) "$connCount device(s) connected" else "0 connected · Ready for nearby peers", if (connCount > 0) Tone.Green else Tone.Cyan),
        Triple("Discovery engine", if (s.discovering) "Scanning active" else "Idle · Ready", Tone.Green),
    )
    Header("Offline diagnostics", onBack = { s.back() })
    Body {
        GvCard(glow = if (running) GV.Cyan else if (hardwareOk) GV.Green else GV.Amber) {
            if (running) { Text("Running checks...", style = GVType.H2); LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = GV.Cyan) }
            else if (hardwareOk) Text(if (connCount > 0) "All checks passed · Connected" else "Hardware ready · Ready to discover", style = GVType.H2, color = GV.Green)
            else Text("$issuesCount hardware issue(s) found", style = GVType.H2, color = GV.Amber)
        }
        ListGroup {
            checks.forEach { (t, sub, tone) ->
                val icon = when (tone) {
                    Tone.Green -> Icons.Default.CheckCircle
                    Tone.Cyan -> Icons.Default.Info
                    else -> Icons.Default.Warning
                }
                ListRow(t, sub, icon, tone)
            }
        }
        if (!running) {
            if (connCount == 0 && hardwareOk) {
                Notice(Tone.Cyan, "No peers connected yet", "Your hardware is ready. When another phone running GuardVarX is nearby, start discovery to connect.", "Find nearby devices") { s.go("nearby") }
            }
            if (!hardwareOk) {
                Section("Troubleshooting")
                if (!s.bt) Notice(Tone.Red, text = "Turn on Bluetooth. Discovery cannot run without it.", action = "Turn on") { s.requestEnableBluetooth(context) }
                if (!s.wifi) Notice(Tone.Amber, text = "Turn on Wi-Fi for high-bandwidth direct calls.", action = "Turn on Wi-Fi") { s.openWifiSettings(context) }
                if (!nearbyOk) Notice(Tone.Amber, text = "Allow Nearby devices. GuardVarX cannot find peers without it.", action = "Permissions") { s.go("permissions") }
            }
            Notice(Tone.Cyan, text = "Disable battery optimisation for GuardVarX so mesh discovery keeps running in background.", action = "Battery settings") {
                try {
                    val intent = android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    context.startActivity(intent)
                } catch (_: Exception) {
                    val intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
                    context.startActivity(intent)
                }
            }
        }
        GvButton("Retry checks", { running = true }, variant = BtnVariant.Secondary, enabled = !running)
    }
}

@Composable
fun About(s: GvStore) {
    var licenses by remember { mutableStateOf(false) }
    Header("About", onBack = { s.back() })
    Body {
        Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Logo(48.dp)
            Row(Modifier.padding(top = 8.dp)) { Text("GuardVar", style = GVType.H1.copy(fontSize = 19.sp)); Text("X", style = GVType.H1.copy(fontSize = 19.sp, color = GV.Cyan)) }
            Mono("Version 0.1.0 · Autonomous Offline Mesh")
        }

        // Developer Spotlight Card - Compact & Professional
        Section("Developer & Lead Architect")
        GvCard(padding = 10.dp, glow = GV.Cyan) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(GV.Cyan, GV.Violet))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("MV", color = Color.White, fontFamily = GVFonts.Display, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("MrVarXX", style = GVType.H2.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold))
                        Spacer(Modifier.width(6.dp))
                        Chip("Creator", Tone.Cyan)
                    }
                    Text("Full Stack Developer · Lead Architect", style = GVType.Body.copy(color = GV.Cyan, fontSize = 11.5.sp, fontWeight = FontWeight.Medium))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Engineered by MrVarXX as a zero-compromise, offline-first emergency mesh network. Built to ensure human connection survives blackouts, disasters, and grid failures with 100% peer-to-peer privacy.",
                style = GVType.Body.copy(fontSize = 11.5.sp, color = GV.Mute, lineHeight = 16.sp)
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Kotlin & Compose", Tone.Green)
                Chip("BLE Mesh", Tone.Blue)
                Chip("Wi-Fi Direct P2P", Tone.Violet)
            }
        }

        // System Architecture & Specs - Sleek Professional Spec Card
        Section("Autonomous Mesh Architecture")
        GvCard(padding = 10.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Network Type" to "Autonomous Peer-to-Peer Mesh (Ad-hoc)",
                    "Transport" to "Dual-Radio BLE 5.0 + Wi-Fi Direct",
                    "Range" to "10m – 100m (Environment / line-of-sight)",
                    "Zero Cloud" to "100% Serverless · Zero Tracking · Local Sandbox",
                    "Emergency Protocol" to "Multi-hop Mesh SOS Relay with Medical Card"
                ).forEach { (label, value) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = GVType.Small.copy(fontWeight = FontWeight.SemiBold, color = GV.Text))
                        Text(value, style = GVType.Small.copy(color = GV.Cyan, fontSize = 10.5.sp))
                    }
                }
            }
        }

        Section("Emergency Limitations Notice")
        Notice(Tone.Amber, text = "Range depends on hardware and physical barriers. SOS reaches nearby compatible devices or multi-hop relays. GuardVarX does not dial government emergency dispatchers.")

        ListGroup {
            ListRow("Open-source licenses", icon = Icons.Default.Description, tone = Tone.Mute) { licenses = !licenses }
        }
        if (licenses) ListGroup {
            listOf("Jetpack Compose - Apache-2.0", "Kotlin Coroutines - Apache-2.0", "Material Icons - Apache-2.0", "Space Grotesk, Inter, JetBrains Mono - OFL").forEach { ListRow(it) }
        }
    }
}
