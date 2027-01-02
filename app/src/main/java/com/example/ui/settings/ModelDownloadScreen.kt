package com.example.ui.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.ModelDownloadManager
import com.example.ui.components.ModernTopBar
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelDownloadScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloadManager = remember { ModelDownloadManager(context) }

    val progress by downloadManager.downloadProgress.collectAsState()
    val isDownloading by downloadManager.isDownloading.collectAsState()

    var activeModelDownloading by remember { mutableStateOf<String?>(null) }

    val models = listOf(
        Triple("OpenAI Whisper Tiny (legacy)", "Fast multilingual GGML Tiny model (saved as whisper-tiny.onnx)", com.example.data.ai.ModelDownloadManager.LEGACY_TINY_URL),
        Triple("Whisper Small Multilingual", "Recommended for accurate English and Amharic transcription", "https://huggingface.co/ggerganov/whisper.cpp/resolve/80da2d8bfee42b0e836fc3a9890373e5defc00a6/ggml-small.bin")
    )

    Scaffold(
        topBar = {
            ModernTopBar(
                title = "Offline AI Models",
                subtitle = "Download HuggingFace Models for Local Speech",
                onBackClick = onNavigateBack
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(StitchBackground),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = "Local Offline Speech Recognition",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = StitchTextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Download models directly from HuggingFace to process audio completely offline without internet or API keys.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StitchTextSecondary
                )
            }

            models.forEach { (name, desc, url) ->
                val isDownloaded = downloadManager.isModelDownloaded(name)
                val downloadingThis = isDownloading && activeModelDownloading == name

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = StitchSurface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = StitchTextPrimary)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(desc, style = MaterialTheme.typography.bodySmall, color = StitchTextSecondary)
                                }
                                if (isDownloaded) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = StitchGreenContainer
                                    ) {
                                        Text(
                                            text = "Downloaded",
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            color = StitchGreen,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            if (downloadingThis) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = StitchPurple,
                                        trackColor = StitchSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Downloading... ${(progress * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StitchTextMuted
                                    )
                                }
                            } else {
                                Button(
                                    onClick = {
                                        activeModelDownloading = name
                                        scope.launch {
                                            val file = downloadManager.downloadModel(name, url)
                                            if (file != null) {
                                                Toast.makeText(context, "$name downloaded successfully!", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, "Download failed. Check internet connection.", Toast.LENGTH_SHORT).show()
                                            }
                                            activeModelDownloading = null
                                        }
                                    },
                                    enabled = !isDownloading,
                                    colors = ButtonDefaults.buttonColors(containerColor = StitchPurple),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (isDownloaded) "Re-download Model" else "Download Model from HuggingFace")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
