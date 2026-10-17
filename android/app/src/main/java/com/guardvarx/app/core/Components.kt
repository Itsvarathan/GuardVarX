package com.guardvarx.app.core

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Top header with optional back button and trailing actions. */
@Composable
fun Header(title: String, sub: String? = null, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconBtn(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack) else Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(title, style = GVType.H2)
            if (sub != null) Text(sub, style = GVType.Small)
        }
        actions()
    }
}

/** Scrollable body with compact gutters and room for the floating nav bar. */
@Composable
fun Body(modifier: Modifier = Modifier, bottomPad: Dp = 96.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun IconBtn(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = GV.Text) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onClick).background(Color.White.copy(alpha = 0.04f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(17.dp)) }
}

@Composable
fun GvCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, glow: Color? = null, padding: Dp = 13.dp, brush: Brush? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    var m = modifier.fillMaxWidth().clip(shape)
    m = if (brush != null) m.background(brush) else m.background(GV.Surface)
    m = m.border(BorderStroke(1.dp, glow?.copy(alpha = 0.35f) ?: Color(0x18FFFFFF)), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun Chip(text: String, tone: Tone = Tone.Mute, dot: Boolean = false, onClick: (() -> Unit)? = null) {
    val c = tone.color
    var m = Modifier.clip(CircleShape).background(c.copy(alpha = 0.12f)).border(1.dp, c.copy(alpha = 0.3f), CircleShape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(m.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dot) { Box(Modifier.size(5.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(5.dp)) }
        Text(text, color = c, fontFamily = GVFonts.Body, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}


enum class BtnVariant { Primary, Secondary, Danger, Ghost, Success, Sos }

@Composable
fun GvButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, variant: BtnVariant = BtnVariant.Primary, enabled: Boolean = true, icon: ImageVector? = null) {
    val (bg, fg) = when (variant) {
        BtnVariant.Primary -> GV.Blue to Color.White
        BtnVariant.Secondary -> GV.Surface2 to GV.Text
        BtnVariant.Danger -> GV.DarkRed to Color.White
        BtnVariant.Ghost -> Color.Transparent to GV.Mute
        BtnVariant.Success -> GV.Green to Color(0xFF04120B)
        BtnVariant.Sos -> Color.Transparent to Color.White
    }
    val buttonModifier = if (variant == BtnVariant.Sos) {
        modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFFA80E26), // Luminous crimson ruby
                        Color(0xFF6B0616), // Rich dark red
                        Color(0xFF38020A)  // Dark volcanic wine
                    )
                ),
                shape = RoundedCornerShape(12.dp)
            )
    } else {
        modifier.fillMaxWidth().heightIn(min = 44.dp)
    }
    Button(
        onClick = onClick, enabled = enabled, modifier = buttonModifier,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = bg,
            contentColor = fg,
            disabledContainerColor = Color.White.copy(alpha = 0.04f),
            disabledContentColor = GV.Mute
        ),
        border = when (variant) {
            BtnVariant.Secondary -> BorderStroke(1.dp, Color(0x18FFFFFF))
            BtnVariant.Sos -> BorderStroke(1.2.dp, Color(0xFFFF3B5C).copy(alpha = 0.65f))
            BtnVariant.Danger -> BorderStroke(1.2.dp, Color(0xFFFF3355).copy(alpha = 0.45f))
            else -> null
        },
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
        Text(
            text,
            fontFamily = if (variant == BtnVariant.Sos) GVFonts.Display else GVFonts.Body,
            fontWeight = if (variant == BtnVariant.Sos) FontWeight.Bold else FontWeight.Medium,
            fontSize = 13.5.sp,
            letterSpacing = if (variant == BtnVariant.Sos) 0.8.sp else 0.sp
        )
    }
}

@Composable
fun ButtonRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
fun Section(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title.uppercase(), style = GVType.Mono.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp, color = GV.Mute), modifier = Modifier.weight(1f))
        if (action != null) Text(action, color = GV.Cyan, fontSize = 12.sp, modifier = Modifier.clickable(onClick = onAction))
    }
}

@Composable
fun ListGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(GV.Surface).border(1.dp, Color(0x16FFFFFF), RoundedCornerShape(16.dp)),
        content = content,
    )
}

@Composable
fun ListRow(
    title: String, sub: String? = null, icon: ImageVector? = null, tone: Tone = Tone.Blue, danger: Boolean = false,
    leading: (@Composable () -> Unit)? = null, right: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null,
) {
    var m = Modifier.fillMaxWidth()
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(m.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            leading != null -> { leading(); Spacer(Modifier.width(10.dp)) }
            icon != null -> {
                val c = if (danger) GV.Red else tone.color
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(c.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = c, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(10.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = GVType.Body.copy(fontWeight = FontWeight.Medium, fontSize = 13.sp, color = if (danger) GV.Red else GV.Text))
            if (sub != null) Text(sub, style = GVType.Small.copy(fontSize = 11.sp))
        }
        if (right != null) right() else if (onClick != null) Icon(Icons.Default.ChevronRight, null, tint = GV.Mute, modifier = Modifier.size(17.dp))
    }
}

@Composable
fun Notice(tone: Tone, title: String? = null, text: String, action: String? = null, onAction: () -> Unit = {}) {
    val c = tone.color
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = 0.08f)).border(1.dp, c.copy(alpha = 0.3f), RoundedCornerShape(14.dp)).padding(12.dp),
    ) {
        if (title != null) Text(title, color = c, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Text(text, style = GVType.Small.copy(color = GV.Text.copy(alpha = 0.85f), fontSize = 11.sp), modifier = Modifier.padding(top = 2.dp))
        if (action != null) Text(action, color = c, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp).clickable(onClick = onAction))
    }
}

@Composable
fun Empty(icon: ImageVector, title: String, text: String, action: String? = null, onAction: () -> Unit = {}, secondary: String? = null, onSecondary: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.05f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = GV.Mute, modifier = Modifier.size(24.dp))
        }
        Text(title, style = GVType.H2, modifier = Modifier.padding(top = 12.dp))
        Text(text, style = GVType.Small, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp))
        if (action != null) { Spacer(Modifier.height(14.dp)); GvButton(action, onAction) }
        if (secondary != null) { Spacer(Modifier.height(6.dp)); GvButton(secondary, onSecondary, variant = BtnVariant.Secondary) }
    }
}

@Composable
fun Avatar(name: String, color: Color, size: Dp = 36.dp, photoUri: String? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val bitmap = androidx.compose.runtime.remember(photoUri) {
        if (!photoUri.isNullOrBlank()) {
            try {
                if (photoUri.startsWith("content://") || photoUri.startsWith("file://")) {
                    val uri = android.net.Uri.parse(photoUri)
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        android.graphics.BitmapFactory.decodeStream(stream)
                    }
                } else {
                    val file = java.io.File(photoUri)
                    if (file.exists()) android.graphics.BitmapFactory.decodeFile(file.absolutePath) else null
                }
            } catch (_: Exception) {
                null
            }
        } else null
    }

    if (bitmap != null) {
        androidx.compose.foundation.Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = name,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .border(1.dp, color.copy(alpha = 0.5f), CircleShape)
        )
    } else {
        val initials = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "G" }
        Box(Modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.2f)).border(1.dp, color.copy(alpha = 0.5f), CircleShape), contentAlignment = Alignment.Center) {
            Text(initials, color = color, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.36f).sp, fontFamily = GVFonts.Display)
        }
    }
}

@Composable
fun Mono(text: String, color: Color = GV.Mute) = Text(text, style = GVType.Mono.copy(color = color))

@Composable
fun GvSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = GV.Green, checkedThumbColor = Color.White, uncheckedTrackColor = GV.Surface2, uncheckedBorderColor = GV.Line))
}

@Composable
fun GvField(label: String, value: String, onChange: (String) -> Unit, error: String? = null, hint: String? = null, placeholder: String? = null, singleLine: Boolean = true, number: Boolean = false) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label, fontSize = 12.sp) }, singleLine = singleLine, isError = error != null,
        placeholder = placeholder?.let { { Text(it, color = GV.Mute, fontSize = 12.sp) } },
        supportingText = (error ?: hint)?.let { { Text(it, fontSize = 10.sp) } },
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = GV.Cyan, unfocusedBorderColor = GV.Line, focusedLabelColor = GV.Cyan, cursorColor = GV.Cyan),
    )
}

/** Generic confirm dialog used for destructive actions. */
@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, cancel: String = "Cancel", danger: Boolean = true) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = GV.Surface2,
        title = { Text(title, style = GVType.H2) }, text = { Text(text, style = GVType.Body.copy(color = GV.Mute)) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm, color = if (danger) GV.Red else GV.Green, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(cancel, color = GV.Text) } },
    )
}

@Composable
fun Stat(n: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.035f)).border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(12.dp)).padding(8.dp)) {
        Text(n, color = color, fontFamily = GVFonts.Mono, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(label, style = GVType.Small.copy(fontSize = 10.sp))
    }
}

@Composable
fun SelectTile(title: String, sub: String?, selected: Boolean, onClick: () -> Unit, color: Color = GV.Cyan) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (selected) color.copy(alpha = 0.1f) else GV.Surface)
            .border(1.dp, if (selected) color.copy(alpha = 0.6f) else Color(0x18FFFFFF), shape).clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) { Text(title, style = GVType.Body.copy(fontWeight = FontWeight.Medium, fontSize = 13.sp)); if (sub != null) Text(sub, style = GVType.Small.copy(fontSize = 11.sp)) }
        RadioButton(selected, onClick, colors = RadioButtonDefaults.colors(selectedColor = color))
    }
}
