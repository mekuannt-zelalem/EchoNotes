package com.example.data.speech.addis

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.example.data.speech.WhisperAudioDecoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * Transcribes recorded audio and live microphone audio with the official Addis Scribe
 * streaming RNN-T runtime. All audio is converted to 16 kHz mono float PCM before inference.
 */
object AddisScribeTranscriptionService {
    private const val TAG = "AddisScribeService"
    private const val SAMPLE_RATE = 16_000
    private const val CHUNK_SAMPLES = AddisScribeEngine.CHUNK_SAMPLES

    /** Transcribes a WAV/M4A/MP3/etc. file using the streaming C API. */
    suspend fun transcribeFile(
        modelFile: File,
        audioFile: File,
        language: String = "am-ET",
        threads: Int = 4,
        onPartial: ((String) -> Unit)? = null,
        onProgress: ((Int) -> Unit)? = null
    ): String = withContext(Dispatchers.IO) {
        val coroutineContext = currentCoroutineContext()
        val engine = AddisScribeEngine.create(modelFile, threads)
        val finals = mutableListOf<String>()
        var lastPartial = ""
        try {
            engine.openStream(language).use { stream ->
                var pushedSamples = 0L
                val decoder = WhisperAudioDecoder(
                    sampleRate = SAMPLE_RATE,
                    chunkDurationSeconds = 1,
                    overlapDurationSeconds = 0
                )
                decoder.decode(
                    file = audioFile,
                    onChunk = { chunk, _ ->
                        coroutineContext.ensureActive()
                        var offset = 0
                        while (offset < chunk.samples.size) {
                            val count = minOf(CHUNK_SAMPLES, chunk.samples.size - offset)
                            stream.push(chunk.samples, count, false)
                            pushedSamples += count
                            drainStream(stream, finals) { text ->
                                lastPartial = text
                                onPartial?.invoke(text)
                            }
                            offset += count
                        }
                    },
                    onProgress = { percent -> onProgress?.invoke(percent.coerceIn(0, 99)) }
                )
                stream.finish()
                drainStream(stream, finals) { text ->
                    lastPartial = text
                    onPartial?.invoke(text)
                }
                Log.i(TAG, "Transcribed ${audioFile.name}: ${pushedSamples / SAMPLE_RATE}s audio, ${finals.size} final segments")
            }
        } finally {
            engine.close()
        }
        val combined = mergeSegments(finals).ifBlank { lastPartial.trim() }
        onProgress?.invoke(100)
        combined
    }

    private fun drainStream(
        stream: AddisScribeEngine.Stream,
        finals: MutableList<String>,
        onPartial: (String) -> Unit
    ) {
        var guard = 0
        while (guard++ < 64) {
            val result = stream.next() ?: break
            val text = result.first.trim()
            if (text.isEmpty()) continue
            if (result.second) finals.add(text) else onPartial(text)
        }
    }

    private fun mergeSegments(segments: List<String>): String {
        val out = StringBuilder()
        for (segment in segments) {
            val clean = segment.trim()
            if (clean.isEmpty()) continue
            if (out.isEmpty()) {
                out.append(clean)
            } else if (!out.endsWith(clean) && !clean.startsWith(out.toString())) {
                out.append(' ').append(clean)
            }
        }
        return out.toString().trim()
    }

    /**
     * 16 kHz mono AudioRecord capture that writes a WAV file and feeds a bounded
     * queue of 320 ms chunks into an Addis streaming session.
     */
    class LiveSession(
        private val modelFile: File,
        private val outputFile: File,
        private val language: String = "am-ET",
        private val threads: Int = 4,
        private val onPartial: (String) -> Unit,
        private val onError: (String) -> Unit
    ) {
        private val queue = LinkedBlockingQueue<FloatArray>(6)
        private val running = AtomicBoolean(false)
        private val paused = AtomicBoolean(false)
        private val stopped = AtomicBoolean(false)
        private var record: AudioRecord? = null
        private var wavOut: FileOutputStream? = null
        private var pcmBytesWritten = 0L
        private var engine: AddisScribeEngine? = null
        private var stream: AddisScribeEngine.Stream? = null
        private var captureThread: Thread? = null
        private var inferThread: Thread? = null
        @Volatile var finalTranscript: String = ""

        fun start(): Boolean {
            if (!running.compareAndSet(false, true)) return false
            return try {
                val minBuffer = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
                )
                val bufferSize = max(minBuffer, SAMPLE_RATE / 5 * 2)
                val recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder.release()
                    throw IllegalStateException("Microphone could not be initialized.")
                }
                record = recorder
                wavOut = FileOutputStream(outputFile)
                writeWavHeader(wavOut!!)
                engine = AddisScribeEngine.create(modelFile, threads)
                stream = engine!!.openStream(language)

                recorder.startRecording()
                inferThread = Thread({ inferenceLoop() }, "AddisScribe-Infer").apply { start() }
                captureThread = Thread({ captureLoop(bufferSize) }, "AddisScribe-Capture").apply { start() }
                true
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Could not start Addis Scribe live streaming.")
                stopImmediate()
                false
            }
        }

        fun pause() { paused.set(true) }
        fun resume() { paused.set(false) }

        private fun captureLoop(bufferSize: Int) {
            val pcm = ShortArray(bufferSize / 2)
            val pending = FloatArray(CHUNK_SAMPLES)
            var pendingCount = 0
            try {
                while (running.get()) {
                    val read = record?.read(pcm, 0, pcm.size) ?: -1
                    if (read <= 0) {
                        if (read < 0) break
                        continue
                    }
                    if (paused.get()) continue
                    val out = wavOut ?: break
                    val bytes = ByteArray(read * 2)
                    for (i in 0 until read) {
                        val sample = pcm[i]
                        bytes[2 * i] = (sample.toInt() and 0xFF).toByte()
                        bytes[2 * i + 1] = ((sample.toInt() shr 8) and 0xFF).toByte()
                        pending[pendingCount++] = sample / 32768.0f
                        if (pendingCount == CHUNK_SAMPLES) {
                            val chunk = pending.copyOf()
                            while (!queue.offer(chunk)) {
                                queue.poll() // Drop oldest audio when Addis falls behind real time.
                            }
                            pendingCount = 0
                        }
                    }
                    out.write(bytes)
                    pcmBytesWritten += bytes.size
                }
            } catch (e: Exception) {
                if (running.get()) onError("Addis audio capture stopped: ${e.localizedMessage}")
            }
        }

        private fun inferenceLoop() {
            val finals = mutableListOf<String>()
            var lastPartial = ""
            try {
                val activeStream = stream ?: return
                while (running.get() || !queue.isEmpty()) {
                    val chunk = queue.poll(250, java.util.concurrent.TimeUnit.MILLISECONDS) ?: continue
                    activeStream.push(chunk, chunk.size, false)
                    drainStream(activeStream, finals) { text ->
                        lastPartial = text
                        onPartial(text)
                    }
                }
                finalTranscript = mergeSegments(finals).ifBlank { lastPartial.trim() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (running.get()) onError("Addis Scribe inference failed: ${e.localizedMessage}")
            }
        }

        /** Stops recording, flushes the streaming decoder, and returns the final transcript. */
        suspend fun stopAndFinish(): String = withContext(Dispatchers.IO) {
            if (stopped.compareAndSet(false, true)) {
                running.set(false)
                try { record?.stop() } catch (_: IllegalStateException) {}
                captureThread?.join(2000L)
                inferThread?.join(30_000L)
                val activeStream = stream
                if (activeStream != null) {
                    try {
                        activeStream.finish()
                        val finals = mutableListOf<String>()
                        var lastPartial = ""
                        drainStream(activeStream, finals) { lastPartial = it }
                        finalTranscript = mergeSegments(finals).ifBlank { lastPartial.trim() }
                    } catch (e: Exception) {
                        onError("Addis Scribe finish failed: ${e.localizedMessage}")
                    }
                }
                finalizeWav()
                stream?.close()
                engine?.close()
                stream = null
                engine = null
            }
            finalTranscript
        }

        fun stopImmediate() {
            stopped.set(true)
            running.set(false)
            try { record?.stop() } catch (_: IllegalStateException) {}
            try { record?.release() } catch (_: Exception) {}
            record = null
            try { wavOut?.close() } catch (_: Exception) {}
            wavOut = null
            stream?.close()
            engine?.close()
            stream = null
            engine = null
        }

        private fun finalizeWav() {
            try {
                record?.release()
                record = null
                wavOut?.flush()
                wavOut?.close()
                wavOut = null
                if (outputFile.length() >= 44L) {
                    RandomAccessFile(outputFile, "rw").use { raf ->
                        raf.seek(4)
                        raf.writeIntLE((outputFile.length() - 8).toInt())
                        raf.seek(40)
                        raf.writeIntLE(pcmBytesWritten.toInt())
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not finalize Addis WAV header", e)
            }
        }

        private fun writeWavHeader(out: FileOutputStream) {
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.putBytes("RIFF".toByteArray())
            header.putInt(0) // patched on stop
            header.putBytes("WAVE".toByteArray())
            header.putBytes("fmt ".toByteArray())
            header.putInt(16)
            header.putShort(1.toShort())
            header.putShort(1.toShort())
            header.putInt(SAMPLE_RATE)
            header.putInt(SAMPLE_RATE * 2)
            header.putShort(2.toShort())
            header.putShort(16.toShort())
            header.putBytes("data".toByteArray())
            header.putInt(0) // patched on stop
            out.write(header.array())
        }

        private fun java.io.RandomAccessFile.writeIntLE(value: Int) {
            writeByte(value and 0xFF)
            writeByte((value shr 8) and 0xFF)
            writeByte((value shr 16) and 0xFF)
            writeByte((value shr 24) and 0xFF)
        }

        private fun ByteBuffer.putBytes(bytes: ByteArray) { put(bytes) }
    }
}
