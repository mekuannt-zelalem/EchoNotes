package com.example.ui.recorder

import android.Manifest
import android.content.pm.PackageManager
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.provider.CalendarContract
import android.provider.OpenableColumns
import android.net.Uri
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.audio.AudioRecorderManager
import com.example.data.audio.GlobalAudioPlayer
import com.example.data.audio.LiveAudioCapture
import com.example.data.audio.RecordingSilenceController
import com.example.data.local.preferences.UserPreferencesManager
import com.example.data.local.files.FileStorageManager
import com.example.data.local.files.PendingRecording
import com.example.data.local.files.PendingRecordingRecovery
import com.example.data.speech.DeepgramLiveTranscriber
import com.example.data.speech.LiveSpeechRecognizer
import com.example.data.speech.TranscriptTextMerger
import com.example.data.speech.addis.AddisScribeModelSpec
import com.example.data.speech.model.ModelDownloadManager
import com.example.data.speech.model.WhisperModelSpec
import com.example.data.speech.VoiceCommand
import com.example.data.speech.VoiceCommandParser
import com.example.domain.model.Note
import com.example.domain.model.SubtitleCue
import com.example.domain.repository.AiIntelligenceRepository
import com.example.domain.repository.NoteRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class RecordingState {
    IDLE,
    COUNTDOWN,
    CONNECTING,
    RECORDING,
    PAUSED,
    PROCESSING
}

enum class TranscriptionMode {
    LIVE_STREAMING,
    ACCURATE_STT,
    OFFLINE_WHISPER
}

data class RecorderUiState(
    val state: RecordingState = RecordingState.IDLE,
    val durationSeconds: Long = 0L,
    val countdownSeconds: Int = 0,
    val countdownRemaining: Int = 0,
    val transcriptionMode: TranscriptionMode = TranscriptionMode.LIVE_STREAMING,
    val liveTranscript: String = "",
    val partialTranscript: String = "",
    val currentCaption: String = "",
    val translatedCurrentCaption: String = "",
    val amplitudes: List<Float> = emptyList(),
    val selectedCategory: String = "Meetings",
    val statusMessage: String = "",
    val completedNoteId: String? = null,
    val subtitleLanguage: String = "auto",
    val liveCaptionProvider: String = "addis",
    val translationEnabled: Boolean = false,
    val translationLanguage: String = "en",
    val translatedTranscript: String = "",
    val translatedPartialTranscript: String = "",
    val offlineWhisperModelName: String = "Whisper Base Multilingual",
    val offlineWhisperModelInstalled: Boolean = false,
    val pendingRecording: PendingRecording? = null,
    val savingProgress: Int = 0
) {
    val formattedDuration: String
        get() {
            val minutes = durationSeconds / 60
            val seconds = durationSeconds % 60
            return String.format("%02d:%02d", minutes, seconds)
        }
}

class RecorderViewModel(
    private val context: Context,
    private val noteRepository: NoteRepository,
    private val aiRepository: AiIntelligenceRepository,
    private val fileStorageManager: FileStorageManager = FileStorageManager(context)
) : ViewModel() {

    private companion object {
        const val MAX_UPLOADED_AUDIO_BYTES = 2L * 1024L * 1024L * 1024L
    }

    private sealed interface LiveChunkWork {
        data class Chunk(
            val value: LiveAudioCapture.TranscriptionChunk,
            val language: String
        ) : LiveChunkWork
        data class Flush(val completed: CompletableDeferred<Unit>) : LiveChunkWork
    }

    private sealed interface TranslationWork {
        data class Cue(val index: Int, val text: String, val targetLanguage: String) : TranslationWork
        data class Flush(val completed: CompletableDeferred<Unit>) : TranslationWork
    }

    private val audioRecorder = AudioRecorderManager(context)
    private val liveAudioCapture = LiveAudioCapture()
    private val liveSpeechRecognizer = LiveSpeechRecognizer(context)
    private val liveAudioChunks = Channel<LiveChunkWork>(Channel.UNLIMITED)
    private val translationWork = Channel<TranslationWork>(Channel.UNLIMITED)
    private val preferences = UserPreferencesManager.getInstance(context)
    private val modelDownloadManager = ModelDownloadManager.getInstance(context)
    private val recordingRecovery = PendingRecordingRecovery(context)
    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recordingSilenceController = RecordingSilenceController(context)

    private val _uiState = MutableStateFlow(RecorderUiState())
    val uiState: StateFlow<RecorderUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var offlineModelCheckJob: Job? = null
    private var currentNoteId: String = ""
    private var currentAudioFile: File? = null
    private var currentWhisperModelId: String? = null
    private var currentWhisperLanguage: String = "auto"
    private var isUsingCloudLiveCapture = false
    @Volatile private var isUsingDeepgram = false
    private var autoDetectCaptionLanguage = false
    private var isConnectingAutoDeepgram = false
    @Volatile private var deepgramTranscriber: DeepgramLiveTranscriber? = null
    private var addisLiveSession: com.example.data.speech.addis.AddisScribeTranscriptionService.LiveSession? = null
    private var addisModelManager: com.example.data.speech.addis.AddisScribeModelManager? = null
    private val cloudTranscriptBuilder = StringBuilder()
    private val subtitleCues = mutableListOf<SubtitleCue>()
    private val translatedCueTexts = mutableMapOf<Int, String>()
    private val handledVoiceCommands = mutableSetOf<String>()
    private val spokenCommandPhrases = linkedSetOf<String>()
    private var pendingReminderAtMillis: Long? = null

    init {
        val savedCountdown = preferences.getRecordingCountdown()
        _uiState.value = _uiState.value.copy(
            subtitleLanguage = preferences.getSubtitleLanguage(),
            liveCaptionProvider = preferences.getLiveCaptionProvider(),
            translationEnabled = preferences.isLiveTranslationEnabled(),
            translationLanguage = preferences.getTranslationLanguage(),
            offlineWhisperModelName = selectedOfflineModelName(),
            offlineWhisperModelInstalled = modelDownloadManager.isModelDownloaded(
                modelDownloadManager.getSelectedModelId()
            ),
            countdownSeconds = savedCountdown,
            pendingRecording = recordingRecovery.getPending()
        )
        viewModelScope.launch {
            modelDownloadManager.statusMap.collect {
                _uiState.value = _uiState.value.copy(
                    offlineWhisperModelName = selectedOfflineModelName(),
                    offlineWhisperModelInstalled = modelDownloadManager.isModelDownloaded(
                        modelDownloadManager.getSelectedModelId()
                    )
                )
            }
        }
        viewModelScope.launch {
            liveSpeechRecognizer.liveTranscript.collect { transcript ->
                if (transcript.isNotBlank()) {
                    val previous = _uiState.value.liveTranscript
                    val newest = when {
                        previous.isBlank() -> transcript
                        transcript.startsWith(previous, ignoreCase = true) ->
                            transcript.substring(previous.length).trim().ifBlank { transcript }
                        else -> latestCaptionSentence(transcript)
                    }
                    _uiState.value = _uiState.value.copy(
                        liveTranscript = transcript,
                        currentCaption = newest,
                        translatedPartialTranscript = ""
                    )
                    if (_uiState.value.translationEnabled) {
                        scheduleFinalTranslation(newest)
                    }
                }
            }
        }
        viewModelScope.launch {
            liveSpeechRecognizer.partialTranscript.collect { transcript ->
                _uiState.value = _uiState.value.copy(
                    partialTranscript = transcript,
                    currentCaption = transcript.ifBlank { _uiState.value.currentCaption }
                )
            }
        }
        viewModelScope.launch {
            liveSpeechRecognizer.statusMessage.collect { message ->
                if (!message.isNullOrBlank() && _uiState.value.liveCaptionProvider == "android") {
                    _uiState.value = _uiState.value.copy(statusMessage = message)
                }
            }
        }
        viewModelScope.launch {
            for (work in liveAudioChunks) {
                when (work) {
                    is LiveChunkWork.Flush -> work.completed.complete(Unit)
                    is LiveChunkWork.Chunk -> {
                        val chunk = work.value
                        try {
                            if (isUsingDeepgram) {
                                continue
                            }
                            if (!aiRepository.isKeyConfigured()) {
                                _uiState.value = _uiState.value.copy(
                                    statusMessage = "No speech provider is configured. Addis Scribe has no supported Android runtime in this build; configure the legacy Addis Scribe provider or choose a supported live provider."
                                )
                                continue
                            }

                            val result = aiRepository.transcribeAudioChunk(
                                audioFilePath = chunk.file.absolutePath,
                                preferredLanguage = work.language,
                                startMs = chunk.startMs,
                                endMs = chunk.endMs
                            )
                            if (result.transcript.isBlank()) {
                                _uiState.value = _uiState.value.copy(
                                    statusMessage = "No speech detected in the latest audio chunk."
                                )
                            } else {
                                if (autoDetectCaptionLanguage) {
                                    when (detectCaptionLanguage(result.transcript)) {
                                        "am" -> {
                                            autoDetectCaptionLanguage = false
                                            _uiState.value = _uiState.value.copy(
                                                statusMessage = "Amharic detected. Using Addis Scribe for live captions."
                                            )
                                        }
                                        "en" -> switchAutoDetectedEnglishToDeepgram()
                                    }
                                }
                                val cueIndex = synchronized(subtitleCues) {
                                    subtitleCues.add(
                                        SubtitleCue(
                                        startMs = chunk.startMs,
                                        endMs = chunk.endMs,
                                        text = result.transcript
                                        )
                                    )
                                    subtitleCues.lastIndex
                                }
                                queueCaptionTranslation(cueIndex, result.transcript)
                                cloudTranscriptBuilder.append(
                                    if (cloudTranscriptBuilder.isNotEmpty()) " " else ""
                                ).append(result.transcript)
                                val transcript = cloudTranscriptBuilder.toString().trim()
                                _uiState.value = _uiState.value.copy(
                                    liveTranscript = transcript,
                                    partialTranscript = "",
                                    currentCaption = result.transcript.trim(),
                                    translatedCurrentCaption = "",
                                    statusMessage = if (isConnectingAutoDeepgram) {
                                        "English detected. Connecting to Deepgram..."
                                    } else {
                                        "Listening for live captions..."
                                    }
                                )
                                handleVoiceCommands(transcript)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            val statusMessage = when (e) {
                                is HttpException -> when (e.code()) {
                                    429 -> "The Addis Scribe backend is rate-limiting requests. Wait briefly and retry."
                                    403 -> "The Addis Scribe backend rejected the request. Check its server configuration."
                                    404 -> "The Addis Scribe model is not available on the configured backend."
                                    else -> "Addis Scribe request failed (HTTP ${e.code()}). Check your backend URL and server status."
                                }
                                else -> "Live caption failed: ${e.localizedMessage ?: "Check your connection."}"
                            }
                            _uiState.value = _uiState.value.copy(
                                statusMessage = statusMessage
                            )
                        } finally {
                            chunk.file.delete()
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            val translationJobs = mutableSetOf<Job>()
            for (work in translationWork) {
                when (work) {
                    is TranslationWork.Flush -> {
                        translationJobs.toList().joinAll()
                        translationJobs.clear()
                        work.completed.complete(Unit)
                    }
                    is TranslationWork.Cue -> {
                        if (!_uiState.value.translationEnabled ||
                            _uiState.value.translationLanguage != work.targetLanguage
                        ) continue
                        translationJobs.removeAll { it.isCompleted }
                        if (translationJobs.size >= 2) {
                            translationJobs.first().join()
                            translationJobs.removeAll { it.isCompleted }
                        }
                        translationJobs += viewModelScope.launch {
                            try {
                                val translated = aiRepository.translateText(work.text, work.targetLanguage)
                                if (_uiState.value.translationEnabled &&
                                    _uiState.value.translationLanguage == work.targetLanguage
                                ) {
                                    synchronized(subtitleCues) {
                                        subtitleCues.getOrNull(work.index)?.let { cue ->
                                            subtitleCues[work.index] = cue.copy(translatedText = translated)
                                        }
                                        translatedCueTexts[work.index] = translated
                                    }
                                    _uiState.value = _uiState.value.copy(
                                        translatedTranscript = synchronized(subtitleCues) {
                                            translatedCueTexts.toSortedMap().values.joinToString(" ")
                                        },
                                        translatedCurrentCaption = if (_uiState.value.currentCaption == work.text) translated else _uiState.value.translatedCurrentCaption,
                                        statusMessage = "Caption translated"
                                    )
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                if (e is HttpException && e.code() == 429) {
                                    fallBackToOriginalAfterTranslationLimit()
                                } else {
                                    _uiState.value = _uiState.value.copy(
                                        statusMessage = "Translation failed: ${e.localizedMessage ?: "Check the Addis Scribe backend URL and server status."}"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Collect amplitudes for dynamic waveform visualizer
        viewModelScope.launch {
            audioRecorder.amplitudeFlow.collect { amp ->
                if (_uiState.value.state == RecordingState.RECORDING) {
                    val currentList = _uiState.value.amplitudes.takeLast(40).toMutableList()
                    currentList.add(amp)
                    _uiState.value = _uiState.value.copy(amplitudes = currentList)
                }
            }
        }
        viewModelScope.launch {
            liveAudioCapture.amplitudeFlow.collect { amp ->
                if (_uiState.value.state == RecordingState.RECORDING) {
                    val currentList = _uiState.value.amplitudes.takeLast(40).toMutableList()
                    currentList.add(amp)
                    _uiState.value = _uiState.value.copy(amplitudes = currentList)
                }
            }
        }
    }

    fun setTranscriptionMode(mode: TranscriptionMode) {
        if (_uiState.value.state != RecordingState.IDLE) return
        val prevMode = _uiState.value.transcriptionMode
        if (prevMode == mode) return

        _uiState.value = _uiState.value.copy(transcriptionMode = mode)
    }

    fun uploadAndTranscribe(uri: Uri) {
        if (_uiState.value.state != RecordingState.IDLE) return
        val offlineWhisper = _uiState.value.transcriptionMode == TranscriptionMode.OFFLINE_WHISPER
        if (!offlineWhisper && !aiRepository.isKeyConfigured()) {
            _uiState.value = _uiState.value.copy(
                statusMessage = "Imported-audio transcription is unavailable: Addis Scribe has no supported Android runtime in this build, and the legacy Addis Scribe provider is not configured."
            )
            return
        }

        _uiState.value = _uiState.value.copy(
            state = RecordingState.PROCESSING,
            liveTranscript = "",
            partialTranscript = "",
            translatedTranscript = "",
            translatedPartialTranscript = "",
            statusMessage = "Uploading and transcribing audio..."
        )

        viewModelScope.launch {
            var uploadedFile: File? = null
            try {
                val noteId = UUID.randomUUID().toString()
                uploadedFile = withContext(Dispatchers.IO) {
                    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }.orEmpty()
                    val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        .takeIf { it in setOf("wav", "mp3", "m4a", "mp4", "aac", "flac", "ogg", "aiff", "aif", "webm") }
                        ?: when (context.contentResolver.getType(uri)?.lowercase(Locale.ROOT)) {
                            "audio/wav", "audio/x-wav" -> "wav"
                            "audio/mpeg" -> "mp3"
                            "audio/mp4", "video/mp4" -> "mp4"
                            "audio/aac" -> "aac"
                            "audio/flac" -> "flac"
                            "audio/ogg" -> "ogg"
                            "audio/aiff", "audio/x-aiff" -> "aiff"
                            "audio/webm" -> "webm"
                            else -> throw IllegalArgumentException("Unsupported audio format. Select WAV, MP3, M4A, AAC, FLAC, OGG, AIFF, or WebM.")
                        }
                    val file = fileStorageManager.getImportedAudioFile(noteId, extension)
                    try {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("Could not open the selected audio file.")
                        input.use { source ->
                            file.outputStream().buffered().use { output ->
                                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                var totalBytes = 0L
                                while (true) {
                                    val read = source.read(buffer)
                                    if (read < 0) break
                                    totalBytes += read
                                    if (totalBytes > MAX_UPLOADED_AUDIO_BYTES) {
                                        throw IllegalArgumentException("Addis Scribe supports audio files up to 2 GB. Select a smaller file.")
                                    }
                                    output.write(buffer, 0, read)
                                }
                                if (totalBytes == 0L) throw IllegalArgumentException("The selected audio file is empty.")
                            }
                        }
                        file
                    } catch (e: Exception) {
                        file.delete()
                        throw e
                    }
                }

                val audioFile = uploadedFile ?: throw IllegalStateException("The selected audio file could not be saved.")
                val fileMb = (audioFile.length() / (1024 * 1024)).coerceAtLeast(1)
                if (offlineWhisper) {
                    val modelId = modelDownloadManager.getSelectedModelId()
                    val modelFile = modelDownloadManager.getVerifiedModelFile(modelId)
                        ?: throw IllegalStateException(
                            "The selected Whisper model is missing or failed integrity verification. " +
                                "Download it in Settings > Offline voice models."
                        )
                    require(modelFile.isFile && modelFile.length() > 0L) {
                        "The selected Whisper model file is unavailable."
                    }
                    val language = _uiState.value.subtitleLanguage
                    if (language !in setOf("auto", "en", "am")) {
                        throw IllegalArgumentException(
                            "Offline Whisper supports automatic detection, English, and Amharic."
                        )
                    }

                    val duration = withContext(Dispatchers.IO) { mediaDurationSeconds(audioFile) } ?: 0L
                    val title = "Imported ${audioFile.extension.uppercase(Locale.ROOT)} Voice Note"
                    val initialNote = Note(
                        id = noteId,
                        title = title,
                        transcript = "",
                        audioFilePath = audioFile.absolutePath,
                        durationSeconds = duration,
                        category = _uiState.value.selectedCategory,
                        timestamp = System.currentTimeMillis(),
                        transcriptionStatus = "PENDING"
                    )
                    noteRepository.saveNote(initialNote)
                    com.example.data.speech.BackgroundTranscriptionManager.startBackgroundTranscription(
                        context = context,
                        noteId = noteId,
                        durationSeconds = duration,
                        category = _uiState.value.selectedCategory,
                        liveTranscript = "",
                        audioFilePath = audioFile.absolutePath,
                        offlineWhisperModelId = modelId,
                        offlineWhisperLanguage = language,
                        noteRepository = noteRepository,
                        aiRepository = aiRepository,
                        fileStorageManager = fileStorageManager
                    )
                    _uiState.value = _uiState.value.copy(
                        state = RecordingState.IDLE,
                        durationSeconds = duration,
                        liveTranscript = "",
                        statusMessage = "Offline Whisper transcription is processing.",
                        completedNoteId = noteId
                    )
                    return@launch
                }
                _uiState.value = _uiState.value.copy(
                    statusMessage = if (audioFile.length() > 20L * 1024L * 1024L) {
                        "Uploading & processing $fileMb MB audio file with Addis Scribe AI..."
                    } else {
                        "Transcribing audio file ($fileMb MB)..."
                    }
                )
                val transcript = aiRepository.transcribeAudioFallback(audioFile.absolutePath).trim()
                if (transcript.isBlank()) throw IllegalStateException("No speech was detected in the uploaded audio.")

                var translated = ""
                var translationWarning: String? = null
                val state = _uiState.value
                if (state.translationEnabled) {
                    _uiState.value = state.copy(statusMessage = "Translating transcript...")
                    try {
                        translated = translateLongTranscript(transcript, state.translationLanguage)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        translationWarning = e.localizedMessage ?: "Check the Addis Scribe backend URL and server status."
                    }
                }

                val duration = withContext(Dispatchers.IO) { mediaDurationSeconds(audioFile) } ?: 0L
                val firstSentence = transcript.split(Regex("[.!?\\n]")).firstOrNull()?.trim().orEmpty()
                val title = if (firstSentence.length in 5..35) firstSentence
                    else if (firstSentence.length > 35) firstSentence.take(32) + "..."
                    else transcript.take(28) + "..."
                val transcriptPath = withContext(Dispatchers.IO) {
                    fileStorageManager.saveTranscript(noteId, transcript)
                }

                noteRepository.saveNote(
                    Note(
                        id = noteId,
                        title = title.ifBlank { "Uploaded Voice Note" },
                        transcript = transcript,
                        transcriptFilePath = transcriptPath,
                        summary = "",
                        keyTakeaways = emptyList(),
                        actionItems = emptyList(),
                        summaryFilePath = "",
                        audioFilePath = audioFile.absolutePath,
                        durationSeconds = duration,
                        category = _uiState.value.selectedCategory,
                        timestamp = System.currentTimeMillis()
                    )
                )

                _uiState.value = _uiState.value.copy(
                    state = RecordingState.IDLE,
                    durationSeconds = duration,
                    liveTranscript = transcript,
                    translatedTranscript = translated,
                    statusMessage = translationWarning?.let {
                        "Audio transcribed, but translation failed: $it"
                    } ?: "Audio uploaded and transcribed successfully.",
                    completedNoteId = noteId
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                uploadedFile?.delete()
                _uiState.value = _uiState.value.copy(
                    state = RecordingState.IDLE,
                    statusMessage = "Upload transcription failed: ${e.localizedMessage ?: "Check the Addis Scribe backend and file format."}"
                )
            }
        }
    }

    private suspend fun translateLongTranscript(transcript: String, targetLanguage: String): String {
        val chunks = mutableListOf<String>()
        var start = 0
        while (start < transcript.length) {
            var end = minOf(start + 2_500, transcript.length)
            if (end < transcript.length) {
                val boundary = transcript.lastIndexOf(' ', end)
                if (boundary > start) end = boundary
            }
            chunks += transcript.substring(start, end).trim()
            start = end
            while (start < transcript.length && transcript[start].isWhitespace()) start++
        }
        return chunks.filter(String::isNotBlank)
            .map { aiRepository.translateText(it, targetLanguage).trim() }
            .joinToString(" ")
    }

    fun setCategory(category: String) {
        _uiState.value = _uiState.value.copy(selectedCategory = category)
    }

    fun setSubtitleLanguage(language: String) {
        preferences.setSubtitleLanguage(language)
        _uiState.value = _uiState.value.copy(subtitleLanguage = language)
    }

    fun setLiveTranslation(enabled: Boolean, targetLanguage: String = _uiState.value.translationLanguage) {
        preferences.setLiveTranslationEnabled(enabled)
        preferences.setTranslationLanguage(targetLanguage)
        val languageChanged = targetLanguage != _uiState.value.translationLanguage
        if (languageChanged) {
            synchronized(subtitleCues) {
                translatedCueTexts.clear()
                subtitleCues.indices.forEach { index ->
                    subtitleCues[index] = subtitleCues[index].copy(translatedText = "")
                }
            }
        }
        _uiState.value = _uiState.value.copy(
            translationEnabled = enabled,
            translationLanguage = targetLanguage,
            translatedCurrentCaption = if (!enabled || languageChanged) "" else _uiState.value.translatedCurrentCaption,
            translatedPartialTranscript = "",
            translatedTranscript = when {
                !enabled -> ""
                languageChanged -> ""
                else -> synchronized(subtitleCues) {
                    translatedCueTexts.toSortedMap().values.joinToString(" ")
                }
            }
        )
        if (!enabled || languageChanged) {
            finalTranslationJob?.cancel()
            finalTranslationJob = null
        }
        if (enabled) {
            synchronized(subtitleCues) {
                subtitleCues.forEachIndexed { index, cue ->
                    if (cue.translatedText.isBlank() || languageChanged) {
                        translationWork.trySend(TranslationWork.Cue(index, cue.text, targetLanguage))
                    }
                }
            }
            if (_uiState.value.state == RecordingState.RECORDING &&
                _uiState.value.liveCaptionProvider == "android" &&
                _uiState.value.liveTranscript.isNotBlank()
            ) {
                scheduleFinalTranslation(_uiState.value.liveTranscript)
            }
        }
    }

    private fun fallBackToOriginalAfterTranslationLimit() {
        preferences.setLiveTranslationEnabled(false)
        finalTranslationJob?.cancel()
        finalTranslationJob = null
        _uiState.value = _uiState.value.copy(
            translationEnabled = false,
            translatedTranscript = "",
            translatedCurrentCaption = "",
            translatedPartialTranscript = "",
            statusMessage = "Addis Scribe translation quota reached. Showing original captions instead."
        )
    }

    private fun queueCaptionTranslation(index: Int, text: String) {
        val state = _uiState.value
        if (state.translationEnabled) {
            translationWork.trySend(TranslationWork.Cue(index, text, state.translationLanguage))
        }
    }

    private var finalTranslationJob: Job? = null

    private fun scheduleFinalTranslation(transcript: String) {
        val state = _uiState.value
        if (!state.translationEnabled || transcript.isBlank()) return

        val targetLang = state.translationLanguage

        finalTranslationJob?.cancel()
        finalTranslationJob = viewModelScope.launch {
            try {
                val translated = aiRepository.translateText(transcript, targetLang)
                val latestState = _uiState.value
                if (latestState.state == RecordingState.RECORDING &&
                    latestState.translationEnabled &&
                    latestState.translationLanguage == targetLang
                ) {
                    _uiState.value = latestState.copy(
                        translatedTranscript = translated,
                        translatedCurrentCaption = translated,
                        translatedPartialTranscript = ""
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is HttpException && e.code() == 429) {
                    fallBackToOriginalAfterTranslationLimit()
                } else {
                    _uiState.value = _uiState.value.copy(
                        statusMessage = "Translation status: ${e.localizedMessage ?: "Check Addis Scribe backend"}"
                    )
                }
            }
        }
    }

    private fun handleVoiceCommands(transcript: String) {
        VoiceCommandParser.findCommands(transcript).forEach { command ->
            val key = "${command::class.simpleName}:${command.phrase.lowercase(Locale.ROOT)}"
            if (!handledVoiceCommands.add(key)) return@forEach
            spokenCommandPhrases.add(command.phrase)
            val updatedTranscript = if (isUsingCloudLiveCapture) {
                val index = cloudTranscriptBuilder.lastIndexOf(command.phrase, ignoreCase = true)
                if (index >= 0) {
                    cloudTranscriptBuilder.delete(index, index + command.phrase.length)
                    val normalized = cloudTranscriptBuilder.toString()
                        .replace(Regex("\\s{2,}"), " ")
                        .trim()
                    cloudTranscriptBuilder.setLength(0)
                    cloudTranscriptBuilder.append(normalized)
                }
                cloudTranscriptBuilder.toString().trim()
            } else {
                _uiState.value.liveTranscript
            }
            when (command) {
                is VoiceCommand.Tag -> {
                    _uiState.value = _uiState.value.copy(
                        liveTranscript = updatedTranscript,
                        selectedCategory = command.category,
                        statusMessage = "Tagged as ${command.category}"
                    )
                }
                is VoiceCommand.Reminder -> {
                    pendingReminderAtMillis = command.triggerAtMillis
                    val whenText = SimpleDateFormat("MMM d 'at' h:mm a", Locale.getDefault())
                        .format(Date(command.triggerAtMillis))
                    _uiState.value = _uiState.value.copy(
                        liveTranscript = updatedTranscript,
                        statusMessage = "Reminder ready for $whenText. Finish recording to add it to Calendar."
                    )
                }
            }
        }
    }

    private var countdownJob: Job? = null

    fun setCountdown(seconds: Int) {
        preferences.setRecordingCountdown(seconds)
        _uiState.value = _uiState.value.copy(countdownSeconds = seconds)
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        if (_uiState.value.state == RecordingState.COUNTDOWN) {
            _uiState.value = _uiState.value.copy(
                state = RecordingState.IDLE,
                countdownRemaining = 0
            )
        }
    }

    fun startRecording() {
        if (_uiState.value.state != RecordingState.IDLE) return
        val countdown = _uiState.value.countdownSeconds
        if (countdown > 0) {
            startCountdown(countdown)
            return
        }
        startRecordingInternal()
    }

    private fun startCountdown(seconds: Int) {
        countdownJob?.cancel()
        _uiState.value = _uiState.value.copy(
            state = RecordingState.COUNTDOWN,
            countdownRemaining = seconds
        )
        countdownJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining > 0 && isActive) {
                delay(1000L)
                remaining--
                if (_uiState.value.state == RecordingState.COUNTDOWN) {
                    _uiState.value = _uiState.value.copy(countdownRemaining = remaining)
                } else {
                    break
                }
            }
            if (_uiState.value.state == RecordingState.COUNTDOWN) {
                startRecordingInternal()
            }
        }
    }

    private fun selectedOfflineModelName(): String {
        val selectedId = modelDownloadManager.getSelectedModelId()
        if (selectedId == AddisScribeModelSpec.MODEL_ID) {
            return AddisScribeModelSpec.CURRENT.name
        }
        return selectedWhisperModelSpec()?.name ?: "Whisper Base Multilingual"
    }

    private fun selectedWhisperModelSpec(): WhisperModelSpec? =
        WhisperModelSpec.findById(modelDownloadManager.getSelectedModelId())

    private fun startRecordingInternal(verifiedOfflineModelId: String? = null) {
        if (_uiState.value.transcriptionMode == TranscriptionMode.OFFLINE_WHISPER &&
            verifiedOfflineModelId == null
        ) {
            val modelId = modelDownloadManager.getSelectedModelId()
            val language = _uiState.value.subtitleLanguage
            if (language !in setOf("auto", "en", "am")) {
                _uiState.value = _uiState.value.copy(
                    state = RecordingState.IDLE,
                    countdownRemaining = 0,
                    statusMessage = "Offline Whisper supports automatic detection, English, and Amharic. Change the subtitle language in Settings."
                )
                return
            }
            currentAudioFile = null
            currentWhisperModelId = null
            _uiState.value = _uiState.value.copy(
                state = RecordingState.CONNECTING,
                statusMessage = "Checking installed Whisper model..."
            )
            offlineModelCheckJob?.cancel()
            offlineModelCheckJob = viewModelScope.launch {
                try {
                    val installedFile = modelDownloadManager.getVerifiedModelFile(modelId)
                    if (_uiState.value.state != RecordingState.CONNECTING) return@launch
                    if (installedFile == null) {
                        _uiState.value = _uiState.value.copy(
                            state = RecordingState.IDLE,
                            statusMessage = "The selected Whisper model is not installed or failed its integrity check. Download it from Settings > Offline voice models."
                        )
                        return@launch
                    }
                    currentWhisperModelId = modelId
                    currentWhisperLanguage = language
                    startRecordingInternal(verifiedOfflineModelId = modelId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (_uiState.value.state == RecordingState.CONNECTING) {
                        _uiState.value = _uiState.value.copy(
                            state = RecordingState.IDLE,
                            statusMessage = "Could not verify the selected Whisper model: ${e.localizedMessage ?: "Check the model file and available storage."}"
                        )
                    }
                } finally {
                    offlineModelCheckJob = null
                }
            }
            return
        }

        // Stop any audio playing in the app immediately
        GlobalAudioPlayer.stopAndRelease()

        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            _uiState.value = _uiState.value.copy(
                state = RecordingState.IDLE,
                countdownRemaining = 0,
                statusMessage = "Microphone permission is required for live transcription. Allow microphone access and try again."
            )
            return
        }

        val isLiveMode = _uiState.value.transcriptionMode == TranscriptionMode.LIVE_STREAMING
        val isOfflineWhisper = _uiState.value.transcriptionMode == TranscriptionMode.OFFLINE_WHISPER
        val preferredProvider = preferences.getLiveCaptionProvider()
        val subtitleLanguage = _uiState.value.subtitleLanguage
        addisModelManager = com.example.data.speech.addis.AddisScribeModelManager.getInstance(context)
        // Do not invoke the native Addis live decoder directly: its JNI live engine
        // is not stable in all device builds. Android speech recognition remains the
        // safe live Amharic path; the local/online Addis model is used for post-recording.
        val localAddisAvailable = false
        val addisAvailable = !isLiveMode || aiRepository.isKeyConfigured() || localAddisAvailable
        val deepgramApiKey = if (isLiveMode) {
            try {
                preferences.getCustomDeepgramApiKey()
            } catch (e: IllegalStateException) {
                _uiState.value = _uiState.value.copy(
                    statusMessage = e.message ?: "Could not read the Deepgram API key."
                )
                return
            }
        } else {
            ""
        }
        val deepgramAvailable = isLiveMode && deepgramApiKey.isNotBlank()
        autoDetectCaptionLanguage = isLiveMode &&
            subtitleLanguage == "auto" &&
            addisAvailable &&
            deepgramAvailable
        isConnectingAutoDeepgram = false
        val selectedProvider = when {
            isOfflineWhisper -> "whisper"
            !isLiveMode -> "android"

            // Amharic live captions use Android's recognizer or auto-detection.
            // Native Addis live JNI is intentionally excluded until its crash-safe
            // runtime is independently verified; post-recording still can use Addis/Whisper.
            subtitleLanguage == "am" -> "android"

            // English may use a user-configured Deepgram-compatible provider.
            subtitleLanguage == "en" && deepgramAvailable -> "deepgram"

            // Automatic mode: Deepgram for English only when it becomes available;
            // Amharic stays on Android auto-detection.
            subtitleLanguage == "auto" && deepgramAvailable -> "android"

            deepgramAvailable -> "deepgram"
            else -> "android"
        }
        val providerFallbackMessage = when {
            isOfflineWhisper -> null
            selectedProvider == "android" ->
                "Using the on-device Android speech recognizer. No API key is required."
            autoDetectCaptionLanguage ->
                "Detecting spoken language. English uses Deepgram; Amharic uses Addis Scribe."
            subtitleLanguage == "am" && preferredProvider == "deepgram" && selectedProvider == "addis" ->
                "Deepgram does not support Amharic here; using Addis Scribe."
            subtitleLanguage == "en" && selectedProvider == "android" ->
                "Using Android speech recognition for English. Addis Scribe is configured for Amharic."
            selectedProvider != preferredProvider && preferredProvider == "deepgram" ->
                "Deepgram key unavailable; using the available speech recognizer."
            selectedProvider != preferredProvider ->
                "Addis Scribe is only selected for Amharic; using the available speech recognizer."
            selectedProvider == "addis" && preferredProvider == "deepgram" ->
                "Deepgram does not support Amharic here; using Addis Scribe."
            else -> null
        }

        currentNoteId = UUID.randomUUID().toString()
        isUsingCloudLiveCapture = isLiveMode && selectedProvider in setOf("deepgram", "addis")
        isUsingDeepgram = isUsingCloudLiveCapture && selectedProvider == "deepgram"
        deepgramTranscriber = null
        _uiState.value = _uiState.value.copy(liveCaptionProvider = selectedProvider)
        currentAudioFile = if (isUsingCloudLiveCapture) {
            fileStorageManager.getLiveAudioFile(currentNoteId)
        } else {
            fileStorageManager.getAudioFile(currentNoteId)
        }
        handledVoiceCommands.clear()
        spokenCommandPhrases.clear()
        pendingReminderAtMillis = null
        cloudTranscriptBuilder.setLength(0)
        subtitleCues.clear()
        translatedCueTexts.clear()

        if (isUsingDeepgram) {
            val transcriber = createDeepgramTranscriber()
            deepgramTranscriber = transcriber
            _uiState.value = _uiState.value.copy(
                state = RecordingState.CONNECTING,
                statusMessage = "Connecting to Deepgram..."
            )
            viewModelScope.launch {
                try {
                    transcriber.connect(deepgramApiKey, subtitleLanguage)
                    if (_uiState.value.state != RecordingState.CONNECTING) {
                        transcriber.cancel()
                        return@launch
                    }
                    if (startLiveAudioCapture(transcriber)) {
                        beginRecordingUi(providerFallbackMessage ?: "Live captions connected to Deepgram.")
                    } else {
                        transcriber.cancel()
                        deepgramTranscriber = null
                        _uiState.value = _uiState.value.copy(
                            state = RecordingState.IDLE,
                            statusMessage = "Could not access microphone."
                        )
                    }
                } catch (e: CancellationException) {
                    transcriber.cancel()
                    throw e
                } catch (e: Exception) {
                    transcriber.cancel()
                    deepgramTranscriber = null
                    if (addisAvailable && startLiveAudioCapture()) {
                        isUsingDeepgram = false
                        _uiState.value = _uiState.value.copy(liveCaptionProvider = "addis")
                        beginRecordingUi(
                            "Deepgram unavailable; automatically switched to Addis Scribe. ${e.localizedMessage ?: ""}".trim()
                        )
                    } else {
                        currentAudioFile?.delete()
                        _uiState.value = _uiState.value.copy(
                            state = RecordingState.IDLE,
                            statusMessage = e.localizedMessage ?: "Could not connect to Deepgram."
                        )
                    }
                }
            }
            return
        }

        if (selectedProvider == "addis-local") {
            // Defensive fallback: this provider must not enter native live decoding.
            val modelFile = null
            if (modelFile == null) {
                _uiState.value = _uiState.value.copy(
                    state = RecordingState.IDLE,
                    statusMessage = "The Addis Scribe Amharic model is not installed. Download it from Settings > Offline Voice Models."
                )
                return
            }
            val outputFile = currentAudioFile ?: fileStorageManager.getLiveAudioFile(currentNoteId)
            currentAudioFile = outputFile
            val language = if (subtitleLanguage == "auto") "am-ET" else "am-ET"
            addisLiveSession = com.example.data.speech.addis.AddisScribeTranscriptionService.LiveSession(
                modelFile = modelFile,
                outputFile = outputFile,
                language = language,
                threads = 4,
                onPartial = { text ->
                    if (text.isNotBlank()) {
                        val merged = synchronized(cloudTranscriptBuilder) {
                            val existing = cloudTranscriptBuilder.toString().trim()
                            val newest = com.example.data.speech.TranscriptTextMerger.merge(existing, text, false)
                            cloudTranscriptBuilder.setLength(0)
                            cloudTranscriptBuilder.append(newest.text)
                            newest.appendedText.ifBlank { text }
                        }
                        val cueIndex = synchronized(subtitleCues) {
                            subtitleCues.add(SubtitleCue(
                                startMs = (_uiState.value.durationSeconds * 1000L).coerceAtLeast(0L),
                                endMs = ((_uiState.value.durationSeconds + 1L) * 1000L),
                                text = merged
                            ))
                            subtitleCues.lastIndex
                        }
                        queueCaptionTranslation(cueIndex, merged)
                        _uiState.value = _uiState.value.copy(
                            liveTranscript = cloudTranscriptBuilder.toString().trim(),
                            partialTranscript = text,
                            currentCaption = text,
                            translatedPartialTranscript = "",
                            statusMessage = "Amharic live captioning with Addis Scribe"
                        )
                        handleVoiceCommands(cloudTranscriptBuilder.toString().trim())
                    }
                },
                onError = { message ->
                    viewModelScope.launch {
                        _uiState.value = _uiState.value.copy(statusMessage = message)
                    }
                }
            )
            if (!addisLiveSession!!.start()) {
                addisLiveSession = null
                outputFile.delete()
                _uiState.value = _uiState.value.copy(
                    state = RecordingState.IDLE,
                    statusMessage = "Could not start the Addis Scribe live microphone session."
                )
                return
            }
            isUsingCloudLiveCapture = true
            beginRecordingUi("Listening in Amharic with local Addis Scribe.")
            return
        }

        if (isOfflineWhisper) {
            if (!audioRecorder.startRecording(currentAudioFile!!)) {
                currentAudioFile?.delete()
                currentWhisperModelId = null
                _uiState.value = _uiState.value.copy(
                    state = RecordingState.IDLE,
                    statusMessage = "Could not access microphone."
                )
                return
            }
            beginRecordingUi("Recording locally. Whisper will transcribe after you stop.")
            return
        }

        if (isLiveMode && selectedProvider == "android") {
            liveSpeechRecognizer.startListening(subtitleLanguage)
            beginRecordingUi(providerFallbackMessage ?: "Listening for live captions...")
            return
        }

        if (isUsingCloudLiveCapture) {
            if (!startLiveAudioCapture()) {
                currentAudioFile?.delete()
                _uiState.value = _uiState.value.copy(
                    state = RecordingState.IDLE,
                    statusMessage = "Could not access microphone."
                )
                return
            }
            beginRecordingUi(providerFallbackMessage ?: "Listening for live captions...")
            return
        }

        if (!audioRecorder.startRecording(currentAudioFile!!)) {
            _uiState.value = _uiState.value.copy(statusMessage = "Could not access microphone.")
            return
        }
        liveSpeechRecognizer.startListening(subtitleLanguage)
        beginRecordingUi("Recording high-fidelity audio with live captions...")
    }

    private fun startLiveAudioCapture(deepgram: DeepgramLiveTranscriber? = null): Boolean {
        val audioFile = currentAudioFile ?: return false
        val sendFailureReported = AtomicBoolean(false)
        return liveAudioCapture.startRecording(
            outputFile = audioFile,
            chunkDirectory = fileStorageManager.getLiveTranscriptionChunkDirectory(currentNoteId),
            onChunkReady = if (deepgram == null) {
                { chunk ->
                    if (isUsingDeepgram || liveAudioChunks.trySend(
                            LiveChunkWork.Chunk(chunk, _uiState.value.subtitleLanguage)
                        ).isFailure
                    ) {
                        chunk.file.delete()
                    }
                }
            } else {
                null
            },
            onPcmAudio = if (deepgram != null) {
                { audio ->
                    if (!deepgram.sendAudio(audio) && sendFailureReported.compareAndSet(false, true)) {
                        viewModelScope.launch {
                            _uiState.value = _uiState.value.copy(
                                statusMessage = "Deepgram connection lost. Audio recording continues, but captions may be incomplete."
                            )
                        }
                    }
                }
            } else {
                { audio ->
                    val transcriber = deepgramTranscriber
                    if (transcriber != null && !transcriber.sendAudio(audio) &&
                        sendFailureReported.compareAndSet(false, true)
                    ) {
                        viewModelScope.launch {
                            _uiState.value = _uiState.value.copy(
                                statusMessage = "Deepgram connection lost. Audio recording continues, but captions may be incomplete."
                            )
                        }
                    }
                }
            },
            emitTranscriptionChunks = deepgram == null
        )
    }

    private fun detectCaptionLanguage(transcript: String): String? {
        var hasLatinLetter = false
        for (character in transcript) {
            if (!character.isLetter()) continue
            when (Character.UnicodeScript.of(character.code)) {
                Character.UnicodeScript.ETHIOPIC -> return "am"
                Character.UnicodeScript.LATIN -> hasLatinLetter = true
                else -> return null
            }
        }
        return "en".takeIf { hasLatinLetter }
    }

    private fun switchAutoDetectedEnglishToDeepgram() {
        autoDetectCaptionLanguage = false
        if (isConnectingAutoDeepgram || isUsingDeepgram) return
        val apiKey = try {
            preferences.getCustomDeepgramApiKey()
        } catch (e: IllegalStateException) {
            _uiState.value = _uiState.value.copy(
                statusMessage = e.message ?: "Could not read the Deepgram API key."
            )
            return
        }
        if (apiKey.isBlank()) return

        isConnectingAutoDeepgram = true
        _uiState.value = _uiState.value.copy(
            statusMessage = "English detected. Connecting to Deepgram..."
        )
        viewModelScope.launch {
            val transcriber = createDeepgramTranscriber()
            try {
                transcriber.connect(apiKey, "en")
                if (_uiState.value.state != RecordingState.RECORDING) {
                    transcriber.cancel()
                    isConnectingAutoDeepgram = false
                    return@launch
                }
                deepgramTranscriber = transcriber
                isUsingDeepgram = true
                isConnectingAutoDeepgram = false
                _uiState.value = _uiState.value.copy(
                    liveCaptionProvider = "deepgram",
                    partialTranscript = "",
                    translatedPartialTranscript = "",
                    statusMessage = "English detected. Switched live captions to Deepgram."
                )
            } catch (e: CancellationException) {
                transcriber.cancel()
                isConnectingAutoDeepgram = false
                throw e
            } catch (e: Exception) {
                transcriber.cancel()
                isConnectingAutoDeepgram = false
                _uiState.value = _uiState.value.copy(
                    statusMessage = "English detected, but Deepgram could not connect. Continuing with Addis Scribe: ${e.localizedMessage ?: "Check the connection and API key."}"
                )
            }
        }
    }

    private fun createDeepgramTranscriber() = DeepgramLiveTranscriber(
        onFinalTranscript = { text, startMs, endMs ->
            viewModelScope.launch {
                val appendedCue = synchronized(cloudTranscriptBuilder) {
                    val previousEndMs = synchronized(subtitleCues) {
                        subtitleCues.lastOrNull()?.endMs
                    }
                    val merged = TranscriptTextMerger.merge(
                        existing = cloudTranscriptBuilder.toString(),
                        incoming = text,
                        audioOverlapsPrevious = previousEndMs != null && startMs < previousEndMs
                    )
                    if (merged.appendedText.isBlank()) {
                        null
                    } else {
                        cloudTranscriptBuilder.setLength(0)
                        cloudTranscriptBuilder.append(merged.text)
                        val cueIndex = synchronized(subtitleCues) {
                            subtitleCues.add(SubtitleCue(startMs, endMs, merged.appendedText))
                            subtitleCues.lastIndex
                        }
                        val transcript = merged.text
                        _uiState.value = _uiState.value.copy(
                            liveTranscript = transcript,
                            partialTranscript = "",
                            currentCaption = merged.appendedText,
                            translatedCurrentCaption = "",
                            translatedPartialTranscript = "",
                            statusMessage = "Live caption updated"
                        )
                        handleVoiceCommands(transcript)
                        cueIndex to merged.appendedText
                    }
                }
                appendedCue?.let { (cueIndex, appendedText) ->
                    queueCaptionTranslation(cueIndex, appendedText)
                }
            }
        },
        onInterimTranscript = { transcript ->
            viewModelScope.launch {
                _uiState.value = _uiState.value.copy(
                    partialTranscript = transcript,
                    currentCaption = transcript.ifBlank { _uiState.value.currentCaption },
                    translatedPartialTranscript = ""
                )
            }
        },
        onStatus = { status ->
            viewModelScope.launch {
                _uiState.value = _uiState.value.copy(statusMessage = status)
            }
        }
    )

    private fun beginRecordingUi(statusMessage: String) {
        try {
            recordingRecovery.markStarted(
                noteId = currentNoteId,
                file = currentAudioFile ?: throw IllegalStateException("Recording file is unavailable."),
                category = _uiState.value.selectedCategory,
                isLiveCapture = isUsingCloudLiveCapture
            )
        } catch (e: Exception) {
            if (isUsingCloudLiveCapture) {
                liveAudioCapture.stopRecordingNow()
                deepgramTranscriber?.cancel()
                deepgramTranscriber = null
            } else {
                audioRecorder.stopRecording()
            }
            currentAudioFile?.delete()
            _uiState.value = _uiState.value.copy(
                state = RecordingState.IDLE,
                statusMessage = "Could not save recording recovery state: ${e.localizedMessage ?: "Storage unavailable."}"
            )
            return
        }
        _uiState.value = _uiState.value.copy(
            state = RecordingState.RECORDING,
            durationSeconds = 0L,
            liveTranscript = "",
            partialTranscript = "",
            currentCaption = "",
            translatedCurrentCaption = "",
            translatedTranscript = "",
            translatedPartialTranscript = "",
            amplitudes = emptyList(),
            statusMessage = statusMessage
        )

        recordingSilenceController.muteAlertSounds()

        startTimer()
    }

    private fun latestCaptionSentence(transcript: String): String {
        val normalized = transcript.trim()
        if (normalized.isBlank()) return ""
        val boundaries = normalized.indices.filter { index ->
            normalized[index] == '.' || normalized[index] == '!' || normalized[index] == '?' || normalized[index] == '\n'
        }
        val lastBoundary = boundaries.lastOrNull()
        return if (lastBoundary != null) normalized.substring(lastBoundary + 1).trim().ifBlank {
            normalized.substringAfterLast(normalized[lastBoundary])
                .trim()
                .ifBlank { normalized }
        } else normalized.takeLast(180).trim().substringAfter(' ', normalized.takeLast(180).trim())
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000)
                if (_uiState.value.state == RecordingState.RECORDING) {
                    recordingRecovery.updateDuration(_uiState.value.durationSeconds + 1)
                    _uiState.value = _uiState.value.copy(
                        durationSeconds = _uiState.value.durationSeconds + 1
                    )
                }
            }
        }
    }

    fun pauseRecording() {
        if (_uiState.value.state != RecordingState.RECORDING) return
        try {
            audioRecorder.pauseRecording()
        } catch (_: Exception) {}
        try {
            liveAudioCapture.pauseRecording()
        } catch (_: Exception) {}
        if (_uiState.value.liveCaptionProvider == "android") {
            liveSpeechRecognizer.pauseListening()
        } else if (_uiState.value.liveCaptionProvider == "addis-local") {
            addisLiveSession?.pause()
        } else if (isUsingCloudLiveCapture) {
            deepgramTranscriber?.setPaused(true)
        }
        _uiState.value = _uiState.value.copy(
            state = RecordingState.PAUSED,
            statusMessage = "Recording paused"
        )
    }

    fun resumeRecording() {
        if (_uiState.value.state != RecordingState.PAUSED) return
        try {
            audioRecorder.resumeRecording()
        } catch (_: Exception) {}
        try {
            liveAudioCapture.resumeRecording()
        } catch (_: Exception) {}
        if (_uiState.value.liveCaptionProvider == "android") {
            liveSpeechRecognizer.resumeListening()
        } else if (_uiState.value.liveCaptionProvider == "addis-local") {
            addisLiveSession?.resume()
        } else if (isUsingCloudLiveCapture) {
            deepgramTranscriber?.setPaused(false)
        }
        _uiState.value = _uiState.value.copy(
            state = RecordingState.RECORDING,
            statusMessage = if (isUsingCloudLiveCapture) {
                "Listening. Live captions will appear shortly..."
            } else if (_uiState.value.transcriptionMode == TranscriptionMode.OFFLINE_WHISPER) {
                "Recording locally. Whisper will transcribe after you stop."
            } else {
                "Recording high-fidelity audio..."
            }
        )
    }

    fun finishRecording(onFinished: (String) -> Unit = {}) {
        if (_uiState.value.state !in setOf(RecordingState.RECORDING, RecordingState.PAUSED)) return
        val totalDuration = _uiState.value.durationSeconds
        recordingSilenceController.restoreAlertSounds()
        timerJob?.cancel()
        val noteId = currentNoteId
        val audioFile = currentAudioFile ?: if (isUsingCloudLiveCapture) {
            fileStorageManager.getLiveAudioFile(noteId)
        } else {
            fileStorageManager.getAudioFile(noteId)
        }
        val category = _uiState.value.selectedCategory
        val reminderAtMillis = pendingReminderAtMillis
        val commandsToRemove = spokenCommandPhrases.toList()
        val offlineWhisperModelId = currentWhisperModelId.takeIf {
            _uiState.value.transcriptionMode == TranscriptionMode.OFFLINE_WHISPER
        }
        val offlineWhisperLanguage = currentWhisperLanguage
        val usingCloudLiveCapture = isUsingCloudLiveCapture
        val usingNativeLiveSpeech = _uiState.value.transcriptionMode == TranscriptionMode.LIVE_STREAMING &&
            _uiState.value.liveCaptionProvider == "android"
        val usingLocalAddisLive = _uiState.value.liveCaptionProvider == "addis-local"
        _uiState.value = _uiState.value.copy(
            state = RecordingState.PROCESSING,
            savingProgress = 0,
            statusMessage = "Saving recording (0%)..."
        )

        persistenceScope.launch {
            _uiState.value = _uiState.value.copy(savingProgress = 20, statusMessage = "Stopping audio capture (20%)...")
            val nativeTranscript = if (usingNativeLiveSpeech) {
                liveSpeechRecognizer.stopListening()
            } else {
                ""
            }
            val addisTranscript = if (usingLocalAddisLive) {
                addisLiveSession?.stopAndFinish().orEmpty()
            } else {
                ""
            }
            addisLiveSession = null
            if (usingLocalAddisLive) {
                val savedCues = synchronized(subtitleCues) { subtitleCues.sortedBy(SubtitleCue::startMs) }
                fileStorageManager.saveSubtitles(noteId, savedCues)
            } else if (usingCloudLiveCapture) {
                liveAudioCapture.stopRecording()
                deepgramTranscriber?.finish()
                deepgramTranscriber = null
                val flush = CompletableDeferred<Unit>()
                liveAudioChunks.send(LiveChunkWork.Flush(flush))
                flush.await()
                val translationFlush = CompletableDeferred<Unit>()
                translationWork.send(TranslationWork.Flush(translationFlush))
                translationFlush.await()
                val savedCues = synchronized(subtitleCues) {
                    subtitleCues.sortedBy(SubtitleCue::startMs)
                }
                fileStorageManager.saveSubtitles(noteId, savedCues)
            } else {
                audioRecorder.stopRecording()
            }

            _uiState.value = _uiState.value.copy(savingProgress = 45, statusMessage = "Processing transcript (45%)...")
            val finalLiveTranscript = when {
                usingLocalAddisLive -> addisTranscript.ifBlank {
                    cloudTranscriptBuilder.toString().trim()
                }
                usingCloudLiveCapture -> cloudTranscriptBuilder.toString().trim()
                else -> nativeTranscript
            }
            val immediateTitle = if (finalLiveTranscript.isNotBlank() && finalLiveTranscript.length > 5) {
                val firstSentence = finalLiveTranscript.split(Regex("[.!?\\n]")).firstOrNull()?.trim() ?: ""
                if (firstSentence.length in 5..35) firstSentence
                else if (firstSentence.length > 35) firstSentence.take(32) + "..."
                else finalLiveTranscript.take(28) + "..."
            } else {
                "$category Voice Note"
            }

            _uiState.value = _uiState.value.copy(savingProgress = 70, statusMessage = "Saving note to database (70%)...")
            // Save initial note entity immediately so audio player and note detail view open without delay
            val initialNote = Note(
                id = noteId,
                title = immediateTitle,
                transcript = finalLiveTranscript,
                transcriptFilePath = "",
                summary = "",
                keyTakeaways = emptyList(),
                actionItems = emptyList(),
                summaryFilePath = "",
                audioFilePath = audioFile.absolutePath,
                durationSeconds = totalDuration,
                category = category,
                timestamp = System.currentTimeMillis()
            )

            noteRepository.saveNote(initialNote)
            recordingRecovery.clear()

            _uiState.value = _uiState.value.copy(savingProgress = 90, statusMessage = "Finalizing transcription (90%)...")
            // Kick off background speech-to-text transcription and AI executive summary
            com.example.data.speech.BackgroundTranscriptionManager.startBackgroundTranscription(
                context = context,
                noteId = noteId,
                durationSeconds = totalDuration,
                category = category,
                liveTranscript = finalLiveTranscript,
                spokenCommands = commandsToRemove,
                audioFilePath = audioFile.absolutePath,
                offlineWhisperModelId = offlineWhisperModelId,
                offlineWhisperLanguage = offlineWhisperLanguage,
                noteRepository = noteRepository,
                aiRepository = aiRepository,
                fileStorageManager = fileStorageManager
            )

            _uiState.value = _uiState.value.copy(
                state = RecordingState.IDLE,
                savingProgress = 100,
                completedNoteId = noteId,
                statusMessage = "Ready"
            )

            onFinished(noteId)
            reminderAtMillis?.let(::openReminderInCalendar)
        }
    }

    private fun openReminderInCalendar(triggerAtMillis: Long) {
        val endTime = triggerAtMillis + 60 * 60 * 1000L
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, "EchoNotes voice reminder")
            putExtra(CalendarContract.Events.DESCRIPTION, "Reminder created by a voice command while recording in EchoNotes.")
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, triggerAtMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endTime)
            putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false)
            putExtra(CalendarContract.Events.EVENT_TIMEZONE, java.util.TimeZone.getDefault().id)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No calendar app is available for this reminder.", Toast.LENGTH_LONG).show()
        }
    }

    fun cancelRecording() {
        if (_uiState.value.state == RecordingState.CONNECTING &&
            _uiState.value.statusMessage.startsWith("Checking installed Whisper model")
        ) {
            offlineModelCheckJob?.cancel()
            offlineModelCheckJob = null
            currentWhisperModelId = null
            _uiState.value = _uiState.value.copy(
                state = RecordingState.IDLE,
                statusMessage = "Ready"
            )
            return
        }
        if (_uiState.value.state == RecordingState.COUNTDOWN) {
            countdownJob?.cancel()
            countdownJob = null
            _uiState.value = _uiState.value.copy(
                state = RecordingState.IDLE,
                countdownRemaining = 0,
                statusMessage = "Ready"
            )
            return
        }
        if (_uiState.value.state !in setOf(
                RecordingState.CONNECTING,
                RecordingState.RECORDING,
                RecordingState.PAUSED
            )
        ) return
        timerJob?.cancel()
        deepgramTranscriber?.cancel()
        deepgramTranscriber = null
        if (_uiState.value.liveCaptionProvider == "addis-local") {
            addisLiveSession?.stopImmediate()
            addisLiveSession = null
        }
        if (_uiState.value.transcriptionMode == TranscriptionMode.LIVE_STREAMING &&
            _uiState.value.liveCaptionProvider == "android"
        ) {
            liveSpeechRecognizer.stopListening()
            audioRecorder.stopRecording()
        } else if (isUsingCloudLiveCapture) {
            liveAudioCapture.stopRecordingNow()
        } else {
            audioRecorder.stopRecording()
        }
        recordingSilenceController.restoreAlertSounds()

        currentAudioFile?.delete()
        currentAudioFile = null
        currentWhisperModelId = null
        recordingRecovery.clear()
        _uiState.value = RecorderUiState(
            subtitleLanguage = preferences.getSubtitleLanguage(),
            liveCaptionProvider = preferences.getLiveCaptionProvider(),
            translationEnabled = preferences.isLiveTranslationEnabled(),
            translationLanguage = preferences.getTranslationLanguage(),
            pendingRecording = recordingRecovery.getPending()
        )
    }

    fun recoverInterruptedRecording() {
        val pending = _uiState.value.pendingRecording ?: return
        if (_uiState.value.state != RecordingState.IDLE) return
        if (_uiState.value.statusMessage.startsWith("Recovering")) return
        _uiState.value = _uiState.value.copy(statusMessage = "Recovering interrupted recording...")
        viewModelScope.launch {
            try {
                val file = File(pending.filePath)
                val fileIsUsable = if (pending.isLiveCapture) {
                    withContext(Dispatchers.IO) {
                        recordingRecovery.repairInterruptedWav(file)
                    }
                } else {
                    withContext(Dispatchers.IO) {
                        mediaDurationSeconds(file) != null
                    }
                }
                if (!fileIsUsable) {
                    _uiState.value = _uiState.value.copy(
                        statusMessage = "The interrupted audio file is incomplete or unavailable. You can discard it."
                    )
                    return@launch
                }

                val durationFromFile = if (pending.isLiveCapture) {
                    ((file.length() - 44L).coerceAtLeast(0L) / 32_000L)
                } else {
                    withContext(Dispatchers.IO) { mediaDurationSeconds(file) } ?: 0L
                }
                val duration = maxOf(pending.durationSeconds, durationFromFile)
                val recoveredNote = Note(
                    id = pending.noteId,
                    title = "Recovered ${pending.category} recording",
                    transcript = "",
                    audioFilePath = file.absolutePath,
                    durationSeconds = duration,
                    category = pending.category,
                    timestamp = pending.startedAtMillis
                )
                noteRepository.saveNote(recoveredNote)
                recordingRecovery.clear()
                com.example.data.speech.BackgroundTranscriptionManager.startBackgroundTranscription(
                    context = context,
                    noteId = pending.noteId,
                    durationSeconds = duration,
                    category = pending.category,
                    liveTranscript = "",
                    audioFilePath = file.absolutePath,
                    noteRepository = noteRepository,
                    aiRepository = aiRepository,
                    fileStorageManager = fileStorageManager
                )
                _uiState.value = _uiState.value.copy(
                    pendingRecording = null,
                    completedNoteId = pending.noteId,
                    statusMessage = "Recording recovered. Transcription is processing."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    statusMessage = "Could not recover recording: ${e.localizedMessage ?: "Storage unavailable."}"
                )
            }
        }
    }

    fun discardInterruptedRecording() {
        if (_uiState.value.statusMessage.startsWith("Recovering")) return
        val pending = _uiState.value.pendingRecording ?: return
        File(pending.filePath).delete()
        if (pending.isLiveCapture) {
            val chunkDir = fileStorageManager.getLiveTranscriptionChunkDirectory(pending.noteId)
            chunkDir.listFiles()?.forEach(File::delete)
            chunkDir.delete()
        }
        recordingRecovery.clear()
        _uiState.value = _uiState.value.copy(
            pendingRecording = null,
            statusMessage = "Interrupted recording discarded."
        )
    }

    private fun mediaDurationSeconds(file: File): Long? {
        if (!file.isFile || file.length() <= 0L) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.let { (it + 999L) / 1_000L }
                ?.takeIf { it > 0L }
        } catch (_: RuntimeException) {
            null
        } finally {
            retriever.release()
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioRecorder.stopRecording()
        liveAudioCapture.stopRecordingNow()
        deepgramTranscriber?.cancel()
        addisLiveSession?.stopImmediate()
        addisLiveSession = null
        recordingSilenceController.restoreAlertSounds()
        liveAudioChunks.close()
        translationWork.close()
    }
}




















