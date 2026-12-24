package com.example.ui.auth

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.remote.firebase.GoogleSignInHelper
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.MessageDigest

/**
 * Device-side checks that the installed APK is wired to the expected Firebase
 * project, web OAuth client, Google Play Services and signing certificate.
 */
@RunWith(AndroidJUnit4::class)
class GoogleSignInConfigIntegrationTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun googleServicesResourcesMatchEchoNotesFirebaseProject() {
        val resources = context.resources
        val webClientRes = resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        val projectRes = resources.getIdentifier("project_id", "string", context.packageName)
        val appIdRes = resources.getIdentifier("google_app_id", "string", context.packageName)

        assertTrue("default_web_client_id resource is missing", webClientRes != 0)
        assertTrue("project_id resource is missing", projectRes != 0)
        assertTrue("google_app_id resource is missing", appIdRes != 0)
        assertEquals(EXPECTED_PACKAGE, context.packageName)
        assertEquals(EXPECTED_WEB_CLIENT_ID, context.getString(webClientRes))
        assertEquals(EXPECTED_PROJECT_ID, context.getString(projectRes))
        assertEquals(EXPECTED_GOOGLE_APP_ID, context.getString(appIdRes))
    }

    @Test
    fun googlePlayServicesIsAvailableOnDevice() {
        val availability = GoogleApiAvailability.getInstance()
        val status = availability.isGooglePlayServicesAvailable(context)
        assertEquals(ConnectionResult.SUCCESS, status)
    }

    @Test
    fun googleIdRequestUsesWebClientAndFreshHashedNonce() {
        val helper = GoogleSignInHelper(context)
        val request = helper.buildGoogleIdRequest(
            webClientId = context.getString(
                context.resources.getIdentifier(
                    "default_web_client_id",
                    "string",
                    context.packageName
                )
            ),
            hashedNonce = GoogleSignInHelper.hashNonce("integration-nonce")
        )

        val option = request.credentialOptions.single() as GetGoogleIdOption
        val nonce = option.nonce.orEmpty()
        assertEquals(EXPECTED_WEB_CLIENT_ID, option.serverClientId)
        assertEquals(GoogleSignInHelper.hashNonce("integration-nonce"), nonce)
        assertEquals(64, nonce.length)
        assertFalse(option.filterByAuthorizedAccounts)
        assertFalse(option.autoSelectEnabled)
        assertTrue(nonce.matches(Regex("[0-9a-f]{64}")))
    }

    @Test
    fun installedApkSigningCertificateMatchesDebugFingerprint() {
        val signingInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.packageManager
                .getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo
        } else {
            null
        }
        val signatureBytes = if (signingInfo != null) {
            signingInfo.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            context.packageManager
                .getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                .signatures
                ?.firstOrNull()
                ?.toByteArray()
        }
        assertNotNull("APK signing certificate not found", signatureBytes)

        val sha1 = fingerprint(signatureBytes!!, "SHA-1")
        val sha256 = fingerprint(signatureBytes, "SHA-256")
        println("EchoNotes signing certificate SHA-1: $sha1")
        println("EchoNotes signing certificate SHA-256: $sha256")

        val debuggable =
            context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (debuggable) {
            assertEquals(EXPECTED_DEBUG_SHA1, sha1)
        }
    }

    private fun fingerprint(bytes: ByteArray, algorithm: String): String =
        MessageDigest.getInstance(algorithm)
            .digest(bytes)
            .joinToString(":") { "%02X".format(it) }

    companion object {
        private const val EXPECTED_PACKAGE = "com.aistudio.echonotes.kzvbx"
        private const val EXPECTED_PROJECT_ID = "echonotes-a17ab"
        private const val EXPECTED_WEB_CLIENT_ID =
            "913705707171-15d5ug04n1coli72clqjcfa71mb4jubm.apps.googleusercontent.com"
        private const val EXPECTED_GOOGLE_APP_ID =
            "1:913705707171:android:0569dcbb02adb451bb4116"
        private const val EXPECTED_DEBUG_SHA1 =
            "11:09:75:EF:DB:7D:0B:85:E7:11:0C:52:5C:84:B6:23:E2:F2:CB:5A"
    }
}
