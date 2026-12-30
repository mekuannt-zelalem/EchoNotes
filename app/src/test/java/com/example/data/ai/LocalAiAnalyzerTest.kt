package com.example.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAiAnalyzerTest {

    private val transcript = """
        The deadline for the beta release is Friday. Sarah will prepare the rollout checklist and send it to the team.
        We agreed to prioritize the native sync engine before launch. Latency dropped from 1.2 seconds to 340 milliseconds after moving to streaming.
        The marketing team should review the launch announcement next week.
    """.trimIndent()

    @Test
    fun `answers a specific question with only the relevant sentence`() {
        val answer = LocalAiAnalyzer.answerQuestion(transcript, "What is the deadline for the beta release?")

        assertTrue(answer.contains("Friday", ignoreCase = true))
        assertFalse(answer.contains("native sync engine", ignoreCase = true))
        assertFalse(answer.contains("marketing team", ignoreCase = true))
    }

    @Test
    fun `returns not mentioned when the note does not contain the answer`() {
        val answer = LocalAiAnalyzer.answerQuestion(transcript, "What is the budget for the project?")

        assertEquals("That detail was not mentioned in the note.", answer)
    }

    @Test
    fun `summarizes tasks instead of dumping the transcript`() {
        val answer = LocalAiAnalyzer.answerQuestion(transcript, "What tasks were assigned?")

        assertTrue(answer.contains("prepare the rollout checklist", ignoreCase = true))
        assertFalse(answer.contains("Latency dropped", ignoreCase = true))
    }

    @Test
    fun `executive summary is condensed rather than a copy of the transcript`() {
        val result = LocalAiAnalyzer.analyze(transcript, "Beta launch planning")

        assertTrue(result.executiveSummary.contains("mainly about", ignoreCase = true))
        assertTrue(result.executiveSummary.length < transcript.length)
        assertFalse(result.executiveSummary == transcript)
        assertTrue(result.keyTakeaways.isNotEmpty())
    }
}
