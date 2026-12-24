package com.example.ui.auth

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleSignInErrorMapperTest {

    @Test
    fun `cancellation suggests checking the SHA-1 registration`() {
        val message = GoogleSignInErrorMapper.message(
            GetCredentialCancellationException("cancelled"),
            projectId = "echonotes-a17ab"
        )

        assertTrue(message.contains("cancelled", ignoreCase = true))
        assertTrue(message.contains("SHA-1"))
        assertTrue(message.contains("echonotes-a17ab"))
    }

    @Test
    fun `no credentials explains accounts prompts SHA-1 and web client registration`() {
        val message = GoogleSignInErrorMapper.message(
            NoCredentialException("No credentials available"),
            projectId = "echonotes-a17ab"
        )

        assertTrue(message.contains("no usable credentials"))
        assertTrue(message.contains("sign-in prompts"))
        assertTrue(message.contains("SHA-1"))
        assertTrue(message.contains("Web client ID"))
        assertTrue(message.contains("echonotes-a17ab"))
        assertTrue(message.contains("reported here as 'no credentials'"))
    }

    @Test
    fun `configuration errors mention updating Google Play Services`() {
        val providerMessage = GoogleSignInErrorMapper.message(
            GetCredentialProviderConfigurationException("provider")
        )
        val unsupportedMessage = GoogleSignInErrorMapper.message(
            GetCredentialUnsupportedException("unsupported")
        )

        assertTrue(providerMessage.contains("Google Play Services"))
        assertTrue(unsupportedMessage.contains("Google Play Services"))
    }

    @Test
    fun `developer error 28444 points at OAuth registration`() {
        val class28444 = GoogleSignInErrorMapper.message(
            IllegalStateException(
                "28444: This android application is not registered to use OAuth2.0"
            ),
            projectId = "echonotes-a17ab"
        )
        val noCredentialWith28444 = GoogleSignInErrorMapper.message(
            NoCredentialException(
                "No credentials available (DEVELOPER_ERROR 28444)"
            ),
            projectId = "echonotes-a17ab"
        )

        assertTrue(class28444.contains("isn't set up correctly"))
        assertTrue(class28444.contains("SHA-1"))
        assertTrue(class28444.contains("echonotes-a17ab"))
        assertTrue(noCredentialWith28444.contains("isn't set up correctly"))
    }

    @Test
    fun `interrupted sign-in asks the user to try again`() {
        val message = GoogleSignInErrorMapper.message(
            GetCredentialInterruptedException("interrupted")
        )

        assertTrue(message.contains("interrupted"))
        assertTrue(message.contains("try again"))
    }

    @Test
    fun `unknown errors keep raw detail and have a fallback`() {
        val detailed = GoogleSignInErrorMapper.message(IllegalStateException("custom detail"))
        val blank = GoogleSignInErrorMapper.message(IllegalStateException())

        assertTrue(detailed.contains("custom detail"))
        assertTrue(blank.contains("Google sign-in failed"))
        assertTrue(blank.contains("IllegalStateException"))
    }
}
