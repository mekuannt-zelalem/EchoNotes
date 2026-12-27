package com.example.data.repository

import android.content.Context
import com.example.data.ai.HybridAiClient
import com.example.data.local.preferences.UserPreferencesManager
import com.example.data.speech.TranscriptionEngineFactory
import com.example.domain.model.AiAnalysisResult
import com.example.domain.model.SpeechTranscriptionResult
import com.example.domain.repository.AiIntelligenceRepository
import java.io.File

class AiIntelligenceRepositoryImpl(context: Context) : AiIntelligenceRepository {

    private val hybridClient = HybridAiClient(context)
    private val preferences = UserPreferencesManager.getInstance(context.applicationContext)
    private val transcriptionEngines = TranscriptionEngineFactory(context.applicationContext)

    override suspend fun generateAnalysis(
        transcript: String,
        noteTitle: String,
        category: String?
    ): AiAnalysisResult = hybridClient.generateAnalysis(transcript, noteTitle, category)

    override suspend fun answerQuestion(
        transcript: String,
        noteTitle: String,
        question: String,
        chatHistory: List<Pair<Boolean, String>>
    ): String = hybridClient.answerQuestion(transcript, noteTitle, question, chatHistory)

    override suspend fun transcribeAudioFallback(audioFilePath: String): String =
        transcribeAudio(audioFilePath, preferences.getTranscriptionLanguage())

    override suspend fun transcribeAudio(audioFilePath: String, language: String): String =
        transcriptionEngines.transcribe(File(audioFilePath), language).transcript

    override suspend fun transcribeAudioChunk(
        audioFilePath: String,
        preferredLanguage: String,
        startMs: Long,
        endMs: Long
    ): SpeechTranscriptionResult = transcriptionEngines.transcribe(
        File(audioFilePath), preferredLanguage, startMs, endMs
    )

    override suspend fun translateText(text: String, targetLanguage: String): String =
        hybridClient.translateText(text, targetLanguage)

    override suspend fun testConnection(testKey: String?): Result<String> =
        hybridClient.testConnection()

    override fun getKeySourceDescription(): String =
        hybridClient.getActiveKeySourceDescription()

    override fun isKeyConfigured(): Boolean = hybridClient.isAddisConfigured()
}
