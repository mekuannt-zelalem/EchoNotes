package com.example.data.speech

import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WhisperAudioDecoderTest {

    @Test
    fun `PcmSamples downmixes 16-bit stereo and decodes signed samples`() {
        val buffer = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putShort(16384) // left 0.5
        buffer.putShort(0) // right 0.0
        buffer.putShort((-32768).toShort()) // left -1.0
        buffer.putShort((-32768).toShort()) // right -1.0

        val mono = PcmSamples.toMono(
            bytes = buffer.array(),
            frameCount = 2,
            channels = 2,
            bitsPerSample = 16,
            floatingPoint = false,
            blockAlign = 4
        )

        assertEquals(0.25f, mono[0], 0.0001f)
        assertEquals(-1.0f, mono[1], 0.0001f)
    }

    @Test
    fun `PcmSamples decodes 8-bit 24-bit 32-bit integer and float PCM`() {
        val pcm8 = byteArrayOf(0, 128.toByte(), 255.toByte())
        val mono8 = PcmSamples.toMono(pcm8, 3, 1, 8, false, 1)
        assertEquals(-1.0f, mono8[0], 0.0001f)
        assertEquals(0.0f, mono8[1], 0.0001f)
        assertEquals(127f / 128f, mono8[2], 0.0001f)

        val pcm24 = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
            .put(byteArrayOf((-1).toByte(), (-1).toByte(), 0x7f)) // +8388607
            .put(byteArrayOf(0, 0, (-128).toByte())) // -8388608
            .array()
        val mono24 = PcmSamples.toMono(pcm24, 2, 1, 24, false, 3)
        assertTrue(mono24[0] > 0.999f)
        assertEquals(-1.0f, mono24[1], 0.0001f)

        val pcm32 = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(Int.MAX_VALUE)
            .putInt(Int.MIN_VALUE)
            .array()
        val mono32 = PcmSamples.toMono(pcm32, 2, 1, 32, false, 4)
        assertTrue(mono32[0] > 0.999f)
        assertEquals(-1.0f, mono32[1], 0.0001f)

        val floatPcm = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putFloat(0.5f)
            .putFloat(Float.NaN)
            .putFloat(Float.POSITIVE_INFINITY)
            .array()
        val monoFloat = PcmSamples.toMono(floatPcm, 3, 1, 32, true, 4)
        assertEquals(0.5f, monoFloat[0], 0.0001f)
        assertEquals(0.0f, monoFloat[1], 0.0001f)
        assertEquals(0.0f, monoFloat[2], 0.0001f)
    }

    @Test
    fun `StreamingMonoResampler preserves 16 kHz audio sample for sample`() {
        val input = FloatArray(20) { it / 20f }
        val resampler = StreamingMonoResampler(16_000, 16_000)
        val output = resampler.process(input) + resampler.finish()
        assertArrayEquals(input, output, 0.000001f)
    }

    @Test
    fun `StreamingMonoResampler downsamples 44_1 kHz to 16 kHz consistently across block boundaries`() {
        val input = FloatArray(44_100) { index ->
            (sin(2.0 * PI * 440.0 * index / 44_100.0) * 0.8).toFloat()
        }
        val oneShot = StreamingMonoResampler(44_100, 16_000).let { it.process(input) + it.finish() }
        val streamed = StreamingMonoResampler(44_100, 16_000)
        val pieces = ArrayList<Float>(16_000)
        var offset = 0
        val blockSizes = intArrayOf(37, 1, 1024, 0, 4096, 17)
        var blockIndex = 0
        while (offset < input.size) {
            val blockSize = minOf(blockSizes[blockIndex % blockSizes.size], input.size - offset)
                .let { if (it == 0) 1 else it }
            pieces += streamed.process(input.copyOfRange(offset, offset + blockSize)).toList()
            offset += blockSize
            blockIndex++
        }
        pieces += streamed.finish().toList()

        assertEquals(16_000, oneShot.size)
        assertArrayEquals(oneShot, pieces.toFloatArray(), 0.000001f)
        assertTrue(oneShot.any { abs(it) > 0.2f })
    }

    @Test
    fun `StreamingMonoResampler upsamples 8 kHz to 16 kHz with correct output length`() {
        val input = FloatArray(100) { index -> (index / 100f) }
        val resampler = StreamingMonoResampler(8_000, 16_000)
        val output = resampler.process(input) + resampler.finish()
        assertEquals(200, output.size)
        assertEquals(input.first(), output.first(), 0.0001f)
        assertTrue(abs(output.last() - input.last()) <= 0.01f)
    }

    @Test
    fun `StreamingMonoResampler finish handles extreme downsampling ratios without overflow`() {
        val resampler = StreamingMonoResampler(192_000, 8_000)
        val input = FloatArray(19_200) { index -> (index % 100).toFloat() / 100f }
        val processed = resampler.process(input)
        val tail = resampler.finish()
        assertEquals(800, processed.size + tail.size)
    }

    @Test
    fun `PcmChunker creates bounded overlapping chunks without duplicating tail`() = runBlocking {
        val chunker = PcmChunker(chunkSamples = 8, overlapSamples = 2)
        val chunks = mutableListOf<WhisperAudioChunk>()
        val input = FloatArray(20) { (it + 1).toFloat() }
        chunker.append(input) { chunks += it }
        chunker.finish { chunks += it }

        assertEquals(3, chunks.size)
        assertEquals(0L, chunks[0].startSample)
        assertEquals(6L, chunks[1].startSample)
        assertEquals(12L, chunks[2].startSample)
        assertArrayEquals(FloatArray(8) { (it + 1).toFloat() }, chunks[0].samples, 0f)
        assertArrayEquals(FloatArray(8) { (it + 7).toFloat() }, chunks[1].samples, 0f)
        assertArrayEquals(FloatArray(8) { (it + 13).toFloat() }, chunks[2].samples, 0f)
        // The final overlap-only tail is not emitted as a duplicate chunk.
        assertTrue(chunks.all { it.samples.size == 8 })
    }

    @Test
    fun `PcmChunker emits short audio once and handles single-sample writes`() = runBlocking {
        val shortChunker = PcmChunker(chunkSamples = 8, overlapSamples = 2)
        val shortChunks = mutableListOf<WhisperAudioChunk>()
        shortChunker.append(FloatArray(5) { it.toFloat() }) { shortChunks += it }
        shortChunker.finish { shortChunks += it }
        assertEquals(1, shortChunks.size)
        assertEquals(5, shortChunks.single().samples.size)

        val exactChunker = PcmChunker(chunkSamples = 8, overlapSamples = 2)
        val exactChunks = mutableListOf<WhisperAudioChunk>()
        exactChunker.append(FloatArray(8) { (it + 1).toFloat() }) { exactChunks += it }
        exactChunker.finish { exactChunks += it }
        assertEquals(1, exactChunks.size)
        assertEquals(8, exactChunks.single().samples.size)

        val streamedChunker = PcmChunker(chunkSamples = 8, overlapSamples = 2)
        val streamedChunks = mutableListOf<WhisperAudioChunk>()
        for (sample in 1..14) {
            streamedChunker.append(floatArrayOf(sample.toFloat())) { streamedChunks += it }
        }
        streamedChunker.finish { streamedChunks += it }
        assertEquals(listOf(0L, 6L), streamedChunks.map { it.startSample })
        assertArrayEquals(FloatArray(8) { (it + 1).toFloat() }, streamedChunks[0].samples, 0f)
        assertArrayEquals(FloatArray(8) { (it + 7).toFloat() }, streamedChunks[1].samples, 0f)
    }

    @Test
    fun `decode decodes 16-bit stereo WAV to 16 kHz mono float chunks and reports progress`() = runBlocking {
        val sampleRate = 8_000
        val frameCount = 8_000
        val pcm = ByteBuffer.allocate(frameCount * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(frameCount) { index ->
            val value = (sin(2.0 * PI * 440.0 * index / sampleRate) * 16_000).roundToInt().toShort()
            pcm.putShort(value)
            pcm.putShort(value)
        }
        val file = File.createTempFile("whisper_decoder_test", ".wav")
        try {
            file.writeBytes(wavFile(sampleRate, channels = 2, bitsPerSample = 16, pcm.array()))
            val chunks = mutableListOf<WhisperAudioChunk>()
            var progress = -1
            val decoder = WhisperAudioDecoder(
                sampleRate = 16_000,
                chunkDurationSeconds = 1,
                overlapDurationSeconds = 0
            )
            decoder.decode(
                file = file,
                onChunk = { chunk, _ -> chunks += chunk },
                onProgress = { progress = it }
            )

            assertEquals(1, chunks.size)
            assertEquals(0L, chunks.single().startSample)
            assertEquals(16_000, chunks.single().samples.size)
            assertTrue(chunks.single().samples.any { abs(it) > 0.2f })
            assertEquals(100, progress)
        } finally {
            file.delete()
        }
    }

    @Test
    fun `decode rejects an empty file`() = runBlocking<Unit> {
        val empty = File.createTempFile("whisper_empty_audio", ".wav")
        try {
            empty.writeBytes(ByteArray(0))
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    WhisperAudioDecoder().decode(empty, { _, _ -> }, {})
                }
            }
        } finally {
            empty.delete()
        }
    }

    @Test
    fun `decode stops with cancellation while streaming blocks`() = runBlocking {
        val sampleRate = 8_000
        val frameCount = 16_000
        val pcm = ByteBuffer.allocate(frameCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(frameCount) { index ->
            pcm.putShort((sin(2.0 * PI * 440.0 * index / sampleRate) * 8_000).roundToInt().toShort())
        }
        val file = File.createTempFile("whisper_cancel_test", ".wav")
        try {
            file.writeBytes(wavFile(sampleRate, channels = 1, bitsPerSample = 16, pcm.array()))
            val chunks = mutableListOf<WhisperAudioChunk>()
            lateinit var decodeJob: Job
            decodeJob = launch {
                WhisperAudioDecoder(
                    sampleRate = 16_000,
                    chunkDurationSeconds = 2,
                    overlapDurationSeconds = 0
                ).decode(
                    file = file,
                    onChunk = { chunk, _ -> chunks += chunk },
                    onProgress = { progress ->
                        if (progress > 0) decodeJob.cancel()
                    }
                )
            }
            decodeJob.join()
            assertTrue(decodeJob.isCancelled)
            assertTrue(chunks.isEmpty())
        } finally {
            file.delete()
        }
    }

    @Test
    fun `decode rejects corrupt truncated and unsupported WAV files`() = runBlocking<Unit> {
        val decoder = WhisperAudioDecoder()
        val corrupt = File.createTempFile("corrupt", ".wav")
        val unsupported = File.createTempFile("unsupported", ".wav")
        val truncated = File.createTempFile("truncated", ".wav")
        try {
            val corruptHeader = ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN)
                .put("RIFF".toByteArray())
                .putInt(20)
                .put("WAVE".toByteArray())
                .put("fmt ".toByteArray())
                .putInt(4) // A WAV format chunk must be at least 16 bytes.
                .putInt(0)
                .array()
            corrupt.writeBytes(corruptHeader)
            assertThrows(IOException::class.java) {
                runBlocking {
                    decoder.decode(corrupt, { _, _ -> }, {})
                }
            }

            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                .put("RIFF".toByteArray())
                .putInt(36)
                .put("WAVE".toByteArray())
                .put("fmt ".toByteArray())
                .putInt(16)
                .putShort(1)
                .putShort(1)
                .putInt(8_000)
                .putInt(16_000)
                .putShort(2)
                .putShort(16)
                .put("data".toByteArray())
                .putInt(16)
                .array()
            // Declared data length is longer than the bytes actually present.
            val badLength = header.copyOf()
            ByteBuffer.wrap(badLength).order(ByteOrder.LITTLE_ENDIAN).putInt(40, 160)
            truncated.writeBytes(badLength)
            assertThrows(IOException::class.java) {
                runBlocking {
                    decoder.decode(truncated, { _, _ -> }, {})
                }
            }

            val badEncoding = ByteBuffer.allocate(48).order(ByteOrder.LITTLE_ENDIAN)
                .put("RIFF".toByteArray())
                .putInt(40)
                .put("WAVE".toByteArray())
                .put("fmt ".toByteArray())
                .putInt(16)
                .putShort(2) // ADPCM is not supported
                .putShort(1)
                .putInt(8_000)
                .putInt(16_000)
                .putShort(2)
                .putShort(16)
                .put("data".toByteArray())
                .putInt(4)
                .putShort(1)
                .putShort(0)
                .array()
            unsupported.writeBytes(badEncoding)
            assertThrows(IOException::class.java) {
                runBlocking {
                    decoder.decode(unsupported, { _, _ -> }, {})
                }
            }
        } finally {
            corrupt.delete()
            truncated.delete()
            unsupported.delete()
        }
    }

    private fun wavFile(sampleRate: Int, channels: Int, bitsPerSample: Int, pcm: ByteArray): ByteArray {
        val blockAlign = channels * bitsPerSample / 8
        val out = ByteArrayOutputStream()
        fun le32(value: Int) {
            out.write(value and 0xff)
            out.write((value shr 8) and 0xff)
            out.write((value shr 16) and 0xff)
            out.write((value shr 24) and 0xff)
        }
        fun le16(value: Int) {
            out.write(value and 0xff)
            out.write((value shr 8) and 0xff)
        }
        out.write("RIFF".toByteArray())
        le32(36 + pcm.size)
        out.write("WAVE".toByteArray())
        out.write("fmt ".toByteArray())
        le32(16)
        le16(1)
        le16(channels)
        le32(sampleRate)
        le32(sampleRate * blockAlign)
        le16(blockAlign)
        le16(bitsPerSample)
        out.write("data".toByteArray())
        le32(pcm.size)
        out.write(pcm)
        return out.toByteArray()
    }
}
