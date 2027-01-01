package com.example.data.speech.model

import android.app.Application
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.ui.settings.OfflineVoiceModelsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OfflineVoiceModelsViewModelTest {

    private lateinit var app: Application
    private lateinit var viewModel: OfflineVoiceModelsViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        try {
            val config = Configuration.Builder()
                .setMinimumLoggingLevel(Log.DEBUG)
                .setExecutor(Executors.newSingleThreadExecutor())
                .build()
            WorkManager.initialize(app, config)
        } catch (_: IllegalStateException) {
            // Already initialized
        }
        viewModel = OfflineVoiceModelsViewModel(app)
    }

    @Test
    fun `initial state loads supported models and storage info`() {
        val state = viewModel.uiState.value
        assertEquals(3, state.models.size)
        assertNotNull(state.selectedModelId)
    }

    @Test
    fun `search query filters model query state`() {
        viewModel.setSearchQuery("Base")
        assertEquals("Base", viewModel.uiState.value.searchQuery)
    }

    @Test
    fun `active filter changes UI state filter`() {
        viewModel.setActiveFilter("downloaded")
        assertEquals("downloaded", viewModel.uiState.value.activeFilter)
    }

    @Test
    fun `request delete model sets model id for confirmation dialog`() {
        viewModel.requestDeleteModel("whisper-base")
        assertEquals("whisper-base", viewModel.uiState.value.deleteConfirmationModelId)

        viewModel.dismissDeleteDialog()
        assertNull(viewModel.uiState.value.deleteConfirmationModelId)
    }
}
