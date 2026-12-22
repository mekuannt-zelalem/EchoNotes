package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.local.preferences.UserPreferencesManager

private val StitchDarkColorScheme = darkColorScheme(
    primary = StitchPurple,
    onPrimary = Color.White,
    primaryContainer = StitchPurpleContainer,
    onPrimaryContainer = StitchPurpleText,
    secondary = StitchCyan,
    onSecondary = Color.Black,
    secondaryContainer = StitchCyanContainer,
    onSecondaryContainer = StitchCyanText,
    tertiary = StitchPurpleGradientEnd,
    onTertiary = Color.White,
    background = StitchBackgroundDark,
    onBackground = StitchTextPrimaryDark,
    surface = StitchSurfaceDark,
    onSurface = StitchTextPrimaryDark,
    surfaceVariant = StitchSurfaceVariantDark,
    onSurfaceVariant = StitchTextSecondaryDark,
    outline = StitchCardOutlineDark,
    outlineVariant = StitchOutlineVariantDark
)

private val StitchLightColorScheme = lightColorScheme(
    primary = StitchPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFECE6FE),
    onPrimaryContainer = StitchPurple,
    secondary = Color(0xFF007A8A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6F8FF),
    onSecondaryContainer = Color(0xFF004953),
    tertiary = StitchPurpleGradientEnd,
    onTertiary = Color.White,
    background = StitchBackgroundLight,
    onBackground = StitchTextPrimaryLight,
    surface = StitchSurfaceLight,
    onSurface = StitchTextPrimaryLight,
    surfaceVariant = StitchSurfaceVariantLight,
    onSurfaceVariant = StitchTextSecondaryLight,
    outline = StitchCardOutlineLight,
    outlineVariant = StitchOutlineVariantLight
)

@Composable
fun EchoNotesTheme(
    darkTheme: Boolean = ThemeManager.isDarkTheme,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) StitchDarkColorScheme else StitchLightColorScheme
    val context = LocalContext.current
    val preferences = UserPreferencesManager.getInstance(context)
    val scale by preferences.interfaceScale.collectAsState()
    val batterySaverEnabled by preferences.batterySaverEnabled.collectAsState()
    val animationMode by preferences.animationMode.collectAsState()
    val baseDensity = LocalDensity.current
    val scaledDensity = Density(
        density = baseDensity.density * scale.factor,
        fontScale = baseDensity.fontScale
    )
    val performanceAppearance = PerformanceAppearanceState(
        batterySaverEnabled = batterySaverEnabled,
        animationMode = animationMode
    )

    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalMinimumInteractiveComponentSize provides (48.dp / scale.factor),
        LocalPerformanceAppearance provides performanceAppearance
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = ThemeManager.isDarkTheme,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    EchoNotesTheme(darkTheme = darkTheme, dynamicColor = dynamicColor, content = content)
}
