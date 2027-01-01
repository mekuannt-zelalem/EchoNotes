package com.example.data.speech

import android.util.Log
import java.io.Closeable
import java.io.File

class NativeWhisperTranscriptionEngine : Closeable {
    companion object {
        private const val TAG = "WhisperTranscriptionEngine"
        private val SUPPORTED_LANGUAGE_CODES = setOf("auto", "en", "am")
        private var loadError: UnsatisfiedLinkError? = null

        init {
            try {
                System.loadLibrary("echonotes_whisper")
                Log.i(TAG, "Native library loaded successfully.")
            } catch (e: UnsatisfiedLinkError) {
                loadError = e
                Log.e(TAG, "Failed to load native library echonotes_whisper", e)
            }
        }

        private fun requireNativeLibrary() {
            loadError?.let {
                throw IllegalStateException("The Whisper native library could not be loaded.", it)
            }
        }
    }

    @Volatile
    private var nativeContextPtr: Long = 0L
    private val lifecycleLock = Any()

    private external fun nativeInit(modelPath: String): Long
    private external fun nativeRelease(contextPtr: Long)
    private external fun nativeTranscribe(
        contextPtr: Long,
        samples: FloatArray,
        language: String,
        threadCount: Int
    ): String?
    private external fun nativeRequestCancellation(contextPtr: Long)
    private external fun nativeProgress(contextPtr: Long): Int
    private external fun nativeGetDiagnostic(): String

    fun isLoaded(): Boolean = nativeContextPtr != 0L

    @Synchronized
    fun initialize(modelPath: String): Boolean {
        require(modelPath.isNotBlank()) { "Whisper model path is empty." }
        val modelFile = File(modelPath)
        require(modelFile.exists()) { "Whisper model file does not exist: $modelPath" }
        require(modelFile.isFile) { "Whisper model path is not a file: $modelPath" }
        require(modelFile.length() > 0L) { "Whisper model file is empty: $modelPath" }
        require(modelFile.canRead()) { "Whisper model file is not readable: $modelPath" }
        requireNativeLibrary()
        release()
        val context = nativeInit(modelFile.absolutePath)
        check(context != 0L) { "whisper.cpp returned an empty model context." }
        nativeContextPtr = context
        return true
    }

    @Synchronized
    fun release() {
        val context = synchronized(lifecycleLock) {
            val current = nativeContextPtr
            nativeContextPtr = 0L
            current
        }
        if (context != 0L) {
            nativeRelease(context)
        }
    }

    @Synchronized
    fun transcribe(samples: FloatArray, language: String, threadCount: Int): String {
        requireNativeLibrary()
        val context = nativeContextPtr
        check(context != 0L) { "Whisper model is not initialized." }
        require(samples.isNotEmpty()) { "Audio contains no samples." }
        val langCode = language.trim().lowercase().take(2).let { if (it.isBlank()) "auto" else it }
        val finalLang = if (langCode in SUPPORTED_LANGUAGE_CODES) langCode else "auto"
        val result = nativeTranscribe(context, samples, finalLang, threadCount)
        return result ?: throw IllegalStateException("Whisper transcription was cancelled.")
    }

    fun requestCancellation() {
        // Serialize with release() so a cancellation cannot register pending cancellation for
        // a context that is being freed.
        synchronized(lifecycleLock) {
            val context = nativeContextPtr
            if (context != 0L) nativeRequestCancellation(context)
        }
    }

    fun progressPercent(): Int {
        val context = nativeContextPtr
        return if (context == 0L) 0 else nativeProgress(context).coerceIn(0, 100)
    }

    override fun close() = release()

    fun getDiagnosticInfo(): String {
        requireNativeLibrary()
        return try {
            nativeGetDiagnostic()
        } catch (e: Exception) {
            throw IllegalStateException("Native Whisper diagnostic failed.", e)
        }
    }
}
