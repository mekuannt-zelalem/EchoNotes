package com.example.ui.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthLinkParserTest {

    @Test
    fun `parses a firebase password reset link`() {
        val url = "https://echonotes-a17ab.firebaseapp.com/__/auth/action" +
            "?mode=resetPassword&oobCode=ABC123&continueUrl=https%3A%2F%2Fexample.com&lang=en"
        assertEquals("ABC123", AuthLinkParser.parseResetCode(url))
    }

    @Test
    fun `decodes an url encoded action code`() {
        val url = "https://echonotes-a17ab.firebaseapp.com/__/auth/action?mode=resetPassword&oobCode=A%2FB%2BC"
        assertEquals("A/B+C", AuthLinkParser.parseResetCode(url))
    }

    @Test
    fun `ignores other action modes`() {
        assertNull(
            AuthLinkParser.parseResetCode(
                "https://echonotes-a17ab.firebaseapp.com/__/auth/action?mode=signIn&oobCode=ABC"
            )
        )
    }

    @Test
    fun `missing code or url returns null`() {
        assertNull(AuthLinkParser.parseResetCode(null))
        assertNull(AuthLinkParser.parseResetCode(""))
        assertNull(AuthLinkParser.parseResetCode("https://example.com/no-query"))
        assertNull(
            AuthLinkParser.parseResetCode(
                "https://echonotes-a17ab.firebaseapp.com/__/auth/action?mode=resetPassword"
            )
        )
        assertNull(
            AuthLinkParser.parseResetCode(
                "https://echonotes-a17ab.firebaseapp.com/__/auth/action?mode=resetPassword&oobCode="
            )
        )
    }
}
