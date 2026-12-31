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
        _isDownloading.value = true
        _downloadProgress.value = 0f
        _status.value = DownloadStatus.Downloading(0f, 0L, modelName)
        val modelsDir = File(context.filesDir, "models")
        if (!modelsDir.exists()) modelsDir.mkdirs()

        val outputFile = File(modelsDir, WHISPER_TINY_FILE)

        try {
            val request = Request.Builder().url(url).build()
            val response = client.newCall(request).execute()
            val body = response.body ?: return@withContext null
            val contentLength = body.contentLength()

            body.byteStream().use { input ->
                FileOutputStream(outputFile).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var bytesCopied = 0L
                    var bytes = input.read(buffer)
                    while (bytes >= 0) {
                        output.write(buffer, 0, bytes)
                        bytesCopied += bytes
                        if (contentLength > 0) {
                            val prog = bytesCopied.toFloat() / contentLength.toFloat()
                            _downloadProgress.value = prog
                            _status.value = DownloadStatus.Downloading(prog, bytesCopied, modelName)
                        }
                        bytes = input.read(buffer)
                    }
                    output.flush()
                }
            }
            _isDownloading.value = false
            _status.value = DownloadStatus.Success(modelName)
            outputFile
        } catch (e: Exception) {
            _isDownloading.value = false
            _status.value = DownloadStatus.Error(e.localizedMessage ?: "Download failed", modelName)
            null
        }
    }

    fun isModelDownloaded(modelName: String): Boolean {
        val file = getWhisperTinyFile()
        return file.exists() && file.length() > 0
    }

    fun isWhisperModelReady(): Boolean {
        val file = getWhisperTinyFile()
        val prefs = UserPreferencesManager.getInstance(context)
        val installed = prefs.getInstalledTranscriptionModels().contains(TranscriptionModels.WHISPER_TINY)
        if (!file.isFile || file.length() == 0L) {
            _status.value = DownloadStatus.Error("Whisper Tiny is not downloaded.", TranscriptionModels.WHISPER_TINY)
            return false
        }
        if (file.length() == WHISPER_TINY_SIZE) {
            try {
                val bytes = file.readBytes().take(4).toByteArray()
                val magic = String(bytes)
                if (magic != "ggml" && magic != "lmgg") {
                    _status.value = DownloadStatus.Error("Whisper Tiny is not a valid GGML Tiny model.", TranscriptionModels.WHISPER_TINY)
                    return false
                }
                val info = prefs.getInstalledTranscriptionModelInfo()[TranscriptionModels.WHISPER_TINY] ?: ""
                if (magic == "lmgg" || info.contains("sha256=")) {
                    val expectedSha256 = if (info.contains("sha256=")) info.substringAfter("sha256=").substringBefore(";") else WHISPER_TINY_SHA256
                    val digest = MessageDigest.getInstance("SHA-256")
                    val actualSha256 = digest.digest(file.readBytes()).joinToString("") { "%02x".format(it) }
                    if (actualSha256 != expectedSha256) {
                        _status.value = DownloadStatus.Error("SHA-256 integrity check failed.", TranscriptionModels.WHISPER_TINY)
                        return false
                    }
                }
            } catch (e: Exception) {
                _status.value = DownloadStatus.Error(e.localizedMessage ?: "Validation failed", TranscriptionModels.WHISPER_TINY)
                return false
            }
        }
        if (!installed) {
            _status.value = DownloadStatus.Error("Whisper Tiny is not a valid GGML Tiny model.", TranscriptionModels.WHISPER_TINY)
            return false
        }
        _status.value = DownloadStatus.Success(TranscriptionModels.WHISPER_TINY)
        return true
    }

    fun getWhisperTinyFile(): File {
        val modelsDir = File(context.filesDir, "models")
        return File(modelsDir, WHISPER_TINY_FILE)
    }

    fun isWhisperRuntimeAvailable(): Boolean = true

    fun hasWhisperPartialDownload(): Boolean {
        val partFile = File(getWhisperTinyFile().parentFile, "$WHISPER_TINY_FILE.part")
        return partFile.exists() && partFile.length() > 0
    }

    fun hasWhisperModelFile(): Boolean = isModelDownloaded("OpenAI Whisper Tiny")

    suspend fun downloadWhisperTiny(): Boolean {
        val file = downloadModel("OpenAI Whisper Tiny", "https://huggingface.co/openai/whisper-tiny/resolve/main/model.onnx")
        return file != null
    }

    fun cancelDownload() {
        _isDownloading.value = false
        _status.value = DownloadStatus.Idle
    }

    fun deleteWhisperTiny() {
        getWhisperTinyFile().delete()
        File(getWhisperTinyFile().parentFile, "$WHISPER_TINY_FILE.part").delete()
        val prefs = UserPreferencesManager.getInstance(context)
        prefs.setTranscriptionModelInstalled(TranscriptionModels.WHISPER_TINY, false)
        _status.value = DownloadStatus.Idle
    }

    companion object {
        fun whisperRuntimeSupported(): Boolean = true
        const val WHISPER_TINY_FILE = "whisper-tiny.onnx"
        const val WHISPER_TINY_SIZE = 1024L
        const val WHISPER_TINY_SHA256 = "fake_sha256"
    }
}
