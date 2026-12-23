package com.example.data.speech

import java.util.Locale

/** Merges adjacent finalized speech segments without repeating words from overlapping audio. */
internal object TranscriptTextMerger {
    data class Result(val text: String, val appendedText: String)

    fun merge(
        existing: String,
        incoming: String,
        audioOverlapsPrevious: Boolean,
        minOverlapWords: Int = 1
    ): Result {
        val current = existing.trim()
        val next = incoming.trim()
        if (next.isBlank()) return Result(current, "")
        if (current.isBlank()) return Result(next, next)
        if (!audioOverlapsPrevious) return Result("$current $next", next)

        val currentWords = current.split(Regex("\\s+"))
        val nextWords = next.split(Regex("\\s+"))
        val maxOverlap = minOf(currentWords.size, nextWords.size)
        val overlap = (maxOverlap downTo minOverlapWords.coerceAtLeast(1)).firstOrNull { count ->
            currentWords.takeLast(count).indices.all { index ->
                normalize(currentWords[currentWords.size - count + index]) == normalize(nextWords[index])
            }
        } ?: 0
        val remainder = nextWords.drop(overlap).joinToString(" ").trim()
        if (remainder.isBlank()) return Result(current, "")
        return Result("$current $remainder", remainder)
    }

    private fun normalize(word: String): String = word
        .lowercase(Locale.ROOT)
        .filter(Char::isLetterOrDigit)
}


