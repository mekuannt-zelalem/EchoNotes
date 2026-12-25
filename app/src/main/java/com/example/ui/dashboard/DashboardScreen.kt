package com.example.ui.dashboard

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CloudOff
import com.example.ui.auth.AuthDialog
import com.example.ui.auth.AuthViewModel
import com.example.ui.settings.ApiKeySettingsDialog
import com.example.ui.theme.ThemeManager
import com.example.util.BiometricPromptManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.Note
import com.example.domain.model.CloudSyncStatus
import com.example.ui.theme.StitchBackground
import com.example.ui.theme.StitchCardOutline
import com.example.ui.theme.StitchCyan
import com.example.ui.theme.StitchCyanContainer
import com.example.ui.theme.StitchCyanText
import com.example.ui.theme.StitchGreen
import com.example.ui.theme.StitchGreenContainer
import com.example.ui.theme.WavelogsAccentOrange
import com.example.ui.theme.WavelogsDarkPrimary
import com.example.ui.theme.WavelogsSecondaryText
import com.example.ui.theme.StitchPurple
import com.example.ui.theme.StitchPurpleContainer
import com.example.ui.theme.StitchPurpleGradientEnd
import com.example.ui.theme.StitchPurpleText
import com.example.ui.theme.StitchRed
import com.example.ui.theme.StitchRedContainer
import com.example.ui.theme.StitchSurface
import com.example.ui.theme.StitchSurfaceVariant
import com.example.ui.theme.StitchTextMuted
import com.example.ui.theme.StitchTextPrimary
import com.example.ui.theme.StitchTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.components.BottomNavigationBar
import com.example.ui.navigation.Screen

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onNavigateToRecord: () -> Unit,
    onNavigateToDetail: (String) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToTasks: () -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val audioImportState by viewModel.audioImportState.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    val currentContext = androidx.compose.ui.platform.LocalContext.current
    var noteToDelete by remember { mutableStateOf<Note?>(null) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var showAuthDialog by remember { mutableStateOf(false) }
    val authViewModel = remember { AuthViewModel(viewModel.repository) }
    val currentUser by authViewModel.currentUser.collectAsState()
    val audioPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(viewModel::importAudio)
    }

    if (showApiKeyDialog) {
        ApiKeySettingsDialog(
            onDismissRequest = { showApiKeyDialog = false }
        )
    }

    if (showAuthDialog) {
        AuthDialog(
            viewModel = authViewModel,
            onDismiss = { showAuthDialog = false }
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(StitchBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = StitchBackground,
        bottomBar = {
            BottomNavigationBar(
                currentRoute = Screen.Dashboard.route,
                onNavigate = onNavigate
            )
        },
        floatingActionButton = {
            // Glowing Gradient "Record Note" Pill Button matching Stitch
            Box(
                modifier = Modifier
                    .padding(bottom = 12.dp, end = 4.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(StitchPurple, StitchPurpleGradientEnd)
                        )
                    )
                    .clickable(onClick = onNavigateToRecord)
                    .testTag("record_note_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 26.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Record Note",
                        modifier = Modifier.size(20.dp),
                        tint = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Record Note",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            // Header matching reference screenshot
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Logo Icon matching screenshot
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFFFF7A00), Color(0xFFFF5252))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "EchoNotes",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Text(
                        text = "EchoNotes",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = StitchTextPrimary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Synced pill badge
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StitchSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF5252))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Synced",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = StitchTextPrimary
                            )
                        }
                    }

                    IconButton(
                        onClick = { /* Search */ },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(StitchSurface)
                            .border(1.dp, StitchCardOutline, CircleShape)
                            .testTag("dashboard_search_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = StitchTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = onNavigateToRecord,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(StitchSurface)
                            .border(1.dp, StitchCardOutline, CircleShape)
                            .testTag("dashboard_add_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add Note",
                            tint = StitchTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            CloudSyncStatusBanner(
                status = syncStatus,
                isOnline = isOnline,
                onSignIn = { showAuthDialog = true },
                onSyncNow = viewModel::syncNow,
                onRetry = viewModel::retryFailedSync
            )

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StitchSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clickable(enabled = !audioImportState.isImporting) {
                        audioPicker.launch(arrayOf("audio/*"))
                    }
                    .testTag("import_audio_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (audioImportState.isImporting) {
                        androidx.compose.material3.CircularProgressIndicator(
                            color = StitchCyan,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.AudioFile,
                            contentDescription = null,
                            tint = StitchCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (audioImportState.isImporting) "Importing audio..." else "Import audio file",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = StitchTextPrimary
                        )
                        Text(
                            text = "MP3, M4A/MP4, WAV, AAC, OGG, FLAC, AIFF or WebM · up to 2 GB",
                            fontSize = 11.sp,
                            color = StitchTextSecondary
                        )
                    }
                }
            }

            if (audioImportState.message.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (audioImportState.isError) StitchRedContainer else StitchCyanContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = audioImportState.message,
                            modifier = Modifier.weight(1f),
                            fontSize = 12.sp,
                            color = if (audioImportState.isError) StitchRed else StitchCyan
                        )
                        IconButton(
                            onClick = viewModel::dismissAudioImportMessage,
                            enabled = !audioImportState.isImporting
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss import message",
                                tint = if (audioImportState.isError) StitchRed else StitchCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Background Transcription In-Progress Alert Banner
            val backgroundTasks by com.example.data.speech.BackgroundTranscriptionManager.activeTasks.collectAsState()
            val visibleProcessingTask = backgroundTasks.values.firstOrNull { !it.isComplete }
                ?: backgroundTasks.values.firstOrNull { it.isFailed }
            if (visibleProcessingTask != null) {
                val isFailed = visibleProcessingTask.isFailed
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isFailed) StitchRedContainer else StitchCyanContainer,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        (if (isFailed) StitchRed else StitchCyan).copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clickable { onNavigateToDetail(visibleProcessingTask.noteId) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isFailed) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                tint = StitchRed,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = StitchCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    !isFailed -> "Transcribing in background"
                                    visibleProcessingTask.status.startsWith("Transcription complete; translation failed") ->
                                        "Transcript ready; translation failed"
                                    visibleProcessingTask.status.startsWith("Cannot reach Google's transcription") ||
                                        visibleProcessingTask.status.startsWith("transcription failed", ignoreCase = true) ->
                                        "Transcription failed"
                                    else -> "Processing failed"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isFailed) StitchRed else StitchCyan
                            )
                            Text(
                                text = if (isFailed) visibleProcessingTask.status
                                    else "${visibleProcessingTask.noteTitle} • Tap to view audio",
                                fontSize = 11.sp,
                                color = StitchTextSecondary,
                                maxLines = 4
                            )
                        }
                        if (isFailed) {
                            TextButton(
                                onClick = {
                                    com.example.data.speech.BackgroundTranscriptionManager.retryTask(
                                        visibleProcessingTask.noteId
                                    )
                                }
                            ) {
                                Text("Retry", color = StitchCyan, fontSize = 12.sp)
                            }
                            IconButton(
                                onClick = {
                                    com.example.data.speech.BackgroundTranscriptionManager.dismissTask(
                                        visibleProcessingTask.noteId
                                    )
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss transcription error",
                                    tint = StitchRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Search Bar with Filter Slider Icon (matching screen 5.png)
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = { viewModel.onSearchQueryChanged(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .testTag("search_input"),
                placeholder = {
                    Text(
                        "Search transcripts, notes, tags...",
                        color = StitchTextMuted,
                        fontSize = 14.sp
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = StitchTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    IconButton(onClick = {}) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Filter",
                            tint = StitchTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = StitchPurple,
                    unfocusedBorderColor = StitchCardOutline,
                    focusedContainerColor = StitchSurface,
                    unfocusedContainerColor = StitchSurface,
                    focusedTextColor = StitchTextPrimary,
                    unfocusedTextColor = StitchTextPrimary
                ),
                singleLine = true
            )

            // Category Filter Pills (matching home notes feed design)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(viewModel.categories) { category ->
                    val isSelected = uiState.selectedCategory == category
                    val labelText = category

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isSelected) StitchPurple else StitchSurface,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isSelected) StitchPurple else StitchCardOutline
                        ),
                        modifier = Modifier.clickable { viewModel.onCategorySelected(category) }
                    ) {
                        Text(
                            text = labelText,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            color = if (isSelected) Color.White else StitchTextSecondary,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 13.sp
                        )
                    }
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = StitchSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline),
                        modifier = Modifier.clickable(onClick = onNavigateToTasks)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.TaskAlt, contentDescription = null, tint = StitchCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Action checklist", color = StitchCyan, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            val duplicatePairs by viewModel.duplicatePairs.collectAsState()
            if (duplicatePairs.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = StitchPurpleContainer),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StitchPurple)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("⚠️", fontSize = 16.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Possible Duplicate Recordings (${duplicatePairs.size})",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = StitchPurpleText
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = duplicatePairs.first().reason,
                            fontSize = 12.sp,
                            color = StitchTextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onNavigateToDetail(duplicatePairs.first().note2.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = StitchPurple),
                                modifier = Modifier.height(32.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                            ) {
                                Text("Review Duplicate", fontSize = 11.sp, color = Color.White)
                            }
                            TextButton(
                                onClick = { viewModel.deleteNote(duplicatePairs.first().note2.id) },
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("Delete Duplicate", fontSize = 11.sp, color = StitchRed)
                            }
                        }
                    }
                }
            }

            // Notes List
            if (uiState.notes.isEmpty()) {
                EmptyStitchNotesView(
                    isSearch = uiState.searchQuery.isNotEmpty(),
                    onStartRecord = onNavigateToRecord
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 96.dp, top = 4.dp)
                ) {
                    items(uiState.notes, key = { it.id }) { note ->
                        StitchNoteCard(
                            note = note,
                            onClick = {
                                if (note.isLocked) {
                                    val activity = currentContext as? FragmentActivity
                                    if (activity != null) {
                                        BiometricPromptManager.showBiometricPrompt(
                                            activity = activity,
                                            title = "Unlock Confidential Note",
                                            subtitle = "Authenticate with Fingerprint, Face Unlock, or PIN",
                                            onSuccess = { onNavigateToDetail(note.id) },
                                            onError = { err -> Toast.makeText(currentContext, err, Toast.LENGTH_SHORT).show() }
                                        )
                                    } else {
                                        onNavigateToDetail(note.id)
                                    }
                                } else {
                                    onNavigateToDetail(note.id)
                                }
                            },
                            onToggleLock = {
                                val activity = currentContext as? FragmentActivity
                                if (activity != null) {
                                    BiometricPromptManager.showBiometricPrompt(
                                        activity = activity,
                                        title = if (note.isLocked) "Unlock Note" else "Protect Note",
                                        subtitle = if (note.isLocked) "Authenticate to remove protection" else "Authenticate to protect this note",
                                        onSuccess = { viewModel.toggleNoteLock(note.id) },
                                        onError = { err -> Toast.makeText(currentContext, err, Toast.LENGTH_SHORT).show() }
                                    )
                                } else {
                                    viewModel.toggleNoteLock(note.id)
                                }
                            },
                            onToggleFavorite = {
                                viewModel.setNoteFavorite(note.id, !note.isFavorite)
                            },
                            onDelete = { noteToDelete = note }
                        )
                    }
                }
            }
        }
    }

    if (noteToDelete != null) {
        AlertDialog(
            onDismissRequest = { noteToDelete = null },
            containerColor = StitchSurface,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Move to Trash?", color = StitchTextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("This recording will be moved to the Trash Collection. You can restore or delete it permanently from Settings.", color = StitchTextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        noteToDelete?.let { viewModel.deleteNote(it.id) }
                        noteToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StitchRed)
                ) {
                    Text("Move to Trash", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { noteToDelete = null }) {
                    Text("Cancel", color = StitchTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun CloudSyncStatusBanner(
    status: CloudSyncStatus,
    isOnline: Boolean,
    onSignIn: () -> Unit,
    onSyncNow: () -> Unit,
    onRetry: () -> Unit
) {
    val signedIn = status.isSignedIn
    val hasFailures = status.failedUploads > 0 || status.lastError != null
    val busy = status.isSyncing || status.pendingUploads > 0 || status.pendingDeletions > 0

    var successNotificationVisible by remember { mutableStateOf(false) }
    var lastHandledSyncedAt by remember { mutableLongStateOf(status.lastSyncedAt) }
    var wasBusy by remember { mutableStateOf(false) }

    LaunchedEffect(busy, hasFailures, status.lastSyncedAt) {
        if (wasBusy && !busy && !hasFailures && status.lastSyncedAt > 0L && status.lastSyncedAt != lastHandledSyncedAt) {
            lastHandledSyncedAt = status.lastSyncedAt
            successNotificationVisible = true
            delay(5000L)
            successNotificationVisible = false
        }
        wasBusy = busy
    }

    val shouldShowBanner = when {
        !signedIn || !isOnline -> false
        hasFailures -> true
        busy -> true
        successNotificationVisible -> true
        else -> false
    }

    if (!shouldShowBanner) return

    val title: String
    val subtitle: String
    val icon: androidx.compose.ui.graphics.vector.ImageVector

    when {
        hasFailures -> {
            icon = Icons.Default.CloudOff
            title = if (status.failedUploads > 0) {
                "${status.failedUploads} upload${if (status.failedUploads == 1) "" else "s"} failed"
            } else {
                "Cloud sync issue"
            }
            subtitle = status.lastError ?: "Tap retry to upload again"
        }
        busy -> {
            icon = Icons.Default.CloudUpload
            title = if (status.isSyncing) "Syncing your notes…" else "Waiting to sync"
            subtitle = buildString {
                append("${status.pendingUploads} pending")
                if (status.pendingDeletions > 0) append(" • ${status.pendingDeletions} to delete")
            }
        }
        else -> {
            icon = Icons.Default.CloudDone
            title = "All notes synced"
            subtitle = status.email.ifBlank { "Cloud backup is up to date" }
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        shadowElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEEEEEE)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .testTag("cloud_sync_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (busy && isOnline && signedIn && !hasFailures) {
                androidx.compose.material3.CircularProgressIndicator(
                    color = WavelogsAccentOrange,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = WavelogsAccentOrange,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = WavelogsDarkPrimary
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = WavelogsSecondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (hasFailures) {
                TextButton(onClick = onRetry) {
                    Text("Retry", color = WavelogsAccentOrange, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            } else if (busy && !status.isSyncing && isOnline) {
                TextButton(onClick = onSyncNow) {
                    Text("Sync", color = WavelogsAccentOrange, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun StitchNoteCard(
    note: Note,
    onClick: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    val formattedDate = remember(note.timestamp) { dateFormat.format(Date(note.timestamp)) }
    val wordCount = remember(note.transcript) { if (note.transcript.isNotBlank()) note.transcript.split("\\s+".toRegex()).size else 0 }
    val isSynced = note.syncState.contains("SYNC", ignoreCase = true)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("note_card_${note.id}"),
        shape = RoundedCornerShape(18.dp),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    // Left Audio Icon Badge
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(WavelogsAccentOrange.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            tint = WavelogsAccentOrange,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (note.isLocked) "Protected note" else note.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            ),
                            color = StitchTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = formattedDate,
                                fontSize = 12.sp,
                                color = StitchTextSecondary
                            )
                            Text(
                                text = "•",
                                fontSize = 12.sp,
                                color = StitchTextMuted
                            )
                            Text(
                                text = "$wordCount words",
                                fontSize = 12.sp,
                                color = StitchTextSecondary
                            )
                        }
                    }
                }

                // Top Right Play Button
                Surface(
                    shape = CircleShape,
                    color = StitchSurfaceVariant,
                    modifier = Modifier
                        .size(32.dp)
                        .clickable(onClick = onClick)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play",
                            tint = StitchTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Bottom Row: Duration Badge, Category Pill, Sync Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Duration Badge
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StitchSurfaceVariant
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                tint = StitchTextSecondary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = note.formattedDuration.ifBlank { "00:00" },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = StitchTextPrimary
                            )
                        }
                    }

                    // Category Pill
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFF5252).copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = note.category.ifBlank { "Meetings" },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFFF5252)
                        )
                    }
                }

                // Sync Status / Processing
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isSynced) StitchGreen else WavelogsAccentOrange)
                    )
                    Text(
                        text = if (isSynced) "Synced" else "Processing",
                        fontSize = 11.sp,
                        color = StitchTextSecondary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStitchNotesView(
    isSearch: Boolean,
    onStartRecord: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 64.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(StitchPurpleContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isSearch) Icons.Default.Search else Icons.Default.Mic,
                    contentDescription = null,
                    tint = StitchPurpleText,
                    modifier = Modifier.size(40.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = if (isSearch) "No notes match your search" else "No voice notes captured yet",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = StitchTextPrimary
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = if (isSearch) "Try searching for a different keyword or tag" else "Tap 'Record Note' to capture lectures, meetings, and ideas with live transcription and Gemini AI synthesis.",
                style = MaterialTheme.typography.bodyMedium,
                color = StitchTextSecondary,
                modifier = Modifier.padding(horizontal = 24.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                fontSize = 13.sp
            )
        }
    }
}
