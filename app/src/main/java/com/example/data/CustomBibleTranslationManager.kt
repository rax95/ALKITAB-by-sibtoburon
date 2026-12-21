package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.annotation.Keep
import androidx.core.content.edit
import com.example.ui.i18n.AppLanguageManager
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

private const val TAG = "CustomBibleManager"
internal const val BIBLE_TRANSLATIONS_DRIVE_FOLDER = "ALKITAB by raxx Bible Translations"
internal const val MAX_CUSTOM_BIBLE_FILE_BYTES = 120L * 1024L * 1024L
private const val PREFS_CUSTOM_BIBLE = "bible_custom_translations_v1"
private const val KEY_ACTIVE_CUSTOM_CODE = "active_custom_translation_code"
private val VALID_CODE_REGEX = Regex("^[A-Z0-9]{2,12}$")

@Keep
@IgnoreExtraProperties
data class CustomBibleTranslation(
    @DocumentId val id: String = "",
    val code: String = "",
    val displayName: String = "",
    val languageLabel: String = "",
    val fileFormat: String = "USFM",
    val fileName: String = "",
    val fileSizeBytes: Long = 0L,
    val driveFileId: String = "",
    val downloadUrl: String = "",
    val bookCount: Int = 0,
    val chapterCount: Int = 0,
    val uploadedBy: String = "",
    val uploaderName: String = "",
    val updatedAt: Timestamp? = null
) {
    val cleanCode: String
        get() = code.trim().uppercase(Locale.ROOT).ifBlank { id.trim().uppercase(Locale.ROOT) }

    val labelForReader: String
        get() = "$displayName ($cleanCode) • ${fileFormat.uppercase(Locale.ROOT)}"
}

sealed interface TranslationDownloadState {
    data object Idle : TranslationDownloadState
    data class Downloading(val bytesRead: Long, val totalBytes: Long) : TranslationDownloadState {
        val progress: Float?
            get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
    }
    data object Parsing : TranslationDownloadState
    data object Downloaded : TranslationDownloadState
    data class Error(val message: String) : TranslationDownloadState
}

sealed interface AdminBibleUploadState {
    data object Idle : AdminBibleUploadState
    data object Parsing : AdminBibleUploadState
    data class Ready(
        val tempFile: File,
        val originalFileName: String,
        val fileSizeBytes: Long,
        val parsedData: ParsedBibleData
    ) : AdminBibleUploadState
    data object Authorizing : AdminBibleUploadState
    data class Uploading(val bytesUploaded: Long, val totalBytes: Long) : AdminBibleUploadState {
        val progress: Float
            get() = if (totalBytes > 0L) (bytesUploaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data object SavingCatalog : AdminBibleUploadState
    data class Success(val translation: CustomBibleTranslation) : AdminBibleUploadState
    data class Error(val message: String) : AdminBibleUploadState
}

internal fun sanitizeTranslationCode(raw: String): String {
    return raw.trim()
        .uppercase(Locale.ROOT)
        .replace(Regex("[^A-Z0-9]"), "")
        .take(12)
}

internal fun isValidTranslationCode(code: String): Boolean = VALID_CODE_REGEX.matches(code)

internal fun isTrustedBibleDownloadUrl(rawUrl: String): Boolean {
    return runCatching {
        val url = URL(rawUrl.trim())
        if (!url.protocol.equals("https", ignoreCase = true)) return false
        val host = url.host.lowercase(Locale.ROOT)
        host == "drive.google.com" ||
            host == "drive.usercontent.google.com" ||
            host == "www.googleapis.com" ||
            host.endsWith(".googleusercontent.com")
    }.getOrDefault(false)
}

object CustomBibleTranslationManager {

    private val lock = Any()
    @Volatile
    private var loaded = false

    private val _downloadedTranslations = MutableStateFlow<List<CustomBibleTranslation>>(emptyList())
    val downloadedTranslations: StateFlow<List<CustomBibleTranslation>> = _downloadedTranslations.asStateFlow()

    private val _activeCustomTranslationCode = MutableStateFlow<String?>(null)
    val activeCustomTranslationCode: StateFlow<String?> = _activeCustomTranslationCode.asStateFlow()

    private val _downloadStates = MutableStateFlow<Map<String, TranslationDownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<String, TranslationDownloadState>> = _downloadStates.asStateFlow()

    private fun rootDir(context: Context): File {
        val appCtx = context.applicationContext ?: context
        return File(appCtx.filesDir, "custom_bibles").apply { mkdirs() }
    }

    private fun translationDir(context: Context, code: String): File {
        return File(rootDir(context), sanitizeTranslationCode(code))
    }

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(PREFS_CUSTOM_BIBLE, Context.MODE_PRIVATE)
            val list = loadInstalledManifests(context)
            _downloadedTranslations.value = list
            val savedCode = prefs.getString(KEY_ACTIVE_CUSTOM_CODE, null)
                ?.let { sanitizeTranslationCode(it) }
                ?.takeIf { c -> list.any { it.cleanCode == c } }
            _activeCustomTranslationCode.value = savedCode
            loaded = true
        }
    }

    fun setActiveCustomTranslation(context: Context, code: String?) {
        ensureLoaded(context)
        val clean = code?.let { sanitizeTranslationCode(it) }?.takeIf { it.isNotBlank() }
        val valid = if (clean != null && isDownloaded(context, clean)) clean else null
        val prefs = (context.applicationContext ?: context)
            .getSharedPreferences(PREFS_CUSTOM_BIBLE, Context.MODE_PRIVATE)
        prefs.edit {
            if (valid != null) putString(KEY_ACTIVE_CUSTOM_CODE, valid)
            else remove(KEY_ACTIVE_CUSTOM_CODE)
        }
        _activeCustomTranslationCode.value = valid
    }

    fun isDownloaded(context: Context, code: String): Boolean {
        val clean = sanitizeTranslationCode(code)
        if (clean.isEmpty()) return false
        val dir = translationDir(context, clean)
        return File(dir, "manifest.json").exists()
    }

    fun getDownloadedTranslation(context: Context, code: String?): CustomBibleTranslation? {
        if (code.isNullOrBlank()) return null
        ensureLoaded(context)
        val clean = sanitizeTranslationCode(code)
        return _downloadedTranslations.value.firstOrNull { it.cleanCode == clean }
    }

    private fun loadInstalledManifests(context: Context): List<CustomBibleTranslation> {
        val dir = rootDir(context)
        val children = dir.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        val out = mutableListOf<CustomBibleTranslation>()
        for (child in children) {
            val manifestFile = File(child, "manifest.json")
            if (!manifestFile.exists()) continue
            runCatching {
                val json = JSONObject(manifestFile.readText(Charsets.UTF_8))
                val code = sanitizeTranslationCode(json.optString("code"))
                if (!isValidTranslationCode(code)) return@runCatching
                out.add(
                    CustomBibleTranslation(
                        id = code,
                        code = code,
                        displayName = json.optString("displayName").ifBlank { code },
                        languageLabel = json.optString("languageLabel").ifBlank { "Custom" },
                        fileFormat = json.optString("fileFormat").ifBlank { "USFM" },
                        fileName = json.optString("fileName"),
                        fileSizeBytes = json.optLong("fileSizeBytes", 0L),
                        driveFileId = json.optString("driveFileId"),
                        downloadUrl = json.optString("downloadUrl"),
                        bookCount = json.optInt("bookCount", 0),
                        chapterCount = json.optInt("chapterCount", 0),
                        uploadedBy = json.optString("uploadedBy"),
                        uploaderName = json.optString("uploaderName")
                    )
                )
            }
        }
        return out.sortedBy { it.code }
    }

    fun copyUriToTempFile(context: Context, uri: Uri): Result<Pair<File, String>> = runCatching {
        val appCtx = context.applicationContext ?: context
        var fileName = "bible.usfm"
        var declaredSize = -1L
        appCtx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                    fileName = cursor.getString(nameIdx).trim().ifBlank { fileName }
                }
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    declaredSize = cursor.getLong(sizeIdx)
                }
            }
        }
        if (declaredSize > MAX_CUSTOM_BIBLE_FILE_BYTES) {
            error(
                AppLanguageManager.tr(
                    "Saiz fail melebihi had maksimum 120 MB.",
                    "File size exceeds the 120 MB maximum limit."
                )
            )
        }
        val format = BibleFileFormat.fromFileName(fileName)
        if (format == null) {
            error(
                AppLanguageManager.tr(
                    "Format fail '$fileName' tidak disokong. Sila pilih fail: ${BibleFileFormat.supportedExtensionsSummary}",
                    "Unsupported file '$fileName'. Please choose: ${BibleFileFormat.supportedExtensionsSummary}"
                )
            )
        }
        val tempDir = File(appCtx.cacheDir, "bible_uploads").apply { mkdirs() }
        val tempExt = format.tempFileExtensionFor(fileName)
        val tempFile = File(tempDir, "upload_${System.currentTimeMillis()}.$tempExt")
        var totalCopied = 0L
        appCtx.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    totalCopied += read
                    if (totalCopied > MAX_CUSTOM_BIBLE_FILE_BYTES) {
                        tempFile.delete()
                        error(
                            AppLanguageManager.tr(
                                "Saiz fail melebihi had maksimum 120 MB.",
                                "File size exceeds the 120 MB maximum limit."
                            )
                        )
                    }
                    output.write(buf, 0, read)
                }
            }
        } ?: error(
            AppLanguageManager.tr("Tidak dapat membaca fail yang dipilih.", "Unable to open the selected file.")
        )
        tempFile to fileName
    }

    suspend fun installParsedBible(
        context: Context,
        meta: CustomBibleTranslation,
        parsed: ParsedBibleData
    ): Result<CustomBibleTranslation> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanCode = sanitizeTranslationCode(meta.code)
            require(isValidTranslationCode(cleanCode)) {
                AppLanguageManager.tr("Kod terjemahan mesti 2–12 huruf/angka.", "Translation code must be 2–12 letters/digits.")
            }
            val dir = translationDir(context, cleanCode)
            if (dir.exists()) dir.deleteRecursively()
            dir.mkdirs()

            for ((usfm, chapters) in parsed.books) {
                currentCoroutineContext().ensureActive()
                val bookObj = JSONObject()
                for ((chNum, verses) in chapters) {
                    val chObj = JSONObject()
                    for ((vNum, text) in verses) {
                        chObj.put(vNum.toString(), text)
                    }
                    bookObj.put(chNum.toString(), chObj)
                }
                File(dir, "$usfm.json").writeText(bookObj.toString(), Charsets.UTF_8)
            }

            val installed = meta.copy(
                id = cleanCode,
                code = cleanCode,
                bookCount = parsed.bookCount,
                chapterCount = parsed.chapterCount
            )
            val manifestJson = JSONObject()
                .put("code", installed.code)
                .put("displayName", installed.displayName)
                .put("languageLabel", installed.languageLabel)
                .put("fileFormat", installed.fileFormat)
                .put("fileName", installed.fileName)
                .put("fileSizeBytes", installed.fileSizeBytes)
                .put("driveFileId", installed.driveFileId)
                .put("downloadUrl", installed.downloadUrl)
                .put("bookCount", installed.bookCount)
                .put("chapterCount", installed.chapterCount)
                .put("uploadedBy", installed.uploadedBy)
                .put("uploaderName", installed.uploaderName)
                .put("bookCodes", JSONArray(parsed.books.keys.toList()))
                .put("installedAtMillis", System.currentTimeMillis())
            File(dir, "manifest.json").writeText(manifestJson.toString(), Charsets.UTF_8)

            synchronized(lock) {
                val updated = loadInstalledManifests(context)
                _downloadedTranslations.value = updated
                loaded = true
            }
            setDownloadState(cleanCode, TranslationDownloadState.Downloaded)
            installed
        }
    }

    fun deleteLocalTranslation(context: Context, code: String) {
        val clean = sanitizeTranslationCode(code)
        val dir = translationDir(context, clean)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
        synchronized(lock) {
            _downloadedTranslations.value = loadInstalledManifests(context)
            if (_activeCustomTranslationCode.value == clean) {
                setActiveCustomTranslation(context, null)
            }
        }
        setDownloadState(clean, TranslationDownloadState.Idle)
    }

    fun loadChapterOffline(
        context: Context,
        code: String,
        book: BibleBookEntry,
        chapter: Int
    ): BibleChapterFetchResult? {
        val clean = sanitizeTranslationCode(code)
        val meta = getDownloadedTranslation(context, clean) ?: return null
        val bookFile = File(translationDir(context, clean), "${book.usfmCode}.json")
        val refLabel = "${book.englishName} $chapter"
        if (!bookFile.exists()) {
            return BibleChapterFetchResult.Error(
                referenceLabel = refLabel,
                message = AppLanguageManager.tr(
                    "${book.malayName} tidak terdapat dalam terjemahan ${meta.code}.",
                    "${book.englishName} is not included in the ${meta.code} translation."
                ),
                sourceUrl = meta.downloadUrl
            )
        }
        return runCatching {
            val bookJson = JSONObject(bookFile.readText(Charsets.UTF_8))
            val chJson = bookJson.optJSONObject(chapter.toString())
            if (chJson == null || chJson.length() == 0) {
                return@runCatching BibleChapterFetchResult.Error(
                    referenceLabel = refLabel,
                    message = AppLanguageManager.tr(
                        "Fasal $chapter tidak ditemui dalam ${meta.code}.",
                        "Chapter $chapter was not found in ${meta.code}."
                    ),
                    sourceUrl = meta.downloadUrl
                )
            }
            val verses = mutableListOf<Pair<Int, String>>()
            val keys = chJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val vNum = key.toIntOrNull() ?: continue
                val text = chJson.optString(key).trim()
                if (text.isNotEmpty()) verses.add(vNum to text)
            }
            verses.sortBy { it.first }
            BibleChapterFetchResult.Success(
                book = book,
                chapter = chapter,
                referenceLabel = refLabel,
                verses = verses,
                translationLabel = meta.labelForReader,
                sourceUrl = meta.downloadUrl
            )
        }.getOrElse { err ->
            BibleChapterFetchResult.Error(
                referenceLabel = refLabel,
                message = err.localizedMessage ?: AppLanguageManager.tr(
                    "Ralat membaca fasal luar talian.",
                    "Error reading offline chapter."
                ),
                sourceUrl = meta.downloadUrl
            )
        }
    }

    private fun setDownloadState(code: String, state: TranslationDownloadState) {
        val clean = sanitizeTranslationCode(code)
        val next = _downloadStates.value.toMutableMap()
        if (state is TranslationDownloadState.Idle) next.remove(clean) else next[clean] = state
        _downloadStates.value = next
    }

    // -------------------------------------------------------------------------
    // User download from Google Drive (no user OAuth needed; file is shared)
    // -------------------------------------------------------------------------
    suspend fun downloadAndInstallTranslation(
        context: Context,
        translation: CustomBibleTranslation
    ): Result<CustomBibleTranslation> = withContext(Dispatchers.IO) {
        val cleanCode = translation.cleanCode
        setDownloadState(cleanCode, TranslationDownloadState.Downloading(0L, translation.fileSizeBytes))
        val appCtx = context.applicationContext ?: context
        val format = BibleFileFormat.fromCode(translation.fileFormat)
            ?: BibleFileFormat.fromFileName(translation.fileName)
            ?: BibleFileFormat.USFM
        val tempDir = File(appCtx.cacheDir, "bible_downloads").apply { mkdirs() }
        val tempExt = format.tempFileExtensionFor(translation.fileName)
        val tempFile = File(tempDir, "${cleanCode}_${System.currentTimeMillis()}.$tempExt")

        try {
            val initialUrl = translation.driveFileId.takeIf { it.isNotBlank() }?.let {
                "https://drive.google.com/uc?export=download&id=$it"
            } ?: translation.downloadUrl

            require(isTrustedBibleDownloadUrl(initialUrl)) {
                AppLanguageManager.tr("Pautan muat turun tidak sah.", "Invalid download link.")
            }

            downloadDriveFileWithRedirects(
                startUrl = initialUrl,
                targetFile = tempFile,
                declaredSize = translation.fileSizeBytes,
                onProgress = { read, total ->
                    setDownloadState(cleanCode, TranslationDownloadState.Downloading(read, total))
                }
            )

            setDownloadState(cleanCode, TranslationDownloadState.Parsing)
            val parsed = BibleFileParser.parseFile(
                context = appCtx,
                file = tempFile,
                originalFileName = translation.fileName.ifBlank { "$cleanCode.${format.extension}" }
            ).getOrThrow()

            val installed = installParsedBible(
                context = appCtx,
                meta = translation.copy(fileSizeBytes = tempFile.length()),
                parsed = parsed
            ).getOrThrow()

            setDownloadState(cleanCode, TranslationDownloadState.Downloaded)
            Result.success(installed)
        } catch (err: Exception) {
            if (err is kotlinx.coroutines.CancellationException) throw err
            val msg = err.localizedMessage ?: AppLanguageManager.tr(
                "Muat turun terjemahan gagal.",
                "Failed to download translation."
            )
            Log.e(TAG, "Download/install failed for $cleanCode", err)
            setDownloadState(cleanCode, TranslationDownloadState.Error(msg))
            Result.failure(err)
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private suspend fun downloadDriveFileWithRedirects(
        startUrl: String,
        targetFile: File,
        declaredSize: Long,
        onProgress: (Long, Long) -> Unit
    ) {
        var currentUrl = startUrl
        var cookieHeader: String? = null
        var attempt = 0

        while (attempt < 5) {
            attempt++
            currentCoroutineContext().ensureActive()
            require(isTrustedBibleDownloadUrl(currentUrl)) {
                AppLanguageManager.tr(
                    "Lencongan muat turun tidak dipercayai.",
                    "Untrusted download redirect URL."
                )
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "ALKITAB-by-raxx-Android")
                if (!cookieHeader.isNullOrBlank()) setRequestProperty("Cookie", cookieHeader)
            }
            try {
                val cookies = conn.headerFields["Set-Cookie"]
                if (!cookies.isNullOrEmpty()) {
                    cookieHeader = cookies.joinToString("; ") { it.substringBefore(';') }
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")?.takeIf { it.isNotBlank() }
                        ?: error(AppLanguageManager.tr("Lencongan muat turun kosong.", "Empty download redirect."))
                    currentUrl = if (location.startsWith("http", ignoreCase = true)) {
                        location
                    } else {
                        URL(URL(currentUrl), location).toString()
                    }
                    continue
                }
                if (code !in 200..299) {
                    error(
                        AppLanguageManager.tr(
                            "Pelayan Google Drive memulangkan ralat HTTP $code. Pastikan fail boleh diakses oleh semua.",
                            "Google Drive returned HTTP $code. Ensure the file is shared for download."
                        )
                    )
                }

                val contentType = conn.contentType.orEmpty().lowercase(Locale.ROOT)
                val targetIsHtmlFormat = targetFile.extension.lowercase(Locale.ROOT) in setOf("html", "xhtml")
                if (contentType.contains("text/html") && !targetIsHtmlFormat) {
                    val html = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val confirmUrl = extractGoogleDriveConfirmUrl(html)
                    if (confirmUrl != null) {
                        currentUrl = confirmUrl
                        continue
                    }
                    error(
                        AppLanguageManager.tr(
                            "Google Drive meminta pengesahan manual atau fail belum dikongsi awam.",
                            "Google Drive returned a confirmation page instead of the file. Ensure the file is shared publicly."
                        )
                    )
                }

                val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: declaredSize
                var totalRead = 0L
                var lastReport = 0L
                val buf = ByteArray(32 * 1024)
                conn.inputStream.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n <= 0) break
                            totalRead += n
                            if (totalRead > MAX_CUSTOM_BIBLE_FILE_BYTES) {
                                error(AppLanguageManager.tr("Saiz fail melebihi had 120 MB.", "File exceeds 120 MB limit."))
                            }
                            output.write(buf, 0, n)
                            if (totalRead - lastReport >= 64 * 1024 || (contentLength > 0 && totalRead >= contentLength)) {
                                lastReport = totalRead
                                onProgress(totalRead, contentLength)
                            }
                        }
                    }
                }
                onProgress(totalRead, if (contentLength > 0) contentLength else totalRead)
                return
            } finally {
                conn.disconnect()
            }
        }
        error(AppLanguageManager.tr("Terlalu banyak lencongan semasa memuat turun.", "Too many redirects during download."))
    }

    private fun extractGoogleDriveConfirmUrl(html: String): String? {
        val actionMatch = Regex("""action="(https://drive\.usercontent\.google\.com/download[^"]*)"|action="(https://drive\.google\.com/uc[^"]*)"""")
            .find(html)
        val baseAction = actionMatch?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }?.replace("&amp;", "&")
        if (baseAction != null) {
            val params = mutableListOf<String>()
            Regex("""<input[^>]*type="hidden"[^>]*name="([^"]+)"[^>]*value="([^"]*)"""", RegexOption.IGNORE_CASE)
                .findAll(html).forEach { m ->
                    val k = URLEncoder.encode(m.groupValues[1], "UTF-8")
                    val v = URLEncoder.encode(m.groupValues[2], "UTF-8")
                    params.add("$k=$v")
                }
            if (params.isNotEmpty()) {
                val sep = if (baseAction.contains('?')) '&' else '?'
                return "$baseAction$sep${params.joinToString("&")}"
            }
        }
        val confirmMatch = Regex("""confirm=([0-9A-Za-z_\-]+).*?id=([0-9A-Za-z_\-]+)""").find(html)
        if (confirmMatch != null) {
            return "https://drive.google.com/uc?export=download&confirm=${confirmMatch.groupValues[1]}&id=${confirmMatch.groupValues[2]}"
        }
        return null
    }

    // -------------------------------------------------------------------------
    // Admin Google Drive upload (resumable + grant anyone/reader permission)
    // -------------------------------------------------------------------------
    suspend fun uploadTranslationToDrive(
        accessToken: String,
        file: File,
        code: String,
        displayName: String,
        format: BibleFileFormat,
        originalFileName: String,
        onProgress: suspend (Long, Long) -> Unit
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            require(format.matchesFileName(originalFileName)) {
                AppLanguageManager.tr(
                    "Nama fail '$originalFileName' tidak sepadan dengan format ${format.label} (${format.displayExtension}).",
                    "File name '$originalFileName' does not match format ${format.label} (${format.displayExtension})."
                )
            }
            val uploadMimeType = format.mimeTypeForFileName(originalFileName)
            val folderId = findOrCreateTranslationsFolder(accessToken)
            val safeFileName = "${sanitizeTranslationCode(code)}-${originalFileName.replace(Regex("[^A-Za-z0-9._-]"), "_")}"
            val totalSize = file.length()
            val sessionUrl = initiateResumableUpload(
                accessToken = accessToken,
                fileName = safeFileName,
                mimeType = uploadMimeType,
                sizeBytes = totalSize,
                description = "ALKITAB by raxx translation $displayName ($code) [${format.label}]",
                folderId = folderId
            )
            require(isTrustedGoogleDriveUploadUrl(sessionUrl)) {
                AppLanguageManager.tr("URL muat naik Google Drive tidak sah.", "Invalid Google Drive upload URL.")
            }

            val fileId = uploadStreamToSession(
                sessionUrl = sessionUrl,
                file = file,
                mimeType = uploadMimeType,
                onProgress = onProgress
            )
            require(fileId.isNotBlank()) {
                AppLanguageManager.tr("ID fail Google Drive tidak diterima.", "Google Drive did not return a file ID.")
            }

            // Share file read-only by link so all users can press Download without admin token
            grantPublicReadPermission(accessToken, fileId)

            val downloadUrl = "https://drive.google.com/uc?export=download&id=$fileId"
            fileId to downloadUrl
        }
    }

    private fun findOrCreateTranslationsFolder(accessToken: String): String? {
        val escaped = BIBLE_TRANSLATIONS_DRIVE_FOLDER.replace("'", "\\'")
        val query = "name = '$escaped' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val encoded = URLEncoder.encode(query, "UTF-8")
        val searchConn = (URL("https://www.googleapis.com/drive/v3/files?q=$encoded&spaces=drive&fields=files(id)&pageSize=1").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            val code = searchConn.responseCode
            val body = readConnBody(searchConn, code !in 200..299)
            if (code !in 200..299) throw DriveHttpException(parseDriveHttpError(code, body))
            val files = JSONObject(body).optJSONArray("files")
            if (files != null && files.length() > 0) {
                files.getJSONObject(0).optString("id").takeIf { it.isNotBlank() }?.let { return it }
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
                .put("name", BIBLE_TRANSLATIONS_DRIVE_FOLDER)
                .put("mimeType", "application/vnd.google-apps.folder")
                .toString()
            createConn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = createConn.responseCode
            val body = readConnBody(createConn, code !in 200..299)
            if (code !in 200..299) throw DriveHttpException(parseDriveHttpError(code, body))
            JSONObject(body).optString("id").takeIf { it.isNotBlank() }
        } finally {
            createConn.disconnect()
        }
    }

    private fun initiateResumableUpload(
        accessToken: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        description: String,
        folderId: String?
    ): String {
        val conn = (URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id,name,size").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("X-Upload-Content-Type", mimeType)
            setRequestProperty("X-Upload-Content-Length", sizeBytes.toString())
        }
        return try {
            val meta = JSONObject()
                .put("name", fileName)
                .put("mimeType", mimeType)
                .put("description", description)
            if (!folderId.isNullOrBlank()) {
                meta.put("parents", JSONArray().put(folderId))
            }
            conn.outputStream.use { it.write(meta.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw DriveHttpException(parseDriveHttpError(code, readConnBody(conn, true)))
            }
            conn.getHeaderField("Location")?.takeIf { it.isNotBlank() }
                ?: error(AppLanguageManager.tr("Lokasi muat naik Drive tiada.", "Drive upload location missing."))
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun uploadStreamToSession(
        sessionUrl: String,
        file: File,
        mimeType: String,
        onProgress: suspend (Long, Long) -> Unit
    ): String {
        val total = file.length()
        val conn = (URL(sessionUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 120_000
            setFixedLengthStreamingMode(total)
            setRequestProperty("Content-Type", mimeType)
        }
        return try {
            var uploaded = 0L
            var lastReported = 0L
            val buf = ByteArray(64 * 1024)
            FileInputStream(file).use { input ->
                conn.outputStream.use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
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
            val body = readConnBody(conn, code !in 200..299)
            if (code !in 200..299) throw DriveHttpException(parseDriveHttpError(code, body))
            JSONObject(body).optString("id")
        } finally {
            conn.disconnect()
        }
    }

    private fun grantPublicReadPermission(accessToken: String, fileId: String) {
        val conn = (URL("https://www.googleapis.com/drive/v3/files/$fileId/permissions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        try {
            val payload = JSONObject()
                .put("role", "reader")
                .put("type", "anyone")
                .toString()
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val body = readConnBody(conn, true)
                Log.w(TAG, "Unable to set public reader permission HTTP $code: $body")
                throw DriveHttpException(parseDriveHttpError(code, body))
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun readConnBody(conn: HttpURLConnection, isError: Boolean): String {
        val stream = if (isError) conn.errorStream ?: conn.inputStream else conn.inputStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }
}
