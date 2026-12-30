package com.example.ui.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.example.data.local.preferences.UserPreferencesManager
import com.example.domain.repository.NoteRepository
import com.example.ui.auth.AuthDialog
import com.example.ui.auth.AuthViewModel
import com.example.ui.components.BottomNavigationBar
import com.example.ui.navigation.Screen
import com.example.ui.theme.*
import com.example.util.BiometricPromptManager
import com.example.util.BiometricStatus
import com.example.util.SettingsAuthSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.util.findActivity

@Composable
fun SettingsScreen(
    noteRepository: NoteRepository,
    onNavigateBack: () -> Unit,
    onNavigateToTrash: () -> Unit = {},
    onNavigateToInterfaceScale: () -> Unit = {},
    onNavigateToPerformanceAppearance: () -> Unit = {},
    onNavigate: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context.findActivity() as? FragmentActivity

    LaunchedEffect(Unit) {
        if (!SettingsAuthSession.isSettingsUnlocked) {
            if (activity != null) {
                val status = BiometricPromptManager.getBiometricStatus(context)
                if (status == BiometricStatus.READY) {
                    BiometricPromptManager.showBiometricPrompt(
                        activity = activity,
                        title = "Unlock Settings",
                        subtitle = "Authenticate with fingerprint to access Settings",
                        onSuccess = { SettingsAuthSession.unlock() },
                        onError = { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            onNavigateBack()
                        }
                    )
                } else {
                    Toast.makeText(context, "Biometric authentication required.", Toast.LENGTH_LONG).show()
                    onNavigateBack()
                }
            } else {
                onNavigateBack()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { SettingsAuthSession.invalidate() }
    }

    val interfaceScale by UserPreferencesManager.getInstance(context).interfaceScale.collectAsState()
    var isLiveSttFallbackEnabled by remember { mutableStateOf(true) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var showAuthDialog by remember { mutableStateOf(false) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var activeModelName by remember { mutableStateOf("Qwen3 + Addis Scribe") }
    val scope = rememberCoroutineScope()

    val authViewModel = remember(noteRepository) { AuthViewModel(noteRepository) }
    val currentUser by authViewModel.currentUser.collectAsState()

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("Clear All Notes?", fontWeight = FontWeight.Bold, color = StitchTextPrimary) },
            text = { Text("This will permanently delete all saved notes and recordings. This action cannot be undone.", color = StitchTextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAllDialog = false
                        scope.launch(Dispatchers.IO) {
                            noteRepository.clearAllNotes()
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, "All notes cleared successfully.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StitchRed)
                ) {
                    Text("Clear All", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancel", color = StitchTextSecondary)
                }
            },
            containerColor = StitchSurface
        )
    }

    if (showAuthDialog) {
        AuthDialog(
            viewModel = authViewModel,
            onDismiss = { showAuthDialog = false }
        )
    }

    if (showApiKeyDialog) {
        ApiKeySettingsDialog(
            onDismissRequest = {
                showApiKeyDialog = false
                activeModelName = "Qwen3 + Addis Scribe"
            },
            onKeySaved = {
                activeModelName = "Qwen3 + Addis Scribe"
            }
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(StitchBackground),
        containerColor = StitchBackground,
        topBar = {
            HeaderTopBar(
                onNavigateBack = onNavigateBack,
                onNavigate = onNavigate
            )
        },
        bottomBar = {
            BottomNavigationBar(
                currentRoute = Screen.Settings.route,
                onNavigate = onNavigate
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 960.dp)
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val isWideScreen = this.maxWidth >= 600.dp
                    if (isWideScreen) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    AccountAndUsageSection(
                                        currentUserEmail = currentUser?.email,
                                        onSyncNow = { authViewModel.syncNow() },
                                        onEnableDrive = { authViewModel.enableDriveAudio(context) },
                                        onShowAuthDialog = { showAuthDialog = true }
                                    )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    AppearanceAndDisplaySection(
                                        interfaceScaleDisplayName = interfaceScale.displayName,
                                        onNavigateToPerformanceAppearance = onNavigateToPerformanceAppearance,
                                        onNavigateToInterfaceScale = onNavigateToInterfaceScale
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    VoiceAndAiSection(
                                        isLiveSttFallbackEnabled = isLiveSttFallbackEnabled,
                                        onSttFallbackChange = { isLiveSttFallbackEnabled = it },
                                        activeModelName = activeModelName,
                                        onShowApiKeyDialog = { showApiKeyDialog = true },
                                        onNavigateToOfflineVoiceModels = { onNavigate(Screen.OfflineVoiceModels.route) }
                                    )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    StorageAndDataSection(
                                        onNavigateToTrash = onNavigateToTrash,
                                        onClearAllNotes = { showClearAllDialog = true }
                                    )
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            AccountAndUsageSection(
                                currentUserEmail = currentUser?.email,
                                onSyncNow = { authViewModel.syncNow() },
                                onEnableDrive = { authViewModel.enableDriveAudio(context) },
                                onShowAuthDialog = { showAuthDialog = true }
                            )
                            AppearanceAndDisplaySection(
                                interfaceScaleDisplayName = interfaceScale.displayName,
                                onNavigateToPerformanceAppearance = onNavigateToPerformanceAppearance,
                                onNavigateToInterfaceScale = onNavigateToInterfaceScale
                            )
                            VoiceAndAiSection(
                                isLiveSttFallbackEnabled = isLiveSttFallbackEnabled,
                                onSttFallbackChange = { isLiveSttFallbackEnabled = it },
                                activeModelName = activeModelName,
                                onShowApiKeyDialog = { showApiKeyDialog = true },
                                onNavigateToOfflineVoiceModels = { onNavigate(Screen.OfflineVoiceModels.route) }
                            )
                            StorageAndDataSection(
                                onNavigateToTrash = onNavigateToTrash,
                                onClearAllNotes = { showClearAllDialog = true }
                            )
                        }
                    }
                }

                // Footer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "EchoNotes v1.3.0",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = StitchTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderTopBar(
    onNavigateBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = StitchSurface.copy(alpha = 0.95f),
        shadowElevation = 1.dp
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 960.dp)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                val isWide = this.maxWidth >= 600.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("settings_back_button"),
                            shape = CircleShape,
                            color = StitchSurface,
                            border = BorderStroke(1.dp, StitchCardOutline),
                            shadowElevation = 2.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Go back",
                                    tint = StitchTextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Text(
                            text = "Settings",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = StitchTextPrimary,
                            letterSpacing = (-0.2).sp
                        )
                    }

                    if (isWide) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                "Home" to Screen.Dashboard.route,
                                "Favorites" to Screen.Favorites.route,
                                "Study AI" to Screen.AiStudyAssistant.route,
                                "Translate" to Screen.Translation.route
                            ).forEach { (label, route) ->
                                Surface(
                                    onClick = { onNavigate(route) },
                                    shape = CircleShape,
                                    color = Color.Transparent
                                ) {
                                    Text(
                                        text = label,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = StitchTextSecondary
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = WavelogsAccentOrange
                            ) {
                                Text(
                                    text = "Settings",
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountAndUsageSection(
    currentUserEmail: String?,
    onSyncNow: () -> Unit,
    onEnableDrive: () -> Unit,
    onShowAuthDialog: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "ACCOUNT & USAGE",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = StitchTextSecondary,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 4.dp)
        )
        SettingsCard {
            // Monthly Usage Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Monthly Usage",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = StitchTextPrimary
                    )
                    Text(
                        text = "45 / 60 min",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = StitchTextPrimary,
                        letterSpacing = (-0.1).sp
                    )
                    Text(
                        text = "Resets on Feb 1, 2026 • 45/60 min",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = StitchTextSecondary
                    )
                }
                MonthlyUsageRing(progress = 0.75f, percentageText = "75%")
            }

            HorizontalDivider(color = StitchCardOutline, thickness = 1.dp)

            // Connected Account Row
            SettingsRowItem(
                icon = Icons.Default.GraphicEq,
                title = currentUserEmail ?: "lealemsisay85@gmail.com",
                subtitle = "Connected",
                rightContent = {
                    Surface(
                        shape = CircleShape,
                        color = StitchSurfaceVariant
                    ) {
                        Text(
                            text = "Active",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StitchTextSecondary
                        )
                    }
                },
                onClick = onShowAuthDialog
            )

            HorizontalDivider(color = StitchCardOutline, thickness = 1.dp)

            // Sync Now Row
            SettingsRowItem(
                icon = Icons.Default.Sync,
                title = "Sync now",
                rightContent = {
                    Text(
                        text = "Just now",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = StitchTextSecondary
                    )
                },
                onClick = onSyncNow
            )

            HorizontalDivider(color = StitchCardOutline, thickness = 1.dp)

            // Google Drive Audio Backup Row
            SettingsRowItem(
                icon = Icons.Default.CloudUpload,
                title = "Google Drive audio backup",
                onClick = onEnableDrive
            )
        }
    }
}

@Composable
private fun AppearanceAndDisplaySection(
    interfaceScaleDisplayName: String,
    onNavigateToPerformanceAppearance: () -> Unit,
    onNavigateToInterfaceScale: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "APPEARANCE & DISPLAY",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = StitchTextSecondary,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 4.dp)
        )
        SettingsCard {
            // Dark Mode Row
            SettingsRowItem(
                icon = Icons.Default.DarkMode,
                title = "Dark Mode",
                rightContent = {
                    Switch(
                        checked = ThemeManager.isDarkTheme,
                        onCheckedChange = { ThemeManager.setDarkTheme(it) },
                        colors = stitchSwitchColors(),
                        modifier = Modifier.testTag("dark_mode_switch")
                    )
                }
            )

            HorizontalDivider(color = StitchCardOutline, thickness = 1.dp)

            // Performance & Appearance Row
            SettingsRowItem(
                icon = Icons.Default.Tune,
                title = "Performance & Appearance",
                onClick = onNavigateToPerformanceAppearance
            )

            HorizontalDivider(color = StitchCardOutline, thickness = 1.dp)

            // Interface Scale Row
            SettingsRowItem(
                icon = Icons.Default.FormatSize,
                title = "Interface Scale",
                rightContent = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = interfaceScaleDisplayName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = StitchTextSecondary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            tint = StitchTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                onClick = onNavigateToInterfaceScale
            )
        }
    }
}

@Composable
private fun VoiceAndAiSection(
    isLiveSttFallbackEnabled: Boolean,
    onSttFallbackChange: (Boolean) -> Unit,
    activeModelName: String,
    onShowApiKeyDialog: () -> Unit,
    onNavigateToOfflineVoiceModels: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "VOICE & AI INTELLIGENCE",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = StitchTextSecondary,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 4.dp)
        )
        SettingsCard {
            // Speech-to-Text Fallback Row
            SettingsRowItem(
                icon = Icons.Default.Mic,
                title = "Speech-to-Text Fallback",
                rightContent = {
                    Switch(
                        checked = isLiveSttFallbackEnabled,
                        onCheckedChange = onSttFallbackChange,
                        colors = stitchSwitchColors()
                    )
                }
            )

            HorizontalDivider(color = StitchCardOutline, thickness = 1.dp)

            // AI Model Engine Row
            SettingsRowItem(
                icon = Icons.Default.Memory,
                title = "AI Model Engine",
                subtitle = activeModelName,
                onClick = onShowApiKeyDialog
            )

            HorizontalDivider(color = StitchCardOutline, thickness = 1.dp)

            // Model deployment details
            SettingsRowItem(
                icon = Icons.Default.CloudDownload,
                title = "AI Model Deployment",
                subtitle = "Qwen and Addis backend capabilities",
                onClick = onNavigateToOfflineVoiceModels
            )

            HorizontalDivider(color = StitchCardOutline, thickness = 1.dp)

            // AI API Keys Row
            SettingsRowItem(
                icon = Icons.Default.Key,
                title = "AI API Keys",
                onClick = onShowApiKeyDialog
            )
        }
    }
}

@Composable
private fun StorageAndDataSection(
    onNavigateToTrash: () -> Unit,
    onClearAllNotes: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "STORAGE & DATA",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = StitchTextSecondary,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 4.dp)
        )
        SettingsCard {
            // Grounded Intelligence Row
            SettingsRowItem(
                icon = Icons.Default.Hub,
                title = "Grounded Intelligence",
                onClick = { }
            )

            HorizontalDivider(color = StitchCardOutline, thickness = 1.dp)

            // Local File System Row
            SettingsRowItem(
                icon = Icons.Default.FolderOpen,
                title = "Local File System",
                onClick = { }
            )

            HorizontalDivider(color = StitchCardOutline, thickness = 1.dp)

            // Trash Collection Row
            SettingsRowItem(
                icon = Icons.Default.DeleteOutline,
                title = "Trash Collection",
                onClick = onNavigateToTrash
            )

            HorizontalDivider(color = StitchCardOutline, thickness = 1.dp)

            // Clear All Notes Row
            SettingsRowItem(
                icon = Icons.Default.DeleteForever,
                title = "Clear All Notes",
                onClick = onClearAllNotes
            )
        }
    }
}

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = StitchSurface),
        border = BorderStroke(1.dp, StitchCardOutline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
private fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    rightContent: @Composable (RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(StitchSurfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = StitchTextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StitchTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = StitchTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (rightContent != null) {
            rightContent()
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                tint = StitchTextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun MonthlyUsageRing(
    progress: Float = 0.75f,
    percentageText: String = "75%",
    modifier: Modifier = Modifier
) {
    val trackColor = StitchSurfaceVariant
    val progressColor = WavelogsAccentOrange

    Box(
        modifier = modifier.size(80.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 7.dp.toPx()
            val diameter = size.minDimension - strokeWidth
            val topLeft = Offset(strokeWidth / 2, strokeWidth / 2)
            val arcSize = Size(diameter, diameter)

            // Track circle
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth)
            )

            // Progress arc starting from top (-90 degrees)
            drawArc(
                color = progressColor,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Text(
            text = percentageText,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = StitchTextPrimary
        )
    }
}

@Preview(showBackground = true)
@Composable
fun SettingsScreenPreview() {
    EchoNotesTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(StitchBackground)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AccountAndUsageSection(
                currentUserEmail = "lealemsisay85@gmail.com",
                onSyncNow = {},
                onEnableDrive = {},
                onShowAuthDialog = {}
            )
            AppearanceAndDisplaySection(
                interfaceScaleDisplayName = "Default",
                onNavigateToPerformanceAppearance = {},
                onNavigateToInterfaceScale = {}
            )
        }
    }
}
