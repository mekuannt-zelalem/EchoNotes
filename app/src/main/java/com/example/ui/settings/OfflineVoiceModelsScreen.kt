package com.example.ui.settings

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.HybridAiClient
import com.example.data.ai.ModelDownloadManager
import com.example.data.local.preferences.UserPreferencesManager
import com.example.data.speech.TranscriptionEngineFactory
import com.example.data.speech.TranscriptionModelCatalog
import com.example.data.speech.TranscriptionModels
import com.example.domain.model.SpeechTranscriptionResult
import com.example.ui.components.BottomNavigationBar
import com.example.ui.theme.StitchBackground
import com.example.ui.theme.StitchGreen
import com.example.ui.theme.StitchPurple
import com.example.ui.theme.StitchSurface
import com.example.ui.theme.StitchSurfaceVariant
import com.example.ui.theme.StitchTextPrimary
import com.example.ui.theme.StitchTextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

@Composable
fun OfflineVoiceModelsScreen(
    currentRoute: String,
    onNavigateBack: () -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember { UserPreferencesManager.getInstance(context) }
    val downloadManager = remember { ModelDownloadManager(context) }
    val factory = remember { TranscriptionEngineFactory(context) }
    val downloadStatus by downloadManager.status.collectAsState()
    var whisperInstalled by remember { mutableStateOf(false) }
    var whisperRuntimeAvailable by remember { mutableStateOf(false) }
    var selectedModel by remember { mutableStateOf(preferences.getTranscriptionModel()) }
    var mode by remember { mutableStateOf(preferences.getTranscriptionMode()) }
    var selectedLanguage by remember { mutableStateOf(preferences.getTranscriptionLanguage()) }
    var showProxyDialog by remember { mutableStateOf(false) }
    var proxyUrl by remember { mutableStateOf(preferences.getAddisBaseUrl()) }
    var proxyError by remember { mutableStateOf<String?>(null) }
    var proxyTestMessage by remember { mutableStateOf<String?>(null) }
    var testingProxy by remember { mutableStateOf(false) }
    var testText by remember { mutableStateOf<String?>(null) }
    var testError by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    val selectModel: (String) -> Unit = { modelId ->
        selectedModel = modelId
        preferences.setTranscriptionModel(modelId)
    }
    LaunchedEffect(downloadManager) {
        whisperRuntimeAvailable = downloadManager.isWhisperRuntimeAvailable()
        whisperInstalled = downloadManager.isWhisperModelReady()
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            testing = true
            testText = null
            testError = null
            scope.launch {
                var file: File? = null
                try {
                    val audioFile = copyTestAudio(context, uri)
                    file = audioFile
                    val result: SpeechTranscriptionResult =
                        factory.transcribe(audioFile, preferences.getTranscriptionLanguage())
                    testText = result.transcript.ifBlank { "No speech was detected in this audio." }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    testError = error.localizedMessage ?: "Transcription test failed."
                } finally {
                    file?.delete()
                    testing = false
                }
            }
        }
    }

    Scaffold(
        containerColor = StitchBackground,
        topBar = {
            com.example.ui.components.ModernTopBar(
                title = "Voice models",
                subtitle = "Multilingual transcription",
                onBackClick = onNavigateBack
            )
        },
        bottomBar = { BottomNavigationBar(currentRoute = currentRoute, onNavigate = onNavigate) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(StitchBackground)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                "Choose a language and routing mode. Remote Addis Scribe models are configured, not downloaded.",
                style = MaterialTheme.typography.bodyMedium,
                color = StitchTextPrimary
            )
            DropdownSetting(
                label = "Transcription language",
                value = languageLabel(selectedLanguage),
                options = LANGUAGES.map { languageLabel(it.first) },
                onSelect = { label ->
                    selectedLanguage = LANGUAGES.first { languageLabel(it.first) == label }.first
                    preferences.setTranscriptionLanguage(selectedLanguage)
                }
            )
            DropdownSetting(
                label = "Preferred mode",
                value = modeLabel(mode),
                options = listOf("Automatic", "Online", "Offline"),
                onSelect = { label ->
                    mode = when (label) {
                        "Online" -> "online"
                        "Offline" -> "offline"
                        else -> "automatic"
                    }
                    preferences.setTranscriptionMode(mode)
                }
            )
            DropdownSetting(
                label = "Selected model",
                value = modelLabel(selectedModel),
                options = listOf(
                    modelLabel(TranscriptionModels.AUTOMATIC),
                    modelLabel(TranscriptionModels.ADDIS_SCRIBE),
                    modelLabel(TranscriptionModels.WHISPER_TINY)
                ),
                onSelect = { label ->
                    selectedModel = when (label) {
                        modelLabel(TranscriptionModels.ADDIS_SCRIBE) -> TranscriptionModels.ADDIS_SCRIBE
                        modelLabel(TranscriptionModels.WHISPER_TINY) -> TranscriptionModels.WHISPER_TINY
                        else -> TranscriptionModels.AUTOMATIC
                    }
                    preferences.setTranscriptionModel(selectedModel)
                }
            )

            TranscriptionModelCatalog.models.filter { it.available }.forEach { model ->
                val installed = model.id == TranscriptionModels.WHISPER_TINY &&
                    whisperInstalled
                val partialDownload = model.id == TranscriptionModels.WHISPER_TINY &&
                    downloadManager.hasWhisperPartialDownload()
                val active = selectedModel == model.id ||
                    (selectedModel == TranscriptionModels.AUTOMATIC && isAutomaticModelActive(model.id, selectedLanguage, mode))
                ModelCard(
                    modelName = model.name,
                    provider = model.provider,
                    languages = model.languages,
                    modelType = if (model.online) "Online" else "Offline",
                    runtimeAvailability = when {
                        model.online && preferences.getAddisBaseUrl().isBlank() ->
                            "Online service; proxy configuration required"
                        model.online -> "Online service; configured proxy must be reachable"
                        !whisperRuntimeAvailable -> "Runtime unavailable on this device"
                        installed -> "whisper.cpp Android runtime; verified GGML model"
                        else -> "whisper.cpp Android runtime available; model not installed"
                    },
                    size = model.verifiedSizeBytes?.let { "77.7 MB · ggml-tiny.bin · MIT license" },
                    downloadStatus = when {
                        model.online -> if (preferences.getAddisBaseUrl().isBlank()) "Not configured" else "Configured"
                        installed -> "Downloaded and installed"
                        partialDownload -> "Partial download; resumable"
                        model.available -> "Not installed"
                        else -> "Unavailable"
                    },
                    installationStatus = when {
                        model.online -> "Not installed on-device; uses the configured backend proxy"
                        installed -> "Installed; passed whisper.cpp model-load validation"
                        partialDownload -> "Partial artifact is retained for resume"
                        else -> model.availabilityMessage ?: "Not installed"
                    },
                    active = active,
                    canDownload = model.id == TranscriptionModels.WHISPER_TINY &&
                        !installed &&
                        !downloadStatus.isDownloading,
                    canDelete = (installed || partialDownload ||
                        (model.id == TranscriptionModels.WHISPER_TINY && downloadManager.hasWhisperModelFile())) &&
                        !downloadStatus.isDownloading,
                    downloadStatusState = downloadStatus,
                    onDownload = {
                        scope.launch {
                            try {
                                val downloaded = downloadManager.downloadWhisperTiny()
                                if (downloaded != null) {
                                    whisperInstalled = downloadManager.isWhisperModelReady()
                                }
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                Toast.makeText(
                                    context,
                                    error.localizedMessage ?: "Whisper model download failed.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    onCancel = downloadManager::cancelDownload,
                    onDelete = {
                        scope.launch {
                            try {
                                downloadManager.deleteWhisperTiny()
                                whisperInstalled = false
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                Toast.makeText(
                                    context,
                                    error.localizedMessage ?: "Could not delete the model.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    onConfigure = {
                        proxyUrl = preferences.getAddisBaseUrl()
                        proxyTestMessage = null
                        proxyError = null
                        showProxyDialog = true
                    },
                    onSelect = { selectModel(model.id) },
                    onTest = {
                        selectModel(model.id)
                        audioPicker.launch("audio/*")
                    }
                )
            }

            if (!ModelDownloadManager.whisperRuntimeSupported()) {
                Text(
                    "Offline Whisper Tiny is not supported by this device ABI. Addis Scribe remains available online.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StitchTextSecondary
                )
            } else if (!whisperRuntimeAvailable) {
                Text(
                    "Whisper Tiny's native runtime is unavailable in this app build. Reinstall an arm64 build with the Whisper runtime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Button(
                onClick = { audioPicker.launch("audio/*") },
                enabled = !testing,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = StitchPurple)
            ) {
                IconWithText(if (testing) "Testing transcription..." else "Test selected model", Icons.Default.Mic)
            }
            testText?.let { Text("Transcript: $it", color = StitchTextPrimary) }
            testError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    if (showProxyDialog) {
        AlertDialog(
            onDismissRequest = { showProxyDialog = false },
            title = { Text("Configure Addis Scribe proxy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter your HTTPS backend URL. The Addis API key stays on that server.")
                    OutlinedTextField(
                        value = proxyUrl,
                        onValueChange = { proxyUrl = it },
                        label = { Text("Backend URL") },
                        placeholder = { Text("https://your-backend.example/") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    proxyError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    proxyTestMessage?.let { Text(it, color = StitchTextSecondary) }
                    TextButton(
                        enabled = !testingProxy,
                        onClick = {
                            testingProxy = true
                            proxyError = null
                            proxyTestMessage = null
                            scope.launch {
                                try {
                                    proxyTestMessage = HybridAiClient(context)
                                        .testAddisProxyConnection(proxyUrl)
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    proxyError = error.localizedMessage ?: "Proxy connection test failed."
                                } finally {
                                    testingProxy = false
                                }
                            }
                        }
                    ) {
                        Text(if (testingProxy) "Testing proxy..." else "Test connection")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        preferences.setAddisBaseUrl(proxyUrl)
                        proxyError = null
                        showProxyDialog = false
                    } catch (error: IllegalArgumentException) {
                        proxyError = error.message ?: "Invalid backend URL."
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showProxyDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DropdownSetting(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = StitchTextSecondary)
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = StitchSurfaceVariant)
        ) { Text(value, color = StitchTextPrimary) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}

@Composable
private fun ModelCard(
    modelName: String,
    provider: String,
    languages: String,
    modelType: String,
    runtimeAvailability: String,
    size: String?,
    downloadStatus: String,
    installationStatus: String,
    active: Boolean,
    canDownload: Boolean,
    canDelete: Boolean,
    downloadStatusState: ModelDownloadManager.DownloadStatus,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onConfigure: () -> Unit,
    onSelect: () -> Unit,
    onTest: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = StitchSurface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(
                    if (modelType == "Online") Icons.Default.Mic else Icons.Default.Memory,
                    contentDescription = null,
                    tint = StitchPurple
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(modelName, fontWeight = FontWeight.Bold, color = StitchTextPrimary)
                    Text(provider, style = MaterialTheme.typography.labelMedium, color = StitchTextSecondary)
                }
                if (active) Text("Active", color = StitchGreen, fontWeight = FontWeight.Bold)
            }
            Text("Languages: $languages", style = MaterialTheme.typography.bodySmall, color = StitchTextPrimary)
            Text("Type: $modelType", style = MaterialTheme.typography.bodySmall, color = StitchTextSecondary)
            Text("Runtime: $runtimeAvailability", style = MaterialTheme.typography.bodySmall, color = StitchTextSecondary)
            size?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = StitchTextSecondary) }
            Text("Download: $downloadStatus", style = MaterialTheme.typography.bodySmall, color = StitchTextPrimary)
            Text("Installation: $installationStatus", style = MaterialTheme.typography.bodySmall, color = StitchTextSecondary)

            if (!active) {
                TextButton(onClick = onSelect, modifier = Modifier.fillMaxWidth()) {
                    Text("Select model")
                }
            }
            TextButton(onClick = onTest, modifier = Modifier.fillMaxWidth(), enabled = !downloadStatusState.isDownloading) {
                Text("Test this model")
            }

            when {
                modelName.startsWith("Addis Scribe") -> {
                    Button(onClick = onConfigure, modifier = Modifier.fillMaxWidth()) {
                        Text(if (downloadStatus == "Configured") "Configure online proxy" else "Configure online model")
                    }
                }
                downloadStatusState.isDownloading &&
                    downloadStatusState.modelId == TranscriptionModels.WHISPER_TINY -> {
                    LinearProgressIndicator(
                        progress = { downloadStatusState.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Downloading ${(downloadStatusState.progress * 100).toInt()}% " +
                            "(${downloadStatusState.downloadedBytes / 1_000_000} / 77.7 MB)",
                        color = StitchTextSecondary,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Button(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Cancel download") }
                }
                canDownload -> {
                    Button(onClick = onDownload, modifier = Modifier.fillMaxWidth()) {
                        androidx.compose.material3.Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (downloadStatusState.downloadedBytes > 0L) {
                                "Resume multilingual model download"
                            } else {
                                "Download multilingual model"
                            }
                        )
                    }
                }
                canDelete -> {
                    Button(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                        androidx.compose.material3.Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Delete downloaded model")
                    }
                }
            }
            val err = if (downloadStatusState is ModelDownloadManager.DownloadStatus.Error) downloadStatusState.error else null
            if (!err.isNullOrBlank() &&
                active &&
                downloadStatusState.modelId == TranscriptionModels.WHISPER_TINY
            ) {
                Text(err, color = MaterialTheme.colorScheme.error)
            }
            if (modelName.startsWith("Shook")) {
                Text(
                    "No download is offered because this Transformers checkpoint has not been verified with an Android conversion/runtime.",
                    color = StitchTextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun IconWithText(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    androidx.compose.material3.Icon(icon, contentDescription = null)
    Spacer(Modifier.width(8.dp))
    Text(text)
}

private fun isAutomaticModelActive(modelId: String, language: String, mode: String): Boolean {
    val addisSupported = language in setOf("am", "om", "ti", "sid", "wal", "en", "fr")
    return when {
        mode == "online" -> modelId == TranscriptionModels.ADDIS_SCRIBE && addisSupported
        mode == "offline" && language in setOf("am", "om", "ti", "sid", "wal") -> false
        language in setOf("am", "om", "ti", "sid", "wal") ->
            modelId == TranscriptionModels.ADDIS_SCRIBE
        modelId == TranscriptionModels.WHISPER_TINY -> mode != "online"
        else -> false
    }
}

private fun modelLabel(id: String): String = when (id) {
    TranscriptionModels.ADDIS_SCRIBE -> "Addis Scribe"
    TranscriptionModels.WHISPER_TINY -> "Whisper Tiny (multilingual)"
    TranscriptionModels.SHOOK_TINY_AMHARIC -> "Shook Tiny Amharic (unavailable)"
    else -> "Automatic language routing"
}

private fun modeLabel(mode: String): String = when (mode) {
    "online" -> "Online"
    "offline" -> "Offline"
    else -> "Automatic"
}

private fun languageLabel(code: String): String =
    LANGUAGES.firstOrNull { it.first == code }?.let { "${it.second} ($code)" } ?: code

private fun copyTestAudio(context: Context, uri: Uri): File {
    val directory = File(context.cacheDir, "transcription_test").apply { mkdirs() }
    val mime = context.contentResolver.getType(uri).orEmpty()
    val extension = when {
        mime.contains("wav", ignoreCase = true) -> ".wav"
        mime.contains("mpeg", ignoreCase = true) -> ".mp3"
        mime.contains("ogg", ignoreCase = true) -> ".ogg"
        mime.contains("flac", ignoreCase = true) -> ".flac"
        else -> ".m4a"
    }
    val file = File.createTempFile("voice-test-", extension, directory)
    try {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Could not open the selected audio file.")
        input.use { source -> file.outputStream().use { source.copyTo(it) } }
        if (file.length() == 0L) throw IOException("The selected audio file is empty.")
        return file
    } catch (error: Exception) {
        file.delete()
        throw error
    }
}

private val LANGUAGES = listOf(
    "am" to "Amharic",
    "om" to "Afaan Oromoo",
    "ti" to "Tigrinya",
    "sid" to "Sidama",
    "wal" to "Wolaytta",
    "en" to "English",
    "fr" to "French",
    "es" to "Spanish",
    "de" to "German",
    "it" to "Italian",
    "pt" to "Portuguese",
    "ru" to "Russian",
    "zh" to "Chinese",
    "ja" to "Japanese",
    "ko" to "Korean",
    "ar" to "Arabic",
    "hi" to "Hindi",
    "sw" to "Swahili",
    "tr" to "Turkish",
    "nl" to "Dutch",
    "pl" to "Polish",
    "uk" to "Ukrainian",
    "vi" to "Vietnamese",
    "id" to "Indonesian",
    "bn" to "Bengali",
    "fa" to "Persian",
    "he" to "Hebrew",
    "el" to "Greek",
    "sv" to "Swedish",
    "no" to "Norwegian",
    "da" to "Danish",
    "fi" to "Finnish",
    "ca" to "Catalan",
    "cs" to "Czech",
    "ro" to "Romanian",
    "hu" to "Hungarian",
    "ta" to "Tamil",
    "th" to "Thai",
    "hr" to "Croatian",
    "bg" to "Bulgarian",
    "ms" to "Malay",
    "af" to "Afrikaans",
    "oc" to "Occitan",
    "ka" to "Georgian",
    "be" to "Belarusian",
    "tg" to "Tajik",
    "sd" to "Sindhi",
    "gu" to "Gujarati",
    "yi" to "Yiddish",
    "lo" to "Lao",
    "uz" to "Uzbek",
    "fo" to "Faroese",
    "ht" to "Haitian Creole",
    "ps" to "Pashto",
    "tk" to "Turkmen",
    "nn" to "Nynorsk",
    "mt" to "Maltese",
    "sa" to "Sanskrit",
    "lb" to "Luxembourgish",
    "my" to "Burmese",
    "bo" to "Tibetan",
    "tl" to "Tagalog",
    "mg" to "Malagasy",
    "as" to "Assamese",
    "tt" to "Tatar",
    "haw" to "Hawaiian",
    "ln" to "Lingala",
    "ha" to "Hausa",
    "ba" to "Bashkir",
    "jw" to "Javanese",
    "su" to "Sundanese",
    "mi" to "Maori",
    "ml" to "Malayalam",
    "cy" to "Welsh",
    "sk" to "Slovak",
    "te" to "Telugu",
    "br" to "Breton",
    "eu" to "Basque",
    "is" to "Icelandic",
    "hy" to "Armenian",
    "ne" to "Nepali",
    "mn" to "Mongolian",
    "bs" to "Bosnian",
    "kk" to "Kazakh",
    "sq" to "Albanian",
    "gl" to "Galician",
    "mr" to "Marathi",
    "pa" to "Punjabi",
    "si" to "Sinhala",
    "km" to "Khmer",
    "sn" to "Shona",
    "yo" to "Yoruba",
    "so" to "Somali",
    "kn" to "Kannada",
    "et" to "Estonian",
    "mk" to "Macedonian"
)
