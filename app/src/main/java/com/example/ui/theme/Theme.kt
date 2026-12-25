package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.security.ThemeMode

data class AirCodeExtendedColors(
    val isDark: Boolean,
    val glassSurface: Color,
    val subtleSurface: Color,
    val raisedSurface: Color,
    val insetSurface: Color,
    val hairlineBorder: Color,
    val strongBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accentBlue: Color,
    val accentBluePressed: Color,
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
    glassSurface = LightSurfaceGlass,
    subtleSurface = LightSurfaceSubtle,
    raisedSurface = Color(0xFFFFFFFF),
    insetSurface = Color(0xFFE9EEF5),
    hairlineBorder = LightBorder,
    strongBorder = Color(0xFFD3DBE7),
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    accentBlue = LightAccentBlue,
    accentBluePressed = Color(0xFF194F9E),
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
    glassSurface = DarkSurfaceGlass,
    subtleSurface = DarkSurfaceSubtle,
    raisedSurface = Color(0xFF242C37),
    insetSurface = Color(0xFF12171E),
    hairlineBorder = DarkBorder,
    strongBorder = Color(0xFF3A4655),
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    accentBlue = DarkAccentBlue,
    accentBluePressed = Color(0xFF6C9EDC),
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

private val AirCodeLightScheme = lightColorScheme(
    primary = LightAccentBlue,
    onPrimary = Color.White,
    primaryContainer = LightAccentBlueTint,
    onPrimaryContainer = LightAccentBlue,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceSubtle,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    error = StatusDanger
)

private val AirCodeDarkScheme = darkColorScheme(
    primary = DarkAccentBlue,
    onPrimary = Color(0xFF071A36),
    primaryContainer = DarkAccentBlueTint,
    onPrimaryContainer = DarkAccentBlue,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceSubtle,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    error = DiffDeletedTextDark
)

val AirCodeShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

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
    val colorScheme = if (darkTheme) AirCodeDarkScheme else AirCodeLightScheme

    CompositionLocalProvider(LocalAirCodeColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AirCodeTypography,
            shapes = AirCodeShapes,
            content = content
        )
    }
}
