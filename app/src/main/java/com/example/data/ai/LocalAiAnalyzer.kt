package com.example.data.ai

import com.example.domain.model.ActionItem
import com.example.domain.model.AiAnalysisResult
import java.util.UUID

object LocalAiAnalyzer {

    fun analyze(transcript: String, noteTitle: String): AiAnalysisResult {
        val clean = transcript.trim()
        if (clean.isBlank()) {
            return AiAnalysisResult(
                executiveSummary = "No transcript content available for analysis.",
                keyTakeaways = listOf("Record or import audio to generate local AI insights."),
                actionItems = emptyList()
            )
        }

        val sentences = clean
            .split(Regex("(?<=[.!?])\\s+|\\n+"))
            .map(String::trim)
            .filter { it.isNotBlank() && it.length > 10 }

        val summary = if (sentences.isNotEmpty()) {
            sentences.take(3).joinToString(" ")
        } else {
            clean.take(250)
        }

        val takeaways = if (sentences.size > 2) {
            sentences.drop(2).take(5)
        } else {
            listOf("Discussed topic: $noteTitle", "Main points recorded in transcript.")
        }

        val actionKeywords = listOf("will", "need to", "must", "should", "task", "todo", "action", "assign", "deadline")
        val actionSentences = sentences.filter { s ->
            actionKeywords.any { kw -> s.lowercase().contains(kw) }
        }.take(4)

        val actionItems = if (actionSentences.isNotEmpty()) {
            actionSentences.mapIndexed { idx, sent ->
                ActionItem(
                    id = UUID.randomUUID().toString(),
                    title = sent,
                    isCompleted = false
                )
            }
        } else {
            listOf(
                ActionItem(id = UUID.randomUUID().toString(), title = "Review transcript notes for $noteTitle", isCompleted = false)
            )
        }

        return AiAnalysisResult(
            executiveSummary = summary,
            keyTakeaways = takeaways,
            actionItems = actionItems
        )
    }

    fun answerQuestion(transcript: String, question: String): String {
        val clean = transcript.trim()
        if (clean.isBlank()) return "Transcript is empty."
        val sentences = clean.split(Regex("(?<=[.!?])\\s+|\\n+")).map(String::trim)
        val queryWords = question.lowercase().split(Regex("\\s+")).filter { it.length > 3 }

        val matched = sentences.filter { s ->
            queryWords.any { qw -> s.lowercase().contains(qw) }
        }

        return if (matched.isNotEmpty()) {
            "Based on your note transcript:\n• " + matched.take(3).joinToString("\n• ")
        } else {
            "Based on the note transcript: " + clean.take(300) + "..."
        }
    }
}
