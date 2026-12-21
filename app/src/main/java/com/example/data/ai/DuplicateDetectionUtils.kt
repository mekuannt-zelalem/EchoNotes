package com.example.data.ai

import com.example.domain.model.Note
import kotlin.math.abs

object DuplicateDetectionUtils {

    data class DuplicatePair(
        val note1: Note,
        val note2: Note,
        val similarityScore: Float,
        val reason: String
    )

    fun findDuplicates(notes: List<Note>): List<DuplicatePair> {
        val duplicates = mutableListOf<DuplicatePair>()
        val activeNotes = notes.filter { !it.isDeleted }

        for (i in 0 until activeNotes.size) {
            for (j in i + 1 until activeNotes.size) {
                val n1 = activeNotes[i]
                val n2 = activeNotes[j]

                val timeDiff = abs(n1.timestamp - n2.timestamp)
                val isCloseInTime = timeDiff < 3 * 60 * 1000L // 3 minutes

                val transcriptSimilarity = computeTextSimilarity(n1.transcript, n2.transcript)
                val summarySimilarity = computeTextSimilarity(n1.summary, n2.summary)

                val isAudioSizeSimilar = n1.fileSize > 0 && n2.fileSize > 0 && abs(n1.fileSize - n2.fileSize) < 1024 * 50

                if (transcriptSimilarity > 0.8f || summarySimilarity > 0.85f || (isCloseInTime && isAudioSizeSimilar)) {
                    val reason = when {
                        transcriptSimilarity > 0.8f -> "Nearly identical transcripts (${(transcriptSimilarity * 100).toInt()}% match)"
                        summarySimilarity > 0.85f -> "Nearly identical summaries"
                        else -> "Recorded around the same time with identical file size"
                    }
                    duplicates.add(DuplicatePair(n1, n2, maxOf(transcriptSimilarity, summarySimilarity), reason))
                }
            }
        }
        return duplicates
    }

    private fun computeTextSimilarity(s1: String, s2: String): Float {
        if (s1.isBlank() || s2.isBlank()) return 0f
        val words1 = s1.lowercase().split(Regex("\\s+")).toSet()
        val words2 = s2.lowercase().split(Regex("\\s+")).toSet()
        if (words1.isEmpty() || words2.isEmpty()) return 0f
        val intersection = words1.intersect(words2).size
        val union = words1.union(words2).size
        return if (union == 0) 0f else intersection.toFloat() / union.toFloat()
    }
}
