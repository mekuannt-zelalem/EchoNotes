package com.example.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.BottomNavigationBar
import com.example.ui.navigation.Screen
import com.example.ui.theme.*

@Composable
fun ChatWithNoteScreen(
    viewModel: ChatWithNoteViewModel,
    onNavigateBack: () -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.messages.size, uiState.isSending) {
        if (uiState.messages.isNotEmpty()) {
            val lastIndex = uiState.messages.size - 1 + if (uiState.isSending) 1 else 0
            listState.animateScrollToItem(lastIndex.coerceAtLeast(0))
        }
    }

    Scaffold(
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
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Circular Back Arrow Button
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

                    // Centered Title & Subtitle
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                    ) {
                        Text(
                            text = "Chat with Note",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = StitchTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val note = uiState.note
                        val durationMin = (note?.durationSeconds ?: 158L) / 60
                        val durationSec = (note?.durationSeconds ?: 158L) % 60
                        val durationStr = String.format(java.util.Locale.getDefault(), "%02d:%02d", durationMin, durationSec)
                        val subtitleText = if (note != null) "${note.title} • $durationStr" else "What Is An LLM? • 02:38"
                        Text(
                            text = subtitleText,
                            fontSize = 12.sp,
                            color = StitchTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Audio Pill Button
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = StitchSurface,
                        border = BorderStroke(1.dp, StitchCardOutline)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = WavelogsAccentOrange,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Audio",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = StitchTextPrimary
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, StitchBackground, StitchBackground)
                        )
                    )
            ) {
                // Bottom Sticky Input & Prompt Chips
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Horizontal Scrolling Prompt Chips
                    val suggestions = uiState.suggestions.ifEmpty {
                        listOf("What were the main points?", "What tasks were assigned?", "Summarize in 1 sentence", "Key definitions")
                    }
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(suggestions) { prompt ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = StitchSurface,
                                border = BorderStroke(1.dp, StitchCardOutline),
                                modifier = Modifier.clickable {
                                    viewModel.sendMessage(prompt)
                                }
                            ) {
                                Text(
                                    text = prompt,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = StitchTextPrimary
                                )
                            }
                        }
                    }

                    // Chat Input Composer Form
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = StitchSurface,
                        border = BorderStroke(1.dp, StitchCardOutline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = uiState.inputText,
                                onValueChange = viewModel::onInputTextChanged,
                                placeholder = {
                                    Text(
                                        text = "Ask anything about this note...",
                                        fontSize = 16.sp,
                                        color = StitchTextSecondary.copy(alpha = 0.8f)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp, max = 120.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent,
                                    disabledBorderColor = Color.Transparent,
                                    focusedTextColor = StitchTextPrimary,
                                    unfocusedTextColor = StitchTextPrimary,
                                    cursorColor = WavelogsAccentOrange
                                ),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { viewModel.sendMessage() })
                            )

                            IconButton(
                                onClick = { viewModel.sendMessage() },
                                enabled = uiState.inputText.isNotBlank() && !uiState.isSending,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (uiState.inputText.isNotBlank() && !uiState.isSending) WavelogsAccentOrange else StitchSurfaceVariant
                                    )
                            ) {
                                if (uiState.isSending) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.ArrowUpward,
                                        contentDescription = "Send",
                                        tint = if (uiState.inputText.isNotBlank()) Color.White else StitchTextMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Navigation Bar
                BottomNavigationBar(
                    currentRoute = Screen.Dashboard.route,
                    onNavigate = onNavigate
                )
            }
        },
        containerColor = StitchBackground
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(StitchBackground),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // If messages are empty, show default preview conversation matching the HTML design
            if (uiState.messages.isEmpty()) {
                // User message bubble
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(Color(0xFFFF7A4D), WavelogsAccentOrange)
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "What were the main points?",
                                fontSize = 14.sp,
                                color = Color.White
                            )
                        }
                    }
                }

                // Assistant Response Card
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = StitchSurface),
                            border = BorderStroke(1.dp, StitchCardOutline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = WavelogsAccentOrange,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "KEY TAKEAWAYS",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchTextSecondary,
                                        letterSpacing = 1.sp
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Source of AI Information",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = StitchTextPrimary
                                        )
                                        Text(
                                            text = "Large Language Models are trained on massive datasets of public text, books, and articles to learn grammar, facts, and reasoning patterns.",
                                            fontSize = 14.sp,
                                            color = StitchTextSecondary,
                                            lineHeight = 20.sp
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(StitchCardOutline)
                                    )

                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "How AI Actually Works",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = StitchTextPrimary
                                        )
                                        Text(
                                            text = "Rather than retrieving stored answers, the model predicts the next most probable token in a sequence based on context and learned weights.",
                                            fontSize = 14.sp,
                                            color = StitchTextSecondary,
                                            lineHeight = 20.sp
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(StitchCardOutline)
                                    )

                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Limitations & Risks",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = StitchTextPrimary
                                        )
                                        Text(
                                            text = "Models can occasionally hallucinate plausible-sounding inaccuracies and reflect biases present in their training data, requiring human verification.",
                                            fontSize = 14.sp,
                                            color = StitchTextSecondary,
                                            lineHeight = 20.sp
                                        )
                                    }
                                }

                                // Timestamp Citation Pill
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = StitchSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayCircle,
                                            contentDescription = null,
                                            tint = WavelogsAccentOrange,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "00:45 - 02:10",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = StitchTextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                items(uiState.messages) { message ->
                    if (message.isUser) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(Color(0xFFFF7A4D), WavelogsAccentOrange)
                                        )
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = message.message,
                                    fontSize = 14.sp,
                                    color = Color.White
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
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
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = WavelogsAccentOrange,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "AI RESPONSE",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = StitchTextSecondary,
                                            letterSpacing = 1.sp
                                        )
                                    }
                                    Text(
                                        text = message.message,
                                        fontSize = 14.sp,
                                        color = StitchTextSecondary,
                                        lineHeight = 20.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
