package com.example.data.local.preferences

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InterfaceScalePreferenceTest {
    private lateinit var context: Context

    @Before
    fun clearInterfaceScalePreference() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("echonotes_user_prefs", Context.MODE_PRIVATE)
            .edit()
            .remove("interface_scale")
            .commit()
    }

    @After
    fun restoreDefaultInterfaceScale() {
        context.getSharedPreferences("echonotes_user_prefs", Context.MODE_PRIVATE)
            .edit()
            .remove("interface_scale")
            .commit()
    }

    @Test
    fun `existing users default to standard scale`() {
        val preferences = UserPreferencesManager(context)

        assertEquals(InterfaceScale.DEFAULT, preferences.interfaceScale.value)
        assertEquals(1f, InterfaceScale.DEFAULT.factor)
    }

    @Test
    fun `selected scale is applied immediately and restored by a new manager`() {
        val preferences = UserPreferencesManager(context)
        preferences.setInterfaceScale(InterfaceScale.LARGE)

        assertEquals(InterfaceScale.LARGE, preferences.interfaceScale.value)
        assertEquals(InterfaceScale.LARGE, UserPreferencesManager(context).interfaceScale.value)
    }

    @Test
    fun `unknown saved scale falls back to default`() {
        context.getSharedPreferences("echonotes_user_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("interface_scale", "unrecognized")
            .commit()

        assertEquals(
            InterfaceScale.DEFAULT,
            UserPreferencesManager(context).interfaceScale.value
        )
    }
}
