package com.example.ui.settings

import androidx.compose.runtime.Composable

@Composable
fun ModelDownloadScreen(onNavigateBack: () -> Unit) {
    OfflineVoiceModelsScreen(
        currentRoute = "",
        onNavigateBack = onNavigateBack
    )
}
