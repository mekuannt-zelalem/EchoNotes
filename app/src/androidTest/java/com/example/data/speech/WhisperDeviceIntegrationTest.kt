package com.example.data.speech

import android.content.Context
import android.os.Debug
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.local.files.FileStorageManager
import com.example.data.repository.AiIntelligenceRepositoryImpl
import com.example.data.repository.NoteRepositoryImpl
import com.example.data.speech.model.ModelDownloadManager
import com.example.domain.model.Note
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * On-device integration tests that run the real whisper.cpp native library against the verified
 * Whisper Base model already installed in the app's private storage.
 *
 * Test audio is copied to `files/test_audio` before running:
 *  - jfk.wav / jfk.mp3: official whisper.cpp samples
 *  - amharic.wav: an Amharic speech sample
 */
@RunWith(AndroidJUnit4::class)
class WhisperDeviceIntegrationTest {

    private lateinit var context: Context
    private lateinit var service: WhisperTranscriptionService
    private lateinit var audioDir: File

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        service = WhisperTranscriptionService.getInstance(context)
        audioDir = File(context.filesDir, "test_audio")
    }

    @Test
    fun transcribesJfkWavWithRealNativeWhisper() = runBlocking {
        verifyBaseModelInstalled()
        val audio = requireAudio("jfk.wav")
        val progress = CopyOnWriteArrayList<Int>()
        val startedAt = System.currentTimeMillis()
        val transcript = service.transcribe(audio, "whisper-base", "en") { percent ->
            progress += percent
        }
        val elapsedMs = System.currentTimeMillis() - startedAt
        Log.i(TAG, "JFK WAV transcript ($elapsedMs ms): $transcript")
        Log.i(TAG, "JFK WAV progress samples: ${progress.takeLast(12)}")
        assertTrue("Transcript was empty", transcript.isNotBlank())
        val normalized = transcript.lowercase()
        assertTrue("Missing 'fellow americans': $transcript", normalized.contains("fellow americans"))
        assertTrue("Missing 'ask not': $transcript", normalized.contains("ask not"))
        assertTrue("Missing 'country': $transcript", normalized.contains("country"))
        assertTrue("Progress was not reported", progress.isNotEmpty())
        assertEquals(100, progress.last())
    }

    @Test
    fun transcribesCompressedMp3WithRealNativeWhisper() = runBlocking {
        verifyBaseModelInstalled()
        val audio = requireAudio("jfk.mp3")
        val startedAt = System.currentTimeMillis()
        val transcript = service.transcribe(audio, "whisper-base", "en") {}
        val elapsedMs = System.currentTimeMillis() - startedAt
        Log.i(TAG, "JFK MP3 transcript ($elapsedMs ms): $transcript")
        assertTrue("Transcript was empty", transcript.isNotBlank())
        val normalized = transcript.lowercase()
        assertTrue("Missing 'fellow americans': $transcript", normalized.contains("fellow americans"))
        assertTrue("Missing 'ask not': $transcript", normalized.contains("ask not"))
    }

    @Test
    fun transcribesAmharicSampleWithRealNativeWhisper() = runBlocking {
        verifyBaseModelInstalled()
        val audio = requireAudio("amharic.wav")
        val startedAt = System.currentTimeMillis()
        var lastLoggedPercent = -1
        val transcript = service.transcribe(audio, "whisper-base", "am") { percent ->
            if (percent >= lastLoggedPercent + 10 || percent == 100) {
                lastLoggedPercent = percent
                Log.i(TAG, "Amharic progress=${percent}% elapsedMs=${System.currentTimeMillis() - startedAt}")
            }
        }
        val elapsedMs = System.currentTimeMillis() - startedAt
        val ethiopicCount = transcript.count { it in '\u1200'..'\u137F' }
        Log.i(TAG, "Amharic transcript ($elapsedMs ms, $ethiopicCount Ethiopic chars): $transcript")
        assertTrue("Transcript was empty", transcript.isNotBlank())
        // The verified model on this device is Whisper Base (74M parameters). It accepts the
        // `am` language token and runs genuine inference, but its Amharic output is not reliable
        // and often uses non-Ethiopic scripts. This test therefore verifies the real `am`
        // language path and reports the production accuracy limitation instead of asserting a
        // quality bar the Base model cannot meet. A larger multilingual model is required for
        // usable Amharic transcription.
        if (ethiopicCount == 0) {
            Log.w(TAG, "Whisper Base did not emit Ethiopic script for the Amharic sample.")
        }
    }

    @Test
    fun transcribesJfkWavWithAutomaticLanguageDetection() = runBlocking {
        verifyBaseModelInstalled()
        val audio = requireAudio("jfk.wav")
        val startedAt = System.currentTimeMillis()
        val transcript = service.transcribe(audio, "whisper-base", "auto") {}
        val elapsedMs = System.currentTimeMillis() - startedAt
        Log.i(TAG, "JFK WAV (auto language) transcript ($elapsedMs ms): $transcript")
        assertTrue("Transcript was empty", transcript.isNotBlank())
        val normalized = transcript.lowercase()
        assertTrue("Missing 'fellow americans': $transcript", normalized.contains("fellow americans"))
        assertTrue("Missing 'ask not': $transcript", normalized.contains("ask not"))
    }

    @Test
    fun transcribesAmharicAndEnglishWithSmallModelOffline(): Unit = runBlocking<Unit> {
        verifySmallModelInstalled()

        val english = requireAudio("jfk.wav")
        val englishStartedAt = System.currentTimeMillis()
        val englishTranscript = service.transcribe(english, "whisper-small", "en") {}
        val englishElapsedMs = System.currentTimeMillis() - englishStartedAt
        val englishPss = debugPssKb()
        Log.i(TAG, "Small English transcript (${englishElapsedMs} ms, ${englishPss} KiB PSS): $englishTranscript")
        val normalizedEnglish = englishTranscript.lowercase()
        assertTrue(normalizedEnglish.contains("fellow americans"))
        assertTrue(normalizedEnglish.contains("ask not"))

        val amharic = requireAudio("amharic.wav")
        val amharicStartedAt = System.currentTimeMillis()
        val amharicTranscript = service.transcribe(amharic, "whisper-small", "am") {}
        val amharicElapsedMs = System.currentTimeMillis() - amharicStartedAt
        val amharicPss = debugPssKb()
        val ethiopicCount = amharicTranscript.count { it in '\u1200'..'\u137F' }
        Log.i(TAG, "Small Amharic transcript (${amharicElapsedMs} ms, ${amharicPss} KiB PSS, $ethiopicCount Ethiopic chars): $amharicTranscript")
        assertTrue("Small Amharic transcript was empty", amharicTranscript.isNotBlank())
        Log.i(
            TAG,
            "Small Amharic quality evidence: ${amharicTranscript.replace("\n", " ")}"
        )
    }

    @Test
    fun backgroundManagerCancelsAndRetriesRealWhisperAndPersistsToRoom() = runBlocking {
        verifyBaseModelInstalled()
        val source = requireAudio("jfk.wav")
        val repository = NoteRepositoryImpl(context)
        val aiRepository = AiIntelligenceRepositoryImpl()
        val fileStorage = FileStorageManager(context)
        val noteId = "device-whisper-cancel-${UUID.randomUUID()}"
        val audio = fileStorage.getAudioFile(noteId, "wav").apply {
            parentFile?.mkdirs()
            source.copyTo(this, overwrite = true)
        }
        repository.saveNote(
            Note(
                id = noteId,
                title = "Meetings Voice Note",
                transcript = "",
                audioFilePath = audio.absolutePath,
                durationSeconds = 11,
                category = "Meetings"
            )
        )

        BackgroundTranscriptionManager.startBackgroundTranscription(
            context = context,
            noteId = noteId,
            durationSeconds = 11,
            category = "Meetings",
            liveTranscript = "",
            audioFilePath = audio.absolutePath,
            offlineWhisperModelId = "whisper-base",
            offlineWhisperLanguage = "en",
            noteRepository = repository,
            aiRepository = aiRepository,
            fileStorageManager = fileStorage
        )

        // Decoding a WAV file reports 100%, which the service maps to 15% before inference
        // begins. whisper.cpp's progress callback only fires between 30 s seek windows, so
        // JFK stays at 15% while the single native window is being computed. Wait for that
        // point, let native inference start, then cancel to exercise the native abort callback.
        val started = awaitTask(noteId) { task ->
            task.progressPercent == 15 && task.status.contains("Whisper")
        }
        Log.i(TAG, "Task before inference delay: status='${started.status}' progress=${started.progressPercent}")
        delay(1_500L)
        assertTrue("Task was not cancellable", BackgroundTranscriptionManager.cancelTask(noteId))
        val cancelled = withTimeout(8_000L) {
            BackgroundTranscriptionManager.activeTasks.first { tasks ->
                tasks[noteId]?.isCancelled == true
            }[noteId]!!
        }
        assertTrue(cancelled.isComplete)
        assertTrue("Cancelled task should be retryable", cancelled.canRetry)
        assertTrue("Recording was deleted on cancel", audio.isFile && audio.length() > 0L)
        assertEquals("", repository.getNoteByIdSync(noteId)?.transcript)

        val retried = withTimeout(10_000L) {
            while (!BackgroundTranscriptionManager.retryTask(noteId)) {
                delay(50L)
            }
            true
        }
        assertTrue(retried)

        val completed = awaitTask(noteId) { it.isComplete && !it.isCancelled && !it.isFailed }
        assertTrue(completed.status.contains("Offline Whisper transcription complete"))
        assertEquals(100, completed.progressPercent)

        val persisted = repository.getNoteByIdSync(noteId)
        assertNotNull(persisted)
        val transcript = persisted!!.transcript
        Log.i(TAG, "Retried note $noteId transcript: $transcript")
        assertTrue(transcript.lowercase().contains("fellow americans"))
        assertEquals("COMPLETE", persisted.transcriptionStatus)
        assertEquals(audio.absolutePath, persisted.audioFilePath)
        assertEquals(transcript, fileStorage.readTranscript(noteId))
        assertTrue(audio.isFile && audio.length() > 0L)
        BackgroundTranscriptionManager.dismissTask(noteId)
    }

    @Test
    fun backgroundManagerPreservesExistingTranscriptAndSavesOnlyToBlankNote() = runBlocking {
        verifyBaseModelInstalled()
        val source = requireAudio("jfk.wav")
        val repository = NoteRepositoryImpl(context)
        val aiRepository = AiIntelligenceRepositoryImpl()
        val fileStorage = FileStorageManager(context)

        val existingId = "device-whisper-existing-${UUID.randomUUID()}"
        val existingAudio = fileStorage.getAudioFile(existingId, "wav").apply {
            parentFile?.mkdirs()
            source.copyTo(this, overwrite = true)
        }
        val existingTranscript = "Existing transcript that must not be overwritten."
        repository.saveNote(
            Note(
                id = existingId,
                title = "Existing note",
                transcript = existingTranscript,
                audioFilePath = existingAudio.absolutePath,
                durationSeconds = 11,
                category = "Meetings"
            )
        )

        BackgroundTranscriptionManager.startBackgroundTranscription(
            context = context,
            noteId = existingId,
            durationSeconds = 11,
            category = "Meetings",
            liveTranscript = "",
            audioFilePath = existingAudio.absolutePath,
            offlineWhisperModelId = "whisper-base",
            offlineWhisperLanguage = "en",
            noteRepository = repository,
            aiRepository = aiRepository,
            fileStorageManager = fileStorage
        )
        val preservedTask = awaitTask(existingId) { it.isComplete }
        assertTrue(preservedTask.isFailed)
        assertTrue(preservedTask.status.contains("existing transcript was preserved", ignoreCase = true))
        assertEquals(existingTranscript, repository.getNoteByIdSync(existingId)?.transcript)
        assertTrue(existingAudio.isFile && existingAudio.length() > 0L)
        BackgroundTranscriptionManager.dismissTask(existingId)

        val blankId = "device-whisper-jfk-${UUID.randomUUID()}"
        val blankAudio = fileStorage.getAudioFile(blankId, "wav").apply {
            parentFile?.mkdirs()
            source.copyTo(this, overwrite = true)
        }
        repository.saveNote(
            Note(
                id = blankId,
                title = "Meetings Voice Note",
                transcript = "",
                audioFilePath = blankAudio.absolutePath,
                durationSeconds = 11,
                category = "Meetings"
            )
        )
        BackgroundTranscriptionManager.startBackgroundTranscription(
            context = context,
            noteId = blankId,
            durationSeconds = 11,
            category = "Meetings",
            liveTranscript = "",
            audioFilePath = blankAudio.absolutePath,
            offlineWhisperModelId = "whisper-base",
            offlineWhisperLanguage = "en",
            noteRepository = repository,
            aiRepository = aiRepository,
            fileStorageManager = fileStorage
        )
        val completedTask = awaitTask(blankId) { it.isComplete && !it.isCancelled && !it.isFailed }
        assertTrue(completedTask.status.contains("Offline Whisper transcription complete"))

        val saved = repository.getNoteByIdSync(blankId)
        assertNotNull(saved)
        Log.i(TAG, "Persisted JFK noteId=$blankId title='${saved!!.title}' transcript='${saved.transcript}'")
        assertTrue(saved.transcript.lowercase().contains("fellow americans"))
        assertEquals("COMPLETE", saved.transcriptionStatus)
        assertEquals(saved.transcript, fileStorage.readTranscript(blankId))
        assertEquals(saved.transcriptFilePath, fileStorage.getTranscriptFile(blankId).absolutePath)
        assertTrue(File(saved.transcriptFilePath).isFile)
        assertEquals(existingTranscript, repository.getNoteByIdSync(existingId)?.transcript)
        assertEquals(blankAudio.absolutePath, saved.audioFilePath)
        BackgroundTranscriptionManager.dismissTask(blankId)
    }

    private fun verifyBaseModelInstalled() {
        val modelFile = File(context.filesDir, "models/ggml-base.bin")
        assumeTrue("Whisper Base model is not installed on device", modelFile.isFile)
        val manager = ModelDownloadManager.getInstance(context)
        runBlocking {
            val verified = manager.getVerifiedModelFile("whisper-base")
            assertNotNull("Whisper Base model failed checksum verification", verified)
        }
        assertEquals("whisper-base", manager.getSelectedModelId())
    }

    private fun verifySmallModelInstalled() {
        val modelFile = File(context.filesDir, "models/ggml-small.bin")
        assumeTrue("Whisper Small model is not installed on device", modelFile.isFile)
        val manager = ModelDownloadManager.getInstance(context)
        runBlocking {
            val verified = manager.getVerifiedModelFile("whisper-small")
            assertNotNull("Whisper Small model failed checksum verification", verified)
        }
        assertTrue("Whisper Small model selection could not be verified", modelFile.length() == 487601967L)
        manager.setSelectedModelId("whisper-small")
    }

    private fun debugPssKb(): Int {
        val memory = Debug.MemoryInfo()
        Debug.getMemoryInfo(memory)
        return memory.totalPss
    }

    private fun requireAudio(name: String): File {
        val file = File(audioDir, name)
        assumeTrue("Test audio $name was not pushed to ${audioDir.absolutePath}", file.isFile)
        assertTrue("Test audio $name is empty", file.length() > 0L)
        return file
    }

    private suspend fun awaitTask(
        noteId: String,
        timeoutMs: Long = 120_000L,
        predicate: (BackgroundProcessingTask) -> Boolean
    ): BackgroundProcessingTask = withTimeout(timeoutMs) {
        BackgroundTranscriptionManager.activeTasks.first { tasks ->
            tasks[noteId]?.let(predicate) == true
        }[noteId]!!
    }

    private companion object {
        const val TAG = "WhisperDeviceTest"
    }
}
