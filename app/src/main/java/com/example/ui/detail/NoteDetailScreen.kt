package com.example.ui.detail

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.isActive
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ActionItem
import com.example.domain.model.Note
import com.example.ui.components.BottomNavigationBar
import com.example.ui.navigation.Screen
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NoteDetailScreen(
    viewModel: NoteDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToChat: (String) -> Unit,
    onNavigateToEdit: (String) -> Unit = {},
    onNavigate: (String) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val note = uiState.note
    var selectedTab by remember { mutableStateOf(0) } // 0: Summary, 1: Transcript, 2: Action Items
    var isTranscriptExpanded by rememberSaveable { mutableStateOf(false) }
    var playbackSpeed by remember { mutableStateOf("1.0x") }
    val speeds = listOf("1.0x", "1.25x", "1.5x", "2.0x")
    var speedIndex by remember { mutableStateOf(0) }

    val context = LocalContext.current

    val dateStr = remember(note?.timestamp) {
        if (note != null) SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(note.timestamp)) else "Oct 11, 2026"
    }

    val wordCount = remember(note?.transcript, note?.summary) {
        val text = if (note == null || note.transcript.isBlank()) note?.summary.orEmpty() else note.transcript
        if (text.isBlank()) "4,250 words" else "${text.split(Regex("\\s+")).size} words"
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(StitchBackground),
        containerColor = StitchBackground,
        topBar = {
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
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(StitchSurface)
                            .border(1.dp, StitchCardOutline, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = StitchTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Text(
                        text = "Note Detail",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = StitchTextPrimary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(StitchSurface)
                                .border(1.dp, StitchCardOutline, CircleShape)
                                .clickable {
                                    note?.let {
                                        val sendIntent = Intent().apply {
                                            action = Intent.ACTION_SEND
                                            putExtra(Intent.EXTRA_TITLE, it.title)
                                            putExtra(Intent.EXTRA_TEXT, "${it.title}\n\n${it.summary.ifBlank { it.transcript }}")
                                            type = "text/plain"
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Share Note"))
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.IosShare,
                                contentDescription = "Share",
                                tint = StitchTextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(StitchSurface)
                                .border(1.dp, StitchCardOutline, CircleShape)
                                .clickable {
                                    note?.let { currentNote ->
                                        val uri = com.example.data.local.files.NoteExporter
                                            .saveTranscriptToDownloads(context, currentNote)
                                        android.widget.Toast.makeText(
                                            context,
                                            "Transcript saved to Downloads/EchoNotes",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            putExtra(Intent.EXTRA_SUBJECT, "${currentNote.title} transcript")
                                        }
                                        context.startActivity(
                                            Intent.createChooser(sendIntent, "Export transcript")
                                        )
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreHoriz,
                                contentDescription = "Export transcript file",
                                tint = StitchTextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            Box {
                // Floating Coral-Orange Pill CTA: Chat with Note
                if (note != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .offset(y = (-92.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Button(
                            onClick = { onNavigateToChat(note.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = WavelogsAccentOrange),
                            shape = RoundedCornerShape(26.dp),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Chat,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Chat with Note",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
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
            // Note Header
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = note?.title?.ifBlank { "What Is An LLM?" } ?: "What Is An LLM?",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = StitchTextPrimary
                    )
                    Text(
                        text = "$dateStr • ${note?.formattedDuration ?: "2 min 38 sec"} • $wordCount",
                        fontSize = 12.sp,
                        color = StitchTextSecondary
                    )
                }
            }

            // Audio Player Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = StitchSurface),
                    border = BorderStroke(1.dp, StitchCardOutline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = viewModel::togglePlayPause,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = WavelogsAccentOrange),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (uiState.playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            // Waveform Scrubber
                            AudioPlaybackWaveform(
                                isPlaying = uiState.playerState.isPlaying,
                                currentPositionMs = uiState.playerState.currentPositionMs,
                                durationMs = uiState.playerState.durationMs,
                                onSeek = viewModel::seekTo,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val posMin = uiState.playerState.currentPositionMs / 1000 / 60
                            val posSec = (uiState.playerState.currentPositionMs / 1000) % 60
                            val durMin = (uiState.playerState.durationMs / 1000) / 60
                            val durSec = (uiState.playerState.durationMs / 1000) % 60
                            Text(
                                text = String.format(Locale.getDefault(), "%02d:%02d / %02d:%02d", posMin, posSec, durMin, durSec),
                                fontSize = 12.sp,
                                color = StitchTextSecondary
                            )

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = StitchSurfaceVariant,
                                modifier = Modifier.clickable {
                                    speedIndex = (speedIndex + 1) % speeds.size
                                    playbackSpeed = speeds[speedIndex]
                                }
                            ) {
                                Text(
                                    text = playbackSpeed,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = StitchTextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Segmented Pill Tab Switcher
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = StitchSurfaceVariant,
                    border = BorderStroke(1.dp, StitchCardOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val tabs = listOf("Summary", "Transcript", "Action Items")
                        tabs.forEachIndexed { index, tabTitle ->
                            val selected = selectedTab == index
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (selected) StitchTextPrimary else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedTab = index }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = tabTitle,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (selected) StitchBackground else StitchTextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Tab Content
            when (selectedTab) {
                0 -> {
                    // Summary Tab
                    item {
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
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(20.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(WavelogsAccentOrange)
                                    )
                                    Text(
                                        text = "Executive Summary",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchTextPrimary
                                    )
                                }

                                Text(
                                    text = note?.summary?.ifBlank { "Large Language Models (LLMs) are deep neural networks trained on vast text corpora to predict and generate human-like language. By leveraging transformer architectures and self-attention mechanisms, they capture long-range context, enabling reasoning, summarization, and code generation across diverse domains." }
                                        ?: "Large Language Models (LLMs) are deep neural networks trained on vast text corpora to predict and generate human-like language.",
                                    fontSize = 14.sp,
                                    color = StitchTextSecondary,
                                    lineHeight = 22.sp
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(StitchCardOutline)
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Key Takeaways",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchTextPrimary
                                    )

                                    val takeaways = note?.keyTakeaways.takeIf { !it.isNullOrEmpty() } ?: listOf(
                                        "Transformers process tokens in parallel rather than sequentially, dramatically improving training efficiency.",
                                        "Pre-training builds broad world knowledge, while fine-tuning and RLHF align outputs with user intent.",
                                        "Context window size and retrieval-augmented generation (RAG) govern factual accuracy in production."
                                    )

                                    takeaways.forEach { takeaway ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 6.dp)
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(WavelogsAccentOrange)
                                            )
                                            Text(
                                                text = takeaway,
                                                fontSize = 14.sp,
                                                color = StitchTextSecondary,
                                                lineHeight = 20.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Action Items Card inside Summary Tab
                    item {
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
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Action Items",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchTextPrimary
                                    )
                                    val actionItems = note?.actionItems.orEmpty()
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = StitchSurfaceVariant
                                    ) {
                                        Text(
                                            text = "${actionItems.size} tasks",
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            fontSize = 12.sp,
                                            color = StitchTextSecondary
                                        )
                                    }
                                }

                                val actionItems = note?.actionItems.takeIf { !it.isNullOrEmpty() } ?: listOf(
                                    ActionItem(id = "1", title = "Share transformer architecture diagram with the product engineering team", isCompleted = true),
                                    ActionItem(id = "2", title = "Benchmark RAG latency vs. fine-tuned small models for Q4 roadmap", isCompleted = false),
                                    ActionItem(id = "3", title = "Draft glossary of key LLM terms for onboarding documentation", isCompleted = false)
                                )

                                actionItems.forEach { item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { },
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = item.isCompleted,
                                            onCheckedChange = { },
                                            colors = CheckboxDefaults.colors(checkedColor = WavelogsAccentOrange)
                                        )
                                        Text(
                                            text = item.title,
                                            fontSize = 14.sp,
                                            color = StitchTextPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    // Transcript Tab
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isTranscriptExpanded = !isTranscriptExpanded },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = StitchSurface),
                            border = BorderStroke(1.dp, StitchCardOutline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { isTranscriptExpanded = !isTranscriptExpanded }
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Transcript Timeline",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchTextPrimary
                                    )
                                    Text(
                                        text = if (isTranscriptExpanded) "Tap to collapse" else "Tap to show all",
                                        fontSize = 12.sp,
                                        color = WavelogsAccentOrange,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                val transcript = note?.transcript?.ifBlank {
                                    "So when people ask what an LLM actually is, the simplest way to frame it is a statistical engine for language that has learned structure, nuance, and reasoning patterns from billions of documents.\n\nThe breakthrough came with the transformer architecture. Instead of reading word by word, self-attention lets the model weigh relationships between every token in a passage simultaneously."
                                } ?: "No transcript available."

                                Text(
                                    text = transcript,
                                    fontSize = 14.sp,
                                    color = StitchTextSecondary,
                                    lineHeight = 22.sp,
                                    maxLines = if (isTranscriptExpanded) Int.MAX_VALUE else 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                2 -> {
                    // Action Items Tab
                    item {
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
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(
                                    text = "All Action Items",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StitchTextPrimary
                                )

                                val actionItems = note?.actionItems.takeIf { !it.isNullOrEmpty() } ?: listOf(
                                    ActionItem(id = "1", title = "Share transformer architecture diagram with the product engineering team", isCompleted = true),
                                    ActionItem(id = "2", title = "Benchmark RAG latency vs. fine-tuned small models for Q4 roadmap", isCompleted = false),
                                    ActionItem(id = "3", title = "Draft glossary of key LLM terms for onboarding documentation", isCompleted = false)
                                )

                                actionItems.forEach { item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { },
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = item.isCompleted,
                                            onCheckedChange = { },
                                            colors = CheckboxDefaults.colors(checkedColor = WavelogsAccentOrange)
                                        )
                                        Text(
                                            text = item.title,
                                            fontSize = 14.sp,
                                            color = StitchTextPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(150.dp))
            }
        }
    }
}

@Composable
private fun AudioPlaybackWaveform(
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val barHeights = remember {
        listOf(12, 20, 28, 16, 32, 24, 16, 28, 36, 20, 12, 24, 32, 16, 24, 32, 20, 12, 28, 16, 24, 32, 20, 12, 16, 24, 16, 12)
    }

    var wavePhase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            val startTime = System.currentTimeMillis()
            val initialPhase = wavePhase
            while (isActive) {
                withFrameNanos {
                    val elapsed = (System.currentTimeMillis() - startTime) / 1000f
                    wavePhase = initialPhase + elapsed * 6f
                }
            }
        }
    }

    val progressFraction = if (durationMs > 0) {
        (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val activeIndex = (progressFraction * barHeights.size).toInt()

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        barHeights.forEachIndexed { idx, baseHeight ->
            val active = idx <= activeIndex

            val dynamicHeight = if (isPlaying) {
                val waveOffset = kotlin.math.sin(wavePhase + idx * 0.55f) * 6f
                (baseHeight + waveOffset).coerceIn(6f, 38f)
            } else {
                baseHeight.toFloat()
            }

            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(dynamicHeight.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (active) WavelogsAccentOrange else StitchSurfaceVariant)
                    .clickable {
                        val progress = idx.toFloat() / barHeights.size
                        onSeek(progress)
                    }
            )
        }
    }
}
