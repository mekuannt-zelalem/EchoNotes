package com.example.data.remote.firebase

import java.util.Locale

/**
 * Pure helpers for Cloud Storage object paths. Kept free of Android dependencies so
 * they can be unit-tested.
 */
object SyncPaths {

    private val unsafeSegmentChars = Regex("[^A-Za-z0-9._-]")
    private val unsafeExtensionChars = Regex("[^a-z0-9]")

    fun sanitizeSegment(value: String): String =
        value.trim().replace(unsafeSegmentChars, "_").ifBlank { "unknown" }

    fun extensionOf(fileName: String): String =
        fileName.substringBefore('?')
            .substringAfterLast('.', "")
            .lowercase(Locale.ROOT)
            .replace(unsafeExtensionChars, "")
            .ifBlank { "m4a" }

    fun audioStoragePath(
        userId: String,
        noteId: String,
        extension: String,
        version: Long = 0L
    ): String {
        val safeUser = sanitizeSegment(userId)
        val safeNote = sanitizeSegment(noteId)
        val safeExtension = extension.lowercase(Locale.ROOT)
            .replace(unsafeExtensionChars, "")
            .ifBlank { "m4a" }
        // Version segment keeps an older device from overwriting a newer recording.
        return "users/$safeUser/audio/$safeNote/${version.coerceAtLeast(0L)}.$safeExtension"
    }

    fun audioDirectoryPath(userId: String): String =
        "users/${sanitizeSegment(userId)}/audio"

    fun mimeTypeForExtension(extension: String): String = when (extension.lowercase(Locale.ROOT)) {
        "m4a", "mp4" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "aac" -> "audio/aac"
        "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        "aiff", "aif" -> "audio/aiff"
        "webm" -> "audio/webm"
        else -> "application/octet-stream"
    }
}
