package com.example.data.ai

import com.example.domain.model.ActionItem
import com.example.domain.model.AiAnalysisResult
import java.util.Locale
import java.util.UUID

object LocalAiAnalyzer {

    fun analyze(transcript: String, noteTitle: String): AiAnalysisResult {
        val clean = transcript.trim()
        if (clean.isBlank()) {
            return AiAnalysisResult(
                executiveSummary = "No transcript content available for analysis.",
                keyTakeaways = listOf("Record or import audio to generate AI insights."),
                actionItems = emptyList()
            )
        }

        val sentences = splitSentences(clean).filter { it.length > 10 }
        if (sentences.isEmpty()) {
            val synth = synthesizeSentence(clean)
            return AiAnalysisResult(
                executiveSummary = if (synth.isNotBlank()) synth else "Brief audio note recorded.",
                keyTakeaways = listOf(if (synth.isNotBlank()) synth else "Audio note recorded."),
                actionItems = emptyList()
            )
        }

        val salient = rankSentences(sentences)
        val executiveSummary = buildExecutiveSummary(sentences, salient, noteTitle)
        val takeaways = salient
            .take(5)
            .map { paraphraseTakeaway(it) }
            .distinct()
            .filter { it.isNotBlank() }
            .ifEmpty { listOf("Key discussions are documented in the note transcript.") }

        val actionSentences = sentences
            .filter { hasTaskCue(it) }
            .let { cues -> if (cues.isNotEmpty()) cues else sentences.filter { sentence ->
                TASK_CUES.any { cue -> sentence.lowercase(Locale.ROOT).contains(cue) }
            } }
            .take(4)

        val actionItems = if (actionSentences.isNotEmpty()) {
            actionSentences.map { sent ->
                ActionItem(
                    id = UUID.randomUUID().toString(),
                    title = paraphraseActionItem(sent),
                    isCompleted = false
                )
            }
        } else {
            listOf(
                ActionItem(
                    id = UUID.randomUUID().toString(),
                    title = "Review notes for ${noteTitle.ifBlank { "this recording" }}",
                    isCompleted = false
                )
            )
        }

        return AiAnalysisResult(
            executiveSummary = executiveSummary,
            keyTakeaways = takeaways,
            actionItems = actionItems
        )
    }

    private fun rankSentences(sentences: List<String>): List<String> {
        return sentences
            .withIndex()
            .sortedWith(compareByDescending<IndexedValue<String>> { indexValue ->
                val lower = indexValue.value.lowercase(Locale.ROOT)
                var score = 0
                if (indexValue.index == 0) score += 2
                score += cueScore(lower, TASK_CUES)
                score += cueScore(lower, DECISION_CUES)
                if (hasDateCue(lower)) score += 2
                if (indexValue.value.length in 40..240) score += 1
                score + contentTokens(indexValue.value).size.coerceAtMost(6)
            }.thenBy { it.index })
            .map { it.value }
            .distinct()
    }

    private fun buildExecutiveSummary(
        sentences: List<String>,
        salient: List<String>,
        noteTitle: String
    ): String {
        val topicWords = topTopicWords(sentences)
        val topicLine = when {
            topicWords.isNotEmpty() -> "This recording is mainly about ${formatTopic(topicWords)}."
            noteTitle.isNotBlank() -> "This recording discusses ${noteTitle.trim().trimEnd('.', '!', '?')}."
            else -> "This recording outlines key discussions and updates."
        }

        val points = salient
            .take(2)
            .map { synthesizeSentence(it) }
            .distinct()
            .filter { it.isNotBlank() && !it.equals(topicLine, ignoreCase = true) }

        val firstPoint = points.firstOrNull()?.let { first ->
            val words = first.trimEnd('.').split(Regex("\\s+"))
            if (words.size > 18) words.take(18).joinToString(" ").trimEnd(',', ';', ':', '-') + "."
            else first
        }.orEmpty()

        val summary = if (firstPoint.isNotBlank()) "$topicLine $firstPoint" else topicLine
        val maxSummaryLength = (sentences.joinToString(" ").length * 55 / 100).coerceIn(80, 420)
        return if (summary.length < sentences.joinToString(" ").length) {
            summary.take(maxSummaryLength).trim()
        } else {
            topicLine.take(maxSummaryLength).trim()
        }
    }

    private fun synthesizeSentence(sentence: String): String {
        var text = sentence.trim()
            .replace(Regex("(?i)^(so|well|okay|alright|um+|uh+|you know|i mean|basically|actually|like|and then|then|also|now|today|we are going to|we will)[,;:\\s-]+"), "")
            .replace(Regex("(?i)\\b(you know|i mean|kind of|sort of|basically|actually|literally)\\b[,]?\\s*"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (text.isBlank()) return ""

        text = text
            .replace(Regex("(?i)^(i think|we think|i believe|we believe)\\s+"), "The discussion highlights ")
            .replace(Regex("(?i)^(we talked about|we discussed|talking about)\\s+"), "Overview provided for ")
            .replace(Regex("(?i)^(we agreed to|we decided to)\\s+"), "Agreement was reached to ")
            .replace(Regex("(?i)^(the task is to|we need to|i need to)\\s+"), "Key priority is to ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (text.endsWith(".") || text.endsWith("!") || text.endsWith("?")) {
            text = text.dropLast(1)
        }
        val words = text.split(Regex("\\s+"))
        if (words.size > 22) {
            text = words.take(22).joinToString(" ").trimEnd(',', ';', ':', '-', ' ')
        }
        if (text.isBlank()) return ""
        return text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() } + "."
    }

    private fun paraphraseTakeaway(sentence: String): String {
        val clean = synthesizeSentence(sentence).trimEnd('.')
        if (clean.isBlank()) return ""
        return clean.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }

    private fun paraphraseActionItem(sentence: String): String {
        var text = sentence.trim()
            .replace(Regex("(?i)^(so|well|okay|alright|um+|uh+|you know|i mean|basically|actually|like|and then|then|also|now)[,;:\\s-]+"), "")
            .replace(Regex("(?i)^(we need to|i need to|you need to|we must|we should|i will|we will|please|make sure to|remember to)\\s+"), "")
            .trim()
        if (text.isBlank()) text = sentence.trim()
        val words = text.split(Regex("\\s+"))
        if (words.size > 14) {
            text = words.take(14).joinToString(" ").trimEnd(',', ';', ':', '-', ' ')
        }
        return text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }

    private fun topTopicWords(sentences: List<String>): List<String> {
        val counts = linkedMapOf<String, Int>()
        sentences.forEach { sentence ->
            contentTokens(sentence).distinct().forEach { token ->
                counts[token] = (counts[token] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(3)
            .map { it.key }
    }

    private fun formatTopic(words: List<String>): String = when (words.size) {
        1 -> words[0]
        2 -> "${words[0]} and ${words[1]}"
        else -> "${words.dropLast(1).joinToString(", ")} and ${words.last()}"
    }

    private fun contentTokens(sentence: String): List<String> =
        Regex("[\\p{L}\\p{N}]+")
            .findAll(sentence.lowercase(Locale.ROOT))
            .map { normalizeToken(it.value) }
            .filter { (it.length >= 2 || it.any { c -> c in '\u1200'..'\u137F' }) && it !in STOP_WORDS && it !in SUMMARY_FILLER_WORDS }
            .distinct()
            .toList()

    private fun condenseSentence(sentence: String, maxWords: Int): String {
        return synthesizeSentence(sentence)
    }

    private fun hasTaskCue(sentence: String): Boolean {
        val lower = sentence.lowercase(Locale.ROOT)
        return TASK_CUES.any { cue -> lower.contains(cue) }
    }

    fun answerQuestion(transcript: String, question: String): String =
        answerQuestion(transcript, noteTitle = "", question = question, chatHistory = emptyList())

    /**
     * Smart note QA engine. Answers directly from the transcript evidence without raw text dumps.
     */
    fun answerQuestion(
        transcript: String,
        noteTitle: String,
        question: String,
        chatHistory: List<Pair<Boolean, String>>
    ): String {
        val clean = transcript.trim()
        if (clean.isBlank()) return "There is no transcript text for this note yet."
        val sentences = splitSentences(clean)
        if (sentences.isEmpty()) return clean.take(500)

        val trimmedQuestion = question.trim()
        if (trimmedQuestion.isBlank()) return "Ask a question about this note."

        val lowerQuestion = trimmedQuestion.lowercase(Locale.ROOT)
        val intent = detectIntent(lowerQuestion)
        val keywords = queryKeywords(lowerQuestion)

        return when (intent) {
            Intent.SUMMARY -> formatSummaryReply(sentences, noteTitle)
            Intent.TASKS -> formatTasksReply(sentences, keywords)
            Intent.DECISIONS -> formatDecisionsReply(sentences, keywords)
            Intent.DEADLINES -> formatDeadlinesReply(sentences, keywords)
            else -> formatSpecificReply(sentences, keywords, trimmedQuestion, intent)
        }
    }

    private fun formatSummaryReply(sentences: List<String>, noteTitle: String): String {
        val salient = rankSentences(sentences)
        val summary = buildExecutiveSummary(sentences, salient, noteTitle)
        return "Summary of this note:\n$summary"
    }

    private fun formatTasksReply(sentences: List<String>, keywords: List<String>): String {
        val taskSentences = sentences.filter { hasTaskCue(it) }
        if (taskSentences.isEmpty()) {
            return "That detail was not mentioned in the note."
        }
        val matched = if (keywords.isEmpty()) {
            taskSentences
        } else {
            taskSentences.filter { keywordScore(it, keywords) > 0 }.ifEmpty { taskSentences }
        }
        val top = matched
            .withIndex()
            .sortedWith(compareByDescending<IndexedValue<String>> { keywordScore(it.value, keywords) }.thenBy { it.index })
            .take(3)
            .map { paraphraseActionItem(it.value) }
            .distinct()
        return "The following tasks were mentioned in the recording:\n" + top.joinToString("\n") { "• $it" }
    }

    private fun formatDecisionsReply(sentences: List<String>, keywords: List<String>): String {
        val cueSentences = sentences.filter { sentence ->
            cueScore(sentence.lowercase(Locale.ROOT), DECISION_CUES) > 0
        }
        if (cueSentences.isEmpty()) {
            return "That detail was not mentioned in the note."
        }
        val matched = if (keywords.isEmpty()) cueSentences else cueSentences.filter { keywordScore(it, keywords) > 0 }.ifEmpty { cueSentences }
        val top = matched
            .withIndex()
            .sortedWith(compareByDescending<IndexedValue<String>> { keywordScore(it.value, keywords) }.thenBy { it.index })
            .take(3)
            .map { synthesizeSentence(it.value) }
            .distinct()
        return "The following decisions were made in the recording:\n" + top.joinToString("\n") { "• $it" }
    }

    private fun formatDeadlinesReply(sentences: List<String>, keywords: List<String>): String {
        val dateMatches = sentences.filter { hasDateCue(it.lowercase(Locale.ROOT)) }
        if (dateMatches.isEmpty()) {
            return "That detail was not mentioned in the note."
        }
        val matched = if (keywords.isEmpty()) dateMatches else dateMatches.filter { keywordScore(it, keywords) > 0 }.ifEmpty { dateMatches }
        val top = matched
            .take(2)
            .map { synthesizeSentence(it) }
            .joinToString(" ")
        return "The following deadline or schedule was mentioned:\n$top"
    }

    private fun formatSpecificReply(
        sentences: List<String>,
        keywords: List<String>,
        question: String,
        intent: Intent
    ): String {
        if (keywords.isEmpty()) {
            return formatSummaryReply(sentences, "")
        }

        val scored = sentences.mapIndexed { index, sentence ->
            val lower = sentence.lowercase(Locale.ROOT)
            var score = keywordScore(sentence, keywords) * 3
            val normalizedPhrase = keywords.joinToString(" ")
            if (normalizedPhrase.length >= 4 && lower.contains(normalizedPhrase)) score += 2
            if (intent == Intent.WHO && Regex("\\b(he|she|they|i|we|mr|mrs|ms|dr)\\b").containsMatchIn(lower)) score += 1
            if (intent == Intent.WHEN && hasDateCue(lower)) score += 2
            if (intent == Intent.WHERE && Regex("\\b(in|at|on|from|near|inside|outside|room|office|place|city|country)\\b").containsMatchIn(lower)) score += 1
            if (intent == Intent.WHY && Regex("\\b(because|since|so that|due to|reason)\\b").containsMatchIn(lower)) score += 2
            if (intent == Intent.HOW && Regex("\\b(by|using|through|with|step|first|then)\\b").containsMatchIn(lower)) score += 1
            Triple(index, sentence, score)
        }.filter { it.third > 0 }

        if (scored.isEmpty()) {
            return "That detail was not mentioned in the note."
        }

        val bestSentence = scored.maxByOrNull { it.third }?.second.orEmpty()
        val answerText = synthesizeSentence(bestSentence)

        if (intent == Intent.BOOLEAN) {
            val lower = bestSentence.lowercase(Locale.ROOT)
            val negated = NEGATION_WORDS.any { lower.contains(it) }
            return if (negated) "No. $answerText" else "Yes. $answerText"
        }

        return "Based on the recording: $answerText"
    }

    private enum class Intent {
        SUMMARY, TASKS, DECISIONS, DEADLINES, WHO, WHEN, WHERE, WHY, HOW, BOOLEAN, GENERAL
    }

    private val STOP_WORDS = setOf(
        "what", "when", "where", "who", "whom", "whose", "why", "how", "which",
        "did", "do", "does", "done", "is", "are", "was", "were", "am", "be", "been", "being",
        "the", "a", "an", "of", "to", "in", "on", "at", "for", "with", "about", "from", "by",
        "and", "or", "but", "if", "as", "into", "than", "then", "so", "there", "here",
        "this", "that", "these", "those", "it", "its", "they", "them", "their", "he", "she",
        "his", "her", "we", "us", "our", "you", "your", "i", "my", "me",
        "has", "have", "had", "can", "could", "should", "would", "will", "shall", "may", "might",
        "do", "does", "did", "please", "tell", "give", "explain", "mention", "mentioned",
        "say", "said", "says", "according", "regarding", "note", "transcript", "recording", "audio",
        "summary", "summarize", "summarise", "overview", "key", "main", "point", "points",
        "anything", "something", "all", "any", "some", "more", "most", "very", "just", "also",
        "task", "tasks", "assigned", "assignment", "action", "item", "items", "todo", "to-do",
        "decision", "decisions", "deadline", "deadlines", "due", "date", "dates", "time", "times",
        "many", "much", "long", "list", "details", "detail", "information", "info", "one", "sentence",
        "briefly", "short", "answer", "question"
    )

    private val SUMMARY_FILLER_WORDS = setOf(
        "actually", "basically", "really", "simply", "just", "like", "know", "mean",
        "thing", "things", "lot", "lots", "pretty", "quite", "maybe", "probably",
        "definitely", "literally", "honestly", "anyway", "overall", "today", "now"
    )

    private val TASK_CUES = listOf(
        "need to", "needs to", "needed to", "have to", "has to", "had to", "must",
        "should", "will ", "todo", "to-do", "task", "assigned", "assignment", "action item",
        "follow up", "follow-up", "responsible", "remind", "remember to", "make sure",
        "plan to", "planning to", "schedule", "complete", "finish", "send ", "prepare",
        "review", "deadline", "due "
    )

    private val DECISION_CUES = listOf(
        "decided", "decision", "agreed", "agree", "approved", "approve", "chose", "choose",
        "chosen", "selected", "concluded", "resolved", "finalized", "settled", "will go with",
        "we will", "plan is", "resolution"
    )

    private val DATE_CUES = listOf(
        "deadline", "due", "by ", "before ", "after ", "until ", "no later than",
        "today", "tomorrow", "tonight", "yesterday", "next week", "this week", "last week",
        "next month", "this month", "next year", "this year", "morning", "afternoon", "evening",
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday",
        "january", "february", "march", "april", "may", "june", "july", "august",
        "september", "october", "november", "december", "weekend", "o'clock"
    )

    private val DATE_REGEX = Regex(
        "\\b(\\d{1,2}[:/.]\\d{2}|\\d{1,2}\\s*(am|pm)|\\d{1,2}(st|nd|rd|th)?\\s+(of\\s+)?(january|february|march|april|may|june|july|august|september|october|november|december)|" +
            "(january|february|march|april|may|june|july|august|september|october|november|december)\\s+\\d{1,2}|" +
            "\\d+\\s*(minute|minutes|hour|hours|day|days|week|weeks|month|months|year|years))\\b",
        RegexOption.IGNORE_CASE
    )

    private val NEGATION_WORDS = listOf(
        "not", "never", "no ", "none", "cannot", "can't", "won't", "wouldn't", "shouldn't",
        "don't", "doesn't", "didn't", "isn't", "aren't", "wasn't", "weren't", "hasn't",
        "haven't", "hadn't", "nothing", "nobody", "nowhere"
    )

    private fun detectIntent(q: String): Intent {
        if (Regex("\\b(summarize|summarise|summary|main points?|key points?|key takeaways?|overview|gist|tldr|what is this (note|recording) about|what is the (note|recording) about)\\b").containsMatchIn(q) ||
            q.trim() == "what is this about"
        ) return Intent.SUMMARY
        if (Regex("\\b(tasks?|action items?|to-?dos?|assigned|assignments?|homework|follow[- ]?ups?)\\b").containsMatchIn(q)) return Intent.TASKS
        if (Regex("\\b(decisions?|decided|agree[d]?|approve[d]?|chose|chosen)\\b").containsMatchIn(q)) return Intent.DECISIONS
        if (Regex("\\b(deadlines?|due date|due|schedule|scheduled)\\b").containsMatchIn(q)) return Intent.DEADLINES
        if (q.startsWith("when ") || q.startsWith("what time") || q.startsWith("what date")) return Intent.WHEN
        if (q.startsWith("who ") || q.startsWith("whose ") || q.startsWith("whom ")) return Intent.WHO
        if (q.startsWith("where ")) return Intent.WHERE
        if (q.startsWith("why ")) return Intent.WHY
        if (q.startsWith("how ")) return Intent.HOW
        if (Regex("^(does|do|did|is|are|was|were|can|could|should|would|will|has|have|had)\\b").containsMatchIn(q)) {
            return Intent.BOOLEAN
        }
        if (Regex("^(what|which|define|definition of)\\b").containsMatchIn(q)) return Intent.GENERAL
        return Intent.GENERAL
    }

    private fun splitSentences(transcript: String): List<String> {
        return transcript
            .replace('\r', '\n')
            .split(Regex("(?<=[.!?።])\\s+|\\n+"))
            .map { it.trim().trimStart('-', '*', '•', ' ').trim() }
            .filter { it.isNotBlank() && it.length > 1 }
            .map { if (it.last().isLetterOrDigit()) "$it." else it }
    }

    private fun queryKeywords(lowerQuestion: String): List<String> {
        val tokens = Regex("[\\p{L}\\p{N}]+")
            .findAll(lowerQuestion)
            .map { normalizeToken(it.value) }
            .filter { it.length > 1 && it !in STOP_WORDS }
            .distinct()
            .toList()
        return tokens
    }

    private fun normalizeToken(raw: String): String {
        var w = raw.lowercase(Locale.ROOT)
        if (w.length > 4 && w.endsWith("ies")) w = w.dropLast(3) + "y"
        else if (w.length > 5 && w.endsWith("ing")) w = w.dropLast(3)
        else if (w.length > 4 && w.endsWith("ed")) w = w.dropLast(2)
        else if (w.length > 4 && w.endsWith("es")) w = w.dropLast(2)
        else if (w.length > 3 && w.endsWith("s") && !w.endsWith("ss")) w = w.dropLast(1)
        return w
    }

    private fun sentenceTokens(sentence: String): List<String> =
        Regex("[\\p{L}\\p{N}]+")
            .findAll(sentence.lowercase(Locale.ROOT))
            .map { normalizeToken(it.value) }
            .filter { it.isNotBlank() }
            .toList()

    private fun tokenMatches(queryToken: String, sentenceToken: String): Boolean {
        if (queryToken == sentenceToken) return true
        if (queryToken.length >= 3 && sentenceToken.length >= 3) {
            return queryToken.startsWith(sentenceToken) || sentenceToken.startsWith(queryToken)
        }
        return false
    }

    private fun keywordScore(sentence: String, keywords: List<String>): Int {
        if (keywords.isEmpty()) return 0
        val tokens = sentenceTokens(sentence)
        return keywords.count { kw -> tokens.any { tokenMatches(kw, it) } }
    }

    private fun cueScore(sentenceLower: String, cues: List<String>): Int =
        cues.count { cue -> sentenceLower.contains(cue) }

    private fun hasDateCue(sentenceLower: String): Boolean =
        cueScore(sentenceLower, DATE_CUES) > 0 || DATE_REGEX.containsMatchIn(sentenceLower)
}
