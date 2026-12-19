package com.example.data.remote.drive

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.file.Files

/**
 * Opt-in integration test against the real Google Drive API.
 * Run with DRIVE_TEST_TOKEN set to a valid access token.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DriveApiClientLiveTest {

    @Test
    fun `real upload stores the file bytes`() = runBlocking {
        val token = System.getenv("DRIVE_TEST_TOKEN")
        assumeTrue("DRIVE_TEST_TOKEN not set", !token.isNullOrBlank())

        val api = DriveApiClient()
        val file = Files.createTempFile("echonotes-live", ".bin").toFile()
        file.writeBytes(ByteArray(200) { (it % 251).toByte() })

        var fileId: String? = null
        try {
            val result = api.uploadFile(
                accessToken = token!!,
                file = file,
                name = "echonotes_live_test_${System.currentTimeMillis()}.bin",
                mimeType = "application/octet-stream"
            )
            assertTrue("upload failed: ${result.exceptionOrNull()}", result.isSuccess)
            fileId = result.getOrNull()
            assertNotNull(fileId)

            val stored = api.listAppDataFiles(token)
                .firstOrNull { it.id == fileId }
            assertNotNull("uploaded file not listed", stored)
            assertEquals(200L, stored?.size)
        } finally {
            if (fileId != null) api.deleteFile(token!!, fileId)
            file.delete()
        }
    }
}
