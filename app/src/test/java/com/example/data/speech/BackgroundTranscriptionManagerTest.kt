package com.example.data.speech

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.files.FileStorageManager
import com.example.domain.model.AiAnalysisResult
import com.example.domain.model.ChatMessage
import com.example.domain.model.CloudSyncStatus
import com.example.domain.model.Note
import com.example.domain.model.SpeechTranscriptionResult
import com.example.domain.repository.AiIntelligenceRepository
import com.example.domain.repository.NoteRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackgroundTranscriptionManagerTest {

    private lateinit var context: Context
    private lateinit var fileStorage: FileStorageManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fileStorage = FileStorageManager(context)
    }

    @Test
    fun `duplicate start while a task is running is ignored`() = runBlocking {
        val noteId = "dup-${UUID.randomUUID()}"
        val audioFile = createAudioFile(noteId)
        val notes = FakeNoteRepository()
        val ai = FakeAiRepository()
        notes.saveNote(
            Note(
                id = noteId,
                title = "Meetings Voice Note",
                transcript = "",
                audioFilePath = audioFile.absolutePath,
                durationSeconds = 3,
                category = "Meetings"
            )
        )
        val gate = CompletableDeferred<Unit>()
        ai.onTranslate = {
            gate.await()
            "translated text"
        }

        try {
            startTask(noteId, "Hello duplicate check", audioFile, notes, ai)
            awaitTask(noteId) { it.status.startsWith("Translating transcript") }

            // A second request for the same note while the first is in flight must be ignored.
            startTask(noteId, "Hello duplicate check", audioFile, notes, ai)

            gate.complete(Unit)
            val completed = awaitTask(noteId) { it.isComplete && !it.isCancelled && !it.isFailed }
            assertTrue(completed.isComplete)
            assertEquals(1, ai.translateCalls.get())
            assertEquals("Hello duplicate check", notes.notes[noteId]?.transcript)
        } finally {
            gate.complete(Unit)
            BackgroundTranscriptionManager.dismissTask(noteId)
            cleanup(noteId, audioFile)
        }
    }

    @Test
    fun `cancelled task keeps recording and can be retried to completion`() = runBlocking {
        val noteId = "cancel-${UUID.randomUUID()}"
        val audioFile = createAudioFile(noteId)
        val notes = FakeNoteRepository()
        val ai = FakeAiRepository()
        notes.saveNote(
            Note(
                id = noteId,
                title = "Meetings Voice Note",
                transcript = "",
                audioFilePath = audioFile.absolutePath,
                durationSeconds = 3,
                category = "Meetings"
            )
        )
        val gate = CompletableDeferred<Unit>()
        ai.onTranslate = {
            gate.await()
            "translated text"
        }

        try {
            startTask(noteId, "Hello cancellation retry", audioFile, notes, ai)
            awaitTask(noteId) { it.status.startsWith("Translating transcript") }

            assertTrue(BackgroundTranscriptionManager.cancelTask(noteId))
            val cancelled = awaitTask(noteId) { it.isCancelled }
            assertTrue(cancelled.isComplete)
            assertTrue(cancelled.canRetry)
            assertTrue(cancelled.status.contains("recording was kept", ignoreCase = true))
            assertTrue(audioFile.isFile && audioFile.length() > 0L)
            assertEquals("", notes.notes[noteId]?.transcript)

            ai.onTranslate = { "translated after retry" }
            val retried = withTimeout(5_000L) {
                while (!BackgroundTranscriptionManager.retryTask(noteId)) {
                    delay(10L)
                }
                true
            }
            assertTrue(retried)

            val completed = awaitTask(noteId) { it.isComplete && !it.isCancelled && !it.isFailed }
            assertTrue(completed.isComplete)
            assertTrue(completed.status.contains("complete", ignoreCase = true))
            assertEquals("Hello cancellation retry", notes.notes[noteId]?.transcript)
            assertEquals("translated after retry", fileStorage.readTranslation(noteId))
            assertTrue(audioFile.isFile && audioFile.length() > 0L)
        } finally {
            gate.complete(Unit)
            BackgroundTranscriptionManager.dismissTask(noteId)
            cleanup(noteId, audioFile)
        }
    }

    @Test
    fun `offline task reports model unavailable instead of claiming replacement`() = runBlocking {
        val noteId = "preserve-${UUID.randomUUID()}"
        val audioFile = createAudioFile(noteId)
        val notes = FakeNoteRepository()
        val ai = FakeAiRepository()
        val existingTranscript = "Existing transcript that must stay untouched."
        notes.saveNote(
            Note(
                id = noteId,
                title = "Existing note",
                transcript = existingTranscript,
                audioFilePath = audioFile.absolutePath,
                durationSeconds = 4,
                category = "Meetings"
            )
        )

        try {
            BackgroundTranscriptionManager.startBackgroundTranscription(
                context = context,
                noteId = noteId,
                durationSeconds = 4,
                category = "Meetings",
                liveTranscript = "",
                audioFilePath = audioFile.absolutePath,
                offlineWhisperModelId = "whisper-base",
                offlineWhisperLanguage = "en",
                noteRepository = notes,
                aiRepository = ai,
                fileStorageManager = fileStorage
            )

            val completed = awaitTask(noteId) { it.isComplete }
            assertTrue(completed.isFailed)
            assertFalse(completed.isCancelled)
            assertTrue(completed.status.contains("model", ignoreCase = true) ||
                completed.status.contains("whisper", ignoreCase = true))
            assertEquals(existingTranscript, notes.notes[noteId]?.transcript)
            assertFalse(fileStorage.getTranscriptFile(noteId).exists())
            assertTrue(audioFile.isFile && audioFile.length() > 0L)
            assertEquals(0, ai.translateCalls.get())
        } finally {
            BackgroundTranscriptionManager.dismissTask(noteId)
            cleanup(noteId, audioFile)
        }
    }

    @Test
    fun `offline task fails cleanly when the recording is missing and leaves the note intact`() = runBlocking {
        val noteId = "missing-audio-${UUID.randomUUID()}"
        val missingAudio = File(context.cacheDir, "$noteId.m4a")
        val notes = FakeNoteRepository()
        val ai = FakeAiRepository()
        notes.saveNote(
            Note(
                id = noteId,
                title = "Missing audio note",
                transcript = "",
                audioFilePath = missingAudio.absolutePath,
                durationSeconds = 4,
                category = "Meetings"
            )
        )
        try {
            BackgroundTranscriptionManager.startBackgroundTranscription(
                context = context,
                noteId = noteId,
                durationSeconds = 4,
                category = "Meetings",
                liveTranscript = "",
                audioFilePath = missingAudio.absolutePath,
                offlineWhisperModelId = "whisper-base",
                offlineWhisperLanguage = "auto",
                noteRepository = notes,
                aiRepository = ai,
                fileStorageManager = fileStorage
            )
            val failed = awaitTask(noteId) { it.isComplete }
            assertTrue(failed.isFailed)
            assertTrue(failed.status.contains("missing or empty", ignoreCase = true))
            assertEquals("", notes.notes[noteId]?.transcript)
            assertFalse(fileStorage.getTranscriptFile(noteId).exists())
        } finally {
            BackgroundTranscriptionManager.dismissTask(noteId)
            cleanup(noteId, missingAudio)
        }
    }

    private fun startTask(
        noteId: String,
        liveTranscript: String,
        audioFile: File,
        notes: FakeNoteRepository,
        ai: FakeAiRepository
    ) {
        BackgroundTranscriptionManager.startBackgroundTranscription(
            context = context,
            noteId = noteId,
            durationSeconds = 3,
            category = "Meetings",
            liveTranscript = liveTranscript,
            audioFilePath = audioFile.absolutePath,
            noteRepository = notes,
            aiRepository = ai,
            fileStorageManager = fileStorage
        )
    }

    private suspend fun awaitTask(
        noteId: String,
        predicate: (BackgroundProcessingTask) -> Boolean
    ): BackgroundProcessingTask = withTimeout(10_000L) {
        BackgroundTranscriptionManager.activeTasks.first { tasks ->
            tasks[noteId]?.let(predicate) == true
        }[noteId]!!
    }

    private fun createAudioFile(noteId: String): File =
        File(context.cacheDir, "$noteId.m4a").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
        }

    private fun cleanup(noteId: String, audioFile: File) {
        audioFile.delete()
        fileStorage.deleteNoteFiles(noteId)
    }

    private class FakeNoteRepository : NoteRepository {
        val notes = ConcurrentHashMap<String, Note>()
        private val emptyNotes = MutableStateFlow<List<Note>>(emptyList())
        private val emptyChat = MutableStateFlow<List<ChatMessage>>(emptyList())
        private val zeroCount = MutableStateFlow(0)
        private val syncStatus = MutableStateFlow(CloudSyncStatus())

        override fun getAllNotes(): Flow<List<Note>> = MutableStateFlow(notes.values.toList())
        override fun getFavoriteNotes(): Flow<List<Note>> = MutableStateFlow(notes.values.filter { it.isFavorite })
        override suspend fun hasAnyNotes(): Boolean = notes.isNotEmpty()
        override fun getNoteById(id: String): Flow<Note?> = MutableStateFlow(notes[id])
        override suspend fun getNoteByIdSync(id: String): Note? = notes[id]
        override fun searchNotes(query: String): Flow<List<Note>> = emptyNotes
        override fun getNotesByCategory(category: String): Flow<List<Note>> = emptyNotes
        override suspend fun saveNote(note: Note): Note {
            notes[note.id] = note
            return note
        }
        override suspend fun updateNote(note: Note) {
            notes[note.id] = note
        }
        override suspend fun setNoteLocked(id: String, isLocked: Boolean) = Unit
        override suspend fun setNoteFavorite(id: String, isFavorite: Boolean) = Unit
        override suspend fun toggleFavorite(id: String) = Unit
        override suspend fun clearSubtitleCues(noteId: String) = Unit
        override suspend fun updateActionItem(noteId: String, actionItemId: String, isCompleted: Boolean) = Unit
        override suspend fun updateActionItemDueDate(noteId: String, actionItemId: String, dueDate: String?) = Unit
        override suspend fun deleteNote(id: String) = Unit
        override fun getDeletedNotes(): Flow<List<Note>> = emptyNotes
        override fun getDeletedNotesCount(): Flow<Int> = zeroCount
        override suspend fun restoreNote(id: String) = Unit
        override suspend fun deletePermanently(id: String) = Unit
        override suspend fun emptyTrash() = Unit
        override fun getChatMessages(noteId: String): Flow<List<ChatMessage>> = emptyChat
        override suspend fun addChatMessage(noteId: String, isUser: Boolean, message: String) = Unit
        override fun getTranscriptFile(noteId: String): File? = null
        override fun getSummaryFile(noteId: String): File? = null
        override fun getAudioFile(noteId: String): File? = null
        override suspend fun triggerCloudSync() = Unit
        override fun setupRealtimeSync() = Unit
        override suspend fun migrateUnassignedLocalNotesToUser(userId: String) = Unit
        override fun observeSyncStatus(): Flow<CloudSyncStatus> = syncStatus
        override fun retryFailedSync() = Unit
        override fun getUnassignedNotesCount(): Flow<Int> = zeroCount
        override fun retryLocalOnlyAudio() = Unit
        override suspend fun ensureAudioAvailable(noteId: String): String? = null
        override suspend fun refreshCloudAudioInfo(noteId: String): String? = null
    }

    private class FakeAiRepository : AiIntelligenceRepository {
        val translateCalls = AtomicInteger()
        @Volatile
        var onTranslate: suspend (String) -> String = { "translated" }

        override suspend fun generateAnalysis(
            transcript: String,
            noteTitle: String,
            category: String?
        ): AiAnalysisResult = AiAnalysisResult(
            executiveSummary = "Summary for $noteTitle",
            keyTakeaways = listOf("Key point"),
            actionItems = emptyList()
        )

        override suspend fun answerQuestion(
            transcript: String,
            noteTitle: String,
            question: String,
            chatHistory: List<Pair<Boolean, String>>
        ): String = ""

        override suspend fun transcribeAudioFallback(audioFilePath: String): String = ""
        override suspend fun transcribeAudioChunk(
            audioFilePath: String,
            preferredLanguage: String,
            startMs: Long,
            endMs: Long
        ): SpeechTranscriptionResult = SpeechTranscriptionResult("")

        override suspend fun translateText(text: String, targetLanguage: String): String {
            translateCalls.incrementAndGet()
            return onTranslate(text)
        }

        override suspend fun testConnection(testKey: String?): Result<String> = Result.success("ok")
        override fun getKeySourceDescription(): String = "test"
        override fun isKeyConfigured(): Boolean = true
    }
}
