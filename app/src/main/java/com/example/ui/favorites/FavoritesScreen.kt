package com.example.ui.favorites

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
import com.example.domain.repository.NoteRepository
import com.example.ui.components.BottomNavigationBar
import com.example.ui.navigation.Screen
import com.example.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    noteRepository: NoteRepository,
    onNavigateBack: () -> Unit,
    onNavigateToDetail: (String) -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val favorites by noteRepository.getFavoriteNotes().collectAsState(initial = emptyList())
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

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

                // Delete Option (Move to Trash)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val n = actionNote
                            actionNote = null
                            if (n != null) {
                                coroutineScope.launch {
                                    noteRepository.deleteNote(n.id)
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
                                    val allVisibleIds = favorites.map { it.id }.toSet()
                                    selectedNoteIds = if (selectedNoteIds.containsAll(allVisibleIds)) {
                                        emptySet()
                                    } else {
                                        allVisibleIds
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (selectedNoteIds.containsAll(favorites.map { it.id }.toSet())) Icons.Default.Deselect else Icons.Default.SelectAll,
                                    contentDescription = "Select All",
                                    tint = StitchTextPrimary
                                )
                            }

                            // Share Selected
                            IconButton(
                                onClick = {
                                    val notesToShare = favorites.filter { it.id in selectedNoteIds }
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
                                    val idsToDelete = selectedNoteIds
                                    selectedNoteIds = emptySet()
                                    coroutineScope.launch {
                                        idsToDelete.forEach { noteRepository.deleteNote(it) }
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(StitchSurface)
                                    .border(1.dp, StitchCardOutline, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = WavelogsAccentOrange,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Favorites",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StitchTextPrimary
                                )
                                Text(
                                    text = "${favorites.size} saved ${if (favorites.size == 1) "note" else "notes"}",
                                    fontSize = 12.sp,
                                    color = StitchTextSecondary
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(StitchSurface)
                                    .border(1.dp, StitchCardOutline, CircleShape)
                                    .clickable { },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "Sort and filter",
                                    tint = StitchTextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(StitchSurface)
                                    .border(1.dp, StitchCardOutline, CircleShape)
                                    .clickable { },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Search",
                                    tint = StitchTextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            BottomNavigationBar(
                currentRoute = Screen.Favorites.route,
                onNavigate = onNavigate
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(StitchBackground),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (favorites.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            modifier = Modifier.size(76.dp),
                            shape = CircleShape,
                            color = StitchSurfaceVariant
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = null,
                                    tint = WavelogsAccentOrange,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = "Your favorites live here",
                            color = StitchTextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Save important notes with the heart icon to find them quickly whenever you need them.",
                            color = StitchTextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = { onNavigate(Screen.Recorder.route) },
                            colors = ButtonDefaults.buttonColors(containerColor = WavelogsAccentOrange),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Record New Note", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                items(favorites, key = Note::id) { note ->
                    val isSelected = note.id in selectedNoteIds
                    FavoriteNoteCard(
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
                        },
                        onRemove = {
                            coroutineScope.launch {
                                try {
                                    noteRepository.setNoteFavorite(note.id, false)
                                    snackbarHostState.showSnackbar("Removed from Favorites")
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    snackbarHostState.showSnackbar(
                                        "Could not remove favorite: ${error.localizedMessage ?: "Please try again."}"
                                    )
                                }
                            }
                        }
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = StitchSurface),
                        border = BorderStroke(1.dp, StitchCardOutline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BookmarkBorder,
                                contentDescription = null,
                                tint = StitchTextSecondary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "Tap the heart on any voice note to keep important transcripts pinned here for instant access.",
                                fontSize = 13.sp,
                                color = StitchTextSecondary,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                lineHeight = 19.sp
                            )
                            Button(
                                onClick = { onNavigate(Screen.Recorder.route) },
                                colors = ButtonDefaults.buttonColors(containerColor = WavelogsAccentOrange),
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Record New Note",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteNoteCard(
    note: Note,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelect: () -> Unit,
    onRemove: () -> Unit
) {
    val date = remember(note.timestamp) {
        SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date(note.timestamp))
    }
    val snippet = when {
        note.isLocked -> "Unlock this note to view its contents."
        note.summary.isNotBlank() -> note.summary
        note.transcript.isNotBlank() -> note.transcript
        else -> "Audio saved; transcript is processing or unavailable."
    }

    val iconVector = when (note.category.lowercase(Locale.ROOT)) {
        "lectures", "study" -> Icons.Default.School
        "ideas", "brainstorm" -> Icons.Default.Lightbulb
        else -> Icons.Default.GraphicEq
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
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
                        imageVector = iconVector,
                        contentDescription = null,
                        tint = WavelogsAccentOrange,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (note.isLocked) "Protected note" else note.title.ifBlank { "Untitled Recording" },
                    color = StitchTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = date,
                    color = StitchTextSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = snippet,
                    color = StitchTextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StitchSurfaceVariant
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(WavelogsAccentOrange)
                        )
                        Text(
                            text = "${note.category} • ${note.formattedDuration}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StitchTextPrimary
                        )
                    }
                }
            }

            if (!isSelectionMode) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = "Remove from Favorites",
                        tint = WavelogsAccentOrange
                    )
                }
            }
        }
    }
}
