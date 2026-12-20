package com.example.data.sync

/**
 * Deterministic conflict rules shared by the realtime listener and the upload worker.
 *
 * Strategy: last-writer-wins on [com.example.domain.model.Note.updatedAt] with these rules:
 *  - A remote snapshot is applied when it is strictly newer than the local copy.
 *  - On a timestamp tie the cloud copy wins, unless the local copy still has unsynced
 *    changes (pending upload / syncing / failed), in which case the local edit is kept
 *    and pushed.
 *  - Uploads only overwrite a cloud copy that is missing or strictly older. Ties keep
 *    the cloud copy to avoid upload/download ping-pong between devices.
 *  - Permanent-deletion tombstones always win: a deleted note never reappears.
 */
object SyncConflictResolver {

    const val SYNC_PENDING_UPLOAD = "PENDING_UPLOAD"
    const val SYNC_SYNCING = "SYNCING"
    const val SYNC_FAILED = "FAILED"
    const val SYNC_SYNCED = "SYNCED"
    const val SYNC_PENDING_DELETE = "PENDING_DELETE"

    fun hasUnsyncedLocalChanges(syncState: String): Boolean =
        syncState == SYNC_PENDING_UPLOAD || syncState == SYNC_SYNCING || syncState == SYNC_FAILED

    fun shouldApplyRemote(
        localUpdatedAt: Long,
        localSyncState: String,
        remoteUpdatedAt: Long
    ): Boolean {
        if (remoteUpdatedAt > localUpdatedAt) return true
        if (remoteUpdatedAt < localUpdatedAt) return false
        // Equal timestamps: cloud wins unless local work would otherwise be lost.
        return !hasUnsyncedLocalChanges(localSyncState)
    }

    fun shouldUpload(localUpdatedAt: Long, remoteUpdatedAt: Long?): Boolean =
        remoteUpdatedAt == null || localUpdatedAt > remoteUpdatedAt

    /**
     * Tombstones are authoritative regardless of timestamps or pending local edits.
     */
    fun isTombstoned(tombstoneDeletedAt: Long?): Boolean = tombstoneDeletedAt != null
}
