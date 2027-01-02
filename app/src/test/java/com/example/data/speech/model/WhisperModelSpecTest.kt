package com.example.data.speech.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhisperModelSpecTest {

    @Test
    fun `verify supported models list contains base and small`() {
        val models = WhisperModelSpec.SUPPORTED_MODELS
        assertEquals(2, models.size)

        val base = models.firstOrNull { it.id == "whisper-base" }
        assertNotNull(base)
        assertEquals("Whisper Base Multilingual", base?.name)
        assertEquals("ggml-base.bin", base?.fileName)
        assertEquals("https://huggingface.co/ggerganov/whisper.cpp/resolve/80da2d8bfee42b0e836fc3a9890373e5defc00a6/ggml-base.bin", base?.downloadUrl)
        assertEquals(147951465L, base?.sizeBytes)
        assertEquals("60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe", base?.sha256)
        assertEquals("MIT", base?.license)
        assertTrue(base?.tags?.contains("99 Languages") == true)

        val small = models.firstOrNull { it.id == "whisper-small" }
        assertNotNull(small)
        assertEquals("Whisper Small Multilingual", small?.name)
        assertEquals("ggml-small.bin", small?.fileName)
        assertEquals("https://huggingface.co/ggerganov/whisper.cpp/resolve/80da2d8bfee42b0e836fc3a9890373e5defc00a6/ggml-small.bin", small?.downloadUrl)
        assertEquals(487601967L, small?.sizeBytes)
        assertEquals("1be3a9b2063867b937e64e2ec7483364a79917e157fa98c5d94b5c1fffea987b", small?.sha256)
        assertEquals("MIT", small?.license)
        assertTrue(small?.tags?.contains("99 Languages") == true)
        assertEquals(15, small?.recommendedChunkSeconds)
        assertEquals(2, small?.recommendedThreadCount)
    }

    @Test
    fun `findById resolves valid model id and returns null for invalid`() {
        assertNotNull(WhisperModelSpec.findById("whisper-base"))
        assertNotNull(WhisperModelSpec.findById("whisper-small"))
        assertNotNull(WhisperModelSpec.findById("addis-scribe-rnnt-q5_k"))
        assertNull(WhisperModelSpec.findById("whisper-invalid-123"))
    }
}
