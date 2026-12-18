package com.example.data.remote.firebase

import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

    fun signInWithEmail(
        email: String,
        pass: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            auth.signInWithEmailAndPassword(email, pass)
                .addOnSuccessListener { onSuccess() }
                .addOnFailureListener { e -> onError(e.localizedMessage ?: "Sign in failed") }
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Firebase auth not initialized")
        }
    }

    fun signUpWithEmail(
        email: String,
        pass: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            auth.createUserWithEmailAndPassword(email, pass)
                .addOnSuccessListener { onSuccess() }
                .addOnFailureListener { e -> onError(e.localizedMessage ?: "Sign up failed") }
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Firebase auth not initialized")
        }
    }

    fun signInAnonymously(
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            auth.signInAnonymously()
                .addOnSuccessListener { onSuccess() }
                .addOnFailureListener { e -> onError(e.localizedMessage ?: "Anonymous auth failed") }
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Firebase auth not initialized")
        }
    }

    fun signInWithGoogle(
        idToken: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            auth.signInWithCredential(credential)
                .addOnSuccessListener { onSuccess() }
                .addOnFailureListener { e -> onError(e.localizedMessage ?: "Google sign-in failed") }
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Firebase auth not initialized")
        }
    }

    fun signOut() {
        try {
            auth.signOut()
        } catch (_: Exception) { }
    }

    companion object {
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
