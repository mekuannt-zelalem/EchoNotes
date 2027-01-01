package com.example.data.speech

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.math.floor
import kotlin.math.roundToLong

internal data class WhisperAudioChunk(
    val samples: FloatArray,
    val startSample: Long
)

internal class WhisperAudioDecoder(
    private val sampleRate: Int = SAMPLE_RATE,
    chunkDurationSeconds: Int = CHUNK_DURATION_SECONDS,
    overlapDurationSeconds: Int = OVERLAP_DURATION_SECONDS
) {
    private val chunkSamples = sampleRate * chunkDurationSeconds
    private val overlapSamples = sampleRate * overlapDurationSeconds

    suspend fun decode(
        file: File,
        onChunk: suspend (WhisperAudioChunk, Long?) -> Unit,
        onProgress: (Int) -> Unit
    ) {
        require(file.isFile && file.length() > 0L) { "The selected audio file is missing or empty." }
        val chunker = PcmChunker(chunkSamples, overlapSamples)
        if (isWaveFile(file)) {
            decodeWave(file, chunker, onChunk, onProgress)
        } else {
            decodeWithMediaCodec(file, chunker, onChunk, onProgress)
        }
    }

    private suspend fun decodeWave(
        file: File,
        chunker: PcmChunker,
        onChunk: suspend (WhisperAudioChunk, Long?) -> Unit,
        onProgress: (Int) -> Unit
    ) {
        RandomAccessFile(file, "r").use { input ->
            val format = readWaveFormat(input)
            val expectedSamples = (
                format.dataLength / format.blockAlign *
                    (sampleRate.toDouble() / format.sampleRate)
                ).roundToLong()
            val resampler = StreamingMonoResampler(format.sampleRate, sampleRate)
            input.seek(format.dataOffset)

            var remainingBytes = format.dataLength
            while (remainingBytes >= format.blockAlign) {
                currentCoroutineContext().ensureActive()
                val framesToRead = minOf(
                    WAV_READ_FRAMES.toLong(),
                    remainingBytes / format.blockAlign
                ).toInt()
                val byteCount = framesToRead * format.blockAlign
                val bytes = ByteArray(byteCount)
                input.readFully(bytes)
                remainingBytes -= byteCount

                val mono = PcmSamples.toMono(
                    bytes = bytes,
                    frameCount = framesToRead,
                    channels = format.channels,
                    bitsPerSample = format.bitsPerSample,
                    floatingPoint = format.floatingPoint,
                    blockAlign = format.blockAlign
                )
                chunker.append(resampler.process(mono)) { chunk ->
                    onChunk(chunk, expectedSamples)
                }
                val bytesRead = format.dataLength - remainingBytes
                onProgress((bytesRead * 100L / format.dataLength).toInt().coerceIn(0, 100))
            }

            if (remainingBytes != 0L) {
                throw IOException("The WAV audio data ends in the middle of a sample frame.")
            }
            chunker.append(resampler.finish()) { chunk ->
                onChunk(chunk, expectedSamples)
            }
            chunker.finish { chunk ->
                onChunk(chunk, expectedSamples)
            }
        }
    }

    private suspend fun decodeWithMediaCodec(
        file: File,
        chunker: PcmChunker,
        onChunk: suspend (WhisperAudioChunk, Long?) -> Unit,
        onProgress: (Int) -> Unit
    ) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/") == true
            } ?: throw IOException("No supported audio track was found in ${file.name}.")
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IOException("The audio track does not declare a media type.")
            val durationUs = inputFormat.longOrNull(MediaFormat.KEY_DURATION)
            val expectedSamples = durationUs?.let { duration ->
                (duration.toDouble() * sampleRate / MICROSECONDS_PER_SECOND).roundToLong()
            }

            extractor.selectTrack(trackIndex)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            var inputEnded = false
            var outputEnded = false
            var outputConfig: PcmOutputConfig? = null
            var resampler: StreamingMonoResampler? = null
            val bufferInfo = MediaCodec.BufferInfo()
            var lastOutputProgressNanos = System.nanoTime()

            while (!outputEnded) {
                currentCoroutineContext().ensureActive()
                if (!inputEnded) {
                    val inputIndex = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                            ?: throw IOException("The audio decoder returned no input buffer.")
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                0L,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputEnded = true
                        } else {
                            val presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                            codec.queueInputBuffer(inputIndex, 0, sampleSize, presentationTimeUs, 0)
                            extractor.advance()
                        }
                    }
                }

                when (val outputIndex = codec.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (System.nanoTime() - lastOutputProgressNanos > CODEC_STALL_TIMEOUT_NANOS) {
                            throw IOException("The audio decoder stalled while decoding ${file.name}.")
                        }
                    }
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        lastOutputProgressNanos = System.nanoTime()
                        val nextConfig = codec.outputFormat.toPcmOutputConfig()
                        if (outputConfig != nextConfig) {
                            resampler?.let { previous ->
                                chunker.append(previous.finish()) { chunk ->
                                    onChunk(chunk, expectedSamples)
                                }
                            }
                            outputConfig = nextConfig
                            resampler = StreamingMonoResampler(nextConfig.sampleRate, sampleRate)
                        }
                    }
                    MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> Unit
                    else -> if (outputIndex >= 0) {
                        try {
                            if (bufferInfo.size > 0 ||
                                bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            ) {
                                lastOutputProgressNanos = System.nanoTime()
                            }
                            if (bufferInfo.size > 0) {
                                val config = outputConfig ?: codec.outputFormat.toPcmOutputConfig().also {
                                    outputConfig = it
                                    resampler = StreamingMonoResampler(it.sampleRate, sampleRate)
                                }
                                val outputBuffer = codec.getOutputBuffer(outputIndex)
                                    ?: throw IOException("The audio decoder returned no output buffer.")
                                outputBuffer.position(bufferInfo.offset)
                                outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                val audioBytes = ByteArray(bufferInfo.size)
                                outputBuffer.get(audioBytes)
                                val bytesPerSample = config.bitsPerSample / 8
                                val blockAlign = bytesPerSample * config.channels
                                if (audioBytes.size % blockAlign != 0) {
                                    throw IOException("The audio decoder returned a partial PCM sample frame.")
                                }
                                val mono = PcmSamples.toMono(
                                    bytes = audioBytes,
                                    frameCount = audioBytes.size / blockAlign,
                                    channels = config.channels,
                                    bitsPerSample = config.bitsPerSample,
                                    floatingPoint = config.floatingPoint,
                                    blockAlign = blockAlign
                                )
                                val activeResampler = resampler
                                    ?: throw IOException("The audio decoder did not provide a sample rate.")
                                chunker.append(activeResampler.process(mono)) { chunk ->
                                    onChunk(chunk, expectedSamples)
                                }
                                if (durationUs != null && durationUs > 0L) {
                                    onProgress(
                                        (bufferInfo.presentationTimeUs.coerceAtLeast(0L) * 100L /
                                            durationUs).toInt().coerceIn(0, 100)
                                    )
                                }
                            }
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputEnded = true
                            }
                        } finally {
                            codec.releaseOutputBuffer(outputIndex, false)
                        }
                    } else {
                        throw IOException(
                            "The audio decoder failed with error code $outputIndex while decoding ${file.name}."
                        )
                    }
                }
            }

            resampler?.let { finalResampler ->
                chunker.append(finalResampler.finish()) { chunk ->
                    onChunk(chunk, expectedSamples)
                }
            }
            chunker.finish { chunk ->
                onChunk(chunk, expectedSamples)
            }
            onProgress(100)
        } finally {
            codec?.let { decoder ->
                try {
                    decoder.stop()
                } catch (_: IllegalStateException) {
                    // The codec may not have reached the started state.
                }
                decoder.release()
            }
            extractor.release()
        }
    }

    private fun isWaveFile(file: File): Boolean =
        RandomAccessFile(file, "r").use { input ->
            input.length() >= 12L &&
                readFourCc(input) == "RIFF" &&
                run {
                    input.seek(8L)
                    readFourCc(input) == "WAVE"
                }
        }

    private fun readWaveFormat(input: RandomAccessFile): WaveFormat {
        input.seek(12L)
        var encoding = 0
        var channels = 0
        var sampleRate = 0
        var blockAlign = 0
        var bitsPerSample = 0
        var dataOffset = -1L
        var dataLength = 0L

        while (input.filePointer + WAV_CHUNK_HEADER_SIZE <= input.length()) {
            val chunkId = readFourCc(input)
            val chunkLength = readUnsignedInt(input)
            val chunkStart = input.filePointer
            if (chunkLength > input.length() - chunkStart) {
                throw IOException("The WAV file contains an invalid chunk length.")
            }

            when (chunkId) {
                "fmt " -> {
                    if (chunkLength < WAV_FORMAT_MIN_SIZE) {
                        throw IOException("The WAV format header is incomplete.")
                    }
                    encoding = readUnsignedShort(input)
                    channels = readUnsignedShort(input)
                    sampleRate = readUnsignedInt(input).toInt()
                    readUnsignedInt(input)
                    blockAlign = readUnsignedShort(input)
                    bitsPerSample = readUnsignedShort(input)
                    if (encoding == WAVE_FORMAT_EXTENSIBLE && chunkLength >= 40L) {
                        input.seek(chunkStart + 24L)
                        encoding = readUnsignedShort(input)
                    }
                }
                "data" -> {
                    dataOffset = chunkStart
                    dataLength = chunkLength
                }
            }

            input.seek(chunkStart + chunkLength + (chunkLength and 1L))
            if (encoding != 0 && dataOffset >= 0L) break
        }

        if (encoding !in setOf(WAVE_FORMAT_PCM, WAVE_FORMAT_IEEE_FLOAT) ||
            channels !in 1..MAX_CHANNELS ||
            sampleRate !in MIN_SAMPLE_RATE..MAX_SAMPLE_RATE ||
            dataOffset < 0L ||
            dataLength <= 0L ||
            bitsPerSample !in setOf(8, 16, 24, 32) ||
            (encoding == WAVE_FORMAT_IEEE_FLOAT && bitsPerSample != 32) ||
            blockAlign < channels * (bitsPerSample / 8)
        ) {
            throw IOException("Unsupported WAV encoding. Use PCM or 32-bit floating-point WAV audio.")
        }
        if (dataLength % blockAlign != 0L) {
            throw IOException("The WAV audio data ends in the middle of a sample frame.")
        }
        return WaveFormat(
            channels = channels,
            sampleRate = sampleRate,
            bitsPerSample = bitsPerSample,
            floatingPoint = encoding == WAVE_FORMAT_IEEE_FLOAT,
            blockAlign = blockAlign,
            dataOffset = dataOffset,
            dataLength = dataLength
        )
    }

    private fun MediaFormat.toPcmOutputConfig(): PcmOutputConfig {
        val channels = intOrNull(MediaFormat.KEY_CHANNEL_COUNT)
            ?: throw IOException("The audio decoder did not report its channel count.")
        val sampleRate = intOrNull(MediaFormat.KEY_SAMPLE_RATE)
            ?: throw IOException("The audio decoder did not report its sample rate.")
        val encoding = intOrNull(MediaFormat.KEY_PCM_ENCODING) ?: AudioFormat.ENCODING_PCM_16BIT
        val floatingPoint = encoding == AudioFormat.ENCODING_PCM_FLOAT
        val bitsPerSample = when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> 8
            AudioFormat.ENCODING_PCM_16BIT -> 16
            AudioFormat.ENCODING_PCM_FLOAT -> 32
            ENCODING_PCM_24BIT_PACKED -> 24
            ENCODING_PCM_32BIT -> 32
            else -> throw IOException("Unsupported PCM format returned by the audio decoder: $encoding.")
        }
        if (channels !in 1..MAX_CHANNELS || sampleRate !in MIN_SAMPLE_RATE..MAX_SAMPLE_RATE) {
            throw IOException("The audio decoder returned an unsupported channel count or sample rate.")
        }
        return PcmOutputConfig(channels, sampleRate, bitsPerSample, floatingPoint)
    }

    private fun MediaFormat.intOrNull(key: String): Int? =
        if (containsKey(key)) getInteger(key) else null

    private fun MediaFormat.longOrNull(key: String): Long? =
        if (containsKey(key)) getLong(key) else null

    private data class WaveFormat(
        val channels: Int,
        val sampleRate: Int,
        val bitsPerSample: Int,
        val floatingPoint: Boolean,
        val blockAlign: Int,
        val dataOffset: Long,
        val dataLength: Long
    )

    private data class PcmOutputConfig(
        val channels: Int,
        val sampleRate: Int,
        val bitsPerSample: Int,
        val floatingPoint: Boolean
    )

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val CHUNK_DURATION_SECONDS = 30
        const val OVERLAP_DURATION_SECONDS = 1
        const val WAV_READ_FRAMES = 8_192
        const val CODEC_TIMEOUT_US = 10_000L
        const val CODEC_STALL_TIMEOUT_NANOS = 30_000_000_000L
        const val ENCODING_PCM_24BIT_PACKED = 21
        const val ENCODING_PCM_32BIT = 22
        const val MICROSECONDS_PER_SECOND = 1_000_000L
        const val WAV_CHUNK_HEADER_SIZE = 8L
        const val WAV_FORMAT_MIN_SIZE = 16L
        const val WAVE_FORMAT_PCM = 1
        const val WAVE_FORMAT_IEEE_FLOAT = 3
        const val WAVE_FORMAT_EXTENSIBLE = 0xfffe
        const val MAX_CHANNELS = 8
        const val MIN_SAMPLE_RATE = 8_000
        const val MAX_SAMPLE_RATE = 192_000

        fun readFourCc(input: RandomAccessFile): String {
            val bytes = ByteArray(4)
            input.readFully(bytes)
            return String(bytes, Charsets.US_ASCII)
        }

        fun readUnsignedShort(input: RandomAccessFile): Int {
            val low = input.readUnsignedByte()
            val high = input.readUnsignedByte()
            return low or (high shl 8)
        }

        fun readUnsignedInt(input: RandomAccessFile): Long {
            val low = input.readUnsignedByte().toLong()
            val second = input.readUnsignedByte().toLong()
            val third = input.readUnsignedByte().toLong()
            val high = input.readUnsignedByte().toLong()
            return low or (second shl 8) or (third shl 16) or (high shl 24)
        }
    }
}

internal class StreamingMonoResampler(
    private val sourceRate: Int,
    private val targetRate: Int
) {
    private var inputFrames = 0L
    private var nextOutputPosition = 0.0
    private var previousSample: Float? = null

    init {
        require(sourceRate > 0 && targetRate > 0) { "Sample rates must be positive." }
    }

    fun process(input: FloatArray): FloatArray {
        if (input.isEmpty()) return FloatArray(0)
        val blockStart = inputFrames
        inputFrames += input.size
        val step = sourceRate.toDouble() / targetRate
        val output = FloatArray((input.size * targetRate.toDouble() / sourceRate).toInt() + 3)
        var outputCount = 0

        while (nextOutputPosition + 1.0 < inputFrames) {
            val firstIndex = floor(nextOutputPosition).toLong()
            val fraction = (nextOutputPosition - firstIndex).toFloat()
            val first = sampleAt(firstIndex, blockStart, input)
            val second = sampleAt(firstIndex + 1L, blockStart, input)
            output[outputCount++] = first + (second - first) * fraction
            nextOutputPosition += step
        }

        previousSample = input.last()
        return output.copyOf(outputCount)
    }

    private companion object {
        const val POSITION_EPSILON = 1e-6
    }

    fun finish(): FloatArray {
        val lastSample = previousSample ?: return FloatArray(0)
        val step = sourceRate.toDouble() / targetRate
        val remaining = inputFrames - nextOutputPosition
        val capacity = if (remaining <= 0.0) {
            0
        } else {
            kotlin.math.ceil(remaining / step).toInt() + 1
        }
        val output = FloatArray(capacity)
        var outputCount = 0
        // Guard against floating-point accumulation producing a spurious tail sample when the
        // next output position is mathematically equal to the end of the input.
        while (nextOutputPosition < inputFrames - POSITION_EPSILON) {
            output[outputCount++] = lastSample
            nextOutputPosition += step
        }
        return output.copyOf(outputCount)
    }

    private fun sampleAt(index: Long, blockStart: Long, block: FloatArray): Float =
        if (index < blockStart) {
            check(index == blockStart - 1L) { "Audio resampler lost its boundary sample." }
            previousSample ?: block.first()
        } else {
            block[(index - blockStart).toInt()]
        }
}

internal class PcmChunker(
    private val chunkSamples: Int,
    private val overlapSamples: Int
) {
    private val samples = FloatArray(chunkSamples)
    private var bufferedSamples = 0
    private var emittedChunk = false
    private var nextStartSample = 0L

    init {
        require(chunkSamples > 0 && overlapSamples in 0 until chunkSamples) {
            "Audio chunk and overlap sizes are invalid."
        }
    }

    suspend fun append(input: FloatArray, emit: suspend (WhisperAudioChunk) -> Unit) {
        var inputOffset = 0
        while (inputOffset < input.size) {
            val count = minOf(chunkSamples - bufferedSamples, input.size - inputOffset)
            input.copyInto(samples, bufferedSamples, inputOffset, inputOffset + count)
            bufferedSamples += count
            inputOffset += count
            if (bufferedSamples == chunkSamples) {
                emit(WhisperAudioChunk(samples.copyOf(bufferedSamples), nextStartSample))
                emittedChunk = true
                nextStartSample += (chunkSamples - overlapSamples)
                samples.copyInto(samples, 0, chunkSamples - overlapSamples, chunkSamples)
                bufferedSamples = overlapSamples
            }
        }
    }

    suspend fun finish(emit: suspend (WhisperAudioChunk) -> Unit) {
        if (bufferedSamples > 0 && (!emittedChunk || bufferedSamples > overlapSamples)) {
            emit(WhisperAudioChunk(samples.copyOf(bufferedSamples), nextStartSample))
        }
    }
}

internal object PcmSamples {
    fun toMono(
        bytes: ByteArray,
        frameCount: Int,
        channels: Int,
        bitsPerSample: Int,
        floatingPoint: Boolean,
        blockAlign: Int
    ): FloatArray {
        require(frameCount >= 0 && channels > 0 && blockAlign > 0) {
            "Invalid PCM frame layout."
        }
        val bytesPerSample = bitsPerSample / 8
        require(bytes.size >= frameCount * blockAlign && bytesPerSample > 0) {
            "PCM data is shorter than its declared frame count."
        }
        val result = FloatArray(frameCount)
        for (frame in 0 until frameCount) {
            var channelSum = 0f
            for (channel in 0 until channels) {
                val offset = frame * blockAlign + channel * bytesPerSample
                val decoded = if (floatingPoint) {
                    val bits = (bytes[offset].toInt() and 0xff) or
                        ((bytes[offset + 1].toInt() and 0xff) shl 8) or
                        ((bytes[offset + 2].toInt() and 0xff) shl 16) or
                        (bytes[offset + 3].toInt() shl 24)
                    Float.fromBits(bits)
                } else {
                    decodePcmInteger(bytes, offset, bitsPerSample)
                }
                channelSum += if (decoded.isFinite()) decoded else 0f
            }
            result[frame] = (channelSum / channels).coerceIn(-1f, 1f)
        }
        return result
    }

    private fun decodePcmInteger(bytes: ByteArray, offset: Int, bitsPerSample: Int): Float =
        when (bitsPerSample) {
            8 -> ((bytes[offset].toInt() and 0xff) - 128) / 128f
            16 -> {
                val sample = (bytes[offset].toInt() and 0xff) or (bytes[offset + 1].toInt() shl 8)
                sample.toShort().toInt() / 32768f
            }
            24 -> {
                var sample = (bytes[offset].toInt() and 0xff) or
                    ((bytes[offset + 1].toInt() and 0xff) shl 8) or
                    ((bytes[offset + 2].toInt() and 0xff) shl 16)
                if (sample and 0x800000 != 0) sample = sample or -0x1000000
                sample / 8_388_608f
            }
            32 -> {
                val sample = (bytes[offset].toInt() and 0xff) or
                    ((bytes[offset + 1].toInt() and 0xff) shl 8) or
                    ((bytes[offset + 2].toInt() and 0xff) shl 16) or
                    (bytes[offset + 3].toInt() shl 24)
                (sample.toDouble() / 2_147_483_648.0).toFloat()
            }
            else -> throw IllegalArgumentException("Unsupported PCM bit depth: $bitsPerSample.")
        }
}
