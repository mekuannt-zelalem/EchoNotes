package com.example.data.remote.firebase

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Firebase error code plus the raw SDK message (never contains credentials). */
data class AuthFailure(val code: String?, val message: String?)

class FirebaseAuthManager private constructor() {

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private val _currentUser = MutableStateFlow<FirebaseUser?>(null)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    val currentUserId: String
        get() = _currentUser.value?.uid ?: ""

    val userEmail: String
        get() = _currentUser.value?.email ?: if (_currentUser.value?.isAnonymous == true) "Guest Account" else ""

    val isLoggedIn: Boolean
        get() = _currentUser.value != null

    /** Firebase project the running APK is connected to (from google-services.json). */
    val projectId: String
        get() = try {
            FirebaseApp.getInstance().options.projectId.orEmpty()
        } catch (_: Exception) {
            ""
        }

    /**
     * False until google-services.json is provided and Firebase initializes.
     * The rest of the app keeps working offline in that case.
     */
    val isConfigured: Boolean
        get() = try {
            FirebaseApp.getInstance()
            true
        } catch (_: Exception) {
            false
        }

    init {
        try {
            _currentUser.value = auth.currentUser
            auth.addAuthStateListener { firebaseAuth ->
                _currentUser.value = firebaseAuth.currentUser
            }
        } catch (_: Exception) {
            // Firebase may not be initialized if google-services.json is missing
        }
    }

    /**
     * Clears persisted auth/Drive state when the APK's Firebase project changes.
     * Credentials from one Firebase project are not valid in another, which
     * otherwise surfaces as "supplied auth credential is incorrect".
     */
    fun ensureProjectConsistency(context: Context) {
        val currentProject = projectId
        if (currentProject.isBlank()) return

        val prefs = context.getSharedPreferences(AUTH_PREFS_NAME, Context.MODE_PRIVATE)
        val previousProject = prefs.getString(KEY_PROJECT_ID, null)
        if (previousProject != null && previousProject != currentProject) {
            signOut()
            context.getSharedPreferences(DRIVE_PREFS_NAME, Context.MODE_PRIVATE)
                .edit().clear().apply()
        }
        prefs.edit().putString(KEY_PROJECT_ID, currentProject).apply()
    }

    // ---------------------------------------------------------------------
    // Email / password
    // ---------------------------------------------------------------------

    fun signInWithEmail(
        email: String,
        pass: String,
        onSuccess: () -> Unit,
        onError: (AuthFailure) -> Unit
    ) {
        try {
            auth.signInWithEmailAndPassword(email.trim(), pass)
                .addOnSuccessListener {
                    _currentUser.value = auth.currentUser
                    onSuccess()
                }
                .addOnFailureListener { e -> onError(e.toAuthFailure()) }
        } catch (e: Exception) {
            onError(e.toAuthFailure())
        }
    }

    fun signUpWithEmail(
        email: String,
        pass: String,
        onSuccess: () -> Unit,
        onError: (AuthFailure) -> Unit
    ) {
        try {
            auth.createUserWithEmailAndPassword(email.trim(), pass)
                .addOnSuccessListener {
                    _currentUser.value = auth.currentUser
                    onSuccess()
                }
                .addOnFailureListener { e -> onError(e.toAuthFailure()) }
        } catch (e: Exception) {
            onError(e.toAuthFailure())
        }
    }

    fun sendPasswordResetEmail(
        email: String,
        onSuccess: () -> Unit,
        onError: (AuthFailure) -> Unit
    ) {
        try {
            auth.sendPasswordResetEmail(email.trim())
                .addOnSuccessListener { onSuccess() }
                .addOnFailureListener { e -> onError(e.toAuthFailure()) }
        } catch (e: Exception) {
            onError(e.toAuthFailure())
        }
    }

    fun verifyPasswordResetCode(
        code: String,
        onSuccess: () -> Unit,
        onError: (AuthFailure) -> Unit
    ) {
        try {
            auth.verifyPasswordResetCode(code)
                .addOnSuccessListener { onSuccess() }
                .addOnFailureListener { e -> onError(e.toAuthFailure()) }
        } catch (e: Exception) {
            onError(e.toAuthFailure())
        }
    }

    fun confirmPasswordReset(
        code: String,
        newPassword: String,
        onSuccess: () -> Unit,
        onError: (AuthFailure) -> Unit
    ) {
        try {
            auth.confirmPasswordReset(code, newPassword)
                .addOnSuccessListener { onSuccess() }
                .addOnFailureListener { e -> onError(e.toAuthFailure()) }
        } catch (e: Exception) {
            onError(e.toAuthFailure())
        }
    }

    // ---------------------------------------------------------------------
    // Google
    // ---------------------------------------------------------------------

    fun signInWithGoogle(
        idToken: String,
        onSuccess: () -> Unit,
        onError: (AuthFailure) -> Unit
    ) {
        try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            auth.signInWithCredential(credential)
                .addOnSuccessListener {
                    _currentUser.value = auth.currentUser
                    onSuccess()
                }
                .addOnFailureListener { e -> onError(e.toAuthFailure()) }
        } catch (e: Exception) {
            onError(e.toAuthFailure())
        }
    }

    /**
     * Explicitly links a Google provider to the signed-in account. The caller must
     * verify that the Google email matches the account email; nothing is merged
     * automatically.
     */
    fun linkGoogleAccount(
        idToken: String,
        onSuccess: () -> Unit,
        onError: (AuthFailure) -> Unit
    ) {
        val user = try {
            auth.currentUser
        } catch (e: Exception) {
            onError(e.toAuthFailure())
            return
        }
        if (user == null) {
            onError(AuthFailure("NO_CURRENT_USER", "Sign in before linking Google."))
            return
        }
        try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            user.linkWithCredential(credential)
                .addOnSuccessListener {
                    _currentUser.value = auth.currentUser
                    onSuccess()
                }
                .addOnFailureListener { e -> onError(e.toAuthFailure()) }
        } catch (e: Exception) {
            onError(e.toAuthFailure())
        }
    }

    /**
     * Adds an Email/Password provider to the signed-in account so it can also be used
     * with the email + password form on other devices. Requires a recent sign-in.
     */
    fun linkEmailPassword(
        password: String,
        onSuccess: () -> Unit,
        onError: (AuthFailure) -> Unit
    ) {
        val user = try {
            auth.currentUser
        } catch (e: Exception) {
            onError(e.toAuthFailure())
            return
        }
        val email = user?.email
        if (user == null || email.isNullOrBlank()) {
            onError(AuthFailure("NO_CURRENT_USER", "Sign in before adding a password."))
            return
        }
        try {
            val credential = EmailAuthProvider.getCredential(email, password)
            user.linkWithCredential(credential)
                .addOnSuccessListener {
                    _currentUser.value = auth.currentUser
                    onSuccess()
                }
                .addOnFailureListener { e -> onError(e.toAuthFailure()) }
        } catch (e: Exception) {
            onError(e.toAuthFailure())
        }
    }

    /**
     * Changes the password of the signed-in Email/Password account.
     * Reauthenticates with the current password first, as Firebase requires a
     * recent login for this operation.
     */
    fun changePassword(
        currentPassword: String,
        newPassword: String,
        onSuccess: () -> Unit,
        onError: (AuthFailure) -> Unit
    ) {
        val user = try {
            auth.currentUser
        } catch (e: Exception) {
            onError(e.toAuthFailure())
            return
        }
        val email = user?.email
        if (user == null || email.isNullOrBlank()) {
            onError(AuthFailure("NO_CURRENT_USER", "Sign in before changing your password."))
            return
        }
        try {
            val credential = EmailAuthProvider.getCredential(email, currentPassword)
            user.reauthenticate(credential)
                .addOnSuccessListener {
                    user.updatePassword(newPassword)
                        .addOnSuccessListener { onSuccess() }
                        .addOnFailureListener { e -> onError(e.toAuthFailure()) }
                }
                .addOnFailureListener { e -> onError(e.toAuthFailure()) }
        } catch (e: Exception) {
            onError(e.toAuthFailure())
        }
    }

    fun signInAnonymously(
        onSuccess: () -> Unit,
        onError: (AuthFailure) -> Unit
    ) {
        try {
            auth.signInAnonymously()
                .addOnSuccessListener {
                    _currentUser.value = auth.currentUser
                    onSuccess()
                }
                .addOnFailureListener { e -> onError(e.toAuthFailure()) }
        } catch (e: Exception) {
            onError(e.toAuthFailure())
        }
    }

    fun signOut() {
        try {
            auth.signOut()
            _currentUser.value = null
        } catch (_: Exception) {
        }
    }

    private fun Exception.toAuthFailure(): AuthFailure = AuthFailure(
        code = (this as? FirebaseAuthException)?.errorCode,
        message = localizedMessage
    )

    companion object {
        private const val AUTH_PREFS_NAME = "echonotes_auth_prefs"
        private const val KEY_PROJECT_ID = "firebase_project_id"
        private const val DRIVE_PREFS_NAME = "echonotes_drive_prefs"

        @Volatile
        private var INSTANCE: FirebaseAuthManager? = null

        fun getInstance(): FirebaseAuthManager {
            return INSTANCE ?: synchronized(this) {
                val instance = FirebaseAuthManager()
                INSTANCE = instance
                instance
            }
        }
    }
}
