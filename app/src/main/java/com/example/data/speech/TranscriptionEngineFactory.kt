package com.example.data.speech

import android.content.Context
import com.example.data.ai.HybridAiClient
import com.example.data.ai.ModelDownloadManager
import com.example.data.local.preferences.UserPreferencesManager
import com.example.domain.model.SpeechTranscriptionResult
import java.io.File

class TranscriptionEngineFactory(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = UserPreferencesManager.getInstance(appContext)
    private val hybridAiClient = HybridAiClient(appContext)
    private val modelDownloads = ModelDownloadManager(appContext)
    private val addis = AddisScribeTranscriptionEngine(preferences, hybridAiClient)
    private val whisper = WhisperTranscriptionEngine(appContext, modelDownloads)

    suspend fun transcribe(
        audioFile: File,
        language: String,
        startMs: Long? = null,
        endMs: Long? = null
    ): SpeechTranscriptionResult {
        require(audioFile.isFile && audioFile.length() > 0L) {
            "The selected audio file is missing or empty."
        }
        val requestedLanguage = if (language == "auto") "am" else language
        require(requestedLanguage in SUPPORTED_LANGUAGES) {
            "Unsupported transcription language: $requestedLanguage"
        }
        val selectedModel = preferences.getTranscriptionModel()
        val mode = preferences.getTranscriptionMode()
        val isEthiopian = requestedLanguage in ETHIOPIAN_LANGUAGES

        val engine = when {
            selectedModel == TranscriptionModels.SHOOK_TINY_AMHARIC -> {
                if (requestedLanguage != "am") {
                    throw IllegalStateException("Shook Tiny supports Amharic only.")
                }
                throw IllegalStateException(
                    "Shook Tiny has no verified Android model conversion/runtime and cannot run offline. ${addisAlternativeMessage()}"
                )
            }
            selectedModel == TranscriptionModels.ADDIS_SCRIBE -> {
                requireOnlineMode(mode, TranscriptionModels.ADDIS_SCRIBE)
                addis
            }
            selectedModel == TranscriptionModels.WHISPER_TINY -> {
                if (isEthiopian) {
                    if (mode == "offline") {
                        throw IllegalStateException(
                            "Whisper Tiny does not support Ethiopian languages offline. Change mode to Online or Automatic to use Addis Scribe."
                        )
                    }
                    addis
                } else {
                    requireOfflineMode(mode, TranscriptionModels.WHISPER_TINY)
                    whisper
                }
            }
            mode == "online" -> addis
            mode == "offline" && isEthiopian -> {
                if (language == "am") {
                    throw IllegalStateException(
                        "No compatible offline Amharic model is installed. Shook Tiny is not convertible to the supported Android runtime. ${addisAlternativeMessage()}"
                    )
                }
                throw IllegalStateException(
                    "No offline model is available for $requestedLanguage. ${addisAlternativeMessage()}"
                )
            }
            mode == "offline" -> whisper
            isEthiopian -> addis
            else -> whisper
        }

        if (engine === whisper) {
            if (!modelDownloads.isWhisperModelReady()) {
                if (mode != "offline" &&
                    requestedLanguage in AddisScribeTranscriptionEngine.ADDIS_LANGUAGES &&
                    preferences.getAddisBaseUrl().isNotBlank()
                ) {
                    return addis.transcribe(audioFile, requestedLanguage, startMs, endMs)
                }
                val detail = modelDownloads.status.value.error ?: "Whisper Tiny is not ready."
                throw IllegalStateException("$detail ${addisAlternativeMessage()}")
            }
            return whisper.transcribeAfterReadiness(audioFile, requestedLanguage, startMs, endMs)
        }
        return engine.transcribe(audioFile, requestedLanguage, startMs, endMs)
    }

    private fun requireOnlineMode(mode: String, modelId: String) {
        if (mode == "offline") {
            throw IllegalStateException("$modelId is online-only; change transcription mode to Online or Automatic.")
        }
    }

    private fun requireOfflineMode(mode: String, modelId: String) {
        if (mode == "online") {
            throw IllegalStateException("$modelId is an offline model; change transcription mode to Offline or Automatic.")
        }
    }

    private fun addisAlternativeMessage(): String =
        if (preferences.getAddisBaseUrl().isBlank()) {
            "Configure the Addis Scribe proxy in Voice Models settings."
        } else {
            "Select Online or Automatic mode to use your configured Addis Scribe proxy."
        }

    companion object {
        private val ETHIOPIAN_LANGUAGES = setOf("am", "om", "ti", "sid", "wal")
        private val SUPPORTED_LANGUAGES = setOf(
            "am", "om", "ti", "sid", "wal", "en", "fr", "es", "de", "it", "pt", "ru",
            "zh", "ja", "ko", "ar", "hi", "sw", "tr", "nl", "pl", "uk", "vi", "id",
            "bn", "fa", "he", "el", "sv", "no", "da", "fi", "ca", "cs", "ro", "hu",
            "ta", "th", "hr", "bg", "ms", "af", "oc", "ka", "be", "tg", "sd", "gu",
            "yi", "lo", "uz", "fo", "ht", "ps", "tk", "nn", "mt", "sa", "lb", "my",
            "bo", "tl", "mg", "as", "tt", "haw", "ln", "ha", "ba", "jw", "su", "mi",
            "ml", "cy", "sk", "te", "br", "eu", "is", "hy", "ne", "mn", "bs", "kk",
            "sq", "gl", "mr", "pa", "si", "km", "sn", "yo", "so", "kn", "et", "mk",
            "lt", "lv", "sr", "az", "sl"
        )
    }
}
