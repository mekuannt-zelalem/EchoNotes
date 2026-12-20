package com.example.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncConflictResolverTest {

    @Test
    fun `remote newer applies regardless of local state`() {
        assertTrue(
            SyncConflictResolver.shouldApplyRemote(
                localUpdatedAt = 100,
                localSyncState = SyncConflictResolver.SYNC_PENDING_UPLOAD,
                remoteUpdatedAt = 200
            )
        )
        assertTrue(
            SyncConflictResolver.shouldApplyRemote(
                localUpdatedAt = 100,
                localSyncState = SyncConflictResolver.SYNC_SYNCED,
                remoteUpdatedAt = 200
            )
        )
    }

    @Test
    fun `remote older never applies`() {
        assertFalse(
            SyncConflictResolver.shouldApplyRemote(
                localUpdatedAt = 200,
                localSyncState = SyncConflictResolver.SYNC_SYNCED,
                remoteUpdatedAt = 100
            )
        )
        assertFalse(
            SyncConflictResolver.shouldApplyRemote(
                localUpdatedAt = 200,
                localSyncState = SyncConflictResolver.SYNC_PENDING_UPLOAD,
                remoteUpdatedAt = 100
            )
        )
    }

    @Test
    fun `ties keep pending local work but prefer cloud for synced notes`() {
        assertFalse(
            SyncConflictResolver.shouldApplyRemote(
                localUpdatedAt = 100,
                localSyncState = SyncConflictResolver.SYNC_PENDING_UPLOAD,
                remoteUpdatedAt = 100
            )
        )
        assertTrue(
            SyncConflictResolver.shouldApplyRemote(
                localUpdatedAt = 100,
                localSyncState = SyncConflictResolver.SYNC_SYNCED,
                remoteUpdatedAt = 100
            )
        )
    }

    @Test
    fun `upload only wins when cloud copy is older or missing`() {
        assertTrue(SyncConflictResolver.shouldUpload(localUpdatedAt = 100, remoteUpdatedAt = null))
        assertTrue(SyncConflictResolver.shouldUpload(localUpdatedAt = 200, remoteUpdatedAt = 100))
        assertFalse(SyncConflictResolver.shouldUpload(localUpdatedAt = 100, remoteUpdatedAt = 100))
        assertFalse(SyncConflictResolver.shouldUpload(localUpdatedAt = 100, remoteUpdatedAt = 200))
    }

    @Test
    fun `tombstones always win`() {
        assertTrue(SyncConflictResolver.isTombstoned(123L))
        assertFalse(SyncConflictResolver.isTombstoned(null))
    }

    @Test
    fun `unsynced states are recognized`() {
        assertEquals(
            listOf(true, true, true, false, false),
            listOf(
                SyncConflictResolver.SYNC_PENDING_UPLOAD,
                SyncConflictResolver.SYNC_SYNCING,
                SyncConflictResolver.SYNC_FAILED,
                SyncConflictResolver.SYNC_SYNCED,
                SyncConflictResolver.SYNC_PENDING_DELETE
            ).map(SyncConflictResolver::hasUnsyncedLocalChanges)
        )
    }
}
