package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.migration.Migration
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        NoteEntity::class,
        RecordingEntity::class,
        ChatMessageEntity::class,
        SyncTombstoneEntity::class,
        AppUsageSessionEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun appUsageSessionDao(): AppUsageSessionDao

    companion object {
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN isLocked INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN syncState TEXT NOT NULL DEFAULT 'PENDING_UPLOAD'")
                db.execSQL("ALTER TABLE notes ADD COLUMN remoteAudioUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notes ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN userId TEXT NOT NULL DEFAULT ''")
            }
        }

        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Recreate the notes table so the final schema exactly matches Room's
                // expectations (previous migrations added columns with SQL defaults,
                // which Room validates strictly). All existing rows are preserved.
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS notes_new (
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
                        userId TEXT NOT NULL,
                        audioStoragePath TEXT NOT NULL,
                        fileSize INTEGER NOT NULL,
                        audioUploadStatus TEXT NOT NULL,
                        transcriptionStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO notes_new (
                        id, title, transcript, transcriptFilePath, summary, keyTakeaways,
                        actionItems, summaryFilePath, audioFilePath, durationSeconds,
                        category, timestamp, isDeleted, deletedAt, isLocked, syncState,
                        remoteAudioUrl, updatedAt, userId, audioStoragePath, fileSize,
                        audioUploadStatus, transcriptionStatus
                    )
                    SELECT
                        id, title, transcript, transcriptFilePath, summary, keyTakeaways,
                        actionItems, summaryFilePath, audioFilePath, durationSeconds,
                        category, timestamp, isDeleted, deletedAt, isLocked, syncState,
                        remoteAudioUrl, updatedAt, userId,
                        '' AS audioStoragePath,
                        0 AS fileSize,
                        CASE WHEN audioFilePath = '' THEN 'NO_AUDIO' ELSE 'PENDING' END AS audioUploadStatus,
                        CASE WHEN transcript = '' THEN 'PENDING' ELSE 'COMPLETE' END AS transcriptionStatus
                    FROM notes
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE notes")
                db.execSQL("ALTER TABLE notes_new RENAME TO notes")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sync_tombstones " +
                        "(noteId TEXT NOT NULL PRIMARY KEY, deletedAt INTEGER NOT NULL)"
                )
            }
        }

        internal val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_usage_sessions (
                        id TEXT NOT NULL PRIMARY KEY,
                        startedAt INTEGER NOT NULL,
                        endedAt INTEGER,
                        durationMillis INTEGER NOT NULL,
                        lastActiveAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_app_usage_sessions_startedAt " +
                        "ON app_usage_sessions (startedAt)"
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "echonotes_database"
                )
                    .addMigrations(
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7
                    )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
