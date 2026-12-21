package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.ParsedDiscussionDocument
import com.example.ui.i18n.AppLanguageManager
import com.example.ui.i18n.tr
import com.example.viewmodel.DocumentAiUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

const val DISCUSSION_INLINE_FILE_MAX_B64 = 550_000

const val PPTX_MIME_TYPE = "application/vnd.openxmlformats-officedocument.presentationml.presentation"

val DISCUSSION_ALLOWED_DOCUMENT_MIMES = arrayOf(
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    PPTX_MIME_TYPE,
    "text/plain"
)

val DISCUSSION_DOCUMENT_PICKER_MIMES = arrayOf(
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    PPTX_MIME_TYPE,
    "application/powerpoint",
    "application/mspowerpoint",
    "application/x-mspowerpoint",
    "text/plain"
)

private const val GZIP_PREFIX = "gz:"

data class EncodedDiscussionFile(
    val fileName: String,
    val fileMimeType: String,
    val originalSizeBytes: Long,
    val encodedBase64: String,
    val storedSizeKb: Int,
    val isCompressed: Boolean
)

object DiscussionFileUtils {

    fun resolveDocumentMimeType(rawMime: String?, fileName: String): String? {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val normalizedMime = rawMime?.lowercase(Locale.ROOT)?.substringBefore(';')?.trim()
        return when {
            normalizedMime != null && normalizedMime in DISCUSSION_ALLOWED_DOCUMENT_MIMES -> normalizedMime
            ext == "pdf" -> "application/pdf"
            ext == "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            ext == "pptx" -> PPTX_MIME_TYPE
            normalizedMime == "application/powerpoint" ||
                normalizedMime == "application/mspowerpoint" ||
                normalizedMime == "application/x-mspowerpoint" -> PPTX_MIME_TYPE
            ext == "txt" -> "text/plain"
            normalizedMime?.startsWith("text/") == true -> "text/plain"
            else -> null
        }
    }

    fun fileTypeBadgeLabel(mimeType: String?, fileName: String?): String {
        val resolved = resolveDocumentMimeType(mimeType, fileName.orEmpty())
        return when (resolved) {
            "application/pdf" -> "PDF"
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "DOCX"
            PPTX_MIME_TYPE -> "PPTX"
            "text/plain" -> "TXT"
            else -> fileName?.substringAfterLast('.', "")
                ?.uppercase(Locale.ROOT)
                ?.take(4)
                ?.ifBlank { "FILE" }
                ?: "FILE"
        }
    }

    fun formatReadableFileSize(bytes: Long?): String {
        val value = bytes ?: return ""
        return when {
            value < 1024 -> "$value B"
            value < 1024 * 1024 -> "${(value / 1024.0).let { if (it < 10) String.format(Locale.ROOT, "%.1f", it) else it.toInt().toString() }} KB"
            else -> String.format(Locale.ROOT, "%.2f MB", value / (1024.0 * 1024.0))
        }
    }

    suspend fun readAndEncodeDocumentUri(
        context: Context,
        uri: Uri,
        maxBase64Length: Int = Int.MAX_VALUE
    ): Result<EncodedDiscussionFile> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
                ?: "document"

            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let {
                            displayName = it
                        }
                    }
                }
            }

            val rawMime = resolver.getType(uri)
            val resolvedMime = resolveDocumentMimeType(rawMime, displayName)
                ?: throw IllegalArgumentException(
                    AppLanguageManager.tr(
                        "Hanya fail PDF, DOCX, PPTX, atau TXT yang disokong.",
                        "Only PDF, DOCX, PPTX, or TXT files are supported."
                    )
                )

            val extSuffix = when (resolvedMime) {
                "application/pdf" -> ".pdf"
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> ".docx"
                PPTX_MIME_TYPE -> ".pptx"
                else -> ".txt"
            }
            val safeName = displayName
                .replace(Regex("""[\\/:*?"<>|\r\n]+"""), "_")
                .trim()
                .let { name ->
                    val withExt = if (name.lowercase(Locale.ROOT).endsWith(extSuffix)) name else "$name$extSuffix"
                    if (withExt.length > 180) {
                        val base = withExt.substringBeforeLast('.').take(180 - extSuffix.length)
                        "$base$extSuffix"
                    } else {
                        withExt
                    }
                }

            val rawBytes = try {
                resolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16_384)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                } ?: throw IllegalStateException(
                    AppLanguageManager.tr("Tidak dapat membaca fail yang dipilih.", "Unable to read the selected file.")
                )
            } catch (_: OutOfMemoryError) {
                throw IllegalArgumentException(
                    AppLanguageManager.tr(
                        "Memori peranti tidak mencukupi untuk membaca fail ini.",
                        "Insufficient device memory to read this file."
                    )
                )
            }

            if (rawBytes.isEmpty()) {
                throw IllegalArgumentException(
                    AppLanguageManager.tr("Fail yang dipilih adalah kosong.", "The selected file is empty.")
                )
            }

            val chosenEncoded = try {
                val gzippedBytes = ByteArrayOutputStream().use { baos ->
                    GZIPOutputStream(baos).use { gzip ->
                        gzip.write(rawBytes)
                    }
                    baos.toByteArray()
                }
                // Compare final encoded lengths without holding both Base64 strings simultaneously
                val estimatedGzipLen = GZIP_PREFIX.length + ((gzippedBytes.size + 2) / 3) * 4
                val estimatedRawLen = ((rawBytes.size + 2) / 3) * 4
                if (estimatedGzipLen < estimatedRawLen) {
                    GZIP_PREFIX + Base64.encodeToString(gzippedBytes, Base64.NO_WRAP)
                } else {
                    Base64.encodeToString(rawBytes, Base64.NO_WRAP)
                }
            } catch (_: OutOfMemoryError) {
                throw IllegalArgumentException(
                    AppLanguageManager.tr(
                        "Memori peranti tidak mencukupi untuk memproses fail ini.",
                        "Insufficient device memory to process this file."
                    )
                )
            }

            val isCompressed = chosenEncoded.startsWith(GZIP_PREFIX)
            if (maxBase64Length < Int.MAX_VALUE && chosenEncoded.length > maxBase64Length) {
                val maxOriginalApproxKb = (maxBase64Length * 3) / 4 / 1024
                throw IllegalArgumentException(
                    AppLanguageManager.tr(
                        "Fail terlalu besar (${formatReadableFileSize(rawBytes.size.toLong())}). Had storan perbincangan ialah ~${maxOriginalApproxKb} KB selepas mampatan.",
                        "File is too large (${formatReadableFileSize(rawBytes.size.toLong())}). Discussion storage limit is ~${maxOriginalApproxKb} KB after compression."
                    )
                )
            }

            val storedKb = ((chosenEncoded.length * 3L) / 4L / 1024L).coerceAtLeast(1L).toInt()
            EncodedDiscussionFile(
                fileName = safeName,
                fileMimeType = resolvedMime,
                originalSizeBytes = rawBytes.size.toLong(),
                encodedBase64 = chosenEncoded,
                storedSizeKb = storedKb,
                isCompressed = isCompressed
            )
        }
    }

    fun decodeDiscussionFileBytes(encodedBase64: String): ByteArray? {
        return runCatching {
            if (encodedBase64.startsWith(GZIP_PREFIX)) {
                val compressed = Base64.decode(encodedBase64.substring(GZIP_PREFIX.length), Base64.DEFAULT)
                GZIPInputStream(ByteArrayInputStream(compressed)).use { it.readBytes() }
            } else {
                Base64.decode(encodedBase64, Base64.DEFAULT)
            }
        }.getOrNull()
    }

    suspend fun writeTempFileUri(
        context: Context,
        fileName: String,
        encodedBase64: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = decodeDiscussionFileBytes(encodedBase64)
                ?: throw IllegalStateException(
                    AppLanguageManager.tr("Gagal menyahkod kandungan fail.", "Failed to decode file contents.")
                )
            val dir = File(context.cacheDir, "discussion_files").apply { mkdirs() }
            val safeName = fileName.replace(Regex("""[\\/:*?"<>|\r\n]+"""), "_").ifBlank { "lampiran" }
            val outFile = File(dir, "${System.currentTimeMillis()}_$safeName")
            outFile.writeBytes(bytes)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }
    }

    suspend fun saveDecodedFileToUri(
        context: Context,
        destUri: Uri,
        encodedBase64: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = decodeDiscussionFileBytes(encodedBase64)
                ?: throw IllegalStateException(
                    AppLanguageManager.tr("Gagal menyahkod kandungan fail.", "Failed to decode file contents.")
                )
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: throw IllegalStateException(
                AppLanguageManager.tr("Gagal membuka destinasi simpanan.", "Failed to open save destination.")
            )
            Unit
        }
    }
}

@Composable
fun DiscussionFileAttachmentCard(
    fileName: String,
    fileMimeType: String?,
    fileSizeBytes: Long?,
    fileBase64: String?,
    fileChunkCount: Int = 0,
    onResolveFileBase64: (suspend () -> Result<String>)? = null,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    documentAiState: DocumentAiUiState = DocumentAiUiState(),
    onSummarizeDocument: ((documentKey: String, doc: ParsedDiscussionDocument, sampledPageBitmaps: List<Bitmap>) -> Unit)? = null,
    onClearDocumentAi: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isProcessing by remember { mutableStateOf(false) }
    var viewerBase64Content by remember { mutableStateOf<String?>(null) }
    var cachedResolvedBase64 by remember(fileBase64, fileChunkCount, fileName) {
        mutableStateOf(fileBase64?.takeIf { it.isNotBlank() })
    }

    val resolvedMime = remember(fileMimeType, fileName) {
        DiscussionFileUtils.resolveDocumentMimeType(fileMimeType, fileName) ?: "application/octet-stream"
    }
    val badgeLabel = remember(fileMimeType, fileName) {
        DiscussionFileUtils.fileTypeBadgeLabel(fileMimeType, fileName)
    }
    val readableSize = remember(fileSizeBytes, fileBase64) {
        val approxBytes = fileSizeBytes ?: fileBase64?.takeIf { it.isNotBlank() }?.let { (it.length * 3L) / 4L }
        DiscussionFileUtils.formatReadableFileSize(approxBytes)
    }

    suspend fun resolveEncodedBase64(): Result<String> {
        val cached = cachedResolvedBase64
        if (!cached.isNullOrBlank()) return Result.success(cached)
        val loader = onResolveFileBase64
            ?: return Result.failure(
                IllegalStateException(
                    AppLanguageManager.tr(
                        "Kandungan fail tidak tersedia.",
                        "File content is unavailable."
                    )
                )
            )
        return loader().onSuccess { resolved ->
            cachedResolvedBase64 = resolved
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(resolvedMime)
    ) { destUri ->
        if (destUri != null) {
            scope.launch {
                isProcessing = true
                val resolvedRes = resolveEncodedBase64()
                val res = resolvedRes.fold(
                    onSuccess = { b64 -> DiscussionFileUtils.saveDecodedFileToUri(context, destUri, b64) },
                    onFailure = { err -> Result.failure(err) }
                )
                isProcessing = false
                res.onSuccess {
                    onShowMessage(
                        AppLanguageManager.tr(
                            "Fail '$fileName' berjaya disimpan.",
                            "File '$fileName' saved successfully."
                        )
                    )
                }.onFailure { err ->
                    onShowMessage(
                        err.localizedMessage ?: AppLanguageManager.tr(
                            "Gagal menyimpan fail.",
                            "Failed to save file."
                        )
                    )
                }
            }
        }
    }

    val openExternalViewerWithBase64: (String) -> Unit = { resolvedB64 ->
        scope.launch {
            isProcessing = true
            val res = DiscussionFileUtils.writeTempFileUri(context, fileName, resolvedB64)
            isProcessing = false
            res.onSuccess { uri ->
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, resolvedMime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                try {
                    context.startActivity(viewIntent)
                } catch (_: ActivityNotFoundException) {
                    onShowMessage(
                        AppLanguageManager.tr(
                            "Tiada aplikasi pembuka $badgeLabel dipasang. Simpan fail untuk membukanya nanti.",
                            "No $badgeLabel viewer app installed. Save the file to open it later."
                        )
                    )
                    saveLauncher.launch(fileName)
                }
            }.onFailure { err ->
                onShowMessage(
                    err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal membuka fail.",
                        "Failed to open file."
                    )
                )
            }
        }
    }

    val openAction: () -> Unit = {
        scope.launch {
            isProcessing = true
            val resolvedRes = resolveEncodedBase64()
            isProcessing = false
            resolvedRes.onSuccess { resolvedB64 ->
                if (resolvedMime in DISCUSSION_ALLOWED_DOCUMENT_MIMES) {
                    viewerBase64Content = resolvedB64
                } else {
                    openExternalViewerWithBase64(resolvedB64)
                }
            }.onFailure { err ->
                onShowMessage(
                    err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal memuat turun kandungan fail.",
                        "Failed to download file contents."
                    )
                )
            }
        }
    }

    val badgeColor = when (badgeLabel) {
        "PDF" -> Color(0xFFD32F2F)
        "DOCX" -> Color(0xFF1976D2)
        "PPTX" -> Color(0xFFD84315)
        else -> Color(0xFF2E7D32)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = !isProcessing, onClick = openAction)
            .testTag("discussion_file_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeColor.copy(alpha = 0.14f),
                modifier = Modifier.size(if (compact) 38.dp else 42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = when (badgeLabel) {
                            "PDF" -> Icons.Filled.PictureAsPdf
                            "PPTX" -> Icons.Filled.Slideshow
                            else -> Icons.Filled.Description
                        },
                        contentDescription = badgeLabel,
                        tint = badgeColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = badgeColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    if (readableSize.isNotBlank()) {
                        Text(
                            text = readableSize,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (isProcessing) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                OutlinedButton(
                    onClick = openAction,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = tr("Buka", "Open"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(
                    onClick = { saveLauncher.launch(fileName) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = tr("Simpan fail", "Save file"),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    viewerBase64Content?.let { encodedContent ->
        DiscussionFileViewerDialog(
            fileName = fileName,
            resolvedMimeType = resolvedMime,
            readableSize = readableSize,
            encodedBase64 = encodedContent,
            onSaveToDevice = { saveLauncher.launch(fileName) },
            onOpenExternally = { openExternalViewerWithBase64(encodedContent) },
            onDismiss = { viewerBase64Content = null },
            documentAiState = documentAiState,
            onSummarizeDocument = onSummarizeDocument,
            onClearDocumentAi = onClearDocumentAi
        )
    }
}
