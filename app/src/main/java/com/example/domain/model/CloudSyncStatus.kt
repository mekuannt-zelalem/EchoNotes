package com.example.domain.model

/**
 * UI-facing snapshot of the cloud synchronization state for the signed-in account.
 */
data class CloudSyncStatus(
    val isSignedIn: Boolean = false,
    val userId: String = "",
    val email: String = "",
    val isFirebaseConfigured: Boolean = false,
    val isAudioStorageEnabled: Boolean = false,
    val isOnline: Boolean = true,
    val isSyncing: Boolean = false,
    val pendingUploads: Int = 0,
    val failedUploads: Int = 0,
    val pendingDeletions: Int = 0,
    val lastSyncedAt: Long = 0L,
    val lastError: String? = null
) {
    val hasPendingWork: Boolean
        get() = pendingUploads > 0 || pendingDeletions > 0
}
