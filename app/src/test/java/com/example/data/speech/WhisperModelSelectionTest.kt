package com.example.data.speech.model

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.data.local.preferences.UserPreferencesManager
import com.example.ui.settings.OfflineVoiceModelsViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WhisperModelSelectionTest {

    private lateinit var context: Context
    private lateinit var manager: ModelDownloadManager
    private lateinit var preferences: UserPreferencesManager
    private lateinit var viewModel: OfflineVoiceModelsViewModel
    private lateinit var modelsDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        try {
            val config = Configuration.Builder()
                .setMinimumLoggingLevel(Log.DEBUG)
                .setExecutor(Executors.newSingleThreadExecutor())
                .build()
            WorkManager.initialize(context, config)
        } catch (_: IllegalStateException) {
            // Already initialized.
        }
        manager = ModelDownloadManager.getInstance(context)
        preferences = UserPreferencesManager.getInstance(context)
        preferences.setOfflineWhisperModel("whisper-base")
        modelsDir = File(context.filesDir, "models")
        modelsDir.mkdirs()
        modelsDir.listFiles()?.forEach { it.delete() }
        manager.refreshStatuses()
        viewModel = OfflineVoiceModelsViewModel(context as android.app.Application)
    }

    @After
    fun tearDown() {
        preferences.setOfflineWhisperModel("whisper-base")
        modelsDir.listFiles()?.forEach { it.delete() }
    }

    @Test
    fun `supported model metadata is unique and resolves by id`() {
        val models = WhisperModelSpec.SUPPORTED_MODELS
        assertEquals(models.size, models.map { it.id }.toSet().size)
        assertEquals(models.size, models.map { it.fileName }.toSet().size)
        assertEquals(models.size, models.map { it.sha256 }.toSet().size)
        assertEquals("whisper-base", WhisperModelSpec.findById("whisper-base")?.id)
        assertEquals("whisper-small", WhisperModelSpec.findById("whisper-small")?.id)
        assertNull(WhisperModelSpec.findById("whisper-tiny"))
        assertNull(WhisperModelSpec.findById(""))
    }

    @Test
    fun `stored preference falls back to base when the saved model id is invalid`() {
        preferences.setOfflineWhisperModel("removed-model")
        assertEquals("whisper-base", manager.getSelectedModelId())
    }

    @Test
    fun `stored small preference falls back to base until small is downloaded`() {
        preferences.setOfflineWhisperModel("whisper-small")
        assertEquals("whisper-base", manager.getSelectedModelId())

        val dummyModel = File(context.cacheDir, "dummy-small-fallback.bin")
        try {
            dummyModel.writeBytes(ByteArray(16))
            manager.updateCompleted("whisper-small", dummyModel)
            assertEquals("whisper-small", manager.getSelectedModelId())
        } finally {
            dummyModel.delete()
        }
    }

    @Test
    fun `selecting a model that is not downloaded is rejected by manager and view model`() {
        val originalSelection = manager.getSelectedModelId()
        assertEquals("whisper-base", originalSelection)

        manager.setSelectedModelId("whisper-small")
        assertEquals(originalSelection, manager.getSelectedModelId())
        assertEquals(originalSelection, preferences.getOfflineWhisperModel())

        viewModel.setSelectedModel("whisper-small")
        assertEquals(originalSelection, viewModel.uiState.value.selectedModelId)
        assertEquals(originalSelection, manager.getSelectedModelId())
        assertNull(manager.getModelFile("whisper-small"))
    }

    @Test
    fun `selecting a downloaded model updates preference and view model state`() {
        val dummyModel = File(context.cacheDir, "dummy-small-model.bin")
        dummyModel.writeBytes(ByteArray(16))
        try {
            manager.updateCompleted("whisper-small", dummyModel)
            assertNotNull(manager.getModelFile("whisper-small"))

            manager.setSelectedModelId("whisper-small")
            assertEquals("whisper-small", preferences.getOfflineWhisperModel())
            assertEquals("whisper-small", manager.getSelectedModelId())

            viewModel.setSelectedModel("whisper-small")
            assertEquals("whisper-small", viewModel.uiState.value.selectedModelId)
        } finally {
            preferences.setOfflineWhisperModel("whisper-base")
            dummyModel.delete()
        }
    }
}
