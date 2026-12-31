package com.example.data.speech

import com.example.domain.model.SpeechTranscriptionResult
import java.io.File

object TranscriptionModels {
    const val AUTOMATIC = "automatic"
    const val ADDIS_SCRIBE = "addis-scribe"
    const val WHISPER_TINY = "whisper-tiny"
    const val SHOOK_TINY_AMHARIC = "shook-tiny-amharic"
}

data class TranscriptionModelInfo(
    val id: String,
    val name: String,
    val provider: String,
    val languages: String,
    val online: Boolean,
    val verifiedSizeBytes: Long? = null,
    val available: Boolean = true,
    val availabilityMessage: String? = null
)

object TranscriptionModelCatalog {
    val models = listOf(
        TranscriptionModelInfo(
            id = TranscriptionModels.ADDIS_SCRIBE,
            name = "Addis Scribe",
            provider = "Addis AI",
            languages = "Amharic (am), Afaan Oromoo (om), Tigrinya (ti), Sidama (sid), Wolaytta (wal); English and French",
            online = true
        ),
        TranscriptionModelInfo(
            id = TranscriptionModels.WHISPER_TINY,
            name = "Whisper Tiny (multilingual)",
            provider = "OpenAI weights via whisper.cpp",
            languages = "99 multilingual languages, including English; not the English-only checkpoint",
            online = false,
            verifiedSizeBytes = 77_691_713L
        ),
        TranscriptionModelInfo(
            id = TranscriptionModels.SHOOK_TINY_AMHARIC,
            name = "Shook Tiny Amharic (optional)",
            provider = "Hugging Face: b1n1yam/shook-tiny-amharic-600hr",
            languages = "Amharic (am)",
            online = false,
            available = false,
            availabilityMessage = "This Transformers checkpoint has no verified Android conversion/runtime path in this app."
        )
    )
}

interface TranscriptionEngine {
    val modelId: String

    suspend fun transcribe(
        audioFile: File,
        language: String,
        startMs: Long? = null,
        endMs: Long? = null
    ): SpeechTranscriptionResult
}
