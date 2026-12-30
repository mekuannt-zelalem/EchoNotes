package com.example.data.speech

import com.example.data.ai.HybridAiClient
import com.example.data.local.preferences.UserPreferencesManager
import com.example.domain.model.SpeechTranscriptionResult
import java.io.File

class AddisScribeTranscriptionEngine(
    private val preferences: UserPreferencesManager,
    private val hybridAiClient: HybridAiClient
) : TranscriptionEngine {
    override val modelId: String = TranscriptionModels.ADDIS_SCRIBE

    override suspend fun transcribe(
        audioFile: File,
        language: String,
        startMs: Long?,
        endMs: Long?
    ): SpeechTranscriptionResult {
        require(language in ADDIS_LANGUAGES) {
            "Addis Scribe does not support language '$language'. Select Whisper Tiny offline if it supports this language."
        }
        if (preferences.getAddisBaseUrl().isBlank()) {
            throw IllegalStateException(
                "Addis Scribe is an online model. Configure the Addis API proxy in Voice Models settings."
            )
        }
        return hybridAiClient.transcribeWithAddisScribe(audioFile, language)
    }

    companion object {
        val ADDIS_LANGUAGES = setOf("am", "om", "ti", "sid", "wal", "en", "fr")
    }
}
