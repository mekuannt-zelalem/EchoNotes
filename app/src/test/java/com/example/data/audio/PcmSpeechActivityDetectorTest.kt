package com.example.data.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmSpeechActivityDetectorTest {
    @Test
    fun rejectsDigitalSilence() {
        assertFalse(PcmSpeechActivityDetector.containsSpeechLikeActivity(ByteArray(64_000)))
    }

    @Test
    fun acceptsSustainedSpeechLevelAudio() {
        val pcm = ByteArray(64_000)
        for (sampleIndex in 0 until pcm.size / 2) {
            val sample = if (sampleIndex % 2 == 0) 2_000 else -2_000
            pcm[sampleIndex * 2] = sample.toByte()
            pcm[sampleIndex * 2 + 1] = (sample shr 8).toByte()
        }

        assertTrue(PcmSpeechActivityDetector.containsSpeechLikeActivity(pcm))
    }
}
