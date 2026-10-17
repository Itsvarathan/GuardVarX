package com.guardvarx.app.core

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.guardvarx.app.R

object GV {
    val Bg = Color(0xFF08090C)
    val Surface = Color(0xFF12141A)
    val Surface2 = Color(0xFF171D2B)
    val Line = Color(0x14FFFFFF)
    val Text = Color(0xFFF5F7FF)
    val Mute = Color(0xFFAAB4C5)
    val Red = Color(0xFFFF2E51)
    val DarkRed = Color(0xFF8B0018)
    val DarkRedGlow = Color(0xFF5A000F)
    val Crimson = Color(0xFFA80C25)
    val Cyan = Color(0xFF00D2FF)
    val Green = Color(0xFF00F59B)
    val Blue = Color(0xFF287BFF)
    val Amber = Color(0xFFFF9900)
    val Violet = Color(0xFFA855F7)
}

enum class Tone(val color: Color) {
    Blue(GV.Blue), Green(GV.Green), Cyan(GV.Cyan), Red(GV.Red), Amber(GV.Amber), Violet(GV.Violet), Mute(GV.Mute)
}

object GVFonts {
    val Display = FontFamily(
        Font(R.font.space_grotesk, FontWeight.Medium),
        Font(R.font.space_grotesk, FontWeight.SemiBold),
        Font(R.font.space_grotesk, FontWeight.Bold),
    )
    val Body = FontFamily(
        Font(R.font.inter, FontWeight.Normal),
        Font(R.font.inter, FontWeight.Medium),
        Font(R.font.inter, FontWeight.SemiBold),
        Font(R.font.inter, FontWeight.Bold),
    )
    val Mono = FontFamily(
        Font(R.font.jetbrains_mono, FontWeight.Normal),
        Font(R.font.jetbrains_mono, FontWeight.Medium),
    )
}

object GVType {
    val H1 = TextStyle(fontFamily = GVFonts.Display, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 23.sp, color = GV.Text)
    val H2 = TextStyle(fontFamily = GVFonts.Display, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp, color = GV.Text)
    val Body = TextStyle(fontFamily = GVFonts.Body, fontSize = 13.sp, lineHeight = 18.sp, color = GV.Text)
    val Small = TextStyle(fontFamily = GVFonts.Body, fontSize = 11.sp, lineHeight = 15.sp, color = GV.Mute)
    val Mono = TextStyle(fontFamily = GVFonts.Mono, fontSize = 11.sp, color = GV.Mute)
}

private val baseTypography = Typography()
private val gvTypography = Typography(
    displayLarge = baseTypography.displayLarge.copy(fontFamily = GVFonts.Display),
    displayMedium = baseTypography.displayMedium.copy(fontFamily = GVFonts.Display),
    displaySmall = baseTypography.displaySmall.copy(fontFamily = GVFonts.Display),
    headlineLarge = baseTypography.headlineLarge.copy(fontFamily = GVFonts.Display),
    headlineMedium = baseTypography.headlineMedium.copy(fontFamily = GVFonts.Display),
    headlineSmall = baseTypography.headlineSmall.copy(fontFamily = GVFonts.Display),
    titleLarge = baseTypography.titleLarge.copy(fontFamily = GVFonts.Display),
    titleMedium = baseTypography.titleMedium.copy(fontFamily = GVFonts.Display),
    titleSmall = baseTypography.titleSmall.copy(fontFamily = GVFonts.Display),
    bodyLarge = baseTypography.bodyLarge.copy(fontFamily = GVFonts.Body),
    bodyMedium = baseTypography.bodyMedium.copy(fontFamily = GVFonts.Body),
    bodySmall = baseTypography.bodySmall.copy(fontFamily = GVFonts.Body),
    labelLarge = baseTypography.labelLarge.copy(fontFamily = GVFonts.Body),
    labelMedium = baseTypography.labelMedium.copy(fontFamily = GVFonts.Body),
    labelSmall = baseTypography.labelSmall.copy(fontFamily = GVFonts.Body),
)

@Composable
fun GuardVarXTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = GV.Blue, secondary = GV.Cyan, tertiary = GV.Green,
            background = GV.Bg, surface = GV.Surface, onSurface = GV.Text, onBackground = GV.Text,
            error = GV.Red,
        ),
        typography = gvTypography,
        content = content,
    )
}
