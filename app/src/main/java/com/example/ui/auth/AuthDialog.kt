package com.example.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.preferences.AppAnimationMode
import com.example.ui.theme.LocalPerformanceAppearance

@Composable
fun AuthDialog(
    viewModel: AuthViewModel,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) } // 0: Login, 1: Sign Up
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showRecovery by remember { mutableStateOf(false) }
    var recoveryEmail by remember { mutableStateOf("") }
    var showPasswordLink by remember { mutableStateOf(false) }
    var linkCurrentPassword by remember { mutableStateOf("") }
    var linkPassword by remember { mutableStateOf("") }
    var linkPasswordConfirmation by remember { mutableStateOf("") }

    val currentUser by viewModel.currentUser.collectAsState()
    val isLoggedIn = currentUser != null
    val isLoading by viewModel.isLoading.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val recoveryState by viewModel.recoveryState.collectAsState()
    val linkState by viewModel.linkState.collectAsState()
    val passwordLinkState by viewModel.passwordLinkState.collectAsState()
    val context = LocalContext.current
    val animationMode = LocalPerformanceAppearance.current.effectiveAnimationMode

    if (showRecovery) {
        AlertDialog(
            onDismissRequest = {
                showRecovery = false
                viewModel.resetRecoveryState()
            },
            title = { Text("Reset Password") },
            text = {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    if (recoveryState.sent) {
                        Text(
                            text = "If an account exists for ${recoveryState.email}, a password reset link has been sent. Check your inbox and spam folder.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Open the link on this device to set a new password.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text(
                            text = "Enter the email address you registered with. We'll send a reset link if the account exists.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = recoveryEmail,
                            onValueChange = { recoveryEmail = it },
                            label = { Text("Email Address") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    if (recoveryState.error != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = recoveryState.error ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    if (recoveryState.isSending) {
                        Spacer(modifier = Modifier.height(12.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                }
            },
            confirmButton = {
                if (recoveryState.sent) {
                    Button(onClick = {
                        showRecovery = false
                        viewModel.resetRecoveryState()
                    }) {
                        Text("Back to Log In")
                    }
                } else {
                    Button(
                        enabled = !recoveryState.isSending,
                        onClick = { viewModel.sendPasswordReset(recoveryEmail) }
                    ) {
                        Text("Send Reset Link")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRecovery = false
                    viewModel.resetRecoveryState()
                }) {
                    Text("Back")
                }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = if (isLoggedIn) "Account Information" else "Cloud Sync Account",
                    style = MaterialTheme.typography.titleLarge
                )
                if (!isLoggedIn) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = {
                                selectedTab = 0
                                viewModel.clearError()
                            },
                            text = { Text("Log In") }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = {
                                selectedTab = 1
                                viewModel.clearError()
                            },
                            text = { Text("Sign Up") }
                        )
                    }
                }
            }
        },
        text = {
            if (isLoggedIn) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "Signed in as:",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = currentUser?.email
                            ?: if (currentUser?.isAnonymous == true) "Guest Account" else "",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary
                    )

                    val providers = currentUser?.providerData
                        ?.map { it.providerId }
                        ?.distinct()
                        .orEmpty()
                    if (providers.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Sign-in methods: " + providers.joinToString { provider ->
                                when (provider) {
                                    "password" -> "Email/Password"
                                    "google.com" -> "Google"
                                    else -> provider
                                }
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    if ("google.com" !in providers) {
                        TextButton(onClick = { viewModel.linkGoogleAccount(context) }) {
                            Text("Link Google account")
                        }
                        linkState.error?.let {
                            Text(
                                text = it,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (linkState.linked) {
                            Text(
                                text = "Google account linked.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    // Password management: add a password to a Google-only account,
                    // or change the password of an Email/Password account.
                    if (currentUser?.email != null) {
                        val hasPassword = "password" in providers
                        if (!showPasswordLink) {
                            TextButton(onClick = {
                                showPasswordLink = true
                                linkCurrentPassword = ""
                                linkPassword = ""
                                linkPasswordConfirmation = ""
                                viewModel.resetPasswordLinkState()
                            }) {
                                Text(
                                    if (hasPassword) "Change password"
                                    else "Set a password for email login"
                                )
                            }
                        } else {
                            if (hasPassword) {
                                OutlinedTextField(
                                    value = linkCurrentPassword,
                                    onValueChange = { linkCurrentPassword = it },
                                    label = { Text("Current Password") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            OutlinedTextField(
                                value = linkPassword,
                                onValueChange = { linkPassword = it },
                                label = { Text("New Password") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = linkPasswordConfirmation,
                                onValueChange = { linkPasswordConfirmation = it },
                                label = { Text("Confirm Password") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            passwordLinkState.error?.let {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = it,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Row {
                                TextButton(onClick = {
                                    showPasswordLink = false
                                    viewModel.resetPasswordLinkState()
                                }) {
                                    Text("Cancel")
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Button(
                                    enabled = !passwordLinkState.isLoading,
                                    onClick = {
                                        if (hasPassword) {
                                            viewModel.changePassword(
                                                linkCurrentPassword,
                                                linkPassword,
                                                linkPasswordConfirmation
                                            )
                                        } else {
                                            viewModel.linkPassword(
                                                linkPassword,
                                                linkPasswordConfirmation
                                            )
                                        }
                                    }
                                ) {
                                    Text(if (hasPassword) "Change Password" else "Save Password")
                                }
                            }
                        }
                        passwordLinkState.successMessage?.let {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Your recordings, transcripts and notes are synchronized to your private Firebase cloud space. Local copies stay on this device.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (viewModel.projectId.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Firebase project: ${viewModel.projectId}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (!viewModel.isFirebaseConfigured) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Firebase is not configured in this build. Add google-services.json to enable cloud sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    if (!viewModel.isFirebaseConfigured) {
                        Text(
                            text = "Cloud sync is not configured in this build (google-services.json missing). You can keep recording locally.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email Address") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    if (selectedTab == 0) {
                        TextButton(
                            onClick = {
                                recoveryEmail = email
                                viewModel.resetRecoveryState()
                                showRecovery = true
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Forgot Password?")
                        }
                    }

                    AnimatedVisibility(
                        visible = errorMessage != null,
                        enter = when (animationMode) {
                            AppAnimationMode.OFF -> EnterTransition.None
                            AppAnimationMode.NORMAL ->
                                fadeIn() + expandVertically()
                            AppAnimationMode.SMOOTH ->
                                fadeIn(tween(300)) + expandVertically(tween(300))
                        },
                        exit = when (animationMode) {
                            AppAnimationMode.OFF -> ExitTransition.None
                            AppAnimationMode.NORMAL ->
                                fadeOut() + shrinkVertically()
                            AppAnimationMode.SMOOTH ->
                                fadeOut(tween(260)) + shrinkVertically(tween(260))
                        }
                    ) {
                        errorMessage?.let { err ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.testTag("auth_error_message")
                            )
                        }
                    }

                    if (isLoading) {
                        Spacer(modifier = Modifier.height(16.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = { viewModel.signInWithGoogle(context) { onDismiss() } },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("google_signin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Continue with Google")
                    }

                    if (viewModel.projectId.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Firebase project: ${viewModel.projectId}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (isLoggedIn) {
                Button(
                    onClick = {
                        viewModel.signOut()
                        onDismiss()
                    }
                ) {
                    Text("Sign Out")
                }
            } else {
                Button(
                    enabled = !isLoading,
                    onClick = {
                        if (selectedTab == 0) {
                            viewModel.signIn(email, password) { onDismiss() }
                        } else {
                            viewModel.signUp(email, password) { onDismiss() }
                        }
                    }
                ) {
                    Text(if (selectedTab == 0) "Log In" else "Sign Up")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
