package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Air Code semantic palette. Screens consume these through LocalAirCodeColors.
val LightBackground = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFF8F9FA)
val LightSurfaceSubtle = Color(0xFFF0F1F3)
val LightSurfaceGlass = Color(0xF8F8F9FA)
val LightBorder = Color(0xFFE6E8EB)
val LightTextPrimary = Color(0xFF1B1C1F)
val LightTextSecondary = Color(0xFF6B6F76)
val LightAccentBlue = Color(0xFF2F6FBF)
val LightAccentBlueTint = Color(0xFFEAF1FA)
val LightOnAccent = Color(0xFFFFFFFF)

// Dark palette.
val DarkBackground = Color(0xFF111318)
val DarkSurface = Color(0xFF1B1E24)
val DarkSurfaceSubtle = Color(0xFF252931)
val DarkSurfaceGlass = Color(0xF81B1E24)
val DarkBorder = Color(0xFF2D313A)
val DarkTextPrimary = Color(0xFFECEDEF)
val DarkTextSecondary = Color(0xFF9CA0A8)
val DarkAccentBlue = Color(0xFF8AB4F8)
val DarkAccentBlueTint = Color(0xFF202D40)
val DarkOnAccent = Color(0xFF0E1B2C)

// Semantic status and diff colours.
val StatusWarning = Color(0xFF9A5700)
val StatusDanger = Color(0xFFD9443F)
val StatusSuccess = Color(0xFF2E7D32)
val DarkStatusWarning = Color(0xFFF2B35E)
val DarkStatusDanger = Color(0xFFF28B82)
val DarkStatusSuccess = Color(0xFF81C995)

val DiffAddedBgLight = Color(0xFFE5F3E8)
val DiffAddedTextLight = StatusSuccess
val DiffDeletedBgLight = Color(0xFFFBE9E8)
val DiffDeletedTextLight = StatusDanger
val DiffAddedBgDark = Color(0xFF193326)
val DiffAddedTextDark = DarkStatusSuccess
val DiffDeletedBgDark = Color(0xFF3A2426)
val DiffDeletedTextDark = DarkStatusDanger
