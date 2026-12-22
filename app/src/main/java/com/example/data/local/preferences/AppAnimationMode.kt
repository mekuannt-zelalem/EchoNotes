package com.example.data.local.preferences

enum class AppAnimationMode(
    val preferenceValue: String,
    val displayName: String,
    val description: String,
    val durationScale: Float
) {
    OFF(
        preferenceValue = "off",
        displayName = "Off",
        description = "Disable nonessential animations and use immediate transitions.",
        durationScale = 0f
    ),
    NORMAL(
        preferenceValue = "normal",
        displayName = "Normal",
        description = "Use the existing EchoNotes animations.",
        durationScale = 1f
    ),
    SMOOTH(
        preferenceValue = "smooth",
        displayName = "Smooth",
        description = "Use smoother, more expressive motion while staying responsive.",
        durationScale = 1.15f
    );

    companion object {
        fun fromPreference(value: String?): AppAnimationMode =
            values().firstOrNull { it.preferenceValue == value } ?: NORMAL
    }
}
