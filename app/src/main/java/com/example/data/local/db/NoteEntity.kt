package com.example.data.local.db

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val transcript: String,
    val transcriptFilePath: String = "",
    val summary: String = "",
    val keyTakeaways: String = "",
    val actionItems: String = "[]",
    val summaryFilePath: String = "",
    val audioFilePath: String = "",
    val durationSeconds: Long = 0L,
    val category: String = "All",
    val timestamp: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deletedAt: Long = 0L,
    val isLocked: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val isFavorite: Boolean = false,
    val syncState: String = "PENDING_UPLOAD",
    val remoteAudioUrl: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val userId: String = "",
    val audioStoragePath: String = "",
    val fileSize: Long = 0L,
    val audioUploadStatus: String = "PENDING",
    val transcriptionStatus: String = "COMPLETE"
)
