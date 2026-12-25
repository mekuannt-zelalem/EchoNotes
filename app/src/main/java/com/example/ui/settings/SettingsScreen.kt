package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.StitchBackground
import com.example.ui.theme.StitchCardOutline
import com.example.ui.theme.StitchCyan
import com.example.ui.theme.StitchGreen
import com.example.ui.theme.StitchPurple
import com.example.ui.theme.StitchPurpleContainer
import com.example.ui.theme.StitchPurpleText
import com.example.ui.theme.StitchRed
import com.example.ui.theme.StitchRedContainer
import com.example.ui.theme.StitchSurface
import com.example.ui.theme.StitchSurfaceVariant
import com.example.ui.theme.StitchTextMuted
import com.example.ui.theme.StitchTextPrimary
import com.example.ui.theme.StitchTextSecondary
import com.example.ui.theme.ThemeManager
import com.example.ui.theme.stitchSwitchColors

import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import com.example.data.ai.GeminiAiClient
import com.example.data.local.preferences.UserPreferencesManager
import com.example.data.remote.drive.DriveRepository
import com.example.util.findActivity
import com.example.util.BiometricPromptManager
import com.example.util.BiometricStatus
import com.example.util.SettingsAuthSession
import androidx.fragment.app.FragmentActivity
import android.widget.Toast
import com.example.data.repository.NoteRepositoryImpl
import com.example.domain.repository.NoteRepository
import com.example.ui.auth.AuthDialog
import com.example.ui.auth.AuthViewModel
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import com.example.domain.model.CloudSyncStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    noteRepository: NoteRepository,
    onNavigateBack: () -> Unit,
    onNavigateToTrash: () -> Unit = {},
    onNavigateToInterfaceScale: () -> Unit = {},
    onNavigateToPerformanceAppearance: () -> Unit = {},
    onNavigate: (String) -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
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
                        onSuccess = {
                            SettingsAuthSession.unlock()
                        },
                        onError = { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            onNavigateBack()
                        }
                    )
                } else {
                    Toast.makeText(context, "Biometric authentication must be configured on your device to access Settings.", Toast.LENGTH_LONG).show()
                    onNavigateBack()
                }
            } else {
                onNavigateBack()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            SettingsAuthSession.invalidate()
        }
    }

    val interfaceScale by UserPreferencesManager.getInstance(context).interfaceScale.collectAsState()
    var isLiveSttFallbackEnabled by remember { mutableStateOf(true) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var showAuthDialog by remember { mutableStateOf(false) }
    val geminiClient = remember { GeminiAiClient(context) }
    var keySourceDescription by remember { mutableStateOf(geminiClient.getActiveKeySourceDescription()) }
    var activeModelName by remember { mutableStateOf(geminiClient.getActiveModel()) }

    val authViewModel = remember(noteRepository) { AuthViewModel(noteRepository) }
    val currentUser by authViewModel.currentUser.collectAsState()
    val syncStatus by authViewModel.syncStatus.collectAsState()
    val unassignedCount by authViewModel.unassignedNotesCount.collectAsState()
    val authError by authViewModel.errorMessage.collectAsState()
    val driveRepository = remember { DriveRepository.getInstance(context) }
    val driveAuthTick by driveRepository.authGeneration.collectAsState()
    val driveUid = currentUser?.uid ?: ""
    val isDriveAuthorized = remember(driveAuthTick, driveUid) {
        driveRepository.currentToken(driveUid) != null
    }
    val linkedDriveEmail = remember(driveAuthTick, driveUid) {
        driveRepository.linkedAccountEmail(driveUid)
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
                keySourceDescription = geminiClient.getActiveKeySourceDescription()
                activeModelName = geminiClient.getActiveModel()
            },
            onKeySaved = {
                keySourceDescription = geminiClient.getActiveKeySourceDescription()
                activeModelName = geminiClient.getActiveModel()
            }
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(StitchBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = StitchBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        ),
                        color = StitchTextPrimary
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = StitchTextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = StitchBackground)
            )
        },
        bottomBar = {
            com.example.ui.components.BottomNavigationBar(
                currentRoute = com.example.ui.navigation.Screen.Settings.route,
                onNavigate = onNavigate
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Appearance Section (Theme switch)
            Text(
                text = "Appearance",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = StitchCyan
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = StitchSurface),
                border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(StitchPurpleContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DarkMode,
                                contentDescription = null,
                                tint = StitchPurpleText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                "Dark Mode",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = StitchTextPrimary
                            )
                            Text(
                                if (ThemeManager.isDarkTheme) "Ultra-dark Google Stitch theme" else "Clean modern light theme",
                                fontSize = 12.sp,
                                color = StitchTextSecondary
                            )
                        }
                    }
                    Switch(
                        checked = ThemeManager.isDarkTheme,
                        onCheckedChange = { ThemeManager.setDarkTheme(it) },
                        colors = stitchSwitchColors(),
                        modifier = Modifier.testTag("dark_mode_switch")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = StitchSurface),
                border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onNavigateToPerformanceAppearance)
                    .testTag("performance_appearance_settings_row")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(StitchPurpleContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.BatteryChargingFull,
                                contentDescription = null,
                                tint = StitchPurpleText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                "Performance & Appearance",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = StitchTextPrimary
                            )
                            Text(
                                "Battery saver and animation controls",
                                fontSize = 12.sp,
                                color = StitchTextSecondary
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                        contentDescription = "Open performance and appearance settings",
                        tint = StitchTextMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Cloud Account & Synchronization Section
            Text(
                text = "Cloud Account & Sync",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = StitchCyan
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = StitchSurface),
                border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(StitchPurpleContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = StitchPurpleText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (currentUser != null) "Signed in" else "Not signed in",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = StitchTextPrimary
                            )
                            Text(
                                text = currentUser?.email
                                    ?: if (currentUser?.isAnonymous == true) "Guest account"
                                    else "Sign in to sync across devices",
                                fontSize = 12.sp,
                                color = StitchTextSecondary
                            )
                        }
                        TextButton(onClick = { showAuthDialog = true }) {
                            Text(
                                text = if (currentUser != null) "Manage" else "Sign in",
                                color = StitchCyan,
                                fontSize = 12.sp
                            )
                        }
                    }

                    if (!authViewModel.isFirebaseConfigured) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Firebase is not configured in this build. Add google-services.json to enable cloud sync.",
                            fontSize = 12.sp,
                            color = StitchRed
                        )
                    }

                    if (currentUser != null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        SyncStatusRow(syncStatus)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = authViewModel::syncNow,
                                enabled = !syncStatus.isSyncing
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = StitchCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Sync now", color = StitchCyan, fontSize = 12.sp)
                            }
                            if (syncStatus.failedUploads > 0) {
                                TextButton(onClick = authViewModel::retryFailedSync) {
                                    Icon(
                                        imageVector = Icons.Default.CloudOff,
                                        contentDescription = null,
                                        tint = StitchRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Retry failed", color = StitchRed, fontSize = 12.sp)
                                }
                            }
                        }
                        if (!syncStatus.isAudioStorageEnabled && !isDriveAuthorized) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Audio isn't syncing yet: enable Google Drive backup below, or Firebase Storage.",
                                fontSize = 11.sp,
                                color = StitchTextMuted
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = null,
                                tint = if (isDriveAuthorized) StitchGreen else StitchCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Google Drive audio backup",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = StitchTextPrimary
                                )
                                Text(
                                    text = when {
                                        isDriveAuthorized -> "On • $linkedDriveEmail • syncs across devices"
                                        linkedDriveEmail != null -> "Linked to $linkedDriveEmail • refreshes when online"
                                        else -> "Off • audio stays on this device"
                                    },
                                    fontSize = 11.sp,
                                    color = StitchTextSecondary
                                )
                            }
                            TextButton(onClick = { authViewModel.enableDriveAudio(context) }) {
                                Text(
                                    text = if (isDriveAuthorized) "Refresh" else "Enable",
                                    color = StitchCyan,
                                    fontSize = 12.sp
                                )
                            }
                            if (linkedDriveEmail != null) {
                                TextButton(
                                    onClick = {
                                        driveRepository.unlink(driveUid)
                                        authViewModel.enableDriveAudio(context)
                                    }
                                ) {
                                    Text("Change", color = StitchTextSecondary, fontSize = 11.sp)
                                }
                            }
                        }

                        if (authError != null) {
                            Text(
                                text = authError ?: "",
                                fontSize = 11.sp,
                                color = StitchRed
                            )
                        }
                    }

                    if (unassignedCount > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "$unassignedCount local recording${if (unassignedCount == 1) "" else "s"} not linked to an account",
                            fontSize = 12.sp,
                            color = StitchTextSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = authViewModel::migrateLocalNotes,
                            enabled = currentUser != null,
                            colors = ButtonDefaults.buttonColors(containerColor = StitchPurple)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Upload,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Upload to this account", color = Color.White, fontSize = 12.sp)
                        }
                        if (currentUser == null) {
                            Text(
                                text = "Sign in first to link these recordings.",
                                fontSize = 11.sp,
                                color = StitchTextMuted
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Display & Accessibility",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = StitchCyan
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = StitchSurface),
                border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onNavigateToInterfaceScale)
                    .testTag("interface_scale_settings_row")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(StitchPurpleContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = StitchPurpleText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                "Interface Scale",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = StitchTextPrimary
                            )
                            Text(
                                "${interfaceScale.displayName} · Adjust text and layout size",
                                fontSize = 12.sp,
                                color = StitchTextSecondary
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                        contentDescription = "Choose interface scale",
                        tint = StitchTextMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Trash & Data Management Section
            Text(
                text = "Trash & Recovery",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = StitchCyan
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = StitchSurface),
                border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onNavigateToTrash)
                    .testTag("trash_collection_row")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(StitchRedContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = null,
                                tint = StitchRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                "Trash Collection",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = StitchTextPrimary
                            )
                            Text(
                                "Restore deleted recordings or delete forever",
                                fontSize = 12.sp,
                                color = StitchTextSecondary
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                        contentDescription = "View Trash",
                        tint = StitchTextMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // AI Intelligence Section
            Text(
                text = "Voice & AI Intelligence",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = StitchCyan
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = StitchSurface),
                border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(imageVector = Icons.Default.Mic, contentDescription = null, tint = StitchPurpleText)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Speech-to-Text Fallback", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = StitchTextPrimary)
                                Text("Auto-recovers audio stream if interrupted", fontSize = 12.sp, color = StitchTextSecondary)
                            }
                        }
                        Switch(
                            checked = isLiveSttFallbackEnabled,
                            onCheckedChange = { isLiveSttFallbackEnabled = it },
                            colors = stitchSwitchColors()
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, tint = StitchCyan)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("AI Model Engine", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = StitchTextPrimary)
                            Text("Google $activeModelName (Auto-Detected)", fontSize = 12.sp, color = StitchCyan)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showApiKeyDialog = true }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(imageVector = Icons.Default.Key, contentDescription = null, tint = StitchPurpleText)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("AI API Keys", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = StitchTextPrimary)
                                Text("$keySourceDescription · Live captions", fontSize = 12.sp, color = StitchTextSecondary)
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = "Configure Key",
                            tint = StitchTextMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Storage & Security Section
            Text(
                text = "Storage & Grounding",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = StitchCyan
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = StitchSurface),
                border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = StitchCyan)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Grounded Intelligence", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = StitchTextPrimary)
                            Text("Chat & takeaways are strictly derived from your note transcripts", fontSize = 12.sp, color = StitchTextSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(imageVector = Icons.Default.Info, contentDescription = null, tint = StitchTextSecondary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Local File System", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = StitchTextPrimary)
                            Text("Audio (.m4a), Transcripts (.txt), Summaries (.md)", fontSize = 12.sp, color = StitchTextSecondary)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // About Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = StitchSurfaceVariant.copy(alpha = 0.5f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("EchoNotes", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = StitchCyan)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("AI Voice Intelligence & Real-Time Synthesis", fontSize = 13.sp, color = StitchTextSecondary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("v1.3.0 • Google Stitch Edition", fontSize = 11.sp, color = StitchTextMuted)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SyncStatusRow(syncStatus: CloudSyncStatus) {
    val (icon, tint, label) = when {
        syncStatus.failedUploads > 0 -> Triple(
            Icons.Default.CloudOff,
            StitchRed,
            "${syncStatus.failedUploads} upload${if (syncStatus.failedUploads == 1) "" else "s"} failed"
        )

        syncStatus.isSyncing || syncStatus.pendingUploads > 0 || syncStatus.pendingDeletions > 0 -> Triple(
            Icons.Default.CloudSync,
            StitchCyan,
            buildString {
                append(if (syncStatus.isSyncing) "Syncing" else "Waiting to sync")
                append(" • ${syncStatus.pendingUploads} pending")
                if (syncStatus.pendingDeletions > 0) append(" • ${syncStatus.pendingDeletions} to delete")
            }
        )

        syncStatus.lastError != null -> Triple(
            Icons.Default.CloudOff,
            StitchRed,
            syncStatus.lastError ?: "Cloud sync issue"
        )

        else -> Triple(
            Icons.Default.CloudDone,
            StitchGreen,
            if (syncStatus.lastSyncedAt > 0L) {
                "Up to date • ${android.text.format.DateUtils.getRelativeTimeSpanString(syncStatus.lastSyncedAt)}"
            } else {
                "Up to date"
            }
        )
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        if (syncStatus.isSyncing) {
            CircularProgressIndicator(
                color = StitchCyan,
                strokeWidth = 2.dp,
                modifier = Modifier.size(14.dp)
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            color = StitchTextSecondary
        )
    }
}
