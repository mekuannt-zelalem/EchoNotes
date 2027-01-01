package com.example.data.ai

import android.content.Context
import com.example.data.local.preferences.UserPreferencesManager
import com.example.data.speech.model.ModelDownloadManager as OfflineModelDownloadManager
import com.example.data.speech.addis.AddisScribeModelManager

/**
 * Single source of truth for free/open-source model availability.
 *
 * Priority:
 * 1. Verified local Whisper GGML model for normal multilingual STT
 * 2. Verified local Addis Scribe model for Amharic/STT
 * 3. Configured open-source Qwen/Addis proxy
 * 4. Android speech recognition for live English/Amharic fallback
 * 5. Offline extractive chat/summary fallback
 */
object OpenSourceModelPolicy {

    data class Status(
        val qwenConfigured: Boolean,
        val addisProxyConfigured: Boolean,
        val whisperInstalled: Boolean,
        val addisLocalInstalled: Boolean,
        val androidLiveAvailable: Boolean = true,
        val explanation: String
    )

    fun status(context: Context): Status {
        val appContext = context.applicationContext
        val prefs = UserPreferencesManager.getInstance(appContext)
        val hybrid = HybridAiClient(appContext)
        val whisperInstalled = OfflineModelDownloadManager.getInstance(appContext)
            .isWhisperModelReadyForTranscription()
        val addisLocalInstalled = AddisScribeModelManager.getInstance(appContext).isModelDownloaded()
        val qwenConfigured = hybrid.isQwenConfigured()
        val addisProxyConfigured = hybrid.isAddisConfigured()

        val explanation = buildList {
            if (whisperInstalled) add("Whisper Base/Small installed")
            if (addisLocalInstalled) add("Addis Scribe local model installed")
            if (qwenConfigured) add("Open-source Qwen backend configured")
            if (addisProxyConfigured) add("Addis Scribe proxy configured")
            if (none { it.endsWith("configured") || it.startsWith("Whisper") || it.startsWith("Addis") }) {
                add("Android/live fallback available")
            }
        }.joinToString(" • ")

        return Status(
            qwenConfigured = qwenConfigured,
            addisProxyConfigured = addisProxyConfigured,
            whisperInstalled = whisperInstalled,
            addisLocalInstalled = addisLocalInstalled,
            explanation = explanation.ifBlank { "No open-source model is configured. Android live fallback is available." }
        )
    }
}
