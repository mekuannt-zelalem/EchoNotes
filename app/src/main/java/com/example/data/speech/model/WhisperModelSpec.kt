package com.example.data.speech.model

import java.io.File
import java.security.MessageDigest

data class WhisperModelSpec(
    val id: String,
    val name: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String,
    val description: String,
    val tags: List<String>,
    val repoUrl: String = "huggingface.co/ggerganov/whisper.cpp",
    val license: String = "MIT"
) {
    val sizeMb: Int get() = (sizeBytes / (1024 * 1024)).toInt()
    val recommendedChunkSeconds: Int get() = if (id == "whisper-small") 15 else 30
    val recommendedThreadCount: Int get() = 2

    companion object {
        val SUPPORTED_MODELS = listOf(
            WhisperModelSpec(
                id = "whisper-base",
                name = "Whisper Base Multilingual",
                fileName = "ggml-base.bin",
                downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/80da2d8bfee42b0e836fc3a9890373e5defc00a6/ggml-base.bin",
                sizeBytes = 147951465L,
                sha256 = "60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe",
                description = "Lightweight multilingual speech recognition model (~148 MB) tuned for fast on-device inference across 99 languages.",
                tags = listOf("99 Languages", "148 MB", "Low Memory")
            ),
            WhisperModelSpec(
                id = "whisper-small",
                name = "Whisper Small Multilingual",
                fileName = "ggml-small.bin",
                downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/80da2d8bfee42b0e836fc3a9890373e5defc00a6/ggml-small.bin",
                sizeBytes = 487601967L,
                sha256 = "1be3a9b2063867b937e64e2ec7483364a79917e157fa98c5d94b5c1fffea987b",
                description = "Balanced multilingual model (~488 MB) delivering higher accuracy for 99 languages while remaining mobile-optimized.",
                tags = listOf("99 Languages", "488 MB", "High Accuracy")
            )
        )

        val ADDIS_SCRIBE = WhisperModelSpec(
            id = "addis-scribe-rnnt-q5_k",
            name = "Addis Scribe Streaming Q5_K",
            fileName = "addis-scribe-rnnt-q5_k.gguf",
            downloadUrl = "https://huggingface.co/addisai/addis-scribe-streaming/resolve/1acb8b93c58155709c5831523432a1cb2a0e0ac6/mobile/addis-scribe-rnnt-q5_k.gguf",
            sizeBytes = 499136448L,
            sha256 = "31aceccf293eeadf0814bb1355cf3ce270959856900759e9c49f4201aa3a38f3",
            description = "Dedicated Amharic speech recognition model (~499 MB) streaming GGUF export for local on-device transcription.",
            tags = listOf("Amharic", "499 MB", "RNN-T Streaming"),
            repoUrl = "huggingface.co/addisai/addis-scribe-streaming",
            license = "OpenMDW-1.1"
        )

        val ALL_MODELS = listOf(
            SUPPORTED_MODELS[0],
            SUPPORTED_MODELS[1],
            ADDIS_SCRIBE
        )

        fun findById(id: String): WhisperModelSpec? = ALL_MODELS.firstOrNull { it.id == id }
    }
}

internal object ModelFileIntegrity {
    fun sha256(file: File, checkActive: () -> Unit = {}): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            var bytesRead: Int
            while (input.read(buffer).also { bytesRead = it } != -1) {
                checkActive()
                digest.update(buffer, 0, bytesRead)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun isValid(file: File, spec: WhisperModelSpec, checkActive: () -> Unit = {}): Boolean =
        file.isFile &&
            file.length() == spec.sizeBytes &&
            sha256(file, checkActive).equals(spec.sha256, ignoreCase = true)
}

sealed interface ModelDownloadStatus {
    object NotDownloaded : ModelDownloadStatus

    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val progressPercent: Int
    ) : ModelDownloadStatus

    data class Downloaded(
        val sizeBytes: Long,
        val filePath: String
    ) : ModelDownloadStatus

    data class Failed(
        val errorMessage: String,
        val canRetry: Boolean = true,
        val hasLocalFile: Boolean = false
    ) : ModelDownloadStatus
}
