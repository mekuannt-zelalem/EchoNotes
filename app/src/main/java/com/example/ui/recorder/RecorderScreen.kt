package com.example.ui.recorder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import kotlinx.coroutines.isActive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.audio.GlobalAudioPlayer
import com.example.data.local.preferences.AppAnimationMode
import com.example.ui.components.BottomNavigationBar
import com.example.ui.navigation.Screen
import com.example.util.PermissionResultDispatcher
import com.example.util.findActivity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ui.theme.*

@Composable
fun RecorderScreen(
    viewModel: RecorderViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToDetail: (String) -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentUiState by rememberUpdatedState(uiState)
    val context = LocalContext.current
    val audioFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.uploadAndTranscribe(uri)
    }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionPermanentlyDenied by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMicPermission) permissionPermanentlyDenied = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.completedNoteId) {
        uiState.completedNoteId?.let { noteId ->
            onNavigateToDetail(noteId)
        }
    }

    val exitRecorder: () -> Unit = {
        GlobalAudioPlayer.stopAndRelease()
        when (uiState.state) {
            RecordingState.RECORDING,
            RecordingState.PAUSED -> viewModel.finishRecording()
            RecordingState.CONNECTING,
            RecordingState.COUNTDOWN -> {
                viewModel.cancelRecording()
                onNavigateBack()
            }
            RecordingState.PROCESSING -> Unit
            else -> onNavigateBack()
        }
    }

    DisposableEffect(Unit) {
        GlobalAudioPlayer.stopAndRelease()
        onDispose {
            if (currentUiState.completedNoteId == null) {
                GlobalAudioPlayer.stopAndRelease()
            }
            when (currentUiState.state) {
                RecordingState.RECORDING,
                RecordingState.PAUSED -> viewModel.finishRecording()
                RecordingState.CONNECTING,
                RecordingState.COUNTDOWN -> viewModel.cancelRecording()
                else -> Unit
            }
        }
    }

    BackHandler {
        exitRecorder()
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(StitchBackground),
        containerColor = StitchBackground,
        bottomBar = {
            BottomNavigationBar(
                currentRoute = Screen.Recorder.route,
                onNavigate = onNavigate
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(StitchBackground)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Bar: Close, Title "Live Recording", MIC ON badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = exitRecorder,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(StitchSurface)
                            .border(1.dp, StitchCardOutline, CircleShape)
                            .testTag("recorder_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close recording",
                            tint = StitchTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = "Live Recording",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = StitchTextPrimary,
                        letterSpacing = (-0.01).sp
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0E293D),
                        border = BorderStroke(1.dp, Color(0xFF0284C7).copy(alpha = 0.4f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(StitchCyan)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "MIC ON",
                                fontSize = 11.sp,
                                color = Color(0xFFBAE6FD),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Segmented mode switcher for live, cloud batch, or local Whisper transcription.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(StitchSurface)
                        .border(1.dp, StitchCardOutline, RoundedCornerShape(24.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RecorderModeOption(
                        label = "Live",
                        icon = Icons.Default.Subtitles,
                        selected = uiState.transcriptionMode == TranscriptionMode.LIVE_STREAMING,
                        enabled = uiState.state == RecordingState.IDLE,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.setTranscriptionMode(TranscriptionMode.LIVE_STREAMING) }
                    )
                    RecorderModeOption(
                        label = "Accurate STT",
                        icon = Icons.Default.GraphicEq,
                        selected = uiState.transcriptionMode == TranscriptionMode.ACCURATE_STT,
                        enabled = uiState.state == RecordingState.IDLE,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.setTranscriptionMode(TranscriptionMode.ACCURATE_STT) }
                    )
                    RecorderModeOption(
                        label = "Whisper",
                        icon = Icons.Default.AutoAwesome,
                        selected = uiState.transcriptionMode == TranscriptionMode.OFFLINE_WHISPER,
                        enabled = uiState.state == RecordingState.IDLE,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.setTranscriptionMode(TranscriptionMode.OFFLINE_WHISPER) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Compact Category Selector Chips
                val categories = listOf("Meetings", "Ideas", "Tasks", "Personal")
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(categories) { cat ->
                        val isSelected = uiState.selectedCategory == cat
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSelected) WavelogsAccentOrange else StitchSurface,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) WavelogsAccentOrange else StitchCardOutline
                            ),
                            modifier = Modifier
                                .clickable { viewModel.setCategory(cat) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = cat,
                                    fontSize = 13.sp,
                                    color = if (isSelected) Color.White else StitchTextSecondary,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Explicit transcription language selector
                val languageOptions = listOf(
                    "auto" to "Auto",
                    "am" to "Amharic",
                    "en" to "English"
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(languageOptions) { (languageCode, languageName) ->
                        val isSelected = uiState.subtitleLanguage == languageCode
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (isSelected) StitchCyanContainer else StitchSurface,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) StitchCyan.copy(alpha = 0.55f) else StitchCardOutline
                            ),
                            modifier = Modifier.clickable {
                                viewModel.setSubtitleLanguage(languageCode)
                            }
                        ) {
                            Text(
                                text = languageName,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) StitchCyan else StitchTextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = StitchSurface,
                    border = BorderStroke(1.dp, StitchCardOutline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = uiState.state == RecordingState.IDLE) {
                            audioFilePicker.launch(
                                arrayOf(
                                    "audio/*",
                                    "video/mp4",
                                    "application/ogg",
                                    "application/x-flac"
                                )
                            )
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.UploadFile,
                            contentDescription = null,
                            tint = WavelogsAccentOrange,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Upload voice file & transcribe",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = StitchTextPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Centerpiece Elevated Waveform & Timer Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = StitchSurface),
                    border = BorderStroke(1.dp, StitchCardOutline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Status Pill (color reflects the current recording state)
                        val statusAccent = when (uiState.state) {
                            RecordingState.IDLE -> StitchGreen
                            RecordingState.RECORDING -> StitchRed
                            RecordingState.PAUSED,
                            RecordingState.COUNTDOWN,
                            RecordingState.CONNECTING -> WavelogsAccentOrange
                            RecordingState.PROCESSING -> StitchCyan
                        }
                        val statusLabel = when (uiState.state) {
                            RecordingState.IDLE -> "READY"
                            RecordingState.COUNTDOWN -> "STARTING"
                            RecordingState.CONNECTING -> "CONNECTING"
                            RecordingState.RECORDING -> "RECORDING"
                            RecordingState.PAUSED -> "PAUSED"
                            RecordingState.PROCESSING -> "SAVING"
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = statusAccent.copy(alpha = if (ThemeManager.isDarkTheme) 0.16f else 0.12f),
                            border = BorderStroke(1.dp, statusAccent.copy(alpha = 0.35f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(statusAccent)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = statusLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = statusAccent,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val minutes = uiState.durationSeconds / 60
                        val seconds = uiState.durationSeconds % 60
                        Text(
                            text = String.format("%02d:%02d", minutes, seconds),
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = StitchTextPrimary,
                            letterSpacing = (-0.02).sp
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = "48 kHz Â· 24-bit Lossless",
                            fontSize = 12.sp,
                            color = StitchTextSecondary
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        StitchSineWaveform(
                            isRecording = uiState.state == RecordingState.RECORDING,
                            isPaused = uiState.state == RecordingState.PAUSED,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Transcription / Mode Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = StitchSurface),
                    border = BorderStroke(1.dp, StitchCardOutline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = WavelogsAccentOrange,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = when (uiState.transcriptionMode) {
                                        TranscriptionMode.LIVE_STREAMING -> "LIVE TRANSCRIPTION"
                                        TranscriptionMode.ACCURATE_STT -> "ACCURATE STT MODE"
                                        TranscriptionMode.OFFLINE_WHISPER -> "OFFLINE WHISPER"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StitchTextSecondary,
                                    letterSpacing = 0.8.sp
                                )
                            }
                            Text(
                                text = when (uiState.transcriptionMode) {
                                    TranscriptionMode.LIVE_STREAMING -> "Live"
                                    TranscriptionMode.ACCURATE_STT -> "Accurate"
                                    TranscriptionMode.OFFLINE_WHISPER -> "On device"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = StitchCyan
                            )
                        }

                        Text(
                            text = when {
                                uiState.transcriptionMode == TranscriptionMode.OFFLINE_WHISPER ->
                                    if (uiState.offlineWhisperModelInstalled) {
                                        "${uiState.offlineWhisperModelName} is ready. Audio stays on this device; transcription starts after you save."
                                    } else {
                                        "${uiState.offlineWhisperModelName} is not installed. Download a model in Settings > Offline voice models."
                                    }
                                uiState.currentCaption.isNotBlank() -> uiState.currentCaption
                                uiState.liveTranscript.isNotBlank() -> uiState.liveTranscript
                                uiState.partialTranscript.isNotBlank() -> uiState.partialTranscript
                                uiState.state == RecordingState.PAUSED -> "Recording paused."
                                uiState.state == RecordingState.RECORDING &&
                                    uiState.transcriptionMode == TranscriptionMode.LIVE_STREAMING ->
                                        if (uiState.statusMessage.isNotBlank()) uiState.statusMessage
                                        else "Starting live speech recognition..."
                                uiState.state == RecordingState.RECORDING ->
                                    "Recording in Accurate STT mode. Transcription will run after you finish."
                                uiState.transcriptionMode == TranscriptionMode.LIVE_STREAMING ->
                                    "Tap the microphone to start live captions."
                                else -> "Multi-pass acoustic model buffers audio locally for maximum punctuation and speaker accuracy."
                            },
                            fontSize = 14.sp,
                            color = StitchTextPrimary,
                            lineHeight = 20.sp
                        )

                        if (uiState.transcriptionMode == TranscriptionMode.OFFLINE_WHISPER &&
                            !uiState.offlineWhisperModelInstalled &&
                            uiState.state == RecordingState.IDLE
                        ) {
                            OutlinedButton(
                                onClick = { onNavigate(Screen.OfflineVoiceModels.route) },
                                modifier = Modifier.testTag("open_offline_voice_models_button"),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text(
                                    text = "Open Offline Voice Models",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WavelogsAccentOrange
                                )
                            }
                        }

                        if (uiState.transcriptionMode == TranscriptionMode.OFFLINE_WHISPER &&
                            uiState.state == RecordingState.IDLE &&
                            uiState.statusMessage.isNotBlank() &&
                            uiState.statusMessage != "Ready"
                        ) {
                            Text(
                                text = uiState.statusMessage,
                                fontSize = 12.sp,
                                color = StitchTextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Jarvis Mic Control with Rotating Arc Rings & Halo
                JarvisMicButton(
                    isRecording = uiState.state == RecordingState.RECORDING,
                    isPaused = uiState.state == RecordingState.PAUSED,
                    onClick = {
                        when (uiState.state) {
                            RecordingState.IDLE -> viewModel.startRecording()
                            RecordingState.RECORDING -> viewModel.pauseRecording()
                            RecordingState.PAUSED -> viewModel.resumeRecording()
                            else -> Unit
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = when (uiState.state) {
                        RecordingState.IDLE -> "Tap to Start Recording"
                        RecordingState.CONNECTING -> "Connecting..."
                        RecordingState.RECORDING -> if (
                            uiState.transcriptionMode == TranscriptionMode.OFFLINE_WHISPER
                        ) "Recording · Offline Whisper" else {
                            if (uiState.partialTranscript.isNotBlank()) "Captions updating · Listening"
                            else if (uiState.currentCaption.isNotBlank()) "Speech detected · Listening"
                            else "Recording · Listening for speech"
                        }
                        RecordingState.PAUSED -> "Recording Paused"
                        RecordingState.PROCESSING -> "Saving Recording..."
                        RecordingState.COUNTDOWN -> "Starting in ${uiState.countdownRemaining}s..."
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StitchTextPrimary
                )

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = "Tap to pause · Hold or double-tap to stop",
                    fontSize = 12.sp,
                    color = StitchTextSecondary
                )

                if (uiState.state == RecordingState.PROCESSING) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { uiState.savingProgress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = WavelogsAccentOrange,
                            trackColor = StitchSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uiState.statusMessage.ifBlank { "Saving voice note..." },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = StitchTextSecondary
                            )
                            Text(
                                text = "${uiState.savingProgress}%",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = WavelogsAccentOrange
                            )
                        }
                    }
                }

                if (uiState.state == RecordingState.RECORDING || uiState.state == RecordingState.PAUSED) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { viewModel.finishRecording() },
                        colors = ButtonDefaults.buttonColors(containerColor = WavelogsAccentOrange),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.5f)
                            .height(44.dp)
                            .testTag("finish_recording_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Finish & Save",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(40.dp))
            }
        }
    }
}

@Composable
private fun RecorderModeOption(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) StitchSurfaceVariant else Color.Transparent,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) WavelogsAccentOrange else StitchTextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) StitchTextPrimary else StitchTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StitchSineWaveform(
    isRecording: Boolean,
    isPaused: Boolean,
    modifier: Modifier = Modifier
) {
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isRecording, isPaused) {
        if (isRecording && !isPaused) {
            val startTime = System.currentTimeMillis()
            val initialPhase = phase
            while (isActive) {
                withFrameNanos {
                    val elapsed = (System.currentTimeMillis() - startTime) / 1000f
                    phase = (initialPhase + elapsed * 5.2f) % (2f * Math.PI.toFloat())
                }
            }
        }
    }

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val midY = height / 2f
        val path = androidx.compose.ui.graphics.Path()

        path.moveTo(0f, midY)
        val step = 4f
        var x = 0f
        while (x <= width) {
            val norm = x / width
            val envelope = kotlin.math.sin(norm * Math.PI.toFloat())
            val amp = if (isPaused || !isRecording) 4f else 24f * envelope * (0.55f + 0.45f * kotlin.math.sin(norm * 10f - phase * 0.6f))
            val y = midY + kotlin.math.sin(x * 0.11f + phase) * amp
            path.lineTo(x, y)
            x += step
        }

        drawPath(
            path = path,
            color = WavelogsAccentOrange,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 2.75.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round
            )
        )
    }
}

@Composable
private fun JarvisMicButton(
    isRecording: Boolean,
    isPaused: Boolean,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "jarvis")
    val rotationCw by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotationCw"
    )
    val rotationCcw by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(4500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotationCcw"
    )
    val haloScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloScale"
    )

    Box(
        modifier = Modifier
            .size(112.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isRecording) {
            // Luminous Orange Gradient Ambient Glow Halo
            Box(
                modifier = Modifier
                    .size(104.dp * haloScale)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(WavelogsAccentOrange.copy(alpha = 0.52f), WavelogsAccentOrange.copy(alpha = 0.28f), Color.Transparent)
                        )
                    )
            )
            // Outer Rotating Segmented Orange Gradient Arc Ring (CW)
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(rotationZ = rotationCw)
            ) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(Color(0xFFFF8A50), WavelogsAccentOrange, Color(0xFFB02F00), Color(0xFFFF8A50))
                    ),
                    radius = size.minDimension / 2f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 2.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                )
            }
            // Inner Counter-Rotating Orange Gradient Arc Ring (CCW)
            Canvas(
                modifier = Modifier
                    .size(90.dp)
                    .graphicsLayer(rotationZ = rotationCcw)
            ) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(Color(0xFFFFB5A0), WavelogsAccentOrange, Color(0xFFFF8A50), Color(0xFFFFB5A0))
                    ),
                    radius = size.minDimension / 2f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 1.75.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                )
            }
        }

        // Main Mic Button
        Box(
            modifier = Modifier
                .size(78.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFFFF8A50), WavelogsAccentOrange, Color(0xFFB02F00))
                    )
                )
                .border(1.dp, Color(0xFFFFB5A0).copy(alpha = 0.7f), CircleShape)
                .clickable(onClick = onClick)
                .testTag("record_mic_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when {
                    isRecording -> Icons.Default.Pause
                    isPaused -> Icons.Default.PlayArrow
                    else -> Icons.Default.Mic
                },
                contentDescription = "Toggle Recording",
                tint = Color.White,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}


