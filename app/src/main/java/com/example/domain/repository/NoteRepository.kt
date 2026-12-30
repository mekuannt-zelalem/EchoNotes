package com.example.domain.repository

import com.example.domain.model.ChatMessage
import com.example.domain.model.CloudSyncStatus
import com.example.domain.model.Note
import kotlinx.coroutines.flow.Flow
import java.io.File

interface NoteRepository {
    fun getAllNotes(): Flow<List<Note>>
    fun getFavoriteNotes(): Flow<List<Note>>
    suspend fun hasAnyNotes(): Boolean
    fun getNoteById(id: String): Flow<Note?>
    suspend fun getNoteByIdSync(id: String): Note?
    fun searchNotes(query: String): Flow<List<Note>>
    fun getNotesByCategory(category: String): Flow<List<Note>>
    suspend fun saveNote(note: Note): Note
    suspend fun updateNote(note: Note)
    suspend fun setNoteLocked(id: String, isLocked: Boolean)
    suspend fun setNoteFavorite(id: String, isFavorite: Boolean)
    suspend fun toggleFavorite(id: String)
    suspend fun clearSubtitleCues(noteId: String)
    suspend fun updateActionItem(noteId: String, actionItemId: String, isCompleted: Boolean)
    suspend fun updateActionItemDueDate(noteId: String, actionItemId: String, dueDate: String?)
    suspend fun deleteNote(id: String) // Moves note to trash
    suspend fun clearAllNotes()

    // Trash operations
    fun getDeletedNotes(): Flow<List<Note>>
    fun getDeletedNotesCount(): Flow<Int>
    suspend fun restoreNote(id: String)
    suspend fun deletePermanently(id: String)
    suspend fun emptyTrash()

    // Chat operations
    fun getChatMessages(noteId: String): Flow<List<ChatMessage>>
    suspend fun addChatMessage(noteId: String, isUser: Boolean, message: String)

    // File operations
    fun getTranscriptFile(noteId: String): File?
    fun getSummaryFile(noteId: String): File?
    fun getAudioFile(noteId: String): File?

    // Firebase Cloud Synchronization operations
    suspend fun triggerCloudSync()
    fun setupRealtimeSync()
    suspend fun migrateUnassignedLocalNotesToUser(userId: String)
    fun observeSyncStatus(): Flow<CloudSyncStatus>
    fun retryFailedSync()
    fun getUnassignedNotesCount(): Flow<Int>

    /** Re-queues notes whose audio stayed local so it can upload after Drive authorization. */
    fun retryLocalOnlyAudio()

    /**
     * Makes sure audio for [noteId] exists locally, downloading it from the cloud when
     * needed. Returns the local file path or null when audio is unavailable.
     */
    suspend fun ensureAudioAvailable(noteId: String): String?

    /**
     * Re-reads the cloud document for [noteId] and merges its audio fields into the
     * local row. Returns the effective cloud audio path (Drive or Firebase), if any.
     */
    suspend fun refreshCloudAudioInfo(noteId: String): String?
}
