package com.example.data

import android.content.Context
import android.text.Html
import android.util.Xml
import com.example.ui.i18n.AppLanguageManager
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.URLDecoder
import java.util.Locale
import java.util.zip.ZipInputStream

enum class BibleFileFormat(
    val extension: String,
    val displayExtension: String,
    val label: String,
    val mimeType: String
) {
    USFM("usfm.zip", ".usfm.zip", "USFM", "application/zip"),
    SFM("sfm.zip", ".sfm.zip", "SFM", "application/zip"),
    PDB("pdb", ".pdb", "PDB", "application/octet-stream"),
    EPUB("epub", ".epub", "EPUB", "application/epub+zip"),
    PDF("pdf", ".pdf", "PDF", "application/pdf"),
    USFX("usfx", ".usfx", "USFX", "application/xml"),
    YES("yes", ".yes", "YES", "application/octet-stream");

    fun matchesFileName(fileName: String?): Boolean {
        val lower = fileName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (lower.isEmpty()) return false
        return when (this) {
            USFM -> lower.endsWith(".usfm.zip") ||
                lower.endsWith("_usfm.zip") ||
                lower.endsWith(".usfm") ||
                (lower.endsWith(".zip") &&
                    !lower.endsWith(".sfm.zip") && !lower.endsWith("_sfm.zip") &&
                    !lower.endsWith(".usfx.zip") && !lower.endsWith("_usfx.zip"))
            SFM -> lower.endsWith(".sfm.zip") ||
                lower.endsWith("_sfm.zip") ||
                lower.endsWith(".sfm") ||
                (lower.endsWith(".zip") &&
                    !lower.endsWith(".usfm.zip") && !lower.endsWith("_usfm.zip") &&
                    !lower.endsWith(".usfx.zip") && !lower.endsWith("_usfx.zip"))
            USFX -> lower.endsWith(".usfx.zip") ||
                lower.endsWith("_usfx.zip") ||
                lower.endsWith(".usfx") ||
                lower.endsWith(".xml")
            PDB -> lower.endsWith(".pdb")
            EPUB -> lower.endsWith(".epub")
            PDF -> lower.endsWith(".pdf")
            YES -> lower.endsWith(".yes")
        }
    }

    fun tempFileExtensionFor(fileName: String?): String {
        val lower = fileName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            lower.endsWith(".usfm.zip") -> "usfm.zip"
            lower.endsWith(".sfm.zip") -> "sfm.zip"
            lower.endsWith(".usfx.zip") -> "usfx.zip"
            lower.endsWith(".zip") -> "zip"
            lower.endsWith(".usfm") -> "usfm"
            lower.endsWith(".sfm") -> "sfm"
            lower.endsWith(".usfx") -> "usfx"
            lower.endsWith(".xml") -> "xml"
            else -> extension
        }
    }

    fun mimeTypeForFileName(fileName: String?): String {
        val lower = fileName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            lower.endsWith(".zip") -> "application/zip"
            lower.endsWith(".usfm") || lower.endsWith(".sfm") -> "text/plain"
            lower.endsWith(".usfx") || lower.endsWith(".xml") -> "application/xml"
            else -> mimeType
        }
    }

    companion object {
        val supportedExtensionsSummary: String
            get() = ".usfm.zip, .sfm.zip, .pdb, .epub, .pdf, .usfx, .yes"

        fun fromFileName(fileName: String?): BibleFileFormat? {
            val lower = fileName?.trim()?.lowercase(Locale.ROOT).orEmpty()
            if (lower.isEmpty()) return null
            // Check double / archive extensions first so .sfm.zip and .usfx.zip don't collapse to USFM
            return when {
                lower.endsWith(".usfm.zip") || lower.endsWith("_usfm.zip") -> USFM
                lower.endsWith(".sfm.zip") || lower.endsWith("_sfm.zip") -> SFM
                lower.endsWith(".usfx.zip") || lower.endsWith("_usfx.zip") -> USFX
                lower.endsWith(".usfm") -> USFM
                lower.endsWith(".sfm") -> SFM
                lower.endsWith(".usfx") || lower.endsWith(".xml") -> USFX
                lower.endsWith(".pdb") -> PDB
                lower.endsWith(".epub") -> EPUB
                lower.endsWith(".pdf") -> PDF
                lower.endsWith(".yes") -> YES
                lower.endsWith(".zip") -> USFM
                else -> null
            }
        }

        fun fromCode(code: String?): BibleFileFormat? {
            val clean = code?.trim()?.uppercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.label == clean }
        }
    }
}

data class ParsedBibleData(
    val format: BibleFileFormat,
    val suggestedCode: String?,
    val suggestedName: String?,
    val books: Map<String, Map<Int, Map<Int, String>>>
) {
    val bookCount: Int get() = books.size
    val chapterCount: Int get() = books.values.sumOf { it.size }
    val verseCount: Int get() = books.values.sumOf { ch -> ch.values.sumOf { it.size } }
}

object BibleFileParser {

    private val USFM_INLINE_NOTE_REGEX = Regex("""\\(?:f|fe|x)\b.*?\\(?:f|fe|x)\*""", RegexOption.DOT_MATCHES_ALL)
    private val USFM_FIG_REGEX = Regex("""\\fig\b.*?\\fig\*""", RegexOption.DOT_MATCHES_ALL)
    private val USFM_WORD_ATTR_WRAP_REGEX = Regex("""\\(?:\+)?(?:w|rb|wh|wg|wa)\s+([^|\\]+)\|[^\\]*\\(?:\+)?(?:w|rb|wh|wg|wa)\*""")
    private val USFM_TAG_CLEANUP_REGEX = Regex("""\\(?:\+)?[a-zA-Z0-9]+\*""")
    private val USFM_OPEN_MARKER_REGEX = Regex("""\\(?:\+)?([a-zA-Z0-9]+)\s*""")
    private val USFM_INLINE_VERSE_SPLIT_REGEX = Regex("""(?<!\n)\s+(?=\\v\s+\d)""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val SPACE_BEFORE_PUNCT_REGEX = Regex("""\s+([,.;:!?)])""")
    private val VERSE_RANGE_REGEX = Regex("""^(\d{1,3})[a-zA-Z]?(?:\s*[-–—]\s*(\d{1,3})[a-zA-Z]?)?""")
    private val FILE_NAME_BOOK_TOKEN_REGEX = Regex("""(?:^\d{1,3}[\s._-]*)?([1-3]?[A-Za-z]{2,12})(?:[\s._-]|$)""")
    private val FILE_NAME_CHAPTER_REGEX = Regex("""([1-3]?[A-Za-z]{2,4})[-_]?(\d{1,3})(?:\.x?html?)$""", RegexOption.IGNORE_CASE)

    private val CHAPTER_HEADER_REGEX = Regex(
        """^(?:chapter|fasal|pasal|bab|ch\.?)\s+(\d{1,3})\b(?:\s*[:\-–—.]\s*.*)?$""",
        RegexOption.IGNORE_CASE
    )
    private val INLINE_REF_REGEX = Regex(
        """^((?:[1-3I]{1,3}\s+)?[A-Za-z][A-Za-z'\-\s]{1,28}?)\s+(\d{1,3})\s*[:.]\s*(\d{1,3})\s+(.+)$"""
    )
    private val LINE_VERSE_REGEX = Regex(
        """^(?:\[(\d{1,3})\]|(\d{1,3})[.)\s])\s*(.+)$"""
    )
    private val BOOK_CHAPTER_HEADER_REGEX = Regex(
        """^((?:[1-3I]{1,3}\s+)?[A-Za-z][A-Za-z'\-\s]{1,28}?)\s+(\d{1,3})$"""
    )
    private val STANDALONE_PAGE_NUM_REGEX = Regex("""^(?:-\s*)?\d{1,4}(?:\s*-)?$|^page\s+\d{1,4}(?:\s+of\s+\d{1,4})?$""", RegexOption.IGNORE_CASE)
    private val HYPHEN_LINE_BREAK_REGEX = Regex("""([A-Za-z]{2,})-\n([a-z]{2,})""")
    private val INLINE_EMBEDDED_VERSE_REGEX = Regex("""([.!?;:"”’])\s+(\d{1,3})\s+(?=[A-Z“‘"'(])""")

    private val SCRIPT_STYLE_REGEX = Regex(
        """<(script|style)\b[^>]*>.*?</\1>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val EPUB_FOOTNOTE_REGEX = Regex(
        """<(span|aside|div|sup)\b[^>]*(?:class\s*=\s*"[^"]*(?:footnote|notemark|endnote|ftnote|xref)[^"]*"|epub:type\s*=\s*"[^"]*(?:footnote|noteref|endnote)[^"]*")[^>]*>.*?</\1>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val EPUB_SELF_CLOSING_NOTEMARK_REGEX = Regex(
        """<a\b[^>]*class\s*=\s*"[^"]*notemark[^"]*"[^>]*>.*?</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val EPUB_VERSE_SPAN_REGEX = Regex(
        """<(?:span|sup|a)\b[^>]*(?:class\s*=\s*"[^"]*\b(?:verse|v|ver)\b[^"]*"|id\s*=\s*"[vV]\d+(?:[-_]\d+)?")[^>]*>\s*(\d{1,3}(?:\s*[-–—]\s*\d{1,3})?)\s*</(?:span|sup|a)>""",
        RegexOption.IGNORE_CASE
    )
    private val EPUB_CHAPTER_LABEL_REGEX = Regex(
        """<(?:div|h[1-3]|p|span)\b[^>]*class\s*=\s*"[^"]*\b(?:chapterlabel|chapternum|chapter|c)\b[^"]*"[^>]*>(.*?)</(?:div|h[1-3]|p|span)>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val EPUB_HEADING_REGEX = Regex(
        """<(?:div|h1|h2|title)\b[^>]*(?:class\s*=\s*"[^"]*\b(?:mt\d?|title|bookname)\b[^"]*"|>)([^<]{2,60})</(?:div|h1|h2|title)>""",
        RegexOption.IGNORE_CASE
    )
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val HTML_BREAK_REGEX = Regex("""<\s*(?:br|/p|/div|/h[1-6]|/li|/tr)\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val NATURAL_ORDER_REGEX = Regex("""(\d+|\D+)""")

    private val BOOK_ALIAS_LOOKUP: Map<String, String> by lazy {
        val map = LinkedHashMap<String, String>()
        BibleVerseDetector.allBooks.forEach { book ->
            fun register(raw: String) {
                val key = normalizeBookAlias(raw)
                if (key.isNotEmpty()) map.putIfAbsent(key, book.usfmCode)
            }
            register(book.usfmCode)
            register(book.englishName)
            register(book.malayName)
            register(book.dusunName)
            book.aliases.forEach(::register)
        }
        map
    }

    private fun normalizeBookAlias(raw: String): String {
        return raw.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("""[.'’]"""), "")
            .replace(Regex("""\s+"""), " ")
    }

    internal fun resolveBookUsfm(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val clean = normalizeBookAlias(raw)
        if (clean.isEmpty()) return null
        BOOK_ALIAS_LOOKUP[clean]?.let { return it }
        val compact = clean.replace("-", " ").replace("_", " ").replace(Regex("""\s+"""), " ")
        BOOK_ALIAS_LOOKUP[compact]?.let { return it }
        return null
    }

    private fun resolveBookFromEntryName(entryName: String): String? {
        val base = entryName.substringAfterLast('/').substringBeforeLast('.')
        resolveBookUsfm(base)?.let { return it }
        FILE_NAME_BOOK_TOKEN_REGEX.find(base)?.groupValues?.getOrNull(1)?.let { tok ->
            resolveBookUsfm(tok)?.let { return it }
        }
        val parts = base.split('-', '_', '.', ' ')
        for (part in parts) {
            if (part.length in 2..12 && part.any { it.isLetter() }) {
                resolveBookUsfm(part)?.let { return it }
            }
        }
        return null
    }

    private fun isZipArchive(file: File): Boolean {
        val header = ByteArray(4)
        return FileInputStream(file).use { it.read(header) == 4 } &&
            header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte() &&
            header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
    }

    private fun naturalCompare(a: String, b: String): Int {
        val partsA = NATURAL_ORDER_REGEX.findAll(a.lowercase(Locale.ROOT)).map { it.value }.toList()
        val partsB = NATURAL_ORDER_REGEX.findAll(b.lowercase(Locale.ROOT)).map { it.value }.toList()
        val len = minOf(partsA.size, partsB.size)
        for (i in 0 until len) {
            val pa = partsA[i]
            val pb = partsB[i]
            if (pa == pb) continue
            val na = pa.toLongOrNull()
            val nb = pb.toLongOrNull()
            return if (na != null && nb != null) na.compareTo(nb) else pa.compareTo(pb)
        }
        return partsA.size.compareTo(partsB.size)
    }

    private fun parseVerseNumberSpec(rawSpec: String): Pair<Int, Int>? {
        val m = VERSE_RANGE_REGEX.find(rawSpec.trim()) ?: return null
        val start = m.groupValues[1].toIntOrNull() ?: return null
        if (start !in 1..200) return null
        val end = m.groupValues[2].toIntOrNull()?.takeIf { it in start..200 } ?: start
        return start to end
    }

    private fun putVerse(
        books: MutableMap<String, MutableMap<Int, MutableMap<Int, String>>>,
        usfm: String,
        chapter: Int,
        verse: Int,
        text: String
    ) {
        if (chapter !in 1..200 || verse !in 1..200) return
        val cleaned = text
            .replace(MULTI_SPACE_REGEX, " ")
            .replace(SPACE_BEFORE_PUNCT_REGEX, "$1")
            .trim()
        if (cleaned.isEmpty()) return
        val chMap = books.getOrPut(usfm) { LinkedHashMap() }
        val vMap = chMap.getOrPut(chapter) { LinkedHashMap() }
        val existing = vMap[verse]
        vMap[verse] = if (existing.isNullOrBlank()) cleaned else "$existing $cleaned".trim()
    }

    private fun baseNameWithoutBibleExtension(fileName: String): String {
        val lower = fileName.lowercase(Locale.ROOT)
        val trimmed = when {
            lower.endsWith(".usfm.zip") -> fileName.dropLast(".usfm.zip".length)
            lower.endsWith(".sfm.zip") -> fileName.dropLast(".sfm.zip".length)
            lower.endsWith(".usfx.zip") -> fileName.dropLast(".usfx.zip".length)
            lower.endsWith("_usfm.zip") -> fileName.dropLast("_usfm.zip".length)
            lower.endsWith("_sfm.zip") -> fileName.dropLast("_sfm.zip".length)
            lower.endsWith("_usfx.zip") -> fileName.dropLast("_usfx.zip".length)
            else -> fileName.substringBeforeLast('.')
        }
        return trimmed.replace('_', ' ').trim()
    }

    suspend fun parseFile(
        context: Context,
        file: File,
        originalFileName: String
    ): Result<ParsedBibleData> = runCatching {
        require(file.exists() && file.canRead() && file.length() > 0L) {
            AppLanguageManager.tr("Fail Alkitab kosong atau tidak dapat dibaca.", "Bible file is empty or unreadable.")
        }

        val format = BibleFileFormat.fromFileName(originalFileName)
            ?: sniffFormatFromFile(file)
            ?: error(
                AppLanguageManager.tr(
                    "Format fail tidak disokong. Gunakan fail: ${BibleFileFormat.supportedExtensionsSummary}",
                    "Unsupported file format. Please use: ${BibleFileFormat.supportedExtensionsSummary}"
                )
            )

        val fallbackName = baseNameWithoutBibleExtension(originalFileName).takeIf { it.isNotBlank() }
        val fallbackCode = suggestCodeFromName(fallbackName)

        val parsed = when (format) {
            BibleFileFormat.USFM, BibleFileFormat.SFM -> parseUsfmOrArchive(file, format, fallbackCode, fallbackName)
            BibleFileFormat.USFX -> parseUsfxOrArchive(file, fallbackCode, fallbackName)
            BibleFileFormat.EPUB -> parseEpubFile(file, fallbackCode, fallbackName)
            BibleFileFormat.PDF -> parsePdfFile(context, file, fallbackCode, fallbackName)
            BibleFileFormat.PDB -> BibleBinaryParsers.parsePdbFile(file, fallbackCode, fallbackName, ::putVerse, ::resolveBookUsfm)
            BibleFileFormat.YES -> BibleBinaryParsers.parseYesFile(file, fallbackCode, fallbackName, ::putVerse)
        }

        if (parsed.books.isEmpty() || parsed.verseCount == 0) {
            error(
                AppLanguageManager.tr(
                    "Tiada ayat Alkitab ditemui dalam fail ${format.label} ini. Pastikan fail mengandungi teks kitab, fasal, dan ayat yang sah.",
                    "No Bible verses could be extracted from this ${format.label} file. Ensure it contains valid book, chapter, and verse text."
                )
            )
        }
        parsed
    }

    private fun sniffFormatFromFile(file: File): BibleFileFormat? {
        val header = ByteArray(16)
        val count = FileInputStream(file).use { it.read(header) }
        if (count < 4) return null
        if (count >= 8 && header.copyOfRange(0, 8).contentEquals(BibleBinaryParsers.YES2_MAGIC)) return BibleFileFormat.YES
        if (count >= 8 && header.copyOfRange(0, 8).contentEquals(BibleBinaryParsers.YES1_MAGIC)) return BibleFileFormat.YES
        if (header[0] == '%'.code.toByte() && header[1] == 'P'.code.toByte() && header[2] == 'D'.code.toByte() && header[3] == 'F'.code.toByte()) {
            return BibleFileFormat.PDF
        }
        if (header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte() && header[2] == 0x03.toByte() && header[3] == 0x04.toByte()) {
            return sniffZipArchiveFormat(file)
        }
        val sample = runCatching {
            file.inputStream().use { s ->
                val buf = ByteArray(minOf(file.length(), 4096L).toInt())
                val read = s.read(buf)
                if (read > 0) String(buf, 0, read, Charsets.UTF_8) else ""
            }
        }.getOrDefault("")
        if (sample.contains("<usfx", ignoreCase = true)) return BibleFileFormat.USFX
        if (Regex("""\\(?:id|c|v)\s+""").containsMatchIn(sample)) return BibleFileFormat.USFM
        return null
    }

    private fun sniffZipArchiveFormat(file: File): BibleFileFormat {
        var hasUsfm = false
        var hasSfm = false
        var hasUsfx = false
        var hasOpf = false
        runCatching {
            ZipInputStream(FileInputStream(file)).use { zip ->
                var inspected = 0
                while (inspected < 120) {
                    val entry = zip.nextEntry ?: break
                    inspected++
                    if (!entry.isDirectory) {
                        val lower = entry.name.lowercase(Locale.ROOT)
                        when {
                            lower.endsWith(".opf") -> hasOpf = true
                            lower.endsWith(".usfx") -> hasUsfx = true
                            lower.endsWith(".sfm") -> hasSfm = true
                            lower.endsWith(".usfm") -> hasUsfm = true
                            lower.endsWith(".xml") && !lower.contains("container.xml") -> {
                                val buf = ByteArray(512)
                                val n = zip.read(buf)
                                if (n > 0 && String(buf, 0, n, Charsets.UTF_8).contains("<usfx", ignoreCase = true)) {
                                    hasUsfx = true
                                }
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
        }
        return when {
            hasOpf -> BibleFileFormat.EPUB
            hasUsfx -> BibleFileFormat.USFX
            hasSfm && !hasUsfm -> BibleFileFormat.SFM
            else -> BibleFileFormat.USFM
        }
    }

    internal fun suggestCodeFromName(name: String?): String? {
        if (name.isNullOrBlank()) return null
        val upper = name.uppercase(Locale.ROOT).replace(Regex("""[^A-Z0-9\s]"""), " ").trim()
        val words = upper.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (words.isEmpty()) return null
        if (words.size == 1 && words.first().length in 2..8) return words.first()
        val acronym = words.take(6).map { it.first() }.joinToString("")
        return acronym.takeIf { it.length in 2..8 }
    }

    // -------------------------------------------------------------------------
    // USFM / SFM (single file OR .usfm.zip / .sfm.zip multi-book archive)
    // -------------------------------------------------------------------------
    internal suspend fun parseUsfmOrArchive(
        file: File,
        format: BibleFileFormat,
        fallbackCode: String?,
        fallbackName: String?
    ): ParsedBibleData {
        val books = LinkedHashMap<String, MutableMap<Int, MutableMap<Int, String>>>()
        var detectedName: String? = null

        if (isZipArchive(file)) {
            val usfmEntries = mutableListOf<Pair<String, ByteArray>>()
            val usfxEntries = mutableListOf<Pair<String, ByteArray>>()
            ZipInputStream(FileInputStream(file)).use { zip ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    val lower = name.lowercase(Locale.ROOT)
                    val isJunk = entry.isDirectory || lower.contains("__macosx/") ||
                        lower.substringAfterLast('/').startsWith("._")
                    if (!isJunk && entry.size <= 32_000_000L) {
                        when {
                            lower.endsWith(".usfm") || lower.endsWith(".sfm") || lower.endsWith(".ptx") -> {
                                usfmEntries.add(name to zip.readBytes())
                            }
                            lower.endsWith(".txt") -> {
                                val bytes = zip.readBytes()
                                val sample = String(bytes, 0, minOf(bytes.size, 2048), Charsets.UTF_8)
                                if (Regex("""\\(?:id|c|v)\s+""").containsMatchIn(sample)) {
                                    usfmEntries.add(name to bytes)
                                }
                            }
                            lower.endsWith(".usfx") || lower.endsWith(".xml") -> {
                                val bytes = zip.readBytes()
                                val sample = String(bytes, 0, minOf(bytes.size, 2048), Charsets.UTF_8)
                                if (sample.contains("<usfx", ignoreCase = true)) {
                                    usfxEntries.add(name to bytes)
                                }
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }

            if (usfmEntries.isEmpty() && usfxEntries.isNotEmpty()) {
                usfxEntries.sortWith { a, b -> naturalCompare(a.first, b.first) }
                for ((_, bytes) in usfxEntries) {
                    currentCoroutineContext().ensureActive()
                    parseUsfxStreamInto(stripUtf8Bom(bytes), books)?.let {
                        if (detectedName == null) detectedName = it
                    }
                }
                return ParsedBibleData(
                    format = BibleFileFormat.USFX,
                    suggestedCode = fallbackCode,
                    suggestedName = detectedName ?: fallbackName,
                    books = books
                )
            }

            usfmEntries.sortWith { a, b -> naturalCompare(a.first, b.first) }
            for ((entryName, bytes) in usfmEntries) {
                currentCoroutineContext().ensureActive()
                val text = decodeTextBytesCleanly(bytes)
                val fallbackBook = resolveBookFromEntryName(entryName)
                parseUsfmTextInto(text, books, fallbackBook)?.let {
                    if (detectedName == null) detectedName = it
                }
            }
        } else {
            val text = decodeTextBytesCleanly(file.readBytes())
            val fallbackBook = resolveBookFromEntryName(file.name)
            detectedName = parseUsfmTextInto(text, books, fallbackBook)
        }

        return ParsedBibleData(
            format = format,
            suggestedCode = fallbackCode,
            suggestedName = detectedName ?: fallbackName,
            books = books
        )
    }

    internal fun parseUsfmText(rawText: String, format: BibleFileFormat = BibleFileFormat.USFM): ParsedBibleData {
        val books = LinkedHashMap<String, MutableMap<Int, MutableMap<Int, String>>>()
        val detectedName = parseUsfmTextInto(rawText, books, null)
        return ParsedBibleData(
            format = format,
            suggestedCode = null,
            suggestedName = detectedName,
            books = books
        )
    }

    private fun parseUsfmTextInto(
        rawText: String,
        books: MutableMap<String, MutableMap<Int, MutableMap<Int, String>>>,
        fallbackBookUsfm: String?
    ): String? {
        var currentBook: String? = fallbackBookUsfm
        var currentChapter = 0
        var currentVerse = 0
        var currentVerseEnd = 0
        val currentText = StringBuilder()
        var detectedTitle: String? = null

        fun flushVerse() {
            val b = currentBook
            if (b != null && currentChapter > 0 && currentVerse > 0 && currentText.isNotEmpty()) {
                val cleaned = cleanUsfmVerseText(currentText.toString())
                if (cleaned.isNotEmpty()) {
                    val formatted = if (currentVerseEnd > currentVerse) {
                        "(vv. $currentVerse–$currentVerseEnd) $cleaned"
                    } else {
                        cleaned
                    }
                    putVerse(books, b, currentChapter, currentVerse, formatted)
                }
            }
            currentText.setLength(0)
        }

        val normalized = rawText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .flatMap { rawLine ->
                // Split lines that bundle paragraph + inline \v markers (e.g. "\p \v 1 In the beginning...")
                USFM_INLINE_VERSE_SPLIT_REGEX.split(rawLine).asSequence()
            }

        for (rawLine in normalized) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("\\")) {
                val firstSpace = line.indexOfFirst { it.isWhitespace() }
                val marker = if (firstSpace < 0) line.substring(1) else line.substring(1, firstSpace)
                val rest = if (firstSpace < 0) "" else line.substring(firstSpace + 1).trim()
                val baseMarker = marker.trimEnd('1', '2', '3', '4', '5', '6', '7', '8', '9', '0')

                when {
                    marker == "id" -> {
                        flushVerse()
                        val tokens = rest.split(Regex("""\s+""")).filter { it.isNotBlank() }
                        currentBook = resolveBookUsfm(tokens.firstOrNull()) ?: fallbackBookUsfm
                        if (detectedTitle == null && tokens.size > 1) {
                            val titleCandidate = tokens.drop(1)
                                .joinToString(" ")
                                .trimStart('-', '–', '—', ' ')
                                .trim()
                            detectedTitle = titleCandidate.takeIf { it.length in 3..80 }
                        }
                        currentChapter = 0
                        currentVerse = 0
                        currentVerseEnd = 0
                    }
                    marker == "h" || marker == "toc2" || marker == "mt" || marker == "mt1" -> {
                        if (currentBook == null) {
                            currentBook = resolveBookUsfm(rest)
                        }
                    }
                    marker == "c" -> {
                        flushVerse()
                        val chNum = rest.takeWhile { it.isDigit() }.toIntOrNull()
                        if (chNum != null && chNum in 1..200) {
                            currentChapter = chNum
                            currentVerse = 0
                            currentVerseEnd = 0
                        }
                    }
                    marker == "v" -> {
                        flushVerse()
                        val firstTokenSpace = rest.indexOfFirst { it.isWhitespace() }
                        val numSpec = if (firstTokenSpace > 0) rest.substring(0, firstTokenSpace) else rest
                        val body = if (firstTokenSpace > 0) rest.substring(firstTokenSpace + 1).trim() else ""
                        val range = parseVerseNumberSpec(numSpec)
                        if (range != null) {
                            currentVerse = range.first
                            currentVerseEnd = range.second
                            if (body.isNotEmpty()) currentText.append(body)
                        }
                    }
                    baseMarker in setOf("p", "m", "q", "pi", "pm", "pmo", "pmc", "pmr", "pc", "pr", "li", "nb", "mi", "po", "qm", "qr", "qc") -> {
                        if (currentVerse > 0 && rest.isNotEmpty()) {
                            if (currentText.isNotEmpty()) currentText.append(' ')
                            currentText.append(rest)
                        }
                    }
                    baseMarker in setOf("s", "ms", "mr", "r", "d", "sp", "rem", "ide", "sts", "cl", "toc", "mt", "is", "ip", "im", "io", "iot", "b", "cp") -> {
                        if (baseMarker != "b") {
                            flushVerse()
                            currentVerse = 0
                            currentVerseEnd = 0
                        }
                    }
                    else -> {
                        if (currentVerse > 0 && rest.isNotEmpty() && !marker.endsWith("*")) {
                            if (currentText.isNotEmpty()) currentText.append(' ')
                            currentText.append(line)
                        }
                    }
                }
            } else if (currentVerse > 0) {
                if (currentText.isNotEmpty()) currentText.append(' ')
                currentText.append(line)
            }
        }
        flushVerse()
        return detectedTitle
    }

    private fun cleanUsfmVerseText(raw: String): String {
        var text = raw
        text = USFM_INLINE_NOTE_REGEX.replace(text, " ")
        text = USFM_FIG_REGEX.replace(text, " ")
        // Unwrap USFM 3.0 word-level attributes (\w word|lemma="..." strong="..."\w*) before stripping tags
        text = USFM_WORD_ATTR_WRAP_REGEX.replace(text) { m -> m.groupValues[1] }
        text = USFM_TAG_CLEANUP_REGEX.replace(text, "")
        text = USFM_OPEN_MARKER_REGEX.replace(text) { m ->
            val tag = m.groupValues[1]
            if (tag in setOf("p", "q", "q1", "q2", "q3", "m", "b", "li")) " " else ""
        }
        return text
            .replace(MULTI_SPACE_REGEX, " ")
            .replace(SPACE_BEFORE_PUNCT_REGEX, "$1")
            .trim()
    }

    // -------------------------------------------------------------------------
    // USFX XML parser (single .usfx/.xml OR .usfx.zip archive)
    // -------------------------------------------------------------------------
    private suspend fun parseUsfxOrArchive(
        file: File,
        fallbackCode: String?,
        fallbackName: String?
    ): ParsedBibleData {
        if (!isZipArchive(file)) {
            return parseUsfxStream(ByteArrayInputStream(stripUtf8Bom(file.readBytes())), fallbackCode, fallbackName)
        }
        val books = LinkedHashMap<String, MutableMap<Int, MutableMap<Int, String>>>()
        var detectedName: String? = null
        val entries = mutableListOf<Pair<String, ByteArray>>()
        ZipInputStream(FileInputStream(file)).use { zip ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val entry = zip.nextEntry ?: break
                val lower = entry.name.lowercase(Locale.ROOT)
                val isJunk = entry.isDirectory || lower.contains("__macosx/") ||
                    lower.substringAfterLast('/').startsWith("._")
                if (!isJunk && (lower.endsWith(".usfx") || lower.endsWith(".xml")) && entry.size <= 64_000_000L) {
                    entries.add(entry.name to zip.readBytes())
                }
                zip.closeEntry()
            }
        }
        entries.sortWith { a, b -> naturalCompare(a.first, b.first) }
        for ((_, bytes) in entries) {
            currentCoroutineContext().ensureActive()
            parseUsfxStreamInto(stripUtf8Bom(bytes), books)?.let {
                if (detectedName == null) detectedName = it
            }
        }
        return ParsedBibleData(
            format = BibleFileFormat.USFX,
            suggestedCode = fallbackCode,
            suggestedName = detectedName ?: fallbackName,
            books = books
        )
    }

    internal suspend fun parseUsfxStream(
        input: InputStream,
        fallbackCode: String? = null,
        fallbackName: String? = null
    ): ParsedBibleData {
        val books = LinkedHashMap<String, MutableMap<Int, MutableMap<Int, String>>>()
        val detectedName = parseUsfxStreamInto(stripUtf8Bom(input.readBytes()), books)
        return ParsedBibleData(
            format = BibleFileFormat.USFX,
            suggestedCode = fallbackCode,
            suggestedName = detectedName ?: fallbackName,
            books = books
        )
    }

    private suspend fun parseUsfxStreamInto(
        bytes: ByteArray,
        books: MutableMap<String, MutableMap<Int, MutableMap<Int, String>>>
    ): String? {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var currentBook: String? = null
        var currentChapter = 0
        var currentVerse = 0
        var currentVerseEnd = 0
        val verseBuf = StringBuilder()
        var skipDepth = 0
        var detectedName: String? = null

        fun flushVerse() {
            val b = currentBook
            if (b != null && currentChapter > 0 && currentVerse > 0 && verseBuf.isNotEmpty()) {
                val raw = verseBuf.toString().replace(MULTI_SPACE_REGEX, " ").trim()
                if (raw.isNotEmpty()) {
                    val formatted = if (currentVerseEnd > currentVerse) {
                        "(vv. $currentVerse–$currentVerseEnd) $raw"
                    } else {
                        raw
                    }
                    putVerse(books, b, currentChapter, currentVerse, formatted)
                }
            }
            verseBuf.setLength(0)
        }

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            currentCoroutineContext().ensureActive()
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.lowercase(Locale.ROOT)
                    if (skipDepth > 0) {
                        skipDepth++
                    } else {
                        when (tag) {
                            "f", "fe", "x", "note", "s", "h", "toc", "id", "rem", "d", "rq", "fig" -> {
                                skipDepth = 1
                            }
                            "book" -> {
                                flushVerse()
                                val idAttr = parser.getAttributeValue(null, "id")
                                currentBook = resolveBookUsfm(idAttr)
                                currentChapter = 0
                                currentVerse = 0
                                currentVerseEnd = 0
                            }
                            "c" -> {
                                flushVerse()
                                val chNum = parser.getAttributeValue(null, "id")
                                    ?.takeWhile { it.isDigit() }?.toIntOrNull()
                                if (chNum != null && chNum in 1..200) {
                                    currentChapter = chNum
                                    currentVerse = 0
                                    currentVerseEnd = 0
                                }
                            }
                            "v" -> {
                                flushVerse()
                                val range = parser.getAttributeValue(null, "id")?.let(::parseVerseNumberSpec)
                                if (range != null) {
                                    currentVerse = range.first
                                    currentVerseEnd = range.second
                                }
                            }
                            "ve" -> {
                                flushVerse()
                                currentVerse = 0
                                currentVerseEnd = 0
                            }
                            "p", "q", "m", "br", "l", "b" -> {
                                if (currentVerse > 0 && verseBuf.isNotEmpty()) verseBuf.append(' ')
                            }
                            "wj", "add", "nd", "qt", "it", "bd" -> {
                                if (currentVerse > 0 && verseBuf.isNotEmpty() && !verseBuf.last().isWhitespace()) {
                                    verseBuf.append(' ')
                                }
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (skipDepth == 0 && currentVerse > 0) {
                        val t = parser.text
                        if (!t.isNullOrEmpty()) {
                            verseBuf.append(t)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (skipDepth > 0) {
                        skipDepth--
                    } else if (parser.name.equals("book", ignoreCase = true)) {
                        flushVerse()
                        currentVerse = 0
                        currentVerseEnd = 0
                    } else if (parser.name.equals("v", ignoreCase = true)) {
                        if (verseBuf.isNotEmpty()) {
                            flushVerse()
                            currentVerse = 0
                            currentVerseEnd = 0
                        }
                    }
                }
            }
            event = parser.next()
        }
        flushVerse()
        return detectedName
    }

    // -------------------------------------------------------------------------
    // EPUB parser (OPF spine + eBible.org XHTML verse markup + embedded USFX)
    // -------------------------------------------------------------------------
    internal suspend fun parseEpubFile(
        file: File,
        fallbackCode: String?,
        fallbackName: String?
    ): ParsedBibleData {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(FileInputStream(file)).use { zip ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    val name = entry.name.replace('\\', '/')
                    val lower = name.lowercase(Locale.ROOT)
                    if (lower.endsWith(".xml") || lower.endsWith(".opf") ||
                        lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm")
                    ) {
                        if (entry.size <= 16_000_000L) {
                            entries[name] = zip.readBytes()
                        }
                    }
                }
                zip.closeEntry()
            }
        }

        val orderedPaths = resolveEpubSpinePaths(entries)
        val combinedText = StringBuilder()
        var epubTitle: String? = null

        val opfEntry = entries.entries.firstOrNull { it.key.endsWith(".opf", ignoreCase = true) }
        if (opfEntry != null) {
            val opfText = opfEntry.value.toString(Charsets.UTF_8)
            Regex("""<dc:title[^>]*>(.*?)</dc:title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(opfText)?.groupValues?.getOrNull(1)?.let { raw ->
                    epubTitle = stripHtmlToPlainText(raw).takeIf { it.isNotBlank() && it.length <= 100 }
                }
        }

        val structuredBooks = LinkedHashMap<String, MutableMap<Int, MutableMap<Int, String>>>()

        for (path in orderedPaths) {
            currentCoroutineContext().ensureActive()
            val bytes = entries[path] ?: continue
            val raw = decodeTextBytesCleanly(bytes)
            if (raw.contains("<usfx", ignoreCase = true)) {
                val usfxData = parseUsfxStream(ByteArrayInputStream(bytes), fallbackCode, epubTitle ?: fallbackName)
                if (usfxData.verseCount > 0) {
                    return usfxData.copy(format = BibleFileFormat.EPUB)
                }
            }

            // Try eBible.org / Haiola XHTML structured verse spans first
            parseEpubXhtmlVersesInto(path, raw, structuredBooks)

            val plain = stripHtmlToPlainText(stripEpubFootnotes(raw))
            if (plain.isNotBlank()) {
                combinedText.appendLine(plain)
                combinedText.appendLine()
            }
        }

        val finalBooks = if (structuredBooks.values.sumOf { ch -> ch.values.sumOf { it.size } } > 0) {
            structuredBooks
        } else {
            parseStructuredPlainText(combinedText.toString())
        }

        return ParsedBibleData(
            format = BibleFileFormat.EPUB,
            suggestedCode = fallbackCode,
            suggestedName = epubTitle ?: fallbackName,
            books = finalBooks
        )
    }

    private fun parseEpubXhtmlVersesInto(
        path: String,
        rawHtml: String,
        books: MutableMap<String, MutableMap<Int, MutableMap<Int, String>>>
    ) {
        val cleanedHtml = stripEpubFootnotes(SCRIPT_STYLE_REGEX.replace(rawHtml, " "))
        val matches = EPUB_VERSE_SPAN_REGEX.findAll(cleanedHtml).toList()
        if (matches.isEmpty()) return

        val fileName = path.substringAfterLast('/')
        val fileMatch = FILE_NAME_CHAPTER_REGEX.find(fileName)
        var bookUsfm = fileMatch?.groupValues?.getOrNull(1)?.let(::resolveBookUsfm)
            ?: resolveBookFromEntryName(fileName)
        var chapterNum = fileMatch?.groupValues?.getOrNull(2)?.toIntOrNull()?.takeIf { it in 1..200 } ?: 0

        if (bookUsfm == null) {
            EPUB_HEADING_REGEX.findAll(cleanedHtml).forEach { hm ->
                if (bookUsfm == null) {
                    val headingText = hm.groupValues[1].trim()
                    val bh = BOOK_CHAPTER_HEADER_REGEX.matchEntire(headingText)
                    if (bh != null) {
                        bookUsfm = resolveBookUsfm(bh.groupValues[1])
                        if (chapterNum == 0) chapterNum = bh.groupValues[2].toIntOrNull()?.takeIf { it in 1..200 } ?: 0
                    } else {
                        bookUsfm = resolveBookUsfm(headingText)
                    }
                }
            }
        }
        if (chapterNum == 0) {
            EPUB_CHAPTER_LABEL_REGEX.find(cleanedHtml)?.groupValues?.getOrNull(1)?.let { label ->
                val digits = Regex("""\d{1,3}""").find(stripHtmlToPlainText(label))?.value?.toIntOrNull()
                if (digits != null && digits in 1..200) chapterNum = digits
            }
        }
        val activeBook = bookUsfm ?: return
        val activeChapter = chapterNum.takeIf { it in 1..200 } ?: 1

        for (i in matches.indices) {
            val match = matches[i]
            val range = parseVerseNumberSpec(match.groupValues[1]) ?: continue
            val contentStart = match.range.last + 1
            val contentEnd = if (i + 1 < matches.size) matches[i + 1].range.first else cleanedHtml.length
            val slice = cleanedHtml.substring(contentStart, contentEnd)
            val text = stripHtmlToPlainText(slice).replace(MULTI_SPACE_REGEX, " ").trim()
            if (text.isNotEmpty()) {
                val formatted = if (range.second > range.first) {
                    "(vv. ${range.first}–${range.second}) $text"
                } else {
                    text
                }
                putVerse(books, activeBook, activeChapter, range.first, formatted)
            }
        }
    }

    private fun stripEpubFootnotes(rawHtml: String): String {
        val step1 = EPUB_FOOTNOTE_REGEX.replace(rawHtml, " ")
        return EPUB_SELF_CLOSING_NOTEMARK_REGEX.replace(step1, " ")
    }

    private fun resolveZipRelativePath(baseDir: String, href: String): String {
        val decoded = runCatching { URLDecoder.decode(href.substringBefore('#'), "UTF-8") }
            .getOrDefault(href.substringBefore('#'))
        val combined = if (baseDir.isEmpty()) decoded else "$baseDir/$decoded"
        val parts = ArrayDeque<String>()
        for (segment in combined.replace('\\', '/').split('/')) {
            when {
                segment.isEmpty() || segment == "." -> Unit
                segment == ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(segment)
            }
        }
        return parts.joinToString("/")
    }

    private fun resolveEpubSpinePaths(entries: Map<String, ByteArray>): List<String> {
        val lowercaseLookup = entries.keys.associateBy { it.lowercase(Locale.ROOT) }
        val containerBytes = lowercaseLookup["meta-inf/container.xml"]?.let { entries[it] }
        val opfPath = containerBytes?.let { bytes ->
            val xml = bytes.toString(Charsets.UTF_8)
            Regex("""full-path\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
                .find(xml)?.groupValues?.getOrNull(1)
                ?.let { raw -> lowercaseLookup[raw.lowercase(Locale.ROOT)] ?: raw }
        } ?: entries.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }

        if (opfPath != null) {
            val opfBytes = entries[opfPath]
            if (opfBytes != null) {
                val opfDir = opfPath.substringBeforeLast('/', "")
                val xml = opfBytes.toString(Charsets.UTF_8)
                val manifest = HashMap<String, String>()
                Regex("""<item\b([^>]+)/?>""", RegexOption.IGNORE_CASE).findAll(xml).forEach { m ->
                    val attrs = m.groupValues[1]
                    val id = Regex("""id\s*=\s*"([^"]+)"""").find(attrs)?.groupValues?.getOrNull(1)
                    val href = Regex("""href\s*=\s*"([^"]+)"""").find(attrs)?.groupValues?.getOrNull(1)
                    if (id != null && href != null) {
                        val normalized = resolveZipRelativePath(opfDir, href)
                        val actualKey = if (entries.containsKey(normalized)) {
                            normalized
                        } else {
                            lowercaseLookup[normalized.lowercase(Locale.ROOT)] ?: normalized
                        }
                        manifest[id] = actualKey
                    }
                }
                val spine = mutableListOf<String>()
                Regex("""<itemref\b[^>]*idref\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE).findAll(xml).forEach { m ->
                    val target = manifest[m.groupValues[1]]
                    if (target != null && entries.containsKey(target)) {
                        spine.add(target)
                    }
                }
                if (spine.isNotEmpty()) return spine
            }
        }

        return entries.keys
            .filter { k ->
                val l = k.lowercase(Locale.ROOT)
                l.endsWith(".xhtml") || l.endsWith(".html") || l.endsWith(".htm")
            }
            .sortedWith(::naturalCompare)
    }

    internal fun stripHtmlToPlainText(rawHtml: String): String {
        val noScripts = SCRIPT_STYLE_REGEX.replace(rawHtml, " ")
        val withBreaks = HTML_BREAK_REGEX.replace(noScripts, "\n")
        val noTags = HTML_TAG_REGEX.replace(withBreaks, " ")
        return Html.fromHtml(noTags, Html.FROM_HTML_MODE_LEGACY).toString()
            .replace('\u00A0', ' ')
            .lines()
            .map { it.replace(MULTI_SPACE_REGEX, " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    // -------------------------------------------------------------------------
    // PDF parser (uses bundled pdfbox-android with reading-order sorting)
    // -------------------------------------------------------------------------
    private suspend fun parsePdfFile(
        context: Context,
        file: File,
        fallbackCode: String?,
        fallbackName: String?
    ): ParsedBibleData {
        PDFBoxResourceLoader.init(context.applicationContext ?: context)
        val combined = StringBuilder()
        var pdfTitle: String? = null

        PDDocument.load(file).use { doc ->
            pdfTitle = doc.documentInformation?.title?.trim()?.takeIf { it.length in 2..100 }
            val totalPages = doc.numberOfPages
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
            }
            val chunkSize = 25
            var startPage = 1
            while (startPage <= totalPages) {
                currentCoroutineContext().ensureActive()
                val endPage = minOf(startPage + chunkSize - 1, totalPages)
                stripper.startPage = startPage
                stripper.endPage = endPage
                val chunkText = stripper.getText(doc)
                if (!chunkText.isNullOrBlank()) {
                    combined.appendLine(cleanPdfExtractedText(chunkText))
                }
                startPage = endPage + 1
            }
        }

        val books = parseStructuredPlainText(combined.toString())
        return ParsedBibleData(
            format = BibleFileFormat.PDF,
            suggestedCode = fallbackCode,
            suggestedName = pdfTitle ?: fallbackName,
            books = books
        )
    }

    internal fun cleanPdfExtractedText(raw: String): String {
        val dehyphenated = HYPHEN_LINE_BREAK_REGEX.replace(
            raw.replace("\r\n", "\n").replace('\r', '\n'),
            "$1$2"
        )
        return dehyphenated.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !STANDALONE_PAGE_NUM_REGEX.matches(it) }
            .map { line -> INLINE_EMBEDDED_VERSE_REGEX.replace(line, "$1\n$2 ") }
            .joinToString("\n")
    }

    // -------------------------------------------------------------------------
    // Delegating helpers for existing unit tests
    // -------------------------------------------------------------------------
    internal fun decompressPalmDocLz77(input: ByteArray): ByteArray =
        BibleBinaryParsers.decompressPalmDocLz77(input)

    internal fun decompressSnappyBlock(input: ByteArray): ByteArray? =
        BibleBinaryParsers.decompressSnappyBlock(input)

    // -------------------------------------------------------------------------
    // Structured plain text parser (shared by EPUB, PDF, PDB, YES fallback)
    // -------------------------------------------------------------------------
    internal fun parseStructuredPlainText(rawText: String): Map<String, Map<Int, Map<Int, String>>> {
        val books = LinkedHashMap<String, MutableMap<Int, MutableMap<Int, String>>>()
        var currentBook: String? = null
        var currentChapter = 0
        var lastVerse = 0

        val normalized = rawText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')

        for (rawLine in normalized.lineSequence()) {
            val line = rawLine.replace(MULTI_SPACE_REGEX, " ").trim()
            if (line.isEmpty()) continue

            val inlineMatch = INLINE_REF_REGEX.matchEntire(line)
            if (inlineMatch != null) {
                val resolved = resolveBookUsfm(inlineMatch.groupValues[1])
                val ch = inlineMatch.groupValues[2].toIntOrNull()
                val v = inlineMatch.groupValues[3].toIntOrNull()
                val text = inlineMatch.groupValues[4].trim()
                if (resolved != null && ch != null && ch in 1..200 && v != null && v in 1..200 && text.isNotEmpty()) {
                    currentBook = resolved
                    currentChapter = ch
                    lastVerse = v
                    putVerse(books, resolved, ch, v, text)
                    continue
                }
            }

            val bookChMatch = BOOK_CHAPTER_HEADER_REGEX.matchEntire(line)
            if (bookChMatch != null) {
                val resolved = resolveBookUsfm(bookChMatch.groupValues[1])
                val ch = bookChMatch.groupValues[2].toIntOrNull()
                if (resolved != null && ch != null && ch in 1..200) {
                    currentBook = resolved
                    currentChapter = ch
                    lastVerse = 0
                    continue
                }
            }

            if (line.length <= 32) {
                val resolvedBook = resolveBookUsfm(line)
                if (resolvedBook != null) {
                    currentBook = resolvedBook
                    currentChapter = 1
                    lastVerse = 0
                    continue
                }
            }

            val chMatch = CHAPTER_HEADER_REGEX.matchEntire(line)
            if (chMatch != null) {
                val ch = chMatch.groupValues[1].toIntOrNull()
                if (ch != null && ch in 1..200) {
                    currentChapter = ch
                    lastVerse = 0
                    continue
                }
            }

            val activeBook = currentBook
            if (activeBook != null && currentChapter > 0) {
                val lm = LINE_VERSE_REGEX.matchEntire(line)
                if (lm != null) {
                    val vNum = (lm.groupValues[1].ifEmpty { lm.groupValues[2] }).toIntOrNull()
                    val body = lm.groupValues[3].trim()
                    if (vNum != null && vNum in 1..200 && body.isNotEmpty() && body.any { it.isLetter() }) {
                        if (lastVerse == 0 || vNum <= lastVerse + 10) {
                            lastVerse = vNum
                            putVerse(books, activeBook, currentChapter, vNum, body)
                            continue
                        }
                    }
                }
                if (lastVerse > 0 && line.any { it.isLetter() }) {
                    putVerse(books, activeBook, currentChapter, lastVerse, line)
                }
            }
        }
        return books
    }

    private fun stripUtf8Bom(bytes: ByteArray): ByteArray {
        return if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            bytes.copyOfRange(3, bytes.size)
        } else {
            bytes
        }
    }

    internal fun decodeTextBytesCleanly(bytes: ByteArray): String {
        val cleanBytes = stripUtf8Bom(bytes)
        val utf8 = String(cleanBytes, Charsets.UTF_8)
        val hasBadReplacements = utf8.count { it == '\uFFFD' } > maxOf(4, utf8.length / 50)
        val raw = if (hasBadReplacements) String(cleanBytes, Charsets.ISO_8859_1) else utf8
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch == '\n' || ch == '\r' || ch == '\t' -> sb.append(ch)
                ch.code >= 0x20 -> sb.append(ch)
                else -> sb.append(' ')
            }
        }
        return sb.toString()
    }
}
