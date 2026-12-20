package com.example.ui.study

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.AIActionCard
import com.example.ui.components.BottomNavigationBar
import com.example.ui.components.ModernTopBar
import com.example.ui.theme.*

@Composable
fun AiStudyAssistantScreen(
    currentRoute: String,
    onNavigate: (String) -> Unit
) {
    var selectedCardIndex by remember { mutableStateOf(0) }
    val flashcards = listOf(
        Pair("What is Room Database?", "An abstraction layer over SQLite that allows fluent database access."),
        Pair("What is StateFlow?", "An observable flow holder that emits current and new state updates to collectors."),
        Pair("What is Gemini AI?", "Google's multimodal generative AI model family capable of reasoning across text, code, and audio.")
    )

    Scaffold(
        topBar = {
            ModernTopBar(
                title = "AI Study Assistant",
                subtitle = "Flashcards, Quizzes & Tutor"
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
                    text = "Smart Study Tools",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = StitchTextPrimary
                )
            }

            item {
                AIActionCard(
                    title = "AI Flashcards Generator",
                    description = "Review key concepts extracted from your meetings and lectures",
                    icon = Icons.Default.Style,
                    containerColor = StitchPurpleContainer,
                    iconTint = StitchPurpleText,
                    onClick = {}
                )
            }

            item {
                AIActionCard(
                    title = "AI Quiz & Test Generator",
                    description = "Test your knowledge with custom generated multiple-choice quizzes",
                    icon = Icons.Default.Quiz,
                    containerColor = StitchCyanContainer,
                    iconTint = StitchCyanText,
                    onClick = {}
                )
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Active Flashcard Review",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = StitchTextPrimary
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = StitchSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Card ${selectedCardIndex + 1} of ${flashcards.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StitchTextMuted
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = flashcards[selectedCardIndex].first,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = StitchTextPrimary,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = flashcards[selectedCardIndex].second,
                                style = MaterialTheme.typography.bodyMedium,
                                color = StitchTextSecondary,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(
                        onClick = {
                            if (selectedCardIndex > 0) selectedCardIndex--
                        }
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Previous")
                    }
                    Button(
                        onClick = {
                            if (selectedCardIndex < flashcards.size - 1) selectedCardIndex++
                            else selectedCardIndex = 0
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StitchPurple)
                    ) {
                        Text("Next Card")
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(Icons.Default.ArrowForward, contentDescription = null)
                    }
                }
            }
        }
    }
}
