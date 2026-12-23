package com.example.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.local.preferences.AppAnimationMode

data class PerformanceAppearanceState(
    val batterySaverEnabled: Boolean = false,
    val animationMode: AppAnimationMode = AppAnimationMode.NORMAL
) {
    val effectiveAnimationMode: AppAnimationMode
        get() = if (batterySaverEnabled) AppAnimationMode.OFF else animationMode

    val decorativeAnimationsEnabled: Boolean
        get() = effectiveAnimationMode != AppAnimationMode.OFF
}

val LocalPerformanceAppearance = staticCompositionLocalOf {
    PerformanceAppearanceState()
}
