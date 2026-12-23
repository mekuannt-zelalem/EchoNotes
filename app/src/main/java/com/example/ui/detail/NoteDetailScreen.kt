package com.example.ui.detail

import android.content.Intent
import android.app.KeyguardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import com.example.ui.settings.ApiKeySettingsDialog
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import com.example.data.local.files.NoteExporter
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.audio.GlobalAudioPlayer
import com.example.domain.model.ActionItem
import com.example.domain.model.Note
import com.example.domain.model.SubtitleCue
import com.example.ui.theme.StitchBackground
import com.example.ui.theme.StitchCardOutline
import com.example.ui.theme.StitchCyan
import com.example.ui.theme.StitchCyanContainer
import com.example.ui.theme.StitchCyanText
import com.example.ui.theme.StitchPurple
import com.example.ui.theme.StitchPurpleContainer
import com.example.ui.theme.StitchPurpleGradientEnd
import com.example.ui.theme.StitchPurpleText
import com.example.ui.theme.StitchRed
import com.example.ui.theme.StitchSurface
import com.example.ui.theme.StitchSurfaceVariant
import com.example.ui.theme.StitchTextMuted
import com.example.ui.theme.StitchTextPrimary
import com.example.ui.theme.StitchTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun SubtitleTrackCard(
    cues: List<SubtitleCue>,
    currentPositionMs: Long,
    textSizeSp: Float,
    position: String,
    onSeek: (SubtitleCue) -> Unit,
    onEditCue: (Int, SubtitleCue) -> Unit,
    onTextSizeChange: (Float) -> Unit,
    onTogglePosition: () -> Unit
) {
    val activeIndex = cues.indexOfFirst {
        currentPositionMs >= it.startMs && currentPositionMs < it.endMs
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = StitchSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Timed subtitles", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = StitchTextPrimary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onTextSizeChange(textSizeSp - 2f) }) {
                        Text("A-", color = StitchTextSecondary)
                    }
                    Text("${textSizeSp.toInt()}sp", fontSize = 11.sp, color = StitchTextMuted)
                    TextButton(onClick = { onTextSizeChange(textSizeSp + 2f) }) {
                        Text("A+", color = StitchTextSecondary)
                    }
                    TextButton(onClick = onTogglePosition) {
                        Text(position.replaceFirstChar(Char::uppercase), color = StitchCyan)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                cues.forEachIndexed { index, cue ->
                    Column(
                        modifier = Modifier
                            .width(220.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (index == activeIndex) StitchPurpleContainer else Color.Transparent)
                            .padding(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = cue.speakerLabel.ifBlank { "Unlabeled speaker" },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = StitchCyan
                            )
                            IconButton(
                                onClick = { onEditCue(index, cue) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit caption and speaker",
                                    tint = StitchCyan,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Text(
                            text = if (cue.translatedText.isBlank()) {
                                cue.text
                            } else {
                                "${cue.text}\n${cue.translatedText}"
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSeek(cue) }
                                .padding(vertical = 2.dp),
                            fontSize = textSizeSp.sp,
                            fontWeight = if (index == activeIndex) FontWeight.Bold else FontWeight.Medium,
                            color = if (index == activeIndex) StitchPurpleText else StitchTextSecondary
                        )
                    }
                }
            }
            Text(
                text = "Tap a caption to play from that moment. Edit to correct text or label the speaker.",
                fontSize = 10.sp,
                color = StitchTextMuted,
                modifier = Modifier.padding(top = 5.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProtectedNoteScreen(
    errorMessage: String?,
    onUnlock: () -> Unit,
    onNavigateBack: () -> Unit
) {
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(StitchBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = StitchBackground,
        topBar = {
            TopAppBar(
                title = { Text("Protected note", color = StitchTextPrimary) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = StitchTextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = StitchBackground)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = StitchCyan,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "This note is protected",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = StitchTextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Authenticate with fingerprint, face unlock, or your device PIN to view it.",
                fontSize = 14.sp,
                color = StitchTextSecondary
            )
            errorMessage?.let { message ->
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = message,
                    fontSize = 13.sp,
                    color = StitchRed
                )
            }
            Spacer(modifier = Modifier.height(22.dp))
            Button(
                onClick = onUnlock,
                colors = ButtonDefaults.buttonColors(containerColor = StitchPurple)
            ) {
                Icon(
                    imageVector = Icons.Default.LockOpen,
                    contentDescription = null,
                    tint = Color.White
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Unlock note", color = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteDetailScreen(
    viewModel: NoteDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToEdit: (String) -> Unit,
    onNavigateToChat: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var isTranscriptExpanded by remember { mutableStateOf(false) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var showExportBottomSheet by remember { mutableStateOf(false) }
    var showTrimDialog by remember { mutableStateOf(false) }
    var editingCueIndex by remember { mutableStateOf<Int?>(null) }
    var editingCueText by remember { mutableStateOf("") }
    var editingCueSpeaker by remember { mutableStateOf("") }
    var selectedSpeakerToRename by remember { mutableStateOf<String?>(null) }
    var newSpeakerNameInput by remember { mutableStateOf("") }

    if (showApiKeyDialog) {
        ApiKeySettingsDialog(
            onDismissRequest = { showApiKeyDialog = false }
        )
    }

    if (showTrimDialog && uiState.note != null) {
        AudioTrimDialog(
            totalDurationMs = if (uiState.playerState.durationMs > 0) uiState.playerState.durationMs else uiState.note!!.durationSeconds * 1000L,
            onDismiss = { showTrimDialog = false },
            onConfirmTrim = { startMs, endMs ->
                showTrimDialog = false
                viewModel.trimAudio(startMs, endMs)
            }
        )
    }

    val note = uiState.note

    var isAuthenticated by remember(note?.id) { mutableStateOf(false) }
    var authenticationError by remember(note?.id) { mutableStateOf<String?>(null) }

    val authenticate: () -> Unit = {
        val activity = context as? FragmentActivity
        if (activity == null) {
            authenticationError = "Authentication is unavailable on this screen."
        } else {
            val biometricManager = BiometricManager.from(context)
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            val keyguardManager = context.getSystemService(KeyguardManager::class.java)
            val canAuthenticate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                biometricManager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
            } else {
                keyguardManager?.isDeviceSecure == true ||
                    biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                    BiometricManager.BIOMETRIC_SUCCESS
            }

            if (!canAuthenticate) {
                authenticationError = "Set up fingerprint, face unlock, or a screen lock to open this note."
            } else {
                val prompt = BiometricPrompt(
                    activity,
                    ContextCompat.getMainExecutor(context),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            isAuthenticated = true
                            authenticationError = null
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            authenticationError = errString.toString()
                        }

                        override fun onAuthenticationFailed() {
                            authenticationError = "Authentication failed. Try again."
                        }
                    }
                )
                val promptInfoBuilder = BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Unlock protected note")
                    .setSubtitle("Authenticate to view this confidential note")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    promptInfoBuilder.setAllowedAuthenticators(authenticators)
                } else {
                    promptInfoBuilder.setDeviceCredentialAllowed(true)
                }
                prompt.authenticate(promptInfoBuilder.build())
            }
        }
    }

    LaunchedEffect(note?.id, note?.isLocked) {
        if (note?.isLocked == true && !isAuthenticated) authenticate()
    }

    androidx.activity.compose.BackHandler {
        com.example.data.audio.GlobalAudioPlayer.stopAndRelease()
        onNavigateBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            com.example.data.audio.GlobalAudioPlayer.stopAndRelease()
        }
    }

    if (note?.isLocked == true && !isAuthenticated) {
        ProtectedNoteScreen(
            errorMessage = authenticationError,
            onUnlock = authenticate,
            onNavigateBack = onNavigateBack
        )
        return
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(StitchBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = StitchBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Note Detail View",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        ),
                        color = StitchTextPrimary
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            com.example.data.audio.GlobalAudioPlayer.stopAndRelease()
                            onNavigateBack()
                        },
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = StitchTextPrimary
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::toggleFavorite,
                        enabled = note != null,
                        modifier = Modifier.testTag("detail_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (note?.isFavorite == true) {
                                Icons.Default.Favorite
                            } else {
                                Icons.Outlined.FavoriteBorder
                            },
                            contentDescription = if (note?.isFavorite == true) {
                                "Remove from Favorites"
                            } else {
                                "Add to Favorites"
                            },
                            tint = if (note?.isFavorite == true) StitchRed else StitchTextSecondary
                        )
                    }
                    IconButton(
                        onClick = { showApiKeyDialog = true },
                        modifier = Modifier.testTag("detail_api_key_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = "Gemini API Key Settings",
                            tint = StitchCyan
                        )
                    }

                    IconButton(onClick = { showExportBottomSheet = true }) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = "Export & Share", tint = StitchTextSecondary)
                    }

                    IconButton(onClick = { 
                        com.example.data.audio.GlobalAudioPlayer.stopAndRelease()
                        note?.let { onNavigateToEdit(it.id) } 
                    }) {
                        Icon(imageVector = Icons.Default.Edit, contentDescription = "Edit", tint = StitchTextSecondary)
                    }

                    IconButton(
                        onClick = { showDeleteConfirmation = true },
                        modifier = Modifier.testTag("delete_note_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete Note",
                            tint = StitchRed
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = StitchBackground)
            )
        },
        bottomBar = {
            // Sticky "Chat with Note" Pill Button matching screen.png
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = StitchBackground
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(StitchPurple, StitchPurpleGradientEnd)
                                )
                            )
                            .clickable { 
                                note?.let { 
                                    com.example.data.audio.GlobalAudioPlayer.stopAndRelease()
                                    onNavigateToChat(it.id) 
                                } 
                            }
                            .testTag("chat_with_note_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Chat,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Chat with Note",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (uiState.isLoading || note == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = StitchCyan)
            }
        } else {
            val dateFormat = remember { SimpleDateFormat("MMM d • m'm' s's'", Locale.getDefault()) }
            val formattedDate = remember(note.timestamp) { dateFormat.format(Date(note.timestamp)) }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(6.dp))

                // Badges row: "AI Voice Memo", "Oct 11 • 4m 18s", "Transcribed"
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StitchPurpleContainer
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(imageVector = Icons.Default.RecordVoiceOver, contentDescription = null, tint = StitchPurpleText, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("AI Voice Memo", fontSize = 11.sp, color = StitchPurpleText, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StitchSurfaceVariant
                    ) {
                        Text(
                            text = formattedDate,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            fontSize = 11.sp,
                            color = StitchTextSecondary
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StitchCyanContainer
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Check, contentDescription = null, tint = StitchCyan, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Transcribed", fontSize = 11.sp, color = StitchCyan, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Big Title: "What is an LLM?" (Serif / Display font style)
                Text(
                    text = note.title,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif,
                    color = StitchTextPrimary,
                    lineHeight = 34.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            if (!note.isLocked) isAuthenticated = true
                            viewModel.setNoteLocked(!note.isLocked) {
                                if (!note.isLocked) onNavigateBack()
                            }
                        },
                        modifier = Modifier.testTag("lock_note_button")
                    ) {
                        Icon(
                            imageVector = if (note.isLocked) {
                                Icons.Default.LockOpen
                            } else {
                                Icons.Default.Lock
                            },
                            contentDescription = null,
                            tint = StitchCyan
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (note.isLocked) "Turn off protection" else "Protect this note",
                            color = StitchCyan
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                if (uiState.subtitlePosition == "top" && uiState.subtitleCues.isNotEmpty()) {
                    SubtitleTrackCard(
                        cues = uiState.subtitleCues,
                        currentPositionMs = uiState.playerState.currentPositionMs,
                        textSizeSp = uiState.subtitleTextSizeSp,
                        position = uiState.subtitlePosition,
                        onSeek = viewModel::playFromSubtitle,
                        onEditCue = { index, cue ->
                            editingCueIndex = index
                            editingCueText = cue.text
                            editingCueSpeaker = cue.speakerLabel
                            viewModel.playFromSubtitle(cue)
                        },
                        onTextSizeChange = viewModel::setSubtitleTextSize,
                        onTogglePosition = viewModel::toggleSubtitlePosition
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // 1. Audio Player Card matching screen.png
                StitchAudioPlayerCard(
                    playerState = uiState.playerState,
                    durationSeconds = note.durationSeconds,
                    isDownloadingAudio = uiState.isDownloadingAudio,
                    isAudioUnavailable = uiState.isAudioUnavailable,
                    onRetryAudio = { viewModel.retryAudioFromCloud() },
                    onTogglePlay = { viewModel.togglePlayPause() },
                    onSeekTo = { progress -> viewModel.seekTo(progress) },
                    onReplay10s = { viewModel.replay10s() },
                    onSkip10s = { viewModel.skip10s() },
                    onSpeedChange = { speed -> GlobalAudioPlayer.setPlaybackSpeed(speed) },
                    onTrimAudio = { showTrimDialog = true }
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (uiState.subtitlePosition == "bottom" && uiState.subtitleCues.isNotEmpty()) {
                    SubtitleTrackCard(
                        cues = uiState.subtitleCues,
                        currentPositionMs = uiState.playerState.currentPositionMs,
                        textSizeSp = uiState.subtitleTextSizeSp,
                        position = uiState.subtitlePosition,
                        onSeek = viewModel::playFromSubtitle,
                        onEditCue = { index, cue ->
                            editingCueIndex = index
                            editingCueText = cue.text
                            editingCueSpeaker = cue.speakerLabel
                            viewModel.playFromSubtitle(cue)
                        },
                        onTextSizeChange = viewModel::setSubtitleTextSize,
                        onTogglePosition = viewModel::toggleSubtitlePosition
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // 2. Transcript Snippet Card with Expand chevron
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = StitchSurface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Default.People, contentDescription = null, tint = StitchTextSecondary, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Transcript Snippet", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = StitchTextPrimary)
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { viewModel.retranscribeAudio() },
                                    enabled = !uiState.isRegeneratingAi,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Re-transcribe Audio",
                                        tint = StitchCyan,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Re-transcribe", fontSize = 12.sp, color = StitchCyan, fontWeight = FontWeight.SemiBold)
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { isTranscriptExpanded = !isTranscriptExpanded }
                                ) {
                                    Text("Expand", fontSize = 12.sp, color = StitchTextSecondary)
                                    Icon(
                                        imageVector = if (isTranscriptExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        tint = StitchTextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (uiState.subtitleCues.isNotEmpty()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                val displayedCues = if (isTranscriptExpanded) uiState.subtitleCues else uiState.subtitleCues.take(4)
                                displayedCues.forEach { cue ->
                                    val isActive = uiState.playerState.currentPositionMs >= cue.startMs &&
                                        uiState.playerState.currentPositionMs < cue.endMs
                                    val min = cue.startMs / 1000 / 60
                                    val sec = (cue.startMs / 1000) % 60
                                    val timeBadge = String.format("[%02d:%02d]", min, sec)

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isActive) StitchPurpleContainer else StitchSurfaceVariant.copy(alpha = 0.5f))
                                            .clickable { viewModel.playFromSubtitle(cue) }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (isActive) StitchPurple else StitchCyanContainer,
                                            modifier = Modifier.padding(end = 8.dp, top = 2.dp)
                                        ) {
                                            Text(
                                                text = timeBadge,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isActive) Color.White else StitchCyanText,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            if (cue.speakerLabel.isNotBlank()) {
                                                Text(
                                                    text = cue.speakerLabel,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = StitchCyanText
                                                )
                                            }
                                            Text(
                                                text = cue.text,
                                                fontSize = 13.sp,
                                                color = if (isActive) StitchPurpleText else StitchTextPrimary,
                                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            val displayTranscript = if (isTranscriptExpanded) {
                                note.transcript.ifBlank { "No transcript text available." }
                            } else {
                                note.transcript.take(120) +
                                    (if (note.transcript.length > 120) "..." else "")
                            }

                            com.example.ui.components.RichMarkdownText(
                                markdown = displayTranscript.ifBlank { "No transcript text available." },
                                fontSize = 13.sp,
                                color = StitchTextSecondary,
                                lineHeight = 19.sp,
                                onSpeakerClick = { speaker ->
                                    selectedSpeakerToRename = speaker
                                    newSpeakerNameInput = speaker
                                }
                            )
                        }
                    }
                }

                if (uiState.translatedTranscript.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = StitchSurface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "Translated transcript",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = StitchCyan
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = uiState.translatedTranscript,
                                fontSize = 13.sp,
                                color = StitchTextSecondary,
                                lineHeight = 19.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 3. AI Executive Summary Card matching screen.png
                StitchExecutiveSummaryCard(
                    summary = note.summary,
                    isRegenerating = uiState.isRegeneratingAi,
                    onRegenerate = { viewModel.regenerateAiAnalysis() },
                    selectedLanguage = uiState.summaryLanguage,
                    translatedSummary = uiState.translatedSummary,
                    isTranslating = uiState.isTranslatingSummary,
                    onSelectLanguage = { lang -> viewModel.translateSummary(lang) }
                )

                Spacer(modifier = Modifier.height(20.dp))

                // 4. Key Takeaways Section matching screen.png (with points counter)
                StitchKeyTakeawaysCard(takeaways = note.keyTakeaways)

                Spacer(modifier = Modifier.height(16.dp))

                // 5. Export & Share Note Card
                ExportNoteCard(onOpenExport = { showExportBottomSheet = true })

                uiState.transcriptEditError?.let { message ->
                    Text(
                        text = message,
                        modifier = Modifier.padding(top = 8.dp),
                        color = StitchRed,
                        fontSize = 12.sp
                    )
                }
                uiState.lockError?.let { message ->
                    Text(
                        text = message,
                        modifier = Modifier.padding(top = 8.dp),
                        color = StitchRed,
                        fontSize = 12.sp
                    )
                }
                uiState.favoriteError?.let { message ->
                    Text(
                        text = message,
                        modifier = Modifier.padding(top = 8.dp),
                        color = StitchRed,
                        fontSize = 12.sp
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))
            }
        }

        if (showExportBottomSheet && note != null) {
            ExportBottomSheet(
                note = note,
                subtitleCues = uiState.subtitleCues,
                onDismiss = { showExportBottomSheet = false },
                onExportPdf = {
                    val uri = NoteExporter.exportToPdf(context, note)
                    NoteExporter.shareFile(context, uri, "application/pdf", "Share PDF Document")
                    showExportBottomSheet = false
                },
                onExportMarkdown = {
                    val uri = NoteExporter.exportToMarkdown(context, note)
                    NoteExporter.shareFile(context, uri, "text/markdown", "Share Markdown File")
                    showExportBottomSheet = false
                },
                onExportTxt = {
                    val uri = NoteExporter.exportToTxt(context, note)
                    NoteExporter.shareFile(context, uri, "text/plain", "Share Text File")
                    showExportBottomSheet = false
                },
                onExportSrt = {
                    val uri = NoteExporter.exportToSrt(context, note, uiState.subtitleCues)
                    NoteExporter.shareFile(context, uri, "application/x-subrip", "Share Subtitles (SRT)")
                    showExportBottomSheet = false
                },
                onExportVtt = {
                    val uri = NoteExporter.exportToVtt(context, note, uiState.subtitleCues)
                    NoteExporter.shareFile(context, uri, "text/vtt", "Share Subtitles (VTT)")
                    showExportBottomSheet = false
                },
                onShareAudio = {
                    val uri = NoteExporter.getAudioUri(context, note)
                    if (uri != null) {
                        NoteExporter.shareFile(
                            context,
                            uri,
                            NoteExporter.audioMimeType(note),
                            "Share Audio Recording"
                        )
                    } else {
                        Toast.makeText(context, "Audio file not available", Toast.LENGTH_SHORT).show()
                    }
                    showExportBottomSheet = false
                },
                onShareText = {
                    NoteExporter.shareText(context, note)
                    showExportBottomSheet = false
                }
            )
        }

        if (showDeleteConfirmation) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showDeleteConfirmation = false },
                title = {
                    Text(
                        text = "Move to Trash?",
                        fontWeight = FontWeight.Bold,
                        color = StitchTextPrimary,
                        fontSize = 17.sp
                    )
                },
                text = {
                    Text(
                        text = "This recording will be moved to Trash. You can restore it anytime in Settings.",
                        color = StitchTextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                },
                confirmButton = {
                    androidx.compose.material3.Button(
                        onClick = {
                            showDeleteConfirmation = false
                            com.example.data.audio.GlobalAudioPlayer.stopAndRelease()
                            viewModel.deleteNote { onNavigateBack() }
                        },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = StitchRed)
                    ) {
                        Text("Move to Trash", color = Color.White)
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(
                        onClick = { showDeleteConfirmation = false }
                    ) {
                        Text("Cancel", color = StitchTextSecondary)
                    }
                },
                containerColor = StitchSurface,
                shape = RoundedCornerShape(20.dp)
            )
        }

        editingCueIndex?.let { cueIndex ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { editingCueIndex = null },
                title = { Text("Correct caption", color = StitchTextPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = editingCueText,
                            onValueChange = { editingCueText = it },
                            label = { Text("Caption text") },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = StitchPurple,
                                unfocusedBorderColor = StitchCardOutline,
                                focusedTextColor = StitchTextPrimary,
                                unfocusedTextColor = StitchTextPrimary
                            )
                        )
                        OutlinedTextField(
                            value = editingCueSpeaker,
                            onValueChange = { editingCueSpeaker = it },
                            label = { Text("Speaker (optional)") },
                            placeholder = { Text("e.g. Speaker 1 or Alex") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = StitchPurple,
                                unfocusedBorderColor = StitchCardOutline,
                                focusedTextColor = StitchTextPrimary,
                                unfocusedTextColor = StitchTextPrimary
                            )
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.updateSubtitleCue(cueIndex, editingCueText, editingCueSpeaker)
                            editingCueIndex = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StitchPurple)
                    ) {
                        Text("Save and refresh analysis", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editingCueIndex = null }) {
                        Text("Cancel", color = StitchTextSecondary)
                    }
                },
                containerColor = StitchSurface
            )
        }

        if (selectedSpeakerToRename != null) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { selectedSpeakerToRename = null },
                title = { Text("Rename Speaker", color = StitchTextPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("Rename '${selectedSpeakerToRename}' across all spoken turns in this transcript:", fontSize = 13.sp, color = StitchTextSecondary)
                        Spacer(modifier = Modifier.height(10.dp))
                        androidx.compose.material3.OutlinedTextField(
                            value = newSpeakerNameInput,
                            onValueChange = { newSpeakerNameInput = it },
                            label = { Text("Speaker Name (e.g. Sarah)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    androidx.compose.material3.Button(
                        onClick = {
                            val oldSp = selectedSpeakerToRename ?: ""
                            if (oldSp.isNotBlank() && newSpeakerNameInput.isNotBlank()) {
                                viewModel.renameSpeaker(oldSp, newSpeakerNameInput)
                            }
                            selectedSpeakerToRename = null
                        },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = StitchPurple)
                    ) {
                        Text("Save & Update All", color = Color.White)
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { selectedSpeakerToRename = null }) {
                        Text("Cancel", color = StitchTextSecondary)
                    }
                },
                containerColor = StitchSurface,
                shape = RoundedCornerShape(20.dp)
            )
        }
    }
}

@Composable
fun StitchAudioPlayerCard(
    playerState: com.example.data.audio.AudioPlayerState,
    durationSeconds: Long,
    isDownloadingAudio: Boolean = false,
    isAudioUnavailable: Boolean = false,
    onRetryAudio: () -> Unit = {},
    onTogglePlay: () -> Unit,
    onSeekTo: (Float) -> Unit = {},
    onReplay10s: () -> Unit = {},
    onSkip10s: () -> Unit = {},
    onSpeedChange: (Float) -> Unit = {},
    onTrimAudio: () -> Unit = {}
) {
    val durationMs = if (playerState.durationMs > 0) playerState.durationMs else durationSeconds * 1000L
    val progress = if (durationMs > 0) (playerState.currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val currentSec = playerState.currentPositionMs / 1000
    val totalSec = durationMs / 1000

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = StitchSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onReplay10s,
                        enabled = !isAudioUnavailable && !isDownloadingAudio,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Replay10,
                            contentDescription = "Replay 10 seconds",
                            tint = StitchCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(
                                if (isAudioUnavailable) {
                                    Brush.horizontalGradient(
                                        listOf(StitchSurfaceVariant, StitchSurfaceVariant)
                                    )
                                } else {
                                    Brush.horizontalGradient(
                                        listOf(StitchPurple, StitchPurpleGradientEnd)
                                    )
                                }
                            )
                            .clickable(
                                enabled = !isDownloadingAudio && !isAudioUnavailable,
                                onClick = onTogglePlay
                            )
                            .testTag("play_pause_audio_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isDownloadingAudio) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (playerState.isPlaying) "Pause Audio" else "Play Audio",
                                tint = if (isAudioUnavailable) StitchTextMuted else Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    IconButton(
                        onClick = onSkip10s,
                        enabled = !isAudioUnavailable && !isDownloadingAudio,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = StitchCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = onTrimAudio,
                        enabled = !isAudioUnavailable && !isDownloadingAudio,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCut,
                            contentDescription = "Trim Audio",
                            tint = StitchCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = String.format("%02d:%02d", currentSec / 60, currentSec % 60),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = StitchTextPrimary,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = " / ",
                        fontSize = 12.sp,
                        color = StitchTextMuted
                    )
                    Text(
                        text = String.format("%02d:%02d", totalSec / 60, totalSec % 60),
                        fontSize = 12.sp,
                        color = StitchTextMuted,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Slider(
                value = progress,
                onValueChange = onSeekTo,
                enabled = !isAudioUnavailable && !isDownloadingAudio,
                modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.colors(
                    thumbColor = StitchCyan,
                    activeTrackColor = StitchCyan,
                    inactiveTrackColor = StitchSurfaceVariant
                )
            )

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Speed:", fontSize = 11.sp, color = StitchTextSecondary)
                val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f)
                var selectedSpeed by remember { mutableStateOf(1.0f) }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    speeds.forEach { speed ->
                        val isSelected = selectedSpeed == speed
                        Surface(
                            modifier = Modifier.clickable {
                                selectedSpeed = speed
                                onSpeedChange(speed)
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) StitchPurple else StitchSurfaceVariant
                        ) {
                            Text(
                                text = "${speed}x",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                fontSize = 11.sp,
                                color = if (isSelected) Color.White else StitchTextSecondary,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            if (isAudioUnavailable) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Audio stays on the device that recorded it and isn't available here.",
                        modifier = Modifier.weight(1f),
                        fontSize = 11.sp,
                        color = StitchTextMuted
                    )
                    TextButton(onClick = onRetryAudio) {
                        Text("Check cloud", fontSize = 11.sp, color = StitchCyan)
                    }
                }
            }
        }
    }
}

@Composable
fun StitchExecutiveSummaryCard(
    summary: String,
    isRegenerating: Boolean,
    onRegenerate: () -> Unit,
    selectedLanguage: String = "Original",
    translatedSummary: String = "",
    isTranslating: Boolean = false,
    onSelectLanguage: (String) -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = StitchSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, StitchPurple.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header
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
                        Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, tint = StitchPurpleText, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "AI Executive Summary",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = StitchTextPrimary
                    )
                }

                if (isRegenerating || isTranslating) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = StitchCyan)
                } else {
                    IconButton(onClick = onRegenerate, modifier = Modifier.size(28.dp)) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Regenerate", tint = StitchTextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Body text
            com.example.ui.components.RichMarkdownText(
                markdown = summary.ifBlank { "No executive summary available." },
                fontSize = 14.sp,
                color = StitchTextPrimary,
                lineHeight = 22.sp
            )

            // Translated summary output if available
            if (translatedSummary.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StitchCyanContainer.copy(alpha = 0.4f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StitchCyan.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Translate, contentDescription = null, tint = StitchCyanText, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Translated Summary ($selectedLanguage)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = StitchCyanText
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = translatedSummary,
                            fontSize = 13.sp,
                            color = StitchTextPrimary,
                            lineHeight = 20.sp
                        )
                    }
                }
            }

            if (summary.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))

                // Language selection bar after summary text
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Translate, contentDescription = null, tint = StitchTextSecondary, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Translate Summary:", fontSize = 11.sp, color = StitchTextMuted, fontWeight = FontWeight.Medium)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Original" to "Original", "am" to "አማርኛ", "om" to "Afaan Oromo", "en" to "English").forEach { (code, label) ->
                            val isSelected = selectedLanguage == code
                            Text(
                                text = label,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) StitchCyanContainer else StitchSurfaceVariant)
                                    .clickable { onSelectLanguage(code) }
                                    .padding(horizontal = 7.dp, vertical = 4.dp),
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) StitchCyanText else StitchTextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Sub-tags inside card: "⚡ 98% confidence", "✦ Token Synthesis"
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StitchSurfaceVariant
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(imageVector = Icons.Default.ElectricBolt, contentDescription = null, tint = StitchCyan, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("98% confidence", fontSize = 11.sp, color = StitchCyanText, fontWeight = FontWeight.Medium)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StitchSurfaceVariant
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, tint = StitchPurpleText, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Token Synthesis", fontSize = 11.sp, color = StitchPurpleText, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StitchKeyTakeawaysCard(takeaways: List<String>) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = Icons.Default.Lightbulb, contentDescription = null, tint = StitchCyan, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Key Takeaways", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = StitchTextPrimary)
            }
            Text("${takeaways.size} points", fontSize = 12.sp, color = StitchTextMuted)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = StitchSurface),
            border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                takeaways.forEach { point ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp, end = 10.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(StitchPurpleText)
                        )
                        Text(
                            text = com.example.ui.components.parseMarkdownInline(point, StitchTextSecondary),
                            fontSize = 13.sp,
                            color = StitchTextSecondary,
                            lineHeight = 19.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExportNoteCard(onOpenExport: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenExport),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = StitchSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, StitchCyan.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StitchCyanContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.IosShare,
                        contentDescription = null,
                        tint = StitchCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Export & Share Note",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = StitchTextPrimary
                    )
                    Text(
                        text = "Export to PDF, Markdown, Text, or Audio",
                        fontSize = 12.sp,
                        color = StitchTextSecondary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StitchCyanContainer
            ) {
                Text(
                    text = "Export",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = 12.sp,
                    color = StitchCyan,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportBottomSheet(
    note: Note,
    subtitleCues: List<SubtitleCue>,
    onDismiss: () -> Unit,
    onExportPdf: () -> Unit,
    onExportMarkdown: () -> Unit,
    onExportTxt: () -> Unit,
    onExportSrt: () -> Unit,
    onExportVtt: () -> Unit,
    onShareAudio: () -> Unit,
    onShareText: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StitchSurface,
        scrimColor = Color.Black.copy(alpha = 0.6f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp, top = 8.dp)
        ) {
            Text(
                text = "Export & Share Note",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = StitchTextPrimary
            )
            Text(
                text = "Select a format to share or save to your device",
                fontSize = 12.sp,
                color = StitchTextSecondary
            )

            Spacer(modifier = Modifier.height(18.dp))

            ExportOptionRow(
                icon = Icons.Default.PictureAsPdf,
                iconTint = StitchRed,
                title = "Export as Formatted PDF Document",
                subtitle = "Clean layout with summary, takeaways & transcript",
                onClick = onExportPdf
            )

            Spacer(modifier = Modifier.height(10.dp))

            ExportOptionRow(
                icon = Icons.AutoMirrored.Filled.Article,
                iconTint = StitchPurpleText,
                title = "Export as Markdown (.md)",
                subtitle = "Formatted with headers & checkable action items",
                onClick = onExportMarkdown
            )

            Spacer(modifier = Modifier.height(10.dp))

            ExportOptionRow(
                icon = Icons.Default.Description,
                iconTint = StitchCyan,
                title = "Export as Plain Text (.txt)",
                subtitle = "Universal plain text file compatible everywhere",
                onClick = onExportTxt
            )

            Spacer(modifier = Modifier.height(10.dp))

            ExportOptionRow(
                icon = Icons.Default.Description,
                iconTint = StitchCyan,
                title = "Export subtitles (.srt)",
                subtitle = if (subtitleCues.isEmpty()) "No timed captions available" else "${subtitleCues.size} audio caption segments",
                enabled = subtitleCues.isNotEmpty(),
                onClick = onExportSrt
            )

            Spacer(modifier = Modifier.height(10.dp))

            ExportOptionRow(
                icon = Icons.Default.Description,
                iconTint = StitchPurpleText,
                title = "Export subtitles (.vtt)",
                subtitle = if (subtitleCues.isEmpty()) "No timed captions available" else "${subtitleCues.size} audio caption segments",
                enabled = subtitleCues.isNotEmpty(),
                onClick = onExportVtt
            )

            Spacer(modifier = Modifier.height(10.dp))

            ExportOptionRow(
                icon = Icons.Default.AudioFile,
                iconTint = StitchPurple,
                title = "Share Audio Recording (.m4a)",
                subtitle = if (note.audioFilePath.isNotBlank()) "Send the raw voice audio file" else "Audio recording unavailable",
                enabled = note.audioFilePath.isNotBlank(),
                onClick = onShareAudio
            )

            Spacer(modifier = Modifier.height(10.dp))

            ExportOptionRow(
                icon = Icons.Default.Share,
                iconTint = StitchTextPrimary,
                title = "Quick Share Text",
                subtitle = "Copy or send summary & transcript via chat apps",
                onClick = onShareText
            )
        }
    }
}

@Composable
fun ExportOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick),
        color = StitchSurfaceVariant,
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconTint.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) iconTint else StitchTextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) StitchTextPrimary else StitchTextMuted
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = StitchTextMuted
                )
            }
        }
    }
}

@Composable
fun AudioTrimDialog(
    totalDurationMs: Long,
    onDismiss: () -> Unit,
    onConfirmTrim: (Long, Long) -> Unit
) {
    var startMs by remember { mutableStateOf(0f) }
    var endMs by remember { mutableStateOf(totalDurationMs.toFloat().coerceAtLeast(1000f)) }

    LaunchedEffect(totalDurationMs) {
        if (totalDurationMs > 0) {
            endMs = totalDurationMs.toFloat()
        }
    }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("✂️ Trim Audio Recording") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Select start and end time to trim unwanted beginning or ending parts.",
                    fontSize = 13.sp,
                    color = StitchTextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Start: ${formatTrimTime(startMs.toLong())}  -  End: ${formatTrimTime(endMs.toLong())}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = StitchCyan
                )
                Text(
                    text = "Duration: ${formatTrimTime((endMs - startMs).toLong().coerceAtLeast(0L))}",
                    fontSize = 12.sp,
                    color = StitchTextMuted
                )

                Text("Start Time", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StitchTextPrimary)
                androidx.compose.material3.Slider(
                    value = startMs,
                    onValueChange = { newValue ->
                        if (newValue < endMs - 1000f) startMs = newValue
                    },
                    valueRange = 0f..(totalDurationMs.toFloat().coerceAtLeast(1000f))
                )

                Text("End Time", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StitchTextPrimary)
                androidx.compose.material3.Slider(
                    value = endMs,
                    onValueChange = { newValue ->
                        if (newValue > startMs + 1000f) endMs = newValue
                    },
                    valueRange = 0f..(totalDurationMs.toFloat().coerceAtLeast(1000f))
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmTrim(startMs.toLong(), endMs.toLong()) },
                colors = ButtonDefaults.buttonColors(containerColor = StitchPurple)
            ) {
                Text("Save Trim", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = StitchTextSecondary)
            }
        },
        containerColor = StitchSurface,
        shape = RoundedCornerShape(20.dp)
    )
}

private fun formatTrimTime(ms: Long): String {
    val sec = ms / 1000
    val min = sec / 60
    val s = sec % 60
    val millis = (ms % 1000) / 100
    return String.format("%02d:%02d.%d", min, s, millis)
}
