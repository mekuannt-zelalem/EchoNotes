package com.example.ui.auth

object AuthValidators {

    private val emailPattern = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun validateEmail(email: String): String? =
        if (emailPattern.matches(email.trim())) null else "Enter a valid email address."

    fun validatePassword(password: String): String? = when {
        password.length < 6 -> "Password must be at least 6 characters."
        else -> null
    }

    fun validatePasswordConfirmation(password: String, confirmation: String): String? =
        if (password != confirmation) "Passwords do not match." else null
}
