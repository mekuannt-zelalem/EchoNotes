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

        val outputFile = if (modelName.contains("Small", ignoreCase = true)) {
            File(modelsDir, "ggml-small.bin")
        } else {
            File(modelsDir, WHISPER_TINY_FILE)
        }

        try {
            val request = Request.Builder().url(url).build()
            val response = client.newCall(request).execute()
            val body = response.body ?: throw java.io.IOException("Empty response body.")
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
            val expectedSha = if (outputFile.name == WHISPER_TINY_FILE) WHISPER_TINY_SHA256 else null
            if (expectedSha != null) {
                val actualSha = sha256(outputFile)
                if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                    outputFile.delete()
                    throw java.io.IOException("Whisper Tiny SHA-256 integrity check failed.")
                }
            }
            UserPreferencesManager.getInstance(context).setTranscriptionModelInstalled(
                TranscriptionModels.WHISPER_TINY,
                installed = true,
                modelInfo = "file=${outputFile.name};size=${outputFile.length()};sha256=${expectedSha ?: ""};runtime=whisper.cpp"
            )
            _isDownloading.value = false
            _status.value = DownloadStatus.Success(modelName)
            outputFile
        } catch (e: Exception) {
            outputFile.delete()
            _isDownloading.value = false
            _status.value = DownloadStatus.Error(e.localizedMessage ?: "Download failed", modelName)
            null
        }
    }

    fun isModelDownloaded(modelName: String): Boolean {
        val file = if (modelName.contains("Small", ignoreCase = true)) {
            File(context.filesDir, "models/ggml-small.bin")
        } else {
            getWhisperTinyFile()
        }
        return file.isFile && file.length() > 0L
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
                val magic = String(file.readBytes().take(4).toByteArray())
                if (magic != "ggml" && magic != "lmgg") {
                    _status.value = DownloadStatus.Error("Whisper Tiny is not a valid GGML Tiny model.", TranscriptionModels.WHISPER_TINY)
                    return false
                }
                val info = prefs.getInstalledTranscriptionModelInfo()[TranscriptionModels.WHISPER_TINY] ?: ""
                val expectedSha256 = if (info.contains("sha256=")) {
                    info.substringAfter("sha256=").substringBefore(";")
                } else {
                    WHISPER_TINY_SHA256
                }
                if (expectedSha256.isNotBlank()) {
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

    suspend fun downloadWhisperTiny(): Boolean =
        downloadModel("OpenAI Whisper Tiny", LEGACY_TINY_URL) != null

    fun cancelDownload() {
        _isDownloading.value = false
        _status.value = DownloadStatus.Idle
    }

    fun deleteWhisperTiny() {
        getWhisperTinyFile().delete()
        File(getWhisperTinyFile().parentFile, "$WHISPER_TINY_FILE.part").delete()
        File(getWhisperTinyFile().parentFile, "ggml-small.bin.part").delete()
        val prefs = UserPreferencesManager.getInstance(context)
        prefs.setTranscriptionModelInstalled(TranscriptionModels.WHISPER_TINY, false)
        _status.value = DownloadStatus.Idle
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        fun whisperRuntimeSupported(): Boolean = true
        const val WHISPER_TINY_FILE = "whisper-tiny.onnx"
        const val WHISPER_TINY_SIZE = 77_691_713L
        const val WHISPER_TINY_SHA256 = "be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21"
        const val LEGACY_TINY_URL =
            "https://huggingface.co/ggerganov/whisper.cpp/resolve/80da2d8bfee42b0e836fc3a9890373e5defc00a6/ggml-tiny.bin"
    }
}
