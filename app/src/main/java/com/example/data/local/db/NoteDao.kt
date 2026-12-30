package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    // ---------------------------------------------------------------------
    // Account-scoped reads. Every UI query is scoped to the active Firebase UID
    // (or "" for the signed-out guest workspace) so two accounts on the same
    // device can never see each other's notes.
    // ---------------------------------------------------------------------

    @Query("SELECT * FROM notes WHERE isDeleted = 0 AND (userId = :userId OR userId = '' OR userId IS NULL) ORDER BY timestamp DESC")
    fun getAllNotesForUser(userId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE isDeleted = 0 AND isFavorite = 1 AND (userId = :userId OR userId = '' OR userId IS NULL) ORDER BY timestamp DESC")
    fun getFavoriteNotesForUser(userId: String): Flow<List<NoteEntity>>

    @Query("SELECT COUNT(*) FROM notes WHERE (userId = :userId OR userId = '' OR userId IS NULL)")
    suspend fun getTotalNotesCountForUser(userId: String): Int

    @Query("SELECT * FROM notes WHERE id = :id AND (userId = :userId OR userId = '' OR userId IS NULL)")
    fun getNoteByIdForUser(id: String, userId: String): Flow<NoteEntity?>

    @Query("SELECT * FROM notes WHERE id = :id AND (userId = :userId OR userId = '' OR userId IS NULL)")
    suspend fun getNoteByIdSyncForUser(id: String, userId: String): NoteEntity?

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getNoteByIdSync(id: String): NoteEntity?

    @Query("SELECT * FROM notes WHERE category = :category AND isDeleted = 0 AND (userId = :userId OR userId = '' OR userId IS NULL) ORDER BY timestamp DESC")
    fun getNotesByCategoryForUser(category: String, userId: String): Flow<List<NoteEntity>>

    @Query(
        "SELECT * FROM notes WHERE isDeleted = 0 AND (userId = :userId OR userId = '' OR userId IS NULL) AND " +
            "(title LIKE '%' || :query || '%' OR transcript LIKE '%' || :query || '%' OR summary LIKE '%' || :query || '%') " +
            "ORDER BY timestamp DESC"
    )
    fun searchNotesForUser(query: String, userId: String): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity)

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Query("UPDATE notes SET isLocked = :isLocked WHERE id = :id")
    suspend fun setNoteLocked(id: String, isLocked: Boolean)

    @Query("UPDATE notes SET isFavorite = :isFavorite, syncState = 'PENDING_UPLOAD', updatedAt = :updatedAt WHERE id = :id")
    suspend fun setNoteFavorite(id: String, isFavorite: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET isDeleted = 1, deletedAt = :deletedAt, syncState = 'PENDING_UPLOAD', updatedAt = :updatedAt WHERE id = :id")
    suspend fun moveToTrash(
        id: String,
        deletedAt: Long = System.currentTimeMillis(),
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE notes SET isDeleted = 0, deletedAt = 0, syncState = 'PENDING_UPLOAD', updatedAt = :updatedAt WHERE id = :id")
    suspend fun restoreFromTrash(id: String, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM notes WHERE isDeleted = 1 AND syncState != 'PENDING_DELETE' AND (userId = :userId OR userId = '' OR userId IS NULL) ORDER BY deletedAt DESC")
    fun getDeletedNotesForUser(userId: String): Flow<List<NoteEntity>>

    @Query("SELECT COUNT(*) FROM notes WHERE isDeleted = 1 AND syncState != 'PENDING_DELETE' AND (userId = :userId OR userId = '' OR userId IS NULL)")
    fun getDeletedNotesCountForUser(userId: String): Flow<Int>

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deletePermanently(id: String)

    // ---------------------------------------------------------------------
    // Synchronization queue and status counters
    // ---------------------------------------------------------------------

    @Query("SELECT * FROM notes WHERE userId = :userId AND syncState IN ('PENDING_UPLOAD', 'FAILED', 'SYNCING') ORDER BY updatedAt ASC")
    suspend fun getPendingUploadNotesSync(userId: String): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE userId = :userId AND syncState = 'PENDING_DELETE' ORDER BY updatedAt ASC")
    suspend fun getPendingDeleteNotesSync(userId: String): List<NoteEntity>

    @Query("UPDATE notes SET syncState = :syncState, audioUploadStatus = :audioUploadStatus, remoteAudioUrl = :remoteAudioUrl, audioStoragePath = :audioStoragePath WHERE id = :id")
    suspend fun updateSyncState(
        id: String,
        syncState: String,
        audioUploadStatus: String,
        remoteAudioUrl: String,
        audioStoragePath: String
    )

    @Query("UPDATE notes SET syncState = :syncState, audioUploadStatus = :audioUploadStatus, remoteAudioUrl = :remoteAudioUrl, audioStoragePath = :audioStoragePath, fileSize = :fileSize WHERE id = :id")
    suspend fun updateUploadResult(
        id: String,
        syncState: String,
        audioUploadStatus: String,
        remoteAudioUrl: String,
        audioStoragePath: String,
        fileSize: Long
    )

    @Query("UPDATE notes SET audioFilePath = :audioFilePath WHERE id = :id")
    suspend fun updateAudioFilePath(id: String, audioFilePath: String)

    @Query("UPDATE notes SET audioStoragePath = :storagePath, remoteAudioUrl = :remoteUrl, fileSize = :fileSize, audioUploadStatus = :uploadStatus WHERE id = :id")
    suspend fun updateCloudAudioInfo(
        id: String,
        storagePath: String,
        remoteUrl: String,
        fileSize: Long,
        uploadStatus: String
    )

    @Query("UPDATE notes SET userId = :userId, syncState = 'PENDING_UPLOAD', updatedAt = :updatedAt WHERE (userId = '' OR userId IS NULL) AND id NOT IN ('stitch_llm_demo', 'stitch_sprint_demo')")
    suspend fun assignUserIdToUnassignedNotes(userId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT COUNT(*) FROM notes WHERE userId = '' AND id NOT IN ('stitch_llm_demo', 'stitch_sprint_demo')")
    fun getUnassignedNotesCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM notes WHERE userId = :userId AND syncState IN ('PENDING_UPLOAD', 'FAILED', 'SYNCING')")
    fun getPendingUploadCount(userId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM notes WHERE userId = :userId AND syncState = 'FAILED'")
    fun getFailedUploadCount(userId: String): Flow<Int>

    @Query("UPDATE notes SET syncState = 'PENDING_UPLOAD' WHERE userId = :userId AND syncState = 'FAILED'")
    suspend fun resetFailedToPending(userId: String)

    @Query("UPDATE notes SET syncState = 'PENDING_UPLOAD' WHERE userId = :userId AND audioUploadStatus = 'LOCAL_ONLY'")
    suspend fun resetLocalOnlyAudioToPending(userId: String)

    @Query("UPDATE notes SET isDeleted = 1, deletedAt = CASE WHEN deletedAt = 0 THEN :deletedAt ELSE deletedAt END, syncState = 'PENDING_DELETE' WHERE id = :id")
    suspend fun markPendingDelete(id: String, deletedAt: Long)

    @Query("SELECT COUNT(*) FROM notes WHERE userId = :userId AND syncState = 'PENDING_DELETE'")
    fun getPendingDeleteCount(userId: String): Flow<Int>

    // ---------------------------------------------------------------------
    // Permanent-deletion tombstones
    // ---------------------------------------------------------------------

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTombstone(tombstone: SyncTombstoneEntity)

    @Query("SELECT * FROM sync_tombstones WHERE noteId = :noteId")
    suspend fun getTombstone(noteId: String): SyncTombstoneEntity?

    @Query("SELECT * FROM sync_tombstones")
    suspend fun getAllTombstones(): List<SyncTombstoneEntity>

    @Query("DELETE FROM sync_tombstones WHERE noteId = :noteId")
    suspend fun deleteTombstone(noteId: String)

    @Query("DELETE FROM notes")
    suspend fun clearAllNotes()
}
