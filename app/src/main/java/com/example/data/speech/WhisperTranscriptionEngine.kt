package com.example.data.speech

import android.content.Context
import com.example.data.ai.ModelDownloadManager
import com.example.domain.model.SpeechTranscriptionResult
import dev.ffmpegkit.whisper.Whisper
import dev.ffmpegkit.whisper.WhisperConfig
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class WhisperTranscriptionEngine(
    context: Context,
    private val downloadManager: ModelDownloadManager = ModelDownloadManager(context)
) : TranscriptionEngine {
    private val appContext = context.applicationContext
    override val modelId: String = TranscriptionModels.WHISPER_TINY

    override suspend fun transcribe(
        audioFile: File,
        language: String,
        startMs: Long?,
        endMs: Long?
    ): SpeechTranscriptionResult {
        val speechModelManager = com.example.data.speech.model.ModelDownloadManager.getInstance(appContext)
        val selectedId = speechModelManager.getSelectedModelId()
        val verifiedFile = speechModelManager.getVerifiedModelFile(selectedId)
        if (verifiedFile != null && verifiedFile.isFile) {
            val text = WhisperTranscriptionService.getInstance(appContext).transcribe(
                audioFile = audioFile,
                modelId = selectedId,
                language = language,
                onProgress = {}
            )
            return SpeechTranscriptionResult(text)
        }
        if (!downloadManager.isWhisperModelReady()) {
            throw IllegalStateException(
                downloadManager.status.value.error ?: "Whisper Tiny is not ready for transcription."
            )
        }
        return transcribeAfterReadiness(audioFile, language, startMs, endMs)
    }

    internal suspend fun transcribeAfterReadiness(
        audioFile: File,
        language: String,
        startMs: Long?,
        endMs: Long?
    ): SpeechTranscriptionResult {
        if (!audioFile.isFile || audioFile.length() == 0L) {
            throw IOException("The selected audio file is missing or empty.")
        }
        if (language !in WHISPER_LANGUAGES) {
            throw IllegalArgumentException("Whisper Tiny does not support language '$language'.")
        }
        val modelFile = downloadManager.getWhisperTinyFile()

        val normalizedAudio = withContext(Dispatchers.IO) {
            WhisperAudioPreprocessor.prepare(appContext, audioFile)
        }
        val model = try {
            Whisper.loadModel(appContext, modelFile.absolutePath)
        } catch (error: LinkageError) {
            normalizedAudio.takeIf { it != audioFile }?.delete()
            throw IllegalStateException("Whisper's native Android runtime could not be loaded.", error)
        } catch (error: OutOfMemoryError) {
            normalizedAudio.takeIf { it != audioFile }?.delete()
            throw IllegalStateException(
                "This device does not have enough memory to load Whisper Tiny. Try Addis Scribe online.",
                error
            )
        } catch (error: Exception) {
            normalizedAudio.takeIf { it != audioFile }?.delete()
            throw IllegalStateException("Whisper Tiny could not load the installed model: ${error.message}", error)
        }
        return try {
            val result = withTimeout(INFERENCE_TIMEOUT_MS) {
                Whisper.transcribe(
                    model,
                    normalizedAudio.absolutePath,
                    WhisperConfig(language = language, threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
                )
            }
            SpeechTranscriptionResult(result.text.trim())
        } catch (error: kotlinx.coroutines.TimeoutCancellationException) {
            throw IOException("Whisper Tiny transcription timed out after 10 minutes.", error)
        } catch (error: OutOfMemoryError) {
            throw IllegalStateException(
                "This device ran out of memory during Whisper Tiny transcription. Try Addis Scribe online.",
                error
            )
        } catch (error: LinkageError) {
            throw IllegalStateException("Whisper's native Android runtime failed during inference.", error)
        } catch (error: Exception) {
            throw IOException("Whisper Tiny transcription failed: ${error.message}", error)
        } finally {
            Whisper.releaseModel(model)
            if (normalizedAudio != audioFile) normalizedAudio.delete()
        }
    }

    companion object {
        private const val INFERENCE_TIMEOUT_MS = 10 * 60 * 1000L
        private val WHISPER_LANGUAGES = setOf(
            "en", "zh", "de", "es", "ru", "ko", "fr", "ja", "pt", "tr", "pl", "ca",
            "nl", "ar", "sv", "it", "id", "hi", "fi", "vi", "he", "uk", "el", "ms",
            "cs", "ro", "da", "hu", "ta", "no", "th", "ur", "hr", "bg", "lt", "mi",
            "ml", "cy", "sk", "te", "fa", "lv", "bn", "sr", "az", "sl", "kn", "et",
            "mk", "br", "eu", "is", "hy", "ne", "mn", "bs", "kk", "sq", "sw", "gl",
            "mr", "pa", "si", "km", "sn", "yo", "so", "af", "oc", "ka", "be", "tg",
            "sd", "gu", "am", "yi", "lo", "uz", "fo", "ht", "ps", "tk", "nn", "mt",
            "sa", "lb", "my", "bo", "tl", "mg", "as", "tt", "haw", "ln", "ha", "ba",
            "jw", "su"
        )
    }
}
