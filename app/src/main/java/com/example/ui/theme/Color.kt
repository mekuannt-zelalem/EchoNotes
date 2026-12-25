package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.SwitchDefaults

// Stitch Design System Color Tokens (Light Crisp Alabaster & Dark Obsidian-Indigo)
val WavelogsBackground = Color(0xFFF9F9FA)
val WavelogsCardSurface = Color(0xFFFFFFFF)
val WavelogsAccentOrange = Color(0xFFFF5A26)
val WavelogsDarkPrimary = Color(0xFF1A1C1D)
val WavelogsSecondaryText = Color(0xFF5F5E61)

// Dark Palette Tokens (Stitch Obsidian-Indigo Theme)
val StitchBackgroundDark = Color(0xFF0B0D13)
val StitchSurfaceDark = Color(0xFF131722)
val StitchSurfaceVariantDark = Color(0xFF1E2536)
val StitchCardOutlineDark = Color(0xFF252D40)
val StitchOutlineVariantDark = Color(0xFF2A3347)
val StitchTextPrimaryDark = Color(0xFFF3F5F9)
val StitchTextSecondaryDark = Color(0xFF94A0B8)
val StitchTextMutedDark = Color(0xFF94A0B8)

// Light Palette Tokens (Stitch Crisp Alabaster Theme)
val StitchBackgroundLight = WavelogsBackground
val StitchSurfaceLight = WavelogsCardSurface
val StitchSurfaceVariantLight = Color(0xFFE2E2E3)
val StitchCardOutlineLight = Color(0xFFE8E8E9)
val StitchOutlineVariantLight = Color(0xFFE4BEB4)
val StitchTextPrimaryLight = WavelogsDarkPrimary
val StitchTextSecondaryLight = WavelogsSecondaryText
val StitchTextMutedLight = WavelogsSecondaryText

// Dynamic Color Accessors
val StitchBackground: Color
    get() = if (ThemeManager.isDarkTheme) StitchBackgroundDark else StitchBackgroundLight

val StitchSurface: Color
    get() = if (ThemeManager.isDarkTheme) StitchSurfaceDark else StitchSurfaceLight

val StitchSurfaceVariant: Color
    get() = if (ThemeManager.isDarkTheme) StitchSurfaceVariantDark else StitchSurfaceVariantLight

val StitchCardOutline: Color
    get() = if (ThemeManager.isDarkTheme) StitchCardOutlineDark else StitchCardOutlineLight

val StitchOutlineVariant: Color
    get() = if (ThemeManager.isDarkTheme) StitchOutlineVariantDark else StitchOutlineVariantLight

val StitchTextPrimary: Color
    get() = if (ThemeManager.isDarkTheme) StitchTextPrimaryDark else StitchTextPrimaryLight

val StitchTextSecondary: Color
    get() = if (ThemeManager.isDarkTheme) StitchTextSecondaryDark else StitchTextSecondaryLight

val StitchTextMuted: Color
    get() = if (ThemeManager.isDarkTheme) StitchTextMutedDark else StitchTextMutedLight

fun stitchPrimaryButtonColor(): Color = if (ThemeManager.isDarkTheme) Color(0xFF252D40) else WavelogsAccentOrange

// Stitch Accent and Monochrome Mapping
val StitchPurple: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFF252D40) else WavelogsAccentOrange

val StitchPurpleGradientEnd: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFF1E2536) else Color(0xFFFF7A4D)

val StitchPurpleContainer: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFF1E2536) else Color(0xFFFFFFFF)

val StitchPurpleText: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFF38BDF8) else WavelogsAccentOrange

val StitchCyan: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFF38BDF8) else WavelogsAccentOrange

val StitchCyanContainer: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFF1E2536) else Color(0xFFFFFFFF)

val StitchCyanText: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFF38BDF8) else WavelogsAccentOrange

@Composable
fun stitchSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = if (ThemeManager.isDarkTheme) Color.White else Color(0xFF1A1C1D),
    checkedTrackColor = if (ThemeManager.isDarkTheme) Color(0xFFFF5A26) else Color(0xFFE4E1E6),
    uncheckedThumbColor = if (ThemeManager.isDarkTheme) Color(0xFF94A0B8) else Color(0xFF5F5E61),
    uncheckedTrackColor = if (ThemeManager.isDarkTheme) Color(0xFF1E2536) else Color(0xFFEEEEEF)
)

val StitchGreen = Color(0xFF10B981)
val StitchGreenContainer = Color(0xFF0C3322)

val StitchRed = Color(0xFFF87171)
val StitchRedContainer = Color(0xFF4C1419)

// Backward compatibility tokens
val PrimaryViolet: Color
    get() = StitchPurple
val PrimaryVioletLight: Color
    get() = StitchPurpleGradientEnd
val PrimaryContainerViolet: Color
    get() = StitchPurpleContainer
val AccentSparkle: Color
    get() = StitchPurpleText
val SecondaryTeal: Color
    get() = StitchCyan
val WaveformActive = WavelogsAccentOrange
val WaveformInactive = Color(0xFFFF7A4D)
