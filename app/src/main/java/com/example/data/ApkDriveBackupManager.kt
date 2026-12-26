package com.example.data

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.example.BuildConfig
import com.example.ui.i18n.AppLanguageManager
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "ApkDriveBackup"
internal const val APK_BACKUP_ALLOWED_UID = ""
internal const val APK_BACKUP_ALLOWED_EMAIL = "raxx3004@gmail.com"
internal const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
private const val BACKUP_FOLDER_NAME = "ALKITAB by raxx APK Backups"

internal data class DriveErrorInfo(
    val code: Int,
    val reason: String?,
    val apiMessage: String?,
    val shouldClearToken: Boolean,
    val userMessage: String
)

internal class DriveHttpException(
    val errorInfo: DriveErrorInfo
) : IllegalStateException(errorInfo.userMessage)

internal fun hasRequiredDriveScope(grantedScopes: List<String>): Boolean {
    return grantedScopes.isEmpty() || grantedScopes.any { it.equals(DRIVE_FILE_SCOPE, ignoreCase = true) }
}

internal fun parseDriveHttpError(
    code: Int,
    body: String,
    accountEmailHint: String? = null
): DriveErrorInfo {
    var apiMessage: String? = null
    var reason: String? = null
    var detailReason: String? = null

    runCatching {
        val errorObj = JSONObject(body).optJSONObject("error")
        if (errorObj != null) {
            apiMessage = errorObj.optString("message").takeIf { it.isNotBlank() }
            val errorsArray = errorObj.optJSONArray("errors")
            if (errorsArray != null && errorsArray.length() > 0) {
                reason = errorsArray.getJSONObject(0).optString("reason").takeIf { it.isNotBlank() }
            }
            val detailsArray = errorObj.optJSONArray("details")
            if (detailsArray != null) {
                for (i in 0 until detailsArray.length()) {
                    val dReason = detailsArray.optJSONObject(i)?.optString("reason")
                    if (!dReason.isNullOrBlank()) {
                        detailReason = dReason
                        break
                    }
                }
            }
            if (reason.isNullOrBlank()) {
                reason = errorObj.optString("status").takeIf { it.isNotBlank() }
            }
        }
    }

    val effectiveReason = detailReason?.takeIf {
        it.equals("SERVICE_DISABLED", ignoreCase = true) ||
            it.equals("ACCESS_TOKEN_SCOPE_INSUFFICIENT", ignoreCase = true)
    } ?: reason

    val msgLower = apiMessage.orEmpty().lowercase(Locale.ROOT)
    val isApiDisabled = effectiveReason.equals("accessNotConfigured", ignoreCase = true) ||
        effectiveReason.equals("SERVICE_DISABLED", ignoreCase = true) ||
        msgLower.contains("has not been used in project") ||
        msgLower.contains("drive api") && msgLower.contains("disabled")

    val isScopeOrAuthError = code == 401 ||
        effectiveReason.equals("authError", ignoreCase = true) ||
        effectiveReason.equals("insufficientPermissions", ignoreCase = true) ||
        effectiveReason.equals("ACCESS_TOKEN_SCOPE_INSUFFICIENT", ignoreCase = true) ||
        effectiveReason.equals("UNAUTHENTICATED", ignoreCase = true)

    val isQuotaError = effectiveReason.equals("storageQuotaExceeded", ignoreCase = true)
    val isRateLimit = effectiveReason.equals("rateLimitExceeded", ignoreCase = true) ||
        effectiveReason.equals("userRateLimitExceeded", ignoreCase = true)

    val targetAccount = accountEmailHint?.trim()?.takeIf { it.isNotBlank() } ?: APK_BACKUP_ALLOWED_EMAIL

    val userMessage = when {
        isApiDisabled -> {
            val base = AppLanguageManager.tr(
                "Google Drive API belum diaktifkan pada projek Google Cloud (gen-lang-client-0590271092). Aktifkan Google Drive API dalam Google Cloud Console dan cuba semula.",
                "Google Drive API is not enabled on Google Cloud project gen-lang-client-0590271092. Enable Google Drive API in Google Cloud Console and try again."
            )
            if (!apiMessage.isNullOrBlank()) "$base ($apiMessage)" else base
        }
        isQuotaError -> AppLanguageManager.tr(
            "Ruang simpanan Google Drive penuh. Kosongkan ruang pada akaun $targetAccount dan cuba semula.",
            "Google Drive storage is full. Free up space on $targetAccount and try again."
        )
        isRateLimit -> AppLanguageManager.tr(
            "Had permintaan Google Drive dicapai ($code). Sila cuba sebentar lagi.",
            "Google Drive rate limit reached ($code). Please try again shortly."
        )
        isScopeOrAuthError -> {
            val detail = listOfNotNull(effectiveReason, apiMessage).joinToString(": ").ifBlank { null }
            val base = AppLanguageManager.tr(
                "Akses Google Drive ditolak ($code). Token lama akan dibersihkan — sila cuba semula, pilih $targetAccount dan benarkan akses Google Drive.",
                "Google Drive access denied ($code). Cached token was cleared — please try again, choose $targetAccount, and grant Google Drive permission."
            )
            if (detail != null) "$base [$detail]" else base
        }
        code == 403 -> {
            val detail = listOfNotNull(effectiveReason, apiMessage).joinToString(": ").ifBlank { null }
            val base = AppLanguageManager.tr(
                "Permintaan Google Drive ditolak ($code).",
                "Google Drive request denied ($code)."
            )
            if (detail != null) "$base $detail" else base
        }
        else -> apiMessage ?: "Google Drive HTTP $code"
    }

    return DriveErrorInfo(
        code = code,
        reason = effectiveReason,
        apiMessage = apiMessage,
        shouldClearToken = isScopeOrAuthError,
        userMessage = userMessage
    )
}

internal fun isApkBackupAuthorizedAccount(uid: String?, email: String?): Boolean {
    val cleanUid = uid?.trim().orEmpty()
    val cleanEmail = email?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return (APK_BACKUP_ALLOWED_UID.isNotBlank() && cleanUid == APK_BACKUP_ALLOWED_UID) ||
        cleanEmail == APK_BACKUP_ALLOWED_EMAIL
}

internal fun isApkBackupAvailableForSession(isGuest: Boolean, uid: String?, email: String?): Boolean {
    return isGuest || isApkBackupAuthorizedAccount(uid, email)
}

internal fun buildDriveBackupFileName(
    versionName: String = BuildConfig.VERSION_NAME,
    versionCode: Int = BuildConfig.VERSION_CODE,
    timestampMillis: Long = System.currentTimeMillis()
): String {
    val safeVersion = versionName.trim().ifBlank { "1.0" }.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(timestampMillis))
    return "ALKITAB-by-raxx-v$safeVersion-b$versionCode-$stamp.apk"
}

internal fun isTrustedGoogleDriveUploadUrl(rawUrl: String): Boolean {
    return runCatching {
        val parsed = URL(rawUrl.trim())
        parsed.protocol.equals("https", ignoreCase = true) &&
            parsed.host.equals("www.googleapis.com", ignoreCase = true)
    }.getOrDefault(false)
}

internal fun formatApkByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

data class InstalledApkInfo(
    val file: File,
    val fileName: String,
    val sizeBytes: Long,
    val versionName: String,
    val versionCode: Int,
    val hasSplitApks: Boolean
)

sealed interface ApkDriveBackupState {
    data object Idle : ApkDriveBackupState
    data object Authorizing : ApkDriveBackupState
    data class Uploading(
        val fileName: String,
        val bytesUploaded: Long,
        val totalBytes: Long
    ) : ApkDriveBackupState {
        val progress: Float
            get() = if (totalBytes > 0L) {
                (bytesUploaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }

    data class Success(
        val fileId: String,
        val fileName: String,
        val sizeBytes: Long,
        val webViewLink: String?,
        val folderName: String,
        val completedAtMillis: Long
    ) : ApkDriveBackupState

    data class Error(val message: String) : ApkDriveBackupState
}

object ApkDriveBackupManager {

    tailrec fun findActivity(context: Context): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> findActivity(context.baseContext)
        else -> null
    }

    fun resolveInstalledApkInfo(context: Context): Result<InstalledApkInfo> {
        return runCatching {
            val appInfo = context.applicationInfo
            val apkPath = appInfo.publicSourceDir?.takeIf { it.isNotBlank() }
                ?: appInfo.sourceDir?.takeIf { it.isNotBlank() }
                ?: context.packageCodePath
            val apkFile = File(apkPath)
            if (!apkFile.exists() || !apkFile.canRead() || apkFile.length() <= 0L) {
                error(
                    AppLanguageManager.tr(
                        "Fail APK aplikasi tidak dapat dibaca pada peranti ini.",
                        "Unable to read the installed app APK file on this device."
                    )
                )
            }
            val hasSplits = !appInfo.splitPublicSourceDirs.isNullOrEmpty() ||
                !appInfo.splitSourceDirs.isNullOrEmpty()
            InstalledApkInfo(
                file = apkFile,
                fileName = buildDriveBackupFileName(),
                sizeBytes = apkFile.length(),
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE,
                hasSplitApks = hasSplits
            )
        }
    }

    private val tokenCleanupExecutor = Executors.newSingleThreadExecutor()

    fun clearCachedTokenAsync(context: Context, accessToken: String) {
        if (accessToken.isBlank()) return
        val appContext = context.applicationContext
        tokenCleanupExecutor.execute {
            runCatching {
                GoogleAuthUtil.clearToken(appContext, accessToken)
                Log.i(TAG, "Cleared cached Google Drive token")
            }.onFailure { err ->
                Log.w(TAG, "Failed to clear cached Drive token: ${err.message}")
            }
        }
    }

    suspend fun clearCachedToken(context: Context, accessToken: String) = withContext(Dispatchers.IO) {
        if (accessToken.isBlank()) return@withContext
        runCatching {
            GoogleAuthUtil.clearToken(context.applicationContext, accessToken)
            Log.i(TAG, "Cleared cached Google Drive token")
        }.onFailure { err ->
            Log.w(TAG, "Failed to clear cached Drive token: ${err.message}")
        }
    }

    fun extractTokenIfScopeGranted(result: AuthorizationResult): Result<String> {
        val token = result.accessToken
        if (token.isNullOrBlank()) {
            return Result.failure(
                IllegalStateException(
                    AppLanguageManager.tr(
                        "Token capaian Google Drive tidak diterima.",
                        "Google Drive access token was not returned."
                    )
                )
            )
        }
        if (!hasRequiredDriveScope(result.grantedScopes)) {
            return Result.failure(
                IllegalStateException(
                    AppLanguageManager.tr(
                        "Kebenaran Google Drive (drive.file) tidak diberikan. Sila tanda kotak kebenaran Google Drive apabila diminta.",
                        "Google Drive permission (drive.file) was not granted. Please check the Google Drive permission box when prompted."
                    )
                )
            )
        }
        return Result.success(token)
    }

    fun requestDriveAuthorization(
        activity: Activity,
        accountEmail: String? = null,
        onAuthorized: (accessToken: String) -> Unit,
        onResolutionRequired: (PendingIntent) -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanEmail = accountEmail?.trim()?.takeIf { it.isNotBlank() }
        val requestedScopes = listOf(Scope(DRIVE_FILE_SCOPE))
        val builder = AuthorizationRequest.builder()
            .setRequestedScopes(requestedScopes)
        if (cleanEmail != null) {
            builder.setAccount(Account(cleanEmail, "com.google"))
        }

        Identity.getAuthorizationClient(activity)
            .authorize(builder.build())
            .addOnSuccessListener { result ->
                val pendingIntent = result.pendingIntent
                if (result.hasResolution() && pendingIntent != null) {
                    onResolutionRequired(pendingIntent)
                } else {
                    extractTokenIfScopeGranted(result)
                        .onSuccess { token -> onAuthorized(token) }
                        .onFailure { err ->
                            val badToken = result.accessToken
                            if (!badToken.isNullOrBlank()) {
                                clearCachedTokenAsync(activity, badToken)
                            }
                            onError(
                                err.localizedMessage ?: AppLanguageManager.tr(
                                    "Kebenaran Google Drive tidak diberikan.",
                                    "Google Drive permission was not granted."
                                )
                            )
                        }
                }
            }
            .addOnFailureListener { err ->
                // If hinting a specific account failed on this device, retry once with the generic picker
                if (cleanEmail != null) {
                    Log.w(TAG, "Drive auth with account hint failed (${err.message}); retrying without account hint")
                    requestDriveAuthorization(
                        activity = activity,
                        accountEmail = null,
                        onAuthorized = onAuthorized,
                        onResolutionRequired = onResolutionRequired,
                        onError = onError
                    )
                    return@addOnFailureListener
                }
                Log.e(TAG, "Google Drive authorization failed", err)
                onError(formatAuthorizationErrorMessage(err))
            }
    }

    private fun formatAuthorizationErrorMessage(err: Throwable): String {
        val apiCode = (err as? ApiException)?.statusCode
        val baseMsg = when (apiCode) {
            CommonStatusCodes.DEVELOPER_ERROR -> AppLanguageManager.tr(
                "Konfigurasi OAuth Android tidak sepadan (kod 10 / DEVELOPER_ERROR). Pastikan SHA-1 APK ini didaftarkan dan Google Drive API + skop drive.file diaktifkan pada projek gen-lang-client-0590271092.",
                "Android OAuth configuration mismatch (code 10 / DEVELOPER_ERROR). Ensure this APK's SHA-1 is registered and Google Drive API + drive.file scope are enabled on project gen-lang-client-0590271092."
            )
            CommonStatusCodes.CANCELED -> AppLanguageManager.tr(
                "Kebenaran Google Drive dibatalkan.",
                "Google Drive authorization cancelled."
            )
            CommonStatusCodes.NETWORK_ERROR -> AppLanguageManager.tr(
                "Ralat rangkaian semasa mengesahkan Google Drive.",
                "Network error while authorizing Google Drive."
            )
            else -> err.localizedMessage ?: AppLanguageManager.tr(
                "Gagal mengesahkan kebenaran Google Drive.",
                "Failed to authorize Google Drive access."
            )
        }
        return if (apiCode != null && apiCode != CommonStatusCodes.CANCELED && !baseMsg.contains("$apiCode")) {
            "$baseMsg ($apiCode)"
        } else {
            baseMsg
        }
    }

    suspend fun uploadApkToGoogleDrive(
        accessToken: String,
        apkInfo: InstalledApkInfo,
        onProgress: suspend (bytesUploaded: Long, totalBytes: Long) -> Unit
    ): Result<ApkDriveBackupState.Success> = withContext(Dispatchers.IO) {
        runCatching {
            require(accessToken.isNotBlank()) {
                AppLanguageManager.tr(
                    "Token Google Drive kosong.",
                    "Google Drive access token is empty."
                )
            }
            require(apkInfo.file.exists() && apkInfo.file.canRead() && apkInfo.sizeBytes > 0L) {
                AppLanguageManager.tr(
                    "Fail APK tidak sah atau tidak boleh dibaca.",
                    "APK file is invalid or unreadable."
                )
            }

            val folderId = findOrCreateBackupFolder(accessToken)
            val sessionUrl = initiateResumableUpload(
                accessToken = accessToken,
                apkInfo = apkInfo,
                folderId = folderId
            )

            if (!isTrustedGoogleDriveUploadUrl(sessionUrl)) {
                error(
                    AppLanguageManager.tr(
                        "URL sesi muat naik Google Drive tidak sah.",
                        "Invalid Google Drive upload session URL."
                    )
                )
            }

            uploadApkStreamToSession(
                sessionUrl = sessionUrl,
                apkInfo = apkInfo,
                onProgress = onProgress
            )
        }
    }

    private fun findOrCreateBackupFolder(accessToken: String): String? {
        val escapedName = BACKUP_FOLDER_NAME.replace("'", "\\'")
        val query = "name = '$escapedName' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val searchUrl = "https://www.googleapis.com/drive/v3/files?q=$encodedQuery&spaces=drive&fields=files(id,name)&pageSize=1"

        val searchConn = (URL(searchUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            val code = searchConn.responseCode
            val body = readResponseBody(searchConn, isError = code !in 200..299)
            if (code !in 200..299) {
                throwDriveHttpException(code, body)
            }
            val files = JSONObject(body).optJSONArray("files")
            if (files != null && files.length() > 0) {
                val existingId = files.getJSONObject(0).optString("id")
                if (existingId.isNotBlank()) return existingId
            }
        } finally {
            searchConn.disconnect()
        }

        val createConn = (URL("https://www.googleapis.com/drive/v3/files?fields=id").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        return try {
            val payload = JSONObject()
                .put("name", BACKUP_FOLDER_NAME)
                .put("mimeType", "application/vnd.google-apps.folder")
                .toString()
            createConn.outputStream.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
            }
            val code = createConn.responseCode
            val body = readResponseBody(createConn, isError = code !in 200..299)
            if (code !in 200..299) {
                throwDriveHttpException(code, body)
            }
            JSONObject(body).optString("id").takeIf { it.isNotBlank() }
        } finally {
            createConn.disconnect()
        }
    }

    private fun initiateResumableUpload(
        accessToken: String,
        apkInfo: InstalledApkInfo,
        folderId: String?
    ): String {
        val initUrl = "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id,name,webViewLink,size"
        val conn = (URL(initUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("X-Upload-Content-Type", "application/vnd.android.package-archive")
            setRequestProperty("X-Upload-Content-Length", apkInfo.sizeBytes.toString())
        }
        return try {
            val metadata = JSONObject()
                .put("name", apkInfo.fileName)
                .put("mimeType", "application/vnd.android.package-archive")
                .put(
                    "description",
                    "ALKITAB by raxx v${apkInfo.versionName} (Build ${apkInfo.versionCode}) APK backup"
                )
            if (!folderId.isNullOrBlank()) {
                metadata.put("parents", JSONArray().put(folderId))
            }
            conn.outputStream.use { out ->
                out.write(metadata.toString().toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = readResponseBody(conn, isError = true)
                throwDriveHttpException(code, errBody)
            }
            conn.getHeaderField("Location")?.takeIf { it.isNotBlank() }
                ?: error(
                    AppLanguageManager.tr(
                        "Pelayan Google Drive tidak memulangkan lokasi muat naik.",
                        "Google Drive did not return an upload location URL."
                    )
                )
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun uploadApkStreamToSession(
        sessionUrl: String,
        apkInfo: InstalledApkInfo,
        onProgress: suspend (Long, Long) -> Unit
    ): ApkDriveBackupState.Success {
        val conn = (URL(sessionUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 120_000
            setFixedLengthStreamingMode(apkInfo.sizeBytes)
            setRequestProperty("Content-Type", "application/vnd.android.package-archive")
        }
        return try {
            val total = apkInfo.sizeBytes
            var uploaded = 0L
            var lastReported = 0L
            val buffer = ByteArray(64 * 1024)

            FileInputStream(apkInfo.file).use { input ->
                conn.outputStream.use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        uploaded += read
                        if (uploaded - lastReported >= 128 * 1024 || uploaded >= total) {
                            lastReported = uploaded
                            withContext(Dispatchers.Main) {
                                onProgress(uploaded, total)
                            }
                        }
                    }
                    output.flush()
                }
            }

            val code = conn.responseCode
            val body = readResponseBody(conn, isError = code !in 200..299)
            if (code !in 200..299) {
                throwDriveHttpException(code, body)
            }

            val json = JSONObject(body)
            val fileId = json.optString("id")
            val uploadedName = json.optString("name").ifBlank { apkInfo.fileName }
            val webViewLink = json.optString("webViewLink").takeIf {
                it.startsWith("https://", ignoreCase = true)
            } ?: fileId.takeIf { it.isNotBlank() }?.let { "https://drive.google.com/file/d/$it/view" }

            ApkDriveBackupState.Success(
                fileId = fileId,
                fileName = uploadedName,
                sizeBytes = json.optLong("size", total),
                webViewLink = webViewLink,
                folderName = BACKUP_FOLDER_NAME,
                completedAtMillis = System.currentTimeMillis()
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun readResponseBody(conn: HttpURLConnection, isError: Boolean): String {
        val stream = if (isError) conn.errorStream ?: conn.inputStream else conn.inputStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }

    private fun throwDriveHttpException(code: Int, body: String): Nothing {
        val info = parseDriveHttpError(code, body)
        Log.e(TAG, "Drive API error HTTP ${info.code} reason=${info.reason} message=${info.apiMessage}")
        throw DriveHttpException(info)
    }
}
