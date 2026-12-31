package com.example.data.speech

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object WhisperAudioPreprocessor {
    private const val TARGET_SAMPLE_RATE = 16_000
    private const val MAX_AUDIO_SECONDS = 60 * 60

    fun prepare(context: Context, input: File): File {
        if (isWhisperWav(input)) return input
        val outDir = File(context.cacheDir, "whisper_audio").apply { mkdirs() }
        val output = File.createTempFile("normalized-", ".wav", outDir)
        try {
            val wave = readWaveInfo(input)
            if (wave != null) {
                convertWave(input, wave, output)
            } else {
                decodeWithMediaCodec(input, output)
            }
            if (output.length() <= WAV_HEADER_BYTES) {
                throw IOException("Audio decoding produced no samples.")
            }
            return output
        } catch (error: Exception) {
            output.delete()
            throw IOException("Could not convert audio to 16 kHz mono PCM for Whisper: ${error.message}", error)
        }
    }

    private fun isWhisperWav(file: File): Boolean {
        val wave = readWaveInfo(file) ?: return false
        return wave.format == PCM_FORMAT &&
            wave.channels == 1 &&
            wave.sampleRate == TARGET_SAMPLE_RATE &&
            wave.bitsPerSample == 16
    }

    private data class WaveInfo(
        val format: Int,
        val channels: Int,
        val sampleRate: Int,
        val bitsPerSample: Int,
        val dataOffset: Long,
        val dataLength: Long
    )

    private fun readWaveInfo(file: File): WaveInfo? {
        if (!file.isFile || file.length() < 44L) return null
        RandomAccessFile(file, "r").use { input ->
            if (readFourCc(input) != "RIFF") return null
            input.skipBytes(4)
            if (readFourCc(input) != "WAVE") return null
            var format = 0
            var channels = 0
            var sampleRate = 0
            var bits = 0
            var dataOffset = -1L
            var dataLength = 0L
            while (input.filePointer + 8 <= input.length()) {
                val chunk = readFourCc(input)
                val chunkSize = Integer.toUnsignedLong(readIntLe(input))
                val chunkStart = input.filePointer
                when (chunk) {
                    "fmt " -> if (chunkSize >= 16) {
                        format = readUnsignedShortLe(input)
                        channels = readUnsignedShortLe(input)
                        sampleRate = readIntLe(input)
                        input.skipBytes(6)
                        bits = readUnsignedShortLe(input)
                    }
                    "data" -> {
                        dataOffset = chunkStart
                        dataLength = minOf(chunkSize, input.length() - chunkStart)
                    }
                }
                if (dataOffset >= 0 && format != 0) break
                input.seek((chunkStart + chunkSize + (chunkSize and 1L)).coerceAtMost(input.length()))
            }
            if (dataOffset < 0 || channels !in 1..8 || sampleRate <= 0 || dataLength <= 0) return null
            if (format == PCM_FORMAT && bits !in setOf(8, 16, 24, 32)) return null
            if (format == FLOAT_FORMAT && bits != 32) return null
            return WaveInfo(format, channels, sampleRate, bits, dataOffset, dataLength)
        }
    }

    private fun convertWave(input: File, info: WaveInfo, output: File) {
        if (info.format != PCM_FORMAT && info.format != FLOAT_FORMAT) {
            throw IOException("Only PCM WAV input can be converted directly.")
        }
        val writer = PcmWavWriter(output, info.sampleRate)
        try {
            RandomAccessFile(input, "r").use { source ->
                source.seek(info.dataOffset)
                val bytesPerSample = info.bitsPerSample / 8
                val frameBytes = bytesPerSample * info.channels
                val buffer = ByteArray(frameBytes * 4096)
                var remaining = info.dataLength
                while (remaining >= frameBytes) {
                    val requested = minOf(buffer.size.toLong(), remaining - remaining % frameBytes).toInt()
                    val read = source.read(buffer, 0, requested)
                    if (read <= 0) break
                    writer.writeWaveSamples(
                        buffer,
                        read - read % frameBytes,
                        info.channels,
                        info.bitsPerSample,
                        info.format
                    )
                    remaining -= read - read % frameBytes
                }
            }
            writer.finish()
        } catch (error: Exception) {
            writer.close()
            throw error
        }
    }

    private fun decodeWithMediaCodec(input: File, output: File) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var writer: PcmWavWriter? = null
        try {
            extractor.setDataSource(input.absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("No decodable audio stream was found.")
            extractor.selectTrack(track)
            val inputFormat = extractor.getTrackFormat(track)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IOException("Audio format has no MIME type.")
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var currentRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var currentChannels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            writer = PcmWavWriter(output, currentRate)

            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = decoder.dequeueInputBuffer(CODEC_TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = decoder.getInputBuffer(inputIndex)
                            ?: throw IOException("Audio decoder returned no input buffer.")
                        val size = extractor.readSampleData(inputBuffer, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(
                                inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                when (val outputIndex = decoder.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val format = decoder.outputFormat
                        currentRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        currentChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else {
                            AudioFormat.ENCODING_PCM_16BIT
                        }
                        writer?.close()
                        writer = PcmWavWriter(output, currentRate)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (outputIndex >= 0) {
                        try {
                            if (bufferInfo.size > 0) {
                                val decoded = decoder.getOutputBuffer(outputIndex)
                                    ?: throw IOException("Audio decoder returned no output buffer.")
                                writer?.writeDecodedSamples(
                                    decoded,
                                    bufferInfo.offset,
                                    bufferInfo.size,
                                    currentChannels,
                                    encoding
                                )
                            }
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputDone = true
                            }
                        } finally {
                            decoder.releaseOutputBuffer(outputIndex, false)
                        }
                    }
                }
            }
            writer?.finish()
        } finally {
            writer?.close()
            try {
                decoder?.stop()
            } catch (_: IllegalStateException) {
                // The decoder may not have reached the started state.
            }
            decoder?.release()
            extractor.release()
        }
    }

    private class PcmWavWriter(file: File, private val sampleRate: Int) {
        private val output = RandomAccessFile(file, "rw")
        private var phase = 0L
        private var samplesWritten = 0L
        private var finished = false

        init {
            require(sampleRate > 0)
            output.setLength(0)
            output.write(ByteArray(WAV_HEADER_BYTES))
        }

        fun writeWaveSamples(
            bytes: ByteArray,
            length: Int,
            channels: Int,
            bitsPerSample: Int,
            format: Int
        ) {
            val sampleBytes = bitsPerSample / 8
            val frameBytes = channels * sampleBytes
            var offset = 0
            while (offset + frameBytes <= length) {
                var mixed = 0.0
                repeat(channels) {
                    mixed += readPcmSample(bytes, offset + it * sampleBytes, bitsPerSample, format)
                }
                writeFrame((mixed / channels).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()))
                offset += frameBytes
            }
        }

        fun writeDecodedSamples(
            source: ByteBuffer,
            offset: Int,
            length: Int,
            channels: Int,
            encoding: Int
        ) {
            if (encoding != AudioFormat.ENCODING_PCM_16BIT &&
                encoding != AudioFormat.ENCODING_PCM_FLOAT
            ) {
                throw IOException("Unsupported decoded PCM encoding: $encoding.")
            }
            val samplesPerChannel = if (encoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
            val buffer = source.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            buffer.position(offset)
            buffer.limit(offset + length)
            while (buffer.remaining() >= samplesPerChannel * channels) {
                var mixed = 0.0
                repeat(channels) {
                    mixed += if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
                        (buffer.float.coerceIn(-1f, 1f) * Short.MAX_VALUE).toDouble()
                    } else {
                        buffer.short.toDouble()
                    }
                }
                writeFrame((mixed / channels).toInt())
            }
        }

        private fun writeFrame(sample: Int) {
            phase += TARGET_SAMPLE_RATE
            while (phase >= sampleRate) {
                if (samplesWritten >= TARGET_SAMPLE_RATE.toLong() * MAX_AUDIO_SECONDS) {
                    throw IOException("Whisper Tiny supports audio up to one hour per file.")
                }
                val value = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                output.write(value and 0xff)
                output.write((value ushr 8) and 0xff)
                samplesWritten++
                phase -= sampleRate
            }
        }

        fun finish() {
            if (finished) return
            val dataLength = samplesWritten * 2
            output.seek(0)
            output.writeBytes("RIFF")
            writeIntLe(output, (36 + dataLength).toInt())
            output.writeBytes("WAVEfmt ")
            writeIntLe(output, 16)
            writeShortLe(output, PCM_FORMAT)
            writeShortLe(output, 1)
            writeIntLe(output, TARGET_SAMPLE_RATE)
            writeIntLe(output, TARGET_SAMPLE_RATE * 2)
            writeShortLe(output, 2)
            writeShortLe(output, 16)
            output.writeBytes("data")
            writeIntLe(output, dataLength.toInt())
            output.fd.sync()
            output.close()
            finished = true
        }

        fun close() {
            if (!finished) output.close()
        }

        private fun readPcmSample(bytes: ByteArray, offset: Int, bits: Int, format: Int): Int {
            if (format == FLOAT_FORMAT) {
                val value = ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).float
                return (value.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt()
            }
            return when (bits) {
                8 -> ((bytes[offset].toInt() and 0xff) - 128) shl 8
                16 -> ((bytes[offset + 1].toInt() shl 8) or (bytes[offset].toInt() and 0xff)).toShort().toInt()
                24 -> {
                    val value = (bytes[offset].toInt() and 0xff) or
                        ((bytes[offset + 1].toInt() and 0xff) shl 8) or
                        (bytes[offset + 2].toInt() shl 16)
                    (value shl 8) shr 16
                }
                32 -> {
                    val value = ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    value shr 16
                }
                else -> throw IOException("Unsupported PCM bit depth: $bits.")
            }
        }
    }

    private fun readFourCc(input: RandomAccessFile): String =
        ByteArray(4).also(input::readFully).toString(Charsets.US_ASCII)

    private fun readIntLe(input: RandomAccessFile): Int {
        val b0 = input.read()
        val b1 = input.read()
        val b2 = input.read()
        val b3 = input.read()
        if (b3 < 0) throw IOException("Unexpected end of WAV header.")
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    private fun readUnsignedShortLe(input: RandomAccessFile): Int {
        val low = input.read()
        val high = input.read()
        if (high < 0) throw IOException("Unexpected end of WAV header.")
        return low or (high shl 8)
    }

    private fun writeIntLe(output: RandomAccessFile, value: Int) {
        repeat(4) { shift -> output.write((value ushr (shift * 8)) and 0xff) }
    }

    private fun writeShortLe(output: RandomAccessFile, value: Int) {
        output.write(value and 0xff)
        output.write((value ushr 8) and 0xff)
    }

    private const val PCM_FORMAT = 1
    private const val FLOAT_FORMAT = 3
    private const val WAV_HEADER_BYTES = 44
    private const val CODEC_TIMEOUT_US = 10_000L
}
