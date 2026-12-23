package com.example.data.audio

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Singleton Audio Player ensuring strictly single-instance audio playback across the entire app.
 * Automatically halts any active audio playback when switching screens, starting recordings,
 * or leaving note views.
 */
object GlobalAudioPlayer {
    private const val TAG = "GlobalAudioPlayer"

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)
    private var currentSpeed: Float = 1.0f

    private val _playerState = MutableStateFlow(AudioPlayerState())
    val playerState: StateFlow<AudioPlayerState> = _playerState.asStateFlow()

    fun loadAudio(context: Context, file: File) {
        if (!file.exists()) {
            stopAndRelease()
            return
        }

        // If the same file is already loaded, pause it and return it to the beginning.
        // Loading a note must never start playback by itself.
        if (_playerState.value.currentFilePath == file.absolutePath && mediaPlayer != null) {
            try {
                mediaPlayer?.pause()
            } catch (_: Exception) {}
            try {
                mediaPlayer?.seekTo(0)
            } catch (_: Exception) {}
            _playerState.value = _playerState.value.copy(
                isPlaying = false,
                currentPositionMs = 0L
            )
            progressJob?.cancel()
            return
        }

        stopAndRelease()

        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(context.applicationContext, Uri.fromFile(file))
                setOnPreparedListener { mp ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        try {
                            mp.playbackParams = mp.playbackParams.setSpeed(currentSpeed)
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to apply initial speed: ${e.message}")
                        }
                    }
                    val duration = mp.duration.toLong().coerceAtLeast(0L)
                    _playerState.value = AudioPlayerState(
                        isPlaying = false,
                        currentPositionMs = 0L,
                        durationMs = duration,
                        isReady = true,
                        currentFilePath = file.absolutePath
                    )
                }
                setOnCompletionListener {
                    _playerState.value = _playerState.value.copy(
                        isPlaying = false,
                        currentPositionMs = 0L
                    )
                    progressJob?.cancel()
                }
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "MediaPlayer error: what=$what, extra=$extra")
                    stopAndRelease()
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load audio: ${e.message}", e)
            stopAndRelease()
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        currentSpeed = speed
        mediaPlayer?.let { player ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    player.playbackParams = player.playbackParams.setSpeed(speed)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to set playback speed: ${e.message}", e)
                }
            }
        }
    }

    fun play() {
        mediaPlayer?.let { player ->
            try {
                if (!player.isPlaying) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        try {
                            player.playbackParams = player.playbackParams.setSpeed(currentSpeed)
                        } catch (e: Exception) {
                            // ignore
                        }
                    }
                    player.start()
                    _playerState.value = _playerState.value.copy(isPlaying = true)
                    startProgressTracker()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to play: ${e.message}", e)
            }
        }
    }

    fun pause() {
        try {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.pause()
                } else {
                    try { player.pause() } catch (_: Exception) {}
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to pause: ${e.message}", e)
        } finally {
            _playerState.value = _playerState.value.copy(isPlaying = false)
            progressJob?.cancel()
        }
    }

    fun togglePlayPause() {
        if (_playerState.value.isPlaying || mediaPlayer?.isPlaying == true) {
            pause()
        } else {
            play()
        }
    }

    fun seekTo(positionMs: Long) {
        mediaPlayer?.let { player ->
            try {
                player.seekTo(positionMs.toInt())
                _playerState.value = _playerState.value.copy(currentPositionMs = positionMs)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to seek: ${e.message}", e)
            }
        }
    }

    private fun startProgressTracker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive && mediaPlayer?.isPlaying == true) {
                try {
                    val current = mediaPlayer?.currentPosition?.toLong() ?: 0L
                    _playerState.value = _playerState.value.copy(currentPositionMs = current)
                } catch (e: Exception) {
                    break
                }
                delay(80)
            }
        }
    }

    /**
     * Halts all audio playback immediately and releases system audio resources.
     * Guaranteed to silence any running audio.
     */
    fun stopAndRelease() {
        progressJob?.cancel()
        progressJob = null
        try {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.reset()
                player.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping player: ${e.message}")
        } finally {
            mediaPlayer = null
            currentSpeed = 1.0f
            _playerState.value = AudioPlayerState()
        }
    }
}
