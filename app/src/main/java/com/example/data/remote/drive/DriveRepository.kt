package com.example.data.remote.drive

import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.core.app.ActivityCompat
import com.example.data.remote.firebase.SyncPaths
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

data class DriveLocation(val fileId: String, val extension: String)

/**
 * Free audio backup in a Google Drive app-data folder.
 *
 * Uses the `drive.appdata` scope, so EchoNotes can only see the hidden files it
 * created. No billing account is required: Drive includes 15 GB per user.
 *
 * A Drive account is linked to the current Firebase UID. The cached access token
 * is only returned for that same UID, so switching Firebase accounts on a device
 * can never reuse another account's Drive token. Tokens last about an hour and
 * are refreshed silently when the app opens.
 */
class DriveRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val driveApi = DriveApiClient()
    private val authMutex = Mutex()
    private var pendingAuth: CompletableDeferred<Boolean>? = null

    private val _authGeneration = MutableStateFlow(0)
    /** Increments on token/link changes; lets the UI recompute Drive status. */
    val authGeneration: StateFlow<Int> = _authGeneration.asStateFlow()

    private fun notifyAuthChanged() {
        _authGeneration.value += 1
    }

    /** The Google account previously chosen for this Firebase UID, if any. */
    fun linkedAccountEmail(firebaseUid: String): String? {
        if (firebaseUid.isBlank()) return null
        return prefs.getString(linkedEmailKey(firebaseUid), null)?.takeIf { it.isNotBlank() }
    }

    fun hasConsent(firebaseUid: String): Boolean = linkedAccountEmail(firebaseUid) != null

    fun currentToken(firebaseUid: String): String? {
        if (firebaseUid.isBlank()) return null
        if (prefs.getString(KEY_FIREBASE_UID, "") != firebaseUid) return null

        val linkedEmail = linkedAccountEmail(firebaseUid) ?: return null
        val storedEmail = prefs.getString(KEY_ACCOUNT_EMAIL, "").orEmpty()
        if (!storedEmail.equals(linkedEmail, ignoreCase = true)) return null

        val token = prefs.getString(KEY_ACCESS_TOKEN, null)
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        return token?.takeIf { it.isNotBlank() && System.currentTimeMillis() < expiresAt }
    }

    /**
     * Returns a Drive access token for [firebaseUid]. When [interactive] is true and
     * consent is required, launches the Google authorization screen; the result is
     * delivered to [onAuthResult] from the hosting Activity.
     */
    suspend fun ensureToken(
        activity: Activity,
        firebaseUid: String,
        interactive: Boolean
    ): String? = authMutex.withLock {
        currentToken(firebaseUid)?.let { return@withLock it }
        if (firebaseUid.isBlank()) return@withLock null

        val linkedEmail = linkedAccountEmail(firebaseUid)
        if (!interactive && linkedEmail == null) return@withLock null

        val client = try {
            Identity.getAuthorizationClient(activity)
        } catch (e: Exception) {
            Log.e(TAG, "Authorization client unavailable", e)
            return@withLock null
        }

        val linkedAccount = linkedEmail?.let { findGoogleAccount(it) }
        if (linkedEmail != null && linkedAccount == null) {
            Log.w(TAG, "Linked Google account $linkedEmail is not on this device")
            return@withLock null
        }

        val requestBuilder = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
        if (linkedAccount != null) requestBuilder.setAccount(linkedAccount)
        val request = requestBuilder.build()

        var result = try {
            client.authorize(request).await()
        } catch (e: Exception) {
            Log.e(TAG, "Drive authorization failed", e)
            return@withLock null
        }

        if (result.hasResolution()) {
            if (!interactive) return@withLock null
            val pendingIntent = result.pendingIntent ?: return@withLock null
            val deferred = CompletableDeferred<Boolean>()
            pendingAuth = deferred

            val granted = try {
                ActivityCompat.startIntentSenderForResult(
                    activity,
                    pendingIntent.intentSender,
                    AUTH_REQUEST_CODE,
                    null,
                    0,
                    0,
                    0,
                    null
                )
                withTimeoutOrNull(AUTH_TIMEOUT_MS) { deferred.await() } ?: false
            } catch (e: Exception) {
                Log.e(TAG, "Could not launch Drive consent", e)
                false
            } finally {
                pendingAuth = null
            }

            if (!granted) return@withLock null
            result = try {
                client.authorize(request).await()
            } catch (e: Exception) {
                Log.e(TAG, "Drive authorization retry failed", e)
                return@withLock null
            }
        }

        val token = result.accessToken
        if (token.isNullOrBlank()) return@withLock null

        @Suppress("DEPRECATION")
        val grantedEmail = result.toGoogleSignInAccount()?.email
            ?: linkedEmail
            ?: driveApi.fetchAccountEmail(token)
        if (grantedEmail.isNullOrBlank()) {
            Log.w(TAG, "Drive authorization returned no account email")
            return@withLock null
        }

        storeToken(token, firebaseUid, grantedEmail)
        token
    }

    /** Called by MainActivity when the consent screen closes. */
    fun onAuthResult(resultCode: Int) {
        pendingAuth?.complete(resultCode == Activity.RESULT_OK)
    }

    private fun storeToken(token: String, firebaseUid: String, accountEmail: String) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, token)
            .putLong(KEY_EXPIRES_AT, System.currentTimeMillis() + TOKEN_LIFETIME_MS)
            .putString(KEY_ACCOUNT_EMAIL, accountEmail)
            .putString(KEY_FIREBASE_UID, firebaseUid)
            .putString(linkedEmailKey(firebaseUid), accountEmail)
            .apply()
        notifyAuthChanged()
    }

    /** Forgets the linked Google account for [firebaseUid] so another can be chosen. */
    fun unlink(firebaseUid: String) {
        if (firebaseUid.isBlank()) return
        prefs.edit().remove(linkedEmailKey(firebaseUid)).apply()
        if (prefs.getString(KEY_FIREBASE_UID, "") == firebaseUid) {
            prefs.edit()
                .remove(KEY_ACCESS_TOKEN)
                .remove(KEY_EXPIRES_AT)
                .remove(KEY_ACCOUNT_EMAIL)
                .remove(KEY_FIREBASE_UID)
                .apply()
        }
        notifyAuthChanged()
    }

    private fun findGoogleAccount(email: String): Account? {
        return try {
            AccountManager.get(appContext)
                .getAccountsByType(GOOGLE_ACCOUNT_TYPE)
                .firstOrNull { it.name.equals(email, ignoreCase = true) }
        } catch (_: Exception) {
            null
        }
    }

    private fun linkedEmailKey(firebaseUid: String): String = "linked_email_$firebaseUid"

    suspend fun uploadAudio(
        localFile: File,
        noteId: String,
        version: Long,
        firebaseUid: String
    ): String? {
        val token = currentToken(firebaseUid) ?: return null
        val extension = SyncPaths.extensionOf(localFile.name)
        val name = "echonotes_${SyncPaths.sanitizeSegment(noteId)}_$version.$extension"
        val fileId = driveApi.uploadFile(
            accessToken = token,
            file = localFile,
            name = name,
            mimeType = SyncPaths.mimeTypeForExtension(extension)
        ).getOrNull() ?: return null
        return drivePath(fileId, extension)
    }

    suspend fun downloadAudio(
        storagePath: String,
        destination: File,
        firebaseUid: String
    ): Boolean {
        val location = parseDriveLocation(storagePath) ?: return false
        val token = currentToken(firebaseUid) ?: return false
        return driveApi.downloadFile(token, location.fileId, destination)
    }

    /** Returns true when there is nothing to delete or the Drive file was removed. */
    suspend fun deleteAudio(storagePath: String, firebaseUid: String): Boolean {
        val location = parseDriveLocation(storagePath) ?: return true
        val token = currentToken(firebaseUid) ?: return false
        return driveApi.deleteFile(token, location.fileId)
    }

    companion object {
        const val AUTH_REQUEST_CODE = 1002

        private const val TAG = "DriveRepository"
        private const val GOOGLE_ACCOUNT_TYPE = "com.google"
        private const val DRIVE_SCHEME = "drive://"
        private const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private const val PREFS_NAME = "echonotes_drive_prefs"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_EXPIRES_AT = "expires_at"
        private const val KEY_ACCOUNT_EMAIL = "account_email"
        private const val KEY_FIREBASE_UID = "firebase_uid"
        private const val TOKEN_LIFETIME_MS = 50L * 60L * 1000L
        private const val AUTH_TIMEOUT_MS = 5L * 60L * 1000L

        @Volatile
        private var INSTANCE: DriveRepository? = null

        fun getInstance(context: Context): DriveRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: DriveRepository(context).also { INSTANCE = it }
            }

        fun isDrivePath(path: String): Boolean = path.startsWith(DRIVE_SCHEME)

        fun drivePath(fileId: String, extension: String): String =
            "$DRIVE_SCHEME$fileId/${extension.ifBlank { "m4a" }}"

        fun parseDriveLocation(path: String): DriveLocation? {
            if (!isDrivePath(path)) return null
            val rest = path.removePrefix(DRIVE_SCHEME)
            if (rest.isBlank()) return null
            val slash = rest.lastIndexOf('/')
            if (slash <= 0) return DriveLocation(rest, "m4a")
            return DriveLocation(
                fileId = rest.substring(0, slash),
                extension = rest.substring(slash + 1).ifBlank { "m4a" }
            )
        }
    }
}
