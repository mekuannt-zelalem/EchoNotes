package com.example.data.ai

import android.content.Context
import android.os.Build
import android.os.StatFs
import com.example.data.local.preferences.UserPreferencesManager
import dev.ffmpegkit.whisper.Whisper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class ModelDownloadManager(private val context: Context) {
    data class DownloadStatus(
        val modelId: String? = null,
        val downloadedBytes: Long = 0,
        val totalBytes: Long = WHISPER_TINY_SIZE,
        val isDownloading: Boolean = false,
        val error: String? = null
    ) {
        val progress: Float
            get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.MINUTES)
        .build()
    private val preferences = UserPreferencesManager.getInstance(context.applicationContext)
    private val modelsDir = File(context.filesDir, "models")
    private val whisperModelFile = File(modelsDir, WHISPER_TINY_FILE)
    private val partialFile = File(modelsDir, "$WHISPER_TINY_FILE.part")
    @Volatile private var activeCall: okhttp3.Call? = null
    @Volatile private var cancelRequested = false

    private val _status = MutableStateFlow(
        DownloadStatus(
            modelId = WHISPER_MODEL_ID,
            downloadedBytes = partialFile.length()
        )
    )
    val status: StateFlow<DownloadStatus> = _status.asStateFlow()

    suspend fun downloadWhisperTiny(): java.io.File? = withContext(Dispatchers.IO) {
        check(isWhisperRuntimeAvailable()) {
            "Whisper Tiny's native Android runtime is unavailable on this device."
        }
        if (!modelsDir.exists() && !modelsDir.mkdirs()) {
            throw IOException("Could not create the private model storage directory.")
        }
        cancelRequested = false
        _status.value = DownloadStatus(
            modelId = WHISPER_MODEL_ID,
            downloadedBytes = partialFile.length(),
            isDownloading = true
        )
        try {
            var offset = partialFile.length()
            if (offset > WHISPER_TINY_SIZE) {
                partialFile.delete()
                offset = 0L
            }
            if (offset >= GGML_MAGIC.size && !hasWhisperModelMagic(partialFile)) {
                partialFile.delete()
                offset = 0L
            }
            val requiredBytes = (WHISPER_TINY_SIZE - offset).coerceAtLeast(0L) + MIN_FREE_SPACE_BYTES
            val usableBytes = StatFs(modelsDir.absolutePath).availableBytes
            check(usableBytes >= requiredBytes) {
                "Not enough storage to download Whisper Tiny (77.7 MB plus installation space required)."
            }
            if (offset < WHISPER_TINY_SIZE) {
                var response = executeDownload(offset)
                if (offset > 0L && response.code == 200) {
                    response.close()
                    partialFile.delete()
                    offset = 0L
                    response = executeDownload(0L)
                }
                response.use { result ->
                    val expectedStatus = if (offset == 0L) 200 else 206
                    if (result.code != expectedStatus) {
                        throw IOException("Whisper download failed (HTTP ${result.code}).")
                    }
                    val body = result.body ?: throw IOException("Whisper download returned an empty response.")
                    val contentType = body.contentType()?.type?.lowercase()
                    if (contentType != null && contentType !in setOf("application", "binary")) {
                        throw IOException("Whisper download returned an unexpected content type: $contentType.")
                    }
                    val subtype = body.contentType()?.subtype?.lowercase()
                    if (contentType == "application" && subtype !in setOf("octet-stream", "x-binary")) {
                        throw IOException("Whisper download returned an unexpected content type: $contentType/$subtype.")
                    }
                    val expectedResponseBytes = WHISPER_TINY_SIZE - offset
                    if (body.contentLength() >= 0L && body.contentLength() != expectedResponseBytes) {
                        throw IOException(
                            "Whisper download returned an unexpected length: ${body.contentLength()} bytes."
                        )
                    }
                    if (offset > 0L) {
                        val contentRange = result.header("Content-Range")
                        if (contentRange != "bytes $offset-${WHISPER_TINY_SIZE - 1}/$WHISPER_TINY_SIZE") {
                            throw IOException("Whisper download returned an invalid resume range.")
                        }
                    }
                    RandomAccessFile(partialFile, "rw").use { output ->
                        output.setLength(offset)
                        output.seek(offset)
                        body.byteStream().use { input ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                coroutineContext.ensureActive()
                                if (cancelRequested) throw IOException("Download cancelled; the partial file can be resumed.")
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                _status.value = DownloadStatus(
                                    modelId = WHISPER_MODEL_ID,
                                    downloadedBytes = output.filePointer,
                                    isDownloading = true
                                )
                            }
                            output.fd.sync()
                        }
                    }
                }
            }
            if (partialFile.length() != WHISPER_TINY_SIZE) {
                throw IOException(
                    "Incomplete Whisper download: received ${partialFile.length()} of $WHISPER_TINY_SIZE bytes."
                )
            }
            val sha256 = sha256(partialFile)
            if (!sha256.equals(WHISPER_TINY_SHA256, ignoreCase = true)) {
                partialFile.delete()
                throw IOException("Whisper model integrity check failed (SHA-256 mismatch).")
            }
            if (!hasWhisperModelMagic(partialFile)) {
                partialFile.delete()
                throw IOException("Whisper download is not a valid GGML model artifact.")
            }

            val loaded = try {
                Whisper.loadModel(context, partialFile.absolutePath)
            } catch (error: LinkageError) {
                throw IOException("Whisper native runtime could not be loaded on this device.", error)
            } catch (error: OutOfMemoryError) {
                throw IOException("Not enough memory to validate Whisper Tiny on this device.", error)
            } catch (error: Exception) {
                throw IOException("Whisper runtime rejected the downloaded model: ${error.message}", error)
            }
            Whisper.releaseModel(loaded)

            val backupFile = File(modelsDir, "$WHISPER_TINY_FILE.previous")
            if (backupFile.exists() && !backupFile.delete()) {
                throw IOException("Could not clear the previous Whisper model backup.")
            }
            val hadInstalledModel = whisperModelFile.exists()
            if (hadInstalledModel && !whisperModelFile.renameTo(backupFile)) {
                throw IOException("Could not safely replace the existing Whisper model.")
            }
            if (!partialFile.renameTo(whisperModelFile)) {
                if (hadInstalledModel) backupFile.renameTo(whisperModelFile)
                throw IOException("Could not atomically install the verified Whisper model.")
            }
            preferences.setTranscriptionModelInstalled(WHISPER_MODEL_ID, false)
            _status.value = DownloadStatus(
                modelId = WHISPER_MODEL_ID,
                downloadedBytes = WHISPER_TINY_SIZE,
                isDownloading = false
            )
            if (!isWhisperModelReady()) {
                if (hadInstalledModel && backupFile.exists()) {
                    whisperModelFile.delete()
                    backupFile.renameTo(whisperModelFile)
                }
                throw IOException(_status.value.error ?: "Whisper Tiny failed its installed-model check.")
            }
            backupFile.delete()
            whisperModelFile
        } catch (error: Exception) {
            val cancelled = cancelRequested || activeCall?.isCanceled() == true
            val message = if (cancelled) {
                "Download cancelled. The partial file is retained so it can resume."
            } else {
                error.message ?: "Whisper model download failed."
            }
            _status.value = DownloadStatus(
                modelId = WHISPER_MODEL_ID,
                downloadedBytes = partialFile.length(),
                isDownloading = false,
                error = message
            )
            if (!cancelled && error !is IOException) throw error
            null
        } finally {
            activeCall = null
            cancelRequested = false
        }
    }

    private fun executeDownload(offset: Long): okhttp3.Response {
        val request = Request.Builder()
            .url(WHISPER_TINY_URL)
            .apply { if (offset > 0L) header("Range", "bytes=$offset-") }
            .build()
        val call = client.newCall(request)
        activeCall = call
        return call.execute()
    }

    fun cancelDownload() {
        cancelRequested = true
        activeCall?.cancel()
    }

    suspend fun deleteWhisperTiny(): Boolean = withContext(Dispatchers.IO) {
        ensureModelPathIsManaged(whisperModelFile)
        val backupFile = File(modelsDir, "$WHISPER_TINY_FILE.previous")
        listOf(whisperModelFile, partialFile, backupFile).forEach { file ->
            ensureModelPathIsManaged(file)
            if (file.exists() && !file.delete()) {
                throw IOException("Could not delete a Whisper model file.")
            }
        }
        preferences.setTranscriptionModelInstalled(WHISPER_MODEL_ID, false)
        _status.value = DownloadStatus(modelId = WHISPER_MODEL_ID)
        true
    }

    suspend fun isWhisperRuntimeAvailable(): Boolean = withContext(Dispatchers.IO) {
        if (!whisperRuntimeSupported()) return@withContext false
        try {
            Whisper.getSystemInfo().isNotBlank()
        } catch (_: LinkageError) {
            false
        } catch (_: Exception) {
            false
        }
    }

    suspend fun isWhisperModelReady(): Boolean = withContext(Dispatchers.IO) {
        fun notReady(message: String): Boolean {
            preferences.setTranscriptionModelInstalled(WHISPER_MODEL_ID, false)
            _status.value = DownloadStatus(
                modelId = WHISPER_MODEL_ID,
                downloadedBytes = if (partialFile.isFile) partialFile.length() else 0L,
                error = message
            )
            return false
        }

        if (!whisperModelFile.isFile) {
            return@withContext notReady("Whisper Tiny is not downloaded. Download the multilingual model here.")
        }
        if (whisperModelFile.extension != "bin" ||
            whisperModelFile.length() != WHISPER_TINY_SIZE ||
            !hasWhisperModelMagic(whisperModelFile)
        ) {
            return@withContext notReady("The installed Whisper file is not a valid GGML Tiny model.")
        }
        if (!sha256(whisperModelFile).equals(WHISPER_TINY_SHA256, ignoreCase = true)) {
            return@withContext notReady("The installed Whisper model failed its SHA-256 integrity check.")
        }
        if (!whisperRuntimeSupported()) {
            return@withContext notReady("Whisper Tiny requires the arm64-v8a native Android runtime.")
        }
        if (!isWhisperRuntimeAvailable()) {
            return@withContext notReady("Whisper Tiny's native Android runtime could not be loaded.")
        }

        var loaded: dev.ffmpegkit.whisper.WhisperModel? = null
        try {
            loaded = Whisper.loadModel(context, whisperModelFile.absolutePath)
            if (!loaded.isValid) {
                return@withContext notReady("The Whisper runtime could not initialize this model.")
            }
            preferences.setTranscriptionModelInstalled(
                WHISPER_MODEL_ID,
                installed = true,
                modelInfo = "file=$WHISPER_TINY_FILE;size=$WHISPER_TINY_SIZE;sha256=$WHISPER_TINY_SHA256;runtime=whisper.cpp"
            )
            _status.value = DownloadStatus(
                modelId = WHISPER_MODEL_ID,
                downloadedBytes = WHISPER_TINY_SIZE
            )
            true
        } catch (error: LinkageError) {
            notReady("Whisper Tiny's native Android runtime could not initialize the model.")
        } catch (error: OutOfMemoryError) {
            notReady("There is not enough memory to initialize Whisper Tiny on this device.")
        } catch (error: Exception) {
            notReady("Whisper Tiny could not initialize: ${error.localizedMessage ?: "unknown model error"}")
        } finally {
            loaded?.let(Whisper::releaseModel)
        }
    }

    fun hasWhisperPartialDownload(): Boolean =
        partialFile.isFile &&
            partialFile.length() > 0L &&
            (partialFile.length() < GGML_MAGIC.size || hasWhisperModelMagic(partialFile))

    fun hasWhisperModelFile(): Boolean = whisperModelFile.isFile

    fun getWhisperTinyFile(): java.io.File = whisperModelFile

    private fun ensureModelPathIsManaged(file: File) {
        require(file.canonicalFile.parentFile == modelsDir.canonicalFile) {
            "Refusing to modify a model file outside the application model directory."
        }
    }

    private fun sha256(file: java.io.File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun hasWhisperModelMagic(file: File): Boolean {
        if (!file.isFile || file.length() < GGML_MAGIC.size) return false
        return file.inputStream().buffered().use { input ->
            val header = ByteArray(GGML_MAGIC.size)
            input.read(header) == header.size && header.contentEquals(GGML_MAGIC)
        }
    }

    companion object {
        const val WHISPER_MODEL_ID = "whisper-tiny"
        const val WHISPER_TINY_FILE = "whisper-tiny-ggml.bin"
        const val WHISPER_TINY_SIZE = 77_691_713L
        const val WHISPER_TINY_SHA256 = "be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21"
        const val WHISPER_TINY_URL =
            "https://huggingface.co/ggerganov/whisper.cpp/resolve/5359861c739e955e79d9a303bcbc70fb988958b1/ggml-tiny.bin"
        private const val MIN_FREE_SPACE_BYTES = 8L * 1024L * 1024L
        private val GGML_MAGIC = byteArrayOf('l'.code.toByte(), 'm'.code.toByte(), 'g'.code.toByte(), 'g'.code.toByte())

        fun whisperRuntimeSupported(): Boolean =
            Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }
    }
}
