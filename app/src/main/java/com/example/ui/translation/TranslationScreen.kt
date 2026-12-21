package com.example.ui.translation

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.BottomNavigationBar
import com.example.ui.components.LanguageSelector
import com.example.ui.components.ModernTopBar
import com.example.ui.theme.*

@Composable
fun TranslationScreen(
    currentRoute: String,
    onNavigate: (String) -> Unit
) {
    var sourceLanguage by remember { mutableStateOf("English") }
    var targetLanguage by remember { mutableStateOf("Amharic") }
    var sourceText by remember { mutableStateOf("Welcome to EchoNotes AI meeting intelligence. Today we discussed project milestones, database architecture, and multilingual audio translation.") }
    
    val translatedText = when (targetLanguage) {
        "Amharic" -> "እንኳን ወደ EchoNotes AI ስብሰባ መረጃ በደህና መጡ። ዛሬ ስለ ፕሮጀክት ዋና ማቀጃዎች፣ የዳታቤዝ አወቃቀር እና ባለብዙ ቋንቋ ድምፅ ትርጉም ተወያይተናል።"
        "Afaan Oromo" -> "Baga gara EchoNotes AI meeting intelligence nagaan dhuftan. Har'a wa'ee milkaa'ina pirojektii, caasaa daataabeesii, fi hiikkaa sagalee afaan hedduu irratti mari'anne."
        else -> sourceText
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
                        Text(
                            text = sourceText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = StitchTextPrimary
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
                            IconButton(onClick = {}) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy",
                                    tint = StitchTextSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = translatedText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = StitchTextPrimary
                        )
                    }
                }
            }
        }
    }
}
