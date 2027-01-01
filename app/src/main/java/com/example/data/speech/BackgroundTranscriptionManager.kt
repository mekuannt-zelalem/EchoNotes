package com.example.data.speech

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.data.local.files.FileStorageManager
import com.example.data.speech.addis.AddisScribeModelManager
import com.example.data.speech.addis.AddisScribeModelSpec
import com.example.data.speech.addis.AddisScribeTranscriptionService
import com.example.domain.model.AiAnalysisResult
import com.example.domain.model.Note
import com.example.domain.repository.AiIntelligenceRepository
import com.example.domain.repository.NoteRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class BackgroundProcessingTask(
    val noteId: String,
    val noteTitle: String,
    val status: String,
    val isComplete: Boolean = false,
    val isFailed: Boolean = false,
    val isCancelled: Boolean = false,
    val progressPercent: Int? = null,
    val canCancel: Boolean = false,
    val canRetry: Boolean = false
)

/**
 * Singleton service that manages asynchronous background speech-to-text transcription,
 * AI executive summary, and note synthesis.
 * This runs completely off the UI thread and does not block the user from navigating or using any screen.
 * Displays notifications / in-app alerts when processing finishes.
 */
object BackgroundTranscriptionManager {
    private const val TAG = "BackgroundTranscription"
    private const val CHANNEL_ID = "echonotes_transcription_channel"
    private const val NOTIFICATION_ID_BASE = 2000

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _activeTasks = MutableStateFlow<Map<String, BackgroundProcessingTask>>(emptyMap())
    val activeTasks: StateFlow<Map<String, BackgroundProcessingTask>> = _activeTasks.asStateFlow()

    private val _completionEvents = MutableSharedFlow<BackgroundProcessingTask>(replay = 1)
    val completionEvents: SharedFlow<BackgroundProcessingTask> = _completionEvents.asSharedFlow()

    private val runningJobs = ConcurrentHashMap<String, CompletableJob>()
    private val retryRequests = ConcurrentHashMap<String, RetryRequest>()

    private data class RetryRequest(
        val context: Context,
        val durationSeconds: Long,
        val category: String,
        val liveTranscript: String,
        val spokenCommands: List<String>,
        val audioFilePath: String?,
        val offlineWhisperModelId: String?,
        val offlineWhisperLanguage: String,
        val translationLanguage: String?,
        val noteRepository: NoteRepository,
        val aiRepository: AiIntelligenceRepository,
        val fileStorageManager: FileStorageManager
    )

    fun startBackgroundTranscription(
        context: Context,
        noteId: String,
        durationSeconds: Long,
        category: String,
        liveTranscript: String,
        spokenCommands: List<String> = emptyList(),
        audioFilePath: String? = null,
        offlineWhisperModelId: String? = null,
        offlineWhisperLanguage: String = "auto",
        translationLanguage: String? = null,
        noteRepository: NoteRepository,
        aiRepository: AiIntelligenceRepository,
        fileStorageManager: FileStorageManager
    ) {
        val taskJob = SupervisorJob()
        if (runningJobs.putIfAbsent(noteId, taskJob) != null) {
            taskJob.cancel()
            return
        }
        retryRequests[noteId] = RetryRequest(
            context.applicationContext,
            durationSeconds,
            category,
            liveTranscript,
            spokenCommands,
            audioFilePath,
            offlineWhisperModelId,
            offlineWhisperLanguage,
            translationLanguage,
            noteRepository,
            aiRepository,
            fileStorageManager
        )

        initNotificationChannel(context)

        val initialTitle = if (liveTranscript.isNotBlank() && liveTranscript.length > 5) {
            val firstSentence = liveTranscript.split(Regex("[.!?\\n]")).firstOrNull()?.trim() ?: ""
            if (firstSentence.length in 5..35) firstSentence
            else if (firstSentence.length > 35) firstSentence.take(32) + "..."
            else liveTranscript.take(28) + "..."
        } else {
            "$category Voice Note"
        }

        updateTask(
            BackgroundProcessingTask(
                noteId = noteId,
                noteTitle = initialTitle,
                status = "Transcribing audio in background...",
                isComplete = false
            )
        )

        showNotification(
            context,
            noteId,
            initialTitle,
            if (offlineWhisperModelId == null) {
                "Transcribing audio in background..."
            } else {
                "Preparing local Whisper transcription..."
            },
            canCancel = offlineWhisperModelId != null
        )

        scope.launch(taskJob) {
            var currentPhase = if (offlineWhisperModelId == null) {
                "transcription"
            } else {
                "offline Whisper transcription"
            }
            try {
                val audioFile = audioFilePath?.let(::File) ?: fileStorageManager.getAudioFile(noteId)
                if (offlineWhisperModelId != null) {
                    val completedTask = processOfflineWhisper(
                        context = context,
                        noteId = noteId,
                        noteTitle = initialTitle,
                        category = category,
                        audioFile = audioFile,
                        modelId = offlineWhisperModelId,
                        language = offlineWhisperLanguage,
                        noteRepository = noteRepository,
                        aiRepository = aiRepository,
                        fileStorageManager = fileStorageManager
                    )
                    runningJobs.remove(noteId, taskJob)
                    updateTask(completedTask)
                    retryRequests.remove(noteId)
                    showNotification(context, noteId, completedTask.noteTitle, completedTask.status)
                    _completionEvents.emit(completedTask)
                    return@launch
                }

                var resolvedTranscript = liveTranscript.trim()

                // Live recognition is only a fast preview. Re-transcribe the captured audio
                // when it is blank or too short to represent the full recording.
                val needsAudioVerification = resolvedTranscript.length < 20 &&
                    System.currentTimeMillis() >= 0L
                if (needsAudioVerification && audioFile.exists() && audioFile.length() > 0) {
                    updateTask(
                        BackgroundProcessingTask(
                            noteId = noteId,
                            noteTitle = initialTitle,
                            status = "Transcribing speech in its original language...",
                            isComplete = false
                        )
                    )
                    showNotification(context, noteId, initialTitle, "Transcribing speech in its original language...")

                    val audioTranscript = retryNetworkRequest {
                        aiRepository.transcribeAudioFallback(audioFile.absolutePath)
                    }
                    if (audioTranscript.isNotBlank()) {
                        resolvedTranscript = VoiceCommandParser.removeCommandPhrases(
                            audioTranscript.trim(),
                            spokenCommands
                        )
                    }
                }
                resolvedTranscript = VoiceCommandParser.removeCommandPhrases(resolvedTranscript, spokenCommands)
                retryRequests.computeIfPresent(noteId) { _, request ->
                    request.copy(liveTranscript = resolvedTranscript)
                }
                var translatedTranscript = ""
                var translationFailure: String? = null
                if (resolvedTranscript.isNotBlank()) {
                    currentPhase = "translation"
                    val containsAmharic = resolvedTranscript.any { it in '\u1200'..'\u137F' }
                    val targetLang = translationLanguage ?: if (containsAmharic) "en" else "am"
                    val targetLabel = if (targetLang == "am") "Amharic (አማርኛ)" else "English"

                    updateTask(
                        BackgroundProcessingTask(
                            noteId = noteId,
                            noteTitle = initialTitle,
                            status = "Translating transcript to $targetLabel...",
                            isComplete = false
                        )
                    )
                    try {
                        translatedTranscript = translateTranscript(
                            aiRepository,
                            resolvedTranscript,
                            targetLang
                        )
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        translationFailure = e.localizedMessage ?: "Check your internet connection and API settings."
                        Log.w(TAG, "Translation failed for note $noteId.", e)
                    }
                }

                currentPhase = "saving transcript"
                // Dynamic topic title extraction grounded directly in the transcript
                val finalTitle = when {
                    resolvedTranscript.isNotBlank() && resolvedTranscript.length > 5 -> {
                        val firstSentence = resolvedTranscript.split(Regex("[.!?\\n]")).firstOrNull()?.trim() ?: ""
                        if (firstSentence.length in 5..35) {
                            firstSentence
                        } else if (firstSentence.length > 35) {
                            firstSentence.take(32) + "..."
                        } else {
                            resolvedTranscript.take(28) + "..."
                        }
                    }
                    else -> initialTitle
                }

                updateTask(
                    BackgroundProcessingTask(
                        noteId = noteId,
                        noteTitle = finalTitle,
                        status = if (resolvedTranscript.isNotBlank()) {
                            "Synthesizing AI summary & key takeaways..."
                        } else {
                            "Saving recording; no transcript was available..."
                        },
                        isComplete = false
                    )
                )

                // Save transcript file (.txt)
                val transcriptFilePath = fileStorageManager.saveTranscript(noteId, resolvedTranscript)
                if (translatedTranscript.isNotBlank()) {
                    fileStorageManager.saveTranslation(noteId, translatedTranscript)
                }

                noteRepository.saveNote(
                    Note(
                        id = noteId,
                        title = finalTitle,
                        transcript = resolvedTranscript,
                        transcriptFilePath = transcriptFilePath,
                        audioFilePath = audioFile.absolutePath,
                        durationSeconds = durationSeconds,
                        category = category,
                        timestamp = System.currentTimeMillis()
                    )
                )

                currentPhase = "AI summary"
                // Generate AI Executive Summary & Takeaways
                val aiResult = if (resolvedTranscript.isNotBlank()) {
                    retryNetworkRequest {
                        aiRepository.generateAnalysis(resolvedTranscript, finalTitle, category)
                    }
                } else {
                    AiAnalysisResult(
                        executiveSummary = "",
                        keyTakeaways = emptyList(),
                        actionItems = emptyList()
                    )
                }

                // Save summary markdown file (.md)
                val summaryFilePath = fileStorageManager.saveSummary(
                    noteId = noteId,
                    title = finalTitle,
                    summaryText = aiResult.executiveSummary,
                    takeaways = aiResult.keyTakeaways,
                    actionItems = aiResult.actionItems.map { it.title }
                )

                // Save fully processed note to database
                val processedNote = Note(
                    id = noteId,
                    title = finalTitle,
                    transcript = resolvedTranscript,
                    transcriptFilePath = transcriptFilePath,
                    summary = aiResult.executiveSummary,
                    keyTakeaways = aiResult.keyTakeaways,
                    actionItems = aiResult.actionItems,
                    summaryFilePath = summaryFilePath,
                    audioFilePath = audioFile.absolutePath,
                    durationSeconds = durationSeconds,
                    category = category,
                    timestamp = System.currentTimeMillis()
                )

                noteRepository.saveNote(processedNote)

                val completedTask = BackgroundProcessingTask(
                    noteId = noteId,
                    noteTitle = finalTitle,
                    status = if (resolvedTranscript.isNotBlank()) {
                        if (translationFailure == null) {
                            "Transcription & analysis complete"
                        } else {
                            "Transcription complete; translation failed: $translationFailure"
                        }
                    } else {
                        "Recording saved; no transcript was available"
                    },
                    isComplete = true,
                    isFailed = translationFailure != null
                )

                updateTask(completedTask)
                if (translationFailure == null) retryRequests.remove(noteId)
                showNotification(
                    context,
                    noteId,
                    finalTitle,
                    if (translationFailure != null) {
                        "Transcript is ready, but translation failed. Open EchoNotes to retry."
                    } else if (resolvedTranscript.isNotBlank()) {
                        "Transcription and AI summary ready!"
                    } else {
                        "Recording saved, but no transcript was available."
                    }
                )

                _completionEvents.emit(completedTask)
                Log.d(TAG, "Background processing completed successfully for note: $noteId")
            } catch (e: CancellationException) {
                runningJobs.remove(noteId, taskJob)
                val cancelledTask = BackgroundProcessingTask(
                    noteId = noteId,
                    noteTitle = initialTitle,
                    status = "Transcription cancelled. The recording was kept.",
                    isComplete = true,
                    isCancelled = true,
                    canRetry = retryRequests.containsKey(noteId)
                )
                updateTask(cancelledTask)
                showNotification(
                    context,
                    noteId,
                    initialTitle,
                    cancelledTask.status,
                    canRetry = cancelledTask.canRetry
                )
                throw e
            } catch (e: Exception) {
                runningJobs.remove(noteId, taskJob)
                Log.e(TAG, "Background processing failed for note: $noteId", e)
                val failureMessage = if (isNetworkResolutionFailure(e) && currentPhase == "transcription") {
                    "Cannot reach the selected transcription service. Check internet access and the Addis proxy URL, or verify the offline model is installed, then tap Retry."
                } else if (isNetworkResolutionFailure(e)) {
                    "Network error during $currentPhase. Check your connection, then tap Retry."
                } else {
                    "$currentPhase failed: ${e.localizedMessage ?: "Unknown error"}"
                }
                val failedTask = BackgroundProcessingTask(
                    noteId = noteId,
                    noteTitle = initialTitle,
                    status = failureMessage,
                    isComplete = true,
                    isFailed = true,
                    canRetry = retryRequests.containsKey(noteId)
                )
                updateTask(failedTask)
                showNotification(
                    context,
                    noteId,
                    initialTitle,
                    failureMessage,
                    canRetry = failedTask.canRetry
                )
            } finally {
                runningJobs.remove(noteId, taskJob)
                taskJob.complete()
            }
        }
    }

    fun dismissTask(noteId: String) {
        val current = _activeTasks.value.toMutableMap()
        current.remove(noteId)
        _activeTasks.value = current
        if (!runningJobs.containsKey(noteId)) {
            retryRequests.remove(noteId)
        }
    }

    fun retryTask(noteId: String): Boolean {
        val request = retryRequests[noteId] ?: return false
        if (runningJobs.containsKey(noteId)) return false
        dismissTask(noteId)
        startBackgroundTranscription(
            context = request.context,
            noteId = noteId,
            durationSeconds = request.durationSeconds,
            category = request.category,
            liveTranscript = request.liveTranscript,
            spokenCommands = request.spokenCommands,
            audioFilePath = request.audioFilePath,
            offlineWhisperModelId = request.offlineWhisperModelId,
            offlineWhisperLanguage = request.offlineWhisperLanguage,
            translationLanguage = request.translationLanguage,
            noteRepository = request.noteRepository,
            aiRepository = request.aiRepository,
            fileStorageManager = request.fileStorageManager
        )
        return true
    }

    fun cancelTask(noteId: String): Boolean {
        val job: Job = runningJobs[noteId] ?: return false
        job.cancel(CancellationException("Transcription cancelled by the user."))
        return true
    }

    private suspend fun processOfflineWhisper(
        context: Context,
        noteId: String,
        noteTitle: String,
        category: String,
        audioFile: File,
        modelId: String,
        language: String,
        noteRepository: NoteRepository,
        aiRepository: AiIntelligenceRepository,
        fileStorageManager: FileStorageManager
    ): BackgroundProcessingTask {
        if (!audioFile.isFile || audioFile.length() <= 0L) {
            throw IOException("The recording is missing or empty.")
        }
        val existingNote = noteRepository.getNoteByIdSync(noteId)
            ?: throw IllegalStateException("The saved recording note could not be found.")
        // Keep a live transcript when it is complete, but replace it when it is blank
        // or only a partial preview. Accurate/offline STT must be allowed to finalize text.
        val existingTranscript = existingNote.transcript.trim()

        var previousProgress = -1
        val isAddisScribe = modelId == AddisScribeModelSpec.MODEL_ID
        val addisManager = AddisScribeModelManager.getInstance(context)

        val transcript = if (isAddisScribe) {
            val verifiedFile = addisManager.getVerifiedModelFile()
                ?: throw IllegalStateException("The selected Addis Scribe Amharic model is unavailable or failed integrity check. Download it from Offline Voice Models.")
            AddisScribeTranscriptionService.transcribeFile(
                modelFile = verifiedFile,
                audioFile = audioFile,
                language = "am-ET",
                threads = 4,
                onProgress = { progress ->
                    if (progress != previousProgress) {
                        previousProgress = progress
                        val task = BackgroundProcessingTask(
                            noteId = noteId,
                            noteTitle = noteTitle,
                            status = "Transcribing locally with Addis Scribe Amharic ($progress%)...",
                            progressPercent = progress,
                            canCancel = true
                        )
                        updateTask(task)
                        showNotification(
                            context,
                            noteId,
                            noteTitle,
                            task.status,
                            progressPercent = progress,
                            canCancel = true
                        )
                    }
                }
            )
        } else {
            WhisperTranscriptionService.getInstance(context).transcribe(
                audioFile = audioFile,
                modelId = modelId,
                language = language
            ) { progress ->
                if (progress != previousProgress) {
                    previousProgress = progress
                    val task = BackgroundProcessingTask(
                        noteId = noteId,
                        noteTitle = noteTitle,
                        status = "Transcribing locally with Whisper ($progress%)...",
                        progressPercent = progress,
                        canCancel = true
                    )
                    updateTask(task)
                    showNotification(
                        context,
                        noteId,
                        noteTitle,
                        task.status,
                        progressPercent = progress,
                        canCancel = true
                    )
                }
            }
        }

        currentCoroutineContext().ensureActive()
        val filteredTranscript = transcript.trim()
            .ifBlank { existingTranscript }
        val finalTitle = titleFromTranscript(filteredTranscript, noteTitle, category)
        val transcriptPath = fileStorageManager.saveTranscript(noteId, filteredTranscript)
        currentCoroutineContext().ensureActive()
        val aiResult = if (filteredTranscript.isNotBlank()) {
            aiRepository.generateAnalysis(filteredTranscript, finalTitle, category)
        } else {
            AiAnalysisResult("", emptyList(), emptyList())
        }
        val summaryPath = fileStorageManager.saveSummary(
            noteId = noteId,
            title = finalTitle,
            summaryText = aiResult.executiveSummary,
            takeaways = aiResult.keyTakeaways,
            actionItems = aiResult.actionItems.map { it.title }
        )
        noteRepository.updateNote(
            existingNote.copy(
                title = finalTitle,
                transcript = filteredTranscript,
                transcriptFilePath = transcriptPath,
                summary = aiResult.executiveSummary,
                keyTakeaways = aiResult.keyTakeaways,
                actionItems = aiResult.actionItems,
                summaryFilePath = summaryPath,
                transcriptionStatus = "COMPLETE"
            )
        )
        return BackgroundProcessingTask(
            noteId = noteId,
            noteTitle = finalTitle,
            status = if (isAddisScribe) "Offline Addis Scribe Amharic transcription complete" else "Offline Whisper transcription complete",
            isComplete = true,
            progressPercent = 100
        )
    }

    private fun titleFromTranscript(transcript: String, fallbackTitle: String, category: String): String {
        if (transcript.length <= 5) return "$category Voice Note".ifBlank { fallbackTitle }
        val firstSentence = transcript.split(Regex("[.!?\\n።]")).firstOrNull()?.trim().orEmpty()
        return when {
            firstSentence.length in 5..35 -> firstSentence
            firstSentence.length > 35 -> firstSentence.take(32) + "..."
            else -> transcript.take(28) + "..."
        }
    }

    private suspend fun translateTranscript(
        aiRepository: AiIntelligenceRepository,
        transcript: String,
        targetLanguage: String
    ): String {
        val language = targetLanguage.takeIf { it in setOf("en", "am", "om") }
            ?: throw IllegalArgumentException("Unsupported translation language: $targetLanguage")
        val chunks = mutableListOf<String>()
        var start = 0
        while (start < transcript.length) {
            var end = minOf(start + TRANSLATION_CHUNK_CHARS, transcript.length)
            if (end < transcript.length) {
                val boundary = transcript.lastIndexOf(' ', end)
                if (boundary > start) end = boundary
            }
            chunks += transcript.substring(start, end).trim()
            start = end
            while (start < transcript.length && transcript[start].isWhitespace()) start++
        }
        return chunks.filter(String::isNotBlank)
            .map { chunk -> retryNetworkRequest { aiRepository.translateText(chunk, language).trim() } }
            .filter(String::isNotBlank)
            .joinToString(" ")
    }

    private suspend fun <T> retryNetworkRequest(block: suspend () -> T): T {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (!isNetworkResolutionFailure(error) || attempt >= NETWORK_RETRY_DELAYS_MS.size) {
                    throw error
                }
                delay(NETWORK_RETRY_DELAYS_MS[attempt])
                attempt++
            }
        }
    }

    private fun isNetworkResolutionFailure(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (current is UnknownHostException ||
                current is ConnectException ||
                current is SocketTimeoutException ||
                current.message?.let { message ->
                    message.contains("resolve host", ignoreCase = true) ||
                        message.contains("no address associated with hostname", ignoreCase = true) ||
                        message.contains("failed to connect", ignoreCase = true) ||
                        message.contains("network is unreachable", ignoreCase = true)
                } == true
            ) {
                return true
            }
            current = current.cause
        }
        return false
    }

    private fun updateTask(task: BackgroundProcessingTask) {
        _activeTasks.update { it + (task.noteId to task) }
    }

    private val NETWORK_RETRY_DELAYS_MS = longArrayOf(2_000, 4_000, 8_000, 12_000, 20_000)
    private const val TRANSLATION_CHUNK_CHARS = 2_500

    private fun initNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Transcription & AI Processing",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notifies when background speech-to-text and AI summaries complete"
                setSound(null, null)
                enableVibration(false)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    private fun showNotification(
        context: Context,
        noteId: String,
        title: String,
        content: String,
        progressPercent: Int? = null,
        canCancel: Boolean = false,
        canRetry: Boolean = false
    ) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

            val notificationId = NOTIFICATION_ID_BASE + (noteId.hashCode() and 0x7FFF)
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle(title)
                .setContentText(content)
                .setProgress(100, progressPercent ?: 0, canCancel && progressPercent == null)
                .setOngoing(canCancel)
                .setAutoCancel(!canCancel)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setSilent(true)

            if (canCancel) {
                builder.addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Cancel",
                    actionPendingIntent(context, noteId, BackgroundTranscriptionActionReceiver.ACTION_CANCEL)
                )
            }
            if (canRetry) {
                builder.addAction(
                    android.R.drawable.ic_menu_rotate,
                    "Retry",
                    actionPendingIntent(context, noteId, BackgroundTranscriptionActionReceiver.ACTION_RETRY)
                )
            }
            notificationManager.notify(notificationId, builder.build())
        } catch (e: Exception) {
            Log.w(TAG, "Could not post system notification: ${e.message}")
        }
    }

    private fun actionPendingIntent(context: Context, noteId: String, action: String): PendingIntent {
        val notificationId = NOTIFICATION_ID_BASE + (noteId.hashCode() and 0x7FFF)
        val intent = Intent(context, BackgroundTranscriptionActionReceiver::class.java)
            .setAction(action)
            .putExtra(BackgroundTranscriptionActionReceiver.EXTRA_NOTE_ID, noteId)
        return PendingIntent.getBroadcast(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
