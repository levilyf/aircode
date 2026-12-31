package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.security.ThemeMode
import com.example.ui.components.AirPopupHost

data class AirCodeExtendedColors(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val fill: Color,
    val border: Color,
    val text: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val danger: Color,
    val success: Color,
    // Compatibility aliases used by existing components.
    val glassSurface: Color,
    val subtleSurface: Color,
    val raisedSurface: Color,
    val insetSurface: Color,
    val hairlineBorder: Color,
    val textPrimary: Color,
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
    surface = LightSurface,
    fill = LightSurfaceSubtle,
    border = LightBorder,
    text = LightTextPrimary,
    textSecondary = LightTextSecondary,
    accent = LightAccentBlue,
    onAccent = LightOnAccent,
    danger = StatusDanger,
    success = StatusSuccess,
    glassSurface = LightSurfaceGlass,
    subtleSurface = LightSurfaceSubtle,
    raisedSurface = LightSurface,
    insetSurface = LightSurfaceSubtle,
    hairlineBorder = LightBorder,
    textPrimary = LightTextPrimary,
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
    surface = DarkSurface,
    fill = DarkSurfaceSubtle,
    border = DarkBorder,
    text = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    accent = DarkAccentBlue,
    onAccent = DarkOnAccent,
    danger = DarkStatusDanger,
    success = DarkStatusSuccess,
    glassSurface = DarkSurfaceGlass,
    subtleSurface = DarkSurfaceSubtle,
    raisedSurface = DarkSurface,
    insetSurface = DarkSurfaceSubtle,
    hairlineBorder = DarkBorder,
    textPrimary = DarkTextPrimary,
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
    CompositionLocalProvider(
        LocalAirCodeColors provides if (darkTheme) DarkExtended else LightExtended
    ) {
        AirPopupHost(content = content)
    }
}
