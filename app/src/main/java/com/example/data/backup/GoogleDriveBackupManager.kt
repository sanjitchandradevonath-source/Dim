package com.example.data.backup

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DriveBackupFile(
    val id: String,
    val name: String,
    val createdTime: String,
    val sizeBytes: Long,
    val description: String,
)

data class GoogleUserInfo(
    val email: String,
    val name: String,
)

class DriveApiException(
    val httpCode: Int,
    override val message: String,
) : IOException(message) {
    val isUnauthorized: Boolean get() = httpCode == 401
}

sealed class AuthFlowOutcome {
    data class Authorized(val accessToken: String) : AuthFlowOutcome()
    data class NeedsConsent(val result: AuthorizationResult) : AuthFlowOutcome()
    data class Failed(val messageBn: String) : AuthFlowOutcome()
}

/**
 * Real Google Drive REST v3 Backup, Restore & Client Statement Upload manager using official
 * Google Identity AuthorizationClient:
 * - Full database backups go to appDataFolder (private, survives uninstall/phone change).
 * - Client statement PDF/CSV exports go to a visible "ডিম ব্যবসার হিসাব" folder in My Drive.
 */
class GoogleDriveBackupManager(context: Context) {
    private val appContext = context.applicationContext

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(35, TimeUnit.SECONDS)
        .build()

    private val driveScopes = listOf(
        Scope(SCOPE_DRIVE_APPDATA),
        Scope(SCOPE_DRIVE_FILE),
        Scope(SCOPE_USERINFO_EMAIL),
        Scope(SCOPE_USERINFO_PROFILE),
    )

    companion object {
        const val SCOPE_DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
        const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
        const val SCOPE_USERINFO_EMAIL = "https://www.googleapis.com/auth/userinfo.email"
        const val SCOPE_USERINFO_PROFILE = "https://www.googleapis.com/auth/userinfo.profile"
        private const val DRIVE_API_BASE = "https://www.googleapis.com/drive/v3"
        private const val DRIVE_UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3"
        private const val USERINFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo"
        private const val BACKUP_PREFIX = "dim_hisab_backup_"
        const val VISIBLE_FOLDER_NAME = "ডিম ব্যবসার হিসাব"
    }

    /** Calls AuthorizationClient to obtain an access token or return a consent PendingIntent. */
    suspend fun requestAuthorization(activity: Activity): AuthFlowOutcome {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(driveScopes)
                .build()
            val result = suspendCancellableCoroutine<AuthorizationResult> { cont ->
                Identity.getAuthorizationClient(activity)
                    .authorize(request)
                    .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                    .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
            }
            if (result.hasResolution()) {
                if (result.pendingIntent != null) {
                    AuthFlowOutcome.NeedsConsent(result)
                } else {
                    AuthFlowOutcome.Failed("Google অনুমোদন স্ক্রিন খোলা যায়নি। আবার চেষ্টা করুন।")
                }
            } else {
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    AuthFlowOutcome.Authorized(token)
                } else {
                    AuthFlowOutcome.Failed("Google Drive থেকে অ্যাক্সেস টোকেন পাওয়া যায়নি।")
                }
            }
        } catch (e: Exception) {
            AuthFlowOutcome.Failed(mapGoogleAuthError(e))
        }
    }

    /** Attempts silent authorization only (never shows UI consent dialog). */
    suspend fun trySilentToken(): String? {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(driveScopes)
                .build()
            val result = suspendCancellableCoroutine<AuthorizationResult> { cont ->
                Identity.getAuthorizationClient(appContext)
                    .authorize(request)
                    .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                    .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
            }
            if (!result.hasResolution()) result.accessToken?.takeIf { it.isNotBlank() } else null
        } catch (_: Exception) {
            null
        }
    }

    fun extractTokenFromIntent(intent: Intent?): Result<String> = runCatching {
        require(intent != null) { "অনুমোদন ফলাফল পাওয়া যায়নি।" }
        val result = Identity.getAuthorizationClient(appContext)
            .getAuthorizationResultFromIntent(intent)
        val token = result.accessToken
        require(!token.isNullOrBlank()) { "অনুমোদন সম্পন্ন হয়নি অথবা টোকেন পাওয়া যায়নি।" }
        token
    }

    suspend fun clearCachedToken(token: String) = withContext(Dispatchers.IO) {
        try {
            GoogleAuthUtil.clearToken(appContext, token)
        } catch (_: Exception) {
            // Safe to ignore cache clear failures
        }
    }

    suspend fun fetchUserInfo(accessToken: String): Result<GoogleUserInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(USERINFO_URL)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw DriveApiException(resp.code, friendlyHttpError(resp.code, body, "অ্যাকাউন্ট তথ্য লোড ব্যর্থ"))
                }
                val json = JSONObject(body)
                GoogleUserInfo(
                    email = json.optString("email"),
                    name = json.optString("name"),
                )
            }
        }
    }

    /** Uploads a verified JSON backup into Google Drive appDataFolder (persists across uninstall). */
    suspend fun uploadBackup(
        accessToken: String,
        fileName: String,
        jsonContent: String,
        description: String,
    ): Result<DriveBackupFile> = withContext(Dispatchers.IO) {
        uploadMultipart(
            accessToken = accessToken,
            fileName = fileName,
            mimeType = "application/json",
            contentBytes = jsonContent.toByteArray(Charsets.UTF_8),
            parentId = "appDataFolder",
            description = description,
            errorPrefix = "Google Drive ব্যাকআপ আপলোড ব্যর্থ",
        )
    }

    /**
     * Uploads a user-visible file (e.g., Client Statement PDF or CSV) inside a dedicated
     * "ডিম ব্যবসার হিসাব" folder in the user's Google Drive using the drive.file scope.
     */
    suspend fun uploadVisibleStatement(
        accessToken: String,
        fileName: String,
        mimeType: String,
        contentBytes: ByteArray,
        description: String,
        folderName: String = VISIBLE_FOLDER_NAME,
    ): Result<DriveBackupFile> = withContext(Dispatchers.IO) {
        runCatching {
            val folderId = getOrCreateVisibleFolder(accessToken, folderName)
            uploadMultipart(
                accessToken = accessToken,
                fileName = fileName,
                mimeType = mimeType,
                contentBytes = contentBytes,
                parentId = folderId,
                description = description,
                errorPrefix = "ক্লায়েন্ট হিসাব Google Drive-এ আপলোড ব্যর্থ",
            ).getOrThrow()
        }
    }

    private fun getOrCreateVisibleFolder(accessToken: String, folderName: String): String {
        val escapedName = folderName.replace("'", "\\'")
        val query = "mimeType = 'application/vnd.google-apps.folder' and name = '$escapedName' and trashed = false"
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val listReq = Request.Builder()
            .url("$DRIVE_API_BASE/files?spaces=drive&q=$encodedQuery&fields=files(id,name)&pageSize=5")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(listReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw DriveApiException(resp.code, friendlyHttpError(resp.code, body, "Drive ফোল্ডার খুঁজতে সমস্যা"))
            }
            val files = JSONObject(body).optJSONArray("files") ?: JSONArray()
            if (files.length() > 0) {
                return files.getJSONObject(0).getString("id")
            }
        }

        val createMeta = JSONObject().apply {
            put("name", folderName)
            put("mimeType", "application/vnd.google-apps.folder")
        }.toString()
        val createReq = Request.Builder()
            .url("$DRIVE_API_BASE/files?fields=id")
            .header("Authorization", "Bearer $accessToken")
            .post(createMeta.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()
        httpClient.newCall(createReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw DriveApiException(resp.code, friendlyHttpError(resp.code, body, "Drive ফোল্ডার তৈরি ব্যর্থ"))
            }
            return JSONObject(body).getString("id")
        }
    }

    private fun uploadMultipart(
        accessToken: String,
        fileName: String,
        mimeType: String,
        contentBytes: ByteArray,
        parentId: String,
        description: String,
        errorPrefix: String,
    ): Result<DriveBackupFile> = runCatching {
        val boundary = "dim_hisab_boundary_${System.currentTimeMillis()}"
        val metadata = JSONObject().apply {
            put("name", fileName)
            put("parents", JSONArray().put(parentId))
            put("mimeType", mimeType)
            put("description", description)
        }.toString()

        val bodyStream = ByteArrayOutputStream()
        bodyStream.write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray(Charsets.UTF_8))
        bodyStream.write(metadata.toByteArray(Charsets.UTF_8))
        bodyStream.write("\r\n--$boundary\r\nContent-Type: $mimeType\r\n\r\n".toByteArray(Charsets.UTF_8))
        bodyStream.write(contentBytes)
        bodyStream.write("\r\n--$boundary--".toByteArray(Charsets.UTF_8))

        val multipartBody = bodyStream.toByteArray()
            .toRequestBody("multipart/related; boundary=$boundary".toMediaType())

        val req = Request.Builder()
            .url("$DRIVE_UPLOAD_BASE/files?uploadType=multipart&fields=id,name,createdTime,size,description")
            .header("Authorization", "Bearer $accessToken")
            .post(multipartBody)
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw DriveApiException(resp.code, friendlyHttpError(resp.code, body, errorPrefix))
            }
            val json = JSONObject(body)
            DriveBackupFile(
                id = json.getString("id"),
                name = json.optString("name", fileName),
                createdTime = json.optString("createdTime"),
                sizeBytes = json.optString("size").toLongOrNull() ?: contentBytes.size.toLong(),
                description = json.optString("description", description),
            )
        }
    }

    /** Lists all backups stored in the user's Google Drive appDataFolder. */
    suspend fun listBackups(accessToken: String): Result<List<DriveBackupFile>> = withContext(Dispatchers.IO) {
        runCatching {
            val query = URLEncoder.encode("trashed = false and name contains '$BACKUP_PREFIX'", "UTF-8")
            val url = "$DRIVE_API_BASE/files" +
                "?spaces=appDataFolder" +
                "&q=$query" +
                "&fields=files(id,name,createdTime,modifiedTime,size,description)" +
                "&orderBy=createdTime%20desc" +
                "&pageSize=50"
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw DriveApiException(resp.code, friendlyHttpError(resp.code, body, "ব্যাকআপ তালিকা লোড ব্যর্থ"))
                }
                val json = JSONObject(body)
                val files = json.optJSONArray("files") ?: JSONArray()
                buildList {
                    for (i in 0 until files.length()) {
                        val f = files.getJSONObject(i)
                        add(
                            DriveBackupFile(
                                id = f.getString("id"),
                                name = f.optString("name"),
                                createdTime = f.optString("createdTime").ifBlank { f.optString("modifiedTime") },
                                sizeBytes = f.optString("size").toLongOrNull() ?: 0L,
                                description = f.optString("description"),
                            )
                        )
                    }
                }
            }
        }
    }

    /** Downloads JSON backup payload from Google Drive. */
    suspend fun downloadBackup(accessToken: String, fileId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$DRIVE_API_BASE/files/$fileId?alt=media")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw DriveApiException(resp.code, friendlyHttpError(resp.code, body, "Google Drive থেকে ডাউনলোড ব্যর্থ"))
                }
                body
            }
        }
    }

    suspend fun deleteBackup(accessToken: String, fileId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$DRIVE_API_BASE/files/$fileId")
                .header("Authorization", "Bearer $accessToken")
                .delete()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful && resp.code != 204) {
                    throw DriveApiException(resp.code, friendlyHttpError(resp.code, body, "ব্যাকআপ মুছতে সমস্যা"))
                }
            }
        }
    }

    private fun friendlyHttpError(code: Int, rawBody: String, prefix: String): String {
        return when {
            code == 401 -> "$prefix: Google লগইন মেয়াদ শেষ হয়েছে, আবার সংযোগ করা হচ্ছে।"
            code == 403 && rawBody.contains("accessNotConfigured", ignoreCase = true) ->
                "$prefix: Google Cloud-এ Drive API চালু নেই (403)।"
            code == 403 && rawBody.contains("storageQuotaExceeded", ignoreCase = true) ->
                "$prefix: আপনার Google Drive-এর জায়গা পূর্ণ হয়ে গেছে।"
            code == 403 -> "$prefix: অনুমতি পাওয়া যায়নি (HTTP 403)।"
            code == 404 -> "$prefix: ফাইলটি Google Drive-এ পাওয়া যায়নি (HTTP 404)।"
            else -> "$prefix (HTTP $code)"
        }
    }

    private fun mapGoogleAuthError(e: Exception): String {
        val raw = e.localizedMessage.orEmpty()
        return when {
            raw.contains("10:", ignoreCase = true) || raw.contains("DEVELOPER_ERROR", ignoreCase = true) ->
                "Google Sign-In কনফিগারেশন ত্রুটি (SHA-1/OAuth ক্লায়েন্ট মেলেনি)।"
            raw.contains("12500") || raw.contains("SIGN_IN_FAILED") ->
                "Google Account সংযোগ ব্যর্থ হয়েছে। ইন্টারনেট ও Play Services যাচাই করুন।"
            raw.contains("12501") || raw.contains("canceled", ignoreCase = true) ->
                "Google Account অনুমোদন বাতিল করা হয়েছে।"
            raw.contains("7:") || raw.contains("NETWORK", ignoreCase = true) ->
                "ইন্টারনেট সংযোগ নেই। নেট চালু করে আবার চেষ্টা করুন।"
            else -> "Google Account সংযোগ ব্যর্থ: ${raw.ifBlank { "আবার চেষ্টা করুন" }}"
        }
    }
}
