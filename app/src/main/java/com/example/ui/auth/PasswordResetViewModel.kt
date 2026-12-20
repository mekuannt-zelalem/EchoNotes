package com.example.ui.auth

import androidx.lifecycle.ViewModel
import com.example.data.remote.firebase.FirebaseAuthManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PasswordResetUiState(
    val isVerifying: Boolean = true,
    val isValidCode: Boolean = false,
    val isSubmitting: Boolean = false,
    val isComplete: Boolean = false,
    val error: String? = null,
    val fieldError: String? = null
)

class PasswordResetViewModel(
    private val authManager: FirebaseAuthManager = FirebaseAuthManager.getInstance()
) : ViewModel() {

    private val _uiState = MutableStateFlow(PasswordResetUiState())
    val uiState: StateFlow<PasswordResetUiState> = _uiState.asStateFlow()

    private var verifiedCode: String? = null

    fun verifyCode(code: String) {
        if (code == verifiedCode && _uiState.value.isValidCode) return
        if (code.isBlank()) {
            _uiState.value = PasswordResetUiState(
                isVerifying = false,
                error = "This reset link is missing its code."
            )
            return
        }

        _uiState.value = PasswordResetUiState(isVerifying = true)
        authManager.verifyPasswordResetCode(
            code = code,
            onSuccess = {
                verifiedCode = code
                _uiState.value = PasswordResetUiState(
                    isVerifying = false,
                    isValidCode = true
                )
            },
            onError = { failure ->
                _uiState.value = PasswordResetUiState(
                    isVerifying = false,
                    error = AuthErrorMapper.message(failure, AuthOperation.CONFIRM_RESET)
                )
            }
        )
    }

    fun submitNewPassword(password: String, confirmation: String) {
        val code = verifiedCode ?: return
        val validationError = AuthValidators.validatePassword(password)
            ?: AuthValidators.validatePasswordConfirmation(password, confirmation)
        if (validationError != null) {
            _uiState.value = _uiState.value.copy(fieldError = validationError)
            return
        }

        _uiState.value = _uiState.value.copy(
            isSubmitting = true,
            fieldError = null,
            error = null
        )
        authManager.confirmPasswordReset(
            code = code,
            newPassword = password,
            onSuccess = {
                _uiState.value = PasswordResetUiState(
                    isVerifying = false,
                    isValidCode = true,
                    isComplete = true
                )
            },
            onError = { failure ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    error = AuthErrorMapper.message(failure, AuthOperation.CONFIRM_RESET)
                )
            }
        )
    }
}
