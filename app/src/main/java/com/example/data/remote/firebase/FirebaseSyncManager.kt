package com.example.data.remote.firebase

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.sync.SyncConflictResolver
import com.example.domain.model.ActionItem
import com.example.domain.model.Note
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.tasks.await
import java.io.File

sealed interface UploadOutcome {
    data object Uploaded : UploadOutcome
    data object RemoteNewer : UploadOutcome
    data object Tombstoned : UploadOutcome
    data class Failed(val message: String) : UploadOutcome
}

/**
 * Firebase-backed cloud storage for notes, transcripts and audio.
 *
 * Firestore layout:
 *   users/{uid}/notes/{noteId}
 *   users/{uid}/tombstones/{noteId}
 * Cloud Storage layout:
 *   users/{uid}/audio/{noteId}.{extension}
 *
 * Every method degrades gracefully when Firebase has not been configured yet
 * (google-services.json missing), so the offline-first app keeps working.
 */
class FirebaseSyncManager(private val context: Context) {

    private val firestore: FirebaseFirestore? by lazy {
        runCatching { FirebaseFirestore.getInstance() }.getOrNull()
    }
    private val storage: FirebaseStorage? by lazy {
        runCatching { FirebaseStorage.getInstance() }.getOrNull()
    }

    val isConfigured: Boolean
        get() = firestore != null

    /** False on the Spark plan: metadata still syncs, audio stays local. */
    val isAudioStorageConfigured: Boolean
        get() = storage != null

    /**
     * Probes whether the Storage bucket actually exists. [FirebaseStorage.getInstance]
     * can succeed even when Storage was never provisioned, in which case uploads would
     * retry forever. A 404 means the bucket is missing; 403 means it exists but the
     * rules/App Check rejected us (that should surface as a real error, not local-only).
     */
    suspend fun isAudioBucketAvailable(userId: String): Boolean {
        val storage = storage ?: return false
        if (userId.isBlank()) return false
        return try {
            storage.reference.child(SyncPaths.audioDirectoryPath(userId)).listAll().await()
            true
        } catch (e: StorageException) {
            e.httpResultCode != 404
        } catch (_: Exception) {
            true
        }
    }

    private fun notesCollection(userId: String) =
        firestore!!.collection("users").document(userId).collection("notes")

    private fun tombstonesCollection(userId: String) =
        firestore!!.collection("users").document(userId).collection("tombstones")

    // ---------------------------------------------------------------------
    // Cloud Storage
    // ---------------------------------------------------------------------

    /**
     * Uploads [localFile] to the user's private audio prefix. Returns the storage path
     * on success. Re-uploading the same note overwrites the same object, which makes
     * interrupted uploads idempotent.
     */
    suspend fun uploadAudioFile(
        userId: String,
        noteId: String,
        localFile: File,
        version: Long
    ): String? {
        val storage = storage ?: return null
        if (userId.isBlank() || !localFile.exists() || localFile.length() == 0L) return null

        val extension = SyncPaths.extensionOf(localFile.name)
        val storagePath = SyncPaths.audioStoragePath(userId, noteId, extension, version)
        return try {
            val metadata = StorageMetadata.Builder()
                .setContentType(SyncPaths.mimeTypeForExtension(extension))
                .build()
            storage.reference.child(storagePath)
                .putFile(Uri.fromFile(localFile), metadata)
                .await()
            storagePath
        } catch (e: Exception) {
            Log.e(TAG, "Audio upload failed for $noteId", e)
            null
        }
    }

    suspend fun getDownloadUrl(storagePath: String): String? {
        val storage = storage ?: return null
        if (storagePath.isBlank()) return null
        return try {
            storage.reference.child(storagePath).downloadUrl.await().toString()
        } catch (e: Exception) {
            Log.w(TAG, "Could not resolve download URL for $storagePath: ${e.message}")
            null
        }
    }

    /**
     * Downloads a recording into [destinationFile]. Uses a temporary ".part" file so an
     * interrupted download never leaves a corrupt playable file behind.
     */
    suspend fun downloadAudioFile(
        storagePath: String,
        remoteUrl: String,
        destinationFile: File
    ): Boolean {
        val storage = storage ?: return false
        val reference = when {
            storagePath.isNotBlank() -> storage.reference.child(storagePath)
            remoteUrl.isNotBlank() -> runCatching { storage.getReferenceFromUrl(remoteUrl) }.getOrNull()
            else -> null
        } ?: return false

        val parent = destinationFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val tempFile = File(destinationFile.parentFile, "${destinationFile.name}.part")
        return try {
            if (tempFile.exists()) tempFile.delete()
            reference.getFile(tempFile).await()
            if (destinationFile.exists()) destinationFile.delete()
            val moved = tempFile.renameTo(destinationFile)
            if (!moved) {
                tempFile.copyTo(destinationFile, overwrite = true)
                tempFile.delete()
            }
            destinationFile.exists() && destinationFile.length() > 0
        } catch (e: Exception) {
            Log.e(TAG, "Audio download failed for ${destinationFile.name}", e)
            runCatching { tempFile.delete() }
            false
        }
    }

    private suspend fun deleteAudioForNote(userId: String, noteId: String, storagePath: String) {
        val storage = storage ?: return
        if (storagePath.isNotBlank()) {
            runCatching { storage.reference.child(storagePath).delete().await() }
        }
        // Clean up any leftover objects for this note (for example after an extension change).
        runCatching {
            val prefix = SyncPaths.sanitizeSegment(noteId) + "/"
            val result = storage.reference.child(SyncPaths.audioDirectoryPath(userId)).listAll().await()
            result.items
                .filter { it.name.startsWith(prefix) }
                .forEach { item -> runCatching { item.delete().await() } }
        }
    }

    // ---------------------------------------------------------------------
    // Firestore notes
    // ---------------------------------------------------------------------

    suspend fun uploadNoteToCloud(userId: String, note: Note): UploadOutcome {
        val firestore = firestore
            ?: return UploadOutcome.Failed("Firebase is not configured on this build.")
        if (userId.isBlank()) return UploadOutcome.Failed("No signed-in account.")

        val docRef = notesCollection(userId).document(note.id)
        val tombstoneRef = tombstonesCollection(userId).document(note.id)

        return try {
            firestore.runTransaction { transaction ->
                if (transaction.get(tombstoneRef).exists()) {
                    return@runTransaction UploadOutcome.Tombstoned
                }

                val snapshot = transaction.get(docRef)
                val remoteUpdatedAt =
                    if (snapshot.exists()) snapshot.getLong("updatedAt") else null

                if (!SyncConflictResolver.shouldUpload(note.updatedAt, remoteUpdatedAt)) {
                    return@runTransaction UploadOutcome.RemoteNewer
                }

                transaction.set(docRef, noteToCloudMap(userId, note))
                UploadOutcome.Uploaded
            }.await()
        } catch (e: Exception) {
            Log.e(TAG, "Firestore upload failed for ${note.id}", e)
            UploadOutcome.Failed(e.localizedMessage ?: "Cloud write failed.")
        }
    }

    /**
     * Writes a permanent-deletion tombstone. Tombstones outlive the note document so
     * no device can resurrect a deleted recording.
     */
    suspend fun writeTombstone(userId: String, noteId: String, deletedAt: Long): Boolean {
        val firestore = firestore ?: return false
        if (userId.isBlank()) return false
        return try {
            tombstonesCollection(userId).document(noteId)
                .set(mapOf("noteId" to noteId, "deletedAt" to deletedAt, "userId" to userId))
                .await()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write tombstone for $noteId", e)
            false
        }
    }

    suspend fun deleteNoteFromCloud(
        userId: String,
        noteId: String,
        deleteFirebaseAudio: Boolean = true
    ): Boolean {        val firestore = firestore ?: return false
        if (userId.isBlank()) return false
        return try {
            val docRef = notesCollection(userId).document(noteId)
            val snapshot = runCatching { docRef.get().await() }.getOrNull()
            val storagePath = snapshot?.getString("audioStoragePath").orEmpty()

            docRef.delete().await()
            if (deleteFirebaseAudio) {
                deleteAudioForNote(userId, noteId, storagePath)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Cloud delete failed for $noteId", e)
            false
        }
    }

    /** One-shot read used to repair a note whose audio fields didn't reach the device. */
    suspend fun getNoteFromCloud(userId: String, noteId: String): Note? {
        val firestore = firestore ?: return null
        if (userId.isBlank() || noteId.isBlank()) return null
        return try {
            val doc = notesCollection(userId).document(noteId).get().await()
            if (!doc.exists()) null else docToNote(doc, userId)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read cloud note $noteId", e)
            null
        }
    }

    fun listenToCloudNotes(        userId: String,
        onNoteReceived: (Note) -> Unit,
        onError: (String) -> Unit = {}
    ): ListenerRegistration? {
        val firestore = firestore ?: return null
        if (userId.isBlank()) return null
        return try {
            notesCollection(userId).addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error.localizedMessage ?: "Cloud listener failed.")
                    return@addSnapshotListener
                }
                snapshot?.documents?.forEach { doc ->
                    docToNote(doc, userId)?.let(onNoteReceived)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start note listener", e)
            null
        }
    }

    fun listenToTombstones(
        userId: String,
        onTombstone: (noteId: String, deletedAt: Long) -> Unit
    ): ListenerRegistration? {
        val firestore = firestore ?: return null
        if (userId.isBlank()) return null
        return try {
            tombstonesCollection(userId).addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                snapshot?.documents?.forEach { doc ->
                    val noteId = doc.getString("noteId") ?: doc.id
                    val deletedAt = doc.getLong("deletedAt") ?: 0L
                    onTombstone(noteId, deletedAt)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start tombstone listener", e)
            null
        }
    }

    // ---------------------------------------------------------------------
    // Mapping
    // ---------------------------------------------------------------------

    private fun noteToCloudMap(userId: String, note: Note): Map<String, Any?> = mapOf(
        "id" to note.id,
        "recordingId" to note.id,
        "title" to note.title,
        "transcript" to note.transcript,
        "transcription" to note.transcript,
        "summary" to note.summary,
        "keyTakeaways" to note.keyTakeaways,
        "actionItems" to note.actionItems.map {
            mapOf(
                "id" to it.id,
                "title" to it.title,
                "isCompleted" to it.isCompleted,
                "dueDate" to it.dueDate
            )
        },
        "audioStoragePath" to note.audioStoragePath,
        "remoteAudioUrl" to note.remoteAudioUrl,
        "audioUploadStatus" to note.audioUploadStatus,
        "transcriptionStatus" to note.transcriptionStatus,
        "durationSeconds" to note.durationSeconds,
        "fileSize" to note.fileSize,
        "category" to note.category,
        "timestamp" to note.timestamp,
        "createdAt" to note.timestamp,
        "updatedAt" to note.updatedAt,
        "isDeleted" to note.isDeleted,
        "deletedAt" to note.deletedAt,
        "isLocked" to note.isLocked,
        "isFavorite" to note.isFavorite,
        "userId" to userId,
        "schemaVersion" to 2
    )

    private fun docToNote(doc: DocumentSnapshot, ownerUserId: String): Note? {
        val storedUserId = doc.getString("userId")
        // Documents live under the owner's UID; reject anything that claims another user.
        if (storedUserId != null && storedUserId != ownerUserId) return null
        val userId = storedUserId ?: ownerUserId
        val id = doc.id.ifBlank { doc.getString("id") ?: return null }

        val audioStoragePath = doc.getString("audioStoragePath") ?: ""
        val remoteAudioUrl = doc.getString("remoteAudioUrl") ?: ""

        val actionItemsRaw = doc.get("actionItems") as? List<*>
        val actionItems = actionItemsRaw?.mapNotNull { item ->
            if (item is Map<*, *>) {
                ActionItem(
                    id = item["id"]?.toString().orEmpty(),
                    title = item["title"]?.toString().orEmpty(),
                    isCompleted = item["isCompleted"] as? Boolean ?: false,
                    dueDate = item["dueDate"]?.toString()
                )
            } else {
                null
            }
        } ?: emptyList()

        val takeawaysRaw = doc.get("keyTakeaways") as? List<*>
        val keyTakeaways = takeawaysRaw?.mapNotNull { it?.toString() } ?: emptyList()

        return Note(
            id = id,
            title = doc.getString("title") ?: "Untitled",
            transcript = doc.getString("transcript") ?: doc.getString("transcription") ?: "",
            summary = doc.getString("summary") ?: "",
            keyTakeaways = keyTakeaways,
            actionItems = actionItems,
            durationSeconds = doc.getLong("durationSeconds") ?: 0L,
            category = doc.getString("category") ?: "All",
            timestamp = doc.getLong("timestamp") ?: doc.getLong("createdAt")
                ?: System.currentTimeMillis(),
            isDeleted = doc.getBoolean("isDeleted") ?: false,
            deletedAt = doc.getLong("deletedAt") ?: 0L,
            isLocked = doc.getBoolean("isLocked") ?: false,
            isFavorite = doc.getBoolean("isFavorite") ?: false,
            syncState = SyncConflictResolver.SYNC_SYNCED,
            remoteAudioUrl = remoteAudioUrl,
            updatedAt = doc.getLong("updatedAt") ?: 0L,
            userId = userId,
            audioStoragePath = audioStoragePath,
            fileSize = doc.getLong("fileSize") ?: 0L,
            audioUploadStatus = doc.getString("audioUploadStatus")
                ?: if (audioStoragePath.isNotBlank() || remoteAudioUrl.isNotBlank()) "UPLOADED" else "NO_AUDIO",
            transcriptionStatus = doc.getString("transcriptionStatus")
                ?: if ((doc.getString("transcript") ?: doc.getString("transcription") ?: "").isBlank()) "PENDING" else "COMPLETE"
        )
    }

    private companion object {
        const val TAG = "FirebaseSyncManager"
    }
}
