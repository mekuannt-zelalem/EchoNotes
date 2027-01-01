package com.example.data.ai

import android.content.Context
import com.example.data.local.preferences.UserPreferencesManager
import com.example.data.speech.TranscriptionModels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class ModelDownloadManager(private val context: Context) {
    private val client = OkHttpClient()

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    sealed class DownloadStatus(
        open val error: String? = null,
        open val isDownloading: Boolean = false,
        open val progress: Float = 0f,
        open val downloadedBytes: Long = 0L,
        open val modelId: String = ""
    ) {
        object Idle : DownloadStatus()
        data class Downloading(
            override val progress: Float,
            override val downloadedBytes: Long,
            override val modelId: String
        ) : DownloadStatus(isDownloading = true, progress = progress, downloadedBytes = downloadedBytes, modelId = modelId)

        data class Success(override val modelId: String) : DownloadStatus(modelId = modelId)
        data class Error(override val error: String, override val modelId: String) : DownloadStatus(error = error, modelId = modelId)
    }

    private val _status = MutableStateFlow<DownloadStatus>(DownloadStatus.Idle)
    val status: StateFlow<DownloadStatus> = _status.asStateFlow()

    suspend fun downloadModel(modelName: String, url: String): File? = withContext(Dispatchers.IO) {
        _isDownloading.value = false
        _status.value = DownloadStatus.Error(
            "Legacy downloader removed. Download Whisper Small or Base from Offline Voice Models.",
            modelName
        )
        return@withContext null
    }

    fun isModelDownloaded(modelName: String): Boolean {
        val small = File(context.filesDir, "models/ggml-small.bin")
        val base = File(context.filesDir, "models/ggml-base.bin")
        return small.isFile || base.isFile
    }

    fun isWhisperModelReady(): Boolean {
        val ggmlModel = listOf(
            File(context.filesDir, "models/ggml-small.bin"),
            File(context.filesDir, "models/ggml-base.bin")
        ).firstOrNull { it.isFile && it.length() > 0L }

        if (ggmlModel == null) {
            _status.value = DownloadStatus.Error(
                "Whisper Small or Base GGML is not downloaded.",
                TranscriptionModels.WHISPER_TINY
            )
            return false
        }
        _status.value = DownloadStatus.Success(TranscriptionModels.WHISPER_TINY)
        return true
    }

    fun getWhisperTinyFile(): File =
        listOf(
            File(context.filesDir, "models/ggml-small.bin"),
            File(context.filesDir, "models/ggml-base.bin")
        ).firstOrNull { it.isFile } ?: File(context.filesDir, "models/ggml-small.bin")

    fun isWhisperRuntimeAvailable(): Boolean = true

    fun hasWhisperPartialDownload(): Boolean =
        listOf("ggml-small.bin.part", "ggml-base.bin.part").any {
            File(context.filesDir, "models/$it").let { file -> file.isFile && file.length() > 0L }
        }

    fun hasWhisperModelFile(): Boolean = isModelDownloaded("Whisper Small") || isModelDownloaded("Whisper Base")

    suspend fun downloadWhisperTiny(): Boolean = false

    fun cancelDownload() {
        _isDownloading.value = false
        _status.value = DownloadStatus.Idle
    }

    fun deleteWhisperTiny() {
        File(context.filesDir, "models/ggml-small.bin").delete()
        File(context.filesDir, "models/ggml-small.bin.part").delete()
        File(context.filesDir, "models/ggml-base.bin").delete()
        File(context.filesDir, "models/ggml-base.bin.part").delete()
        val prefs = UserPreferencesManager.getInstance(context)
        prefs.setTranscriptionModelInstalled(TranscriptionModels.WHISPER_TINY, false)
        _status.value = DownloadStatus.Idle
    }

    companion object {
        fun whisperRuntimeSupported(): Boolean = true
    }
}
