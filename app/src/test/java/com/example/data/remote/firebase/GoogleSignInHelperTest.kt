package com.example.data.remote.firebase

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.os.CancellationSignal
import android.util.Base64
import android.view.ContextThemeWrapper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CreateCredentialRequest
import androidx.credentials.CreateCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.PrepareGetCredentialResponse
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.test.core.app.ApplicationProvider
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoogleSignInHelperTest {

    private val appContext: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `hashNonce is the lowercase hex SHA-256 of the raw nonce`() {
        assertEquals(
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
            GoogleSignInHelper.hashNonce("hello")
        )
        val hashed = GoogleSignInHelper.hashNonce("some-random-uuid")
        assertEquals(64, hashed.length)
        assertTrue(hashed.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun `buildGoogleIdRequest configures server client id nonce and filters`() {
        val activity = createActivity()
        val helper = GoogleSignInHelper(activity)
        val hashedNonce = GoogleSignInHelper.hashNonce("raw-nonce")

        val request = helper.buildGoogleIdRequest(
            webClientId = "web-client-id.apps.googleusercontent.com",
            hashedNonce = hashedNonce
        )

        val option = request.credentialOptions.single() as GetGoogleIdOption
        assertEquals("web-client-id.apps.googleusercontent.com", option.serverClientId)
        assertEquals(hashedNonce, option.nonce)
        assertFalse(option.filterByAuthorizedAccounts)
        assertFalse(option.autoSelectEnabled)
    }

    @Test
    fun `requestIdToken uses generated web client id and underlying activity context`() {
        val activity = createActivity()
        // Compose can hand over a themed/wrapped context; Credential Manager needs the Activity.
        val wrappedContext = ContextThemeWrapper(activity, android.R.style.Theme_Material_Light)
        val credential = googleCredential(
            email = "user@example.com",
            idToken = "header.payload.signature"
        )
        val manager = FakeCredentialManager { GetCredentialResponse(credential) }
        var factoryContext: Context? = null
        val helper = GoogleSignInHelper(
            context = wrappedContext,
            credentialManagerFactory = { context ->
                factoryContext = context
                manager
            },
            rawNonceFactory = { "raw-nonce" }
        )

        val result = runBlocking { helper.requestIdToken() }

        assertTrue(result.isSuccess)
        assertEquals("header.payload.signature", result.getOrThrow().idToken)
        assertEquals("user@example.com", result.getOrThrow().email)

        assertSame(activity, factoryContext)
        assertSame(activity, manager.capturedContext)
        val option = manager.capturedRequest!!.credentialOptions.single() as GetGoogleIdOption
        assertEquals(EXPECTED_WEB_CLIENT_ID, option.serverClientId)
        assertEquals(GoogleSignInHelper.hashNonce("raw-nonce"), option.nonce)
        assertFalse(option.filterByAuthorizedAccounts)
        assertFalse(option.autoSelectEnabled)
    }

    @Test
    fun `email falls back to the ID token claim when Google credential cannot be parsed`() {
        val activity = createActivity()
        val token = jwtWithEmail("jwt-user@example.com")
        // Only the token is present, so GoogleIdTokenCredential.createFrom fails (missing id)
        // and the helper must still recover the token and email claim.
        val bundle = Bundle().apply {
            putString(GoogleSignInHelper.BUNDLE_KEY_ID_TOKEN, token)
        }
        val credential = CustomCredential(
            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
            bundle
        )
        val helper = GoogleSignInHelper(
            context = activity,
            credentialManagerFactory = {
                FakeCredentialManager { GetCredentialResponse(credential) }
            }
        )

        val result = runBlocking { helper.requestIdToken() }

        assertTrue(result.isSuccess)
        assertEquals(token, result.getOrThrow().idToken)
        assertEquals("jwt-user@example.com", result.getOrThrow().email)
    }

    @Test
    fun `unexpected credential type is rejected`() {
        val helper = GoogleSignInHelper(createActivity())
        val credential = CustomCredential("some.other.credential.type", Bundle())

        val result = helper.extractGoogleIdToken(credential)

        assertTrue(result.isFailure)
        assertTrue(
            result.exceptionOrNull()?.message
                ?.contains("Unexpected Google credential type") == true
        )
    }

    @Test
    fun `missing id token is rejected`() {
        val helper = GoogleSignInHelper(createActivity())
        val bundle = Bundle().apply {
            putString(BUNDLE_KEY_ID, "user@example.com")
            putString(GoogleSignInHelper.BUNDLE_KEY_ID_TOKEN, "   ")
        }
        val credential = CustomCredential(
            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
            bundle
        )

        val result = helper.extractGoogleIdToken(credential)

        assertTrue(result.isFailure)
        assertTrue(
            result.exceptionOrNull()?.message
                ?.contains("Could not extract ID token") == true
        )
    }

    @Test
    fun `missing activity fails before creating a credential manager`() {
        var factoryCalled = false
        val helper = GoogleSignInHelper(
            context = appContext,
            credentialManagerFactory = {
                factoryCalled = true
                throw AssertionError("CredentialManager must not be created without an Activity")
            }
        )

        val result = runBlocking { helper.requestIdToken() }

        assertTrue(result.isFailure)
        assertFalse(factoryCalled)
        assertTrue(
            result.exceptionOrNull()?.message
                ?.contains("requires an Activity") == true
        )
    }

    @Test
    fun `missing web client id resource fails with configuration error`() {
        val activity = createActivity()
        val contextWithoutResource = object : ContextWrapper(activity) {
            override fun getPackageName(): String = "com.example.not.configured"
        }
        var factoryCalled = false
        val helper = GoogleSignInHelper(
            context = contextWithoutResource,
            credentialManagerFactory = {
                factoryCalled = true
                throw AssertionError("CredentialManager must not be created without a client id")
            }
        )

        val result = runBlocking { helper.requestIdToken() }

        assertTrue(result.isFailure)
        assertFalse(factoryCalled)
        assertTrue(
            result.exceptionOrNull()?.message
                ?.contains("not configured") == true
        )
    }

    @Test
    fun `credential manager cancellation surfaces as a failure`() {
        val helper = GoogleSignInHelper(
            context = createActivity(),
            credentialManagerFactory = {
                FakeCredentialManager {
                    throw GetCredentialCancellationException("cancelled by user")
                }
            }
        )

        val result = runBlocking { helper.requestIdToken() }

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is GetCredentialCancellationException)
    }

    @Test
    fun `coroutine cancellation is rethrown instead of being reported as a failure`() {
        val helper = GoogleSignInHelper(
            context = createActivity(),
            credentialManagerFactory = {
                FakeCredentialManager {
                    throw CancellationException("view model cleared")
                }
            }
        )

        var caught: CancellationException? = null
        runBlocking {
            try {
                helper.requestIdToken()
                fail("Expected CancellationException to be rethrown")
            } catch (e: CancellationException) {
                caught = e
            }
        }
        assertEquals("view model cleared", caught?.message)
    }

    private fun createActivity(): Activity =
        Robolectric.buildActivity(Activity::class.java).setup().get()

    private fun googleCredential(email: String, idToken: String): CustomCredential {
        val bundle = Bundle().apply {
            putString(BUNDLE_KEY_ID, email)
            putString(GoogleSignInHelper.BUNDLE_KEY_ID_TOKEN, idToken)
            putString(BUNDLE_KEY_DISPLAY_NAME, "Test User")
        }
        return CustomCredential(
            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
            bundle
        )
    }

    private fun jwtWithEmail(email: String): String {
        fun encode(json: String): String = Base64.encodeToString(
            json.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val header = encode("""{"alg":"none","typ":"JWT"}""")
        val payload = encode("""{"email":"$email"}""")
        return "$header.$payload.signature"
    }

    /** Fake [CredentialManager] that captures the context/request and returns or throws. */
    private class FakeCredentialManager(
        private val response: suspend () -> GetCredentialResponse
    ) : CredentialManager {
        var capturedContext: Context? = null
        var capturedRequest: GetCredentialRequest? = null

        override suspend fun getCredential(
            context: Context,
            request: GetCredentialRequest
        ): GetCredentialResponse {
            capturedContext = context
            capturedRequest = request
            return response()
        }

        override fun getCredentialAsync(
            context: Context,
            request: GetCredentialRequest,
            cancellationSignal: CancellationSignal?,
            executor: Executor,
            callback: CredentialManagerCallback<GetCredentialResponse, GetCredentialException>
        ) = throw UnsupportedOperationException("Not used by tests")

        override fun getCredentialAsync(
            context: Context,
            pendingGetCredentialHandle: PrepareGetCredentialResponse.PendingGetCredentialHandle,
            cancellationSignal: CancellationSignal?,
            executor: Executor,
            callback: CredentialManagerCallback<GetCredentialResponse, GetCredentialException>
        ) = throw UnsupportedOperationException("Not used by tests")

        override fun prepareGetCredentialAsync(
            request: GetCredentialRequest,
            cancellationSignal: CancellationSignal?,
            executor: Executor,
            callback: CredentialManagerCallback<PrepareGetCredentialResponse, GetCredentialException>
        ) = throw UnsupportedOperationException("Not used by tests")

        override fun createCredentialAsync(
            context: Context,
            request: CreateCredentialRequest,
            cancellationSignal: CancellationSignal?,
            executor: Executor,
            callback: CredentialManagerCallback<CreateCredentialResponse, CreateCredentialException>
        ) = throw UnsupportedOperationException("Not used by tests")

        override fun clearCredentialStateAsync(
            request: ClearCredentialStateRequest,
            cancellationSignal: CancellationSignal?,
            executor: Executor,
            callback: CredentialManagerCallback<Void?, ClearCredentialException>
        ) = throw UnsupportedOperationException("Not used by tests")

        override fun createSettingsPendingIntent(): PendingIntent =
            throw UnsupportedOperationException("Not used by tests")
    }

    companion object {
        private const val EXPECTED_WEB_CLIENT_ID =
            "913705707171-15d5ug04n1coli72clqjcfa71mb4jubm.apps.googleusercontent.com"
        private const val BUNDLE_KEY_ID =
            "com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID"
        private const val BUNDLE_KEY_DISPLAY_NAME =
            "com.google.android.libraries.identity.googleid.BUNDLE_KEY_DISPLAY_NAME"
    }
}
