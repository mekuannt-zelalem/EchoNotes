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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.speech.model.ModelDownloadStatus
import com.example.data.speech.model.WhisperModelSpec
import com.example.ui.components.BottomNavigationBar
import com.example.ui.theme.*
import java.util.Locale

@Composable
fun OfflineVoiceModelsScreen(
    currentRoute: String,
    onNavigateBack: () -> Unit,
    onNavigate: (String) -> Unit = {},
    viewModel: OfflineVoiceModelsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var showDeleteAddisDialog by remember { mutableStateOf(false) }

    val models = uiState.models
    val selectedModelId = uiState.selectedModelId
    val statusMap = uiState.statusMap

    val activeModel = models.firstOrNull { it.id == selectedModelId }?.name ?: "Whisper Base Multilingual"
    val isSelectedModelDownloaded = statusMap[selectedModelId] is ModelDownloadStatus.Downloaded

    val totalUsedMb = (uiState.usedStorageBytes / (1024.0 * 1024.0))
    val availableGb = (uiState.availableStorageBytes / (1024.0 * 1024.0 * 1024.0))

    val filteredModels = models.filter { model ->
        val matchesSearch = model.name.contains(uiState.searchQuery, ignoreCase = true) ||
            model.description.contains(uiState.searchQuery, ignoreCase = true) ||
            model.repoUrl.contains(uiState.searchQuery, ignoreCase = true)
        val status = statusMap[model.id]
        val isDownloaded = status is ModelDownloadStatus.Downloaded
        val matchesFilter = when (uiState.activeFilter) {
            "downloaded" -> isDownloaded
            "multilingual" -> model.tags.any {
                it.contains("Multilingual", ignoreCase = true) ||
                    it.contains("Languages", ignoreCase = true) ||
                    it.contains("Amharic", ignoreCase = true)
            }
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
                                text = "Hugging Face Hub ┬╖ Whisper.cpp GGML",
                                fontSize = 12.sp,
                                color = StitchTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.refreshStorage() },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(StitchSurface)
                            .border(1.dp, StitchCardOutline, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Refresh Status",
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(StitchBackground)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StitchBackground),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Active Engine & Device Storage Summary Card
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
                                            text = "SELECTED OFFLINE MODEL",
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
                                    color = if (isSelectedModelDownloaded) Color(0xFF0E293D) else Color(0xFF381810),
                                    border = BorderStroke(1.dp, if (isSelectedModelDownloaded) Color(0xFF0284C7).copy(alpha = 0.4f) else WavelogsAccentOrange.copy(alpha = 0.4f))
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
                                                .background(if (isSelectedModelDownloaded) StitchCyan else WavelogsAccentOrange)
                                        )
                                        Text(
                                            text = if (isSelectedModelDownloaded) "Installed" else "Not Installed",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isSelectedModelDownloaded) Color(0xFFBAE6FD) else Color(0xFFFFDBCF)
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
                                        text = "Models: ${String.format(Locale.getDefault(), "%.1f MB", totalUsedMb)}",
                                        fontSize = 13.sp,
                                        color = StitchTextSecondary
                                    )
                                    Text(
                                        text = String.format(Locale.getDefault(), "Free storage: %.2f GB", availableGb),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchTextPrimary
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = {
                                        if (uiState.availableStorageBytes > 0) {
                                            (uiState.usedStorageBytes.toFloat() / (uiState.usedStorageBytes + uiState.availableStorageBytes)).coerceIn(0f, 1f)
                                        } else 0f
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = WavelogsAccentOrange,
                                    trackColor = StitchSurface
                                )
                                uiState.errorMessage?.let { error ->
                                    Text(
                                        text = error,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                // Search Input & Filter Chips
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = { viewModel.setSearchQuery(it) },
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

                        val filters = listOf("all" to "All Models", "downloaded" to "Downloaded", "multilingual" to "Multilingual")
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filters) { (key, label) ->
                                val selected = uiState.activeFilter == key
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (selected) WavelogsAccentOrange else StitchSurface,
                                    border = BorderStroke(1.dp, if (selected) WavelogsAccentOrange else StitchCardOutline),
                                    modifier = Modifier.clickable { viewModel.setActiveFilter(key) }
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



                // Separate local Addis Scribe model
                item(key = "addis-scribe-model") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = StitchSurface),
                        border = BorderStroke(1.dp, StitchCardOutline)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "ADDIS SCRIBE - AMHARIC OFFLINE",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = WavelogsAccentOrange
                            )
                            Text(
                                text = "Addis Scribe Streaming Q5_K",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = StitchTextPrimary
                            )
                            Text(
                                text = "Addis Scribe model download is available, but the native arm64 live engine wrapper is not yet packaged. " +
                                    "Download Whisper Small for working Amharic Accurate STT in this build.",
                                fontSize = 13.sp,
                                color = StitchTextSecondary
                            )

                            if (!uiState.addisSupported) {
                                Text(
                                    text = "This device does not meet the model's ARM64 or Android version requirements.",
                                    color = MaterialTheme.colorScheme.error,
                                    fontSize = 13.sp
                                )
                            } else {
                                when (val addisStatus = uiState.addisStatus) {
                                    ModelDownloadStatus.NotDownloaded -> {
                                        Button(
                                            onClick = { viewModel.startAddisDownload() },
                                            modifier = Modifier.fillMaxWidth(),
                                            enabled = true,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = WavelogsAccentOrange
                                            )
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Download Addis Scribe")
                                        }
                                    }

                                    is ModelDownloadStatus.Downloading -> {
                                        Text(
                                            text = "Downloading: ${addisStatus.progressPercent}%",
                                            color = StitchTextPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        LinearProgressIndicator(
                                            progress = { (addisStatus.progressPercent / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(
                                            text = "${addisStatus.bytesDownloaded / (1024 * 1024)} MB of " +
                                                "${addisStatus.totalBytes / (1024 * 1024)} MB",
                                            fontSize = 12.sp,
                                            color = StitchTextSecondary
                                        )
                                        OutlinedButton(
                                            onClick = { viewModel.cancelAddisDownload() },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Cancel download")
                                        }
                                    }

                                    is ModelDownloadStatus.Downloaded -> {
                                        Text(
                                            text = "Installed and verified",
                                            color = Color(0xFF16A34A),
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Storage used: ${"%.1f".format(Locale.US, uiState.addisUsedStorageBytes / (1024.0 * 1024.0))} MB",
                                            color = StitchTextSecondary,
                                            fontSize = 12.sp
                                        )
                                        OutlinedButton(
                                            onClick = { showDeleteAddisDialog = true },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Remove downloaded model")
                                        }
                                    }

                                    is ModelDownloadStatus.Failed -> {
                                        Text(
                                            text = addisStatus.errorMessage,
                                            color = MaterialTheme.colorScheme.error,
                                            fontSize = 13.sp
                                        )
                                        Button(
                                            onClick = { viewModel.startAddisDownload() },
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = WavelogsAccentOrange
                                            )
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Retry download")
                                        }
                                        if (addisStatus.hasLocalFile) {
                                            TextButton(
                                                onClick = { showDeleteAddisDialog = true }
                                            ) {
                                                Text("Delete incomplete model file")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showDeleteAddisDialog) {
                        AlertDialog(
                            onDismissRequest = { showDeleteAddisDialog = false },
                            title = { Text("Delete Addis Scribe model?") },
                            text = {
                                Text("This removes the downloaded Addis Scribe model from this device. You can download it again later.")
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        viewModel.deleteAddisModel()
                                        showDeleteAddisDialog = false
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error
                                    )
                                ) {
                                    Text("Delete", color = Color.White)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showDeleteAddisDialog = false }) {
                                    Text("Cancel")
                                }
                            }
                        )
                    }
                }

                // Restored legacy Whisper Tiny (GGML content stored as whisper-tiny.onnx)
                item(key = "legacy-whisper-tiny") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = StitchSurface),
                        border = BorderStroke(1.dp, StitchCardOutline)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "LEGACY WHISPER TINY",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = WavelogsAccentOrange
                            )
                            Text(
                                text = "whisper-tiny.onnx (restored)",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = StitchTextPrimary
                            )
                            Text(
                                text = "Optional fast multilingual GGML Tiny model verified by SHA-256. Used by legacy Whisper transcription when selected.",
                                fontSize = 13.sp,
                                color = StitchTextSecondary
                            )

                            if (uiState.legacyTinyDownloading) {
                                Text(
                                    text = "Downloading: ${(uiState.legacyTinyProgress * 100).toInt()}%",
                                    fontWeight = FontWeight.SemiBold,
                                    color = StitchTextPrimary
                                )
                                LinearProgressIndicator(
                                    progress = { uiState.legacyTinyProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedButton(
                                    onClick = { viewModel.cancelLegacyTinyDownload() },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Cancel download")
                                }
                            } else if (uiState.legacyTinyInstalled) {
                                Text(
                                    text = "Installed and verified",
                                    color = Color(0xFF16A34A),
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedButton(
                                    onClick = { viewModel.deleteLegacyTinyModel() },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Remove legacy model")
                                }
                            } else {
                                Button(
                                    onClick = { viewModel.startLegacyTinyDownload() },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = WavelogsAccentOrange
                                    )
                                ) {
                                    Text("Download Whisper Tiny")
                                }
                            }

                            uiState.legacyTinyError?.let { error ->
                                Text(text = error, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                // Model List
                items(filteredModels, key = WhisperModelSpec::id) { model ->
                    val isSelected = model.id == selectedModelId
                    val status = statusMap[model.id] ?: ModelDownloadStatus.NotDownloaded
                    val isDownloaded = status is ModelDownloadStatus.Downloaded
                    val isDownloading = status is ModelDownloadStatus.Downloading
                    val isFailed = status is ModelDownloadStatus.Failed
                    val canDelete = isDownloaded ||
                        (status as? ModelDownloadStatus.Failed)?.hasLocalFile == true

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
                                                text = String.format(
                                                    Locale.getDefault(),
                                                    "%.1f MB",
                                                    ((status as? ModelDownloadStatus.Downloaded)?.sizeBytes
                                                        ?: model.sizeBytes) / (1024.0 * 1024.0)
                                                ),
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
                                        text = model.license,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        fontSize = 11.sp,
                                        color = StitchTextSecondary
                                    )
                                }
                            }

                            if (status is ModelDownloadStatus.Downloading) {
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
                                        val dlMb = (status.bytesDownloaded / (1024.0 * 1024.0))
                                        val totalMb = (status.totalBytes / (1024.0 * 1024.0))
                                        Text(
                                            text = String.format(Locale.getDefault(), "Downloading: %.1f MB / %.1f MB", dlMb, totalMb),
                                            fontSize = 12.sp,
                                            color = StitchTextSecondary
                                        )
                                        Text(
                                            text = "${status.progressPercent}%",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = WavelogsAccentOrange
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { status.progressPercent / 100f },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = WavelogsAccentOrange,
                                        trackColor = StitchSurfaceVariant
                                    )
                                }
                            } else if (isFailed && status is ModelDownloadStatus.Failed) {
                                Text(
                                    text = status.errorMessage,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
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
                                            text = "Selected Model",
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
                                    } else if (isDownloading) {
                                        Icon(
                                            imageVector = Icons.Default.Download,
                                            contentDescription = null,
                                            tint = WavelogsAccentOrange,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Downloading...",
                                            fontSize = 13.sp,
                                            color = WavelogsAccentOrange,
                                            fontWeight = FontWeight.SemiBold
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
                                    if (canDelete) {
                                        IconButton(
                                            onClick = { viewModel.requestDeleteModel(model.id) },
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

                                    if (isDownloading) {
                                        Button(
                                            onClick = { viewModel.cancelDownload(model.id) },
                                            shape = RoundedCornerShape(20.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = StitchSurfaceVariant,
                                                contentColor = StitchTextPrimary
                                            ),
                                            border = BorderStroke(1.dp, StitchCardOutline),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null, tint = StitchTextPrimary, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Cancel", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    } else if (isFailed) {
                                        Button(
                                            onClick = { viewModel.startDownload(model.id) },
                                            shape = RoundedCornerShape(20.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = WavelogsAccentOrange,
                                                contentColor = Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Retry", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                    } else if (!isDownloaded) {
                                        Button(
                                            onClick = { viewModel.startDownload(model.id) },
                                            shape = RoundedCornerShape(20.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = WavelogsAccentOrange,
                                                contentColor = Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Download", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                    } else if (isSelected) {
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
                                            Text("Active Engine", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        Button(
                                            onClick = { viewModel.setSelectedModel(model.id) },
                                            shape = RoundedCornerShape(20.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = StitchSurfaceVariant,
                                                contentColor = StitchTextPrimary
                                            ),
                                            border = BorderStroke(1.dp, StitchCardOutline),
                                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            Text("Set Active", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Deletion Confirmation Dialog
            if (uiState.deleteConfirmationModelId != null) {
                val modelToDelete = models.firstOrNull { it.id == uiState.deleteConfirmationModelId }
                AlertDialog(
                    onDismissRequest = { viewModel.dismissDeleteDialog() },
                    title = {
                        Text(
                            text = "Delete Voice Model?",
                            fontWeight = FontWeight.Bold,
                            color = StitchTextPrimary
                        )
                    },
                    text = {
                        Text(
                            text = "Are you sure you want to delete ${modelToDelete?.name ?: "this model"} (${modelToDelete?.sizeMb ?: 0} MB) from device storage? You can re-download it from Hugging Face anytime.",
                            color = StitchTextSecondary,
                            fontSize = 14.sp
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = { viewModel.confirmDeleteModel() },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.dismissDeleteDialog() }) {
                            Text("Cancel", color = StitchTextPrimary)
                        }
                    },
                    containerColor = StitchSurface,
                    shape = RoundedCornerShape(20.dp)
                )
            }
        }
    }
}
