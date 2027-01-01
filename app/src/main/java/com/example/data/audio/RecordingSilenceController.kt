package com.example.data.audio

import android.content.Context
import android.media.AudioManager
import android.util.Log

/** Temporarily silences system alert streams while microphone recording is active. */
class RecordingSilenceController(context: Context) {
    private val audioManager = context.applicationContext
        .getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val savedVolumes = mutableMapOf<Int, Int>()

    fun muteAlertSounds() {
        val manager = audioManager ?: return
        if (savedVolumes.isNotEmpty()) return

        val alertStreams = intArrayOf(
            AudioManager.STREAM_RING,
            AudioManager.STREAM_NOTIFICATION,
            AudioManager.STREAM_SYSTEM,
            AudioManager.STREAM_ALARM
        )

        for (stream in alertStreams) {
            try {
                savedVolumes[stream] = manager.getStreamVolume(stream)
                manager.setStreamVolume(stream, 0, 0)
            } catch (t: Throwable) {
                Log.w("RecordingSilence", "Could not mute alert stream $stream", t)
            }
        }
    }

    fun restoreAlertSounds() {
        val manager = audioManager ?: return
        for ((stream, volume) in savedVolumes) {
            try {
                manager.setStreamVolume(stream, volume, 0)
            } catch (t: Throwable) {
                Log.w("RecordingSilence", "Could not restore alert stream $stream", t)
            }
        }
        savedVolumes.clear()
    }
}

