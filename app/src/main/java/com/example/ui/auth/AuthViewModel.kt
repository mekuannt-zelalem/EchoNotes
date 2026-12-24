package com.example.ui.auth

import android.content.Context
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.drive.DriveRepository
import com.example.data.remote.firebase.AuthFailure
import com.example.data.remote.firebase.FirebaseAuthManager
import com.example.data.remote.firebase.GoogleSignInHelper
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

data class PasswordRecoveryUiState(
    val email: String = "",
    val isSending: Boolean = false,
    val sent: Boolean = false,
    val error: String? = null
)

data class GoogleLinkUiState(
    val isLinking: Boolean = false,
    val linked: Boolean = false,
    val error: String? = null
)

data class PasswordLinkUiState(
    val isLoading: Boolean = false,
    val successMessage: String? = null,
    val error: String? = null
)

class AuthViewModel(
    private val noteRepository: NoteRepository,
    private val authManager: FirebaseAuthManager = FirebaseAuthManager.getInstance(),
    private val googleSignInHelperFactory: (Context) -> GoogleSignInHelper = { GoogleSignInHelper(it) }
) : ViewModel() {

    val currentUser: StateFlow<FirebaseUser?> = authManager.currentUser

    val isLoggedIn: StateFlow<Boolean> = currentUser
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, authManager.isLoggedIn)

    val userEmail: String
        get() = authManager.userEmail

    val isFirebaseConfigured: Boolean
        get() = authManager.isConfigured

    /** Shown in the account dialog to diagnose multi-project confusion. */
    val projectId: String
        get() = authManager.projectId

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

    private val _recoveryState = MutableStateFlow(PasswordRecoveryUiState())
    val recoveryState: StateFlow<PasswordRecoveryUiState> = _recoveryState.asStateFlow()

    private val _linkState = MutableStateFlow(GoogleLinkUiState())
    val linkState: StateFlow<GoogleLinkUiState> = _linkState.asStateFlow()

    private val _passwordLinkState = MutableStateFlow(PasswordLinkUiState())
    val passwordLinkState: StateFlow<PasswordLinkUiState> = _passwordLinkState.asStateFlow()

    // ---------------------------------------------------------------------
    // Email / password
    // ---------------------------------------------------------------------

    fun signIn(email: String, pass: String, onSuccess: () -> Unit) {
        val emailError = AuthValidators.validateEmail(email)
        if (emailError != null) {
            _errorMessage.value = emailError
            return
        }
        if (pass.isBlank()) {
            _errorMessage.value = "Please enter your password."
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
            onError = { failure ->
                _isLoading.value = false
                _errorMessage.value = AuthErrorMapper.message(failure, AuthOperation.SIGN_IN)
            }
        )
    }

    fun signUp(email: String, pass: String, onSuccess: () -> Unit) {
        val validationError = AuthValidators.validateEmail(email)
            ?: AuthValidators.validatePassword(pass)
        if (validationError != null) {
            _errorMessage.value = validationError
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
            onError = { failure ->
                _isLoading.value = false
                _errorMessage.value = AuthErrorMapper.message(failure, AuthOperation.SIGN_UP)
            }
        )
    }

    // ---------------------------------------------------------------------
    // Password recovery
    // ---------------------------------------------------------------------

    fun sendPasswordReset(email: String) {
        val normalized = email.trim()
        val validationError = AuthValidators.validateEmail(normalized)
        if (validationError != null) {
            _recoveryState.value = PasswordRecoveryUiState(
                email = normalized,
                error = validationError
            )
            return
        }

        _recoveryState.value = PasswordRecoveryUiState(email = normalized, isSending = true)
        authManager.sendPasswordResetEmail(
            email = normalized,
            onSuccess = {
                // Generic message: never reveal whether the address is registered.
                _recoveryState.value = PasswordRecoveryUiState(
                    email = normalized,
                    sent = true
                )
            },
            onError = { failure ->
                _recoveryState.value = PasswordRecoveryUiState(
                    email = normalized,
                    error = AuthErrorMapper.message(failure, AuthOperation.PASSWORD_RESET)
                )
            }
        )
    }

    fun resetRecoveryState() {
        _recoveryState.value = PasswordRecoveryUiState()
    }

    // ---------------------------------------------------------------------
    // Google
    // ---------------------------------------------------------------------

    /**
     * Google Sign-In via Credential Manager. [context] must be an Activity context
     * because Credential Manager shows an account picker UI. A fresh ID token is
     * requested on every attempt.
     */
    fun signInWithGoogle(context: Context, onSuccess: () -> Unit) {
        val activity = context.findActivity()
        if (activity == null) {
            _errorMessage.value = "Open EchoNotes from its main screen to sign in with Google."
            return
        }

        _isLoading.value = true
        _errorMessage.value = null

        viewModelScope.launch {
            googleSignInHelperFactory(activity).requestIdToken()
                .onSuccess { google ->
                    authManager.signInWithGoogle(
                        idToken = google.idToken,
                        onSuccess = {
                            _isLoading.value = false
                            viewModelScope.launch {
                                noteRepository.triggerCloudSync()
                                onSuccess()
                            }
                        },
                        onError = { failure ->
                            _isLoading.value = false
                            _errorMessage.value =
                                AuthErrorMapper.message(failure, AuthOperation.GOOGLE_SIGN_IN)
                        }
                    )
                }
                .onFailure { error ->
                    _isLoading.value = false
                    _errorMessage.value = GoogleSignInErrorMapper.message(error, projectId)
                }
        }
    }

    /**
     * Explicitly links Google to the signed-in account. Only the Google account
     * with the same email is accepted; nothing is merged silently.
     */
    fun linkGoogleAccount(context: Context) {
        val user = currentUser.value ?: return
        val activity = context.findActivity()
        if (activity == null) {
            _linkState.value = GoogleLinkUiState(
                error = "Open EchoNotes from its main screen to link Google."
            )
            return
        }
        _linkState.value = GoogleLinkUiState(isLinking = true)

        viewModelScope.launch {
            googleSignInHelperFactory(activity).requestIdToken()
                .onSuccess { google ->
                    if (google.email.isNotBlank() &&
                        !google.email.equals(user.email.orEmpty(), ignoreCase = true)
                    ) {
                        _linkState.value = GoogleLinkUiState(
                            error = "Choose the Google account with the same email as this EchoNotes account."
                        )
                        return@onSuccess
                    }
                    authManager.linkGoogleAccount(
                        idToken = google.idToken,
                        onSuccess = {
                            _linkState.value = GoogleLinkUiState(linked = true)
                        },
                        onError = { failure ->
                            _linkState.value = GoogleLinkUiState(
                                error = AuthErrorMapper.message(failure, AuthOperation.LINK_GOOGLE)
                            )
                        }
                    )
                }
                .onFailure { error ->
                    _linkState.value = GoogleLinkUiState(
                        error = if (error is GetCredentialCancellationException) {
                            "Google account linking cancelled."
                        } else {
                            GoogleSignInErrorMapper.message(error, projectId)
                        }
                    )
                }
        }
    }

    fun resetLinkState() {
        _linkState.value = GoogleLinkUiState()
    }

    /** Adds an Email/Password provider to a Google-only account. */
    fun linkPassword(password: String, confirmation: String) {
        val validationError = AuthValidators.validatePassword(password)
            ?: AuthValidators.validatePasswordConfirmation(password, confirmation)
        if (validationError != null) {
            _passwordLinkState.value = PasswordLinkUiState(error = validationError)
            return
        }

        _passwordLinkState.value = PasswordLinkUiState(isLoading = true)
        authManager.linkEmailPassword(
            password = password,
            onSuccess = {
                _passwordLinkState.value = PasswordLinkUiState(
                    successMessage = "Password added. You can now log in with email and password."
                )
            },
            onError = { failure ->
                _passwordLinkState.value = PasswordLinkUiState(
                    error = AuthErrorMapper.message(failure, AuthOperation.LINK_PASSWORD)
                )
            }
        )
    }

    fun changePassword(currentPassword: String, newPassword: String, confirmation: String) {
        if (currentPassword.isBlank()) {
            _passwordLinkState.value = PasswordLinkUiState(
                error = "Enter your current password."
            )
            return
        }
        val validationError = AuthValidators.validatePassword(newPassword)
            ?: AuthValidators.validatePasswordConfirmation(newPassword, confirmation)
        if (validationError != null) {
            _passwordLinkState.value = PasswordLinkUiState(error = validationError)
            return
        }

        _passwordLinkState.value = PasswordLinkUiState(isLoading = true)
        authManager.changePassword(
            currentPassword = currentPassword,
            newPassword = newPassword,
            onSuccess = {
                _passwordLinkState.value = PasswordLinkUiState(
                    successMessage = "Password changed successfully."
                )
            },
            onError = { failure ->
                _passwordLinkState.value = PasswordLinkUiState(
                    error = AuthErrorMapper.message(failure, AuthOperation.CHANGE_PASSWORD)
                )
            }
        )
    }

    fun resetPasswordLinkState() {
        _passwordLinkState.value = PasswordLinkUiState()
    }

    // ---------------------------------------------------------------------
    // Account / sync helpers
    // ---------------------------------------------------------------------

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
