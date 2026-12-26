package com.example.data

import com.example.ui.i18n.AppLanguageManager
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

internal const val BIBLE_DRIVE_BACKUP_FOLDER_NAME = "ALKITAB by raxx Bible Backups"
internal const val BIBLE_DRIVE_BACKUP_FILE_NAME = "alkitab-bible-backup-latest.json"
private const val BIBLE_BACKUP_SCHEMA_VERSION = 2

data class BibleDriveBackupPayload(
    val bookmarks: List<SavedBibleVerse>,
    val highlights: List<BibleVerseHighlight>,
    val notes: List<BibleVerseNote> = emptyList(),
    val exportedAtMillis: Long,
    val ownerEmail: String? = null
)

sealed interface BibleDriveBackupState {
    data object Idle : BibleDriveBackupState
    data object Authorizing : BibleDriveBackupState
    data object Uploading : BibleDriveBackupState
    data class Success(
        val fileId: String,
        val fileName: String,
        val folderName: String,
        val webViewLink: String?,
        val bookmarkCount: Int,
        val highlightCount: Int,
        val noteCount: Int = 0,
        val syncedAtMillis: Long
    ) : BibleDriveBackupState

    data class Error(val message: String) : BibleDriveBackupState
}

sealed interface BibleDriveRestoreState {
    data object Idle : BibleDriveRestoreState
    data object Authorizing : BibleDriveRestoreState
    data object Restoring : BibleDriveRestoreState
    data class Success(
        val bookmarkCount: Int,
        val highlightCount: Int,
        val noteCount: Int = 0,
        val restoredAtMillis: Long
    ) : BibleDriveRestoreState

    data class Error(val message: String) : BibleDriveRestoreState
}

internal fun mergeBibleBookmarks(
    primary: List<SavedBibleVerse>,
    secondary: List<SavedBibleVerse>,
    maxCount: Int = BibleVerseRepository.MAX_SAVED_VERSES
): List<SavedBibleVerse> {
    val byId = LinkedHashMap<String, SavedBibleVerse>()
    (primary + secondary).forEach { candidate ->
        val cleanId = BibleVerseRepository.buildVerseId(
            candidate.translationCode,
            candidate.usfmBook,
            candidate.chapter,
            candidate.verseNumber
        )
        val normalized = candidate.copy(
            id = cleanId,
            usfmBook = candidate.usfmBook.trim().uppercase(Locale.ROOT),
            translationCode = BibleTranslation.fromCode(candidate.translationCode).code,
            chapter = candidate.chapter.coerceIn(1, 200),
            verseNumber = candidate.verseNumber.coerceIn(1, 200),
            reference = candidate.reference.trim().take(120),
            text = candidate.text.trim().take(4000),
            savedAtMillis = candidate.savedAtMillis.coerceIn(0L, 9_999_999_999_999L)
        )
        if (normalized.usfmBook.length < 2 || normalized.text.isBlank() || normalized.reference.isBlank()) {
            return@forEach
        }
        val existing = byId[cleanId]
        if (existing == null || normalized.savedAtMillis > existing.savedAtMillis) {
            byId[cleanId] = normalized
        }
    }
    return byId.values
        .sortedByDescending { it.savedAtMillis }
        .take(maxCount)
}

internal fun mergeBibleHighlights(
    primary: List<BibleVerseHighlight>,
    secondary: List<BibleVerseHighlight>,
    maxCount: Int = BibleVerseRepository.MAX_HIGHLIGHTED_VERSES
): List<BibleVerseHighlight> {
    val byId = LinkedHashMap<String, BibleVerseHighlight>()
    (primary + secondary).forEach { candidate ->
        val colorCode = BibleHighlightColor.normalizeColorCode(candidate.colorCode) ?: return@forEach
        val cleanId = BibleVerseRepository.buildVerseId(
            candidate.translationCode,
            candidate.usfmBook,
            candidate.chapter,
            candidate.verseNumber
        )
        val normalized = candidate.copy(
            id = cleanId,
            usfmBook = candidate.usfmBook.trim().uppercase(Locale.ROOT),
            translationCode = BibleTranslation.fromCode(candidate.translationCode).code,
            chapter = candidate.chapter.coerceIn(1, 200),
            verseNumber = candidate.verseNumber.coerceIn(1, 200),
            reference = candidate.reference.trim().take(120),
            text = candidate.text.trim().take(4000),
            colorCode = colorCode,
            updatedAtMillis = candidate.updatedAtMillis.coerceIn(0L, 9_999_999_999_999L)
        )
        if (normalized.usfmBook.length < 2 || normalized.text.isBlank() || normalized.reference.isBlank()) {
            return@forEach
        }
        val existing = byId[cleanId]
        if (existing == null || normalized.updatedAtMillis > existing.updatedAtMillis) {
            byId[cleanId] = normalized
        }
    }
    return byId.values
        .sortedByDescending { it.updatedAtMillis }
        .take(maxCount)
}

internal fun mergeBibleNotes(
    primary: List<BibleVerseNote>,
    secondary: List<BibleVerseNote>,
    maxCount: Int = BibleVerseRepository.MAX_VERSE_NOTES
): List<BibleVerseNote> {
    val byId = LinkedHashMap<String, BibleVerseNote>()
    (primary + secondary).forEach { candidate ->
        val cleanNote = candidate.noteText.trim().take(BibleVerseRepository.MAX_NOTE_TEXT_CHARS)
        if (cleanNote.isBlank()) return@forEach
        val cleanId = BibleVerseRepository.buildVerseId(
            candidate.translationCode,
            candidate.usfmBook,
            candidate.chapter,
            candidate.verseNumber
        )
        val normalized = candidate.copy(
            id = cleanId,
            usfmBook = candidate.usfmBook.trim().uppercase(Locale.ROOT),
            translationCode = BibleTranslation.fromCode(candidate.translationCode).code,
            chapter = candidate.chapter.coerceIn(1, 200),
            verseNumber = candidate.verseNumber.coerceIn(1, 200),
            reference = candidate.reference.trim().take(120),
            text = candidate.text.trim().take(4000),
            noteText = cleanNote,
            updatedAtMillis = candidate.updatedAtMillis.coerceIn(0L, 9_999_999_999_999L)
        )
        if (normalized.usfmBook.length < 2 || normalized.text.isBlank() || normalized.reference.isBlank()) {
            return@forEach
        }
        val existing = byId[cleanId]
        if (existing == null || normalized.updatedAtMillis > existing.updatedAtMillis) {
            byId[cleanId] = normalized
        }
    }
    return byId.values
        .sortedByDescending { it.updatedAtMillis }
        .take(maxCount)
}

internal fun buildBibleBackupJson(
    bookmarks: List<SavedBibleVerse>,
    highlights: List<BibleVerseHighlight>,
    notes: List<BibleVerseNote> = emptyList(),
    exportedAtMillis: Long = System.currentTimeMillis(),
    ownerEmail: String? = null
): String {
    val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val bookmarksArr = JSONArray()
    bookmarks.forEach { item ->
        bookmarksArr.put(
            JSONObject()
                .put("id", item.id)
                .put("usfmBook", item.usfmBook.trim().uppercase(Locale.ROOT))
                .put("chapter", item.chapter)
                .put("verseNumber", item.verseNumber)
                .put("reference", item.reference.trim())
                .put("text", item.text.trim())
                .put("translationCode", item.translationCode.trim().uppercase(Locale.ROOT))
                .put("savedAtMillis", item.savedAtMillis)
        )
    }

    val highlightsArr = JSONArray()
    highlights.forEach { item ->
        val validColor = BibleHighlightColor.normalizeColorCode(item.colorCode) ?: return@forEach
        highlightsArr.put(
            JSONObject()
                .put("id", item.id)
                .put("usfmBook", item.usfmBook.trim().uppercase(Locale.ROOT))
                .put("chapter", item.chapter)
                .put("verseNumber", item.verseNumber)
                .put("reference", item.reference.trim())
                .put("text", item.text.trim())
                .put("translationCode", item.translationCode.trim().uppercase(Locale.ROOT))
                .put("colorCode", validColor)
                .put("updatedAtMillis", item.updatedAtMillis)
        )
    }

    val notesArr = JSONArray()
    notes.forEach { item ->
        val cleanNote = item.noteText.trim().take(BibleVerseRepository.MAX_NOTE_TEXT_CHARS)
        if (cleanNote.isBlank()) return@forEach
        notesArr.put(
            JSONObject()
                .put("id", item.id)
                .put("usfmBook", item.usfmBook.trim().uppercase(Locale.ROOT))
                .put("chapter", item.chapter)
                .put("verseNumber", item.verseNumber)
                .put("reference", item.reference.trim())
                .put("text", item.text.trim())
                .put("translationCode", item.translationCode.trim().uppercase(Locale.ROOT))
                .put("noteText", cleanNote)
                .put("updatedAtMillis", item.updatedAtMillis)
        )
    }

    val obj = JSONObject()
        .put("app", "ALKITAB by raxx")
        .put("schemaVersion", BIBLE_BACKUP_SCHEMA_VERSION)
        .put("exportedAtMillis", exportedAtMillis)
        .put("exportedAt", isoFormat.format(Date(exportedAtMillis)))
        .put("bookmarkCount", bookmarksArr.length())
        .put("highlightCount", highlightsArr.length())
        .put("noteCount", notesArr.length())
        .put("bookmarks", bookmarksArr)
        .put("highlights", highlightsArr)
        .put("notes", notesArr)
    if (!ownerEmail.isNullOrBlank()) {
        obj.put("ownerEmail", ownerEmail.trim().take(160))
    }
    return obj.toString(2)
}

internal fun parseBibleBackupJson(rawJson: String): Result<BibleDriveBackupPayload> = runCatching {
    require(rawJson.isNotBlank()) {
        AppLanguageManager.tr("Fail sandaran kosong.", "Backup file is empty.")
    }
    val root = JSONObject(rawJson)
    val bookmarksArr = root.optJSONArray("bookmarks") ?: JSONArray()
    val highlightsArr = root.optJSONArray("highlights") ?: JSONArray()
    val notesArr = root.optJSONArray("notes") ?: JSONArray()

    val parsedBookmarks = mutableListOf<SavedBibleVerse>()
    for (i in 0 until bookmarksArr.length()) {
        val obj = bookmarksArr.optJSONObject(i) ?: continue
        val usfmBook = obj.optString("usfmBook").trim().uppercase(Locale.ROOT)
        val chapter = obj.optInt("chapter", 0)
        val verseNumber = obj.optInt("verseNumber", 0)
        val reference = obj.optString("reference").trim()
        val text = obj.optString("text").trim()
        val translationCode = obj.optString("translationCode").trim().uppercase(Locale.ROOT)
            .ifBlank { BibleTranslation.DEFAULT.code }
        val savedAtMillis = obj.optLong("savedAtMillis", 0L).coerceIn(0L, 9_999_999_999_999L)
        if (usfmBook.length !in 2..10 || chapter !in 1..200 || verseNumber !in 1..200 ||
            reference.isBlank() || text.isBlank()
        ) {
            continue
        }
        val cleanTranslation = BibleTranslation.fromCode(translationCode).code
        parsedBookmarks.add(
            SavedBibleVerse(
                id = BibleVerseRepository.buildVerseId(cleanTranslation, usfmBook, chapter, verseNumber),
                usfmBook = usfmBook,
                chapter = chapter,
                verseNumber = verseNumber,
                reference = reference.take(120),
                text = text.take(4000),
                translationCode = cleanTranslation,
                savedAtMillis = savedAtMillis
            )
        )
    }

    val parsedHighlights = mutableListOf<BibleVerseHighlight>()
    for (i in 0 until highlightsArr.length()) {
        val obj = highlightsArr.optJSONObject(i) ?: continue
        val usfmBook = obj.optString("usfmBook").trim().uppercase(Locale.ROOT)
        val chapter = obj.optInt("chapter", 0)
        val verseNumber = obj.optInt("verseNumber", 0)
        val reference = obj.optString("reference").trim()
        val text = obj.optString("text").trim()
        val translationCode = obj.optString("translationCode").trim().uppercase(Locale.ROOT)
            .ifBlank { BibleTranslation.DEFAULT.code }
        val colorCode = BibleHighlightColor.normalizeColorCode(obj.optString("colorCode")) ?: continue
        val updatedAtMillis = obj.optLong("updatedAtMillis", 0L).coerceIn(0L, 9_999_999_999_999L)
        if (usfmBook.length !in 2..10 || chapter !in 1..200 || verseNumber !in 1..200 ||
            reference.isBlank() || text.isBlank()
        ) {
            continue
        }
        val cleanTranslation = BibleTranslation.fromCode(translationCode).code
        parsedHighlights.add(
            BibleVerseHighlight(
                id = BibleVerseRepository.buildVerseId(cleanTranslation, usfmBook, chapter, verseNumber),
                usfmBook = usfmBook,
                chapter = chapter,
                verseNumber = verseNumber,
                reference = reference.take(120),
                text = text.take(4000),
                translationCode = cleanTranslation,
                colorCode = colorCode,
                updatedAtMillis = updatedAtMillis
            )
        )
    }

    val parsedNotes = mutableListOf<BibleVerseNote>()
    for (i in 0 until notesArr.length()) {
        val obj = notesArr.optJSONObject(i) ?: continue
        val usfmBook = obj.optString("usfmBook").trim().uppercase(Locale.ROOT)
        val chapter = obj.optInt("chapter", 0)
        val verseNumber = obj.optInt("verseNumber", 0)
        val reference = obj.optString("reference").trim()
        val text = obj.optString("text").trim()
        val noteText = obj.optString("noteText").trim()
        val translationCode = obj.optString("translationCode").trim().uppercase(Locale.ROOT)
            .ifBlank { BibleTranslation.DEFAULT.code }
        val updatedAtMillis = obj.optLong("updatedAtMillis", 0L).coerceIn(0L, 9_999_999_999_999L)
        if (usfmBook.length !in 2..10 || chapter !in 1..200 || verseNumber !in 1..200 ||
            reference.isBlank() || text.isBlank() || noteText.isBlank()
        ) {
            continue
        }
        val cleanTranslation = BibleTranslation.fromCode(translationCode).code
        parsedNotes.add(
            BibleVerseNote(
                id = BibleVerseRepository.buildVerseId(cleanTranslation, usfmBook, chapter, verseNumber),
                usfmBook = usfmBook,
                chapter = chapter,
                verseNumber = verseNumber,
                reference = reference.take(120),
                text = text.take(4000),
                translationCode = cleanTranslation,
                noteText = noteText.take(BibleVerseRepository.MAX_NOTE_TEXT_CHARS),
                updatedAtMillis = updatedAtMillis
            )
        )
    }

    BibleDriveBackupPayload(
        bookmarks = mergeBibleBookmarks(parsedBookmarks, emptyList()),
        highlights = mergeBibleHighlights(parsedHighlights, emptyList()),
        notes = mergeBibleNotes(parsedNotes, emptyList()),
        exportedAtMillis = root.optLong("exportedAtMillis", 0L),
        ownerEmail = root.optString("ownerEmail").trim().takeIf { it.isNotBlank() }
    )
}

object BibleDriveBackupManager {

    suspend fun uploadBackupToGoogleDrive(
        accessToken: String,
        bookmarks: List<SavedBibleVerse>,
        highlights: List<BibleVerseHighlight>,
        notes: List<BibleVerseNote> = emptyList(),
        accountEmail: String? = null
    ): Result<BibleDriveBackupState.Success> = withContext(Dispatchers.IO) {
        runCatching {
            require(accessToken.isNotBlank()) {
                AppLanguageManager.tr(
                    "Token Google Drive kosong.",
                    "Google Drive access token is empty."
                )
            }
            val now = System.currentTimeMillis()
            val cleanBookmarks = mergeBibleBookmarks(bookmarks, emptyList())
            val cleanHighlights = mergeBibleHighlights(highlights, emptyList())
            val cleanNotes = mergeBibleNotes(notes, emptyList())
            val jsonBody = buildBibleBackupJson(
                bookmarks = cleanBookmarks,
                highlights = cleanHighlights,
                notes = cleanNotes,
                exportedAtMillis = now,
                ownerEmail = accountEmail
            )
            val folderId = findOrCreateFolder(accessToken, BIBLE_DRIVE_BACKUP_FOLDER_NAME, accountEmail)
            val existingFileId = findExistingBackupFile(accessToken, folderId, accountEmail)
            val description = "ALKITAB by raxx Bible Backup | Bookmarks: ${cleanBookmarks.size} | Highlights: ${cleanHighlights.size} | Notes: ${cleanNotes.size}"

            val uploadedJson = if (!existingFileId.isNullOrBlank()) {
                updateExistingFile(
                    accessToken = accessToken,
                    fileId = existingFileId,
                    jsonBody = jsonBody,
                    description = description,
                    accountEmail = accountEmail
                )
            } else {
                createMultipartJsonFile(
                    accessToken = accessToken,
                    folderId = folderId,
                    jsonBody = jsonBody,
                    description = description,
                    accountEmail = accountEmail
                )
            }

            val fileId = uploadedJson.optString("id").ifBlank { existingFileId.orEmpty() }
            val webViewLink = uploadedJson.optString("webViewLink").takeIf {
                it.startsWith("https://", ignoreCase = true)
            } ?: fileId.takeIf { it.isNotBlank() }?.let { "https://drive.google.com/file/d/$it/view" }

            BibleDriveBackupState.Success(
                fileId = fileId,
                fileName = uploadedJson.optString("name").ifBlank { BIBLE_DRIVE_BACKUP_FILE_NAME },
                folderName = BIBLE_DRIVE_BACKUP_FOLDER_NAME,
                webViewLink = webViewLink,
                bookmarkCount = cleanBookmarks.size,
                highlightCount = cleanHighlights.size,
                noteCount = cleanNotes.size,
                syncedAtMillis = now
            )
        }
    }

    suspend fun restoreBackupFromGoogleDrive(
        accessToken: String,
        accountEmail: String? = null
    ): Result<BibleDriveBackupPayload> = withContext(Dispatchers.IO) {
        runCatching {
            require(accessToken.isNotBlank()) {
                AppLanguageManager.tr(
                    "Token Google Drive kosong.",
                    "Google Drive access token is empty."
                )
            }
            val folderId = findFolder(accessToken, BIBLE_DRIVE_BACKUP_FOLDER_NAME, accountEmail)
            val fileId = findExistingBackupFile(accessToken, folderId, accountEmail)
                ?: if (!folderId.isNullOrBlank()) findExistingBackupFile(accessToken, null, accountEmail) else null
            if (fileId.isNullOrBlank()) {
                throw IllegalStateException(
                    AppLanguageManager.tr(
                        "Tiada fail sandaran Alkitab ditemui di Google Drive anda lagi. Sila sandarkan terlebih dahulu.",
                        "No Bible backup file was found in your Google Drive yet. Please back up first."
                    )
                )
            }
            val rawJson = downloadFileContent(accessToken, fileId, accountEmail)
            parseBibleBackupJson(rawJson).getOrThrow()
        }
    }

    private fun findFolder(accessToken: String, folderName: String, accountEmail: String?): String? {
        val escaped = folderName.replace("'", "\\'")
        val query = "name = '$escaped' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val encoded = URLEncoder.encode(query, "UTF-8")
        val searchUrl = "https://www.googleapis.com/drive/v3/files?q=$encoded&spaces=drive&fields=files(id,name)&pageSize=1"

        val conn = (URL(searchUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        return try {
            val code = conn.responseCode
            val body = readBody(conn, code !in 200..299)
            if (code !in 200..299) throw DriveHttpException(parseDriveHttpError(code, body, accountEmail))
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

    private fun findOrCreateFolder(accessToken: String, folderName: String, accountEmail: String?): String? {
        findFolder(accessToken, folderName, accountEmail)?.let { return it }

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
            if (code !in 200..299) throw DriveHttpException(parseDriveHttpError(code, body, accountEmail))
            JSONObject(body).optString("id").takeIf { it.isNotBlank() }
        } finally {
            createConn.disconnect()
        }
    }

    private fun findExistingBackupFile(accessToken: String, folderId: String?, accountEmail: String?): String? {
        val escapedName = BIBLE_DRIVE_BACKUP_FILE_NAME.replace("'", "\\'")
        val parentClause = if (!folderId.isNullOrBlank()) " and '$folderId' in parents" else ""
        val query = "name = '$escapedName'$parentClause and trashed = false"
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?q=$encoded&spaces=drive&fields=files(id,name,modifiedTime)&orderBy=modifiedTime%20desc&pageSize=1"

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        return try {
            val code = conn.responseCode
            val body = readBody(conn, code !in 200..299)
            if (code !in 200..299) throw DriveHttpException(parseDriveHttpError(code, body, accountEmail))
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

    private fun downloadFileContent(accessToken: String, fileId: String, accountEmail: String?): String {
        val encodedId = URLEncoder.encode(fileId, "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files/$encodedId?alt=media"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        return try {
            val code = conn.responseCode
            val body = readBody(conn, code !in 200..299)
            if (code !in 200..299) throw DriveHttpException(parseDriveHttpError(code, body, accountEmail))
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun updateExistingFile(
        accessToken: String,
        fileId: String,
        jsonBody: String,
        description: String,
        accountEmail: String?
    ): JSONObject {
        val url = "https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=multipart&fields=id,name,webViewLink"
        return sendMultipartRequest(
            url = url,
            method = "PATCH",
            accessToken = accessToken,
            metadata = JSONObject()
                .put("name", BIBLE_DRIVE_BACKUP_FILE_NAME)
                .put("description", description),
            jsonBody = jsonBody,
            accountEmail = accountEmail
        )
    }

    private fun createMultipartJsonFile(
        accessToken: String,
        folderId: String?,
        jsonBody: String,
        description: String,
        accountEmail: String?
    ): JSONObject {
        val url = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,webViewLink"
        val metadata = JSONObject()
            .put("name", BIBLE_DRIVE_BACKUP_FILE_NAME)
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
            jsonBody = jsonBody,
            accountEmail = accountEmail
        )
    }

    private fun sendMultipartRequest(
        url: String,
        method: String,
        accessToken: String,
        metadata: JSONObject,
        jsonBody: String,
        accountEmail: String?
    ): JSONObject {
        val boundary = "alkitab_bible_backup_${System.currentTimeMillis()}"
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
            if (code !in 200..299) throw DriveHttpException(parseDriveHttpError(code, body, accountEmail))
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
