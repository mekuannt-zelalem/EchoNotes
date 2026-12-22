package com.example.data.local.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppDatabaseMigrationTest {

    private val legacyNotesTable = """
        CREATE TABLE notes (
            id TEXT NOT NULL PRIMARY KEY,
            title TEXT NOT NULL,
            transcript TEXT NOT NULL,
            transcriptFilePath TEXT NOT NULL,
            summary TEXT NOT NULL,
            keyTakeaways TEXT NOT NULL,
            actionItems TEXT NOT NULL,
            summaryFilePath TEXT NOT NULL,
            audioFilePath TEXT NOT NULL,
            durationSeconds INTEGER NOT NULL,
            category TEXT NOT NULL,
            timestamp INTEGER NOT NULL,
            isDeleted INTEGER NOT NULL,
            deletedAt INTEGER NOT NULL,
            isLocked INTEGER NOT NULL,
            syncState TEXT NOT NULL,
            remoteAudioUrl TEXT NOT NULL,
            updatedAt INTEGER NOT NULL,
            userId TEXT NOT NULL
        )
    """.trimIndent()

    @Test
    fun `migrations 4 to 7 preserve notes and create usage storage`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_4_5_test.db"
        context.deleteDatabase(dbName)

        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // 1. Build a version-4 database with two legacy notes.
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { legacy ->
            legacy.execSQL(legacyNotesTable)
            legacy.execSQL(
                """
                INSERT INTO notes (
                    id, title, transcript, transcriptFilePath, summary, keyTakeaways,
                    actionItems, summaryFilePath, audioFilePath, durationSeconds, category,
                    timestamp, isDeleted, deletedAt, isLocked, syncState, remoteAudioUrl,
                    updatedAt, userId
                ) VALUES (
                    'legacy_note', 'Legacy note', 'hello world', '/tmp/t.txt', 'sum', '["a"]',
                    '[]', '/tmp/s.md', '/tmp/a.m4a', 12, 'Meetings',
                    123, 0, 0, 0, 'PENDING_UPLOAD', '',
                    123, ''
                )
                """.trimIndent()
            )
            legacy.execSQL(
                """
                INSERT INTO notes (
                    id, title, transcript, transcriptFilePath, summary, keyTakeaways,
                    actionItems, summaryFilePath, audioFilePath, durationSeconds, category,
                    timestamp, isDeleted, deletedAt, isLocked, syncState, remoteAudioUrl,
                    updatedAt, userId
                ) VALUES (
                    'legacy_empty', 'Empty', '', '', '', '[]',
                    '[]', '', '', 0, 'All',
                    456, 0, 0, 0, 'PENDING_UPLOAD', '',
                    456, ''
                )
                """.trimIndent()
            )
            legacy.version = 4
        }

        // 2. Run the real migration on the legacy database.
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int
                    ) = Unit
                })
                .build()
        )

        try {
            val db = helper.writableDatabase
            AppDatabase.MIGRATION_4_5.migrate(db)

            db.query("SELECT COUNT(*) FROM notes").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(2, cursor.getInt(0))
            }

            db.query(
                "SELECT title, audioStoragePath, fileSize, audioUploadStatus, transcriptionStatus " +
                    "FROM notes WHERE id = 'legacy_note'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Legacy note", cursor.getString(0))
                assertEquals("", cursor.getString(1))
                assertEquals(0L, cursor.getLong(2))
                assertEquals("PENDING", cursor.getString(3))
                assertEquals("COMPLETE", cursor.getString(4))
            }

            db.query(
                "SELECT audioUploadStatus, transcriptionStatus FROM notes WHERE id = 'legacy_empty'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("NO_AUDIO", cursor.getString(0))
                assertEquals("PENDING", cursor.getString(1))
            }

            db.query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'sync_tombstones'"
            ).use { cursor ->
                assertEquals(1, cursor.count)
            }

            AppDatabase.MIGRATION_5_6.migrate(db)
            db.query("SELECT COUNT(*), MIN(isFavorite), MAX(isFavorite) FROM notes").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(2, cursor.getInt(0))
                assertEquals(0, cursor.getInt(1))
                assertEquals(0, cursor.getInt(2))
            }

            AppDatabase.MIGRATION_6_7.migrate(db)
            db.query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'app_usage_sessions'"
            ).use { cursor ->
                assertEquals(1, cursor.count)
            }
            db.query("SELECT COUNT(*) FROM notes").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(2, cursor.getInt(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }
}
