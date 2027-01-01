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
        // Automatic STT must detect Amharic in the audio. Do not convert auto to
        // English or any unsupported Latin-only model without evidence.
        val requestedLanguage = language.trim().lowercase()
        require(requestedLanguage in SUPPORTED_LANGUAGES) {
            "Unsupported transcription language: $requestedLanguage"
        }
        val selectedModel = preferences.getTranscriptionModel()
        val mode = preferences.getTranscriptionMode()
        val isAddisConfigured = preferences.getAddisBaseUrl().isNotBlank()

        val ethioLanguage = requestedLanguage == "am" ||
            requestedLanguage in setOf("om", "ti", "sid", "wal")
        val localAddisReady = com.example.data.speech.addis.AddisScribeModelManager
            .getInstance(appContext)
            .isModelDownloaded()

        // Amharic and Ethiopian languages must never be silently sent to an unsupported
        // Whisper model. Prefer a verified local Addis model, then a configured Addis proxy,
        // and otherwise return a precise setup error.
        val engine = when {
            ethioLanguage && mode == "offline" && localAddisReady -> addis
            ethioLanguage && mode == "offline" -> null
            selectedModel == TranscriptionModels.ADDIS_SCRIBE -> {
                if (mode == "offline" && localAddisReady) addis
                else if (isAddisConfigured && mode != "offline") addis
                else null
            }
            ethioLanguage && selectedModel == TranscriptionModels.WHISPER_TINY -> {
                if (isAddisConfigured) addis
                else if (localAddisReady) addis
                else null
            }
            selectedModel == TranscriptionModels.WHISPER_TINY -> whisper
            mode == "online" && isAddisConfigured -> addis
            mode == "offline" -> whisper
            isAddisConfigured && ethioLanguage -> addis
            else -> whisper
        }

        if (engine == null) {
            if (ethioLanguage && localAddisReady) {
                return com.example.data.speech.addis.AddisScribeTranscriptionService.transcribeFile(
                    modelFile = com.example.data.speech.addis.AddisScribeModelManager
                        .getInstance(appContext).getVerifiedModelFile()
                        ?: throw IllegalStateException("The local Addis Scribe model could not be verified."),
                    audioFile = audioFile,
                    language = if (requestedLanguage == "am") "am-ET" else requestedLanguage,
                    threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4),
                ).let { SpeechTranscriptionResult(it) }
            }
            if (mode == "offline" && ethioLanguage) {
                throw IllegalStateException(
                    "No compatible offline Amharic model is installed. Download Addis Scribe or Whisper Tiny from Offline Voice Models."
                )
            }
            throw IllegalStateException(
                "Addis Scribe is an online model. Configure its proxy or download the local Addis Scribe model."
            )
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
