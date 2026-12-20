package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class BrstiPalette(
    val isDark: Boolean,
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val recessedBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val shadowDark: Color,
    val shadowLight: Color,
    val outline: Color
)

val LightBrstiPalette = BrstiPalette(
    isDark = false,
    bgTop = IceBgTop,
    bgMid = IceBgMid,
    bgBottom = IceBgBottom,
    surface = NeuSurface,
    surfaceElevated = NeuSurfaceElevated,
    recessedBg = NeuRecessedBg,
    textPrimary = TextNavy,
    textSecondary = TextSlate,
    textMuted = TextMuted,
    shadowDark = NeuShadowDark,
    shadowLight = NeuShadowLight,
    outline = IndigoOutline
)

val DarkBrstiPalette = BrstiPalette(
    isDark = true,
    bgTop = DarkBgTop,
    bgMid = DarkBgMid,
    bgBottom = DarkBgBottom,
    surface = DarkNeuSurface,
    surfaceElevated = DarkNeuSurfaceElevated,
    recessedBg = DarkNeuRecessedBg,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textMuted = DarkTextMuted,
    shadowDark = DarkShadowDark,
    shadowLight = DarkShadowLight,
    outline = DarkOutline
)

val LocalBrstiPalette = staticCompositionLocalOf { LightBrstiPalette }

private val BrstiLightColorScheme = lightColorScheme(
    primary = BrstiRoyalBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7E8FF),
    onPrimaryContainer = TextNavy,
    secondary = BrstiSkyBlue,
    onSecondary = Color.White,
    secondaryContainer = NeuRecessedBg,
    onSecondaryContainer = TextNavy,
    tertiary = BrstiHeartPink,
    onTertiary = TextNavy,
    background = IceBgMid,
    onBackground = TextNavy,
    surface = NeuSurface,
    onSurface = TextNavy,
    surfaceVariant = NeuSurfaceElevated,
    onSurfaceVariant = TextSlate,
    outline = IndigoOutline,
    error = CrimsonError,
    onError = Color.White
)

private val BrstiDarkColorScheme = darkColorScheme(
    primary = BrstiSkyBlue,
    onPrimary = Color(0xFF06162B),
    primaryContainer = Color(0xFF1A355E),
    onPrimaryContainer = DarkTextPrimary,
    secondary = BrstiRoyalBlue,
    onSecondary = Color.White,
    secondaryContainer = DarkNeuRecessedBg,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = BrstiHeartPink,
    onTertiary = DarkTextPrimary,
    background = DarkBgMid,
    onBackground = DarkTextPrimary,
    surface = DarkNeuSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkNeuSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    error = CrimsonError,
    onError = Color.White
)

private val BrstiShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun BrstiTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkBrstiPalette else LightBrstiPalette
    val scheme = if (darkTheme) BrstiDarkColorScheme else BrstiLightColorScheme
    CompositionLocalProvider(LocalBrstiPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography,
            shapes = BrstiShapes,
            content = content
        )
    }
}
