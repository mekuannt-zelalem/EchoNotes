package com.example.util

object SettingsAuthSession {
    var isSettingsUnlocked = false
        private set

    fun unlock() {
        isSettingsUnlocked = true
    }

    fun invalidate() {
        isSettingsUnlocked = false
    }
}
