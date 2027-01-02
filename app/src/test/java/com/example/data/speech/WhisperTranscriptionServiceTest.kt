package com.example.data.speech

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WhisperTranscriptionServiceTest {

    private lateinit var context: Context
    private lateinit var service: WhisperTranscriptionService
    private lateinit var audioFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        try {
            val config = Configuration.Builder()
                .setMinimumLoggingLevel(Log.DEBUG)
                .setExecutor(Executors.newSingleThreadExecutor())
                .build()
            WorkManager.initialize(context, config)
        } catch (_: IllegalStateException) {
            // Already initialized.
        }
        val modelsDir = File(context.filesDir, "models")
        modelsDir.mkdirs()
        modelsDir.listFiles()?.forEach { it.delete() }
        service = WhisperTranscriptionService.getInstance(context)
        audioFile = File.createTempFile("whisper_service_test", ".wav").apply {
            writeBytes(ByteArray(64))
        }
    }

    @After
    fun tearDown() {
        audioFile.delete()
    }

    @Test
    fun `unsupported languages are rejected before inference`() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                service.transcribe(audioFile, "whisper-base", "fr") {}
            }
        }
        assertTrue(error.message.orEmpty().contains("automatic detection, English, and Amharic"))
    }

    @Test
    fun `supported languages pass validation and reach model verification`() {
        listOf("auto", "en", "am").forEach { language ->
            val error = assertThrows(IOException::class.java) {
                runBlocking {
                    service.transcribe(audioFile, "whisper-base", language) {}
                }
            }
            assertTrue(
                error.message.orEmpty().contains("Settings > Offline voice models")
            )
        }
    }

    @Test
    fun `unsupported model ids are rejected`() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                service.transcribe(audioFile, "whisper-unknown", "en") {}
            }
        }
        assertTrue(error.message.orEmpty().contains("not supported"))
    }

    @Test
    fun `missing model failure guides user to offline voice models without modifying audio`() {
        val originalBytes = audioFile.readBytes().copyOf()
        val error = assertThrows(IOException::class.java) {
            runBlocking {
                service.transcribe(audioFile, "whisper-base", "en") {}
            }
        }
        assertTrue(error.message.orEmpty().contains("Whisper Base Multilingual"))
        assertTrue(error.message.orEmpty().contains("Settings > Offline voice models"))
        assertTrue(audioFile.exists())
        assertTrue(originalBytes.contentEquals(audioFile.readBytes()))
    }
}
