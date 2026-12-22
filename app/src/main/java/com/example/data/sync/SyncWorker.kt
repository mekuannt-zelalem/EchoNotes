package com.example.data.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.local.db.AppDatabase
import com.example.data.local.db.NoteEntity
import com.example.data.local.db.NoteSerialization
import com.example.data.local.db.SyncTombstoneEntity
import com.example.data.local.files.FileStorageManager
import com.example.data.remote.drive.DriveRepository
import com.example.data.remote.firebase.FirebaseAuthManager
import com.example.data.remote.firebase.FirebaseSyncManager
import com.example.data.remote.firebase.UploadOutcome
import com.example.domain.model.Note
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Reliable background synchronization:
 *  1. completes permanent deletions (cloud tombstone + document + audio),
 *  2. uploads audio and note metadata for queued local changes,
 *  3. retries with exponential backoff while the network is available.
 *
 * The worker never deletes a local recording until its cloud deletion has been
 * confirmed, and it never removes local audio as part of an upload.
 */
class SyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    private val database = AppDatabase.getInstance(appContext)
    private val syncManager = FirebaseSyncManager(appContext)
    private val authManager = FirebaseAuthManager.getInstance()
    private val fileStorageManager = FileStorageManager(appContext)
    private val driveRepository = DriveRepository.getInstance(appContext)
    private val syncPrefs =
        appContext.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)

    override suspend fun doWork(): Result = syncMutex.withLock { performSync() }

    private suspend fun performSync(): Result {
        val queuedUserId = inputData.getString(KEY_USER_ID).orEmpty()
        val userId = authManager.currentUserId
        if (userId.isBlank()) return Result.success()
        // Stale work queued for a previous account must never upload to the new one.
        if (queuedUserId.isNotBlank() && queuedUserId != userId) return Result.success()
        if (!syncManager.isConfigured) return Result.success()

        SyncStateBus.setSyncing(true)
        var hadFailure = false
        var firstError: String? = null

        try {
            val dao = database.noteDao()

            // 1. Permanent deletions first: tombstones always win over uploads.
            for (entity in dao.getPendingDeleteNotesSync(userId)) {
                if (authManager.currentUserId != userId) return Result.success()

                val deletedAt = entity.deletedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                dao.insertTombstone(SyncTombstoneEntity(entity.id, deletedAt))

                val tombstoneWritten = syncManager.writeTombstone(userId, entity.id, deletedAt)
                val cloudDeleteDone =
                    syncManager.deleteNoteFromCloud(
                        userId = userId,
                        noteId = entity.id,
                        deleteFirebaseAudio = !DriveRepository.isDrivePath(entity.audioStoragePath)
                    ) && driveRepository.deleteAudio(entity.audioStoragePath, userId)

                if (tombstoneWritten && cloudDeleteDone) {
                    dao.deletePermanently(entity.id)
                    database.chatMessageDao().deleteMessagesForNote(entity.id)
                    fileStorageManager.deleteNoteFiles(entity.id)
                } else {
                    hadFailure = true
                    firstError = firstError ?: "Could not complete cloud deletion."
                }
            }

            // 2. Upload queued notes.
            var audioStorageAvailable: Boolean? = null
            for (entity in dao.getPendingUploadNotesSync(userId)) {
                if (authManager.currentUserId != userId) return Result.success()

                // A local tombstone means this note was permanently deleted while a
                // stale upload was queued. Drop it instead of resurrecting it.
                if (dao.getTombstone(entity.id) != null) {
                    dao.deletePermanently(entity.id)
                    fileStorageManager.deleteNoteFiles(entity.id)
                    continue
                }

                val storageAvailable = audioStorageAvailable
                    ?: syncManager.isAudioBucketAvailable(userId).also {
                        audioStorageAvailable = it
                    }
                SyncStateBus.setAudioStorageAvailable(
                    storageAvailable || driveRepository.currentToken(userId) != null
                )

                val error = syncOne(entity, userId, storageAvailable)
                if (error != null) {
                    hadFailure = true
                    firstError = firstError ?: error
                }
            }

            if (!hadFailure) {
                val now = System.currentTimeMillis()
                syncPrefs.edit().putLong(KEY_LAST_SYNCED_AT + userId, now).apply()
                SyncStateBus.markSynced(now)
            } else {
                SyncStateBus.reportError(firstError)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Sync pass failed", e)
            hadFailure = true
            SyncStateBus.reportError(e.localizedMessage ?: "Synchronization failed.")
        } finally {
            SyncStateBus.setSyncing(false)
        }

        return if (hadFailure) Result.retry() else Result.success()
    }

    /**
     * Returns an error message on failure, or null on success.
     */
    private suspend fun syncOne(
        entity: NoteEntity,
        userId: String,
        audioStorageAvailable: Boolean
    ): String? {
        val dao = database.noteDao()
        var audioStoragePath = entity.audioStoragePath
        var remoteAudioUrl = entity.remoteAudioUrl
        var audioUploadStatus = entity.audioUploadStatus
        var fileSize = entity.fileSize

        val localAudio = resolveAudioFile(entity)
        if (localAudio != null) {
            fileSize = localAudio.length()
            when {
                audioStoragePath.isNotBlank() -> audioUploadStatus = AUDIO_UPLOADED

                !audioStorageAvailable -> {
                    // No Firebase Storage bucket. Fall back to the user's free
                    // Google Drive app-data folder when authorized.
                    val drivePath = driveRepository.uploadAudio(
                        localFile = localAudio,
                        noteId = entity.id,
                        version = entity.updatedAt,
                        firebaseUid = userId
                    )
                    if (drivePath != null) {
                        audioStoragePath = drivePath
                        audioUploadStatus = AUDIO_UPLOADED
                    } else {
                        // Audio stays local; text still synchronizes.
                        audioUploadStatus = AUDIO_LOCAL_ONLY
                    }
                }

                else -> {
                    dao.updateSyncState(
                        id = entity.id,
                        syncState = SyncConflictResolver.SYNC_SYNCING,
                        audioUploadStatus = AUDIO_UPLOADING,
                        remoteAudioUrl = remoteAudioUrl,
                        audioStoragePath = audioStoragePath
                    )
                    val uploadedPath = syncManager.uploadAudioFile(
                        userId = userId,
                        noteId = entity.id,
                        localFile = localAudio,
                        version = entity.updatedAt
                    )
                    if (uploadedPath == null) {
                        dao.updateUploadResult(
                            id = entity.id,
                            syncState = SyncConflictResolver.SYNC_FAILED,
                            audioUploadStatus = AUDIO_FAILED,
                            remoteAudioUrl = remoteAudioUrl,
                            audioStoragePath = audioStoragePath,
                            fileSize = fileSize
                        )
                        return "Audio upload failed. It will retry automatically."
                    }
                    audioStoragePath = uploadedPath
                    remoteAudioUrl = syncManager.getDownloadUrl(uploadedPath) ?: remoteAudioUrl
                    audioUploadStatus = AUDIO_UPLOADED
                }
            }
        } else {
            audioUploadStatus = if (audioStoragePath.isNotBlank()) AUDIO_UPLOADED else AUDIO_NONE
        }

        val note = entityToNote(
            entity.copy(
                audioStoragePath = audioStoragePath,
                remoteAudioUrl = remoteAudioUrl,
                audioUploadStatus = audioUploadStatus,
                fileSize = fileSize
            )
        )

        return when (val outcome = syncManager.uploadNoteToCloud(userId, note)) {
            UploadOutcome.Uploaded, UploadOutcome.RemoteNewer -> {
                // RemoteNewer means another device already has a newer copy. The
                // realtime listener applies it; retrying would only loop.
                dao.updateUploadResult(
                    id = entity.id,
                    syncState = SyncConflictResolver.SYNC_SYNCED,
                    audioUploadStatus = audioUploadStatus,
                    remoteAudioUrl = remoteAudioUrl,
                    audioStoragePath = audioStoragePath,
                    fileSize = fileSize
                )
                null
            }

            UploadOutcome.Tombstoned -> {
                dao.insertTombstone(
                    SyncTombstoneEntity(entity.id, entity.deletedAt.takeIf { it > 0L } ?: System.currentTimeMillis())
                )
                dao.deletePermanently(entity.id)
                fileStorageManager.deleteNoteFiles(entity.id)
                null
            }

            is UploadOutcome.Failed -> {
                dao.updateUploadResult(
                    id = entity.id,
                    syncState = SyncConflictResolver.SYNC_FAILED,
                    audioUploadStatus = audioUploadStatus,
                    remoteAudioUrl = remoteAudioUrl,
                    audioStoragePath = audioStoragePath,
                    fileSize = fileSize
                )
                outcome.message
            }
        }
    }

    private fun resolveAudioFile(entity: NoteEntity): File? {
        val fromEntity = entity.audioFilePath
            .takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
        return fromEntity ?: fileStorageManager.findAudioFile(entity.id)?.takeIf { it.length() > 0L }
    }

    private fun entityToNote(entity: NoteEntity): Note = Note(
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

    companion object {
        private const val TAG = "SyncWorker"
        private const val WORK_NAME = "echonotes-cloud-sync"
        private const val PERIODIC_WORK_NAME = "echonotes-cloud-sync-periodic"
        private const val KEY_USER_ID = "userId"

        // One-time and periodic work can overlap; both share this process-wide lock.
        private val syncMutex = Mutex()

        private const val SYNC_PREFS_NAME = "echonotes_sync_prefs"
        const val KEY_LAST_SYNCED_AT = "last_synced_at"

        private const val AUDIO_UPLOADING = "UPLOADING"
        private const val AUDIO_UPLOADED = "UPLOADED"
        private const val AUDIO_FAILED = "FAILED"
        private const val AUDIO_NONE = "NO_AUDIO"
        private const val AUDIO_LOCAL_ONLY = "LOCAL_ONLY"

        private fun networkConstraints(): Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        fun enqueue(context: Context, userId: String) {
            if (userId.isBlank()) return
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(networkConstraints())
                .setInputData(workDataOf(KEY_USER_ID to userId))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }

        /**
         * Periodic safety net: catches changes made on other devices and any work that
         * was interrupted (process death, connectivity loss).
         */
        fun enqueuePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(networkConstraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancel(context: Context) {
            val workManager = WorkManager.getInstance(context)
            workManager.cancelUniqueWork(WORK_NAME)
            workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
        }
    }
}
