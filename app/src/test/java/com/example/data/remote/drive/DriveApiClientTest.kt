package com.example.data.remote.drive

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DriveApiClientTest {

    private fun clientWith(handler: (Request) -> Response): OkHttpClient =
        OkHttpClient.Builder().addInterceptor { chain ->
            handler(chain.request())
        }.build()

    private fun response(
        request: Request,
        code: Int = 200,
        body: String = "",
        location: String? = null
    ): Response = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("test")
        .apply { location?.let { header("Location", it) } }
        .body(body.toResponseBody("application/json".toMediaType()))
        .build()

    @Test
    fun `upload starts a resumable session and returns the file id`() = runBlocking {
        val requests = mutableListOf<Request>()
        val api = DriveApiClient(
            clientWith { request ->
                requests += request
                if (request.method == "POST") {
                    response(request, body = "{}", location = "https://upload.example/session")
                } else {
                    response(request, body = "{\"id\":\"file123\"}")
                }
            }
        )

        val file = Files.createTempFile("echonotes", ".m4a").toFile()
        file.writeBytes(byteArrayOf(1, 2, 3, 4))

        try {
            val result = api.uploadFile("token", file, "note.m4a", "audio/mp4")
            assertEquals("file123", result.getOrNull())
            assertEquals(2, requests.size)
            assertEquals("Bearer token", requests[0].header("Authorization"))
            assertEquals(true, requests[0].url.toString().contains("/upload/drive/v3/files"))
            assertEquals("https://upload.example/session", requests[1].url.toString())
            assertEquals("bytes 0-3/4", requests[1].header("Content-Range"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun `download streams to destination without leaving a part file`() = runBlocking {
        val payload = byteArrayOf(9, 8, 7, 6, 5)
        val api = DriveApiClient(
            clientWith { request ->
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(payload.toResponseBody("audio/mp4".toMediaType()))
                    .build()
            }
        )

        val directory = Files.createTempDirectory("echonotes-download").toFile()
        val destination = File(directory, "note.m4a")

        try {
            assertTrue(api.downloadFile("token", "file123", destination))
            assertArrayEquals(payload, destination.readBytes())
            assertFalse(File(directory, "note.m4a.part").exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `delete treats missing file as success`() = runBlocking {
        val api = DriveApiClient(clientWith { request -> response(request, code = 404) })
        assertTrue(api.deleteFile("token", "gone"))
    }

    @Test
    fun `unauthorized upload is reported`() = runBlocking {
        val api = DriveApiClient(
            clientWith { request -> response(request, code = 401, body = "{}") }
        )
        val file = Files.createTempFile("echonotes", ".m4a").toFile()
        file.writeBytes(byteArrayOf(1))
        try {
            val error = api.uploadFile("expired", file, "note.m4a", "audio/mp4").exceptionOrNull()
            assertTrue(error is DriveApiException)
            assertTrue((error as DriveApiException).isAuthError)
        } finally {
            file.delete()
        }
    }
}
