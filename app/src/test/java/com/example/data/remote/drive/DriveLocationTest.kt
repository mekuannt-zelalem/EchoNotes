package com.example.data.remote.drive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveLocationTest {

    @Test
    fun `drive paths round trip`() {
        val path = DriveRepository.drivePath("file-id_123", "mp3")
        assertEquals("drive://file-id_123/mp3", path)
        assertTrue(DriveRepository.isDrivePath(path))
        assertEquals(
            DriveLocation(fileId = "file-id_123", extension = "mp3"),
            DriveRepository.parseDriveLocation(path)
        )
    }

    @Test
    fun `firebase storage paths are not drive paths`() {
        assertFalse(DriveRepository.isDrivePath("users/uid/audio/note/1.m4a"))
        assertNull(DriveRepository.parseDriveLocation("users/uid/audio/note/1.m4a"))
    }

    @Test
    fun `missing extension falls back to m4a`() {
        assertEquals(
            DriveLocation(fileId = "abc", extension = "m4a"),
            DriveRepository.parseDriveLocation("drive://abc")
        )
    }
}
