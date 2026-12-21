package com.example.data.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

object AudioTrimUtils {
    private const val TAG = "AudioTrimUtils"

    fun trimAudio(inputFile: File, outputFile: File, startTimeMs: Long, endTimeMs: Long): Boolean {
        if (!inputFile.exists()) return false
        val extension = inputFile.extension.lowercase()
        return if (extension == "wav") {
            trimWav(inputFile, outputFile, startTimeMs, endTimeMs)
        } else {
            trimMediaFile(inputFile, outputFile, startTimeMs, endTimeMs)
        }
    }

    private fun trimWav(inputFile: File, outputFile: File, startTimeMs: Long, endTimeMs: Long): Boolean {
        try {
            val bytes = inputFile.readBytes()
            if (bytes.size < 44) return false
            val sampleRate = ByteBuffer.wrap(bytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val channels = ByteBuffer.wrap(bytes, 22, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt()
            val bitsPerSample = ByteBuffer.wrap(bytes, 34, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt()
            val byteRate = sampleRate * channels * (bitsPerSample / 8)

            val startByte = 44 + (startTimeMs * byteRate / 1000L).toInt().coerceAtLeast(0)
            val endByte = 44 + (endTimeMs * byteRate / 1000L).toInt().coerceAtMost(bytes.size - 44)

            if (startByte >= endByte) return false

            val trimmedData = bytes.sliceArray(startByte until endByte)
            val header = bytes.sliceArray(0 until 44).clone()

            val totalDataLen = trimmedData.size + 36
            ByteBuffer.wrap(header, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(totalDataLen)
            ByteBuffer.wrap(header, 40, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(trimmedData.size)

            outputFile.writeBytes(header + trimmedData)
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error trimming WAV: ${e.message}", e)
            return false
        }
    }

    private fun trimMediaFile(inputFile: File, outputFile: File, startTimeMs: Long, endTimeMs: Long): Boolean {
        var extractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        try {
            extractor = MediaExtractor().apply {
                setDataSource(inputFile.absolutePath)
            }
            val trackCount = extractor.trackCount
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = format
                    break
                }
            }

            if (audioTrackIndex == -1 || trackFormat == null) return false

            extractor.selectTrack(audioTrackIndex)

            val startTimeUs = startTimeMs * 1000L
            val endTimeUs = endTimeMs * 1000L

            extractor.seekTo(startTimeUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstTrackIndex = muxer.addTrack(trackFormat)
            muxer.start()

            val maxBufferSize = trackFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            val buffer = ByteBuffer.allocate(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) break

                bufferInfo.presentationTimeUs = extractor.sampleTime
                if (bufferInfo.presentationTimeUs > endTimeUs) break

                if (bufferInfo.presentationTimeUs >= startTimeUs) {
                    bufferInfo.flags = extractor.sampleFlags
                    muxer.writeSampleData(dstTrackIndex, buffer, bufferInfo)
                }

                if (!extractor.advance()) break
            }

            muxer.stop()
            muxer.release()
            extractor.release()
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error trimming media: ${e.message}", e)
            try { muxer?.stop(); muxer?.release() } catch (_: Exception) {}
            try { extractor?.release() } catch (_: Exception) {}
            return false
        }
    }
}
