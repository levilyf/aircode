package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.security.ThemeMode

data class AirCodeExtendedColors(
    val isDark: Boolean,
    val canvas: Color,
    val glassSurface: Color,
    val subtleSurface: Color,
    val raisedSurface: Color,
    val insetSurface: Color,
    val hairlineBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accentBlue: Color,
    val accentBlueTint: Color,
    val diffAddedBg: Color,
    val diffAddedText: Color,
    val diffDeletedBg: Color,
    val diffDeletedText: Color,
    val statusWarning: Color,
    val statusDanger: Color,
    val statusSuccess: Color
)

private val LightExtended = AirCodeExtendedColors(
    isDark = false,
    canvas = LightBackground,
    glassSurface = LightSurfaceGlass,
    subtleSurface = LightSurfaceSubtle,
    raisedSurface = Color(0xFFFFFFFF),
    insetSurface = Color(0xFFE9EEF5),
    hairlineBorder = LightBorder,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    accentBlue = LightAccentBlue,
    accentBlueTint = LightAccentBlueTint,
    diffAddedBg = DiffAddedBgLight,
    diffAddedText = DiffAddedTextLight,
    diffDeletedBg = DiffDeletedBgLight,
    diffDeletedText = DiffDeletedTextLight,
    statusWarning = StatusWarning,
    statusDanger = StatusDanger,
    statusSuccess = StatusSuccess
)

private val DarkExtended = AirCodeExtendedColors(
    isDark = true,
    canvas = DarkBackground,
    glassSurface = DarkSurfaceGlass,
    subtleSurface = DarkSurfaceSubtle,
    raisedSurface = Color(0xFF282E37),
    insetSurface = Color(0xFF171B21),
    hairlineBorder = Color(0xFF343B45),
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    accentBlue = DarkAccentBlue,
    accentBlueTint = DarkAccentBlueTint,
    diffAddedBg = DiffAddedBgDark,
    diffAddedText = DiffAddedTextDark,
    diffDeletedBg = DiffDeletedBgDark,
    diffDeletedText = DiffDeletedTextDark,
    statusWarning = DarkStatusWarning,
    statusDanger = DarkStatusDanger,
    statusSuccess = DarkStatusSuccess
)

val LocalAirCodeColors = staticCompositionLocalOf { LightExtended }

@Composable
fun AirCodeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val extended = if (darkTheme) DarkExtended else LightExtended
    CompositionLocalProvider(LocalAirCodeColors provides extended, content = content)
}
