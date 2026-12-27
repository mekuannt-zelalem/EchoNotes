package com.example.data.speech

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.ModelDownloadManager
import com.example.data.local.preferences.UserPreferencesManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.DataOutputStream
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TranscriptionRoutingTest {
    private lateinit var context: Context
    private lateinit var preferences: UserPreferencesManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("echonotes_user_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        preferences = UserPreferencesManager.getInstance(context)
        preferences.setTranscriptionLanguage("en")
        preferences.setTranscriptionModel(TranscriptionModels.AUTOMATIC)
        preferences.setTranscriptionMode("automatic")
        preferences.setTranscriptionModelInstalled(TranscriptionModels.WHISPER_TINY, false)
        val modelFile = ModelDownloadManager(context).getWhisperTinyFile()
        modelFile.delete()
        File(modelFile.parentFile, "${ModelDownloadManager.WHISPER_TINY_FILE}.part").delete()
    }

    @After
    fun tearDown() {
        context.getSharedPreferences("echonotes_user_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `catalog exposes the required Ethiopian and multilingual model choices`() {
        val addis = TranscriptionModelCatalog.models.first { it.id == TranscriptionModels.ADDIS_SCRIBE }
        val whisper = TranscriptionModelCatalog.models.first { it.id == TranscriptionModels.WHISPER_TINY }
        val shook = TranscriptionModelCatalog.models.first { it.id == TranscriptionModels.SHOOK_TINY_AMHARIC }

        assertTrue(addis.languages.contains("Amharic (am)"))
        assertTrue(addis.languages.contains("Afaan Oromoo (om)"))
        assertTrue(addis.languages.contains("Tigrinya (ti)"))
        assertTrue(addis.languages.contains("Sidama (sid)"))
        assertTrue(addis.languages.contains("Wolaytta (wal)"))
        assertEquals(77_691_713L, whisper.verifiedSizeBytes)
        assertTrue(whisper.languages.contains("multilingual"))
        assertFalse(shook.available)
    }

    @Test
    fun `transcription selections and installed model metadata persist`() {
        val original = UserPreferencesManager(context)
        original.setTranscriptionLanguage("om")
        original.setTranscriptionModel(TranscriptionModels.WHISPER_TINY)
        original.setTranscriptionMode("offline")
        original.setTranscriptionModelInstalled(
            TranscriptionModels.WHISPER_TINY,
            installed = true,
            modelInfo = "sha256=verified"
        )

        val restored = UserPreferencesManager(context)
        assertEquals("om", restored.getTranscriptionLanguage())
        assertEquals(TranscriptionModels.WHISPER_TINY, restored.getTranscriptionModel())
        assertEquals("offline", restored.getTranscriptionMode())
        assertEquals(
            "sha256=verified",
            restored.getInstalledTranscriptionModelInfo()[TranscriptionModels.WHISPER_TINY]
        )
    }

    @Test
    fun `automatic international routing explains when Whisper is not installed`() {
        val audio = File.createTempFile("routing-test-", ".m4a", context.cacheDir).apply {
            writeBytes(byteArrayOf(1, 2, 3))
        }
        try {
            val error = assertThrows(IllegalStateException::class.java) {
                runBlocking {
                    TranscriptionEngineFactory(context).transcribe(audio, "en")
                }
            }
            assertTrue(error.message.orEmpty().contains("Whisper Tiny is not downloaded"))
            assertTrue(error.message.orEmpty().contains("Addis Scribe"))
        } finally {
            audio.delete()
        }
    }

    @Test
    fun `offline Amharic routing does not substitute an unsupported model`() {
        preferences.setTranscriptionMode("offline")
        val audio = File.createTempFile("routing-test-", ".m4a", context.cacheDir).apply {
            writeBytes(byteArrayOf(1, 2, 3))
        }
        try {
            val error = assertThrows(IllegalStateException::class.java) {
                runBlocking {
                    TranscriptionEngineFactory(context).transcribe(audio, "am")
                }
            }
            assertTrue(error.message.orEmpty().contains("No compatible offline Amharic model"))
        } finally {
            audio.delete()
        }
    }

    @Test
    fun `automatic Amharic and Afaan Oromoo routing uses Addis without Whisper`() {
        preferences.setTranscriptionModel(TranscriptionModels.WHISPER_TINY)
        val audio = File.createTempFile("routing-test-", ".m4a", context.cacheDir).apply {
            writeBytes(byteArrayOf(1, 2, 3))
        }
        try {
            for (language in listOf("am", "om")) {
                val error = assertThrows(IllegalStateException::class.java) {
                    runBlocking {
                        TranscriptionEngineFactory(context).transcribe(audio, language)
                    }
                }
                assertTrue(error.message.orEmpty().contains("Addis Scribe is an online model"))
                assertFalse(error.message.orEmpty().contains("Whisper Tiny is not"))
            }
        } finally {
            audio.delete()
        }
    }

    @Test
    fun `Whisper preprocessing resamples PCM WAV to mono 16 kHz`() {
        val source = File.createTempFile("source-audio-", ".wav", context.cacheDir)
        val samples = ShortArray(8_000) { index -> if (index % 2 == 0) 1_000 else -1_000 }
        writePcmWave(source, samples, sampleRate = 8_000, channels = 1)
        try {
            val converted = WhisperAudioPreprocessor.prepare(context, source)
            try {
                RandomAccessFile(converted, "r").use { wave ->
                    wave.seek(24)
                    val rate = readIntLe(wave)
                    wave.seek(40)
                    val dataBytes = readIntLe(wave)
                    assertEquals(16_000, rate)
                    assertEquals(32_000, dataBytes)
                    assertEquals(44L + dataBytes, converted.length())
                }
            } finally {
                if (converted != source) converted.delete()
            }
        } finally {
            source.delete()
        }
    }

    @Test
    fun `deleting Whisper removes installed and resumable files`() = runBlocking {
        val manager = ModelDownloadManager(context)
        val installed = manager.getWhisperTinyFile()
        installed.parentFile?.mkdirs()
        installed.writeBytes(byteArrayOf(1, 2, 3))
        File(installed.parentFile, "${ModelDownloadManager.WHISPER_TINY_FILE}.part")
            .writeBytes(byteArrayOf(4, 5))
        preferences.setTranscriptionModelInstalled(TranscriptionModels.WHISPER_TINY, true, "test")

        manager.deleteWhisperTiny()

        assertFalse(installed.exists())
        assertFalse(File(installed.parentFile, "${ModelDownloadManager.WHISPER_TINY_FILE}.part").exists())
        assertFalse(
            preferences.getInstalledTranscriptionModels().contains(TranscriptionModels.WHISPER_TINY)
        )
    }

    @Test
    fun `Whisper is not ready from file presence without a valid model`() = runBlocking {
        val manager = ModelDownloadManager(context)
        val modelFile = manager.getWhisperTinyFile()
        modelFile.parentFile?.mkdirs()
        RandomAccessFile(modelFile, "rw").use { file ->
            file.setLength(ModelDownloadManager.WHISPER_TINY_SIZE)
            file.seek(0)
            file.write(byteArrayOf('g'.code.toByte(), 'g'.code.toByte(), 'm'.code.toByte(), 'l'.code.toByte()))
        }
        try {
            assertFalse(manager.isWhisperModelReady())
            assertTrue(manager.status.value.error.orEmpty().contains("not a valid GGML Tiny model"))
        } finally {
            modelFile.delete()
        }
    }

    @Test
    fun `Whisper install metadata does not hide a corrupted model file`() = runBlocking {
        val manager = ModelDownloadManager(context)
        val modelFile = manager.getWhisperTinyFile()
        modelFile.parentFile?.mkdirs()
        RandomAccessFile(modelFile, "rw").use { file ->
            file.setLength(ModelDownloadManager.WHISPER_TINY_SIZE)
            file.seek(0)
            file.write(byteArrayOf('l'.code.toByte(), 'm'.code.toByte(), 'g'.code.toByte(), 'g'.code.toByte()))
        }
        preferences.setTranscriptionModelInstalled(
            TranscriptionModels.WHISPER_TINY,
            installed = true,
            modelInfo = "file=${ModelDownloadManager.WHISPER_TINY_FILE};" +
                "size=${ModelDownloadManager.WHISPER_TINY_SIZE};" +
                "sha256=${ModelDownloadManager.WHISPER_TINY_SHA256};runtime=whisper.cpp"
        )
        try {
            assertFalse(manager.isWhisperModelReady())
            assertTrue(manager.status.value.error.orEmpty().contains("SHA-256 integrity check"))
        } finally {
            modelFile.delete()
            preferences.setTranscriptionModelInstalled(TranscriptionModels.WHISPER_TINY, false)
        }
    }

    private fun writePcmWave(file: File, samples: ShortArray, sampleRate: Int, channels: Int) {
        val dataSize = samples.size * 2
        DataOutputStream(file.outputStream().buffered()).use { output ->
            output.writeBytes("RIFF")
            output.writeIntLe(36 + dataSize)
            output.writeBytes("WAVEfmt ")
            output.writeIntLe(16)
            output.writeShortLe(1)
            output.writeShortLe(channels)
            output.writeIntLe(sampleRate)
            output.writeIntLe(sampleRate * channels * 2)
            output.writeShortLe(channels * 2)
            output.writeShortLe(16)
            output.writeBytes("data")
            output.writeIntLe(dataSize)
            samples.forEach { output.writeShortLe(it.toInt()) }
        }
    }

    private fun DataOutputStream.writeIntLe(value: Int) {
        repeat(4) { shift -> write((value ushr (shift * 8)) and 0xff) }
    }

    private fun DataOutputStream.writeShortLe(value: Int) {
        write(value and 0xff)
        write((value ushr 8) and 0xff)
    }

    private fun readIntLe(input: RandomAccessFile): Int {
        val b0 = input.read()
        val b1 = input.read()
        val b2 = input.read()
        val b3 = input.read()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }
}
