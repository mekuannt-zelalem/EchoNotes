package com.example.data.speech

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BackgroundTranscriptionActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val noteId = intent.getStringExtra(EXTRA_NOTE_ID) ?: return
        when (intent.action) {
            ACTION_CANCEL -> BackgroundTranscriptionManager.cancelTask(noteId)
            ACTION_RETRY -> BackgroundTranscriptionManager.retryTask(noteId)
        }
    }

    companion object {
        const val EXTRA_NOTE_ID = "note_id"
        const val ACTION_CANCEL = "com.example.action.CANCEL_TRANSCRIPTION"
        const val ACTION_RETRY = "com.example.action.RETRY_TRANSCRIPTION"
    }
}
