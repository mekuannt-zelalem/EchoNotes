package com.example.ui.translation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import com.example.data.ai.GeminiAiClient
import com.example.ui.components.BottomNavigationBar
import com.example.ui.components.LanguageSelector
import com.example.ui.components.ModernTopBar
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun TranslationScreen(
    currentRoute: String,
    onNavigate: (String) -> Unit
) {
    var sourceLanguage by remember { mutableStateOf("English") }
    var targetLanguage by remember { mutableStateOf("Amharic") }
    var sourceText by remember { mutableStateOf("Welcome to EchoNotes AI meeting intelligence. Today we discussed project milestones, database architecture, and multilingual audio translation.") }
    var translatedText by remember { mutableStateOf("") }
    var translationError by remember { mutableStateOf<String?>(null) }
    var isTranslating by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val aiClient = remember { GeminiAiClient(context) }

    fun translate() {
        val targetCode = when (targetLanguage) {
            "Amharic" -> "am"
            "Afaan Oromo" -> "om"
            "English" -> "en"
            else -> null
        }
        if (targetCode == null) {
            translationError = "EchoNotes currently supports translation to English, Amharic, or Afaan Oromo."
            return
        }
        isTranslating = true
        translationError = null
        scope.launch {
            try {
                translatedText = aiClient.translateText(sourceText, targetCode)
            } catch (e: Exception) {
                translationError = e.message ?: "Translation failed."
            } finally {
                isTranslating = false
            }
        }
    }

    Scaffold(
        topBar = {
            ModernTopBar(
                title = "Live Translation",
                subtitle = "Multilingual Speech & Text Translation"
            )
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
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = "Source Language: $sourceLanguage",
                    style = MaterialTheme.typography.titleSmall,
                    color = StitchTextSecondary
                )
                LanguageSelector(
                    selectedLanguage = sourceLanguage,
                    onLanguageSelected = { sourceLanguage = it }
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = StitchSurface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Original Transcript",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = StitchPurpleText
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = sourceText,
                            onValueChange = { sourceText = it },
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = MaterialTheme.typography.bodyMedium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = StitchTextPrimary,
                                unfocusedTextColor = StitchTextPrimary,
                                focusedBorderColor = StitchPurple,
                                unfocusedBorderColor = StitchTextMuted
                            )
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    IconButton(
                        onClick = {
                            val temp = sourceLanguage
                            sourceLanguage = targetLanguage
                            targetLanguage = temp
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(StitchPurpleContainer, RoundedCornerShape(24.dp))
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapVert,
                            contentDescription = "Swap Languages",
                            tint = StitchPurpleText
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Target Language: $targetLanguage",
                    style = MaterialTheme.typography.titleSmall,
                    color = StitchTextSecondary
                )
                LanguageSelector(
                    selectedLanguage = targetLanguage,
                    onLanguageSelected = { targetLanguage = it }
                )
            }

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
                            Text(
                                text = "Translated Output ($targetLanguage)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = StitchCyanText
                            )
                            IconButton(
                                onClick = {
                                    if (translatedText.isNotBlank()) {
                                        val clipboard =
                                            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(
                                            ClipData.newPlainText("Translated text", translatedText)
                                        )
                                        Toast.makeText(context, "Translation copied", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                enabled = translatedText.isNotBlank()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy",
                                    tint = StitchTextSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (translationError != null) {
                            Text(
                                text = translationError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = StitchRed
                            )
                        } else if (isTranslating) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = StitchCyan,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Translating...", color = StitchTextSecondary)
                            }
                        } else {
                            Text(
                                text = translatedText.ifEmpty { "Tap Translate to generate the output." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = StitchTextPrimary
                            )
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = ::translate,
                    enabled = sourceText.isNotBlank() && !isTranslating,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = StitchPurple)
                ) {
                    Icon(Icons.Default.Translate, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isTranslating) "Translating" else "Translate")
                }
            }
        }
    }
}
