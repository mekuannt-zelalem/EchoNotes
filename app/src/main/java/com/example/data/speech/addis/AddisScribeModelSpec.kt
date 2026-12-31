package com.example.data.speech.addis

import android.os.Build

/**
 * Genuine Addis Scribe Streaming mobile GGUF export (nemo-speech-asr 0.2.0 runtime).
 * Kept separate from WhisperModelSpec so Whisper Base/Small selection and tests stay intact.
 */
data class AddisScribeModelSpec(
    val id: String,
    val name: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String,
    val license: String,
    val description: String
) {
    companion object {
        const val MODEL_ID = "addis-scribe-rnnt-q5_k"
        const val MODEL_VERSION = "1acb8b93c58155709c5831523432a1cb2a0e0ac6"
        const val RUNTIME_VERSION = "nemo-speech-asr 0.2.0 (arm64-v8a)"
        const val LICENSE_URL = "https://openmdw.ai/license/1-1/"

        val CURRENT = AddisScribeModelSpec(
            id = MODEL_ID,
            name = "Addis Scribe Streaming Q5_K",
            fileName = "addis-scribe-rnnt-q5_k.gguf",
            downloadUrl =
                "https://huggingface.co/addisai/addis-scribe-streaming/resolve/" +
                "$MODEL_VERSION/mobile/addis-scribe-rnnt-q5_k.gguf",
            sizeBytes = 499_136_448L,
            sha256 = "31aceccf293eeadf0814bb1355cf3ce270959856900759e9c49f4201aa3a38f3",
            license = "OpenMDW-1.1",
            description = "Amharic RNN-T streaming GGUF · on-device development export"
        )

        /** The official mobile runtime is arm64-v8a with NDK API 26. */
        val isSupportedDevice: Boolean
            get() = Build.VERSION.SDK_INT >= 26 &&
                Build.SUPPORTED_ABIS.contains("arm64-v8a")
    }
}
