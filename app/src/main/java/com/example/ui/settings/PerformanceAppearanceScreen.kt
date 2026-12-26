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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.preferences.AppAnimationMode
import com.example.data.local.preferences.UserPreferencesManager
import com.example.ui.theme.StitchBackground
import com.example.ui.theme.StitchCardOutline
import com.example.ui.theme.StitchCyan
import com.example.ui.theme.StitchPurple
import com.example.ui.theme.StitchPurpleContainer
import com.example.ui.theme.StitchPurpleText
import com.example.ui.theme.StitchSurface
import com.example.ui.theme.StitchTextMuted
import com.example.ui.theme.StitchTextPrimary
import com.example.ui.theme.StitchTextSecondary
import com.example.ui.theme.stitchSwitchColors
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import com.example.util.findActivity
import com.example.util.BiometricPromptManager
import com.example.util.BiometricStatus
import com.example.util.SettingsAuthSession
import androidx.fragment.app.FragmentActivity
import android.widget.Toast

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerformanceAppearanceScreen(onNavigateBack: () -> Unit) {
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

    val preferences = remember(context) { UserPreferencesManager.getInstance(context) }
    val batterySaverEnabled by preferences.batterySaverEnabled.collectAsState()
    val selectedAnimationMode by preferences.animationMode.collectAsState()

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
                    Column {
                        Text(
                            text = "Performance & Appearance",
                            color = StitchTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tune power use and motion",
                            color = StitchTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = StitchTextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = StitchBackground)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Battery Saver Mode",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = StitchCyan
                )
            )
            BatterySaverCard(
                enabled = batterySaverEnabled,
                onEnabledChange = preferences::setBatterySaverEnabled
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Animation Settings",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = StitchCyan
                )
            )
            AppAnimationMode.values().forEach { mode ->
                AnimationModeCard(
                    mode = mode,
                    selected = selectedAnimationMode == mode,
                    onSelect = { preferences.setAnimationMode(mode) }
                )
            }
            Text(
                text = "Battery Saver temporarily reduces visual motion. Your selected animation mode is kept and restored when Battery Saver is turned off.",
                color = StitchTextMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun BatterySaverCard(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StitchSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("battery_saver_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(StitchPurpleContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.BatteryChargingFull,
                    contentDescription = null,
                    tint = StitchPurpleText,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Battery Saver",
                    color = StitchTextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (enabled) "On · Decorative motion is reduced" else "Off · Use your animation selection",
                    color = StitchTextSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Recording, playback, sync, reminders and notifications remain available.",
                    color = StitchTextMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onEnabledChange,
                colors = stitchSwitchColors(),
                modifier = Modifier
                    .semantics { contentDescription = "Battery Saver Mode" }
                    .testTag("battery_saver_switch")
            )
        }
    }
}

@Composable
private fun AnimationModeCard(
    mode: AppAnimationMode,
    selected: Boolean,
    onSelect: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) StitchPurpleContainer.copy(alpha = 0.45f) else StitchSurface
        ),
        border = androidx.compose.foundation.BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) StitchPurple else StitchCardOutline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
            .testTag("animation_mode_${mode.preferenceValue}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = if (selected) StitchPurpleText else StitchTextMuted,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mode.displayName,
                    color = StitchTextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = mode.description,
                    color = StitchTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
            RadioButton(
                selected = selected,
                onClick = onSelect,
                colors = RadioButtonDefaults.colors(selectedColor = StitchPurple)
            )
        }
    }
}
