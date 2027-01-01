package com.example.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.ai.HybridAiClient
import com.example.data.ai.OpenSourceModelPolicy
import com.example.data.local.preferences.UserPreferencesManager
import kotlinx.coroutines.launch

/** Kept under its old composable name so existing navigation/call sites remain compatible. */
@Composable
fun ApiKeySettingsDialog(
    onDismissRequest: () -> Unit,
    onKeySaved: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferencesManager.getInstance(context) }
    val scope = rememberCoroutineScope()
    var qwenUrl by remember { mutableStateOf(prefs.getQwenBaseUrl()) }
    var addisUrl by remember { mutableStateOf(prefs.getAddisBaseUrl()) }
    val initialStatus = remember { OpenSourceModelPolicy.status(context) }
    var message by remember {
        mutableStateOf(
            "No model API key is required.\n" +
                "Qwen: ${if (initialStatus.qwenConfigured) "configured" else "not configured"}\n" +
                "Addis: ${if (initialStatus.addisProxyConfigured) "configured" else "not configured"}\n" +
                "Whisper: ${if (initialStatus.whisperInstalled) "installed" else "not installed"}\n" +
                "Local Addis: ${if (initialStatus.addisLocalInstalled) "installed" else "not installed"}"
        )
    }
    var testing by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("Hybrid AI Settings") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Configure your own free/open-weight model backend. No model API key is required.")
                OutlinedTextField(
                    value = qwenUrl,
                    onValueChange = { qwenUrl = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    label = { Text("Qwen3 backend URL") },
                    placeholder = { Text("http://10.0.2.2:8000/") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = addisUrl,
                    onValueChange = { addisUrl = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text("Addis Scribe secure proxy URL") },
                    placeholder = { Text("https://your-addis-proxy/") },
                    singleLine = true
                )
                Text(message, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                try {
                    prefs.setQwenBaseUrl(qwenUrl)
                    prefs.setAddisBaseUrl(addisUrl)
                    val status = OpenSourceModelPolicy.status(context)
                    message = "Backend URLs saved.\n" +
                        "Qwen: ${if (status.qwenConfigured) "configured" else "not configured"}\n" +
                        "Addis: ${if (status.addisProxyConfigured) "configured" else "not configured"}\n" +
                        "Whisper: ${if (status.whisperInstalled) "installed" else "not installed"}\n" +
                        "Local Addis: ${if (status.addisLocalInstalled) "installed" else "not installed"}"
                    onKeySaved()
                    onDismissRequest()
                } catch (e: Exception) {
                    message = e.message ?: "Invalid backend URL."
                }
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = {
                testing = true
                scope.launch {
                    val normalizedQwen = qwenUrl.trim().trimEnd('/')
                    val normalizedAddis = addisUrl.trim().trimEnd('/')
                    val client = HybridAiClient(context)

                    val qwenMessage = if (normalizedQwen.isBlank()) {
                        "Qwen: not configured"
                    } else {
                        try {
                            val previousQwenUrl = prefs.getQwenBaseUrl()
                            prefs.setQwenBaseUrl(normalizedQwen)
                            val result = client.testConnection()
                            result.fold(
                                { "Qwen: reachable — $it" },
                                { "Qwen: unreachable — ${it.message ?: "connection failed"}" }
                            ).also {
                                if (previousQwenUrl == normalizedQwen) Unit
                            }
                        } catch (error: Exception) {
                            "Qwen: invalid URL — ${error.message ?: "connection failed"}"
                        }
                    }

                    val addisMessage = if (normalizedAddis.isBlank()) {
                        "Addis Scribe: not configured"
                    } else {
                        try {
                            prefs.setAddisBaseUrl(normalizedAddis)
                            "Addis Scribe: " + client.testAddisProxyConnection(normalizedAddis)
                        } catch (error: Exception) {
                            val concise = error.message
                                ?.replace(Regex("(?is)<[^>]*>"), " ")
                                ?.replace(Regex("\\s+"), " ")
                                ?.trim()
                                ?.take(160)
                                ?: "connection failed"
                            "Addis Scribe: unreachable — $concise"
                        }
                    }

                    val status = OpenSourceModelPolicy.status(context)
                    message = buildString {
                        append(qwenMessage).append('\n').append(addisMessage)
                        append("\nWhisper: ").append(if (status.whisperInstalled) "installed" else "not installed")
                        append("\nLocal Addis: ").append(if (status.addisLocalInstalled) "installed" else "not installed")
                    }
                    testing = false
                }
            }, enabled = !testing) { Text(if (testing) "Testing..." else "Test Qwen") }
        }
    )
}
