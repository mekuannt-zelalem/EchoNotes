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
    var message by remember { mutableStateOf("No model API key is required.") }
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
                    message = "Backend URLs saved."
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
                    val result = HybridAiClient(context).testConnection()
                    message = result.fold({ it }, { it.message ?: "Connection failed." })
                    testing = false
                }
            }, enabled = !testing) { Text(if (testing) "Testing..." else "Test Qwen") }
        }
    )
}
