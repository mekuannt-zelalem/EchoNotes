package com.example.ui.translation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ai.HybridAiClient
import com.example.ui.components.BottomNavigationBar
import com.example.ui.navigation.Screen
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
    val aiClient = remember { HybridAiClient(context) }

    val languages = listOf("English", "Amharic", "Afaan Oromo", "Spanish", "French")

    fun translate() {
        val targetCode = when (targetLanguage) {
            "Amharic" -> "am"
            "Afaan Oromo" -> "om"
            "English" -> "en"
            "Spanish" -> "es"
            "French" -> "fr"
            else -> "en"
        }
        if (!aiClient.isQwenConfigured()) {
            val err = "Configure the Qwen3 backend URL in Settings > Hybrid AI to use translation."
            translationError = err
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            return
        }
        isTranslating = true
        translationError = null
        scope.launch {
            try {
                translatedText = aiClient.translateText(sourceText, targetCode)
            } catch (e: Exception) {
                val err = e.message ?: "Translation failed."
                translationError = err
                Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            } finally {
                isTranslating = false
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding(),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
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
                        Text(
                            text = "EchoNotes",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = StitchTextPrimary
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
        },
        bottomBar = {
            Box {
                // Full-width Coral-Orange Translate Pill CTA above BottomNavBar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .offset(y = (-92.dp)),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Button(
                        onClick = ::translate,
                        enabled = sourceText.isNotBlank() && !isTranslating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(26.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WavelogsAccentOrange,
                            contentColor = Color.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp)
                    ) {
                        if (isTranslating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Translating...", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Translate", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                BottomNavigationBar(
                    currentRoute = currentRoute,
                    onNavigate = onNavigate
                )
            }
        },
        containerColor = StitchBackground
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(StitchBackground),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Screen Title & Subtitle + LIVE Badge
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Live Translation",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = StitchTextPrimary
                        )
                        Text(
                            text = "Multilingual Speech & Text",
                            fontSize = 14.sp,
                            color = StitchTextSecondary
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = WavelogsAccentOrange.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, WavelogsAccentOrange.copy(alpha = 0.3f))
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
                                    .background(WavelogsAccentOrange)
                            )
                            Text(
                                text = "LIVE",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = WavelogsAccentOrange
                            )
                        }
                    }
                }
            }

            // Source Language Selector
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SOURCE LANGUAGE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = StitchTextSecondary,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = sourceLanguage,
                            fontSize = 12.sp,
                            color = StitchTextSecondary
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(languages) { lang ->
                            val selected = sourceLanguage == lang
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (selected) WavelogsAccentOrange else StitchSurface,
                                border = BorderStroke(1.dp, if (selected) WavelogsAccentOrange else StitchCardOutline),
                                modifier = Modifier.clickable { sourceLanguage = lang }
                            ) {
                                Text(
                                    text = lang,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else StitchTextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Original Transcript Card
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(StitchSurfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = null,
                                        tint = StitchTextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = "Original Transcript",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StitchTextPrimary
                                )
                            }
                            Text(
                                text = "Auto-detected",
                                fontSize = 12.sp,
                                color = StitchTextSecondary
                            )
                        }

                        OutlinedTextField(
                            value = sourceText,
                            onValueChange = { sourceText = it },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = StitchTextPrimary,
                                unfocusedTextColor = StitchTextPrimary
                            ),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp)
                        )
                    }
                }
            }

            // Centered Circular Swap-Languages Button Overlapping Seam
            item {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable {
                                val temp = sourceLanguage
                                sourceLanguage = targetLanguage
                                targetLanguage = temp
                            },
                        shape = CircleShape,
                        color = StitchSurfaceVariant,
                        border = BorderStroke(1.dp, StitchCardOutline),
                        shadowElevation = 4.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.SwapVert,
                                contentDescription = "Swap Languages",
                                tint = WavelogsAccentOrange,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Target Language Selector
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "TARGET LANGUAGE",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = StitchTextSecondary,
                        letterSpacing = 1.sp
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(languages) { lang ->
                            val selected = targetLanguage == lang
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (selected) WavelogsAccentOrange else StitchSurface,
                                border = BorderStroke(1.dp, if (selected) WavelogsAccentOrange else StitchCardOutline),
                                modifier = Modifier.clickable { targetLanguage = lang }
                            ) {
                                Text(
                                    text = lang,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else StitchTextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Translated Output Card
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Translated Output ($targetLanguage)",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = StitchTextPrimary
                            )
                            IconButton(
                                onClick = {
                                    val textToCopy = translatedText.ifBlank { "Translation will appear here..." }
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Translated text", textToCopy))
                                    Toast.makeText(context, "Translation copied", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy output",
                                    tint = StitchTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (translationError != null) {
                            Text(
                                text = translationError.orEmpty(),
                                fontSize = 14.sp,
                                color = StitchRed
                            )
                        } else {
                            Text(
                                text = translatedText.ifBlank { "Translation will appear here. Tap Translate below to convert the transcript into $targetLanguage." },
                                fontSize = 16.sp,
                                color = if (translatedText.isNotBlank()) StitchTextPrimary else StitchTextSecondary,
                                lineHeight = 24.sp
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(160.dp))
            }
        }
    }
}
