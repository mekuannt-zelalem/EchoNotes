package com.example.data.speech

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackgroundTranscriptionChannelTest {

    @Test
    fun `silent channel is low importance without sound or vibration`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BackgroundTranscriptionManager.ensureSilentNotificationChannel(context)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = manager.getNotificationChannel(BackgroundTranscriptionManager.CHANNEL_ID)

        assertNotNull("Silent processing channel should be created", channel)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel!!.importance)
        assertNull("Silent processing channel must not play a sound", channel.sound)
        assertFalse("Silent processing channel must not vibrate", channel.shouldVibrate())
    }

    @Test
    fun `legacy sounding channel is removed during migration`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val legacy = NotificationChannel(
            BackgroundTranscriptionManager.LEGACY_CHANNEL_ID,
            "Legacy",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(legacy)

        BackgroundTranscriptionManager.ensureSilentNotificationChannel(context)

        assertNull(
            "Legacy channel with immutable system sound must be deleted",
            manager.getNotificationChannel(BackgroundTranscriptionManager.LEGACY_CHANNEL_ID)
        )
        assertNotNull(manager.getNotificationChannel(BackgroundTranscriptionManager.CHANNEL_ID))
    }
}
