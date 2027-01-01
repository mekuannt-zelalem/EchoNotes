package com.example.data.speech.model

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.StatFs
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ModelDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    override suspend fun doWork(): Result {
        val modelId = inputData.getString(KEY_MODEL_ID) ?: return failure("Missing model ID.")
        val spec = WhisperModelSpec.findById(modelId) ?: return failure("Unknown model ID: $modelId")
        val manager = ModelDownloadManager.getInstance(applicationContext)
        val workId = id.toString()
        val modelsDir = File(applicationContext.filesDir, "models")
        val partFile = File(modelsDir, "${spec.fileName}.part")
        val finalFile = File(modelsDir, spec.fileName)

        try {
            val workerJob = currentCoroutineContext()[Job]
            val checkActive = {
                workerJob?.ensureActive()
                if (isStopped) {
                    throw CancellationException("Model download was stopped.")
                }
            }
            val checkNotCancelled = {
                checkActive()
                if (manager.isWorkerCancelled(modelId, workId)) {
                    throw CancellationException("Model download was cancelled.")
                }
            }
            if (!manager.registerWorker(modelId, workId)) {
                throw CancellationException("Model download was cancelled.")
            }
            checkNotCancelled()
            setForeground(createForegroundInfo(spec, 0))
            if (finalFile.exists() && ModelFileIntegrity.isValid(finalFile, spec, checkNotCancelled)) {
                checkNotCancelled()
                deletePartialFile(manager, modelId, partFile)
                manager.updateCompleted(modelId, finalFile)
                return Result.success(
                    workDataOf(
                        KEY_FILE_PATH to finalFile.absolutePath,
                        KEY_TOTAL_BYTES to finalFile.length()
                    )
                )
            }

            val availableBytes = StatFs(applicationContext.filesDir.path).availableBytes
            if (availableBytes < spec.sizeBytes + MINIMUM_FREE_SPACE_BYTES) {
                return failure(
                    "Insufficient storage. Available: ${availableBytes / MEBIBYTE} MiB, " +
                        "required: ${(spec.sizeBytes + MINIMUM_FREE_SPACE_BYTES) / MEBIBYTE} MiB."
                )
            }

            val request = Request.Builder()
                .url(spec.downloadUrl)
                .header("User-Agent", "EchoNotes-Android/${applicationContext.packageName}")
                .build()
            val call = httpClient.newCall(request)
            val cancellationHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause is CancellationException) {
                    call.cancel()
                }
            }

            try {
                call.awaitResponse().use { response ->
                    checkNotCancelled()
                    if (!response.isSuccessful) {
                        val error = "Hugging Face returned HTTP ${response.code}: ${response.message}"
                        if (isRetryableHttpStatus(response.code) && runAttemptCount < MAX_RETRY_ATTEMPTS) {
                            Log.w(TAG, "$error; retrying model download.")
                            return Result.retry()
                        }
                        return failure(error)
                    }
                    if (!response.request.url.isHttps) {
                        return failure("The model download was redirected to a non-HTTPS URL.")
                    }

                    val body = response.body ?: return failure("Hugging Face returned an empty response body.")
                    val contentLength = body.contentLength()
                    if (contentLength >= 0L && contentLength != spec.sizeBytes) {
                        return failure(
                            "Unexpected model size from Hugging Face: $contentLength bytes; " +
                                "expected ${spec.sizeBytes} bytes."
                        )
                    }

                    manager.updateProgress(modelId, 0L, spec.sizeBytes)
                    setProgress(
                        workDataOf(
                            KEY_BYTES_DOWNLOADED to 0L,
                            KEY_TOTAL_BYTES to spec.sizeBytes,
                            KEY_PROGRESS_PERCENT to 0
                        )
                    )

                    var downloadedBytes = 0L
                    var lastProgressUpdateMs = System.currentTimeMillis()
                    var lastNotificationUpdateMs = lastProgressUpdateMs
                    body.byteStream().use { input ->
                        manager.openPartFile(modelId, workId, partFile, checkNotCancelled).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                checkNotCancelled()
                                val read = input.read(buffer)
                                if (read == -1) break
                                downloadedBytes += read
                                if (downloadedBytes > spec.sizeBytes) {
                                    return failure("The downloaded model exceeds its expected size.")
                                }

                                output.write(buffer, 0, read)
                                val now = System.currentTimeMillis()
                                if (now - lastProgressUpdateMs >= PROGRESS_UPDATE_INTERVAL_MS ||
                                    downloadedBytes == spec.sizeBytes
                                ) {
                                    lastProgressUpdateMs = now
                                    val percent = ((downloadedBytes.toDouble() / spec.sizeBytes) * 100)
                                        .toInt()
                                        .coerceIn(0, 100)
                                    manager.updateProgress(modelId, downloadedBytes, spec.sizeBytes)
                                    setProgress(
                                        workDataOf(
                                            KEY_BYTES_DOWNLOADED to downloadedBytes,
                                            KEY_TOTAL_BYTES to spec.sizeBytes,
                                            KEY_PROGRESS_PERCENT to percent
                                        )
                                    )
                                    if (now - lastNotificationUpdateMs >= NOTIFICATION_UPDATE_INTERVAL_MS) {
                                        lastNotificationUpdateMs = now
                                        setForeground(createForegroundInfo(spec, percent))
                                    }
                                }
                            }
                            output.fd.sync()
                        }
                    }

                    checkNotCancelled()
                    if (downloadedBytes != spec.sizeBytes || partFile.length() != spec.sizeBytes) {
                        return failure(
                            "Incomplete model download: received $downloadedBytes bytes; " +
                                "expected ${spec.sizeBytes} bytes."
                        )
                    }

                    val actualSha256 = ModelFileIntegrity.sha256(partFile, checkNotCancelled)
                    if (!actualSha256.equals(spec.sha256, ignoreCase = true)) {
                        Log.e(TAG, "SHA-256 mismatch for $modelId: $actualSha256")
                        return failure("Model integrity check failed (SHA-256 mismatch).")
                    }

                    checkNotCancelled()
                    val installed = manager.installVerifiedModel(
                        modelId,
                        workId,
                        partFile,
                        finalFile,
                        checkNotCancelled
                    )
                    if (!installed) {
                        checkNotCancelled()
                        return failure("The verified temporary model file is no longer available.")
                    }

                    Log.i(TAG, "Installed and verified $modelId at ${finalFile.absolutePath}")
                    return Result.success(
                        workDataOf(
                            KEY_FILE_PATH to finalFile.absolutePath,
                            KEY_TOTAL_BYTES to finalFile.length()
                        )
                    )
                }
            } finally {
                cancellationHandle?.dispose()
            }
        } catch (e: CancellationException) {
            deletePartialFile(manager, modelId, partFile)
            throw e
        } catch (e: IOException) {
            if (isStopped || manager.isWorkerCancelled(modelId, workId)) {
                deletePartialFile(manager, modelId, partFile)
                return Result.failure()
            }
            val availableBytes = StatFs(applicationContext.filesDir.path).availableBytes
            if (availableBytes < MINIMUM_FREE_SPACE_BYTES) {
                return failure("The device ran out of storage during the model download.")
            }
            val error = "Network error during model download: ${e.localizedMessage ?: "connection interrupted"}"
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Log.w(TAG, "$error; retrying model download.", e)
                return Result.retry()
            }
            Log.e(TAG, "$error; retry limit reached.", e)
            return failure("$error Retry limit reached.")
        } catch (e: Exception) {
            if (isStopped || manager.isWorkerCancelled(modelId, workId)) {
                deletePartialFile(manager, modelId, partFile)
                return Result.failure()
            }
            Log.e(TAG, "Model download failed for $modelId", e)
            return failure("Model download failed: ${e.localizedMessage ?: e.javaClass.simpleName}")
        } finally {
            if (isStopped || manager.isWorkerCancelled(modelId, workId)) {
                deletePartialFile(manager, modelId, partFile)
            }
        }
    }

    private fun failure(error: String): Result {
        val modelId = inputData.getString(KEY_MODEL_ID)
        if (modelId != null) {
            val manager = ModelDownloadManager.getInstance(applicationContext)
            if (manager.isWorkerCancelled(modelId, id.toString())) {
                throw CancellationException("Model download was cancelled.")
            }
            manager.updateFailed(modelId, error)
            val spec = WhisperModelSpec.findById(modelId)
            if (spec != null) {
                deletePartialFile(
                    manager,
                    modelId,
                    File(File(applicationContext.filesDir, "models"), "${spec.fileName}.part")
                )
            }
        }
        Log.e(TAG, error)
        return Result.failure(workDataOf(KEY_ERROR to error))
    }

    private fun deletePartialFile(
        manager: ModelDownloadManager,
        modelId: String,
        partFile: File
    ) {
        if (!manager.deletePartFile(modelId, partFile)) {
            Log.w(TAG, "Could not remove incomplete model file ${partFile.absolutePath}")
        }
    }

    private fun createForegroundInfo(
        spec: WhisperModelSpec,
        progressPercent: Int
    ): ForegroundInfo {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    DOWNLOAD_CHANNEL_ID,
                    "Offline model downloads",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading ${spec.name}")
            .setContentText("$progressPercent% - ${spec.sizeMb} MB")
            .setProgress(100, progressPercent, false)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()
        val notificationId = if (spec.id == "whisper-small") SMALL_NOTIFICATION_ID else BASE_NOTIFICATION_ID
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (continuation.isActive) {
                    continuation.resume(response) { _, value, _ -> value.close() }
                } else {
                    response.close()
                }
            }
        })
    }

    private fun isRetryableHttpStatus(code: Int): Boolean =
        code == 408 || code == 429 || code in 500..599

    companion object {
        private const val TAG = "ModelDownloadWorker"
        private const val DOWNLOAD_CHANNEL_ID = "offline_model_downloads"
        private const val BASE_NOTIFICATION_ID = 8041
        private const val SMALL_NOTIFICATION_ID = 8042
        private const val MEBIBYTE = 1024L * 1024L
        private const val MINIMUM_FREE_SPACE_BYTES = 20L * MEBIBYTE
        private const val PROGRESS_UPDATE_INTERVAL_MS = 500L
        private const val NOTIFICATION_UPDATE_INTERVAL_MS = 1_000L
        private const val MAX_RETRY_ATTEMPTS = 5

        const val KEY_MODEL_ID = "model_id"
        const val KEY_BYTES_DOWNLOADED = "bytes_downloaded"
        const val KEY_TOTAL_BYTES = "total_bytes"
        const val KEY_PROGRESS_PERCENT = "progress_percent"
        const val KEY_FILE_PATH = "file_path"
        const val KEY_ERROR = "error"
    }
}
