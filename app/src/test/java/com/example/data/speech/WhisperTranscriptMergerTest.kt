package com.example.data.speech

import org.junit.Assert.assertEquals
import org.junit.Test

class WhisperTranscriptMergerTest {

    @Test
    fun `merge removes overlapping words between consecutive chunks`() {
        val merged = WhisperTranscriptMerger.merge(
            listOf(
                "And so my fellow Americans",
                "my fellow Americans ask not what your country can do for you"
            )
        )
        assertEquals(
            "And so my fellow Americans ask not what your country can do for you",
            merged
        )
    }

    @Test
    fun `merge matches overlap case and punctuation insensitively`() {
        val merged = WhisperTranscriptMerger.merge(
            listOf(
                "The quick brown fox.",
                "Brown fox jumps over the lazy dog!"
            )
        )
        assertEquals("The quick brown fox. jumps over the lazy dog!", merged)
    }

    @Test
    fun `merge ignores short single-word overlaps that are likely coincidental`() {
        val merged = WhisperTranscriptMerger.merge(
            listOf(
                "we went to the store",
                "to buy milk"
            )
        )
        assertEquals("we went to the store to buy milk", merged)
    }

    @Test
    fun `merge accepts a single-word overlap when the word is long enough`() {
        val merged = WhisperTranscriptMerger.merge(
            listOf(
                "offline audio transcription",
                "transcription works without internet"
            )
        )
        assertEquals("offline audio transcription works without internet", merged)
    }

    @Test
    fun `merge accepts up to twelve overlapping words`() {
        val previous = (1..20).joinToString(" ") { "word$it" }
        val next = (9..20).joinToString(" ") { "word$it" } + " ending"
        val merged = WhisperTranscriptMerger.merge(listOf(previous, next))
        assertEquals("$previous ending", merged)
        assertEquals(21, merged.split(" ").size)
    }

    @Test
    fun `merge ignores blank chunks and trims whitespace`() {
        val merged = WhisperTranscriptMerger.merge(
            listOf("   ", " first chunk ", "", "second chunk\n", "  ")
        )
        assertEquals("first chunk second chunk", merged)
    }

    @Test
    fun `merge returns blank when all chunks are blank`() {
        assertEquals("", WhisperTranscriptMerger.merge(listOf("", "   ", "\n")))
        assertEquals("", WhisperTranscriptMerger.merge(emptyList()))
    }

    @Test
    fun `merge removes spaces before punctuation including Ethiopic punctuation`() {
        val merged = WhisperTranscriptMerger.merge(
            listOf(
                "ሰላም ዓለም ነህ",
                "ዓለም ነህ ። እንደምን ነህ ።"
            )
        )
        assertEquals("ሰላም ዓለም ነህ። እንደምን ነህ።", merged)
    }
}
