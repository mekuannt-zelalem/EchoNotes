package com.example.data.remote.firebase

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncPathsTest {

    @Test
    fun `storage path is scoped to the user and note`() {
        assertEquals(
            "users/uid123/audio/note-1/0.m4a",
            SyncPaths.audioStoragePath("uid123", "note-1", "m4a")
        )
        assertEquals(
            "users/uid123/audio/note-1/123.mp3",
            SyncPaths.audioStoragePath("uid123", "note-1", "mp3", version = 123)
        )
    }

    @Test
    fun `unsafe path characters are sanitized`() {
        assertEquals(
            "users/uid_1/audio/note_2/0.mp3",
            SyncPaths.audioStoragePath("uid/1", "note 2", "mp3")
        )
    }

    @Test
    fun `extension parsing handles urls and unknown names`() {
        assertEquals("m4a", SyncPaths.extensionOf("recording.m4a"))
        assertEquals("mp3", SyncPaths.extensionOf("https://host/file.mp3?alt=media&token=x"))
        assertEquals("m4a", SyncPaths.extensionOf("no-extension"))
        assertEquals("m4a", SyncPaths.extensionOf("weird.!!!".replace("!", "")))
    }

    @Test
    fun `mime types map to audio`() {
        assertEquals("audio/mp4", SyncPaths.mimeTypeForExtension("m4a"))
        assertEquals("audio/mpeg", SyncPaths.mimeTypeForExtension("mp3"))
        assertEquals("audio/wav", SyncPaths.mimeTypeForExtension("wav"))
        assertEquals("application/octet-stream", SyncPaths.mimeTypeForExtension("bin"))
    }
}
