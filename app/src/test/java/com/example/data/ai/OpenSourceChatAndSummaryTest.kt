package com.example.data.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenSourceChatAndSummaryTest {

    @Test
    fun `chat answer stays on the question and ignores unrelated transcript sentences`() {
        val transcript = """
            The team meeting started at 9 AM. Sarah leads the design team.
            The beta deadline is Friday. The product budget is $25,000.
            We agreed to ship the Android release first.
        """.trimIndent()

        val answer = LocalAiAnalyzer.answerQuestion(transcript, "What is the beta deadline?")

        assertTrue(answer.contains("Friday", ignoreCase = true))
        assertFalse(answer.contains("$25,000", ignoreCase = true))
        assertFalse(answer.contains("Android release", ignoreCase = true))
    }

    @Test
    fun `missing answer does not substitute unrelated transcript text`() {
        val transcript = "The project meeting ended at noon. The launch is planned for June."

        val answer = LocalAiAnalyzer.answerQuestion(transcript, "Who owns the database budget?")

        assertTrue(answer.contains("not mentioned", ignoreCase = true))
    }

    @Test
    fun `summary is shorter and paraphrased from transcript`() {
        val transcript = """
            The university team met to review enrollment growth, identify shortages, and prepare next semester's support plan.
            Student registration increased in the engineering department, while library staffing remained below target.
            The team decided to hire two assistants and extend library hours before finals week.
        """.trimIndent()

        val result = LocalAiAnalyzer.analyze(transcript, "Enrollment meeting")

        assertTrue(result.executiveSummary.length < transcript.length)
        assertFalse(result.executiveSummary.trim() == transcript.trim())
        assertTrue(result.keyTakeaways.isNotEmpty())
        assertTrue(result.actionItems.isNotEmpty())
    }
}
