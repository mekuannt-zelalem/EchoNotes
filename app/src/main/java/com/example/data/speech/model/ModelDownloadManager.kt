package com.example.data.speech.model

import android.content.Context
import android.os.StatFs
import android.system.ErrnoException
import android.system.Os
import android.util.Log
import androidx.work.Constraints
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.local.preferences.UserPreferencesManager
import com.example.data.speech.addis.AddisScribeModelManager
import com.example.data.speech.addis.AddisScribeModelSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

class ModelDownloadManager private constructor(context: Context) {

    private val applicationContext = context.applicationContext
    private val preferences = UserPreferencesManager.getInstance(applicationContext)
    private val workManager = WorkManager.getInstance(applicationContext)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val modelsDir = File(applicationContext.filesDir, "models")
    private val downloadLock = Any()
    private val fileOperations = WhisperModelSpec.ALL_MODELS.associate {
        it.id to ModelFileOperations()
    }
    private val cancellationRequests = ConcurrentHashMap.newKeySet<String>()
    private val activeWorkIds = ConcurrentHashMap<String, String>()

    private val _statusMap = MutableStateFlow<Map<String, ModelDownloadStatus>>(emptyMap())
    val statusMap: StateFlow<Map<String, ModelDownloadStatus>> = _statusMap.asStateFlow()

    init {
        if (!modelsDir.exists() && !modelsDir.mkdirs()) {
            throw IOException("Could not create offline model directory: ${modelsDir.absolutePath}")
        }
        observeWork()
        refreshStatuses()
    }

    fun getModels(): List<WhisperModelSpec> = WhisperModelSpec.ALL_MODELS

    fun getSelectedModelId(): String {
        val saved = preferences.getOfflineWhisperModel()
        if (saved == AddisScribeModelSpec.MODEL_ID) {
            val addisManager = AddisScribeModelManager.getInstance(applicationContext)
            if (addisManager.isModelDownloaded()) {
                return AddisScribeModelSpec.MODEL_ID
            }
        }
        val spec = WhisperModelSpec.findById(saved) ?: return "whisper-base"
        return if (_statusMap.value[spec.id] is ModelDownloadStatus.Downloaded) {
            spec.id
        } else {
            "whisper-base"
        }
    }

    fun setSelectedModelId(modelId: String) {
        if (modelId == AddisScribeModelSpec.MODEL_ID) {
            val addisManager = AddisScribeModelManager.getInstance(applicationContext)
            if (addisManager.isModelDownloaded()) {
                preferences.setOfflineWhisperModel(modelId)
            }
            return
        }
        if (_statusMap.value[modelId] !is ModelDownloadStatus.Downloaded) {
            return
        }
        preferences.setOfflineWhisperModel(modelId)
    }

    fun isWhisperModelReadyForTranscription(): Boolean {
        val selectedId = getSelectedModelId()
        if (selectedId == AddisScribeModelSpec.MODEL_ID) return false
        val spec = WhisperModelSpec.findById(selectedId) ?: return false
        val file = File(modelsDir, spec.fileName)
        return ModelFileIntegrity.isValid(file, spec)
    }

    fun isModelDownloaded(modelId: String): Boolean {
        if (modelId == AddisScribeModelSpec.MODEL_ID) {
            return AddisScribeModelManager.getInstance(applicationContext).isModelDownloaded()
        }
        return _statusMap.value[modelId] is ModelDownloadStatus.Downloaded
    }

    fun getModelFile(modelId: String): File? {
        if (modelId == AddisScribeModelSpec.MODEL_ID) {
            return AddisScribeModelManager.getInstance(applicationContext).getModelFile()
        }
        val status = _statusMap.value[modelId] as? ModelDownloadStatus.Downloaded ?: return null
        return File(status.filePath).takeIf { it.isFile }
    }

    suspend fun getVerifiedModelFile(modelId: String): File? {
        val spec = WhisperModelSpec.findById(modelId) ?: return null
        return withContext(Dispatchers.IO) {
            val coroutineContext = currentCoroutineContext()
            synchronized(downloadLock) {
                coroutineContext.ensureActive()
                val modelFile = File(modelsDir, spec.fileName)
                if (!modelFile.isFile) {
                    if (_statusMap.value[modelId] !is ModelDownloadStatus.Downloading) {
                        _statusMap.update { it + (modelId to ModelDownloadStatus.NotDownloaded) }
                    }
                    return@synchronized null
                }

                try {
                    if (!ModelFileIntegrity.isValid(modelFile, spec) {
                            coroutineContext.ensureActive()
                        }
                    ) {
                        _statusMap.update {
                            it + (
                                modelId to ModelDownloadStatus.Failed(
                                    "Stored model failed its SHA-256 integrity check. Delete it and download again.",
                                    hasLocalFile = true
                                )
                            )
                        }
                        null
                    } else {
                        _statusMap.update {
                            if (it[modelId] is ModelDownloadStatus.Downloading) it
                            else it + (
                                modelId to ModelDownloadStatus.Downloaded(
                                    modelFile.length(),
                                    modelFile.absolutePath
                                )
                            )
                        }
                        modelFile
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    Log.e(TAG, "Could not verify stored model $modelId", e)
                    _statusMap.update {
                        it + (modelId to ModelDownloadStatus.Failed(
                            "Could not verify the stored model: ${e.localizedMessage}",
                            hasLocalFile = true
                        ))
                    }
                    throw e
                }
            }
        }
    }

    fun getAvailableStorageBytes(): Long =
        StatFs(applicationContext.filesDir.path).availableBytes

    fun getUsedStorageBytes(): Long =
        WhisperModelSpec.ALL_MODELS.sumOf { spec ->
            File(modelsDir, spec.fileName).takeIf { it.isFile }?.length() ?: 0L
        }

    fun refreshStatuses() {
        scope.launch {
            WhisperModelSpec.ALL_MODELS.forEach { spec ->
                val current = _statusMap.value[spec.id]
                if (current is ModelDownloadStatus.Downloading) {
                    val modelFile = File(modelsDir, spec.fileName)
                    if (!modelFile.isFile) return@forEach
                }

                val modelFile = File(modelsDir, spec.fileName)
                val fileExistsWhenChecked = modelFile.isFile
                val status = if (fileExistsWhenChecked) {
                    try {
                        if (ModelFileIntegrity.isValid(modelFile, spec)) {
                            ModelDownloadStatus.Downloaded(modelFile.length(), modelFile.absolutePath)
                        } else {
                            ModelDownloadStatus.Failed(
                                "Stored model failed its SHA-256 integrity check. Delete it and download again.",
                                hasLocalFile = true
                            )
                        }
                    } catch (e: IOException) {
                        Log.e(TAG, "Could not verify stored model ${spec.id}", e)
                        ModelDownloadStatus.Failed(
                            "Could not verify the stored model: ${e.localizedMessage}",
                            hasLocalFile = true
                        )
                    }
                } else {
                    current as? ModelDownloadStatus.Failed ?: ModelDownloadStatus.NotDownloaded
                }
                synchronized(downloadLock) {
                    val latest = _statusMap.value[spec.id]
                    if (latest !is ModelDownloadStatus.Downloading) {
                        if (modelFile.isFile == fileExistsWhenChecked) {
                            val currentStatus = if (fileExistsWhenChecked) {
                                status
                            } else {
                                latest as? ModelDownloadStatus.Failed ?: ModelDownloadStatus.NotDownloaded
                            }
                            _statusMap.update { it + (spec.id to currentStatus) }
                        }
                    }
                }
            }
        }
    }

    internal fun updateProgress(modelId: String, downloaded: Long, total: Long) {
        if (modelId in cancellationRequests) return
        val percent = if (total > 0L) {
            ((downloaded.toDouble() / total) * 100).toInt().coerceIn(0, 100)
        } else {
            0
        }
        _statusMap.update {
            it + (modelId to ModelDownloadStatus.Downloading(downloaded, total, percent))
        }
    }

    internal fun updateFailed(modelId: String, error: String) {
        if (modelId in cancellationRequests) return
        val hasLocalFile = WhisperModelSpec.findById(modelId)
            ?.let { File(modelsDir, it.fileName).isFile }
            ?: false
        _statusMap.update {
            it + (modelId to ModelDownloadStatus.Failed(error, hasLocalFile = hasLocalFile))
        }
    }

    internal fun updateCompleted(modelId: String, file: File) {
        if (modelId in cancellationRequests) return
        _statusMap.update {
            it + (modelId to ModelDownloadStatus.Downloaded(file.length(), file.absolutePath))
        }
    }

    fun startDownload(modelId: String) {
        val spec = WhisperModelSpec.findById(modelId)
        if (spec == null) {
            updateFailed(modelId, "Unknown Whisper model.")
            return
        }

        synchronized(downloadLock) {
            if (modelId in cancellationRequests) {
                _statusMap.update {
                    it + (
                        modelId to ModelDownloadStatus.Failed(
                            "The previous download is still stopping. Try again shortly."
                        )
                    )
                }
                return
            }
            if (_statusMap.value[modelId] is ModelDownloadStatus.Downloading ||
                _statusMap.value[modelId] is ModelDownloadStatus.Downloaded ||
                activeWorkIds.containsKey(modelId)
            ) {
                return
            }

            val availableBytes = getAvailableStorageBytes()
            if (availableBytes < spec.sizeBytes + MINIMUM_FREE_SPACE_BYTES) {
                val error = "Insufficient storage. Available: ${availableBytes / MEBIBYTE} MiB, " +
                    "required: ${(spec.sizeBytes + MINIMUM_FREE_SPACE_BYTES) / MEBIBYTE} MiB."
                updateFailed(modelId, error)
                return
            }

            updateProgress(modelId, 0L, spec.sizeBytes)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                .setInputData(workDataOf(ModelDownloadWorker.KEY_MODEL_ID to modelId))
                .setConstraints(constraints)
                .addTag(uniqueWorkName(modelId))
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    RETRY_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS
                )
                .build()

            fileOperations.getValue(modelId).beginDownload()
            try {
                workManager.enqueueUniqueWork(
                    uniqueWorkName(modelId),
                    ExistingWorkPolicy.KEEP,
                    request
                )
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Could not enqueue download for $modelId", e)
                updateFailed(modelId, "Could not start the model download: ${e.localizedMessage}")
            }
        }
    }

    fun cancelDownload(modelId: String) {
        val spec = WhisperModelSpec.findById(modelId) ?: return
        val operation = synchronized(downloadLock) {
            val isActive = _statusMap.value[modelId] is ModelDownloadStatus.Downloading ||
                activeWorkIds.containsKey(modelId)
            if (!isActive) return

            cancellationRequests.add(modelId)
            val deleted = fileOperations.getValue(modelId).cancelAndDelete(
                File(modelsDir, "${spec.fileName}.part"),
                File(modelsDir, spec.fileName),
                deleteFinalFile = true
            )
            if (!deleted) {
                Log.e(TAG, "Could not remove model files while cancelling $modelId.")
            }
            workManager.cancelUniqueWork(uniqueWorkName(modelId))
        }
        awaitCancellation(modelId, operation)
    }

    fun deleteModel(modelId: String): Boolean {
        val spec = WhisperModelSpec.findById(modelId) ?: return false
        val modelFile = File(modelsDir, spec.fileName)
        val partFile = File(modelsDir, "${spec.fileName}.part")
        val (isActive, deleted, cancellationOperation) = synchronized(downloadLock) {
            val active = _statusMap.value[modelId] is ModelDownloadStatus.Downloading ||
                activeWorkIds.containsKey(modelId)
            cancellationRequests.add(modelId)
            val removed = fileOperations.getValue(modelId).cancelAndDelete(
                partFile,
                modelFile,
                deleteFinalFile = true
            )
            _statusMap.update {
                it + (modelId to ModelDownloadStatus.NotDownloaded)
            }
            if (!active) {
                cancellationRequests.remove(modelId)
                activeWorkIds.remove(modelId)
            }
            val operation = if (active) {
                workManager.cancelUniqueWork(uniqueWorkName(modelId))
            } else {
                null
            }
            Triple(active, removed, operation)
        }
        if (isActive && cancellationOperation != null) {
            awaitCancellation(modelId, cancellationOperation)
        }

        if (preferences.getOfflineWhisperModel() == modelId) {
            val remaining = WhisperModelSpec.SUPPORTED_MODELS.firstOrNull { isModelDownloaded(it.id) }
            preferences.setOfflineWhisperModel(remaining?.id ?: "whisper-base")
        }
        refreshStatuses()
        return deleted
    }

    internal fun registerWorker(modelId: String, workId: String): Boolean {
        val activeWorkId = activeWorkIds.putIfAbsent(modelId, workId) ?: workId
        return activeWorkId == workId &&
            modelId !in cancellationRequests &&
            fileOperations[modelId]?.isCancellationRequested() != true
    }

    internal fun isWorkerCancelled(modelId: String, workId: String): Boolean =
        modelId in cancellationRequests ||
            fileOperations[modelId]?.isCancellationRequested() == true ||
            activeWorkIds[modelId]?.let { it != workId } == true

    internal fun openPartFile(
        modelId: String,
        workId: String,
        partFile: File,
        checkActive: () -> Unit
    ): FileOutputStream = fileOperations.getValue(modelId).openPartFile(partFile, checkActive) {
        if (isWorkerCancelled(modelId, workId)) {
            throw CancellationException("Model download was cancelled.")
        }
    }

    internal fun installVerifiedModel(
        modelId: String,
        workId: String,
        partFile: File,
        finalFile: File,
        checkActive: () -> Unit
    ): Boolean = fileOperations.getValue(modelId).install(
        partFile = partFile,
        finalFile = finalFile,
        checkActive = checkActive,
        checkCancelled = {
            if (isWorkerCancelled(modelId, workId)) {
                throw CancellationException("Model download was cancelled.")
            }
        },
        onInstalled = { updateCompleted(modelId, finalFile) }
    )

    internal fun deletePartFile(modelId: String, partFile: File): Boolean =
        fileOperations[modelId]?.deletePartFile(partFile) ?: true

    private fun awaitCancellation(modelId: String, operation: androidx.work.Operation) {
        scope.launch {
            try {
                operation.result.get()
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                Log.e(TAG, "Interrupted while waiting for model cancellation: $modelId", e)
            } catch (e: ExecutionException) {
                Log.e(TAG, "Could not confirm WorkManager cancellation for $modelId", e)
            }
            workManager.getWorkInfosForUniqueWorkFlow(uniqueWorkName(modelId)).first { infos ->
                infos.none {
                    it.state == WorkInfo.State.ENQUEUED ||
                        it.state == WorkInfo.State.RUNNING ||
                        it.state == WorkInfo.State.BLOCKED
                }
            }
            completeCancellation(modelId)
        }
    }

    private fun observeWork() {
        WhisperModelSpec.ALL_MODELS.forEach { spec ->
            scope.launch {
                workManager.getWorkInfosForUniqueWorkFlow(uniqueWorkName(spec.id)).collect { infos ->
                    val info = infos.lastOrNull() ?: return@collect
                    when (info.state) {
                        WorkInfo.State.ENQUEUED,
                        WorkInfo.State.RUNNING,
                        WorkInfo.State.BLOCKED -> {
                            activeWorkIds.putIfAbsent(spec.id, info.id.toString())
                            updateProgress(
                                spec.id,
                                info.progress.getLong(ModelDownloadWorker.KEY_BYTES_DOWNLOADED, 0L),
                                info.progress.getLong(ModelDownloadWorker.KEY_TOTAL_BYTES, spec.sizeBytes)
                            )
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            if (spec.id in cancellationRequests) {
                                return@collect
                            } else {
                                activeWorkIds.remove(spec.id, info.id.toString())
                                refreshStatuses()
                            }
                        }
                        WorkInfo.State.FAILED -> {
                            if (spec.id in cancellationRequests) {
                                return@collect
                            } else {
                                activeWorkIds.remove(spec.id, info.id.toString())
                                updateFailed(
                                    spec.id,
                                    info.outputData.getString(ModelDownloadWorker.KEY_ERROR)
                                        ?: "Model download failed. Retry the download."
                                )
                            }
                        }
                        WorkInfo.State.CANCELLED -> {
                            if (spec.id in cancellationRequests) {
                                return@collect
                            } else {
                                activeWorkIds.remove(spec.id, info.id.toString())
                            }
                            if (_statusMap.value[spec.id] is ModelDownloadStatus.Downloading &&
                                spec.id !in cancellationRequests
                            ) {
                                _statusMap.update {
                                    it + (spec.id to ModelDownloadStatus.NotDownloaded)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun completeCancellation(modelId: String) {
        synchronized(downloadLock) {
            if (!cancellationRequests.remove(modelId)) return
            val spec = WhisperModelSpec.findById(modelId) ?: return
            val deleted = fileOperations.getValue(modelId).cancelAndDelete(
                File(modelsDir, "${spec.fileName}.part"),
                File(modelsDir, spec.fileName),
                deleteFinalFile = true
            )
            if (!deleted) {
                Log.e(TAG, "Could not remove model files after cancelling $modelId.")
            }
            activeWorkIds.remove(modelId)
            _statusMap.update {
                it + (modelId to ModelDownloadStatus.NotDownloaded)
            }
        }
    }

    companion object {
        private const val TAG = "ModelDownloadManager"
        private const val MEBIBYTE = 1024L * 1024L
        private const val MINIMUM_FREE_SPACE_BYTES = 20L * MEBIBYTE
        private const val RETRY_BACKOFF_MILLIS = 30_000L

        @Volatile
        private var INSTANCE: ModelDownloadManager? = null

        fun getInstance(context: Context): ModelDownloadManager {
            val applicationContext = context.applicationContext
            val expectedModelsDir = File(applicationContext.filesDir, "models").absolutePath
            return synchronized(this) {
                val existing = INSTANCE
                if (existing == null || existing.modelsDir.absolutePath != expectedModelsDir) {
                    existing?.scope?.cancel()
                    ModelDownloadManager(applicationContext).also { INSTANCE = it }
                } else {
                    existing
                }
            }
        }

        internal fun uniqueWorkName(modelId: String): String = "model_download_$modelId"
    }
}

internal class ModelFileOperations {
    private val lock = Any()

    @Volatile
    private var cancellationRequested = false

    fun beginDownload() {
        synchronized(lock) {
            cancellationRequested = false
        }
    }

    fun openPartFile(
        partFile: File,
        checkActive: () -> Unit,
        checkCancelled: () -> Unit
    ): FileOutputStream = synchronized(lock) {
        checkMayProceed(checkActive, checkCancelled)
        FileOutputStream(partFile, false)
    }

    fun install(
        partFile: File,
        finalFile: File,
        checkActive: () -> Unit,
        checkCancelled: () -> Unit,
        onInstalled: () -> Unit
    ): Boolean = synchronized(lock) {
        checkMayProceed(checkActive, checkCancelled)
        if (!partFile.isFile) return@synchronized false
        checkMayProceed(checkActive, checkCancelled)
        try {
            Os.rename(partFile.absolutePath, finalFile.absolutePath)
        } catch (e: ErrnoException) {
            throw IOException("Could not atomically install the verified model: ${e.message}", e)
        }
        onInstalled()
        true
    }

    fun cancelAndDelete(partFile: File, finalFile: File, deleteFinalFile: Boolean): Boolean {
        cancellationRequested = true
        return synchronized(lock) {
            val partDeleted = !partFile.exists() || partFile.delete()
            val finalDeleted = !deleteFinalFile || !finalFile.exists() || finalFile.delete()
            partDeleted && finalDeleted
        }
    }

    fun deletePartFile(partFile: File): Boolean {
        synchronized(lock) {
            return !partFile.exists() || partFile.delete()
        }
    }

    fun isCancellationRequested(): Boolean = cancellationRequested

    fun requestCancellation() {
        cancellationRequested = true
    }

    private fun checkMayProceed(checkActive: () -> Unit, checkCancelled: () -> Unit) {
        if (cancellationRequested) throw CancellationException("Model download was cancelled.")
        checkActive()
        checkCancelled()
        if (cancellationRequested) throw CancellationException("Model download was cancelled.")
    }
}
