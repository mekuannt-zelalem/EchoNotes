package com.example.data.local.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NoteFavoritesPersistenceTest {

    @Test
    fun `favorite changes persist after reopening database and can be removed`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "favorite_persistence_test.db"
        context.deleteDatabase(databaseName)

        var database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()

        try {
            database.noteDao().insertNote(
                NoteEntity(
                    id = "favorite_note",
                    title = "Saved note",
                    transcript = "A persistent note",
                    userId = "test_user"
                )
            )
            database.noteDao().setNoteFavorite("favorite_note", true)
            assertEquals(
                listOf("favorite_note"),
                database.noteDao().getFavoriteNotesForUser("test_user").first().map { it.id }
            )

            database.close()
            database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
                .allowMainThreadQueries()
                .build()

            val reopenedFavorite = database.noteDao()
                .getFavoriteNotesForUser("test_user")
                .first()
                .single()
            assertTrue(reopenedFavorite.isFavorite)

            database.noteDao().setNoteFavorite("favorite_note", false)
            assertTrue(database.noteDao().getFavoriteNotesForUser("test_user").first().isEmpty())
            val remainingNote = database.noteDao().getNoteByIdSyncForUser("favorite_note", "test_user")
            assertFalse(remainingNote?.isFavorite ?: true)
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }
}
