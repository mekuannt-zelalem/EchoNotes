package com.example.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.*

@Composable
fun AuthDialog(
    viewModel: AuthViewModel,
    onDismiss: () -> Unit
) {
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var rememberMe by remember { mutableStateOf(true) }
    var termsAccepted by remember { mutableStateOf(true) }
    var isSignUp by remember { mutableStateOf(false) }

    val currentUser by viewModel.currentUser.collectAsState()
    val isLoggedIn = currentUser != null
    val isLoading by viewModel.isLoading.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val context = LocalContext.current

    // Password strength calculation
    val strengthScore = remember(password) {
        var score = 0
        if (password.length >= 6) score++
        if (password.length >= 10) score++
        if (password.any { it.isUpperCase() } && password.any { it.isDigit() }) score++
        if (password.any { !it.isLetterOrDigit() }) score++
        score.coerceIn(0, 4)
    }
    val strengthLabels = listOf("8+ chars", "Fair", "Good", "Strong", "Very strong")
    val strengthLabelText = strengthLabels[strengthScore]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = StitchBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Brand Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(StitchSurface)
                                .border(1.dp, StitchCardOutline, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = StitchTextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF381810)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = WavelogsAccentOrange,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "EchoNotes",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = StitchTextPrimary
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StitchSurface,
                        border = BorderStroke(1.dp, StitchCardOutline),
                        shadowElevation = 1.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(WavelogsAccentOrange)
                            )
                            Text(
                                text = "Cloud & Offline",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = StitchTextSecondary
                            )
                        }
                    }
                }

                if (isLoggedIn) {
                    // Account Management View when Signed In
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 440.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = StitchSurface),
                            border = BorderStroke(1.dp, StitchCardOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF381810)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountCircle,
                                        contentDescription = null,
                                        tint = WavelogsAccentOrange,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "Signed in as",
                                        fontSize = 12.sp,
                                        color = StitchTextSecondary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = currentUser?.email ?: currentUser?.displayName ?: "Guest Account",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StitchTextPrimary
                                    )
                                }

                                HorizontalDivider(color = StitchCardOutline)

                                Button(
                                    onClick = {
                                        viewModel.signOut()
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                    shape = RoundedCornerShape(24.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StitchRed,
                                        contentColor = Color.White
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Logout,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Sign Out / Change Account",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                } else if (isSignUp) {
                    // Create Account Form View (Dark)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 440.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Column(modifier = Modifier.padding(bottom = 16.dp)) {
                            Text(
                                text = "Create account",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = StitchTextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Start recording, transcribing, and studying with AI across all your devices.",
                                fontSize = 14.sp,
                                color = StitchTextSecondary,
                                lineHeight = 20.sp
                            )
                        }

                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = StitchSurface),
                            border = BorderStroke(1.dp, StitchCardOutline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // Full Name
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(text = "Full name", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StitchTextPrimary)
                                    OutlinedTextField(
                                        value = fullName,
                                        onValueChange = { fullName = it },
                                        placeholder = { Text("Alex Rivera", color = StitchTextSecondary.copy(alpha = 0.7f)) },
                                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = StitchTextSecondary, modifier = Modifier.size(20.dp)) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = StitchSurfaceVariant,
                                            unfocusedContainerColor = StitchSurfaceVariant,
                                            focusedBorderColor = WavelogsAccentOrange,
                                            unfocusedBorderColor = StitchCardOutline,
                                            focusedTextColor = StitchTextPrimary,
                                            unfocusedTextColor = StitchTextPrimary
                                        )
                                    )
                                }

                                // Email
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(text = "Email address", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StitchTextPrimary)
                                    OutlinedTextField(
                                        value = email,
                                        onValueChange = { email = it },
                                        placeholder = { Text("alex@echonotes.ai", color = StitchTextSecondary.copy(alpha = 0.7f)) },
                                        leadingIcon = { Icon(Icons.Default.Mail, contentDescription = null, tint = StitchTextSecondary, modifier = Modifier.size(20.dp)) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = StitchSurfaceVariant,
                                            unfocusedContainerColor = StitchSurfaceVariant,
                                            focusedBorderColor = WavelogsAccentOrange,
                                            unfocusedBorderColor = StitchCardOutline,
                                            focusedTextColor = StitchTextPrimary,
                                            unfocusedTextColor = StitchTextPrimary
                                        )
                                    )
                                }

                                // Password + Strength Meter
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(text = "Password", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StitchTextPrimary)
                                    OutlinedTextField(
                                        value = password,
                                        onValueChange = { password = it },
                                        placeholder = { Text("Minimum 8 characters", color = StitchTextSecondary.copy(alpha = 0.7f)) },
                                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = StitchTextSecondary, modifier = Modifier.size(20.dp)) },
                                        trailingIcon = {
                                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                                Icon(
                                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = "Toggle password visibility",
                                                    tint = StitchTextSecondary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        },
                                        singleLine = true,
                                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = StitchSurfaceVariant,
                                            unfocusedContainerColor = StitchSurfaceVariant,
                                            focusedBorderColor = WavelogsAccentOrange,
                                            unfocusedBorderColor = StitchCardOutline,
                                            focusedTextColor = StitchTextPrimary,
                                            unfocusedTextColor = StitchTextPrimary
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        for (i in 0 until 4) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(4.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(if (i < strengthScore) WavelogsAccentOrange else StitchSurfaceVariant)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(text = strengthLabelText, fontSize = 11.sp, color = StitchTextSecondary)
                                    }
                                }

                                // Confirm Password
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(text = "Confirm password", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StitchTextPrimary)
                                    OutlinedTextField(
                                        value = confirmPassword,
                                        onValueChange = { confirmPassword = it },
                                        placeholder = { Text("Re-enter your password", color = StitchTextSecondary.copy(alpha = 0.7f)) },
                                        leadingIcon = { Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = StitchTextSecondary, modifier = Modifier.size(20.dp)) },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = StitchSurfaceVariant,
                                            unfocusedContainerColor = StitchSurfaceVariant,
                                            focusedBorderColor = WavelogsAccentOrange,
                                            unfocusedBorderColor = StitchCardOutline,
                                            focusedTextColor = StitchTextPrimary,
                                            unfocusedTextColor = StitchTextPrimary
                                        )
                                    )
                                }

                                // Terms Consent
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.clickable { termsAccepted = !termsAccepted }
                                ) {
                                    Checkbox(
                                        checked = termsAccepted,
                                        onCheckedChange = { termsAccepted = it },
                                        colors = CheckboxDefaults.colors(checkedColor = WavelogsAccentOrange)
                                    )
                                    Text(
                                        text = "I agree to the Terms of Service and Privacy Policy.",
                                        fontSize = 12.sp,
                                        color = StitchTextSecondary,
                                        lineHeight = 16.sp
                                    )
                                }

                                if (errorMessage != null) {
                                    Text(text = errorMessage.orEmpty(), color = StitchRed, fontSize = 12.sp)
                                }

                                if (isLoading) {
                                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = WavelogsAccentOrange)
                                    }
                                }

                                Button(
                                    onClick = {
                                        if (password == confirmPassword) {
                                            viewModel.signUp(email, password) { onDismiss() }
                                        }
                                    },
                                    enabled = email.isNotBlank() && password.isNotBlank() && password == confirmPassword && termsAccepted && !isLoading,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = RoundedCornerShape(26.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = WavelogsAccentOrange,
                                        contentColor = Color.White
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                                ) {
                                    Text(text = "Create Account", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(imageVector = Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        // Divider
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f).height(1.dp).background(StitchCardOutline))
                            Text(text = "or sign up with", fontSize = 12.sp, color = StitchTextSecondary)
                            Box(modifier = Modifier.weight(1f).height(1.dp).background(StitchCardOutline))
                        }

                        // Social Sign Up
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable { viewModel.signInWithGoogle(context) { onDismiss() } },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = StitchSurface),
                                border = BorderStroke(1.dp, StitchCardOutline)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GoogleBadgeLogo()
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = "Google", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = StitchTextPrimary)
                                }
                            }
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable { },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = StitchSurface),
                                border = BorderStroke(1.dp, StitchCardOutline)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppleBadgeLogo()
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = "Apple", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = StitchTextPrimary)
                                }
                            }
                        }
                    }
                } else {
                    // Main Login Form View (Dark)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 440.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Column(modifier = Modifier.padding(bottom = 20.dp)) {
                            Text(
                                text = "Welcome back",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = StitchTextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Sign in to sync your voice notes, AI summaries, and offline models.",
                                fontSize = 14.sp,
                                color = StitchTextSecondary,
                                lineHeight = 20.sp
                            )
                        }

                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = StitchSurface),
                            border = BorderStroke(1.dp, StitchCardOutline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(text = "Email address", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StitchTextPrimary)
                                    OutlinedTextField(
                                        value = email,
                                        onValueChange = { email = it },
                                        placeholder = { Text("alex@echonotes.ai", color = StitchTextSecondary.copy(alpha = 0.7f)) },
                                        leadingIcon = { Icon(Icons.Default.Mail, contentDescription = null, tint = StitchTextSecondary, modifier = Modifier.size(20.dp)) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = StitchSurfaceVariant,
                                            unfocusedContainerColor = StitchSurfaceVariant,
                                            focusedBorderColor = WavelogsAccentOrange,
                                            unfocusedBorderColor = StitchCardOutline,
                                            focusedTextColor = StitchTextPrimary,
                                            unfocusedTextColor = StitchTextPrimary
                                        )
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(text = "Password", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StitchTextPrimary)
                                    OutlinedTextField(
                                        value = password,
                                        onValueChange = { password = it },
                                        placeholder = { Text("Enter your password", color = StitchTextSecondary.copy(alpha = 0.7f)) },
                                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = StitchTextSecondary, modifier = Modifier.size(20.dp)) },
                                        trailingIcon = {
                                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                                Icon(
                                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = "Toggle password visibility",
                                                    tint = StitchTextSecondary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        },
                                        singleLine = true,
                                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = StitchSurfaceVariant,
                                            unfocusedContainerColor = StitchSurfaceVariant,
                                            focusedBorderColor = WavelogsAccentOrange,
                                            unfocusedBorderColor = StitchCardOutline,
                                            focusedTextColor = StitchTextPrimary,
                                            unfocusedTextColor = StitchTextPrimary
                                        )
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.clickable { rememberMe = !rememberMe }
                                    ) {
                                        Checkbox(
                                            checked = rememberMe,
                                            onCheckedChange = { rememberMe = it },
                                            colors = CheckboxDefaults.colors(checkedColor = WavelogsAccentOrange)
                                        )
                                        Text(
                                            text = "Remember me",
                                            fontSize = 12.sp,
                                            color = StitchTextSecondary
                                        )
                                    }

                                    TextButton(onClick = {
                                        if (email.isNotBlank()) {
                                            viewModel.sendPasswordReset(email)
                                        } else {
                                            viewModel.sendPasswordReset("")
                                        }
                                    }) {
                                        Text(
                                            text = "Forgot password?",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = WavelogsAccentOrange
                                        )
                                    }
                                }

                                if (errorMessage != null) {
                                    Text(text = errorMessage.orEmpty(), color = StitchRed, fontSize = 12.sp)
                                }

                                val isLoginLoading by viewModel.isLoading.collectAsState()
                                if (isLoginLoading) {
                                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = WavelogsAccentOrange)
                                    }
                                }

                                Button(
                                    onClick = { viewModel.signIn(email, password) { onDismiss() } },
                                    enabled = email.isNotBlank() && password.isNotBlank() && !isLoginLoading,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = RoundedCornerShape(26.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = WavelogsAccentOrange,
                                        contentColor = Color.White
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                                ) {
                                    Text(text = "Sign In", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(imageVector = Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f).height(1.dp).background(StitchCardOutline))
                            Text(text = "or continue with", fontSize = 12.sp, color = StitchTextSecondary)
                            Box(modifier = Modifier.weight(1f).height(1.dp).background(StitchCardOutline))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable { viewModel.signInWithGoogle(context) { onDismiss() } },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = StitchSurface),
                                border = BorderStroke(1.dp, StitchCardOutline)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GoogleBadgeLogo()
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = "Google", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = StitchTextPrimary)
                                }
                            }
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable { },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = StitchSurface),
                                border = BorderStroke(1.dp, StitchCardOutline)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppleBadgeLogo()
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = "Apple", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = StitchTextPrimary)
                                }
                            }
                        }
                    }
                }

                // Footer Switch
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!isLoggedIn) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isSignUp) "Already have an account?" else "Don't have an account?",
                                fontSize = 14.sp,
                                color = StitchTextSecondary
                            )
                            TextButton(
                                onClick = { isSignUp = !isSignUp },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(
                                    text = if (isSignUp) "Sign in" else "Create account",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WavelogsAccentOrange
                                )
                            }
                        }
                    }

                    TextButton(onClick = onDismiss) {
                        Text(
                            text = "Continue offline without an account",
                            fontSize = 13.sp,
                            color = StitchTextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GoogleBadgeLogo() {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "G",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF4285F4)
        )
    }
}

@Composable
fun AppleBadgeLogo() {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black
        )
    }
}
