package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.BottomNavigationBar
import com.example.ui.navigation.Screen
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

data class VoiceModelItem(
    val id: String,
    val name: String,
    val sizeMb: Int,
    val repoUrl: String,
    val description: String,
    val tags: List<String>,
    val version: String = "v2.4"
)

@Composable
fun OfflineVoiceModelsScreen(
    currentRoute: String,
    onNavigateBack: () -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    var selectedModelId by remember { mutableStateOf("addis-scribe") }
    var downloadedModels by remember { mutableStateOf(setOf("addis-scribe", "openwhisper-turbo")) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf("all") }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableStateOf(0) }

    val coroutineScope = rememberCoroutineScope()

    val models = listOf(
        VoiceModelItem(
            id = "addis-scribe",
            name = "Addis Scribe Streaming",
            sizeMb = 420,
            repoUrl = "huggingface.co/addis-ai/addis-scribe-streaming",
            description = "Low-latency streaming speech-to-text tuned for Amharic, English, and multilingual code-switching.",
            tags = listOf("Streaming", "Multilingual"),
            version = "v2.4"
        ),
        VoiceModelItem(
            id = "openwhisper-turbo",
            name = "OpenWhisper Large v3 Turbo",
            sizeMb = 760,
            repoUrl = "huggingface.co/openai/whisper-large-v3-turbo",
            description = "High-accuracy 99-language transcription model with fast quantized inference for long lectures and meetings.",
            tags = listOf("99 Languages", "Q8 Quantized"),
            version = "v3.0"
        ),
        VoiceModelItem(
            id = "openwhisper-small",
            name = "OpenWhisper Small",
            sizeMb = 244,
            repoUrl = "huggingface.co/openai/whisper-small",
            description = "Lightweight multilingual model ideal for battery-efficient live captions and quick voice memos.",
            tags = listOf("Streaming", "Low RAM"),
            version = "v1.2"
        ),
        VoiceModelItem(
            id = "distil-whisper",
            name = "Distil-Whisper English v3",
            sizeMb = 590,
            repoUrl = "huggingface.co/distil-whisper/distil-large-v3",
            description = "6x faster distilled English transcription with near-identical word error rate to Whisper Large v3.",
            tags = listOf("6x Faster", "English"),
            version = "v3.1"
        )
    )

    val totalDownloadedMb = models.filter { it.id in downloadedModels }.sumOf { it.sizeMb }
    val storageGb = (totalDownloadedMb / 1000.0)
    val storagePct = (totalDownloadedMb / 4000.0).toFloat().coerceIn(0f, 1f)

    val activeModel = models.firstOrNull { it.id == selectedModelId }?.name ?: "Addis Scribe Streaming"

    val filteredModels = models.filter { model ->
        val matchesSearch = model.name.contains(searchQuery, ignoreCase = true) ||
            model.description.contains(searchQuery, ignoreCase = true) ||
            model.repoUrl.contains(searchQuery, ignoreCase = true)
        val matchesFilter = when (activeFilter) {
            "downloaded" -> model.id in downloadedModels
            "streaming" -> model.tags.any { it.equals("Streaming", ignoreCase = true) }
            "multilingual" -> model.tags.any { it.equals("Multilingual", ignoreCase = true) || it.equals("99 Languages", ignoreCase = true) }
            else -> true
        }
        matchesSearch && matchesFilter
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
                    .background(StitchBackground.copy(alpha = 0.95f)),
                color = StitchBackground.copy(alpha = 0.95f),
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
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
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
                                contentDescription = "Back to Settings",
                                tint = StitchTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column {
                            Text(
                                text = "Offline Voice Models",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = StitchTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Hugging Face Hub · On-Device STT",
                                fontSize = 12.sp,
                                color = StitchTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = { },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(StitchSurface)
                            .border(1.dp, StitchCardOutline, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Refresh",
                            tint = StitchTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        },
        bottomBar = {
            BottomNavigationBar(
                currentRoute = currentRoute,
                onNavigate = onNavigate
            )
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
            // Active Model & Local Storage Summary Card
            item {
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
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF381810)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = null,
                                        tint = WavelogsAccentOrange,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ACTIVE VOICE ENGINE",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchTextSecondary,
                                        letterSpacing = 0.8.sp
                                    )
                                    Text(
                                        text = activeModel,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF0E293D),
                                border = BorderStroke(1.dp, Color(0xFF0284C7).copy(alpha = 0.4f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(StitchCyan)
                                    )
                                    Text(
                                        text = "Ready",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFBAE6FD)
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, StitchCardOutline, RoundedCornerShape(12.dp))
                                .background(StitchSurfaceVariant, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "On-device model storage",
                                    fontSize = 13.sp,
                                    color = StitchTextSecondary
                                )
                                Text(
                                    text = String.format(Locale.getDefault(), "%.2f GB / 4.0 GB", storageGb),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StitchTextPrimary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { storagePct },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = WavelogsAccentOrange,
                                trackColor = StitchSurface
                            )
                        }
                    }
                }
            }

            // Search Input & Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = "Search Hugging Face models...",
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
                        shape = RoundedCornerShape(24.dp),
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

                    val filters = listOf("all" to "All Models", "downloaded" to "Downloaded", "streaming" to "Streaming", "multilingual" to "Multilingual")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filters) { (key, label) ->
                            val selected = activeFilter == key
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (selected) WavelogsAccentOrange else StitchSurface,
                                border = BorderStroke(1.dp, if (selected) WavelogsAccentOrange else StitchCardOutline),
                                modifier = Modifier.clickable { activeFilter = key }
                            ) {
                                Text(
                                    text = label,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else StitchTextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Model List
            items(filteredModels, key = VoiceModelItem::id) { model ->
                val isSelected = model.id == selectedModelId
                val isDownloaded = model.id in downloadedModels
                val isDownloading = downloadingId == model.id

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = StitchSurface),
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) WavelogsAccentOrange else StitchCardOutline
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = model.name,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, false)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = StitchSurfaceVariant
                                    ) {
                                        Text(
                                            text = "${model.sizeMb} MB",
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = StitchTextPrimary
                                        )
                                    }
                                }
                                Text(
                                    text = model.repoUrl,
                                    fontSize = 12.sp,
                                    color = StitchTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Text(
                            text = model.description,
                            fontSize = 14.sp,
                            color = StitchTextSecondary,
                            lineHeight = 20.sp
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            model.tags.forEach { tag ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = StitchSurfaceVariant
                                ) {
                                    Text(
                                        text = tag,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        fontSize = 11.sp,
                                        color = StitchTextSecondary
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = StitchSurfaceVariant
                            ) {
                                Text(
                                    text = model.version,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    fontSize = 11.sp,
                                    color = StitchTextSecondary
                                )
                            }
                        }

                        if (isDownloading) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Downloading from Hugging Face...",
                                        fontSize = 12.sp,
                                        color = StitchTextSecondary
                                    )
                                    Text(
                                        text = "$downloadProgress%",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchTextPrimary
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { downloadProgress / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = WavelogsAccentOrange,
                                    trackColor = StitchSurfaceVariant
                                )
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
                            // Status label
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = WavelogsAccentOrange,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Selected",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = WavelogsAccentOrange
                                    )
                                } else if (isDownloaded) {
                                    Icon(
                                        imageVector = Icons.Default.OfflinePin,
                                        contentDescription = null,
                                        tint = StitchTextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Downloaded",
                                        fontSize = 13.sp,
                                        color = StitchTextSecondary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.CloudQueue,
                                        contentDescription = null,
                                        tint = StitchTextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Not Downloaded",
                                        fontSize = 13.sp,
                                        color = StitchTextSecondary
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isDownloaded && !isSelected) {
                                    IconButton(
                                        onClick = {
                                            downloadedModels = downloadedModels - model.id
                                            if (selectedModelId == model.id) {
                                                selectedModelId = downloadedModels.firstOrNull() ?: "addis-scribe"
                                            }
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Delete model",
                                            tint = StitchTextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                if (isSelected) {
                                    Button(
                                        onClick = { },
                                        enabled = false,
                                        shape = RoundedCornerShape(20.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = WavelogsAccentOrange,
                                            disabledContainerColor = WavelogsAccentOrange
                                        ),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Selected", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else if (isDownloaded) {
                                    Button(
                                        onClick = { selectedModelId = model.id },
                                        shape = RoundedCornerShape(20.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = StitchSurfaceVariant,
                                            contentColor = StitchTextPrimary
                                        ),
                                        border = BorderStroke(1.dp, StitchCardOutline),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Text("Set Selected", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            downloadingId = model.id
                                            downloadProgress = 0
                                            coroutineScope.launch {
                                                for (p in 20..100 step 20) {
                                                    delay(250L)
                                                    downloadProgress = p
                                                }
                                                downloadedModels = downloadedModels + model.id
                                                downloadingId = null
                                            }
                                        },
                                        enabled = !isDownloading,
                                        shape = RoundedCornerShape(20.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = StitchSurfaceVariant,
                                            contentColor = StitchTextPrimary
                                        ),
                                        border = BorderStroke(1.dp, StitchCardOutline),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Download", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(40.dp))
            }
        }
    }
}
