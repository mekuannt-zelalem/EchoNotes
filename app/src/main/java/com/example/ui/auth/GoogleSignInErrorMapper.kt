package com.example.ui.auth

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import java.util.Locale

/**
 * Turns Credential Manager and Google Sign-In failures into actionable messages.
 *
 * Credential Manager reports several configuration errors (for example a missing
 * SHA-1 registration or Play Services error 28444) as "No credentials available"
 * or as a cancellation, so the messages point at the usual fixes instead of only
 * echoing the raw SDK text.
 */
object GoogleSignInErrorMapper {

    fun message(error: Throwable, projectId: String? = null): String {
        val project = projectId?.takeIf { it.isNotBlank() } ?: "your Firebase project"
        val raw = error.localizedMessage.orEmpty().trim()
        val lower = raw.lowercase(Locale.US)

        return when {
            error is GetCredentialCancellationException ->
                "Google sign-in was cancelled. If you didn't cancel it, register this build's " +
                    "SHA-1 fingerprint and Web client ID in Firebase project $project, then try again."

            lower.contains("28444") ||
                lower.contains("developer console is not set up") ||
                lower.contains("not registered to use oauth") ->
                "Google Sign-In isn't set up correctly for this build. Register the app's SHA-1 " +
                    "fingerprint and Web client ID in Firebase project $project."

            error is NoCredentialException || lower.contains("no credentials available") ->
                "Google Sign-In found no usable credentials. Make sure this device has a Google " +
                    "account with Google sign-in prompts enabled, and register this build's SHA-1 " +
                    "fingerprint and Web client ID in Firebase project $project. (A missing SHA-1 " +
                    "registration is reported here as 'no credentials'.)"

            error is GetCredentialProviderConfigurationException ||
                error is GetCredentialUnsupportedException ||
                lower.contains("google play services") ||
                lower.contains("provider configuration") ->
                "Google Play Services is missing or out of date. Update Google Play Services and try again."

            error is GetCredentialInterruptedException ->
                "Google sign-in was interrupted. Please try again."

            else -> raw.ifBlank {
                "Google sign-in failed (${error.javaClass.simpleName})."
            }
        }
    }
}
