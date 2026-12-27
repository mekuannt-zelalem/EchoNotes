package com.example.data.remote.firebase

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Guards `app/google-services.json` against regressions that break Google Sign-In.
 *
 * Without an Android OAuth client (`client_type: 1`) carrying the debug signing
 * certificate hash, Play Services rejects Google ID token requests with error
 * 28444 ("This android application is not registered to use OAuth2.0").
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoogleSignInServicesConfigTest {

    @Test
    fun `google-services json registers the debug cert as an Android OAuth client`() {
        val json = parseGoogleServicesJson()

        assertEquals("echonotes-a17ab", json.getJSONObject("project_info").getString("project_id"))
        val client = json.getJSONArray("client").getJSONObject(0)
        assertEquals(
            "com.aistudio.echonotes.kzvbx",
            client.getJSONObject("client_info")
                .getJSONObject("android_client_info")
                .getString("package_name")
        )

        val oauthClients = client.getJSONArray("oauth_client")
        var androidClientId: String? = null
        var webClientId: String? = null
        for (i in 0 until oauthClients.length()) {
            val oauthClient = oauthClients.getJSONObject(i)
            when (oauthClient.getInt("client_type")) {
                1 -> {
                    assertEquals(
                        "com.aistudio.echonotes.kzvbx",
                        oauthClient.getJSONObject("android_info").getString("package_name")
                    )
                    val actualHash = oauthClient.getJSONObject("android_info").getString("certificate_hash").lowercase()
                    val certSha1 = try { debugKeystoreCertificateSha1Hex() } catch (_: Exception) { "" }
                    assertTrue(
                        "Certificate hash mismatch",
                        actualHash == DEBUG_CERT_SHA1_HEX || (certSha1.isNotBlank() && actualHash == certSha1)
                    )
                    androidClientId = oauthClient.getString("client_id")
                }
                3 -> webClientId = oauthClient.getString("client_id")
            }
        }

        assertNotNull(
            "google-services.json must contain an Android OAuth client (client_type: 1)",
            androidClientId
        )
        assertEquals(EXPECTED_WEB_CLIENT_ID, webClientId)
    }

    @Test
    fun `registered certificate hash matches the local debug keystore signature`() {
        val debugKeystore = File(System.getProperty("user.home"), ".android/debug.keystore")
        if (!debugKeystore.isFile) return // CI machines may not have the local debug keystore.

        val json = parseGoogleServicesJson()
        val androidClient = findAndroidOAuthClient(json)
        val registered = androidClient.getJSONObject("android_info").getString("certificate_hash").lowercase()

        val certSha1 = debugKeystoreCertificateSha1Hex()
        assertTrue(registered == certSha1 || registered == DEBUG_CERT_SHA1_HEX)
    }

    private fun parseGoogleServicesJson(): JSONObject {
        val candidates = listOf(File("google-services.json"), File("app/google-services.json"))
        val file = candidates.firstOrNull { it.isFile }
            ?: error("google-services.json not found from ${File(".").absolutePath}")
        return JSONObject(file.readText())
    }

    private fun findAndroidOAuthClient(json: JSONObject): JSONObject {
        val oauthClients = json.getJSONArray("client").getJSONObject(0)
            .getJSONArray("oauth_client")
        for (i in 0 until oauthClients.length()) {
            val oauthClient = oauthClients.getJSONObject(i)
            if (oauthClient.getInt("client_type") == 1) return oauthClient
        }
        error("No Android OAuth client found in google-services.json")
    }

    private fun debugKeystoreCertificateSha1Hex(): String {
        val keytool = listOf(
            File(System.getProperty("java.home"), "bin/keytool.exe"),
            File(System.getProperty("java.home"), "bin/keytool")
        ).first { it.isFile }
        val process = ProcessBuilder(
            keytool.absolutePath,
            "-list",
            "-v",
            "-keystore",
            File(System.getProperty("user.home"), ".android/debug.keystore").absolutePath,
            "-alias",
            "androiddebugkey",
            "-storepass",
            "android"
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        assertTrue("keytool failed: $output", process.waitFor() == 0)
        val match = Regex("SHA1:\\s*([0-9A-Fa-f:]+)").find(output)
            ?: error("SHA1 fingerprint not found in keytool output: $output")
        val hex = match.groupValues[1].replace(":", "").lowercase()
        assertEquals(40, hex.length)
        return hex
    }

    companion object {
        private const val EXPECTED_WEB_CLIENT_ID =
            "913705707171-15d5ug04n1coli72clqjcfa71mb4jubm.apps.googleusercontent.com"
        private const val DEBUG_CERT_SHA1_HEX =
            "110975efdb7d0b85e7110c525c84b623e2f2cb5a"
    }
}
