package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.comphttps://github.com/mekuannt-zelalem/EchoNotes/pull/15/conflict?name=app%252Fsrc%252Fmain%252Fjava%252Fcom%252Fexample%252Fui%252Fdashboard%252FDashboardScreen.kt&ancestor_oid=ac4f1d6b5eeb4b31eeb368ca08eafe4f5a084c05&base_oid=3fa69d0d0de8fd54190be0b199dc15e0ef50866c&head_oid=a3a93cae6008b9fa3c721434824e3115e4c95d45ose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.files.NoteExporter
import com.example.domain.model.Note
import com.example.ui.auth.AuthDialog
import com.example.ui.auth.AuthViewModel
import com.example.ui.components.BottomNavigationBar
import com.example.ui.navigation.Screen
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onNavigateToRecord: () -> Unit,
    onNavigateToDetail: (String) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToTasks: () -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    var searchVisible by remember { mutableStateOf(false) }
    var showAuthDialog by remember { mutableStateOf(false) }
    val authViewModel = remember { AuthViewModel(viewModel.repository) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var selectedNoteIds by remember { mutableStateOf(emptySet<String>()) }
    var actionNote by remember { mutableStateOf<Note?>(null) }
    var renamingNote by remember { mutableStateOf<Note?>(null) }
    val isSelectionMode = selectedNoteIds.isNotEmpty()

    if (showAuthDialog) {
        AuthDialog(
            viewModel = authViewModel,
            onDismiss = { showAuthDialog = false }
        )
    }

    if (renamingNote != null) {
        val note = renamingNote!!
        var textValue by remember(note.id) { mutableStateOf(note.title) }
        AlertDialog(
            onDismissRequest = { renamingNote = null },
            containerColor = StitchSurface,
            title = {
                Text("Rename Recording", color = StitchTextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { textValue = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = WavelogsAccentOrange,
                        unfocusedBorderColor = StitchCardOutline,
                        focusedTextColor = StitchTextPrimary,
                        unfocusedTextColor = StitchTextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val newTitle = textValue.trim()
                        renamingNote = null
                        if (newTitle.isNotBlank()) {
                            viewModel.renameNote(note.id, newTitle)
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Recording renamed")
                            }
                        }
                    }
                ) {
                    Text("Save", color = WavelogsAccentOrange, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingNote = null }) {
                    Text("Cancel", color = StitchTextSecondary)
                }
            }
        )
    }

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

                // Rename Option
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val n = actionNote
                            actionNote = null
                            renamingNote = n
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
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            tint = StitchTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Rename Recording",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StitchTextPrimary
                        )
                        Text(
                            text = "Change the title of this voice note",
                            fontSize = 12.sp,
                            color = StitchTextSecondary
                        )
                    }
                }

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

                // Delete Option (Move to Trash)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val n = actionNote
                            actionNote = null
                            if (n != null) {
                                viewModel.deleteNote(n.id)
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Recording moved to Trash")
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
                            .background(StitchRedContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = StitchRed,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Move to Trash",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StitchRed
                        )
                        Text(
                            text = "Can be restored anytime from Trash",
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
                            text = "Select multiple recordings to delete or share",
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
            .background(StitchBackground),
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
                                    val allVisibleIds = uiState.notes.map { it.id }.toSet()
                                    selectedNoteIds = if (selectedNoteIds.containsAll(allVisibleIds)) {
                                        emptySet()
                                    } else {
                                        allVisibleIds
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (selectedNoteIds.containsAll(uiState.notes.map { it.id }.toSet())) Icons.Default.Deselect else Icons.Default.SelectAll,
                                    contentDescription = "Select All",
                                    tint = StitchTextPrimary
                                )
                            }

                            // Share Selected
                            IconButton(
                                onClick = {
                                    val notesToShare = uiState.notes.filter { it.id in selectedNoteIds }
                                    NoteExporter.shareMultipleNotes(context, notesToShare)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Share Selected",
                                    tint = StitchTextPrimary
                                )
                            }

                            // Delete Selected
                            IconButton(
                                onClick = {
                                    val count = selectedNoteIds.size
                                    viewModel.deleteNotes(selectedNoteIds)
                                    selectedNoteIds = emptySet()
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("$count ${if (count == 1) "recording" else "recordings"} moved to Trash")
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete Selected",
                                    tint = StitchRed
                                )
                            }
                        }
                    }
                }
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StitchBackground.copy(alpha = 0.9f)),
                    color = StitchBackground.copy(alpha = 0.9f),
                    shadowElevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(WavelogsAccentOrangeContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = null,
                                        tint = WavelogsAccentOrange,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = "EchoNotes",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StitchTextPrimary
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = StitchSurface,
                                    border = BorderStroke(1.dp, StitchCardOutline)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(StitchGreen)
                                        )
                                        Text(
                                            text = if (syncStatus.isSignedIn) "Synced" else "Local",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = StitchTextPrimary
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { showAuthDialog = true },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(StitchSurface)
                                        .border(1.dp, StitchCardOutline, CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = "Account",
                                        tint = WavelogsAccentOrange,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { searchVisible = !searchVisible },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(StitchSurface)
                                        .border(1.dp, StitchCardOutline, CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "Search",
                                        tint = StitchTextPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                IconButton(
                                    onClick = onNavigateToRecord,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(StitchSurface)
                                        .border(1.dp, StitchCardOutline, CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "New Recording",
                                        tint = StitchTextPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        if (searchVisible) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = viewModel::onSearchQueryChanged,
                                placeholder = {
                                    Text(
                                        text = "Search previous recordings...",
                                        color = StitchTextSecondary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = StitchTextSecondary
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = StitchSurface,
                                    unfocusedContainerColor = StitchSurface,
                                    focusedBorderColor = WavelogsAccentOrange,
                                    unfocusedBorderColor = StitchCardOutline,
                                    focusedTextColor = StitchTextPrimary,
                                    unfocusedTextColor = StitchTextPrimary
                                ),
                                singleLine = true
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            Box {
                if (!isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .offset(y = (-92.dp)),
                        contentAlignment = Alignment.TopEnd
                    ) {
                        FloatingActionButton(
                            onClick = onNavigateToRecord,
                            containerColor = WavelogsAccentOrange,
                            contentColor = Color.White,
                            shape = CircleShape,
                            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp),
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Start new recording",
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                BottomNavigationBar(
                    currentRoute = Screen.Dashboard.route,
                    onNavigate = onNavigate
                )
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(StitchBackground),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Category Filter Chips
            item {
                val categories = listOf("All", "Meetings", "Ideas", "Tasks", "Personal")
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(categories) { category ->
                        val selected = uiState.selectedCategory.equals(category, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) WavelogsAccentOrange else StitchSurface,
                            border = BorderStroke(
                                1.dp,
                                if (selected) WavelogsAccentOrange else StitchCardOutline
                            ),
                            modifier = Modifier.clickable { viewModel.onCategorySelected(category) }
                        ) {
                            Text(
                                text = category,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else StitchTextPrimary
                            )
                        }
                    }
                }
            }

            // Section Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Previous Recordings",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = StitchTextPrimary
                    )
                    Text(
                        text = "${uiState.notes.size} ${if (uiState.notes.size == 1) "recording" else "recordings"}",
                        fontSize = 13.sp,
                        color = StitchTextSecondary
                    )
                }
            }

            if (uiState.notes.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 60.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "No recordings found",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = StitchTextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tap the record button below to start your first voice note.",
                            fontSize = 14.sp,
                            color = StitchTextSecondary
                        )
                    }
                }
            } else {
                items(uiState.notes, key = Note::id) { note ->
                    val isSelected = note.id in selectedNoteIds
                    NoteCard(
                        note = note,
                        isSelected = isSelected,
                        isSelectionMode = isSelectionMode,
                        onClick = {
                            if (isSelectionMode) {
                                selectedNoteIds = if (isSelected) {
                                    selectedNoteIds - note.id
                                } else {
                                    selectedNoteIds + note.id
                                }
                            } else {
                                onNavigateToDetail(note.id)
                            }
                        },
                        onLongClick = {
                            if (isSelectionMode) {
                                selectedNoteIds = if (isSelected) {
                                    selectedNoteIds - note.id
                                } else {
                                    selectedNoteIds + note.id
                                }
                            } else {
                                actionNote = note
                            }
                        },
                        onToggleSelect = {
                            selectedNoteIds = if (isSelected) {
                                selectedNoteIds - note.id
                            } else {
                                selectedNoteIds + note.id
                            }
                        }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(140.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(
    note: Note,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelect: () -> Unit
) {
    val dateStr = remember(note.timestamp) {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(note.timestamp))
    }
    val wordCount = remember(note.transcript, note.summary) {
        val text = if (note.transcript.isNotBlank()) note.transcript else note.summary
        if (text.isBlank()) "0 words" else "${text.split(Regex("\\s+")).size} words"
    }

    val borderColor = if (isSelected) WavelogsAccentOrange else StitchCardOutline
    val containerBg = if (isSelected) WavelogsAccentOrange.copy(alpha = 0.08f) else StitchSurface

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerBg),
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor)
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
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
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(StitchSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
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
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = note.title.ifBlank { "Untitled Recording" },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = StitchTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!isSelectionMode) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(StitchSurfaceVariant)
                                    .clickable { onClick() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Play recording",
                                    tint = StitchTextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = StitchTextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = dateStr,
                            fontSize = 12.sp,
                            color = StitchTextSecondary
                        )
                        Text(text = "•", fontSize = 12.sp, color = StitchTextSecondary)
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = StitchTextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = wordCount,
                            fontSize = 12.sp,
                            color = StitchTextSecondary
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(StitchCardOutline)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StitchSurfaceVariant
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = StitchTextSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = note.formattedDuration,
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

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = WavelogsAccentOrange.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = note.category,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WavelogsAccentOrange
                        )
                    }
                }

            // Bottom Row: Duration Badge, Category Pill, Sync Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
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
val WavelogsAccentOrangeContainer = Color(0xFF381810)
