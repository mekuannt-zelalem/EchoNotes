package com.example.ui.auth

import com.example.data.remote.firebase.AuthFailure

enum class AuthOperation {
    SIGN_IN,
    SIGN_UP,
    GOOGLE_SIGN_IN,
    LINK_GOOGLE,
    LINK_PASSWORD,
    CHANGE_PASSWORD,
    PASSWORD_RESET,
    CONFIRM_RESET
}

/**
 * Turns Firebase error codes into actionable messages while keeping the raw code
 * visible. It never says whether an email exists, so account enumeration is avoided.
 */
object AuthErrorMapper {

    fun message(failure: AuthFailure, operation: AuthOperation): String {
        val code = failure.code.orEmpty()
        val detail = if (code.isNotBlank()) " ($code)" else ""

        return when (code) {
            "ERROR_INVALID_CREDENTIAL",
            "ERROR_WRONG_PASSWORD",
            "ERROR_USER_NOT_FOUND" ->
                "Email or password is incorrect$detail. " +
                    "If you created this account with Google, use “Continue with Google”. " +
                    "If it was created in a different EchoNotes/Firebase project, it won't exist here."

            "ERROR_INVALID_EMAIL" -> "Enter a valid email address$detail."

            "ERROR_USER_DISABLED" -> "This account has been disabled$detail."

            "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Wait a moment and try again$detail."

            "ERROR_NETWORK_REQUEST_FAILED" ->
                "Network error. Check your internet connection and try again$detail."

            "ERROR_OPERATION_NOT_ALLOWED" ->
                "Email/password sign-in is disabled in this Firebase project$detail."

            "ERROR_EMAIL_ALREADY_IN_USE" ->
                "An account with this email already exists. Log in instead$detail."

            "ERROR_WEAK_PASSWORD" ->
                "Password is too weak. Use at least 6 characters$detail."

            "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
                "This email is already registered with a different sign-in method$detail. " +
                    "Use the method you registered with (for example “Continue with Google”)."

            "ERROR_CREDENTIAL_ALREADY_IN_USE" ->
                "This Google account is already linked to another EchoNotes account$detail."

            "ERROR_PROVIDER_ALREADY_LINKED" ->
                "Google is already linked to this account$detail."

            "ERROR_REQUIRES_RECENT_LOGIN" ->
                "Please sign out and sign in again, then retry$detail."

            "ERROR_EXPIRED_ACTION_CODE", "ERROR_INVALID_ACTION_CODE" ->
                "This reset link is invalid or has expired$detail. Request a new password reset email."

            "NO_CURRENT_USER" -> "Sign in before linking Google$detail."

            else -> {
                val raw = failure.message?.takeIf { it.isNotBlank() }
                if (raw != null) {
                    "Authentication failed$detail: $raw"
                } else {
                    "Authentication failed$detail."
                }
            }
        }
    }
}
