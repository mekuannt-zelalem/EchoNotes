package com.example.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.StitchBackground
import com.example.ui.theme.StitchCardOutline
import com.example.ui.theme.StitchCyan
import com.example.ui.theme.StitchGreen
import com.example.ui.theme.StitchPurple
import com.example.ui.theme.StitchRed
import com.example.ui.theme.StitchSurface
import com.example.ui.theme.StitchTextMuted
import com.example.ui.theme.StitchTextPrimary
import com.example.ui.theme.StitchTextSecondary

/**
 * In-app password reset screen opened from a Firebase reset email
 * (mode=resetPassword&oobCode=...). The action code is verified before the form
 * is shown and is never persisted.
 */
@Composable
fun PasswordResetScreen(
    code: String,
    viewModel: PasswordResetViewModel,
    onBackToLogin: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }

    LaunchedEffect(code) {
        viewModel.verifyCode(code)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StitchBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = StitchSurface),
            border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .background(StitchPurple.copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (uiState.isComplete) Icons.Default.CheckCircle else Icons.Default.Lock,
                        contentDescription = null,
                        tint = if (uiState.isComplete) StitchGreen else StitchCyan,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = when {
                        uiState.isComplete -> "Password Updated"
                        uiState.isValidCode -> "Choose a New Password"
                        else -> "Reset Password"
                    },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = StitchTextPrimary
                )

                Spacer(modifier = Modifier.height(12.dp))

                when {
                    uiState.isVerifying -> {
                        CircularProgressIndicator(color = StitchCyan)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Verifying your reset link…",
                            fontSize = 13.sp,
                            color = StitchTextSecondary
                        )
                    }

                    uiState.isComplete -> {
                        Text(
                            text = "Your password was changed. Log in with the new password.",
                            fontSize = 13.sp,
                            color = StitchTextSecondary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onBackToLogin,
                            colors = ButtonDefaults.buttonColors(containerColor = StitchPurple)
                        ) {
                            Text("Back to Log In", color = Color.White)
                        }
                    }

                    uiState.isValidCode -> {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("New Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = confirmation,
                            onValueChange = { confirmation = it },
                            label = { Text("Confirm New Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        val fieldError = uiState.fieldError
                        if (fieldError != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = fieldError, color = StitchRed, fontSize = 12.sp)
                        }
                        val error = uiState.error
                        if (error != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = error, color = StitchRed, fontSize = 12.sp)
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            enabled = !uiState.isSubmitting,
                            onClick = { viewModel.submitNewPassword(password, confirmation) },
                            colors = ButtonDefaults.buttonColors(containerColor = StitchPurple),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (uiState.isSubmitting) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text("Update Password", color = Color.White)
                        }
                    }

                    else -> {
                        val error = uiState.error
                            ?: "This reset link is invalid or has expired."
                        Text(text = error, color = StitchRed, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Open the EchoNotes login screen and use Forgot Password to request a new link.",
                            fontSize = 12.sp,
                            color = StitchTextMuted
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onBackToLogin,
                            colors = ButtonDefaults.buttonColors(containerColor = StitchPurple)
                        ) {
                            Text("Back to Log In", color = Color.White)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onBackToLogin) {
                    Text("Back to Log In", color = StitchTextSecondary, fontSize = 12.sp)
                }
            }
        }
    }
}
