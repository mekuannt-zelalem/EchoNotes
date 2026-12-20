package com.example.ui.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthValidatorsTest {

    @Test
    fun `valid emails pass`() {
        assertNull(AuthValidators.validateEmail("user@example.com"))
        assertNull(AuthValidators.validateEmail("first.last+tag@gmail.com"))
        assertNull(AuthValidators.validateEmail("  user@example.com  "))
    }

    @Test
    fun `invalid emails fail`() {
        listOf("", "plainaddress", "user@", "@example.com", "user@example", "user example.com")
            .forEach { email ->
                assertEquals(
                    "Enter a valid email address.",
                    AuthValidators.validateEmail(email)
                )
            }
    }

    @Test
    fun `password needs six characters`() {
        assertEquals(
            "Password must be at least 6 characters.",
            AuthValidators.validatePassword("12345")
        )
        assertNull(AuthValidators.validatePassword("123456"))
    }

    @Test
    fun `confirmation must match`() {
        assertEquals(
            "Passwords do not match.",
            AuthValidators.validatePasswordConfirmation("abcdef", "abcdeg")
        )
        assertNull(AuthValidators.validatePasswordConfirmation("abcdef", "abcdef"))
    }
}
