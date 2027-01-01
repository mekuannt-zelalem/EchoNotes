package com.example.data.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WhisperTranscriptionEngineTest {

    @Test
    fun `initialize rejects blank missing directory and empty model paths`() {
        NativeWhisperTranscriptionEngine().use { engine ->
            val blank = assertThrows(IllegalArgumentException::class.java) {
                engine.initialize("   ")
            }
            assertTrue(blank.message.orEmpty().contains("empty"))

            val missingPath = File(System.getProperty("java.io.tmpdir"), "missing-whisper-model-${System.nanoTime()}.bin")
            val missing = assertThrows(IllegalArgumentException::class.java) {
                engine.initialize(missingPath.absolutePath)
            }
            assertTrue(missing.message.orEmpty().contains("does not exist"))

            val directory = File(System.getProperty("java.io.tmpdir"), "whisper-model-dir-${System.nanoTime()}")
            assertTrue(directory.mkdirs())
            try {
                val notAFile = assertThrows(IllegalArgumentException::class.java) {
                    engine.initialize(directory.absolutePath)
                }
                assertTrue(notAFile.message.orEmpty().contains("not a file"))
            } finally {
                directory.delete()
            }

            val emptyFile = File.createTempFile("whisper_empty_model", ".bin")
            try {
                emptyFile.writeBytes(ByteArray(0))
                val empty = assertThrows(IllegalArgumentException::class.java) {
                    engine.initialize(emptyFile.absolutePath)
                }
                assertTrue(empty.message.orEmpty().contains("empty"))
            } finally {
                emptyFile.delete()
            }
            assertFalse(engine.isLoaded())
        }
    }

    @Test
    fun `initialize on a non-empty file reports native load failure without reporting loaded`() {
        val modelFile = File.createTempFile("whisper_invalid_model", ".bin")
        try {
            modelFile.writeBytes(byteArrayOf(1, 2, 3, 4))
            NativeWhisperTranscriptionEngine().use { engine ->
                val error = assertThrows(IllegalStateException::class.java) {
                    engine.initialize(modelFile.absolutePath)
                }
                // Host JVM unit tests do not ship the Android native library; the engine must fail
                // cleanly instead of pretending inference is available.
                assertTrue(
                    error.message.orEmpty().contains("native library", ignoreCase = true) ||
                        error.message.orEmpty().contains("whisper.cpp", ignoreCase = true)
                )
                assertFalse(engine.isLoaded())
                assertEquals(0, engine.progressPercent())
                engine.requestCancellation()
                engine.release()
            }
            assertTrue(modelFile.exists())
        } finally {
            modelFile.delete()
        }
    }

    @Test
    fun `operations before initialization fail safely`() {
        val engine = NativeWhisperTranscriptionEngine()
        assertFalse(engine.isLoaded())
        assertEquals(0, engine.progressPercent())
        engine.requestCancellation()
        engine.release()
        engine.close()

        val error = assertThrows(IllegalStateException::class.java) {
            engine.transcribe(floatArrayOf(0.1f, 0.2f), "en", 2)
        }
        assertTrue(error.message.orEmpty().isNotBlank())

        val langError = assertThrows(IllegalStateException::class.java) {
            engine.transcribe(floatArrayOf(0.1f, 0.2f), "en-US", 2)
        }
        assertTrue(
            langError.message.orEmpty().contains("native library", ignoreCase = true) ||
                langError.message.orEmpty().contains("not initialized", ignoreCase = true)
        )
    }
}

