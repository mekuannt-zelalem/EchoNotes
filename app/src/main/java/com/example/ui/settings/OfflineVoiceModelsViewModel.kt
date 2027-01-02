package com.example.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.speech.addis.AddisScribeModelManager
import com.example.data.speech.addis.AddisScribeModelSpec
import com.example.data.speech.model.ModelDownloadManager
import com.example.data.speech.model.ModelDownloadStatus
import com.example.data.speech.model.WhisperModelSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OfflineVoiceModelsUiState(
    val models: List<WhisperModelSpec> = WhisperModelSpec.SUPPORTED_MODELS,
    val selectedModelId: String = "whisper-base",
    val statusMap: Map<String, ModelDownloadStatus> = emptyMap(),
    val availableStorageBytes: Long = 0L,
    val usedStorageBytes: Long = 0L,
    val searchQuery: String = "",
    val activeFilter: String = "all",
    val deleteConfirmationModelId: String? = null,
    val errorMessage: String? = null,
    val addisStatus: ModelDownloadStatus = ModelDownloadStatus.NotDownloaded,
    val addisSupported: Boolean = AddisScribeModelSpec.isSupportedDevice,
    val addisUsedStorageBytes: Long = 0L,
    val legacyTinyInstalled: Boolean = false,
    val legacyTinyDownloading: Boolean = false,
    val legacyTinyProgress: Float = 0f,
    val legacyTinyError: String? = null
)

class OfflineVoiceModelsViewModel(application: Application) : AndroidViewModel(application) {

    private val downloadManager = ModelDownloadManager.getInstance(application)
    private val addisManager = AddisScribeModelManager.getInstance(application)
    private val legacyTinyManager = com.example.data.ai.ModelDownloadManager(application)
    private var legacyTinyProgressJob: Job? = null

    private val _uiState = MutableStateFlow(
        OfflineVoiceModelsUiState(
            models = downloadManager.getModels(),
            selectedModelId = downloadManager.getSelectedModelId(),
            availableStorageBytes = downloadManager.getAvailableStorageBytes(),
            usedStorageBytes = downloadManager.getUsedStorageBytes(),
            legacyTinyInstalled = legacyTinyManager.isWhisperModelReady()
        )
    )
    val uiState: StateFlow<OfflineVoiceModelsUiState> = _uiState.asStateFlow()

    init {
        downloadManager.refreshStatuses()
        addisManager.refreshStatuses()
        viewModelScope.launch {
            downloadManager.statusMap.collect { statusMap ->
                _uiState.value = _uiState.value.copy(
                    statusMap = statusMap,
                    selectedModelId = downloadManager.getSelectedModelId(),
                    availableStorageBytes = downloadManager.getAvailableStorageBytes(),
                    usedStorageBytes = downloadManager.getUsedStorageBytes()
                )
            }
        }
        viewModelScope.launch {
            addisManager.statusMap.collect { statusMap ->
                _uiState.value = _uiState.value.copy(
                    addisStatus = statusMap[AddisScribeModelSpec.MODEL_ID]
                        ?: ModelDownloadStatus.NotDownloaded,
                    addisUsedStorageBytes = addisManager.getUsedStorageBytes(),
                    availableStorageBytes = downloadManager.getAvailableStorageBytes()
                )
            }
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun setActiveFilter(filter: String) {
        _uiState.value = _uiState.value.copy(activeFilter = filter)
    }

    fun startDownload(modelId: String) {
        downloadManager.startDownload(modelId)
    }

    fun cancelDownload(modelId: String) {
        downloadManager.cancelDownload(modelId)
    }

    fun requestDeleteModel(modelId: String) {
        _uiState.value = _uiState.value.copy(deleteConfirmationModelId = modelId)
    }

    fun confirmDeleteModel() {
        val modelId = _uiState.value.deleteConfirmationModelId ?: return
        val deleted = downloadManager.deleteModel(modelId)
        _uiState.value = _uiState.value.copy(
            deleteConfirmationModelId = null,
            errorMessage = if (deleted) null else "Could not delete the downloaded model files.",
            availableStorageBytes = downloadManager.getAvailableStorageBytes(),
            usedStorageBytes = downloadManager.getUsedStorageBytes()
        )
    }

    fun dismissDeleteDialog() {
        _uiState.value = _uiState.value.copy(deleteConfirmationModelId = null)
    }

    fun setSelectedModel(modelId: String) {
        downloadManager.setSelectedModelId(modelId)
        _uiState.value = _uiState.value.copy(
            selectedModelId = downloadManager.getSelectedModelId()
        )
    }

    fun refreshStorage() {
        downloadManager.refreshStatuses()
        addisManager.refreshStatuses()
        _uiState.value = _uiState.value.copy(
            availableStorageBytes = downloadManager.getAvailableStorageBytes(),
            usedStorageBytes = downloadManager.getUsedStorageBytes(),
            addisStatus = addisManager.statusMap.value[AddisScribeModelSpec.MODEL_ID]
                ?: ModelDownloadStatus.NotDownloaded,
            addisUsedStorageBytes = addisManager.getUsedStorageBytes()
        )
    }

    fun startAddisDownload() = addisManager.startDownload()
    fun cancelAddisDownload() = addisManager.cancelDownload()
    fun deleteAddisModel() {
        addisManager.deleteModel()
        refreshStorage()
    }

    fun startLegacyTinyDownload() {
        if (_uiState.value.legacyTinyDownloading) return
        legacyTinyProgressJob?.cancel()
        legacyTinyProgressJob = viewModelScope.launch {
            legacyTinyManager.downloadProgress.collect { progress ->
                _uiState.update { it.copy(legacyTinyProgress = progress) }
            }
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    legacyTinyDownloading = true,
                    legacyTinyProgress = 0f,
                    legacyTinyError = null
                )
            }
            val file = legacyTinyManager.downloadModel(
                "OpenAI Whisper Tiny",
                com.example.data.ai.ModelDownloadManager.LEGACY_TINY_URL
            )
            legacyTinyProgressJob?.cancel()
            legacyTinyProgressJob = null
            _uiState.update {
                it.copy(
                    legacyTinyDownloading = false,
                    legacyTinyInstalled = file != null && legacyTinyManager.isWhisperModelReady(),
                    legacyTinyProgress = 1f,
                    legacyTinyError = legacyTinyManager.status.value.error
                )
            }
        }
    }

    fun cancelLegacyTinyDownload() {
        legacyTinyManager.cancelDownload()
        legacyTinyProgressJob?.cancel()
        legacyTinyProgressJob = null
        _uiState.update {
            it.copy(
                legacyTinyDownloading = false,
                legacyTinyProgress = 0f,
                legacyTinyInstalled = legacyTinyManager.isWhisperModelReady()
            )
        }
    }

    fun deleteLegacyTinyModel() {
        legacyTinyManager.deleteWhisperTiny()
        _uiState.update { it.copy(legacyTinyInstalled = false, legacyTinyError = null) }
        refreshStorage()
    }
}
