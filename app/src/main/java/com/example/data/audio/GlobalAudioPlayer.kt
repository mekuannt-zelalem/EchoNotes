package com.example.data.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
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
    private var appContext: Context? = null

    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                pause()
            }
        }
    }

    private val _playerState = MutableStateFlow(AudioPlayerState())
    val playerState: StateFlow<AudioPlayerState> = _playerState.asStateFlow()

    fun loadAudio(context: Context, file: File) {
        appContext = context.applicationContext
        audioManager = appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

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
            abandonAudioFocus()
            return
        }

        stopAndRelease()

        appContext = context.applicationContext
        audioManager = appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        try {
            mediaPlayer = MediaPlayer().apply {
                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                setAudioAttributes(attributes)
                isLooping = false

                setDataSource(context.applicationContext, Uri.fromFile(file))
                setOnPreparedListener { mp ->
                    val duration = mp.duration.toLong().coerceAtLeast(0L)
                    mp.isLooping = false
                    _playerState.value = AudioPlayerState(
                        isPlaying = false,
                        currentPositionMs = 0L,
                        durationMs = duration,
                        isReady = true,
                        currentFilePath = file.absolutePath
                    )
                }
                setOnCompletionListener { mp ->
                    // Never restart or loop a finished note automatically.
                    try {
                        mp.isLooping = false
                        mp.seekTo(0)
                    } catch (_: Exception) {}
                    _playerState.value = _playerState.value.copy(
                        isPlaying = false,
                        currentPositionMs = 0L
                    )
                    progressJob?.cancel()
                    abandonAudioFocus()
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
            if (player.isPlaying && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    player.playbackParams = player.playbackParams.setSpeed(speed)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to set playback speed: ${e.message}", e)
                }
            }
        }
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attributes)
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(audioFocusChangeListener)
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not request audio focus: ${e.message}")
            true
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(audioFocusChangeListener)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not abandon audio focus: ${e.message}")
        }
    }

    fun play() {
        mediaPlayer?.let { player ->
            try {
                if (!player.isPlaying) {
                    player.isLooping = false
                    requestAudioFocus()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        try {
                            player.playbackParams = player.playbackParams.setSpeed(currentSpeed)
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to set playback speed: ${e.message}")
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
            abandonAudioFocus()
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
        abandonAudioFocus()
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
            appContext = null
            audioManager = null
            _playerState.value = AudioPlayerState()
        }
    }
}
