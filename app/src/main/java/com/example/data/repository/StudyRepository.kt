package com.example.data.repository

import com.example.data.local.db.*
import kotlinx.coroutines.flow.Flow

interface StudyRepository {
    fun getFlashcardsForNote(noteId: String): Flow<List<FlashcardEntity>>
    fun getBookmarkedFlashcards(): Flow<List<FlashcardEntity>>
    suspend fun saveFlashcards(flashcards: List<FlashcardEntity>)
    suspend fun updateBookmark(flashcardId: String, isBookmarked: Boolean)
    suspend fun deleteFlashcard(flashcardId: String)

    fun getQuizzesForNote(noteId: String): Flow<List<QuizEntity>>
    suspend fun getQuestionsForQuiz(quizId: String): List<QuizQuestionEntity>
    suspend fun saveQuiz(quiz: QuizEntity, questions: List<QuizQuestionEntity>)
    suspend fun updateQuizScore(quizId: String, score: Int)
}

class StudyRepositoryImpl(
    private val flashcardDao: FlashcardDao,
    private val quizDao: QuizDao,
    private val studyBookmarkDao: StudyBookmarkDao
) : StudyRepository {

    override fun getFlashcardsForNote(noteId: String): Flow<List<FlashcardEntity>> {
        return flashcardDao.getFlashcardsForNote(noteId)
    }

    override fun getBookmarkedFlashcards(): Flow<List<FlashcardEntity>> {
        return flashcardDao.getBookmarkedFlashcards()
    }

    override suspend fun saveFlashcards(flashcards: List<FlashcardEntity>) {
        flashcardDao.insertFlashcards(flashcards)
    }

    override suspend fun updateBookmark(flashcardId: String, isBookmarked: Boolean) {
        flashcardDao.updateBookmark(flashcardId, isBookmarked)
        if (isBookmarked) {
            studyBookmarkDao.insertBookmark(
                StudyBookmarkEntity(
                    id = java.util.UUID.randomUUID().toString(),
                    flashcardId = flashcardId,
                    noteId = ""
                )
            )
        } else {
            studyBookmarkDao.deleteBookmarkByFlashcardId(flashcardId)
        }
    }

    override suspend fun deleteFlashcard(flashcardId: String) {
        flashcardDao.deleteFlashcard(flashcardId)
        studyBookmarkDao.deleteBookmarkByFlashcardId(flashcardId)
    }

    override fun getQuizzesForNote(noteId: String): Flow<List<QuizEntity>> {
        return quizDao.getQuizzesForNote(noteId)
    }

    override suspend fun getQuestionsForQuiz(quizId: String): List<QuizQuestionEntity> {
        return quizDao.getQuestionsForQuiz(quizId)
    }

    override suspend fun saveQuiz(quiz: QuizEntity, questions: List<QuizQuestionEntity>) {
        quizDao.insertQuiz(quiz)
        quizDao.insertQuestions(questions)
    }

    override suspend fun updateQuizScore(quizId: String, score: Int) {
        quizDao.updateQuizScore(quizId, score)
    }
}
