package com.example.data

import com.example.ui.i18n.AppLanguageManager
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal const val ACTIVE_USERS_DRIVE_FOLDER_NAME = "ALKITAB by raxx Active Users"
internal const val ACTIVE_USERS_DRIVE_FILE_NAME = "active-users-latest.json"

internal const val WINDOW_24H_MILLIS = 24L * 60L * 60L * 1000L
internal const val WINDOW_7D_MILLIS = 7L * WINDOW_24H_MILLIS
internal const val WINDOW_30D_MILLIS = 30L * WINDOW_24H_MILLIS

data class ActiveUserEntry(
    val uid: String,
    val displayName: String,
    val email: String,
    val lastActiveMillis: Long,
    val isActive24h: Boolean,
    val isActive7d: Boolean,
    val isActive30d: Boolean
)

data class ActiveUsersSummary(
    val totalUsers: Int = 0,
    val active24hCount: Int = 0,
    val active7dCount: Int = 0,
    val active30dCount: Int = 0,
    val users: List<ActiveUserEntry> = emptyList(),
    val checkedAtMillis: Long = System.currentTimeMillis()
)

sealed interface ActiveUsersCheckState {
    data object Idle : ActiveUsersCheckState
    data object Loading : ActiveUsersCheckState
    data class Success(val summary: ActiveUsersSummary) : ActiveUsersCheckState
    data class Error(val message: String) : ActiveUsersCheckState
}

sealed interface ActiveUsersDriveSyncState {
    data object Idle : ActiveUsersDriveSyncState
    data object Authorizing : ActiveUsersDriveSyncState
    data object Uploading : ActiveUsersDriveSyncState
    data class Success(
        val fileId: String,
        val fileName: String,
        val folderName: String,
        val webViewLink: String?,
        val totalUsers: Int,
        val active24hCount: Int,
        val syncedAtMillis: Long
    ) : ActiveUsersDriveSyncState

    data class Error(val message: String) : ActiveUsersDriveSyncState
}

internal fun resolveLastActiveMillis(profile: UserProfile): Long {
    val ts: Timestamp? = profile.lastLoginAt ?: profile.updatedAt ?: profile.createdAt
    return ts?.toDate()?.time ?: 0L
}

/**
 * Summarizes Google-signed-in user profiles only (excludes guest sessions).
 */
internal fun summarizeActiveUsers(
    profiles: List<UserProfile>,
    nowMillis: Long = System.currentTimeMillis()
): ActiveUsersSummary {
    val googleUsers = profiles.filter { profile ->
        profile.id.isNotBlank() && profile.email.trim().isNotBlank()
    }
    var active24h = 0
    var active7d = 0
    var active30d = 0

    val entries = googleUsers.map { profile ->
        val lastMillis = resolveLastActiveMillis(profile)
        val ageMillis = if (lastMillis > 0L) (nowMillis - lastMillis).coerceAtLeast(0L) else Long.MAX_VALUE
        val in24h = ageMillis <= WINDOW_24H_MILLIS
        val in7d = ageMillis <= WINDOW_7D_MILLIS
        val in30d = ageMillis <= WINDOW_30D_MILLIS
        if (in24h) active24h++
        if (in7d) active7d++
        if (in30d) active30d++

        ActiveUserEntry(
            uid = profile.id,
            displayName = profile.displayName.trim().ifBlank {
                profile.email.trim().substringBefore("@").ifBlank { "ALKITAB by raxx User" }
            },
            email = profile.email.trim(),
            lastActiveMillis = lastMillis,
            isActive24h = in24h,
            isActive7d = in7d,
            isActive30d = in30d
        )
    }.sortedWith(
        compareByDescending<ActiveUserEntry> { it.lastActiveMillis }
            .thenBy { it.displayName.lowercase(Locale.ROOT) }
    )

    return ActiveUsersSummary(
        totalUsers = entries.size,
        active24hCount = active24h,
        active7dCount = active7d,
        active30dCount = active30d,
        users = entries,
        checkedAtMillis = nowMillis
    )
}

internal fun formatRelativeActiveTime(
    lastActiveMillis: Long,
    nowMillis: Long = System.currentTimeMillis()
): String {
    if (lastActiveMillis <= 0L) {
        return AppLanguageManager.tr("Belum diketahui", "Unknown")
    }
    val diff = (nowMillis - lastActiveMillis).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = diff / 3_600_000L
    val days = diff / WINDOW_24H_MILLIS
    return when {
        minutes < 2L -> AppLanguageManager.tr("Baru sahaja", "Just now")
        minutes < 60L -> AppLanguageManager.tr("${minutes}m lalu", "${minutes}m ago")
        hours < 24L -> AppLanguageManager.tr("${hours}j lalu", "${hours}h ago")
        days < 30L -> AppLanguageManager.tr("${days}h lalu", "${days}d ago")
        else -> {
            val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
            fmt.format(Date(lastActiveMillis))
        }
    }
}

internal fun buildActiveUsersReportJson(summary: ActiveUsersSummary): String {
    val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val usersArray = JSONArray()
    summary.users.forEach { user ->
        usersArray.put(
            JSONObject()
                .put("uid", user.uid)
                .put("displayName", user.displayName)
                .put("email", user.email)
                .put(
                    "lastActiveAt",
                    if (user.lastActiveMillis > 0L) isoFormat.format(Date(user.lastActiveMillis)) else JSONObject.NULL
                )
                .put("active24h", user.isActive24h)
                .put("active7d", user.isActive7d)
                .put("active30d", user.isActive30d)
        )
    }

    return JSONObject()
        .put("app", "ALKITAB by raxx")
        .put("checkedAt", isoFormat.format(Date(summary.checkedAtMillis)))
        .put("googleSignedInOnly", true)
        .put("totalGoogleUsers", summary.totalUsers)
        .put("active24hCount", summary.active24hCount)
        .put("active7dCount", summary.active7dCount)
        .put("active30dCount", summary.active30dCount)
        .put("users", usersArray)
        .toString(2)
}

object ActiveUsersDriveReporter {

    suspend fun uploadReportToGoogleDrive(
        accessToken: String,
        summary: ActiveUsersSummary
    ): Result<ActiveUsersDriveSyncState.Success> = withContext(Dispatchers.IO) {
        runCatching {
            require(accessToken.isNotBlank()) {
                AppLanguageManager.tr(
                    "Token Google Drive kosong.",
                    "Google Drive access token is empty."
                )
            }
            val jsonBody = buildActiveUsersReportJson(summary)
            val folderId = findOrCreateFolder(accessToken, ACTIVE_USERS_DRIVE_FOLDER_NAME)
            val existingFileId = findExistingReportFile(accessToken, folderId)
            val description = "Total Google Users: ${summary.totalUsers} | Active 24h: ${summary.active24hCount} | Active 7d: ${summary.active7dCount} | Active 30d: ${summary.active30dCount}"

            val uploadedJson = if (!existingFileId.isNullOrBlank()) {
                updateExistingFile(
                    accessToken = accessToken,
                    fileId = existingFileId,
                    jsonBody = jsonBody,
                    description = description
                )
            } else {
                createMultipartJsonFile(
                    accessToken = accessToken,
                    folderId = folderId,
                    jsonBody = jsonBody,
                    description = description
                )
            }

            val fileId = uploadedJson.optString("id").ifBlank { existingFileId.orEmpty() }
            val webViewLink = uploadedJson.optString("webViewLink").takeIf {
                it.startsWith("https://", ignoreCase = true)
            } ?: fileId.takeIf { it.isNotBlank() }?.let { "https://drive.google.com/file/d/$it/view" }

            ActiveUsersDriveSyncState.Success(
                fileId = fileId,
                fileName = uploadedJson.optString("name").ifBlank { ACTIVE_USERS_DRIVE_FILE_NAME },
                folderName = ACTIVE_USERS_DRIVE_FOLDER_NAME,
                webViewLink = webViewLink,
                totalUsers = summary.totalUsers,
                active24hCount = summary.active24hCount,
                syncedAtMillis = System.currentTimeMillis()
            )
        }
    }

    private fun findOrCreateFolder(accessToken: String, folderName: String): String? {
        val escaped = folderName.replace("'", "\\'")
        val query = "name = '$escaped' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val encoded = URLEncoder.encode(query, "UTF-8")
        val searchUrl = "https://www.googleapis.com/drive/v3/files?q=$encoded&spaces=drive&fields=files(id,name)&pageSize=1"

        val searchConn = (URL(searchUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            val code = searchConn.responseCode
            val body = readBody(searchConn, code !in 200..299)
            if (code !in 200..299) throw DriveHttpException(parseDriveHttpError(code, body))
            val files = JSONObject(body).optJSONArray("files")
            if (files != null && files.length() > 0) {
                val id = files.getJSONObject(0).optString("id")
                if (id.isNotBlank()) return id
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
                .put("name", folderName)
                .put("mimeType", "application/vnd.google-apps.folder")
                .toString()
            createConn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = createConn.responseCode
            val body = readBody(createConn, code !in 200..299)
            if (code !in 200..299) throw DriveHttpException(parseDriveHttpError(code, body))
            JSONObject(body).optString("id").takeIf { it.isNotBlank() }
        } finally {
            createConn.disconnect()
        }
    }

    private fun findExistingReportFile(accessToken: String, folderId: String?): String? {
        val escapedName = ACTIVE_USERS_DRIVE_FILE_NAME.replace("'", "\\'")
        val parentClause = if (!folderId.isNullOrBlank()) " and '$folderId' in parents" else ""
        val query = "name = '$escapedName'$parentClause and trashed = false"
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?q=$encoded&spaces=drive&fields=files(id,name)&pageSize=1"

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        return try {
            val code = conn.responseCode
            val body = readBody(conn, code !in 200..299)
            if (code !in 200..299) throw DriveHttpException(parseDriveHttpError(code, body))
            val files = JSONObject(body).optJSONArray("files")
            if (files != null && files.length() > 0) {
                files.getJSONObject(0).optString("id").takeIf { it.isNotBlank() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun updateExistingFile(
        accessToken: String,
        fileId: String,
        jsonBody: String,
        description: String
    ): JSONObject {
        val url = "https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=multipart&fields=id,name,webViewLink"
        return sendMultipartRequest(
            url = url,
            method = "PATCH",
            accessToken = accessToken,
            metadata = JSONObject()
                .put("name", ACTIVE_USERS_DRIVE_FILE_NAME)
                .put("description", description),
            jsonBody = jsonBody
        )
    }

    private fun createMultipartJsonFile(
        accessToken: String,
        folderId: String?,
        jsonBody: String,
        description: String
    ): JSONObject {
        val url = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,webViewLink"
        val metadata = JSONObject()
            .put("name", ACTIVE_USERS_DRIVE_FILE_NAME)
            .put("mimeType", "application/json")
            .put("description", description)
        if (!folderId.isNullOrBlank()) {
            metadata.put("parents", JSONArray().put(folderId))
        }
        return sendMultipartRequest(
            url = url,
            method = "POST",
            accessToken = accessToken,
            metadata = metadata,
            jsonBody = jsonBody
        )
    }

    private fun sendMultipartRequest(
        url: String,
        method: String,
        accessToken: String,
        metadata: JSONObject,
        jsonBody: String
    ): JSONObject {
        val boundary = "alkitab_active_users_${System.currentTimeMillis()}"
        val multipartPayload = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata.toString())
            append("\r\n--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(jsonBody)
            append("\r\n--$boundary--\r\n")
        }.toByteArray(Charsets.UTF_8)

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        }
        return try {
            conn.outputStream.use { it.write(multipartPayload) }
            val code = conn.responseCode
            val body = readBody(conn, code !in 200..299)
            if (code !in 200..299) throw DriveHttpException(parseDriveHttpError(code, body))
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    private fun readBody(conn: HttpURLConnection, isError: Boolean): String {
        val stream = if (isError) conn.errorStream ?: conn.inputStream else conn.inputStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }
}
