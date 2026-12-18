package com.example.data.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SyncRuntimeState(
    val isSyncing: Boolean = false,
    val lastError: String? = null,
    val lastSyncedAt: Long = 0L,
    val audioStorageAvailable: Boolean? = null
)

/**
 * In-process bridge between the background [SyncWorker] and the UI. The worker runs in
 * the same process, so a small singleton keeps the dashboard/settings indicators live
 * without polling the database.
 */
object SyncStateBus {

    private val _state = MutableStateFlow(SyncRuntimeState())
    val state: StateFlow<SyncRuntimeState> = _state.asStateFlow()

    fun setSyncing(isSyncing: Boolean) {
        _state.update { it.copy(isSyncing = isSyncing) }
    }

    fun reportError(error: String?) {
        _state.update { it.copy(lastError = error) }
    }

    fun markSynced(at: Long) {
        _state.update { it.copy(lastSyncedAt = at, lastError = null) }
    }

    /** Replaces the timestamp when switching accounts (per-user value from prefs). */
    fun setLastSyncedAt(at: Long) {
        _state.update { it.copy(lastSyncedAt = at) }
    }

    /** Result of probing the Cloud Storage bucket, so the UI can explain audio mode. */
    fun setAudioStorageAvailable(available: Boolean) {
        _state.update { it.copy(audioStorageAvailable = available) }
    }
}
