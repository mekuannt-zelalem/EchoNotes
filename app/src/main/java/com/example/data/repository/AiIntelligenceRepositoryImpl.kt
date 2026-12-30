package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.ai.HybridAiClient
import com.example.data.ai.LocalAiAnalyzer
import com.example.data.local.preferences.UserPreferencesManager
import com.example.data.speech.TranscriptionEngineFactory
import com.example.domain.model.AiAnalysisResult
import com.example.domain.model.SpeechTranscriptionResult
import com.example.domain.repository.AiIntelligenceRepository
import kotlinx.coroutines.CancellationException
import java.io.File

class AiIntelligenceRepositoryImpl(context: Context) : AiIntelligenceRepository {

    private val appContext = context.applicationContext
    private val hybridClient = HybridAiClient(appContext)
    private val preferences = UserPreferencesManager.getInstance(appContext)
    private val transcriptionEngines = TranscriptionEngineFactory(appContext)

    override suspend fun generateAnalysis(
        transcript: String,
        noteTitle: String,
        category: String?
    ): AiAnalysisResult {
        if (!hybridClient.isQwenConfigured()) {
            return LocalAiAnalyzer.analyze(transcript, noteTitle)
        }
        return hybridClient.generateAnalysis(transcript, noteTitle, category)
    }

    override suspend fun answerQuestion(
        transcript: String,
        noteTitle: String,
        question: String,
        chatHistory: List<Pair<Boolean, String>>
    ): String {
        if (transcript.isBlank()) {
            return "There is no transcript text for this note yet."
        }
        if (hybridClient.isQwenConfigured()) {
            try {
                return hybridClient.answerQuestion(transcript, noteTitle, question, chatHistory).trim()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("AiRepository", "Qwen chat failed, using offline note answer", error)
            }
        }
        return LocalAiAnalyzer.answerQuestion(transcript, noteTitle, question, chatHistory)
    }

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
