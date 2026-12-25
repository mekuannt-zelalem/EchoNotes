package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.SwitchDefaults

// Wavelogs Design System Color Tokens (Light Reference)
val WavelogsBackground = Color(0xFFF8F8F8)
val WavelogsCardSurface = Color(0xFFFFFFFF)
val WavelogsAccentOrange = Color(0xFFFC6800)
val WavelogsDarkPrimary = Color(0xFF202020)
val WavelogsSecondaryText = Color(0xFF888888)

// Dark Palette Tokens (Wavelogs Clean Dark Theme)
val StitchBackgroundDark = Color(0xFF121212)
val StitchSurfaceDark = Color(0xFF1E1E1E)
val StitchSurfaceVariantDark = Color(0xFF252525)
val StitchCardOutlineDark = Color(0xFF333333)
val StitchOutlineVariantDark = Color(0xFF333333)
val StitchTextPrimaryDark = Color(0xFFFFFFFF)
val StitchTextSecondaryDark = Color(0xFFBDBDBD)
val StitchTextMutedDark = Color(0xFFBDBDBD)

// Light Palette Tokens (Wavelogs Clean Reference)
val StitchBackgroundLight = WavelogsBackground
val StitchSurfaceLight = WavelogsCardSurface
val StitchSurfaceVariantLight = Color(0xFFEEEEEE)
val StitchCardOutlineLight = Color(0xFFEEEEEE)
val StitchOutlineVariantLight = Color(0xFFEEEEEE)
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

fun stitchPrimaryButtonColor(): Color = if (ThemeManager.isDarkTheme) Color(0xFF252525) else WavelogsAccentOrange

// Wavelogs Accent and Monochrome Mapping
val StitchPurple: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFF252525) else WavelogsAccentOrange

val StitchPurpleGradientEnd: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFF252525) else WavelogsAccentOrange

val StitchPurpleContainer: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFF252525) else Color(0xFFFFFFFF)

val StitchPurpleText: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFFFFFFFF) else WavelogsAccentOrange

val StitchCyan: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFF252525) else WavelogsAccentOrange

val StitchCyanContainer: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFF252525) else Color(0xFFFFFFFF)

val StitchCyanText: Color
    get() = if (ThemeManager.isDarkTheme) Color(0xFFFFFFFF) else WavelogsAccentOrange

@Composable
fun stitchSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = if (ThemeManager.isDarkTheme) Color.White else Color(0xFF202020),
    checkedTrackColor = if (ThemeManager.isDarkTheme) Color(0xFF777777) else Color(0xFF404040),
    uncheckedThumbColor = if (ThemeManager.isDarkTheme) Color(0xFFBDBDBD) else Color(0xFF888888),
    uncheckedTrackColor = if (ThemeManager.isDarkTheme) Color(0xFF333333) else Color(0xFFDDDDDD)
)

val StitchGreen = Color(0xFF00E676)
val StitchGreenContainer = Color(0xFF0C3322)

val StitchRed = Color(0xFFFF5252)
val StitchRedContainer = Color(0xFF33141E)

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
val WaveformInactive = Color(0xFFFFCCAA)
