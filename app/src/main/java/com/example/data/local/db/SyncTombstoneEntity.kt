package com.example.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Local record of a permanent cloud deletion. Prevents a stale cloud snapshot or a
 * queued upload from resurrecting a note that was deleted permanently.
 */
@Entity(tableName = "sync_tombstones")
data class SyncTombstoneEntity(
    @PrimaryKey val noteId: String,
    val deletedAt: Long = System.currentTimeMillis()
)
