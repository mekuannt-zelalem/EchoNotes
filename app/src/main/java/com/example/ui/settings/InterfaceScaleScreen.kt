package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.preferences.InterfaceScale
import com.example.data.local.preferences.UserPreferencesManager
import com.example.ui.theme.StitchBackground
import com.example.ui.theme.StitchCardOutline
import com.example.ui.theme.StitchPurple
import com.example.ui.theme.StitchPurpleContainer
import com.example.ui.theme.StitchPurpleText
import com.example.ui.theme.StitchSurface
import com.example.ui.theme.StitchTextMuted
import com.example.ui.theme.StitchTextPrimary
import com.example.ui.theme.StitchTextSecondary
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
fun InterfaceScaleScreen(onNavigateBack: () -> Unit) {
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
    val selectedScale by preferences.interfaceScale.collectAsState()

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
                            text = "Interface Scale",
                            color = StitchTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Choose a comfortable size",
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
                text = "This changes the size of text, controls and spacing throughout EchoNotes.",
                color = StitchTextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(bottom = 2.dp)
            )

            InterfaceScale.values().forEach { scale ->
                InterfaceScaleOption(
                    scale = scale,
                    selectedScale = selectedScale,
                    onSelect = { preferences.setInterfaceScale(scale) }
                )
            }

            Text(
                text = "You can change this setting at any time. Touch controls keep accessible minimum sizes.",
                color = StitchTextMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun InterfaceScaleOption(
    scale: InterfaceScale,
    selectedScale: InterfaceScale,
    onSelect: () -> Unit
) {
    val isSelected = scale == selectedScale
    val currentDensity = LocalDensity.current
    val relativeScale = scale.factor / selectedScale.factor
    val previewDensity = remember(currentDensity, relativeScale) {
        Density(
            density = currentDensity.density * relativeScale,
            fontScale = currentDensity.fontScale
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("interface_scale_option_${scale.preferenceValue}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) StitchPurpleContainer.copy(alpha = 0.55f) else StitchSurface
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) StitchPurple else StitchCardOutline
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = scale.displayName,
                        color = StitchTextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = scale.description,
                        color = StitchTextSecondary,
                        fontSize = 12.sp
                    )
                }
                RadioButton(
                    selected = isSelected,
                    onClick = onSelect,
                    colors = RadioButtonDefaults.colors(
                        selectedColor = StitchPurple,
                        unselectedColor = StitchTextMuted
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            CompositionLocalProvider(
                LocalDensity provides previewDensity,
                LocalMinimumInteractiveComponentSize provides (48.dp / scale.factor)
            ) {
                ScalePreview()
            }
        }
    }
}

@Composable
private fun ScalePreview() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = StitchBackground,
        border = BorderStroke(1.dp, StitchCardOutline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(StitchPurpleContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = null,
                    tint = StitchPurpleText,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "EchoNotes",
                    color = StitchTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "A quick preview",
                    color = StitchTextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(shape = RoundedCornerShape(12.dp), color = StitchPurple) {
                Text(
                    text = "Record",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    color = Color.White,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }
    }
}
