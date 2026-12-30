package com.example.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "flashcards")
data class FlashcardEntity(
    @PrimaryKey val id: String,
    val noteId: String,
    val question: String,
    val answer: String,
    val subject: String = "General",
    val difficulty: String = "Medium",
    val isBookmarked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "quizzes")
data class QuizEntity(
    @PrimaryKey val id: String,
    val noteId: String,
    val title: String,
    val score: Int = 0,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "quiz_questions")
data class QuizQuestionEntity(
    @PrimaryKey val id: String,
    val quizId: String,
    val question: String,
    val optionsJson: String, // JSON array of 4 options
    val correctAnswerIndex: Int,
    val explanation: String,
    val userAnswerIndex: Int = -1
)

@Entity(tableName = "study_bookmarks")
data class StudyBookmarkEntity(
    @PrimaryKey val id: String,
    val flashcardId: String,
    val noteId: String,
    val createdAt: Long = System.currentTimeMillis()
)
