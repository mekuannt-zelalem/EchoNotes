package com.example.data.speech.addis

import android.util.Log
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * In-process JNI wrapper for the official Addis Scribe Streaming C API.
 * The official GGUF model is never loaded from the APK; it is verified and passed by path.
 */
class AddisScribeEngine private constructor(
    val modelPath: String,
    val threads: Int
) : AutoCloseable {

    private val closed = AtomicBoolean(false)
    private var handle: Long = 0L

    val isLoaded: Boolean get() = handle != 0L

    companion object {
        private const val TAG = "AddisScribeEngine"
        private const val STREAM_CHUNK_SAMPLES = 5120 // 320 ms at 16 kHz
        private val RUNTIME_LIBS = listOf(
            "c++_shared",
            "ggml-base",
            "ggml-cpu",
            "ggml",
            "nemo_speech_asr",
            "nemo_speech_asr_c",
            "echonotes_addis"
        )
        private var runtimeLoaded = false

        @Synchronized
        fun loadRuntime(): String {
            if (!AddisScribeModelSpec.isSupportedDevice) {
                throw UnsupportedOperationException(
                    "Addis Scribe requires an arm64-v8a device running Android 8.0 or newer."
                )
            }
            if (!runtimeLoaded) {
                for (lib in RUNTIME_LIBS) {
                    try {
                        System.loadLibrary(lib)
                    } catch (e: UnsatisfiedLinkError) {
                        Log.e(TAG, "Failed to load official runtime library $lib", e)
                        throw IllegalStateException(
                            "Could not load the Addis Scribe runtime ($lib): ${e.message}", e
                        )
                    }
                }
                runtimeLoaded = true
            }
            return nativeRuntimeInfo()
        }

        fun create(modelFile: File, threads: Int = 4): AddisScribeEngine {
            require(modelFile.isFile && modelFile.length() == AddisScribeModelSpec.CURRENT.sizeBytes) {
                "Addis Scribe model file is missing or has an unexpected size."
            }
            loadRuntime()
            val engine = AddisScribeEngine(modelFile.absolutePath, threads.coerceIn(1, 8))
            engine.handle = nativeCreate(engine.modelPath, engine.threads)
            if (engine.handle == 0L) {
                throw IllegalStateException("Addis Scribe model load failed: ${nativeLastError()}")
            }
            Log.i(TAG, "Loaded ${AddisScribeModelSpec.CURRENT.name} with ${engine.threads} threads")
            return engine
        }

        const val CHUNK_SAMPLES: Int = STREAM_CHUNK_SAMPLES

        @JvmStatic private external fun nativeRuntimeInfo(): String
        @JvmStatic private external fun nativeCreate(modelPath: String, threads: Int): Long
        @JvmStatic private external fun nativeDestroy(handle: Long)
        @JvmStatic private external fun nativeOpenStream(handle: Long, language: String): Long
        @JvmStatic private external fun nativePush(stream: Long, samples: FloatArray, count: Int, isFinal: Int): Int
        @JvmStatic private external fun nativeForceEndpoint(stream: Long): Int
        @JvmStatic private external fun nativeFinish(stream: Long): Int
        @JvmStatic private external fun nativeNext(stream: Long): Array<String>?
        @JvmStatic private external fun nativeCloseStream(stream: Long)
        @JvmStatic private external fun nativeLastError(): String
    }

    /** One streaming recognition session over 16 kHz mono float PCM. */
    inner class Stream internal constructor(internal val streamHandle: Long) : AutoCloseable {
        private val streamClosed = AtomicBoolean(false)

        fun push(samples: FloatArray, count: Int = samples.size, isFinal: Boolean = false) {
            check(!streamClosed.get()) { "Addis Scribe stream is closed" }
            val rc = nativePush(streamHandle, samples, count, if (isFinal) 1 else 0)
            if (rc != 0) {
                throw IllegalStateException("Addis Scribe audio push failed: ${nativeLastError()}")
            }
        }

        /** Returns the next partial/final result as (transcript, isFinal), or null if none ready. */
        fun next(): Pair<String, Boolean>? {
            check(!streamClosed.get()) { "Addis Scribe stream is closed" }
            val result = nativeNext(streamHandle) ?: return null
            return result[0] to (result[1] == "1")
        }

        fun forceEndpoint() {
            val rc = nativeForceEndpoint(streamHandle)
            if (rc != 0) {
                throw IllegalStateException("Addis Scribe endpoint failed: ${nativeLastError()}")
            }
        }

        fun finish() {
            check(!streamClosed.get()) { "Addis Scribe stream is closed" }
            val rc = nativeFinish(streamHandle)
            if (rc != 0) {
                throw IllegalStateException("Addis Scribe stream finish failed: ${nativeLastError()}")
            }
        }

        override fun close() {
            if (streamClosed.compareAndSet(false, true) && streamHandle != 0L) {
                nativeCloseStream(streamHandle)
            }
        }
    }

    fun openStream(language: String = "am-ET"): Stream {
        check(isLoaded && !closed.get()) { "Addis Scribe engine is not loaded" }
        val handle = nativeOpenStream(handle, language)
        if (handle == 0L) {
            throw IllegalStateException("Addis Scribe could not start streaming: ${nativeLastError()}")
        }
        return Stream(handle)
    }

    override fun close() {
        if (closed.compareAndSet(false, true) && handle != 0L) {
            nativeDestroy(handle)
            handle = 0L
        }
    }
}
