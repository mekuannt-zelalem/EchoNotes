package com.example.data.local.preferences

enum class InterfaceScale(
    val preferenceValue: String,
    val factor: Float,
    val displayName: String,
    val description: String
) {
    SMALL("small", 0.92f, "Small", "Compact controls and spacing"),
    DEFAULT("default", 1f, "Default", "The standard EchoNotes interface"),
    LARGE("large", 1.12f, "Large", "Larger text and touch-friendly controls");

    companion object {
        fun fromPreference(value: String?): InterfaceScale =
            values().firstOrNull { it.preferenceValue == value } ?: DEFAULT
    }
}
