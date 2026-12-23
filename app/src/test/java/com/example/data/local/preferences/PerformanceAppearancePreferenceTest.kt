package com.example.data.local.preferences

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PerformanceAppearancePreferenceTest {
    private lateinit var context: Context

    @Before
    fun clearPerformanceAppearancePreferences() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("echonotes_user_prefs", Context.MODE_PRIVATE)
            .edit()
            .remove("battery_saver_enabled")
            .remove("animation_mode")
            .commit()
    }

    @After
    fun restoreDefaultPerformanceAppearance() {
        context.getSharedPreferences("echonotes_user_prefs", Context.MODE_PRIVATE)
            .edit()
            .remove("battery_saver_enabled")
            .remove("animation_mode")
            .commit()
    }

    @Test
    fun `existing users default to battery saver off and normal animations`() {
        val preferences = UserPreferencesManager(context)

        assertFalse(preferences.batterySaverEnabled.value)
        assertEquals(AppAnimationMode.NORMAL, preferences.animationMode.value)
    }

    @Test
    fun `settings update immediately and persist for a new manager`() {
        val preferences = UserPreferencesManager(context)
        preferences.setBatterySaverEnabled(true)
        preferences.setAnimationMode(AppAnimationMode.SMOOTH)

        assertEquals(true, preferences.batterySaverEnabled.value)
        assertEquals(AppAnimationMode.SMOOTH, preferences.animationMode.value)

        val restoredPreferences = UserPreferencesManager(context)
        assertEquals(true, restoredPreferences.batterySaverEnabled.value)
        assertEquals(AppAnimationMode.SMOOTH, restoredPreferences.animationMode.value)
    }

    @Test
    fun `unknown animation mode falls back to normal`() {
        context.getSharedPreferences("echonotes_user_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("animation_mode", "unexpected")
            .commit()

        assertEquals(
            AppAnimationMode.NORMAL,
            UserPreferencesManager(context).animationMode.value
        )
    }
}
