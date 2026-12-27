package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FlashcardDao {
    @Query("SELECT * FROM flashcards WHERE noteId = :noteId")
    fun getFlashcardsForNote(noteId: String): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcards WHERE isBookmarked = 1")
    fun getBookmarkedFlashcards(): Flow<List<FlashcardEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFlashcards(flashcards: List<FlashcardEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFlashcard(flashcard: FlashcardEntity)

    @Query("UPDATE flashcards SET isBookmarked = :isBookmarked WHERE id = :id")
    suspend fun updateBookmark(id: String, isBookmarked: Boolean)

    @Query("DELETE FROM flashcards WHERE id = :id")
    suspend fun deleteFlashcard(id: String)

    @Query("DELETE FROM flashcards WHERE noteId = :noteId")
    suspend fun deleteFlashcardsForNote(noteId: String)
}

@Dao
interface QuizDao {
    @Query("SELECT * FROM quizzes WHERE noteId = :noteId")
    fun getQuizzesForNote(noteId: String): Flow<List<QuizEntity>>

    @Query("SELECT * FROM quiz_questions WHERE quizId = :quizId")
    suspend fun getQuestionsForQuiz(quizId: String): List<QuizQuestionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuiz(quiz: QuizEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuestions(questions: List<QuizQuestionEntity>)

    @Query("UPDATE quizzes SET score = :score, isCompleted = 1 WHERE id = :quizId")
    suspend fun updateQuizScore(quizId: String, score: Int)
}

@Dao
interface StudyBookmarkDao {
    @Query("SELECT * FROM study_bookmarks")
    fun getAllBookmarks(): Flow<List<StudyBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: StudyBookmarkEntity)

    @Query("DELETE FROM study_bookmarks WHERE flashcardId = :flashcardId")
    suspend fun deleteBookmarkByFlashcardId(flashcardId: String)
}
