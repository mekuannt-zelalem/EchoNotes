package com.example.ui.auth

import android.content.Context
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.firebase.FirebaseAuthManager
import com.example.data.remote.firebase.GoogleSignInHelper
import com.example.data.remote.drive.DriveRepository
import com.example.domain.model.CloudSyncStatus
import com.example.domain.repository.NoteRepository
import com.example.util.findActivity
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AuthViewModel(
    private val noteRepository: NoteRepository,
    private val authManager: FirebaseAuthManager = FirebaseAuthManager.getInstance()
) : ViewModel() {

    val currentUser: StateFlow<FirebaseUser?> = authManager.currentUser

    val isLoggedIn: StateFlow<Boolean> = currentUser
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, authManager.isLoggedIn)

    val userEmail: String
        get() = authManager.userEmail

    val isFirebaseConfigured: Boolean
        get() = authManager.isConfigured

    val syncStatus: StateFlow<CloudSyncStatus> = noteRepository.observeSyncStatus()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CloudSyncStatus(
                isSignedIn = authManager.isLoggedIn,
                userId = authManager.currentUserId,
                email = authManager.userEmail,
                isFirebaseConfigured = authManager.isConfigured
            )
        )

    val unassignedNotesCount: StateFlow<Int> = noteRepository.getUnassignedNotesCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun signIn(email: String, pass: String, onSuccess: () -> Unit) {
        if (email.isBlank() || pass.isBlank()) {
            _errorMessage.value = "Please fill in email and password"
            return
        }
        _isLoading.value = true
        _errorMessage.value = null

        authManager.signInWithEmail(
            email = email,
            pass = pass,
            onSuccess = {
                _isLoading.value = false
                viewModelScope.launch {
                    noteRepository.triggerCloudSync()
                    onSuccess()
                }
            },
            onError = { err ->
                _isLoading.value = false
                _errorMessage.value = err
            }
        )
    }

    fun signUp(email: String, pass: String, onSuccess: () -> Unit) {
        if (email.isBlank() || pass.isBlank()) {
            _errorMessage.value = "Please fill in email and password"
            return
        }
        _isLoading.value = true
        _errorMessage.value = null

        authManager.signUpWithEmail(
            email = email,
            pass = pass,
            onSuccess = {
                _isLoading.value = false
                viewModelScope.launch {
                    noteRepository.triggerCloudSync()
                    onSuccess()
                }
            },
            onError = { err ->
                _isLoading.value = false
                _errorMessage.value = err
            }
        )
    }

    fun signOut() {
        authManager.signOut()
    }

    /**
     * Requests the Google Drive app-data scope (free audio backup). The hosting
     * Activity delivers the consent result to [DriveRepository].
     */
    fun enableDriveAudio(context: Context, onSuccess: () -> Unit = {}) {
        val activity = context.findActivity()
        if (activity == null) {
            _errorMessage.value = "Open EchoNotes from its main screen to authorize Google Drive."
            return
        }
        _isLoading.value = true
        _errorMessage.value = null

        viewModelScope.launch {
            val uid = authManager.currentUserId
            val token = DriveRepository.getInstance(context.applicationContext)
                .ensureToken(activity, uid, interactive = true)
            _isLoading.value = false
            if (token != null) {
                noteRepository.retryLocalOnlyAudio()
                onSuccess()
            } else {
                _errorMessage.value = "Google Drive permission was not granted."
            }
        }
    }

    /**
     * Google Sign-In via Credential Manager. [context] must be an Activity context
     * because Credential Manager shows an account picker UI.
     */
    fun signInWithGoogle(context: Context, onSuccess: () -> Unit) {
        _isLoading.value = true
        _errorMessage.value = null

        viewModelScope.launch {
            GoogleSignInHelper(context).requestIdToken()
                .onSuccess { idToken ->
                    authManager.signInWithGoogle(
                        idToken = idToken,
                        onSuccess = {
                            _isLoading.value = false
                            viewModelScope.launch {
                                noteRepository.triggerCloudSync()
                                onSuccess()
                            }
                        },
                        onError = { error ->
                            _isLoading.value = false
                            _errorMessage.value = error
                        }
                    )
                }
                .onFailure { error ->
                    _isLoading.value = false
                    _errorMessage.value = if (error is GetCredentialCancellationException) {
                        "Google sign-in cancelled."
                    } else {
                        error.localizedMessage ?: "Google sign-in failed."
                    }
                }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            noteRepository.triggerCloudSync()
        }
    }

    fun retryFailedSync() {
        noteRepository.retryFailedSync()
    }

    /** Explicitly links local (signed-out) recordings to the signed-in account. */
    fun migrateLocalNotes() {
        val userId = authManager.currentUserId
        if (userId.isBlank()) {
            _errorMessage.value = "Sign in before uploading local recordings."
            return
        }
        viewModelScope.launch {
            noteRepository.migrateUnassignedLocalNotesToUser(userId)
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }
}
