package com.example.data.remote.drive

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class DriveFile(val id: String, val name: String, val size: Long)

class DriveApiException(val statusCode: Int, val responseBody: String?) :
    Exception("Google Drive error $statusCode: ${responseBody.orEmpty().take(200)}") {
    val isAuthError: Boolean get() = statusCode == 401 || statusCode == 403
}

/**
 * Minimal Google Drive v3 REST client for the hidden app-data folder.
 * Uses the `drive.appdata` scope, so files are invisible in the normal Drive UI.
 */
class DriveApiClient(private val httpClient: OkHttpClient = OkHttpClient()) {

    suspend fun uploadFile(
        accessToken: String,
        file: File,
        name: String,
        mimeType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val fileLength = file.length()
            if (fileLength <= 0L) {
                return@withContext Result.failure(IllegalArgumentException("Audio file is empty."))
            }

            val metadata = JSONObject()
                .put("name", name)
                .put("parents", JSONArray().put(APP_DATA_FOLDER))

            val initRequest = Request.Builder()
                .url("$UPLOAD_URL?uploadType=resumable&fields=id")
                .header("Authorization", "Bearer $accessToken")
                .header("X-Upload-Content-Type", mimeType)
                .header("X-Upload-Content-Length", fileLength.toString())
                .post(metadata.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            val uploadUrl = httpClient.newCall(initRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        DriveApiException(response.code, response.body?.string())
                    )
                }
                response.header("Location")
                    ?: return@withContext Result.failure(
                        IllegalStateException(
                            "Drive did not return an upload URL. " +
                                "code=${response.code} url=${response.request.url} " +
                                "headers=${response.headers} " +
                                "body=${response.peekBody(4096).string()}"
                        )
                    )
            }

            val putRequest = Request.Builder()
                .url(uploadUrl)
                .header("Authorization", "Bearer $accessToken")
                // Required to finalize a resumable upload; without it Drive can
                // create an empty file resource.
                .header("Content-Range", "bytes 0-${fileLength - 1}/$fileLength")
                .put(file.asRequestBody(mimeType.toMediaTypeOrNull()))
                .build()

            httpClient.newCall(putRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        DriveApiException(response.code, response.body?.string())
                    )
                }
                val json = JSONObject(response.body?.string().orEmpty().ifBlank { "{}" })
                val fileId = json.optString("id")
                val uploadedSize = json.optLong("size", -1L)
                if (fileId.isBlank()) {
                    Result.failure(IllegalStateException("Drive returned no file id."))
                } else if (uploadedSize >= 0L && uploadedSize != fileLength) {
                    Result.failure(
                        IllegalStateException(
                            "Drive stored $uploadedSize of $fileLength bytes."
                        )
                    )
                } else {
                    Result.success(fileId)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Drive upload failed", e)
            Result.failure(e)
        }
    }

    suspend fun downloadFile(
        accessToken: String,
        fileId: String,
        destination: File
    ): Boolean = withContext(Dispatchers.IO) {
        val parent = destination.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val tempFile = File(destination.parentFile, "${destination.name}.part")

        try {
            val request = Request.Builder()
                .url("$FILES_URL/$fileId?alt=media")
                .header("Authorization", "Bearer $accessToken")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext false
                val body = response.body ?: return@withContext false
                body.byteStream().use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                }
            }

            if (destination.exists()) destination.delete()
            if (!tempFile.renameTo(destination)) {
                tempFile.copyTo(destination, overwrite = true)
                tempFile.delete()
            }
            destination.exists() && destination.length() > 0L
        } catch (e: Exception) {
            Log.e(TAG, "Drive download failed", e)
            runCatching { tempFile.delete() }
            false
        }
    }

    suspend fun deleteFile(accessToken: String, fileId: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("$FILES_URL/$fileId")
                    .header("Authorization", "Bearer $accessToken")
                    .delete()
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    response.isSuccessful || response.code == 404
                }
            } catch (e: Exception) {
                Log.e(TAG, "Drive delete failed", e)
                false
            }
        }

    suspend fun listAppDataFiles(accessToken: String): List<DriveFile> =        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("$FILES_URL?spaces=appDataFolder&pageSize=1000&fields=files(id,name,size)")
                    .header("Authorization", "Bearer $accessToken")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext emptyList()
                    val files = JSONObject(response.body?.string().orEmpty().ifBlank { "{}" })
                        .optJSONArray("files")
                        ?: return@withContext emptyList()
                    (0 until files.length()).mapNotNull { index ->
                        val item = files.optJSONObject(index) ?: return@mapNotNull null
                        DriveFile(
                            id = item.optString("id"),
                            name = item.optString("name"),
                            size = item.optString("size").toLongOrNull() ?: 0L
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Drive list failed", e)
                emptyList()
            }
        }

    /**
     * Resolves which Google account an access token belongs to. The authorization
     * result does not always include the account, so the OAuth userinfo endpoint is
     * used as a fallback before linking the Drive account to a Firebase UID.
     */
    suspend fun fetchAccountEmail(accessToken: String): String? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://www.googleapis.com/oauth2/v3/userinfo")
                .header("Authorization", "Bearer $accessToken")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                JSONObject(response.body?.string().orEmpty().ifBlank { "{}" })
                    .optString("email")
                    .takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not resolve Google account email", e)
            null
        }
    }

    private companion object {
        const val TAG = "DriveApiClient"
        const val FILES_URL = "https://www.googleapis.com/drive/v3/files"
        const val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        const val APP_DATA_FOLDER = "appDataFolder"
        val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaTypeOrNull()
    }
}
