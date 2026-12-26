package com.example.ui.trash

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.files.NoteExporter
import com.example.domain.model.Note
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    viewModel: TrashViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToDetail: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var noteToDeletePermanently by remember { mutableStateOf<Note?>(null) }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }

    var selectedNoteIds by remember { mutableStateOf(emptySet<String>()) }
    var actionNote by remember { mutableStateOf<Note?>(null) }
    val isSelectionMode = selectedNoteIds.isNotEmpty()

    if (actionNote != null) {
        val note = actionNote!!
        ModalBottomSheet(
            onDismissRequest = { actionNote = null },
            containerColor = StitchSurface,
            scrimColor = Color.Black.copy(alpha = 0.5f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = note.title.ifBlank { "Untitled Recording" },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = StitchTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                HorizontalDivider(color = StitchCardOutline)

                // Share Option
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val n = actionNote
                            actionNote = null
                            if (n != null) {
                                NoteExporter.shareMultipleNotes(context, listOf(n))
                            }
                        }
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(StitchSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = StitchTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Share Recording",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StitchTextPrimary
                        )
                        Text(
                            text = "Share audio file or summary text",
                            fontSize = 12.sp,
                            color = StitchTextSecondary
                        )
                    }
                }

                // Restore Option
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val n = actionNote
                            actionNote = null
                            if (n != null) {
                                viewModel.restoreNote(n.id)
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Restored to notes library")
                                }
                            }
                        }
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(StitchCyanContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = null,
                            tint = StitchCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Restore Note",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StitchCyan
                        )
                        Text(
                            text = "Move back to your active notes library",
                            fontSize = 12.sp,
                            color = StitchTextSecondary
                        )
                    }
                }

                // Delete Permanently Option
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val n = actionNote
                            actionNote = null
                            if (n != null) {
                                noteToDeletePermanently = n
                            }
                        }
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(StitchRedContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = null,
                            tint = StitchRed,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Delete Forever",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StitchRed
                        )
                        Text(
                            text = "Permanently erase audio, transcript and summary",
                            fontSize = 12.sp,
                            color = StitchTextSecondary
                        )
                    }
                }

                // Select Multiple Option
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val n = actionNote
                            actionNote = null
                            if (n != null) {
                                selectedNoteIds = selectedNoteIds + n.id
                            }
                        }
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(StitchSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.LibraryAddCheck,
                            contentDescription = null,
                            tint = StitchTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Select Multiple",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StitchTextPrimary
                        )
                        Text(
                            text = "Select multiple items to restore, share, or delete",
                            fontSize = 12.sp,
                            color = StitchTextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(StitchBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = StitchBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (isSelectionMode) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StitchSurface),
                    color = StitchSurface,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconButton(onClick = { selectedNoteIds = emptySet() }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cancel Selection",
                                    tint = StitchTextPrimary
                                )
                            }
                            Text(
                                text = "${selectedNoteIds.size} selected",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = StitchTextPrimary
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Select All / Deselect All
                            IconButton(
                                onClick = {
                                    val allVisibleIds = uiState.deletedNotes.map { it.id }.toSet()
                                    selectedNoteIds = if (selectedNoteIds.containsAll(allVisibleIds)) {
                                        emptySet()
                                    } else {
                                        allVisibleIds
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (selectedNoteIds.containsAll(uiState.deletedNotes.map { it.id }.toSet())) Icons.Default.Deselect else Icons.Default.SelectAll,
                                    contentDescription = "Select All",
                                    tint = StitchTextPrimary
                                )
                            }

                            // Share Selected
                            IconButton(
                                onClick = {
                                    val notesToShare = uiState.deletedNotes.filter { it.id in selectedNoteIds }
                                    NoteExporter.shareMultipleNotes(context, notesToShare)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Share Selected",
                                    tint = StitchTextPrimary
                                )
                            }

                            // Restore Selected
                            IconButton(
                                onClick = {
                                    val count = selectedNoteIds.size
                                    viewModel.restoreNotes(selectedNoteIds)
                                    selectedNoteIds = emptySet()
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("$count ${if (count == 1) "note" else "notes"} restored")
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Restore,
                                    contentDescription = "Restore Selected",
                                    tint = StitchCyan
                                )
                            }

                            // Delete Selected Permanently
                            IconButton(
                                onClick = {
                                    val count = selectedNoteIds.size
                                    val idsToDelete = selectedNoteIds
                                    selectedNoteIds = emptySet()
                                    viewModel.deletePermanentlyBatch(idsToDelete)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("$count ${if (count == 1) "note" else "notes"} permanently deleted")
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteForever,
                                    contentDescription = "Delete Forever Selected",
                                    tint = StitchRed
                                )
                            }
                        }
                    }
                }
            } else {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Trash Collection",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                ),
                                color = StitchTextPrimary
                            )
                            if (uiState.deletedNotes.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = StitchRedContainer
                                ) {
                                    Text(
                                        text = "${uiState.deletedNotes.size}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchRed,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("trash_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = StitchTextPrimary
                            )
                        }
                    },
                    actions = {
                        if (uiState.deletedNotes.isNotEmpty()) {
                            TextButton(
                                onClick = { showEmptyTrashDialog = true },
                                modifier = Modifier.testTag("empty_trash_button")
                            ) {
                                Text(
                                    text = "Empty Trash",
                                    color = StitchRed,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = StitchBackground)
                )
            }
        }
    ) { padding ->
        if (uiState.deletedNotes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .background(StitchSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = null,
                            tint = StitchTextMuted,
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = "Trash is Empty",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = StitchTextPrimary,
                        fontSize = 18.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Recordings you delete will appear here. You can restore them or delete them permanently.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StitchTextSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp)
            ) {
                item {
                    Text(
                        text = "Items in trash can be restored back to your notes library or permanently erased. Hold a recording to select multiple.",
                        fontSize = 12.sp,
                        color = StitchTextMuted,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }

                items(uiState.deletedNotes, key = { it.id }) { note ->
                    val isSelected = note.id in selectedNoteIds
                    StitchTrashNoteCard(
                        note = note,
                        isSelected = isSelected,
                        isSelectionMode = isSelectionMode,
                        onClick = {
                            if (isSelectionMode) {
                                selectedNoteIds = if (isSelected) selectedNoteIds - note.id else selectedNoteIds + note.id
                            } else {
                                onNavigateToDetail(note.id)
                            }
                        },
                        onLongClick = {
                            if (isSelectionMode) {
                                selectedNoteIds = if (isSelected) selectedNoteIds - note.id else selectedNoteIds + note.id
                            } else {
                                actionNote = note
                            }
                        },
                        onToggleSelect = {
                            selectedNoteIds = if (isSelected) selectedNoteIds - note.id else selectedNoteIds + note.id
                        },
                        onRestore = { viewModel.restoreNote(note.id) },
                        onDeletePermanently = { noteToDeletePermanently = note }
                    )
                }
            }
        }

        // Delete Permanently Dialog
        if (noteToDeletePermanently != null) {
            AlertDialog(
                onDismissRequest = { noteToDeletePermanently = null },
                containerColor = StitchSurface,
                shape = RoundedCornerShape(20.dp),
                title = {
                    Text("Delete Permanently?", color = StitchTextPrimary, fontWeight = FontWeight.Bold)
                },
                text = {
                    Text(
                        "This will permanently erase \"${noteToDeletePermanently?.title}\", including its audio recording, transcript, and AI summary. This action cannot be undone.",
                        color = StitchTextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            noteToDeletePermanently?.let { viewModel.deletePermanently(it.id) }
                            noteToDeletePermanently = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StitchRed)
                    ) {
                        Text("Delete Forever", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { noteToDeletePermanently = null }) {
                        Text("Cancel", color = StitchTextSecondary)
                    }
                }
            )
        }

        // Empty Entire Trash Dialog
        if (showEmptyTrashDialog) {
            AlertDialog(
                onDismissRequest = { showEmptyTrashDialog = false },
                containerColor = StitchSurface,
                shape = RoundedCornerShape(20.dp),
                title = {
                    Text("Empty Trash?", color = StitchTextPrimary, fontWeight = FontWeight.Bold)
                },
                text = {
                    Text(
                        "Permanently delete all ${uiState.deletedNotes.size} recordings in the Trash Collection? This action cannot be reversed.",
                        color = StitchTextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showEmptyTrashDialog = false
                            viewModel.emptyTrash()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StitchRed)
                    ) {
                        Text("Empty Trash", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEmptyTrashDialog = false }) {
                        Text("Cancel", color = StitchTextSecondary)
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StitchTrashNoteCard(
    note: Note,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onToggleSelect: () -> Unit = {},
    onRestore: () -> Unit,
    onDeletePermanently: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("MMM d, yyyy • hh:mm a", Locale.getDefault()) }
    val formattedDate = remember(note.timestamp) { dateFormat.format(Date(note.timestamp)) }

    val borderColor = if (isSelected) WavelogsAccentOrange else StitchCardOutline
    val containerBg = if (isSelected) WavelogsAccentOrange.copy(alpha = 0.08f) else StitchSurface

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("trash_note_card_${note.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerBg),
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header Row: Category Badge & Duration / Checkbox
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isSelectionMode) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggleSelect() },
                            colors = CheckboxDefaults.colors(
                                checkedColor = WavelogsAccentOrange,
                                uncheckedColor = StitchTextSecondary
                            )
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = StitchCyanContainer
                    ) {
                        Text(
                            text = note.category,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = StitchCyanText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Text(
                    text = note.formattedDuration,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StitchTextMuted
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Title
            Text(
                text = if (note.isLocked) "Protected note" else note.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = StitchTextPrimary,
                maxLines = 1
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Date
            Text(
                text = "Recorded: $formattedDate",
                fontSize = 11.sp,
                color = StitchTextMuted
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Snippet preview
            val snippet = if (note.isLocked) {
                ""
            } else {
                (note.summary.ifBlank { note.transcript }).take(140)
            }
            if (snippet.isNotBlank()) {
                Text(
                    text = if (snippet.length >= 140) "$snippet..." else snippet,
                    fontSize = 12.sp,
                    color = StitchTextSecondary,
                    lineHeight = 17.sp,
                    maxLines = 2
                )
                Spacer(modifier = Modifier.height(12.dp))
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }

            // Action Buttons: Restore & Delete Permanently
            if (!isSelectionMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onRestore,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StitchCyan),
                        border = BorderStroke(1.dp, StitchCyan.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("restore_note_button_${note.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = StitchCyan
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Restore",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StitchCyan
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Button(
                        onClick = onDeletePermanently,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StitchRedContainer),
                        modifier = Modifier.testTag("delete_permanently_button_${note.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = StitchRed
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Delete Forever",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StitchRed
                        )
                    }
                }
            }
        }
    }
}
