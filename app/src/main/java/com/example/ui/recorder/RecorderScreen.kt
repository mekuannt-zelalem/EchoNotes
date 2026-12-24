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
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.preferences.AppAnimationMode
import com.example.util.PermissionResultDispatcher
import com.example.util.findActivity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.audio.GlobalAudioPlayer
import com.example.ui.theme.StitchBackground
import com.example.ui.theme.StitchCardOutline
import com.example.ui.theme.StitchCyan
import com.example.ui.theme.StitchCyanContainer
import com.example.ui.theme.StitchGreen
import com.example.ui.theme.StitchPurple
import com.example.ui.theme.StitchPurpleContainer
import com.example.ui.theme.StitchPurpleText
import com.example.ui.theme.StitchRed
import com.example.ui.theme.StitchRedContainer
import com.example.ui.theme.StitchSurface
import com.example.ui.theme.StitchSurfaceVariant
import com.example.ui.theme.StitchTextMuted
import com.example.ui.theme.StitchTextPrimary
import com.example.ui.theme.StitchTextSecondary
import com.example.ui.theme.LocalPerformanceAppearance
import com.example.ui.theme.WavelogsAccentOrange
import com.example.ui.theme.stitchPrimaryButtonColor

@Composable
fun RecorderScreen(
    viewModel: RecorderViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToDetail: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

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

    val audioUploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let(viewModel::uploadAndTranscribe)
    }

    LaunchedEffect(uiState.completedNoteId) {
        uiState.completedNoteId?.let { noteId ->
            onNavigateToDetail(noteId)
        }
    }

    DisposableEffect(Unit) {
        // Enforce total silence from previous notes / players
        GlobalAudioPlayer.stopAndRelease()
        onDispose {
            if (uiState.completedNoteId == null) {
                GlobalAudioPlayer.stopAndRelease()
            }
            if (uiState.state == RecordingState.CONNECTING ||
                uiState.state == RecordingState.RECORDING ||
                uiState.state == RecordingState.PAUSED
            ) {
                viewModel.cancelRecording()
            }
        }
    }

    BackHandler {
        GlobalAudioPlayer.stopAndRelease()
        viewModel.cancelRecording()
        onNavigateBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StitchBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header: Close control, recording state, and microphone status.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = {
                        GlobalAudioPlayer.stopAndRelease()
                        viewModel.cancelRecording()
                        onNavigateBack()
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(StitchSurface)
                        .testTag("recorder_back_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel",
                        tint = StitchTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "LIVE RECORDING",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = StitchTextPrimary,
                        letterSpacing = 1.sp
                    )
                }

                if (uiState.state == RecordingState.RECORDING) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StitchSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(StitchGreen)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "MIC ON",
                                fontSize = 11.sp,
                                color = StitchTextSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            if (uiState.state == RecordingState.IDLE) {
                Button(
                    onClick = { audioUploadLauncher.launch(arrayOf("audio/*", "video/*")) },
                    colors = ButtonDefaults.buttonColors(containerColor = StitchSurfaceVariant)
                ) {
                    Text("Upload audio to transcribe & translate", color = StitchTextPrimary)
                }
                Text(
                    text = "Large files supported up to 2 GB",
                    fontSize = 10.sp,
                    color = StitchTextMuted
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (!hasMicPermission && uiState.state == RecordingState.IDLE) {
                Spacer(modifier = Modifier.height(40.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (permissionPermanentlyDenied) {
                        Text(
                            text = "Microphone permission was denied. Enable it in app settings.",
                            fontSize = 12.sp,
                            color = StitchTextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            }
                        ) {
                            Text("Open app settings", color = StitchCyan)
                        }
                    } else {
                        Button(
                            onClick = {
                                val activity = context.findActivity()
                                if (activity != null) {
                                    // Fixed request code: FragmentActivity rejects the
                                    // random 32-bit codes used by the Activity Result API.
                                    PermissionResultDispatcher.register(
                                        PermissionResultDispatcher.RECORD_AUDIO_REQUEST_CODE
                                    ) { granted ->
                                        hasMicPermission = granted
                                        if (!granted) {
                                            permissionPermanentlyDenied =
                                                !ActivityCompat.shouldShowRequestPermissionRationale(
                                                    activity,
                                                    Manifest.permission.RECORD_AUDIO
                                                )
                                        }
                                    }
                                    ActivityCompat.requestPermissions(
                                        activity,
                                        arrayOf(Manifest.permission.RECORD_AUDIO),
                                        PermissionResultDispatcher.RECORD_AUDIO_REQUEST_CODE
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StitchPurple)
                        ) {
                            Text("Grant Microphone Access")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))

                // Transcription Mode Selector (Google Stitch segmented pill)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(StitchSurface)
                        .border(1.dp, StitchCardOutline, RoundedCornerShape(20.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isLive = uiState.transcriptionMode == TranscriptionMode.LIVE_STREAMING
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isLive) StitchPurple else Color.Transparent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = uiState.state == RecordingState.IDLE) {
                                viewModel.setTranscriptionMode(TranscriptionMode.LIVE_STREAMING)
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "⚡ Live Captions",
                                fontSize = 11.sp,
                                fontWeight = if (isLive) FontWeight.Bold else FontWeight.Medium,
                                color = if (isLive) Color.White else StitchTextSecondary
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (!isLive) StitchCyanContainer else Color.Transparent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = uiState.state == RecordingState.IDLE) {
                                viewModel.setTranscriptionMode(TranscriptionMode.ACCURATE_STT)
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "🎯 Accurate STT",
                                fontSize = 11.sp,
                                fontWeight = if (!isLive) FontWeight.Bold else FontWeight.Medium,
                                color = if (!isLive) StitchCyan else StitchTextSecondary
                            )
                        }
                    }
                }

                if (uiState.state == RecordingState.IDLE) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(StitchSurface)
                            .border(1.dp, StitchCardOutline, RoundedCornerShape(16.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(0 to "Off", 3 to "3s", 5 to "5s", 10 to "10s").forEach { (seconds, label) ->
                            val selected = uiState.countdownSeconds == seconds
                            Text(
                                text = label,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) StitchPurple else Color.Transparent)
                                    .clickable { viewModel.setCountdown(seconds) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else StitchTextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (uiState.transcriptionMode == TranscriptionMode.LIVE_STREAMING) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        val engineName = when (uiState.liveCaptionProvider) {
                            "deepgram" -> "Deepgram"
                            "android" -> "Android"
                            else -> "Gemini"
                        }
                        item {
                            Text("$engineName · Spoken language:", fontSize = 11.sp, color = StitchTextMuted)
                        }
                        items(listOf("auto" to "Auto", "en" to "English", "am" to "Amharic", "om" to "Afaan Oromo")) { (code, label) ->
                            val selected = uiState.subtitleLanguage == code
                            Text(
                                text = label,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) StitchPurpleContainer else StitchSurface)
                                    .clickable { viewModel.setSubtitleLanguage(code) }
                                    .padding(horizontal = 9.dp, vertical = 7.dp),
                                fontSize = 11.sp,
                                color = if (selected) StitchPurpleText else StitchTextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        item {
                            Text("Caption output:", fontSize = 11.sp, color = StitchTextMuted)
                        }
                        items(listOf("original" to "Original", "en" to "English", "am" to "Amharic", "om" to "Afaan Oromo")) { (code, label) ->
                            val selected = if (code == "original") {
                                !uiState.translationEnabled
                            } else {
                                uiState.translationEnabled && uiState.translationLanguage == code
                            }
                            Text(
                                text = if (selected) "✓ $label" else label,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) StitchCyanContainer else StitchSurface)
                                    .clickable {
                                        if (code == "original") {
                                            viewModel.setLiveTranslation(false, uiState.translationLanguage)
                                        } else {
                                            viewModel.setLiveTranslation(true, code)
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                fontSize = 11.sp,
                                color = if (selected) StitchCyan else StitchTextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                    Text(
                        text = if (uiState.translationEnabled) {
                            "Translated captions may arrive slightly after speech. Choose Original for verbatim, fastest captions."
                        } else {
                            "Original shows the recognized words without translation."
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, top = 3.dp),
                        fontSize = 10.sp,
                        color = StitchTextMuted,
                        maxLines = 2
                    )
                }

                // Category selector pills
                val categories = listOf("Meetings", "Ideas", "Tasks", "Personal")
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    items(categories) { cat ->
                        val isSelected = uiState.selectedCategory == cat
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSelected) StitchPurple else StitchSurface,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isSelected) StitchPurple else StitchCardOutline
                            ),
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .clickable { viewModel.setCategory(cat) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = cat,
                                    fontSize = 11.sp,
                                    color = if (isSelected) Color.White else StitchTextSecondary,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                if (uiState.transcriptionMode == TranscriptionMode.LIVE_STREAMING) {
                    Text(
                        text = "Voice commands: \"tag this as Ideas\" • \"remind me tomorrow at 9\"",
                        modifier = Modifier.padding(top = 4.dp),
                        fontSize = 11.sp,
                        color = StitchTextMuted
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // The recording duration is tracked in whole seconds.
                val minutes = uiState.durationSeconds / 60
                val seconds = uiState.durationSeconds % 60
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = StitchTextPrimary)) {
                            append(String.format("%02d:%02d", minutes, seconds))
                        }
                    },
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Status pill
                if (uiState.state != RecordingState.IDLE) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StitchRedContainer,
                        border = androidx.compose.foundation.BorderStroke(1.dp, StitchRed.copy(alpha = 0.3f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(StitchRed)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    uiState.state == RecordingState.CONNECTING -> "CONNECTING"
                                    uiState.state == RecordingState.RECORDING -> "RECORDING"
                                    uiState.state == RecordingState.PAUSED -> "PAUSED"
                                    else -> "SAVING"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = StitchRed,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Animated audio waveform prominently displayed during recording session
                StitchWaveformCanvas(
                    amplitudes = uiState.amplitudes,
                    isRecording = uiState.state == RecordingState.RECORDING,
                    isPaused = uiState.state == RecordingState.PAUSED,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("-48 dB", fontSize = 11.sp, color = StitchTextMuted)
                    Text("LIVE AUDIO AMPLITUDE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = WavelogsAccentOrange)
                    Text("0 dB", fontSize = 11.sp, color = StitchTextMuted)
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Middle Content Card: Live Stream vs Accurate STT
                if (uiState.transcriptionMode == TranscriptionMode.LIVE_STREAMING) {
                    // Live Speech-to-Text Stream Card
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 260.dp, max = 340.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = StitchSurface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp)
                        ) {
                            // Header: Sparkle, "Live Speech-to-Text Stream", "EN-US", "Real Mic"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(StitchPurpleContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = StitchPurpleText,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Live Subtitles",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchTextPrimary
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = StitchSurfaceVariant
                                    ) {
                                        Text(
                                            text = "LIVE",
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                            fontSize = 10.sp,
                                            color = StitchCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = StitchPurpleContainer,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    StitchPurple.copy(alpha = 0.4f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "LIVE CAPTION",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchCyan,
                                        letterSpacing = 0.8.sp
                                    )
                                    Text(
                                        text = when {
                                            uiState.statusMessage.startsWith("Detecting spoken language") ->
                                                "Detecting language: English uses Deepgram; Amharic uses Gemini"
                                            uiState.statusMessage.startsWith("Using the on-device") ->
                                                "Real-time Android speech recognition"
                                            uiState.liveCaptionProvider == "deepgram" ->
                                                "Streaming live with Deepgram"
                                            uiState.liveCaptionProvider == "android" ->
                                                "Listening with Android on-device speech recognition"
                                            else -> "Gemini transcribes short audio segments"
                                        },
                                        fontSize = 10.sp,
                                        color = StitchTextMuted
                                    )
                                    val hasCaptionText = uiState.currentCaption.isNotBlank() ||
                                        uiState.partialTranscript.isNotBlank()
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            val visibleCaption = if (uiState.translationEnabled) {
                                                uiState.translatedCurrentCaption.ifBlank {
                                                    uiState.currentCaption
                                                }
                                            } else {
                                                uiState.currentCaption
                                            }
                                            if (visibleCaption.isNotBlank()) {
                                                Text(
                                                    text = visibleCaption,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    fontSize = 20.sp,
                                                    color = if (uiState.translationEnabled) StitchCyan else StitchTextPrimary,
                                                    fontWeight = FontWeight.Medium,
                                                    lineHeight = 26.sp,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 4
                                                )
                                            } else if (uiState.translationEnabled && uiState.currentCaption.isNotBlank()) {
                                                Text(
                                                    text = "Translating to ${uiState.translationLanguage.uppercase()}…",
                                                    modifier = Modifier.fillMaxWidth(),
                                                    fontSize = 14.sp,
                                                    color = StitchTextMuted,
                                                    textAlign = TextAlign.Center
                                                )
                                            } else {
                                                Text(
                                                    text = "Speak to display captions here...",
                                                    modifier = Modifier.fillMaxWidth(),
                                                    fontSize = 14.sp,
                                                    color = StitchTextMuted,
                                                    lineHeight = 20.sp,
                                                    textAlign = TextAlign.Center
                                                )
                                            }

                                        }
                                    }
                                    if (hasCaptionText && uiState.statusMessage.isNotBlank()) {
                                        Text(
                                            text = uiState.statusMessage,
                                            fontSize = 10.sp,
                                            color = StitchTextMuted,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                        }
                    }
                } else {
                    // Accurate Speech-to-Text Card (Focused on clean recording & post-transcription)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 300.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = StitchSurface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(StitchCyanContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = null,
                                    tint = StitchCyan,
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = "Accurate Speech-to-Text Mode",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = StitchTextPrimary
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = "Capturing pristine audio without live streaming artifacts. Complete transcription and AI executive summary will generate with high accuracy when you tap Finish.",
                                fontSize = 12.sp,
                                color = StitchTextSecondary,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = StitchSurfaceVariant,
                                border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(StitchGreen)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "High-Precision Pipeline Active",
                                        fontSize = 11.sp,
                                        color = StitchTextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

            }
            }

            // Dock the recording actions outside the scrolling content.
            Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Discard
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = {
                                GlobalAudioPlayer.stopAndRelease()
                                viewModel.cancelRecording()
                                onNavigateBack()
                            },
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(StitchSurface)
                                .border(1.dp, StitchCardOutline, CircleShape)
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Discard", tint = StitchTextPrimary)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Discard", fontSize = 11.sp, color = StitchTextMuted)
                    }

                    // Pause / Resume with glowing aura ring
                    val actionButtonColor = stitchPrimaryButtonColor()
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(actionButtonColor.copy(alpha = 0.2f))
                                .border(2.dp, actionButtonColor, CircleShape)
                                .clickable(
                                    enabled = uiState.state == RecordingState.IDLE ||
                                        uiState.state == RecordingState.RECORDING ||
                                        uiState.state == RecordingState.PAUSED
                                ) {
                                    when (uiState.state) {
                                        RecordingState.IDLE -> viewModel.startRecording()
                                        RecordingState.RECORDING -> viewModel.pauseRecording()
                                        RecordingState.PAUSED -> viewModel.resumeRecording()
                                        else -> Unit
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(actionButtonColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (uiState.state) {
                                        RecordingState.IDLE, RecordingState.COUNTDOWN -> Icons.Default.Mic
                                        RecordingState.RECORDING -> Icons.Default.Pause
                                        else -> Icons.Default.PlayArrow
                                    },
                                    contentDescription = "Toggle pause",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when (uiState.state) {
                                RecordingState.IDLE, RecordingState.COUNTDOWN -> "Start"
                                RecordingState.CONNECTING -> "Connecting"
                                RecordingState.RECORDING -> "Pause"
                                RecordingState.PAUSED -> "Resume"
                                RecordingState.PROCESSING -> "Saving"
                            },
                            fontSize = 11.sp,
                            color = StitchTextMuted
                        )
                    }

                    // Finish pill button matching Record Note button
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val isFinishEnabled = (uiState.state == RecordingState.RECORDING ||
                            uiState.state == RecordingState.PAUSED) &&
                            !uiState.statusMessage.startsWith("Saving")
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(28.dp))
                                .background(
                                    WavelogsAccentOrange.copy(alpha = if (isFinishEnabled) 1f else 0.5f)
                                )
                                .clickable(enabled = isFinishEnabled) {
                                    viewModel.finishRecording()
                                }
                                .testTag("finish_recording_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 26.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Finish",
                                    modifier = Modifier.size(20.dp),
                                    tint = Color.White
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Finish",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Color.White
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Save & AI", fontSize = 11.sp, color = StitchTextMuted)
                    }
                }
        }

        uiState.pendingRecording?.let { pending ->
            if (uiState.state == RecordingState.IDLE) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = {},
                    title = { Text("Recover interrupted recording?") },
                    text = {
                        Text(
                            text = "EchoNotes found an unfinished ${pending.category.lowercase()} recording. " +
                                "Recover it and continue transcription, or discard the incomplete audio."
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = viewModel::recoverInterruptedRecording,
                            enabled = !uiState.statusMessage.startsWith("Recovering"),
                            colors = ButtonDefaults.buttonColors(containerColor = StitchPurple)
                        ) {
                            Text("Recover", color = Color.White)
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = viewModel::discardInterruptedRecording,
                            enabled = !uiState.statusMessage.startsWith("Recovering")
                        ) {
                            Text("Discard", color = StitchTextSecondary)
                        }
                    },
                    containerColor = StitchSurface
                )
            }
        }

        // Processing overlay if synthesizing AI analysis
        if (uiState.state == RecordingState.PROCESSING) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp)
                ) {
                    CircularProgressIndicator(
                        color = StitchCyan,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(52.dp)
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "Voice Intelligence Synthesis",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = StitchTextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = uiState.statusMessage,
                        fontSize = 13.sp,
                        color = StitchTextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Countdown overlay
        if (uiState.state == RecordingState.COUNTDOWN) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Get Ready...",
                        fontSize = 20.sp,
                        color = StitchTextSecondary,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .size(140.dp)
                            .clip(CircleShape)
                            .background(StitchPurpleContainer)
                            .border(4.dp, StitchPurple, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${uiState.countdownRemaining}",
                            fontSize = 64.sp,
                            fontWeight = FontWeight.Bold,
                            color = StitchPurpleText
                        )
                    }
                    Spacer(modifier = Modifier.height(32.dp))
                    Button(
                        onClick = { viewModel.cancelCountdown() },
                        colors = ButtonDefaults.buttonColors(containerColor = StitchRedContainer)
                    ) {
                        Text("Cancel", color = StitchRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StitchWaveformCanvas(
    amplitudes: List<Float>,
    isRecording: Boolean,
    isPaused: Boolean,
    modifier: Modifier = Modifier
) {
    val animationMode = LocalPerformanceAppearance.current.effectiveAnimationMode
    val pulse = if (animationMode == AppAnimationMode.OFF || isPaused || !isRecording) {
        1f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "pulse")
        val animatedPulse by infiniteTransition.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    (900 * animationMode.durationScale).toInt(),
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseScale"
        )
        animatedPulse
    }

    val primaryOrange = WavelogsAccentOrange
    val coralOrange = Color(0xFFFF7043)
    val lightCoral = Color(0xFFFFAB91)
    val pausedOrange = WavelogsAccentOrange.copy(alpha = 0.45f)
    val inactiveColor = Color(0xFFEEEEEE)

    Canvas(modifier = modifier) {
        val totalBars = 36
        val barWidth = 4.dp.toPx()
        val spacing = (size.width - (totalBars * barWidth)) / (totalBars - 1).coerceAtLeast(1)
        val centerY = size.height / 2f

        for (i in 0 until totalBars) {
            val rawAmp = if (amplitudes.isNotEmpty()) {
                val idx = (amplitudes.size - 1) - (totalBars - 1 - i)
                if (idx in amplitudes.indices) amplitudes[idx] else 0.15f
            } else {
                if (isRecording) 0.25f else 0.12f
            }

            val amp = if (isPaused) rawAmp * 0.7f else rawAmp
            val dynamicHeight = (amp * (size.height * 0.9f) * pulse).coerceIn(8f, size.height * 0.95f)
            val x = i * (barWidth + spacing)
            val top = centerY - dynamicHeight / 2f

            val barBrush = when {
                isPaused -> Brush.verticalGradient(
                    colors = listOf(pausedOrange, pausedOrange.copy(alpha = 0.6f)),
                    startY = top,
                    endY = top + dynamicHeight
                )
                isRecording -> Brush.verticalGradient(
                    colors = listOf(primaryOrange, coralOrange),
                    startY = top,
                    endY = top + dynamicHeight
                )
                else -> Brush.verticalGradient(
                    colors = listOf(lightCoral, inactiveColor),
                    startY = top,
                    endY = top + dynamicHeight
                )
            }

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(x, top),
                size = Size(barWidth, dynamicHeight),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }
    }
}
