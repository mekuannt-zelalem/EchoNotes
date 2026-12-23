package com.example.data.speech

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptTextMergerTest {
    @Test
    fun removesWordsRepeatedAcrossOverlappingSegments() {
        val result = TranscriptTextMerger.merge(
            existing = "We should start the meeting",
            incoming = "start the meeting now",
            audioOverlapsPrevious = true
        )

        assertEquals("We should start the meeting now", result.text)
        assertEquals("now", result.appendedText)
    }

    @Test
    fun dropsACompleteReplayOfAnOverlappingSegment() {
        val result = TranscriptTextMerger.merge(
            existing = "Please send the file",
            incoming = "Please send the file",
            audioOverlapsPrevious = true
        )

        assertEquals("Please send the file", result.text)
        assertEquals("", result.appendedText)
    }

    @Test
    fun preservesLegitimateRepeatedWordsWhenSegmentsDoNotOverlap() {
        val result = TranscriptTextMerger.merge(
            existing = "No, no",
            incoming = "No, no",
            audioOverlapsPrevious = false
        )

        assertEquals("No, no No, no", result.text)
    }

    @Test
    fun nativeRecognizerCanPreserveSingleWordRepetitions() {
        val result = TranscriptTextMerger.merge(
            existing = "Yes",
            incoming = "Yes",
            audioOverlapsPrevious = true,
            minOverlapWords = 2
        )

        assertEquals("Yes Yes", result.text)
    }
}

