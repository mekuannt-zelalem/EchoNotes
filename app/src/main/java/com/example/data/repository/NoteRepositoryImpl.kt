package com.example.data.repository

import android.content.Context
import com.example.data.local.db.AppDatabase
import com.example.data.local.db.ChatMessageEntity
import com.example.data.local.db.NoteEntity
import com.example.data.local.db.NoteSerialization
import com.example.data.local.db.SyncTombstoneEntity
import com.example.data.local.files.FileStorageManager
import com.example.data.remote.drive.DriveRepository
import com.example.data.remote.firebase.FirebaseAuthManager
import com.example.data.remote.firebase.FirebaseSyncManager
import com.example.data.remote.firebase.SyncPaths
import com.example.data.sync.SyncConflictResolver
import com.example.data.sync.SyncStateBus
import com.example.data.sync.SyncWorker
import com.example.domain.model.ChatMessage
import com.example.domain.model.CloudSyncStatus
import com.example.domain.model.Note
import com.example.domain.repository.NoteRepository
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@OptIn(ExperimentalCoroutinesApi::class)
class NoteRepositoryImpl(
    private val context: Context,
    private val database: AppDatabase = AppDatabase.getInstance(context),
    private val fileStorageManager: FileStorageManager = FileStorageManager(context),
    private val syncManager: FirebaseSyncManager = FirebaseSyncManager(context),
    private val authManager: FirebaseAuthManager = FirebaseAuthManager.getInstance()
) : NoteRepository {

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncPrefs = context.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)
    private val driveRepository = DriveRepository.getInstance(context)

    private var realtimeListener: ListenerRegistration? = null
    private var tombstoneListener: ListenerRegistration? = null
    private var activeSyncUserId: String = ""

    // Serializes downloads per recording (listener prefetch vs. on-demand playback).
    private val downloadLocks = ConcurrentHashMap<String, Mutex>()

    private val userIdFlow: Flow<String> =
        authManager.currentUser.map { it?.uid.orEmpty() }.distinctUntilChanged()

    init {
        repositoryScope.launch {
            var previousUserId = ""
            userIdFlow.collectLatest { uid ->
                SyncStateBus.setLastSyncedAt(
                    syncPrefs.getLong(SyncWorker.KEY_LAST_SYNCED_AT + uid, 0L)
                )
                if (uid.isBlank()) {
                    stopRealtimeSync()
                    SyncStateBus.reportError(null)
                    if (previousUserId.isNotBlank()) SyncWorker.cancel(context)
                } else {
                    setupRealtimeSync()
                    SyncWorker.enqueuePeriodic(context)
                    SyncWorker.enqueue(context, uid)
                }
                previousUserId = uid
            }
        }
    }

    // ---------------------------------------------------------------------
    // Mapping
    // ---------------------------------------------------------------------

    private fun entityToDomain(entity: NoteEntity): Note = Note(
        id = entity.id,
        title = entity.title,
        transcript = entity.transcript,
        transcriptFilePath = entity.transcriptFilePath,
        summary = entity.summary,
        keyTakeaways = NoteSerialization.decodeTakeaways(entity.keyTakeaways),
        actionItems = NoteSerialization.decodeActionItems(entity.actionItems),
        summaryFilePath = entity.summaryFilePath,
        audioFilePath = entity.audioFilePath,
        durationSeconds = entity.durationSeconds,
        category = entity.category,
        timestamp = entity.timestamp,
        isDeleted = entity.isDeleted,
        deletedAt = entity.deletedAt,
        isLocked = entity.isLocked,
        isFavorite = entity.isFavorite,
        syncState = entity.syncState,
        remoteAudioUrl = entity.remoteAudioUrl,
        updatedAt = entity.updatedAt,
        userId = entity.userId,
        audioStoragePath = entity.audioStoragePath,
        fileSize = entity.fileSize,
        audioUploadStatus = entity.audioUploadStatus,
        transcriptionStatus = entity.transcriptionStatus
    )

    private fun domainToEntity(domain: Note): NoteEntity {
        val resolvedUserId =
            domain.userId.ifBlank { authManager.currentUserId }

        return NoteEntity(
            id = domain.id,
            title = domain.title,
            transcript = domain.transcript,
            transcriptFilePath = domain.transcriptFilePath,
            summary = domain.summary,
            keyTakeaways = NoteSerialization.encodeTakeaways(domain.keyTakeaways),
            actionItems = NoteSerialization.encodeActionItems(domain.actionItems),
            summaryFilePath = domain.summaryFilePath,
            audioFilePath = domain.audioFilePath,
            durationSeconds = domain.durationSeconds,
            category = domain.category,
            timestamp = domain.timestamp,
            isDeleted = domain.isDeleted,
            deletedAt = domain.deletedAt,
            isLocked = domain.isLocked,
            isFavorite = domain.isFavorite,
            syncState = domain.syncState,
            remoteAudioUrl = domain.remoteAudioUrl,
            updatedAt = if (domain.updatedAt > 0L) domain.updatedAt else System.currentTimeMillis(),
            userId = resolvedUserId,
            audioStoragePath = domain.audioStoragePath,
            fileSize = domain.fileSize,
            audioUploadStatus = domain.audioUploadStatus.ifBlank {
                if (domain.audioFilePath.isNotBlank()) "PENDING" else "NO_AUDIO"
            },
            transcriptionStatus = domain.transcriptionStatus.ifBlank {
                if (domain.transcript.isBlank()) "PENDING" else "COMPLETE"
            }
        )
    }

    // ---------------------------------------------------------------------
    // Account-scoped reads
    // ---------------------------------------------------------------------

    override fun getAllNotes(): Flow<List<Note>> =
        userIdFlow.flatMapLatest { userId ->
            database.noteDao().getAllNotesForUser(userId)
                .map { notes -> notes.map(::entityToDomain) }
        }

    override fun getFavoriteNotes(): Flow<List<Note>> =
        userIdFlow.flatMapLatest { userId ->
            database.noteDao().getFavoriteNotesForUser(userId)
                .map { notes -> notes.map(::entityToDomain) }
        }

    override suspend fun hasAnyNotes(): Boolean =
        database.noteDao().getTotalNotesCountForUser(authManager.currentUserId) > 0

    override fun getNoteById(id: String): Flow<Note?> =
        userIdFlow.flatMapLatest { userId ->
            database.noteDao().getNoteByIdForUser(id, userId)
                .map { entity -> entity?.let(::entityToDomain) }
        }

    override suspend fun getNoteByIdSync(id: String): Note? =
        database.noteDao()
            .getNoteByIdSyncForUser(id, authManager.currentUserId)
            ?.let(::entityToDomain)

    override fun searchNotes(query: String): Flow<List<Note>> =
        userIdFlow.flatMapLatest { userId ->
            database.noteDao().searchNotesForUser(query, userId)
                .map { notes -> notes.map(::entityToDomain) }
        }

    override fun getNotesByCategory(category: String): Flow<List<Note>> =
        userIdFlow.flatMapLatest { userId ->
            if (category == "All") {
                database.noteDao().getAllNotesForUser(userId)
            } else {
                database.noteDao().getNotesByCategoryForUser(category, userId)
            }.map { notes -> notes.map(::entityToDomain) }
        }

    // ---------------------------------------------------------------------
    // Local writes
    // ---------------------------------------------------------------------

    override suspend fun saveNote(note: Note): Note {
        val userId = authManager.currentUserId
        val existing = database.noteDao().getNoteByIdSync(note.id)
        // Never overwrite a note that belongs to a different account.
        if (existing != null && existing.userId != userId) return note

        val updatedNote = prepareLocalWrite(note, userId)
        database.noteDao().insertNote(domainToEntity(updatedNote))
        enqueueSync()
        return updatedNote
    }

    override suspend fun updateNote(note: Note) {
        val userId = authManager.currentUserId
        val existing = database.noteDao().getNoteByIdSync(note.id) ?: return
        if (existing.userId != userId) return

        val updatedNote = prepareLocalWrite(note, userId)
        database.noteDao().updateNote(domainToEntity(updatedNote))
        enqueueSync()
    }

    private suspend fun prepareLocalWrite(note: Note, userId: String): Note {
        val (transcriptPath, summaryPath) = withContext(Dispatchers.IO) {
            val transcript = fileStorageManager.saveTranscript(note.id, note.transcript)
            val summary = fileStorageManager.saveSummary(
                noteId = note.id,
                title = note.title,
                summaryText = note.summary,
                takeaways = note.keyTakeaways,
                actionItems = note.actionItems.map { it.title }
            )
            transcript to summary
        }

        val audioFile = withContext(Dispatchers.IO) {
            note.audioFilePath
                .takeIf { it.isNotBlank() }
                ?.let(::File)
                ?.takeIf { it.exists() && it.length() > 0L }
                ?: fileStorageManager.findAudioFile(note.id)
        }

        return note.copy(
            transcriptFilePath = transcriptPath,
            summaryFilePath = summaryPath,
            audioFilePath = audioFile?.absolutePath ?: note.audioFilePath,
            fileSize = audioFile?.length() ?: note.fileSize,
            syncState = SyncConflictResolver.SYNC_PENDING_UPLOAD,
            updatedAt = maxOf(System.currentTimeMillis(), note.updatedAt + 1L),
            userId = userId,
            audioUploadStatus = if (audioFile != null) "PENDING" else "NO_AUDIO",
            transcriptionStatus = if (note.transcript.isBlank()) "PENDING" else "COMPLETE"
        )
    }

    override suspend fun setNoteLocked(id: String, isLocked: Boolean) {
        val note = getNoteByIdSync(id) ?: return
        database.noteDao().setNoteLocked(id, isLocked)
        updateNote(note.copy(isLocked = isLocked))
    }

    override suspend fun setNoteFavorite(id: String, isFavorite: Boolean) {
        val note = getNoteByIdSync(id) ?: return
        database.noteDao().setNoteFavorite(id, isFavorite)
        updateNote(note.copy(isFavorite = isFavorite))
    }

    override suspend fun toggleFavorite(id: String) {
        val note = getNoteByIdSync(id) ?: return
        setNoteFavorite(id, !note.isFavorite)
    }

    override suspend fun clearSubtitleCues(noteId: String) {
        if (getNoteByIdSync(noteId) == null) return
        fileStorageManager.saveSubtitles(noteId, emptyList())
    }

    override suspend fun updateActionItem(noteId: String, actionItemId: String, isCompleted: Boolean) {
        val note = getNoteByIdSync(noteId) ?: return
        val updatedItems = note.actionItems.map {
            if (it.id == actionItemId) it.copy(isCompleted = isCompleted) else it
        }
        updateNote(note.copy(actionItems = updatedItems))
    }

    override suspend fun updateActionItemDueDate(noteId: String, actionItemId: String, dueDate: String?) {
        val note = getNoteByIdSync(noteId) ?: return
        val updatedItems = note.actionItems.map {
            if (it.id == actionItemId) it.copy(dueDate = dueDate) else it
        }
        updateNote(note.copy(actionItems = updatedItems))
    }

    override suspend fun deleteNote(id: String) {
        val note = getNoteByIdSync(id) ?: return
        database.noteDao().moveToTrash(
            id = id,
            deletedAt = System.currentTimeMillis(),
            updatedAt = maxOf(System.currentTimeMillis(), note.updatedAt + 1L)
        )
        enqueueSync()
    }

    // ---------------------------------------------------------------------
    // Trash
    // ---------------------------------------------------------------------

    override fun getDeletedNotes(): Flow<List<Note>> =
        userIdFlow.flatMapLatest { userId ->
            database.noteDao().getDeletedNotesForUser(userId)
                .map { notes -> notes.map(::entityToDomain) }
        }

    override fun getDeletedNotesCount(): Flow<Int> =
        userIdFlow.flatMapLatest { userId ->
            database.noteDao().getDeletedNotesCountForUser(userId)
        }

    override suspend fun restoreNote(id: String) {
        val note = getNoteByIdSync(id) ?: return
        database.noteDao().restoreFromTrash(
            id = id,
            updatedAt = maxOf(System.currentTimeMillis(), note.updatedAt + 1L)
        )
        enqueueSync()
    }

    override suspend fun deletePermanently(id: String) {
        val userId = authManager.currentUserId
        val entity = database.noteDao().getNoteByIdSync(id) ?: return
        if (entity.userId != userId) return

        if (userId.isBlank()) {
            // No cloud account: delete locally right away.
            database.noteDao().deletePermanently(id)
            database.chatMessageDao().deleteMessagesForNote(id)
            withContext(Dispatchers.IO) { fileStorageManager.deleteNoteFiles(id) }
            return
        }

        val deletedAt = System.currentTimeMillis()
        // The tombstone hides the note immediately and prevents resurrection.
        database.noteDao().insertTombstone(SyncTombstoneEntity(id, deletedAt))
        database.noteDao().markPendingDelete(id, deletedAt)
        SyncWorker.enqueue(context, userId)
    }

    override suspend fun emptyTrash() {
        val userId = authManager.currentUserId
        val deletedNotes = database.noteDao().getDeletedNotesForUser(userId).first()
        deletedNotes.forEach { deletePermanently(it.id) }
    }

    override suspend fun clearAllNotes() {
        database.noteDao().clearAllNotes()
    }

    // ---------------------------------------------------------------------
    // Chat
    // ---------------------------------------------------------------------

    override fun getChatMessages(noteId: String): Flow<List<ChatMessage>> {
        return database.chatMessageDao().getMessagesForNote(noteId).map { list ->
            list.map { ChatMessage(it.id, it.noteId, it.isUser, it.message, it.timestamp) }
        }
    }

    override suspend fun addChatMessage(noteId: String, isUser: Boolean, message: String) {
        database.chatMessageDao().insertMessage(
            ChatMessageEntity(
                noteId = noteId,
                isUser = isUser,
                message = message,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    // ---------------------------------------------------------------------
    // Local files
    // ---------------------------------------------------------------------

    override fun getTranscriptFile(noteId: String): File? {
        val file = fileStorageManager.getTranscriptFile(noteId)
        return if (file.exists()) file else null
    }

    override fun getSummaryFile(noteId: String): File? {
        val file = fileStorageManager.getSummaryFile(noteId)
        return if (file.exists()) file else null
    }

    override fun getAudioFile(noteId: String): File? =
        fileStorageManager.findAudioFile(noteId)

    // ---------------------------------------------------------------------
    // Cloud synchronization
    // ---------------------------------------------------------------------

    private fun enqueueSync() {
        val userId = authManager.currentUserId
        if (userId.isNotBlank()) SyncWorker.enqueue(context, userId)
    }

    override suspend fun triggerCloudSync() {
        val userId = authManager.currentUserId
        if (userId.isBlank()) return
        setupRealtimeSync()
        SyncWorker.enqueue(context, userId)
    }

    override fun retryFailedSync() {
        val userId = authManager.currentUserId
        if (userId.isBlank()) return
        repositoryScope.launch {
            database.noteDao().resetFailedToPending(userId)
            SyncWorker.enqueue(context, userId)
        }
    }

    override fun retryLocalOnlyAudio() {
        val userId = authManager.currentUserId
        if (userId.isBlank()) return
        repositoryScope.launch {
            database.noteDao().resetLocalOnlyAudioToPending(userId)
            SyncWorker.enqueue(context, userId)
        }
    }

    override fun observeSyncStatus(): Flow<CloudSyncStatus> =
        userIdFlow.flatMapLatest { userId ->
            val base = CloudSyncStatus(
                isSignedIn = userId.isNotBlank(),
                userId = userId,
                email = authManager.userEmail,
                isFirebaseConfigured = authManager.isConfigured && syncManager.isConfigured
            )
            if (userId.isBlank()) {
                SyncStateBus.state.map { runtime ->
                    base.copy(
                        isAudioStorageEnabled = syncManager.isAudioStorageConfigured &&
                            runtime.audioStorageAvailable != false,
                        isSyncing = runtime.isSyncing,
                        lastSyncedAt = runtime.lastSyncedAt,
                        lastError = runtime.lastError
                    )
                }
            } else {
                combine(
                    database.noteDao().getPendingUploadCount(userId),
                    database.noteDao().getFailedUploadCount(userId),
                    database.noteDao().getPendingDeleteCount(userId),
                    SyncStateBus.state
                ) { pending, failed, deletions, runtime ->
                    base.copy(
                        isAudioStorageEnabled = syncManager.isAudioStorageConfigured &&
                            runtime.audioStorageAvailable != false,
                        isSyncing = runtime.isSyncing,
                        pendingUploads = pending,
                        failedUploads = failed,
                        pendingDeletions = deletions,
                        lastSyncedAt = runtime.lastSyncedAt,
                        lastError = runtime.lastError
                    )
                }
            }
        }

    override fun getUnassignedNotesCount(): Flow<Int> =
        database.noteDao().getUnassignedNotesCount()

    override suspend fun migrateUnassignedLocalNotesToUser(userId: String) {
        if (userId.isBlank() || userId != authManager.currentUserId) return
        database.noteDao().assignUserIdToUnassignedNotes(userId)
        setupRealtimeSync()
        SyncWorker.enqueue(context, userId)
    }

    override suspend fun refreshCloudAudioInfo(noteId: String): String? {
        val userId = authManager.currentUserId
        if (userId.isBlank()) return null

        val local = database.noteDao().getNoteByIdSyncForUser(noteId, userId) ?: return null
        val remote = syncManager.getNoteFromCloud(userId, noteId)
            ?: return local.audioStoragePath.takeIf { it.isNotBlank() }

        if (remote.audioStoragePath.isNotBlank()) {
            // Never let an older cloud copy replace audio uploaded by this device.
            val localIsNewer =
                local.audioStoragePath.isNotBlank() && local.updatedAt > remote.updatedAt
            if (!localIsNewer) {
                database.noteDao().updateCloudAudioInfo(
                    id = noteId,
                    storagePath = remote.audioStoragePath,
                    remoteUrl = remote.remoteAudioUrl,
                    fileSize = remote.fileSize,
                    uploadStatus = remote.audioUploadStatus
                )
                return remote.audioStoragePath
            }
        }
        return local.audioStoragePath.takeIf { it.isNotBlank() }
    }

    override suspend fun ensureAudioAvailable(noteId: String): String? {        val note = getNoteByIdSync(noteId) ?: return null

        val existingPath = note.audioFilePath
        if (existingPath.isNotBlank() && withContext(Dispatchers.IO) {
                File(existingPath).let { it.exists() && it.length() > 0L }
            }
        ) {
            return existingPath
        }

        val local = withContext(Dispatchers.IO) {
            fileStorageManager.findAudioFile(noteId)?.takeIf { it.length() > 0L }
        }
        if (local != null) {
            database.noteDao().updateAudioFilePath(noteId, local.absolutePath)
            return local.absolutePath
        }

        if (note.audioStoragePath.isBlank() && note.remoteAudioUrl.isBlank()) return null

        return withAudioDownloadLock(noteId) {
            // Another coroutine may have finished the download while we waited.
            val cached = withContext(Dispatchers.IO) {
                fileStorageManager.findAudioFile(noteId)?.takeIf { it.length() > 0L }
            }
            if (cached != null) {
                database.noteDao().updateAudioFilePath(noteId, cached.absolutePath)
                return@withAudioDownloadLock cached.absolutePath
            }

            val destination = downloadDestination(note)
            val downloaded = downloadAudio(note, destination)
            if (!downloaded) return@withAudioDownloadLock null

            database.noteDao().updateAudioFilePath(noteId, destination.absolutePath)
            destination.absolutePath
        }
    }

    private suspend fun downloadAudio(note: Note, destination: File): Boolean =
        if (DriveRepository.isDrivePath(note.audioStoragePath)) {
            driveRepository.downloadAudio(
                storagePath = note.audioStoragePath,
                destination = destination,
                firebaseUid = authManager.currentUserId
            )
        } else {
            syncManager.downloadAudioFile(
                storagePath = note.audioStoragePath,
                remoteUrl = note.remoteAudioUrl,
                destinationFile = destination
            )
        }

    private suspend fun <T> withAudioDownloadLock(noteId: String, block: suspend () -> T): T {
        val lock = downloadLocks[noteId] ?: run {
            val newLock = Mutex()
            downloadLocks.putIfAbsent(noteId, newLock) ?: newLock
        }
        return lock.withLock { block() }
    }

    // ---------------------------------------------------------------------
    // Realtime Firestore listener
    // ---------------------------------------------------------------------

    override fun setupRealtimeSync() {
        val userId = authManager.currentUserId
        if (userId.isBlank()) {
            stopRealtimeSync()
            return
        }
        if (activeSyncUserId == userId && realtimeListener != null) return

        stopRealtimeSync()
        activeSyncUserId = userId

        realtimeListener = syncManager.listenToCloudNotes(
            userId = userId,
            onNoteReceived = { remoteNote ->
                repositoryScope.launch { applyRemoteNote(userId, remoteNote) }
            },
            onError = { message -> SyncStateBus.reportError(message) }
        )

        tombstoneListener = syncManager.listenToTombstones(userId) { noteId, deletedAt ->
            repositoryScope.launch { applyRemoteTombstone(userId, noteId, deletedAt) }
        }
    }

    private fun stopRealtimeSync() {
        realtimeListener?.remove()
        realtimeListener = null
        tombstoneListener?.remove()
        tombstoneListener = null
        activeSyncUserId = ""
    }

    private suspend fun applyRemoteNote(userId: String, remote: Note) {
        if (authManager.currentUserId != userId) return
        if (remote.userId.isNotBlank() && remote.userId != userId) return

        val dao = database.noteDao()

        val tombstone = dao.getTombstone(remote.id)
        if (SyncConflictResolver.isTombstoned(tombstone?.deletedAt)) {
            val local = dao.getNoteByIdSync(remote.id)
            if (local == null || local.userId == userId) {
                withAudioDownloadLock(remote.id) {
                    dao.deletePermanently(remote.id)
                    withContext(Dispatchers.IO) { fileStorageManager.deleteNoteFiles(remote.id) }
                }
            }
            return
        }

        val local = dao.getNoteByIdSync(remote.id)
        var mergedAudioOnly = false
        if (local != null) {
            if (local.userId.isNotBlank() && local.userId != userId) return

            // Audio is additive: merge it even when the note text conflicts, so a
            // pending local edit can't hide a recording uploaded by another device.
            if (remote.audioStoragePath.isNotBlank() &&
                (local.audioStoragePath.isBlank() || remote.updatedAt > local.updatedAt)
            ) {
                dao.updateCloudAudioInfo(
                    id = remote.id,
                    storagePath = remote.audioStoragePath,
                    remoteUrl = remote.remoteAudioUrl,
                    fileSize = remote.fileSize,
                    uploadStatus = remote.audioUploadStatus
                )
                mergedAudioOnly = true
            }

            if (!SyncConflictResolver.shouldApplyRemote(
                    localUpdatedAt = local.updatedAt,
                    localSyncState = local.syncState,
                    remoteUpdatedAt = remote.updatedAt
                )
            ) {
                if (mergedAudioOnly) downloadAudioFor(remote)
                return
            }
        }

        val localAudio = withContext(Dispatchers.IO) { fileStorageManager.findAudioFile(remote.id) }

        withContext(Dispatchers.IO) {
            fileStorageManager.saveTranscript(remote.id, remote.transcript)
            fileStorageManager.saveSummary(
                noteId = remote.id,
                title = remote.title,
                summaryText = remote.summary,
                takeaways = remote.keyTakeaways,
                actionItems = remote.actionItems.map { it.title }
            )
        }

        val merged = remote.copy(
            audioFilePath = localAudio?.absolutePath.orEmpty(),
            syncState = SyncConflictResolver.SYNC_SYNCED
        )
        dao.insertNote(domainToEntity(merged))

        if (localAudio == null) {
            downloadAudioFor(remote)
        }
    }

    private suspend fun applyRemoteTombstone(userId: String, noteId: String, deletedAt: Long) {
        if (authManager.currentUserId != userId) return
        val dao = database.noteDao()

        val existing = dao.getTombstone(noteId)
        if (existing == null || deletedAt > existing.deletedAt) {
            dao.insertTombstone(SyncTombstoneEntity(noteId, deletedAt))
        }

        val local = dao.getNoteByIdSync(noteId)
        if (local != null && local.userId != userId) return

        // Deletion always wins over pending edits. Wait for any in-flight audio
        // download so it cannot recreate files after the purge.
        withAudioDownloadLock(noteId) {
            dao.deletePermanently(noteId)
            database.chatMessageDao().deleteMessagesForNote(noteId)
            withContext(Dispatchers.IO) { fileStorageManager.deleteNoteFiles(noteId) }
        }
    }

    private suspend fun downloadAudioFor(note: Note) {
        if (note.audioStoragePath.isBlank() && note.remoteAudioUrl.isBlank()) return

        withAudioDownloadLock(note.id) {
            val destination = downloadDestination(note)
            if (destination.exists() && destination.length() > 0L) {
                database.noteDao().updateAudioFilePath(note.id, destination.absolutePath)
                return@withAudioDownloadLock
            }
            val downloaded = downloadAudio(note, destination)
            if (downloaded) {
                database.noteDao().updateAudioFilePath(note.id, destination.absolutePath)
            }
        }
    }

    private fun downloadDestination(note: Note): File {
        val extension = when {
            DriveRepository.isDrivePath(note.audioStoragePath) ->
                DriveRepository.parseDriveLocation(note.audioStoragePath)?.extension ?: "m4a"

            note.audioStoragePath.isNotBlank() -> SyncPaths.extensionOf(note.audioStoragePath)
            note.remoteAudioUrl.isNotBlank() -> SyncPaths.extensionOf(note.remoteAudioUrl)
            else -> "m4a"
        }
        return fileStorageManager.getAudioFile(note.id, extension)
    }

    private companion object {
        const val TAG = "NoteRepository"
        const val SYNC_PREFS_NAME = "echonotes_sync_prefs"
    }
}
