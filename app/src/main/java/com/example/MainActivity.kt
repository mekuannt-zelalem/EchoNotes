package com.example

import android.os.Bundle
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.example.data.remote.drive.DriveRepository
import com.example.data.remote.firebase.FirebaseAuthManager
import com.example.data.repository.AiIntelligenceRepositoryImpl
import com.example.data.repository.NoteRepositoryImpl
import com.example.ui.auth.AuthLinkParser
import com.example.ui.auth.PasswordResetScreen
import com.example.ui.auth.PasswordResetViewModel
import com.example.ui.chat.ChatWithNoteScreen
import com.example.ui.chat.ChatWithNoteViewModel
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.dashboard.DashboardViewModel
import com.example.ui.detail.NoteDetailScreen
import com.example.ui.detail.NoteDetailViewModel
import com.example.ui.edit.EditTranscriptScreen
import com.example.ui.edit.EditTranscriptViewModel
import com.example.ui.favorites.FavoritesScreen
import com.example.ui.navigation.Screen
import com.example.ui.recorder.RecorderScreen
import com.example.ui.recorder.RecorderViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.InterfaceScaleScreen
import com.example.ui.settings.PerformanceAppearanceScreen
import com.example.ui.settings.OfflineVoiceModelsScreen
import com.example.ui.splash.SplashScreen
import com.example.ui.theme.EchoNotesTheme
import com.example.ui.theme.LocalPerformanceAppearance
import com.example.ui.theme.ThemeManager
import com.example.data.local.preferences.AppAnimationMode
import com.example.ui.tasks.TasksScreen
import com.example.ui.tasks.TasksViewModel
import com.example.ui.trash.TrashScreen
import com.example.ui.trash.TrashViewModel
import com.example.ui.study.AiStudyAssistantScreen
import com.example.ui.translation.TranslationScreen
import com.example.util.PermissionResultDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private val passwordResetCode = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        ThemeManager.init(applicationContext)
        com.example.data.ai.GeminiAiClient.init(applicationContext)
        com.example.data.speech.BackgroundTranscriptionManager.ensureSilentNotificationChannel(applicationContext)

        // Credentials from a previous Firebase project are invalid here.
        FirebaseAuthManager.getInstance().ensureProjectConsistency(applicationContext)
        handleAuthIntent(intent)

        val noteRepository = NoteRepositoryImpl(applicationContext)
        val aiRepository = AiIntelligenceRepositoryImpl()

        // Refresh Google Drive audio-sync consent silently when the app opens.
        lifecycleScope.launch {
            val drive = DriveRepository.getInstance(applicationContext)
            val uid = FirebaseAuthManager.getInstance().currentUserId
            if (drive.hasConsent(uid) &&
                drive.ensureToken(this@MainActivity, uid, interactive = false) != null
            ) {
                noteRepository.retryLocalOnlyAudio()
            }
        }

        setContent {
            val resetCode by passwordResetCode.collectAsState()
            val resetViewModel = remember { PasswordResetViewModel() }

            EchoNotesTheme(darkTheme = ThemeManager.isDarkTheme) {
                if (resetCode != null) {
                    PasswordResetScreen(
                        code = resetCode.orEmpty(),
                        viewModel = resetViewModel,
                        onBackToLogin = { passwordResetCode.value = null }
                    )
                } else {
                    EchoNotesApp(
                        noteRepository = noteRepository,
                        aiRepository = aiRepository
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAuthIntent(intent)
    }

    private fun handleAuthIntent(intent: Intent?) {
        val code = AuthLinkParser.parseResetCode(intent?.data?.toString()) ?: return
        passwordResetCode.value = code
        // Consume the link so activity recreation doesn't reopen the reset screen.
        intent?.data = null
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PermissionResultDispatcher.RECORD_AUDIO_REQUEST_CODE) {
            PermissionResultDispatcher.dispatch(
                requestCode,
                grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            )
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == DriveRepository.AUTH_REQUEST_CODE) {
            DriveRepository.getInstance(applicationContext).onAuthResult(resultCode)
        }
    }

    override fun onStop() {
        super.onStop()
        com.example.util.SettingsAuthSession.invalidate()
    }
}

@Composable
fun EchoNotesApp(
    noteRepository: NoteRepositoryImpl,
    aiRepository: AiIntelligenceRepositoryImpl
) {
    val navController = rememberNavController()
    val animationMode = LocalPerformanceAppearance.current.effectiveAnimationMode

    androidx.compose.runtime.DisposableEffect(navController) {
        val listener = androidx.navigation.NavController.OnDestinationChangedListener { _, _, _ ->
            com.example.data.audio.GlobalAudioPlayer.stopAndRelease()
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose {
            navController.removeOnDestinationChangedListener(listener)
            com.example.data.audio.GlobalAudioPlayer.stopAndRelease()
        }
    }

    NavHost(
        navController = navController,
        startDestination = Screen.Splash.route,
        modifier = Modifier.fillMaxSize(),
        enterTransition = {
            when (animationMode) {
                AppAnimationMode.OFF -> EnterTransition.None
                AppAnimationMode.NORMAL -> slideInHorizontally(
                    initialOffsetX = { fullWidth -> (fullWidth * 0.15f).toInt() },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeIn(animationSpec = tween(320))
                AppAnimationMode.SMOOTH -> slideInHorizontally(
                    initialOffsetX = { fullWidth -> (fullWidth * 0.12f).toInt() },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeIn(animationSpec = tween(360))
            }
        },
        exitTransition = {
            when (animationMode) {
                AppAnimationMode.OFF -> ExitTransition.None
                AppAnimationMode.NORMAL -> slideOutHorizontally(
                    targetOffsetX = { fullWidth -> -(fullWidth * 0.15f).toInt() },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + fadeOut(animationSpec = tween(280))
                AppAnimationMode.SMOOTH -> slideOutHorizontally(
                    targetOffsetX = { fullWidth -> -(fullWidth * 0.12f).toInt() },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeOut(animationSpec = tween(320))
            }
        },
        popEnterTransition = {
            when (animationMode) {
                AppAnimationMode.OFF -> EnterTransition.None
                AppAnimationMode.NORMAL -> slideInHorizontally(
                    initialOffsetX = { fullWidth -> -(fullWidth * 0.15f).toInt() },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeIn(animationSpec = tween(320))
                AppAnimationMode.SMOOTH -> slideInHorizontally(
                    initialOffsetX = { fullWidth -> -(fullWidth * 0.12f).toInt() },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeIn(animationSpec = tween(360))
            }
        },
        popExitTransition = {
            when (animationMode) {
                AppAnimationMode.OFF -> ExitTransition.None
                AppAnimationMode.NORMAL -> slideOutHorizontally(
                    targetOffsetX = { fullWidth -> (fullWidth * 0.15f).toInt() },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + fadeOut(animationSpec = tween(280))
                AppAnimationMode.SMOOTH -> slideOutHorizontally(
                    targetOffsetX = { fullWidth -> (fullWidth * 0.12f).toInt() },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeOut(animationSpec = tween(320))
            }
        }
    ) {
        // 0. Splash Screen
        composable(Screen.Splash.route) {
            SplashScreen(
                onSplashFinished = {
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                }
            )
        }

        // 1. Dashboard Screen (Google Stitch Ultra-Dark / Clean Light Design)
        composable(Screen.Dashboard.route) {
            val viewModel = remember { DashboardViewModel(navController.context, noteRepository, aiRepository) }
            DashboardScreen(
                viewModel = viewModel,
                onNavigateToRecord = { navController.navigate(Screen.Recorder.route) },
                onNavigateToDetail = { noteId ->
                    navController.navigate(Screen.NoteDetail.createRoute(noteId))
                },
                onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                onNavigateToTasks = { navController.navigate(Screen.Tasks.route) },
                onNavigate = { route -> navController.navigate(route) }
            )
        }

        composable(Screen.Favorites.route) {
            FavoritesScreen(
                noteRepository = noteRepository,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToDetail = { noteId ->
                    navController.navigate(Screen.NoteDetail.createRoute(noteId))
                },
                onNavigate = { route -> navController.navigate(route) }
            )
        }

        // 2. Audio Recorder Screen (Live Speech Streaming + Fallback Engine)
        composable(Screen.Recorder.route) {
            val viewModel = remember {
                RecorderViewModel(
                    context = navController.context,
                    noteRepository = noteRepository,
                    aiRepository = aiRepository
                )
            }
            RecorderScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToDetail = { _ ->
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(Screen.Recorder.route) { inclusive = true }
                    }
                },
                onNavigate = { route -> navController.navigate(route) }
            )
        }

        // 3. Note Detail Screen
        composable(
            route = Screen.NoteDetail.route,
            arguments = listOf(navArgument("noteId") { type = NavType.StringType })
        ) { backStackEntry ->
            val noteId = backStackEntry.arguments?.getString("noteId") ?: ""
            val viewModel = remember(noteId) {
                NoteDetailViewModel(
                    context = navController.context,
                    noteId = noteId,
                    noteRepository = noteRepository,
                    aiRepository = aiRepository
                )
            }
            NoteDetailScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEdit = { id ->
                    navController.navigate(Screen.Edit.createRoute(id))
                },
                onNavigateToChat = { id ->
                    navController.navigate(Screen.Chat.createRoute(id))
                }
            )
        }

        // 4. Chat With Note Screen (Dedicated Isolated Note Chat)
        composable(
            route = Screen.Chat.route,
            arguments = listOf(navArgument("noteId") { type = NavType.StringType })
        ) { backStackEntry ->
            val noteId = backStackEntry.arguments?.getString("noteId") ?: ""
            val viewModel = remember(noteId) {
                ChatWithNoteViewModel(
                    noteId = noteId,
                    noteRepository = noteRepository,
                    aiRepository = aiRepository
                )
            }
            ChatWithNoteScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigate = { route -> navController.navigate(route) }
            )
        }

        // 5. Edit Transcript Screen
        composable(
            route = Screen.Edit.route,
            arguments = listOf(navArgument("noteId") { type = NavType.StringType })
        ) { backStackEntry ->
            val noteId = backStackEntry.arguments?.getString("noteId") ?: ""
            val viewModel = remember(noteId) {
                EditTranscriptViewModel(
                    noteId = noteId,
                    noteRepository = noteRepository,
                    aiRepository = aiRepository
                )
            }
            EditTranscriptScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // 6. Settings Screen
        composable(Screen.Settings.route) {
            SettingsScreen(
                noteRepository = noteRepository,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToTrash = { navController.navigate(Screen.Trash.route) },
                onNavigateToInterfaceScale = {
                    navController.navigate(Screen.InterfaceScale.route)
                },
                onNavigateToPerformanceAppearance = {
                    navController.navigate(Screen.PerformanceAppearance.route)
                },
                onNavigate = { route -> navController.navigate(route) }
            )
        }

        composable(Screen.InterfaceScale.route) {
            InterfaceScaleScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.PerformanceAppearance.route) {
            PerformanceAppearanceScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.OfflineVoiceModels.route) {
            OfflineVoiceModelsScreen(
                currentRoute = Screen.OfflineVoiceModels.route,
                onNavigateBack = { navController.popBackStack() },
                onNavigate = { route -> navController.navigate(route) }
            )
        }

        // 7. Trash Collection Screen
        composable(Screen.Trash.route) {
            val viewModel = remember { TrashViewModel(noteRepository) }
            TrashScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToDetail = { id -> navController.navigate(Screen.NoteDetail.createRoute(id)) }
            )
        }

        composable(Screen.Tasks.route) {
            val viewModel = remember { TasksViewModel(noteRepository) }
            TasksScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToNote = { id -> navController.navigate(Screen.NoteDetail.createRoute(id)) }
            )
        }

        // 8. AI Study Assistant Screen
        composable(Screen.AiStudyAssistant.route) {
            AiStudyAssistantScreen(
                currentRoute = Screen.AiStudyAssistant.route,
                onNavigate = { route -> navController.navigate(route) }
            )
        }

        // 9. Translation Screen
        composable(Screen.Translation.route) {
            TranslationScreen(
                currentRoute = Screen.Translation.route,
                onNavigate = { route -> navController.navigate(route) }
            )
        }
    }
}
