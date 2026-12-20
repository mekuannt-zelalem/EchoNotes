package com.example.ui.auth

import com.example.data.remote.firebase.AuthFailure
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthErrorMapperTest {

    @Test
    fun `invalid credential keeps the code and suggests Google without revealing registration`() {
        val message = AuthErrorMapper.message(
            AuthFailure("ERROR_INVALID_CREDENTIAL", "The supplied auth credential is incorrect"),
            AuthOperation.SIGN_IN
        )

        assertTrue(message.contains("Email or password is incorrect"))
        assertTrue(message.contains("ERROR_INVALID_CREDENTIAL"))
        assertTrue(message.contains("Continue with Google"))
        assertTrue(message.contains("different EchoNotes/Firebase project"))
    }

    @Test
    fun `wrong password and user not found use the same generic message`() {
        val wrong = AuthErrorMapper.message(
            AuthFailure("ERROR_WRONG_PASSWORD", null),
            AuthOperation.SIGN_IN
        )
        val missing = AuthErrorMapper.message(
            AuthFailure("ERROR_USER_NOT_FOUND", null),
            AuthOperation.SIGN_IN
        )

        assertTrue(wrong.contains("Email or password is incorrect"))
        assertTrue(missing.contains("Email or password is incorrect"))
    }

    @Test
    fun `provider conflict explains how to continue`() {
        val message = AuthErrorMapper.message(
            AuthFailure("ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL", null),
            AuthOperation.GOOGLE_SIGN_IN
        )
        assertTrue(message.contains("different sign-in method"))
        assertTrue(message.contains("Continue with Google"))
    }

    @Test
    fun `expired action code tells the user to request a new link`() {
        val message = AuthErrorMapper.message(
            AuthFailure("ERROR_EXPIRED_ACTION_CODE", null),
            AuthOperation.CONFIRM_RESET
        )
        assertTrue(message.contains("invalid or has expired"))
        assertTrue(message.contains("Request a new password reset"))
    }

    @Test
    fun `unknown errors keep code and raw message`() {
        val message = AuthErrorMapper.message(
            AuthFailure("ERROR_SOMETHING_NEW", "raw detail"),
            AuthOperation.SIGN_IN
        )
        assertTrue(message.contains("ERROR_SOMETHING_NEW"))
        assertTrue(message.contains("raw detail"))
    }
}
