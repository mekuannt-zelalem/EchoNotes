package com.example.data.speech.model

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ModelDownloadManagerTest {

    private lateinit var context: Context
    private lateinit var manager: ModelDownloadManager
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
            // Already initialized
        }

        manager = ModelDownloadManager.getInstance(context)
        modelsDir = File(context.filesDir, "models")
        if (!modelsDir.exists()) {
            modelsDir.mkdirs()
        }
        modelsDir.listFiles()?.forEach { it.delete() }
        manager.refreshStatuses()
    }

    @Test
    fun `isModelDownloaded returns false when file does not exist`() {
        assertFalse(manager.isModelDownloaded("whisper-base"))
        assertFalse(manager.isModelDownloaded("whisper-small"))
        assertNull(manager.getModelFile("whisper-base"))
    }

    @Test
    fun `calculateSha256 produces valid SHA-256 hash for file content`() {
        val testFile = File(context.cacheDir, "sha256_test.txt")
        testFile.writeText("hello world\n")
        val hash = ModelFileIntegrity.sha256(testFile)
        assertEquals(64, hash.length)
        testFile.delete()
    }

    @Test
    fun `deleteModel removes file part and final file and refreshes status`() {
        val spec = WhisperModelSpec.findById("whisper-base")!!
        val finalFile = File(modelsDir, spec.fileName)
        val partFile = File(modelsDir, "${spec.fileName}.part")

        finalFile.writeText("dummy final")
        partFile.writeText("dummy part")

        assertTrue(finalFile.exists())
        assertTrue(partFile.exists())

        val deleted = manager.deleteModel("whisper-base")
        assertTrue(deleted)
        assertFalse(finalFile.exists())
        assertFalse(partFile.exists())
    }

    @Test
    fun `failed model with a corrupt local file can be deleted`() {
        val spec = WhisperModelSpec.findById("whisper-base")!!
        val finalFile = File(modelsDir, spec.fileName)
        val partFile = File(modelsDir, "${spec.fileName}.part")
        finalFile.writeText("corrupt model")
        partFile.writeText("incomplete model")

        manager.updateFailed("whisper-base", "Stored model failed its SHA-256 integrity check.")
        val failed = manager.statusMap.value["whisper-base"] as ModelDownloadStatus.Failed
        assertTrue(failed.hasLocalFile)

        assertTrue(manager.deleteModel("whisper-base"))
        assertFalse(finalFile.exists())
        assertFalse(partFile.exists())
        assertEquals(ModelDownloadStatus.NotDownloaded, manager.statusMap.value["whisper-base"])
    }

    @Test
    fun `status map updates when progress, failed, and completed are called`() {
        manager.updateProgress("whisper-base", 5000L, 10000L)
        val downloading = manager.statusMap.value["whisper-base"]
        assertTrue(downloading is ModelDownloadStatus.Downloading)
        assertEquals(50, (downloading as ModelDownloadStatus.Downloading).progressPercent)

        manager.updateFailed("whisper-base", "Network error")
        val failed = manager.statusMap.value["whisper-base"]
        assertTrue(failed is ModelDownloadStatus.Failed)
        assertEquals("Network error", (failed as ModelDownloadStatus.Failed).errorMessage)

        val dummyFile = File(context.cacheDir, "dummy_model.bin")
        dummyFile.writeText("dummy binary content")
        manager.updateCompleted("whisper-base", dummyFile)
        val completed = manager.statusMap.value["whisper-base"]
        assertTrue(completed is ModelDownloadStatus.Downloaded)
        assertEquals(dummyFile.length(), (completed as ModelDownloadStatus.Downloaded).sizeBytes)
        dummyFile.delete()
    }

    @Test
    fun `available storage returns non-negative value`() {
        val available = manager.getAvailableStorageBytes()
        assertTrue(available >= 0L)
    }
}
