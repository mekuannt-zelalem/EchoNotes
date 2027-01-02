package com.example.data.speech.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ModelFileIntegrityTest {
    private val spec = WhisperModelSpec(
        id = "test",
        name = "Test model",
        fileName = "test.bin",
        downloadUrl = "https://example.com/test.bin",
        sizeBytes = 5L,
        sha256 = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
        description = "Test fixture",
        tags = emptyList()
    )

    @Test
    fun acceptsOnlyExactSizeFileWithTrustedSha256() {
        val file = File.createTempFile("whisper-integrity", ".bin")
        try {
            file.writeBytes("hello".toByteArray())
            assertTrue(ModelFileIntegrity.isValid(file, spec))

            file.writeBytes("jello".toByteArray())
            assertFalse(ModelFileIntegrity.isValid(file, spec))

            file.writeBytes("hello!".toByteArray())
            assertFalse(ModelFileIntegrity.isValid(file, spec))
        } finally {
            file.delete()
        }
    }
}
