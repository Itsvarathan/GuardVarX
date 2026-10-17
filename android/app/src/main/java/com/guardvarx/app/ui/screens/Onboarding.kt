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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardvarx.app.core.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.guardvarx.app.data.AVATAR_COLORS
import com.guardvarx.app.data.GvStore
import com.guardvarx.app.data.Perm

@Composable
fun Splash(s: GvStore) {
    LaunchedEffect(s.profile.created) {
        if (s.profile.created) {
            s.replace("home")
        } else {
            delay(1000)
            if (s.route.id == "splash") s.replace(if (s.profile.created) "home" else "ob1")
        }
    }
    Box(Modifier.fillMaxSize().clickable { s.replace(if (s.profile.created) "home" else "ob1") }
        .background(Brush.radialGradient(listOf(GV.Cyan.copy(alpha = 0.12f), GV.Bg))), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Logo(72.dp)
            Row(Modifier.padding(top = 18.dp)) {
                Text("GuardVar", style = GVType.H1.copy(fontSize = 26.sp))
                Text("X", style = GVType.H1.copy(fontSize = 26.sp, color = GV.Cyan))
            }
            Text("The Human Emergency Network", style = GVType.Body.copy(color = GV.Mute))
            Text("No Internet · No Signal · Stay Connected", style = GVType.Mono.copy(color = GV.Cyan.copy(alpha = 0.8f)), modifier = Modifier.padding(top = 24.dp))
        }
    }
}

private val OB = listOf(
    Triple(Icons.Default.WifiOff, "Communicate without internet", "GuardVarX links phones directly to each other. No mobile signal, Wi-Fi router or cloud account is needed for core messaging."),
    Triple(Icons.Default.Radar, "Find people nearby", "Your phone discovers compatible GuardVarX devices using Bluetooth and Wi-Fi Direct, typically within 10 to 100 metres depending on the environment."),
    Triple(Icons.Default.Sos, "An emergency network, honestly", "SOS alerts reach only compatible devices that are in range or connected through a relay chain. GuardVarX does not contact emergency services."),
)

@Composable
fun Onboarding(s: GvStore, step: Int) {
    OnboardingFlow(s, step)
}

@Composable
fun OnboardingFlow(s: GvStore, initialStep: Int = 0) {
    val pagerState = rememberPagerState(initialPage = initialStep.coerceIn(0, OB.lastIndex)) { OB.size }
    val coroutineScope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp)) {
        // Skip option is completely removed as requested
        Spacer(Modifier.height(12.dp))

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { page ->
            val (icon, title, text) = OB[page]
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier.size(118.dp).clip(CircleShape).background(GV.Cyan.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, null, tint = if (page == 2) GV.Red else GV.Cyan, modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.height(24.dp))
                Text(title, style = GVType.H1.copy(fontSize = 19.sp), textAlign = TextAlign.Center)
                Text(text, style = GVType.Body.copy(color = GV.Mute, fontSize = 13.sp), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, start = 8.dp, end = 8.dp))
                if (page == 2) {
                    Spacer(Modifier.height(14.dp))
                    Notice(Tone.Amber, "Range is limited", "Walls, crowds and distance reduce reach. Keep GuardVarX open and discovery enabled for the best results.")
                }
            }
        }

        Row(
            Modifier.align(Alignment.CenterHorizontally).padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(OB.size) { i ->
                Box(
                    Modifier.height(5.dp)
                        .width(if (i == pagerState.currentPage) 22.dp else 5.dp)
                        .clip(CircleShape)
                        .background(if (i == pagerState.currentPage) GV.Cyan else GV.Line)
                )
            }
        }

        val isLast = pagerState.currentPage == OB.size - 1
        GvButton(
            if (isLast) "Get started" else "Continue",
            onClick = {
                if (isLast) {
                    s.replace("perms")
                } else {
                    coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                }
            }
        )
    }
}

private data class PermDef(val key: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val title: String, val why: String, val required: Boolean)
private val PERMS = listOf(
    PermDef("nearby", Icons.Default.Bluetooth, "Nearby devices & Bluetooth", "Discover and connect to GuardVarX phones around you.", true),
    PermDef("mic", Icons.Default.Mic, "Microphone", "Only used during voice and video calls you start or accept.", false),
    PermDef("camera", Icons.Default.Videocam, "Camera", "Only used during video calls. Never in the background.", false),
    PermDef("location", Icons.Default.LocationOn, "Location", "Required by some Android versions for Wi-Fi Direct scanning, and for Safety Radar.", false),
    PermDef("notif", Icons.Default.Notifications, "Notifications", "Show incoming SOS alerts, messages and call requests.", false),
)

/** UNKNOWN → EXPLANATION → REQUESTED → GRANTED | DENIED | PERMANENTLY_DENIED. */
@Composable
fun Permissions(s: GvStore) {
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        com.guardvarx.app.transport.PermissionsHelper.syncAll(context, s.perms)
    }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) {
        com.guardvarx.app.transport.PermissionsHelper.syncAll(context, s.perms)
        s.persist()
    }
    var warn by remember { mutableStateOf(false) }
    val requiredGranted = PERMS.filter { it.required }.all { s.perms[it.key] == Perm.Granted }
    val allGranted = PERMS.all { s.perms[it.key] == Perm.Granted }

    Header("Permissions", "Why GuardVarX asks", onBack = { s.back() })
    Body {
        Text("We explain each permission first. Android will then prompt for system access. You can customize them anytime in Settings.", style = GVType.Small)
        PERMS.forEach { p ->
            PermissionCard(s, p.icon, p.title, p.why, p.required, s.perms[p.key] ?: Perm.Unknown) {
                val manifestList = com.guardvarx.app.transport.PermissionsHelper.getManifestPermissions(p.key)
                if (manifestList.isNotEmpty()) {
                    launcher.launch(manifestList.toTypedArray())
                } else {
                    s.perms[p.key] = Perm.Granted
                }
            }
        }
        if (!requiredGranted && warn) {
            Notice(Tone.Amber, text = "Nearby devices is needed to discover people offline. You can also continue and enable it later in Settings.")
        }
        Spacer(Modifier.height(8.dp))
        GvButton(
            when {
                allGranted -> "Continue to Profile"
                requiredGranted -> "Continue to Profile"
                else -> "Allow Permissions & Continue"
            },
            onClick = {
                com.guardvarx.app.transport.PermissionsHelper.syncAll(context, s.perms)
                val isNearbyOk = s.perms["nearby"] == Perm.Granted
                if (!isNearbyOk) {
                    val allList = com.guardvarx.app.transport.PermissionsHelper.getAllRequiredPermissions()
                    launcher.launch(allList.toTypedArray())
                    warn = true
                } else {
                    s.replace("profileSetup")
                }
            },
            variant = if (requiredGranted || allGranted) BtnVariant.Primary else BtnVariant.Secondary
        )
        if (!requiredGranted && warn) {
            Spacer(Modifier.height(6.dp))
            GvButton("Continue to Profile Anyway", onClick = { s.replace("profileSetup") }, variant = BtnVariant.Ghost)
        }
    }
}

@Composable
fun PermissionCard(s: GvStore, icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, why: String, required: Boolean, state: Perm, onRequest: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    GvCard(padding = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(GV.Cyan.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = GV.Cyan, modifier = Modifier.size(17.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = GVType.Body.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp), modifier = Modifier.weight(1f, fill = false))
                    if (required) { Spacer(Modifier.width(6.dp)); Chip("Required", Tone.Cyan) }
                }
                Text(why, style = GVType.Small.copy(fontSize = 10.5.sp, color = GV.Mute))
            }
            when (state) {
                Perm.Granted -> Chip("Allowed", Tone.Green, dot = true)
                Perm.Denied -> TextButton(onClick = onRequest, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text("Allow", color = GV.Cyan, fontSize = 12.sp) }
                Perm.Permanent -> TextButton(onClick = {
                    val intent = android.content.Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package", context.packageName, null)
                    )
                    context.startActivity(intent)
                }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text("Settings", color = GV.Amber, fontSize = 11.sp) }
                Perm.Unknown -> TextButton(onClick = onRequest, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text("Allow", color = GV.Cyan, fontSize = 12.sp) }
            }
        }
    }
}

fun validateName(n: String): String? {
    val v = n.trim()
    return when {
        v.isEmpty() -> "Enter a display name so nearby people can recognise you."
        v.length < 2 -> "Use at least 2 characters."
        !Regex("^[A-Za-z0-9 .\\-]+$").matches(v) -> "Use letters, numbers, spaces, dots or hyphens only."
        else -> null
    }
}

private val BLOOD_TYPES = listOf("O+", "A+", "B+", "AB+", "O-", "A-", "B-", "AB-")


@Composable
fun AvatarPicker(selected: Int, name: String, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AVATAR_COLORS.forEachIndexed { i, c ->
            Box(Modifier.clip(CircleShape).border(2.dp, if (i == selected) c else Color.Transparent, CircleShape).clickable { onSelect(i) }.padding(2.dp)) {
                Avatar(name, c, 32.dp)
            }
        }
    }
}

@Composable
private fun ContactInputRow(
    num: Int,
    label: String,
    value: String,
    onChange: (String) -> Unit,
    isError: Boolean,
    isRequired: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(if (isRequired) "$label Contact Number * (Required)" else "$label Contact Number (Optional)", fontSize = 11.5.sp) },
        leadingIcon = {
            Box(
                Modifier.size(22.dp).clip(CircleShape).background(
                    if (value.length >= 5) GV.Green.copy(alpha = 0.18f)
                    else if (isRequired) GV.Cyan.copy(alpha = 0.15f)
                    else GV.Mute.copy(alpha = 0.12f)
                ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "$num",
                    color = if (value.length >= 5) GV.Green else if (isRequired) GV.Cyan else GV.Mute,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        trailingIcon = if (value.length >= 5) {
            { Icon(Icons.Default.CheckCircle, null, tint = GV.Green, modifier = Modifier.size(16.dp)) }
        } else null,
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = GV.Cyan,
            unfocusedBorderColor = if (isError) GV.Red else if (value.isNotEmpty()) GV.Cyan.copy(alpha = 0.45f) else GV.Line,
            focusedLabelColor = GV.Cyan,
            cursorColor = GV.Cyan,
            focusedContainerColor = GV.Surface2,
            unfocusedContainerColor = GV.Surface2
        )
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSetup(s: GvStore) {
    var name by remember { mutableStateOf(s.profile.name.ifEmpty { "Ur Guard" }) }
    var avatar by remember { mutableIntStateOf(s.profile.avatar.coerceIn(0, AVATAR_COLORS.lastIndex)) }
    var photoUri by remember { mutableStateOf(s.profile.photoUri) }
    var blood by remember { mutableStateOf(s.profile.blood.ifEmpty { "O+" }) }

    val existingParts = s.profile.emergencyContact.split(" · ", ", ").map { it.trim().filter { c -> c.isDigit() } }
    var contact1 by remember { mutableStateOf(existingParts.getOrNull(0) ?: "") }
    var contact2 by remember { mutableStateOf(existingParts.getOrNull(1) ?: "") }
    var contact3 by remember { mutableStateOf(existingParts.getOrNull(2) ?: "") }

    var medical by remember { mutableStateOf(s.profile.medical.ifEmpty { "None" }) }
    var area by remember { mutableStateOf(s.profile.area) }
    var emergencyNote by remember { mutableStateOf(s.profile.emergencyNote) }
    var devId by remember { mutableStateOf(s.profile.devId.takeIf { it.isNotBlank() && it != "GVX-A4C1-9E07" } ?: com.guardvarx.app.data.generateDevId()) }
    var touched by remember { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current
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
                photoUri = croppedPath
                cropTargetUri = null
                s.notify("Profile photo cropped & updated!", Tone.Green)
            }
        )
    }

    val isNameValid = name.trim().length >= 2 && validateName(name) == null
    val isBloodValid = blood.isNotBlank()
    // 1 number star la iruntha pothum (Contact 1 required, 2 & 3 optional)
    val isContact1Valid = contact1.length >= 5
    val isContact2Valid = contact2.isEmpty() || contact2.length >= 5
    val isContact3Valid = contact3.isEmpty() || contact3.length >= 5
    val isAreaValid = area.trim().length >= 3
    val isMedicalValid = medical.trim().isNotEmpty()

    val isAllStarredValid = isNameValid && isBloodValid && isContact1Valid && isContact2Valid && isContact3Valid && isAreaValid && isMedicalValid

    // 5 mandatory starred fields (20% each)
    val requiredItems = listOf(isNameValid, isBloodValid, isContact1Valid, isAreaValid, isMedicalValid)
    val strength = ((requiredItems.count { it }.toFloat() / requiredItems.size) * 100).toInt()
    val err = validateName(name)

    Header("Emergency Profile", onBack = { s.back() })
    Body {
        // Compact Strength HUD
        GvCard(padding = 10.dp, glow = if (isAllStarredValid) GV.Green else GV.Cyan) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (isAllStarredValid) Icons.Default.Verified else Icons.Default.Security,
                    null,
                    tint = if (isAllStarredValid) GV.Green else GV.Cyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Profile Strength: $strength%", style = GVType.H2.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (isAllStarredValid) GV.Green else GV.Text), modifier = Modifier.weight(1f))
                if (isAllStarredValid) Chip("100% Ready", Tone.Green)
            }
            LinearProgressIndicator(
                progress = { strength / 100f },
                modifier = Modifier.fillMaxWidth().height(5.dp).padding(top = 6.dp).clip(CircleShape),
                color = if (isAllStarredValid) GV.Green else GV.Cyan,
                trackColor = GV.Line
            )
        }

        // Centered Avatar & Photo Selection Card
        GvCard(padding = 14.dp) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Centered Main Avatar with prominent unclipped Camera / Edit badge
                Box(
                    modifier = Modifier
                        .padding(6.dp)
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { photoPicker.launch("image/*") }
                ) {
                    Avatar(
                        name = name,
                        color = AVATAR_COLORS.getOrElse(avatar) { AVATAR_COLORS[0] },
                        size = 68.dp,
                        photoUri = photoUri
                    )
                    // Camera / Edit badge floating prominently at bottom right
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 4.dp, y = 4.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(GV.Cyan)
                            .border(2.dp, GV.Surface2, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (photoUri != null) Icons.Default.Edit else Icons.Default.CameraAlt,
                            contentDescription = "Edit photo",
                            tint = Color(0xFF090B0E),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                if (photoUri != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Crop / Edit",
                            style = GVType.Small.copy(color = GV.Cyan, fontWeight = FontWeight.SemiBold),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { cropTargetUri = photoUri }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        Text("·", color = GV.Mute)
                        Text(
                            "Remove",
                            style = GVType.Small.copy(color = GV.Red, fontWeight = FontWeight.Medium),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { photoUri = null }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Text(
                        "Tap photo to upload or pick avatar color",
                        style = GVType.Small.copy(color = GV.Mute, fontSize = 11.5.sp)
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Centered 5 Avatar Colors with Balanced Spacing
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AVATAR_COLORS.forEachIndexed { i, c ->
                        val isSelected = (photoUri == null && avatar == i)
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .clip(CircleShape)
                                .border(
                                    2.dp,
                                    if (isSelected) GV.Cyan else Color.Transparent,
                                    CircleShape
                                )
                                .clickable {
                                    avatar = i
                                    photoUri = null
                                }
                                .padding(3.dp)
                        ) {
                            Avatar(name, c, 34.dp)
                        }
                    }
                }
            }
        }

        // Identity
        GvField("Display name *", name, { name = it; touched = true }, error = if (touched) err else null)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Node ID: ", style = GVType.Small.copy(color = GV.Mute))
                Mono(devId, GV.Cyan)
            }
            IconBtn(Icons.Default.Refresh, "Regenerate ID", {
                devId = com.guardvarx.app.data.generateDevId()
            }, tint = GV.Cyan)
        }

        // Blood Group
        Text("Blood Group *", style = GVType.Small.copy(fontWeight = FontWeight.Medium, color = GV.Text))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BLOOD_TYPES.forEach { b ->
                Chip(b, if (blood == b) Tone.Red else Tone.Mute) { blood = if (blood == b) "" else b }
            }
        }

        // 1 Single Premium Emergency Contacts Box (1 Required, 2 Optional)
        GvCard(padding = 10.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ContactPhone, null, tint = GV.Cyan, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("Emergency Contacts * (1 Required)", style = GVType.Body.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp))
            }
            Spacer(Modifier.height(8.dp))
            ContactInputRow(
                1,
                "Primary",
                contact1,
                { contact1 = it.filter { c -> c.isDigit() }.take(15); touched = true },
                touched && !isContact1Valid,
                isRequired = true
            )
            Spacer(Modifier.height(6.dp))
            ContactInputRow(
                2,
                "Secondary",
                contact2,
                { contact2 = it.filter { c -> c.isDigit() }.take(15); touched = true },
                contact2.isNotEmpty() && !isContact2Valid,
                isRequired = false
            )
            Spacer(Modifier.height(6.dp))
            ContactInputRow(
                3,
                "Backup",
                contact3,
                { contact3 = it.filter { c -> c.isDigit() }.take(15); touched = true },
                contact3.isNotEmpty() && !isContact3Valid,
                isRequired = false
            )
        }

        GvField(
            "Medical Info / Allergies *",
            medical,
            { medical = it; touched = true },
            singleLine = false,
            placeholder = "e.g. Asthma, Penicillin Allergy, or None",
            error = if (touched && !isMedicalValid) "Required (enter 'None' if none)" else null
        )

        GvField(
            "Area / Landmark *",
            area,
            { area = it; touched = true },
            placeholder = "e.g. Anna Nagar, Chennai",
            error = if (touched && !isAreaValid) "Required (min 3 chars)" else null
        )

        GvField(
            "SOS Note (Optional)",
            emergencyNote,
            { emergencyNote = it },
            singleLine = false,
            placeholder = "e.g. Please bring asthma inhaler"
        )

        Spacer(Modifier.height(6.dp))
        GvButton(
            if (isAllStarredValid) "Save and continue (100% Ready)" else "Fill required (*) fields to continue ($strength%)",
            onClick = {
                touched = true
                if (isAllStarredValid) {
                    val finalName = name.trim().ifEmpty { "Ur Guard" }
                    val finalBlood = blood.ifEmpty { "O+" }
                    val combinedContacts = listOf(contact1, contact2, contact3).filter { it.isNotBlank() }.joinToString(" · ")
                    val finalMedical = medical.trim().ifEmpty { "None" }
                    val finalArea = area.trim().ifEmpty { "Local Area" }

                    s.profile = s.profile.copy(
                        name = finalName,
                        avatar = avatar,
                        photoUri = photoUri,
                        devId = devId,
                        blood = finalBlood,
                        emergencyContact = combinedContacts,
                        medical = finalMedical,
                        area = finalArea,
                        emergencyNote = emergencyNote.trim(),
                        created = true
                    )
                    s.persist()
                    s.go("profileConfirm")
                }
            },
            enabled = isAllStarredValid,
            variant = if (isAllStarredValid) BtnVariant.Success else BtnVariant.Secondary
        )
    }
}

@Composable
fun ProfileConfirm(s: GvStore) {
    val p = s.profile
    Header("Confirm Emergency Profile", onBack = { s.back() })
    Body {
        GvCard(glow = GV.Green) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(p.name, AVATAR_COLORS.getOrElse(p.avatar) { AVATAR_COLORS[0] }, 76.dp, photoUri = p.photoUri)
                Text(p.name, style = GVType.H1.copy(fontSize = 20.sp), modifier = Modifier.padding(top = 10.dp))
                Mono(p.devId, GV.Cyan)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip(if (p.blood.isNotBlank()) "Blood: ${p.blood}" else "Blood: N/A", Tone.Red)
                    Chip("100% Emergency Ready", Tone.Green, dot = true)
                }
            }
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = GV.Line)
            Spacer(Modifier.height(10.dp))
            ListGroup {
                ListRow("Emergency Contact", p.emergencyContact.ifEmpty { "Not specified" }, Icons.Default.ContactPhone, Tone.Green)
                ListRow("Medical Notes", p.medical.ifEmpty { "None" }, Icons.Default.MedicalServices, Tone.Red)
                ListRow("Area / Landmark", p.area.ifEmpty { "Nearby" }, Icons.Default.LocationCity, Tone.Cyan)
            }
        }
        Text("Nearby GuardVarX users and first responders will see this profile during emergency discovery and SOS broadcasts.", style = GVType.Small)
        GvButton("Confirm & Enter GuardVarX", {
            s.profile = s.profile.copy(created = true)
            s.persist()
            s.log("Emergency profile created with 100% readiness", Tone.Green)
            s.reset("home")
        }, variant = BtnVariant.Success)
    }
}
