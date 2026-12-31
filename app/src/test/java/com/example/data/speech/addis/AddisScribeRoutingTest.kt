package com.example.data.speech.addis

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.data.local.preferences.UserPreferencesManager
import com.example.data.speech.model.ModelDownloadManager
import com.example.data.speech.model.WhisperModelSpec
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AddisScribeRoutingTest {

    private lateinit var context: Context
    private lateinit var modelManager: ModelDownloadManager
    private lateinit var addisManager: AddisScribeModelManager
    private lateinit var preferences: UserPreferencesManager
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
        modelManager = ModelDownloadManager.getInstance(context)
        addisManager = AddisScribeModelManager.getInstance(context)
        preferences = UserPreferencesManager.getInstance(context)
        preferences.setOfflineWhisperModel("whisper-base")
        modelsDir = File(context.filesDir, "models")
        modelsDir.mkdirs()
        modelsDir.listFiles()?.forEach { it.delete() }
        modelManager.refreshStatuses()
        addisManager.refreshStatuses()
    }

    @After
    fun tearDown() {
        preferences.setOfflineWhisperModel("whisper-base")
        modelsDir.listFiles()?.forEach { it.delete() }
    }

    @Test
    fun `addis scribe spec constants match official Hugging Face release`() {
        val spec = AddisScribeModelSpec.CURRENT
        assertEquals("addis-scribe-rnnt-q5_k", spec.id)
        assertEquals("addis-scribe-rnnt-q5_k.gguf", spec.fileName)
        assertEquals(499_136_448L, spec.sizeBytes)
        assertEquals("31aceccf293eeadf0814bb1355cf3ce270959856900759e9c49f4201aa3a38f3", spec.sha256)
        assertEquals("OpenMDW-1.1", spec.license)
    }

    @Test
    fun `addis scribe model falls back to whisper-base when addis model is not downloaded`() {
        preferences.setOfflineWhisperModel(AddisScribeModelSpec.MODEL_ID)
        assertEquals("whisper-base", modelManager.getSelectedModelId())
    }

    @Test
    fun `selecting addis scribe when not downloaded is rejected`() {
        val original = modelManager.getSelectedModelId()
        assertEquals("whisper-base", original)

        modelManager.setSelectedModelId(AddisScribeModelSpec.MODEL_ID)
        assertEquals(original, modelManager.getSelectedModelId())
        assertEquals(original, preferences.getOfflineWhisperModel())
    }

    @Test
    fun `whisper base and small specifications remain unaffected`() {
        val models = WhisperModelSpec.SUPPORTED_MODELS
        assertEquals(2, models.size)
        assertNotNull(WhisperModelSpec.findById("whisper-base"))
        assertNotNull(WhisperModelSpec.findById("whisper-small"))
        assertNotNull(WhisperModelSpec.findById("addis-scribe-rnnt-q5_k"))
        assertNull(WhisperModelSpec.findById("unknown-model"))
    }
}
