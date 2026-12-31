package com.example.data.speech

import android.content.Context
import com.example.data.speech.model.ModelDownloadManager
import com.example.data.speech.model.WhisperModelSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class WhisperTranscriptionService private constructor(context: Context) {
    private val applicationContext = context.applicationContext
    private val modelManager = ModelDownloadManager.getInstance(applicationContext)
    private val transcriptionMutex = Mutex()
    private val inferenceExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "EchoNotes-Whisper").apply {
            priority = Thread.NORM_PRIORITY - 1
        }
    }

    suspend fun transcribe(
        audioFile: File,
        modelId: String,
        language: String,
        onProgress: (Int) -> Unit
    ): String = transcriptionMutex.withLock {
        currentCoroutineContext().ensureActive()
        require(language in SUPPORTED_LANGUAGES) {
            "Whisper supports automatic detection, English, and Amharic in this recording mode."
        }
        val spec = WhisperModelSpec.findById(modelId)
            ?: throw IllegalArgumentException("The selected Whisper model is not supported.")
        val modelFile = modelManager.getVerifiedModelFile(modelId)
            ?: throw IOException(
                "${spec.name} is not downloaded or failed its integrity check. " +
                    "Download and verify it in Settings > Offline voice models before using offline transcription."
            )
        if (!audioFile.isFile || audioFile.length() <= 0L) {
            throw IOException("The recording is missing or empty.")
        }

        val engine = NativeWhisperTranscriptionEngine()
        try {
            withContext(Dispatchers.IO) {
                engine.initialize(modelFile.absolutePath)
            }

            val transcriptChunks = mutableListOf<String>()
            val progressLock = Any()
            var latestProgress = 0
            fun reportProgress(value: Int) {
                val progress = synchronized(progressLock) {
                    val next = value.coerceIn(0, 100)
                    if (next > latestProgress) latestProgress = next
                    latestProgress
                }
                onProgress(progress)
            }

            WhisperAudioDecoder(
                chunkDurationSeconds = spec.recommendedChunkSeconds,
                overlapDurationSeconds = 1
            ).decode(
                file = audioFile,
                onChunk = { chunk, expectedSamples ->
                    currentCoroutineContext().ensureActive()
                    coroutineScope {
                        val progressJob = launch {
                            var previousProgress = -1
                            while (isActive) {
                                val percent = engine.progressPercent()
                                if (percent != previousProgress) {
                                    previousProgress = percent
                                    reportProgress(
                                        transcriptionProgress(
                                            chunk = chunk,
                                            expectedSamples = expectedSamples,
                                            nativePercent = percent
                                        )
                                    )
                                }
                                delay(PROGRESS_POLL_MILLIS)
                            }
                        }
                        try {
                            val text = transcribeChunk(
                                engine,
                                chunk.samples,
                                language,
                                spec.recommendedThreadCount
                            )
                            if (text.isNotBlank()) transcriptChunks += text
                            reportProgress(
                                transcriptionProgress(
                                    chunk = chunk,
                                    expectedSamples = expectedSamples,
                                    nativePercent = 100
                                )
                            )
                        } finally {
                            progressJob.cancelAndJoin()
                        }
                    }
                },
                onProgress = { decodePercent ->
                    reportProgress(decodePercent * DECODING_PROGRESS_MAX / 100)
                }
            )

            currentCoroutineContext().ensureActive()
            val transcript = WhisperTranscriptMerger.merge(transcriptChunks)
            if (transcript.isBlank()) {
                throw IllegalStateException("Whisper did not detect speech in this recording.")
            }
            reportProgress(100)
            transcript
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                engine.release()
            }
        }
    }

    private suspend fun transcribeChunk(
        engine: NativeWhisperTranscriptionEngine,
        samples: FloatArray,
        language: String,
        threadCount: Int
    ): String = suspendCancellableCoroutine { continuation ->
        val future = inferenceExecutor.submit {
            try {
                val transcript = engine.transcribe(
                    samples = samples,
                    language = language,
                    threadCount = threadCount
                )
                continuation.resume(transcript)
            } catch (error: Throwable) {
                continuation.resumeWithException(error)
            }
        }
        continuation.invokeOnCancellation {
            engine.requestCancellation()
            future.cancel(false)
        }
    }

    private fun transcriptionProgress(
        chunk: WhisperAudioChunk,
        expectedSamples: Long?,
        nativePercent: Int
    ): Int {
        val total = expectedSamples?.takeIf { it > 0L } ?: return DECODING_PROGRESS_MAX +
            (INFERENCE_PROGRESS_MAX - DECODING_PROGRESS_MAX) * nativePercent / 100
        val completedSamples = chunk.startSample +
            chunk.samples.size.toLong() * nativePercent.coerceIn(0, 100) / 100L
        return DECODING_PROGRESS_MAX +
            (INFERENCE_PROGRESS_MAX - DECODING_PROGRESS_MAX) *
            (completedSamples * 100L / total).coerceIn(0L, 100L).toInt() / 100
    }

    companion object {
        private const val THREAD_COUNT = 2
        private const val PROGRESS_POLL_MILLIS = 250L
        private const val DECODING_PROGRESS_MAX = 15
        private const val INFERENCE_PROGRESS_MAX = 99
        private val SUPPORTED_LANGUAGES = setOf("auto", "en", "am")

        @Volatile
        private var instance: WhisperTranscriptionService? = null

        fun getInstance(context: Context): WhisperTranscriptionService {
            val applicationContext = context.applicationContext
            return instance ?: synchronized(this) {
                instance ?: WhisperTranscriptionService(applicationContext).also { instance = it }
            }
        }
    }
}

internal object WhisperTranscriptMerger {
    fun merge(chunks: List<String>): String {
        var merged = ""
        chunks.forEach { chunk ->
            val next = chunk.trim()
            if (next.isNotBlank()) {
                merged = if (merged.isBlank()) next else appendWithOverlap(merged, next)
            }
        }
        return merged.replace(Regex("\\s+([,.!?;:\\u1361\\u1362\\u1363\\u1364\\u1365\\u1366\\u1367\\u1368])"), "${'$'}1")
    }

    private fun appendWithOverlap(previous: String, next: String): String {
        val previousWords = previous.trim().split(WHITESPACE)
        val nextWords = next.trim().split(WHITESPACE)
        val maxOverlap = minOf(MAX_OVERLAP_WORDS, previousWords.size, nextWords.size)
        var overlap = 0
        for (candidate in maxOverlap downTo 1) {
            val suffix = previousWords.takeLast(candidate).map(::normalizedWord)
            val prefix = nextWords.take(candidate).map(::normalizedWord)
            if (suffix == prefix &&
                (candidate > 1 || (suffix.firstOrNull()?.length ?: 0) >= MIN_SINGLE_WORD_OVERLAP)
            ) {
                overlap = candidate
                break
            }
        }
        return (previousWords + nextWords.drop(overlap)).joinToString(" ")
    }

    private fun normalizedWord(word: String): String =
        word.lowercase().trim { !it.isLetterOrDigit() }

    private val WHITESPACE = Regex("\\s+")
    private const val MAX_OVERLAP_WORDS = 12
    private const val MIN_SINGLE_WORD_OVERLAP = 5
}

