package com.example.data.local.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.files.FileStorageManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WhisperNotePersistenceTest {

    @Test
    fun `offline transcription result persists in room and transcript file after reopening`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "whisper_persistence_test.db"
        context.deleteDatabase(databaseName)
        val noteId = "whisper-note-${UUID.randomUUID()}"
        val fileStorage = FileStorageManager(context)
        val audioFile = fileStorage.getAudioFile(noteId)
        audioFile.parentFile?.mkdirs()
        audioFile.writeBytes(byteArrayOf(1, 2, 3, 4))

        var database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()

        try {
            // Recording finishes and the note is saved before background Whisper runs.
            database.noteDao().insertNote(
                NoteEntity(
                    id = noteId,
                    title = "Meetings Voice Note",
                    transcript = "",
                    transcriptFilePath = "",
                    audioFilePath = audioFile.absolutePath,
                    durationSeconds = 12L,
                    category = "Meetings",
                    transcriptionStatus = "PENDING"
                )
            )

            val transcription = "This is the real offline Whisper transcription result."
            val transcriptPath = fileStorage.saveTranscript(noteId, transcription)
            val savedEntity = database.noteDao().getNoteByIdSync(noteId)!!
            database.noteDao().updateNote(
                savedEntity.copy(
                    title = "This is the real offline Whisper transcription...",
                    transcript = transcription,
                    transcriptFilePath = transcriptPath,
                    transcriptionStatus = "COMPLETE"
                )
            )

            database.close()
            database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
                .allowMainThreadQueries()
                .build()

            val reopened = database.noteDao().getNoteByIdSync(noteId)!!
            assertEquals(transcription, reopened.transcript)
            assertEquals(savedEntity.id, reopened.id)
            assertEquals(audioFile.absolutePath, reopened.audioFilePath)
            assertEquals(transcriptPath, reopened.transcriptFilePath)
            assertEquals("COMPLETE", reopened.transcriptionStatus)
            assertEquals(12L, reopened.durationSeconds)
            assertEquals("Meetings", reopened.category)
            assertEquals("COMPLETE", reopened.transcriptionStatus)
            assertTrue(audioFile.isFile && audioFile.length() > 0L)
            assertEquals(transcription, fileStorage.readTranscript(noteId))
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
            audioFile.delete()
            fileStorage.getTranscriptFile(noteId).delete()
        }
    }
}
