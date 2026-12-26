package com.example.ui.navigation

sealed class Screen(val route: String) {
    object Splash : Screen("splash")
    object Dashboard : Screen("dashboard")
    object Favorites : Screen("favorites")
    object Recorder : Screen("recorder")
    object NoteDetail : Screen("note_detail/{noteId}") {
        fun createRoute(noteId: String) = "note_detail/$noteId"
    }
    object Chat : Screen("chat/{noteId}") {
        fun createRoute(noteId: String) = "chat/$noteId"
    }
    object Edit : Screen("edit/{noteId}") {
        fun createRoute(noteId: String) = "edit/$noteId"
    }
    object Settings : Screen("settings")
    object InterfaceScale : Screen("interface_scale")
    object PerformanceAppearance : Screen("performance_appearance")
    object Trash : Screen("trash")
    object Tasks : Screen("tasks")
    object AiStudyAssistant : Screen("ai_study")
    object Translation : Screen("translation")
    object OfflineVoiceModels : Screen("offline_voice_models")
}
