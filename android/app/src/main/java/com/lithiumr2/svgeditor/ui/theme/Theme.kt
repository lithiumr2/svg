package com.lithiumr2.svgeditor.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object GrayPalette {
    val BgRoot = Color(0xFF0F0F0F)
    val BgSurface = Color(0xFF141414)
    val BgElevated = Color(0xFF1A1A1A)
    val BgHover = Color(0xFF242424)
    val Border = Color(0xFF333333)
    val BorderSubtle = Color(0xFF242424)
    val TextMuted = Color(0xFF666666)
    val TextSecondary = Color(0xFF999999)
    val TextPrimary = Color(0xFFE0E0E0)
    val TextBright = Color(0xFFFFFFFF)
}

private val MonochromeScheme = darkColorScheme(
    primary = GrayPalette.TextBright,
    onPrimary = GrayPalette.BgRoot,
    secondary = GrayPalette.TextSecondary,
    onSecondary = GrayPalette.BgRoot,
    background = GrayPalette.BgRoot,
    onBackground = GrayPalette.TextPrimary,
    surface = GrayPalette.BgSurface,
    onSurface = GrayPalette.TextPrimary,
    surfaceVariant = GrayPalette.BgElevated,
    onSurfaceVariant = GrayPalette.TextSecondary,
    outline = GrayPalette.Border
)

private val MonochromeTypography = Typography(
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        color = GrayPalette.TextPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        color = GrayPalette.TextSecondary
    )
)

@Composable
fun SvgEditorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MonochromeScheme,
        typography = MonochromeTypography,
        content = content
    )
}
