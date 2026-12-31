package com.example.data.speech.addis

import android.content.Context
import android.os.StatFs
import android.util.Log
import com.example.data.speech.model.ModelDownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Downloads, resumes, and verifies the Addis Scribe GGUF model outside the APK.
 * Stored in context.filesDir/models so it survives updates and is excluded from backups.
 */
class AddisScribeModelManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val spec = AddisScribeModelSpec.CURRENT
    private val modelsDir = File(appContext.filesDir, "models")
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    private val cancelled = AtomicBoolean(false)
    private var downloadJob: Job? = null

    private val _statusMap = MutableStateFlow<Map<String, ModelDownloadStatus>>(emptyMap())
    val statusMap: StateFlow<Map<String, ModelDownloadStatus>> = _statusMap.asStateFlow()

    init {
        if (!modelsDir.exists() && !modelsDir.mkdirs()) {
            throw IOException("Could not create Addis model directory: ${modelsDir.absolutePath}")
        }
        refreshStatuses()
    }

    companion object {
        private const val TAG = "AddisScribeModel"
        private const val BUFFER_BYTES = 256 * 1024
        private const val MAX_ATTEMPTS = 12

        @Volatile
        private var instance: AddisScribeModelManager? = null

        fun getInstance(context: Context): AddisScribeModelManager =
            instance ?: synchronized(this) {
                instance ?: AddisScribeModelManager(context).also { instance = it }
            }

        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered(BUFFER_BYTES).use { input ->
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }

    fun refreshStatuses() {
        val modelFile = File(modelsDir, spec.fileName)
        if (modelFile.isFile && modelFile.length() == spec.sizeBytes &&
            sha256(modelFile).equals(spec.sha256, ignoreCase = true)
        ) {
            _statusMap.value = mapOf(
                spec.id to ModelDownloadStatus.Downloaded(modelFile.length(), modelFile.absolutePath)
            )
        } else {
            _statusMap.value = mapOf(spec.id to ModelDownloadStatus.NotDownloaded)
        }
    }

    fun isModelDownloaded(): Boolean = _statusMap.value[spec.id] is ModelDownloadStatus.Downloaded

    fun getModelFile(): File? = File(modelsDir, spec.fileName).takeIf { isModelDownloaded() }

    suspend fun getVerifiedModelFile(): File? = withContext(Dispatchers.IO) {
        val coroutineContext = currentCoroutineContext()
        val modelFile = File(modelsDir, spec.fileName)
        if (!modelFile.isFile || modelFile.length() != spec.sizeBytes) {
            refreshStatuses()
            return@withContext null
        }
        val hash = sha256(modelFile)
        coroutineContext.ensureActive()
        if (!hash.equals(spec.sha256, ignoreCase = true)) {
            _statusMap.update {
                it + (spec.id to ModelDownloadStatus.Failed(
                    "Stored Addis Scribe model failed its SHA-256 integrity check. Delete and download again.",
                    hasLocalFile = true
                ))
            }
            return@withContext null
        }
        _statusMap.update {
            it + (spec.id to ModelDownloadStatus.Downloaded(modelFile.length(), modelFile.absolutePath))
        }
        modelFile
    }

    fun startDownload() {
        if (downloadJob?.isActive == true) return
        cancelled.set(false)
        downloadJob = scope.launch {
            try {
                performDownload()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Addis Scribe download failed", e)
                _statusMap.update {
                    it + (spec.id to ModelDownloadStatus.Failed(
                        e.localizedMessage ?: "Could not download the Addis Scribe model."
                    ))
                }
            } finally {
                downloadJob = null
            }
        }
    }

    fun cancelDownload() {
        cancelled.set(true)
        downloadJob?.cancel()
        downloadJob = null
    }

    fun deleteModel(): Boolean {
        cancelDownload()
        val part = File(modelsDir, "${spec.fileName}.part")
        val full = File(modelsDir, spec.fileName)
        val deletedPart = !part.exists() || part.delete()
        val deletedFull = !full.exists() || full.delete()
        refreshStatuses()
        return deletedPart && deletedFull
    }

    fun getAvailableStorageBytes(): Long = StatFs(appContext.filesDir.path).availableBytes

    fun getUsedStorageBytes(): Long =
        File(modelsDir, spec.fileName).takeIf { it.isFile }?.length() ?: 0L

    private suspend fun performDownload() {
        val coroutineContext = currentCoroutineContext()
        val partFile = File(modelsDir, "${spec.fileName}.part")
        val destFile = File(modelsDir, spec.fileName)
        if (!destFile.exists()) {
            _statusMap.update { it + (spec.id to ModelDownloadStatus.NotDownloaded) }
        }

        var attempt = 0
        while (attempt < MAX_ATTEMPTS && !cancelled.get()) {
            attempt++
            var start = if (partFile.isFile) partFile.length().coerceAtMost(spec.sizeBytes) else 0L
            if (start == spec.sizeBytes && partFile.isFile) {
                val partHash = sha256(partFile)
                if (partHash.equals(spec.sha256, ignoreCase = true)) {
                    if (partFile.renameTo(destFile)) {
                        refreshStatuses()
                        return
                    }
                }
                start = 0L
                partFile.delete()
            }

            val requestBuilder = Request.Builder().url(spec.downloadUrl).get()
            if (start > 0L) requestBuilder.header("Range", "bytes=$start-")
            try {
                client.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful && response.code != 206) {
                        throw IOException("HTTP ${response.code} while downloading Addis Scribe model")
                    }
                    val append = response.code == 206 && start > 0L
                    if (!append) start = 0L
                    val body = response.body ?: throw IOException("Empty HTTP response body")
                    _statusMap.update {
                        it + (spec.id to ModelDownloadStatus.Downloading(
                            start, spec.sizeBytes,
                            (start * 100 / spec.sizeBytes).toInt().coerceIn(0, 100)
                        ))
                    }
                    body.byteStream().use { source ->
                        FileOutputStream(partFile, append).buffered(BUFFER_BYTES).use { output ->
                            val buffer = ByteArray(BUFFER_BYTES)
                            var downloaded = start
                            while (true) {
                                coroutineContext.ensureActive()
                                if (cancelled.get()) throw CancellationException("Download cancelled")
                                val read = source.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (downloaded > spec.sizeBytes) {
                                    throw IOException("Download exceeded expected model size")
                                }
                                if (downloaded - start >= 2L * 1024L * 1024L) {
                                    output.flush()
                                    _statusMap.update {
                                        it + (spec.id to ModelDownloadStatus.Downloading(
                                            downloaded, spec.sizeBytes,
                                            (downloaded * 100 / spec.sizeBytes).toInt().coerceIn(0, 100)
                                        ))
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Addis download attempt $attempt interrupted at ${partFile.length()} bytes: ${e.message}")
                if (attempt >= MAX_ATTEMPTS) throw e
                kotlinx.coroutines.delay(1500L)
                continue
            }

            coroutineContext.ensureActive()
            if (partFile.length() != spec.sizeBytes) {
                Log.w(TAG, "Addis download incomplete: ${partFile.length()}/${spec.sizeBytes}; resuming")
                continue
            }
            val hash = sha256(partFile)
            coroutineContext.ensureActive()
            if (!hash.equals(spec.sha256, ignoreCase = true)) {
                partFile.delete()
                throw IOException("Addis Scribe model SHA-256 mismatch: $hash")
            }
            require(partFile.renameTo(destFile)) { "Could not finalize downloaded Addis Scribe model" }
            Log.i(TAG, "Addis Scribe model verified: $hash at ${destFile.absolutePath}")
            refreshStatuses()
            return
        }
        throw IOException("Addis Scribe model download did not complete after $MAX_ATTEMPTS attempts")
    }
}
