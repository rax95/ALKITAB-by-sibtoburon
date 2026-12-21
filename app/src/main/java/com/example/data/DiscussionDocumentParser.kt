package com.example.data

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.ui.i18n.AppLanguageManager
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.StringWriter
import java.nio.charset.Charset
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream
import kotlin.math.abs

enum class DiscussionDocumentType {
    PDF,
    TXT,
    DOCX,
    PPTX
}

data class ParsedDocParagraph(
    val id: String,
    val text: String,
    val isHeading: Boolean = false,
    val isSubheading: Boolean = false,
    val isBullet: Boolean = false,
    val isPageDivider: Boolean = false,
    val pageNumber: Int? = null,
    val bibleContextHint: String? = null,
    val detectedVerses: List<DetectedBibleVerseMatch> = emptyList()
)

data class DocumentVerseLocation(
    val match: DetectedBibleVerseMatch,
    val pageNumber: Int? = null,
    val paragraphIndex: Int? = null,
    val snippet: String = ""
)

data class NormalizedPdfRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

data class PdfPageVerseHighlight(
    val match: DetectedBibleVerseMatch,
    val rects: List<NormalizedPdfRect>
)

data class DocumentPageMarker(
    val pageNumber: Int,
    val paragraphIndex: Int,
    val preview: String = "",
    val verseCount: Int = 0
)

data class ParsedPdfPage(
    val pageNumber: Int, // 1-based
    val extractedText: String,
    val bibleContextHint: String? = null,
    val detectedVerses: List<DetectedBibleVerseMatch> = emptyList(),
    val verseHighlights: List<PdfPageVerseHighlight> = emptyList()
)

sealed interface ParsedDiscussionDocument {
    val fileName: String
    val type: DiscussionDocumentType
    val paragraphs: List<ParsedDocParagraph>
    val verseLocations: List<DocumentVerseLocation>
    val pageCount: Int
    val pageMarkers: List<DocumentPageMarker>

    data class TextDocument(
        override val fileName: String,
        override val type: DiscussionDocumentType,
        override val paragraphs: List<ParsedDocParagraph>,
        val rawPlainText: String,
        override val verseLocations: List<DocumentVerseLocation>,
        override val pageCount: Int = 1,
        override val pageMarkers: List<DocumentPageMarker> = emptyList(),
        val originalVisualDocument: OriginalVisualDocument? = null
    ) : ParsedDiscussionDocument

    data class PdfDocument(
        override val fileName: String,
        val tempPdfFile: File,
        override val pageCount: Int,
        val pages: List<ParsedPdfPage>,
        override val paragraphs: List<ParsedDocParagraph>,
        override val verseLocations: List<DocumentVerseLocation>,
        override val pageMarkers: List<DocumentPageMarker> = emptyList(),
        val extractionWarning: String? = null
    ) : ParsedDiscussionDocument {
        override val type: DiscussionDocumentType get() = DiscussionDocumentType.PDF
    }
}

object DiscussionDocumentParser {

    private const val MAX_DOCX_XML_BYTES = 12 * 1024 * 1024
    private const val MAX_TXT_LINES_PER_BLOCK = 24
    private val pdfBoxInitialized = AtomicBoolean(false)

    private val BULLET_LINE_REGEX = Regex("""^\s*(?:[•●○▪▫◆►▸\-*]|(?:\d{1,3}|[a-zA-Z])[.)])\s+.+""")
    private val STANDALONE_PAGE_NUMBER_REGEX = Regex(
        """^\s*(?:[-–—]?\s*\d{1,4}\s*[-–—]?|(?:page|halaman|hal\.?|muka\s+surat|ms\.?)\s+\d+(?:\s*(?:/|of|daripada)\s*\d+)?)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val SENTENCE_END_REGEX = Regex("""[.!?:"”)\]]\s*$""")
    private val HYPHEN_TAIL_WORD_REGEX = Regex("""([A-Za-z]{2,})-$""")
    private val ALPHA_HEAD_WORD_REGEX = Regex("""^([A-Za-z]{2,})""")

    suspend fun parseDocument(
        context: Context,
        fileName: String,
        mimeType: String,
        rawBytes: ByteArray
    ): Result<ParsedDiscussionDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val docType = resolveType(mimeType, fileName, rawBytes)
            when (docType) {
                DiscussionDocumentType.TXT -> parseTxtDocument(fileName, rawBytes)
                DiscussionDocumentType.DOCX -> parseDocxDocument(fileName, rawBytes)
                DiscussionDocumentType.PPTX -> parsePptxDocument(fileName, rawBytes)
                DiscussionDocumentType.PDF -> parsePdfDocument(context, fileName, rawBytes)
            }
        }
    }

    private fun resolveType(
        mimeType: String,
        fileName: String,
        rawBytes: ByteArray
    ): DiscussionDocumentType {
        val lowerName = fileName.lowercase(Locale.ROOT)
        val lowerMime = mimeType.lowercase(Locale.ROOT)
        val isPdfHeader = rawBytes.size >= 4 &&
            rawBytes[0] == '%'.code.toByte() &&
            rawBytes[1] == 'P'.code.toByte() &&
            rawBytes[2] == 'D'.code.toByte() &&
            rawBytes[3] == 'F'.code.toByte()
        val isZipHeader = rawBytes.size >= 4 &&
            rawBytes[0] == 'P'.code.toByte() &&
            rawBytes[1] == 'K'.code.toByte() &&
            rawBytes[2] == 3.toByte() &&
            rawBytes[3] == 4.toByte()

        return when {
            lowerMime == "application/pdf" || lowerName.endsWith(".pdf") || isPdfHeader ->
                DiscussionDocumentType.PDF
            lowerMime.contains("presentationml") || lowerMime.contains("powerpoint") || lowerName.endsWith(".pptx") ->
                DiscussionDocumentType.PPTX
            lowerMime.contains("wordprocessingml") || lowerName.endsWith(".docx") ->
                DiscussionDocumentType.DOCX
            isZipHeader -> {
                if (hasZipEntryPrefix(rawBytes, "ppt/")) DiscussionDocumentType.PPTX
                else DiscussionDocumentType.DOCX
            }
            else -> DiscussionDocumentType.TXT
        }
    }

    private fun parseTxtDocument(
        fileName: String,
        rawBytes: ByteArray
    ): ParsedDiscussionDocument.TextDocument {
        val decoded = decodeTextBytes(rawBytes)
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')

        val blocks = splitPlainTextIntoBlocks(decoded, smartReflowWrappedProse = true)
        val parsedParagraphs = mutableListOf<ParsedDocParagraph>()
        val verseLocations = mutableListOf<DocumentVerseLocation>()

        var runningHint: String? = null
        blocks.forEachIndexed { idx, blockText ->
            val trimmed = blockText.trim()
            val isBullet = BULLET_LINE_REGEX.matches(trimmed) && !trimmed.contains('\n')
            val isHeading = idx == 0 && trimmed.length in 3..80 && !trimmed.contains('\n') && !trimmed.endsWith('.')
            val verses = BibleVerseDetector.extractDetectedBibleVerses(
                text = trimmed,
                bibleContextHint = runningHint
            )
            verses.forEach { match ->
                verseLocations.add(
                    DocumentVerseLocation(
                        match = match,
                        pageNumber = null,
                        paragraphIndex = idx,
                        snippet = buildSnippetAround(trimmed, match.start, match.endExclusive)
                    )
                )
            }
            parsedParagraphs.add(
                ParsedDocParagraph(
                    id = "txt_$idx",
                    text = trimmed,
                    isHeading = isHeading,
                    isBullet = isBullet,
                    bibleContextHint = runningHint,
                    detectedVerses = verses
                )
            )
            runningHint = BibleVerseDetector.resolveContextHintAfter(trimmed, runningHint)
        }

        val originalDoc = runCatching {
            OriginalOfficeParser.buildOriginalTxtDocument(decoded)
        }.getOrNull()

        return ParsedDiscussionDocument.TextDocument(
            fileName = fileName,
            type = DiscussionDocumentType.TXT,
            paragraphs = parsedParagraphs,
            rawPlainText = decoded,
            verseLocations = deduplicateLocationsPreservingOrder(verseLocations),
            originalVisualDocument = originalDoc
        )
    }

    private fun parseDocxDocument(
        fileName: String,
        rawBytes: ByteArray
    ): ParsedDiscussionDocument.TextDocument {
        if (isLegacyOleOfficeHeader(rawBytes)) {
            throw IllegalArgumentException(
                AppLanguageManager.tr(
                    "Format .doc lama tidak disokong untuk pratonton dalam aplikasi. Gunakan .docx atau PDF.",
                    "Legacy .doc format is not supported for in-app viewing. Please use .docx or PDF."
                )
            )
        }

        val documentXml = extractZipEntryBytes(rawBytes, "word/document.xml")
            ?: throw IllegalArgumentException(
                AppLanguageManager.tr(
                    "Fail .docx ini tidak mengandungi word/document.xml yang sah.",
                    "This .docx file does not contain a valid word/document.xml."
                )
            )

        val rawParagraphs = parseDocxXmlParagraphs(ByteArrayInputStream(documentXml)).toMutableList()
        extractZipEntryBytes(rawBytes, "word/footnotes.xml")?.let { footnotesXml ->
            val footnoteParagraphs = parseDocxXmlParagraphs(ByteArrayInputStream(footnotesXml))
                .filter { it.text.isNotBlank() }
            if (footnoteParagraphs.isNotEmpty()) {
                rawParagraphs.add(
                    RawDocxParagraph(
                        text = AppLanguageManager.tr("Nota Kaki", "Footnotes"),
                        isHeading = false,
                        isSubheading = true,
                        isBullet = false
                    )
                )
                rawParagraphs.addAll(footnoteParagraphs)
            }
        }

        var carryNewPage = false
        val cleanRawParagraphs = buildList {
            rawParagraphs.forEach { raw ->
                val clean = raw.text.trimEnd()
                if (clean.isBlank()) {
                    if (raw.startsNewPage) carryNewPage = true
                } else {
                    val startsPage = isNotEmpty() && (raw.startsNewPage || carryNewPage)
                    add(raw.copy(text = clean, startsNewPage = startsPage))
                    carryNewPage = false
                }
            }
        }

        val hasExplicitBreaks = cleanRawParagraphs.drop(1).any { it.startsNewPage }
        val totalWords = cleanRawParagraphs.sumOf { countWords(it.text) }
        val assignedPages = IntArray(cleanRawParagraphs.size) { 1 }
        var totalPages = 1

        if (cleanRawParagraphs.isNotEmpty()) {
            if (hasExplicitBreaks) {
                var page = 1
                cleanRawParagraphs.forEachIndexed { idx, raw ->
                    if (idx > 0 && raw.startsNewPage) page++
                    assignedPages[idx] = page
                }
                totalPages = page
            } else if (cleanRawParagraphs.size >= 10 && totalWords >= 320) {
                var page = 1
                var pageWords = 0
                var pageParas = 0
                cleanRawParagraphs.forEachIndexed { idx, raw ->
                    val w = countWords(raw.text).coerceAtLeast(1)
                    val breakForHeading = (raw.isHeading || raw.isSubheading) && pageWords >= 160 && pageParas >= 3
                    val breakForLength = pageWords >= 280 && pageParas >= 4
                    if (idx > 0 && (breakForHeading || breakForLength)) {
                        page++
                        pageWords = 0
                        pageParas = 0
                    }
                    assignedPages[idx] = page
                    pageWords += w
                    pageParas++
                }
                totalPages = page
            }
        }

        val parsedParagraphs = mutableListOf<ParsedDocParagraph>()
        val verseLocations = mutableListOf<DocumentVerseLocation>()
        val pageMarkers = mutableListOf<DocumentPageMarker>()
        val pageStartIdxByNum = mutableMapOf<Int, Int>()
        val pagePreviewByNum = mutableMapOf<Int, String>()
        val pageVersesByNum = mutableMapOf<Int, MutableList<DetectedBibleVerseMatch>>()
        var runningHint: String? = null
        var lastOpenedPage = 0

        cleanRawParagraphs.forEachIndexed { idx, raw ->
            val pageNum = assignedPages[idx]
            val clean = raw.text
            val displayText = if (raw.isBullet && !clean.startsWith("•") && !clean.startsWith("-")) {
                "• $clean"
            } else {
                clean
            }

            if (totalPages > 1 && pageNum != lastOpenedPage) {
                pageStartIdxByNum[pageNum] = parsedParagraphs.size
                parsedParagraphs.add(
                    ParsedDocParagraph(
                        id = "docx_hdr_$pageNum",
                        text = AppLanguageManager.tr("Halaman $pageNum", "Page $pageNum"),
                        isPageDivider = true,
                        pageNumber = pageNum
                    )
                )
                lastOpenedPage = pageNum
            } else if (pageNum !in pageStartIdxByNum) {
                pageStartIdxByNum[pageNum] = parsedParagraphs.size
            }

            if (pageNum !in pagePreviewByNum) {
                pagePreviewByNum[pageNum] = buildPagePreview(displayText)
            }

            val paraIndex = parsedParagraphs.size
            val verses = BibleVerseDetector.extractDetectedBibleVerses(
                text = displayText,
                bibleContextHint = runningHint
            )
            pageVersesByNum.getOrPut(pageNum) { mutableListOf() }.addAll(verses)
            verses.forEach { match ->
                verseLocations.add(
                    DocumentVerseLocation(
                        match = match,
                        pageNumber = if (totalPages > 1) pageNum else null,
                        paragraphIndex = paraIndex,
                        snippet = buildSnippetAround(displayText, match.start, match.endExclusive)
                    )
                )
            }
            parsedParagraphs.add(
                ParsedDocParagraph(
                    id = "docx_$paraIndex",
                    text = displayText,
                    isHeading = raw.isHeading,
                    isSubheading = raw.isSubheading,
                    isBullet = raw.isBullet,
                    pageNumber = pageNum,
                    bibleContextHint = runningHint,
                    detectedVerses = verses
                )
            )
            runningHint = BibleVerseDetector.resolveContextHintAfter(displayText, runningHint)
        }

        if (totalPages > 1) {
            for (pageNum in 1..totalPages) {
                val pVerses = pageVersesByNum[pageNum].orEmpty()
                val hdrIdx = parsedParagraphs.indexOfFirst { it.id == "docx_hdr_$pageNum" }
                if (hdrIdx >= 0) {
                    parsedParagraphs[hdrIdx] = parsedParagraphs[hdrIdx].copy(detectedVerses = pVerses)
                }
                pageMarkers.add(
                    DocumentPageMarker(
                        pageNumber = pageNum,
                        paragraphIndex = pageStartIdxByNum[pageNum] ?: 0,
                        preview = pagePreviewByNum[pageNum].orEmpty(),
                        verseCount = pVerses.distinctBy { it.canonicalEnglishRef }.size
                    )
                )
            }
        } else if (parsedParagraphs.isNotEmpty()) {
            val allVerses = pageVersesByNum[1].orEmpty()
            pageMarkers.add(
                DocumentPageMarker(
                    pageNumber = 1,
                    paragraphIndex = 0,
                    preview = pagePreviewByNum[1].orEmpty(),
                    verseCount = allVerses.distinctBy { it.canonicalEnglishRef }.size
                )
            )
        }

        val plainJoined = parsedParagraphs
            .filter { !it.isPageDivider }
            .joinToString("\n\n") { it.text }
        val originalDoc = runCatching {
            OriginalOfficeParser.buildOriginalDocxDocument(rawBytes)
        }.getOrNull()
        return ParsedDiscussionDocument.TextDocument(
            fileName = fileName,
            type = DiscussionDocumentType.DOCX,
            paragraphs = parsedParagraphs,
            rawPlainText = plainJoined,
            verseLocations = deduplicateLocationsPreservingOrder(verseLocations),
            pageCount = totalPages,
            pageMarkers = pageMarkers,
            originalVisualDocument = originalDoc
        )
    }

    private fun parsePptxDocument(
        fileName: String,
        rawBytes: ByteArray
    ): ParsedDiscussionDocument.TextDocument {
        if (isLegacyOleOfficeHeader(rawBytes)) {
            throw IllegalArgumentException(
                AppLanguageManager.tr(
                    "Format .ppt lama tidak disokong untuk pratonton dalam aplikasi. Gunakan .pptx atau PDF.",
                    "Legacy .ppt format is not supported for in-app viewing. Please use .pptx or PDF."
                )
            )
        }

        val xmlEntries = readPptxXmlEntries(rawBytes)
        val orderedSlidePaths = resolvePptxSlidePaths(xmlEntries)
        if (orderedSlidePaths.isEmpty()) {
            throw IllegalArgumentException(
                AppLanguageManager.tr(
                    "Fail .pptx ini tidak mengandungi slaid yang sah.",
                    "This .pptx file does not contain any valid slides."
                )
            )
        }

        val totalSlides = orderedSlidePaths.size
        val parsedParagraphs = mutableListOf<ParsedDocParagraph>()
        val verseLocations = mutableListOf<DocumentVerseLocation>()
        val pageMarkers = mutableListOf<DocumentPageMarker>()
        var runningHint: String? = null

        orderedSlidePaths.forEachIndexed { slideZeroIdx, slidePath ->
            val slideNum = slideZeroIdx + 1
            val slideBytes = xmlEntries[slidePath] ?: return@forEachIndexed
            val slideRawParagraphs = parsePptxXmlParagraphs(
                xmlStream = ByteArrayInputStream(slideBytes),
                isNotesSlide = false
            ).mapNotNull { raw ->
                val clean = raw.text.trimEnd()
                if (clean.isBlank()) null else raw.copy(text = clean)
            }

            val notesPath = resolvePptxNotesSlidePath(slidePath, xmlEntries)
            val notesRawParagraphs = if (notesPath != null && xmlEntries[notesPath] != null) {
                parsePptxXmlParagraphs(
                    xmlStream = ByteArrayInputStream(xmlEntries.getValue(notesPath)),
                    isNotesSlide = true
                ).mapNotNull { raw ->
                    val clean = raw.text.trimEnd()
                    if (clean.isBlank()) null else raw.copy(text = clean)
                }
            } else {
                emptyList()
            }

            val slideStartIdx = parsedParagraphs.size
            val slideDividerId = "pptx_hdr_$slideNum"
            if (totalSlides > 1) {
                parsedParagraphs.add(
                    ParsedDocParagraph(
                        id = slideDividerId,
                        text = AppLanguageManager.tr("Slaid $slideNum", "Slide $slideNum"),
                        isPageDivider = true,
                        pageNumber = slideNum
                    )
                )
            }

            val combinedSlideItems = buildList {
                addAll(slideRawParagraphs)
                if (notesRawParagraphs.isNotEmpty()) {
                    add(
                        RawDocxParagraph(
                            text = AppLanguageManager.tr("Catatan Pembentang", "Speaker Notes"),
                            isHeading = false,
                            isSubheading = true,
                            isBullet = false
                        )
                    )
                    addAll(notesRawParagraphs)
                }
            }

            val slideVerses = mutableListOf<DetectedBibleVerseMatch>()
            var slidePreview = ""

            if (combinedSlideItems.isEmpty()) {
                val emptySlideNotice = AppLanguageManager.tr(
                    "(Slaid ini hanya mengandungi gambar atau media tanpa teks.)",
                    "(This slide contains only images or media without selectable text.)"
                )
                slidePreview = AppLanguageManager.tr("Slaid $slideNum (Media)", "Slide $slideNum (Media)")
                parsedParagraphs.add(
                    ParsedDocParagraph(
                        id = "pptx_${slideNum}_empty",
                        text = emptySlideNotice,
                        pageNumber = slideNum
                    )
                )
            } else {
                combinedSlideItems.forEach { raw ->
                    val clean = raw.text
                    val displayText = if (
                        raw.isBullet &&
                        !clean.startsWith("•") &&
                        !clean.startsWith("-") &&
                        !BULLET_LINE_REGEX.matches(clean)
                    ) {
                        "• $clean"
                    } else {
                        clean
                    }

                    if (slidePreview.isBlank()) {
                        slidePreview = buildPagePreview(displayText)
                    }

                    val paraIndex = parsedParagraphs.size
                    val verses = BibleVerseDetector.extractDetectedBibleVerses(
                        text = displayText,
                        bibleContextHint = runningHint
                    )
                    slideVerses.addAll(verses)
                    verses.forEach { match ->
                        verseLocations.add(
                            DocumentVerseLocation(
                                match = match,
                                pageNumber = if (totalSlides > 1) slideNum else null,
                                paragraphIndex = paraIndex,
                                snippet = buildSnippetAround(displayText, match.start, match.endExclusive)
                            )
                        )
                    }
                    parsedParagraphs.add(
                        ParsedDocParagraph(
                            id = "pptx_${slideNum}_$paraIndex",
                            text = displayText,
                            isHeading = raw.isHeading,
                            isSubheading = raw.isSubheading,
                            isBullet = raw.isBullet,
                            pageNumber = slideNum,
                            bibleContextHint = runningHint,
                            detectedVerses = verses
                        )
                    )
                    runningHint = BibleVerseDetector.resolveContextHintAfter(displayText, runningHint)
                }
            }

            if (totalSlides > 1) {
                val hdrIdx = parsedParagraphs.indexOfFirst { it.id == slideDividerId }
                if (hdrIdx >= 0) {
                    parsedParagraphs[hdrIdx] = parsedParagraphs[hdrIdx].copy(detectedVerses = slideVerses)
                }
            }

            pageMarkers.add(
                DocumentPageMarker(
                    pageNumber = slideNum,
                    paragraphIndex = slideStartIdx.coerceAtMost((parsedParagraphs.lastIndex).coerceAtLeast(0)),
                    preview = slidePreview,
                    verseCount = slideVerses.distinctBy { it.canonicalEnglishRef }.size
                )
            )
        }

        val plainJoined = parsedParagraphs
            .filter { !it.isPageDivider }
            .joinToString("\n\n") { it.text }
        val originalDeck = runCatching {
            OriginalOfficeParser.buildOriginalPptxDeck(rawBytes, orderedSlidePaths)
        }.getOrNull()
        return ParsedDiscussionDocument.TextDocument(
            fileName = fileName,
            type = DiscussionDocumentType.PPTX,
            paragraphs = parsedParagraphs,
            rawPlainText = plainJoined,
            verseLocations = deduplicateLocationsPreservingOrder(verseLocations),
            pageCount = totalSlides,
            pageMarkers = pageMarkers,
            originalVisualDocument = originalDeck
        )
    }

    private data class PdfChunk(
        val text: String,
        val charBoxes: List<NormalizedPdfRect?>,
        val minX: Float,
        val maxX: Float,
        val y: Float,
        val fontSizePt: Float,
        val isBold: Boolean,
        val pageWidth: Float,
        val pageHeight: Float
    )

    private data class PdfVisualSegment(
        val text: String,
        val charBoxes: List<NormalizedPdfRect?>,
        val minX: Float,
        val maxX: Float,
        val y: Float,
        val fontSizePt: Float,
        val isBold: Boolean,
        val pageWidth: Float,
        val pageHeight: Float
    )

    private class LayoutAwarePdfTextStripper : PDFTextStripper() {
        private val currentLineChunks = mutableListOf<PdfChunk>()
        private val rawRows = mutableListOf<List<PdfVisualSegment>>()

        init {
            suppressDuplicateOverlappingText = true
            sortByPosition = true
            addMoreFormatting = false
        }

        fun extractOrderedSegments(doc: PDDocument, pageNumber: Int): List<PdfVisualSegment> {
            rawRows.clear()
            currentLineChunks.clear()
            startPage = pageNumber
            endPage = pageNumber
            writeText(doc, StringWriter())
            flushCurrentLine()
            return reorderTwoColumnBands(rawRows)
        }

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            val safeText = text?.takeIf { it.isNotEmpty() } ?: return
            if (textPositions.isNullOrEmpty()) return

            var minX = Float.MAX_VALUE
            var maxX = 0f
            var ySum = 0f
            var fontPtSum = 0f
            var boldChars = 0
            var totalChars = 0
            var pageW = 595f
            var pageH = 842f

            val boxes = ArrayList<NormalizedPdfRect?>(safeText.length)

            textPositions.forEach { pos ->
                val xStart = pos.xDirAdj
                val w = pos.widthDirAdj.coerceAtLeast(0f)
                val xEnd = xStart + w
                if (xStart < minX) minX = xStart
                if (xEnd > maxX) maxX = xEnd
                ySum += pos.yDirAdj
                val pt = pos.fontSizeInPt.takeIf { it > 1f }
                    ?: pos.heightDir.takeIf { it > 1f }
                    ?: 11f
                fontPtSum += pt
                val fontName = runCatching { pos.font?.name.orEmpty() }.getOrDefault("")
                if (fontName.contains("Bold", ignoreCase = true) ||
                    fontName.contains("Black", ignoreCase = true) ||
                    fontName.contains("Heavy", ignoreCase = true) ||
                    fontName.contains("SemiBold", ignoreCase = true) ||
                    fontName.contains("Demi", ignoreCase = true)
                ) {
                    boldChars++
                }
                pageW = pos.pageWidth.takeIf { it > 10f } ?: pageW
                pageH = pos.pageHeight.takeIf { it > 10f } ?: pageH
                totalChars++

                val ascent = maxOf(pos.heightDir * 1.38f, pt * 0.85f)
                val descent = maxOf(pos.heightDir * 0.34f, pt * 0.22f)
                val normTop = ((pos.yDirAdj - ascent) / pageH).coerceIn(0f, 1f)
                val normBottom = ((pos.yDirAdj + descent) / pageH).coerceIn(normTop, 1f)
                val unicodeStr = pos.unicode?.takeIf { it.isNotEmpty() } ?: " "
                val sliceCount = unicodeStr.length
                for (i in 0 until sliceCount) {
                    val c = unicodeStr[i]
                    if (c.isWhitespace()) {
                        boxes.add(null)
                    } else {
                        val sliceLeft = ((xStart + (w * i / sliceCount.toFloat())) / pageW).coerceIn(0f, 1f)
                        val sliceRight = ((xStart + (w * (i + 1) / sliceCount.toFloat())) / pageW).coerceIn(sliceLeft, 1f)
                        boxes.add(
                            NormalizedPdfRect(
                                left = sliceLeft,
                                top = normTop,
                                right = sliceRight,
                                bottom = normBottom
                            )
                        )
                    }
                }
            }

            if (totalChars == 0) return

            // Ensure 1:1 alignment with safeText.length
            val alignedBoxes: List<NormalizedPdfRect?> = when {
                boxes.size == safeText.length -> boxes
                boxes.size > safeText.length -> boxes.take(safeText.length)
                else -> boxes + List(safeText.length - boxes.size) { boxes.lastOrNull() }
            }

            currentLineChunks.add(
                PdfChunk(
                    text = safeText,
                    charBoxes = alignedBoxes,
                    minX = minX,
                    maxX = maxX,
                    y = ySum / totalChars,
                    fontSizePt = fontPtSum / totalChars,
                    isBold = boldChars * 2 >= totalChars,
                    pageWidth = pageW,
                    pageHeight = pageH
                )
            )
        }

        override fun writeWordSeparator() {
            val last = currentLineChunks.lastOrNull() ?: return
            if (!last.text.endsWith(" ")) {
                currentLineChunks[currentLineChunks.lastIndex] = last.copy(
                    text = "${last.text} ",
                    charBoxes = last.charBoxes + listOf(null)
                )
            }
        }

        override fun writeLineSeparator() {
            flushCurrentLine()
        }

        private fun flushCurrentLine() {
            if (currentLineChunks.isEmpty()) return
            val sortedChunks = currentLineChunks.sortedBy { it.minX }
            val segments = mutableListOf<PdfVisualSegment>()

            val accText = StringBuilder()
            val accBoxes = mutableListOf<NormalizedPdfRect?>()
            var segMinX = sortedChunks.first().minX
            var segMaxX = sortedChunks.first().maxX
            var segYSum = 0f
            var segFontSum = 0f
            var segBoldWeight = 0
            var segWeight = 0
            val pageW = sortedChunks.first().pageWidth
            val pageH = sortedChunks.first().pageHeight

            fun commitSegment() {
                // Trim leading/trailing spaces and collapse internal multiple spaces while preserving charBox alignment
                val rawStr = accText.toString()
                var startIdx = 0
                while (startIdx < rawStr.length && rawStr[startIdx].isWhitespace()) startIdx++
                var endIdx = rawStr.length
                while (endIdx > startIdx && rawStr[endIdx - 1].isWhitespace()) endIdx--

                if (startIdx < endIdx && segWeight > 0) {
                    val normText = StringBuilder()
                    val normBoxes = mutableListOf<NormalizedPdfRect?>()
                    var prevWasSpace = false
                    for (i in startIdx until endIdx) {
                        val ch = rawStr[i]
                        val box = accBoxes.getOrNull(i)
                        if (ch == ' ' || ch == '\t') {
                            if (!prevWasSpace) {
                                normText.append(' ')
                                normBoxes.add(null)
                                prevWasSpace = true
                            }
                        } else {
                            normText.append(ch)
                            normBoxes.add(box)
                            prevWasSpace = false
                        }
                    }
                    if (normText.isNotEmpty()) {
                        segments.add(
                            PdfVisualSegment(
                                text = normText.toString(),
                                charBoxes = normBoxes,
                                minX = segMinX,
                                maxX = segMaxX,
                                y = segYSum / segWeight,
                                fontSizePt = segFontSum / segWeight,
                                isBold = segBoldWeight * 2 >= segWeight,
                                pageWidth = pageW,
                                pageHeight = pageH
                            )
                        )
                    }
                }
                accText.clear()
                accBoxes.clear()
                segYSum = 0f
                segFontSum = 0f
                segBoldWeight = 0
                segWeight = 0
            }

            sortedChunks.forEachIndexed { idx, chunk ->
                if (idx > 0) {
                    val gap = chunk.minX - segMaxX
                    val splitThreshold = maxOf(pageW * 0.065f, (segFontSum / segWeight.coerceAtLeast(1)) * 2.8f)
                    if (gap > splitThreshold) {
                        commitSegment()
                        segMinX = chunk.minX
                        segMaxX = chunk.maxX
                    } else if (gap > chunk.fontSizePt * 0.16f && !accText.endsWith(" ") && !chunk.text.startsWith(" ")) {
                        accText.append(' ')
                        accBoxes.add(null)
                    }
                }
                accText.append(chunk.text)
                accBoxes.addAll(chunk.charBoxes)
                if (chunk.minX < segMinX) segMinX = chunk.minX
                if (chunk.maxX > segMaxX) segMaxX = chunk.maxX
                val weight = chunk.text.trim().length.coerceAtLeast(1)
                segYSum += chunk.y * weight
                segFontSum += chunk.fontSizePt * weight
                if (chunk.isBold) segBoldWeight += weight
                segWeight += weight
            }
            commitSegment()

            if (segments.isNotEmpty()) {
                rawRows.add(segments)
            }
            currentLineChunks.clear()
        }

        private fun reorderTwoColumnBands(rows: List<List<PdfVisualSegment>>): List<PdfVisualSegment> {
            if (rows.isEmpty()) return emptyList()
            val out = mutableListOf<PdfVisualSegment>()
            var idx = 0
            while (idx < rows.size) {
                val row = rows[idx]
                if (isTwoColumnRow(row)) {
                    val bandRows = mutableListOf<List<PdfVisualSegment>>()
                    while (idx < rows.size && isTwoColumnRow(rows[idx])) {
                        bandRows.add(rows[idx])
                        idx++
                    }
                    if (bandRows.size >= 3) {
                        bandRows.forEach { r -> out.add(r.first()) }
                        bandRows.forEach { r ->
                            for (c in 1 until r.size) out.add(r[c])
                        }
                    } else {
                        bandRows.forEach { r -> out.addAll(r) }
                    }
                } else {
                    out.addAll(row)
                    idx++
                }
            }
            return out
        }

        private fun isTwoColumnRow(row: List<PdfVisualSegment>): Boolean {
            if (row.size < 2) return false
            val first = row.first()
            val second = row[1]
            val midX = first.pageWidth * 0.5f
            return first.maxX < midX * 1.06f &&
                second.minX > midX * 0.90f &&
                (second.minX - first.maxX) > first.pageWidth * 0.05f
        }
    }

    private data class ReflowedPdfBlock(
        val text: String,
        val charBoxes: List<NormalizedPdfRect?>,
        val isHeading: Boolean,
        val isSubheading: Boolean,
        val isBullet: Boolean
    )

    private fun parsePdfDocument(
        context: Context,
        fileName: String,
        rawBytes: ByteArray
    ): ParsedDiscussionDocument.PdfDocument {
        val dir = File(context.cacheDir, "discussion_reader_pdfs").apply { mkdirs() }
        cleanupOldReaderFiles(dir)
        val safeName = fileName.replace(Regex("""[\\/:*?"<>|\r\n]+"""), "_").ifBlank { "document.pdf" }
        val tempFile = File(dir, "${System.currentTimeMillis()}_$safeName")
        tempFile.writeBytes(rawBytes)

        // Probe native PdfRenderer first to validate page count reliably
        var nativePageCount = 0
        runCatching {
            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    nativePageCount = renderer.pageCount
                }
            }
        }

        if (pdfBoxInitialized.compareAndSet(false, true)) {
            runCatching {
                PDFBoxResourceLoader.init(context.applicationContext)
            }
        }

        val pages = mutableListOf<ParsedPdfPage>()
        val allParagraphs = mutableListOf<ParsedDocParagraph>()
        val verseLocations = mutableListOf<DocumentVerseLocation>()
        val pageMarkers = mutableListOf<DocumentPageMarker>()
        var extractionWarning: String? = null
        var resolvedPageCount = nativePageCount

        val extractResult = runCatching {
            PDDocument.load(tempFile).use { pdDoc ->
                val totalPages = pdDoc.numberOfPages.coerceAtLeast(nativePageCount)
                if (resolvedPageCount <= 0) resolvedPageCount = totalPages
                val stripper = LayoutAwarePdfTextStripper()

                // Pass 1: collect layout segments per page so repeating running headers/footers can be stripped
                val rawPageSegments = (1..totalPages).map { pageNum ->
                    runCatching {
                        stripper.extractOrderedSegments(pdDoc, pageNum)
                    }.getOrDefault(emptyList())
                }

                val repeatingMarginLines = detectRepeatingHeaderFooterLines(rawPageSegments)

                // Pass 2: reflow paragraphs cleanly and detect Bible verses with cumulative context
                var runningHint: String? = null
                rawPageSegments.forEachIndexed { zeroIdx, segments ->
                    val pageNum = zeroIdx + 1
                    val filteredSegments = filterMarginNoise(segments, repeatingMarginLines)
                    val reflowedBlocks = reflowPdfSegmentsIntoBlocks(filteredSegments)

                    val pageJoinedText = reflowedBlocks.joinToString("\n\n") { it.text }
                    val pageHint = runningHint
                    val pageVerses = mutableListOf<DetectedBibleVerseMatch>()
                    val pageHighlights = mutableListOf<PdfPageVerseHighlight>()
                    val pageStartParaIdx = allParagraphs.size

                    if (totalPages > 1) {
                        allParagraphs.add(
                            ParsedDocParagraph(
                                id = "pdf_hdr_$pageNum",
                                text = AppLanguageManager.tr("Halaman $pageNum", "Page $pageNum"),
                                isPageDivider = true,
                                pageNumber = pageNum
                            )
                        )
                    }

                    var blockHint = pageHint
                    reflowedBlocks.forEachIndexed { blockIdx, block ->
                        val paraIndex = allParagraphs.size
                        val blockVerses = BibleVerseDetector.extractDetectedBibleVerses(
                            text = block.text,
                            bibleContextHint = blockHint
                        )
                        pageVerses.addAll(blockVerses)
                        blockVerses.forEach { match ->
                            val highlightRects = mergeHighlightRectsForRange(
                                charBoxes = block.charBoxes,
                                start = match.start,
                                endExclusive = match.endExclusive
                            )
                            if (highlightRects.isNotEmpty()) {
                                pageHighlights.add(
                                    PdfPageVerseHighlight(
                                        match = match,
                                        rects = highlightRects
                                    )
                                )
                            }
                            verseLocations.add(
                                DocumentVerseLocation(
                                    match = match,
                                    pageNumber = pageNum,
                                    paragraphIndex = paraIndex,
                                    snippet = buildSnippetAround(block.text, match.start, match.endExclusive)
                                )
                            )
                        }
                        allParagraphs.add(
                            ParsedDocParagraph(
                                id = "pdf_${pageNum}_$blockIdx",
                                text = block.text,
                                isHeading = block.isHeading,
                                isSubheading = block.isSubheading,
                                isBullet = block.isBullet,
                                pageNumber = pageNum,
                                bibleContextHint = blockHint,
                                detectedVerses = blockVerses
                            )
                        )
                        blockHint = BibleVerseDetector.resolveContextHintAfter(block.text, blockHint)
                    }

                    if (totalPages > 1) {
                        val hdrIdx = allParagraphs.indexOfFirst { it.id == "pdf_hdr_$pageNum" }
                        if (hdrIdx >= 0) {
                            allParagraphs[hdrIdx] = allParagraphs[hdrIdx].copy(detectedVerses = pageVerses.toList())
                        }
                    }

                    pages.add(
                        ParsedPdfPage(
                            pageNumber = pageNum,
                            extractedText = pageJoinedText,
                            bibleContextHint = pageHint,
                            detectedVerses = pageVerses,
                            verseHighlights = pageHighlights
                        )
                    )

                    val previewText = reflowedBlocks.firstOrNull()?.text.orEmpty()
                    pageMarkers.add(
                        DocumentPageMarker(
                            pageNumber = pageNum,
                            paragraphIndex = pageStartParaIdx.coerceAtMost((allParagraphs.lastIndex).coerceAtLeast(0)),
                            preview = buildPagePreview(previewText),
                            verseCount = pageVerses.distinctBy { it.canonicalEnglishRef }.size
                        )
                    )

                    runningHint = blockHint ?: BibleVerseDetector.resolveContextHintAfter(pageJoinedText, pageHint)
                }
            }
        }

        extractResult.onFailure { err ->
            extractionWarning = err.localizedMessage ?: AppLanguageManager.tr(
                "Teks PDF tidak dapat diekstrak; paparan halaman visual masih tersedia.",
                "PDF text could not be extracted; visual page rendering is still available."
            )
            if (pages.isEmpty() && resolvedPageCount > 0) {
                for (pageNum in 1..resolvedPageCount) {
                    pages.add(ParsedPdfPage(pageNumber = pageNum, extractedText = ""))
                    pageMarkers.add(DocumentPageMarker(pageNumber = pageNum, paragraphIndex = 0))
                }
            }
        }

        if (resolvedPageCount <= 0) {
            throw IllegalStateException(
                AppLanguageManager.tr(
                    "Fail PDF ini tidak mempunyai halaman yang sah atau disulitkan.",
                    "This PDF file has no readable pages or is password-protected."
                )
            )
        }

        return ParsedDiscussionDocument.PdfDocument(
            fileName = fileName,
            tempPdfFile = tempFile,
            pageCount = resolvedPageCount,
            pages = pages,
            paragraphs = allParagraphs,
            verseLocations = deduplicateLocationsPreservingOrder(verseLocations),
            pageMarkers = pageMarkers,
            extractionWarning = extractionWarning
        )
    }

    private fun detectRepeatingHeaderFooterLines(
        allPageSegments: List<List<PdfVisualSegment>>
    ): Set<String> {
        if (allPageSegments.size < 3) return emptySet()
        val counts = mutableMapOf<String, Int>()
        allPageSegments.forEach { segs ->
            val seenOnPage = mutableSetOf<String>()
            segs.forEach { seg ->
                val isMarginZone = seg.y < seg.pageHeight * 0.11f || seg.y > seg.pageHeight * 0.89f
                val normalized = seg.text.trim()
                if (isMarginZone && normalized.length in 3..80 && seenOnPage.add(normalized)) {
                    counts[normalized] = (counts[normalized] ?: 0) + 1
                }
            }
        }
        val minOccurrences = (allPageSegments.size + 1) / 2
        return counts.filterValues { it >= minOccurrences }.keys
    }

    private fun filterMarginNoise(
        segments: List<PdfVisualSegment>,
        repeatingMargins: Set<String>
    ): List<PdfVisualSegment> {
        return segments.filter { seg ->
            val text = seg.text.trim()
            if (text.isEmpty()) return@filter false
            val inMarginZone = seg.y < seg.pageHeight * 0.10f || seg.y > seg.pageHeight * 0.90f
            if (inMarginZone && STANDALONE_PAGE_NUMBER_REGEX.matches(text)) return@filter false
            if ((seg.y < seg.pageHeight * 0.11f || seg.y > seg.pageHeight * 0.89f) && text in repeatingMargins) {
                return@filter false
            }
            true
        }
    }

    private fun reflowPdfSegmentsIntoBlocks(
        segments: List<PdfVisualSegment>
    ): List<ReflowedPdfBlock> {
        if (segments.isEmpty()) return emptyList()

        // Compute median body font size weighted by character length
        val fontSamples = segments.flatMap { seg ->
            val weight = seg.text.length.coerceIn(1, 40)
            List(weight) { seg.fontSizePt }
        }.sorted()
        val bodyFontPt = if (fontSamples.isNotEmpty()) fontSamples[fontSamples.size / 2] else 11f

        // Compute typical single-line vertical step across consecutive lines
        val positiveSteps = segments.zipWithNext().mapNotNull { (a, b) ->
            val dy = b.y - a.y
            if (dy > a.fontSizePt * 0.45f && dy < a.fontSizePt * 3.2f) dy else null
        }.sorted()
        val typicalLineStep = if (positiveSteps.isNotEmpty()) {
            positiveSteps[positiveSteps.size / 2]
        } else {
            bodyFontPt * 1.25f
        }

        val typicalLeftMargin = segments.minOfOrNull { it.minX } ?: 0f
        val typicalMaxWidth = segments.maxOfOrNull { it.maxX - it.minX }?.coerceAtLeast(120f) ?: 360f

        data class ClassifiedLine(
            val seg: PdfVisualSegment,
            val isHeading: Boolean,
            val isSubheading: Boolean,
            val isBullet: Boolean
        )

        val lines = segments.map { seg ->
            val text = seg.text.trim()
            val isBullet = BULLET_LINE_REGEX.matches(text)
            val isHeading = !isBullet &&
                text.length <= 130 &&
                (seg.fontSizePt >= bodyFontPt * 1.26f || seg.fontSizePt >= bodyFontPt + 2.6f)
            val isSubheading = !isHeading && !isBullet &&
                text.length <= 105 &&
                (
                    seg.fontSizePt >= bodyFontPt * 1.09f ||
                        (seg.isBold && !SENTENCE_END_REGEX.containsMatchIn(text))
                    )
            ClassifiedLine(seg, isHeading, isSubheading, isBullet)
        }

        val blocks = mutableListOf<ReflowedPdfBlock>()
        val currentText = StringBuilder()
        val currentBoxes = mutableListOf<NormalizedPdfRect?>()
        var blockHeading = false
        var blockSubheading = false
        var blockBullet = false
        var prevLine: ClassifiedLine? = null

        fun flushBlock() {
            val rawStr = currentText.toString()
            var startIdx = 0
            while (startIdx < rawStr.length && rawStr[startIdx].isWhitespace()) startIdx++
            var endIdx = rawStr.length
            while (endIdx > startIdx && rawStr[endIdx - 1].isWhitespace()) endIdx--

            if (startIdx < endIdx) {
                val normText = StringBuilder()
                val normBoxes = mutableListOf<NormalizedPdfRect?>()
                var prevWasSpace = false
                for (i in startIdx until endIdx) {
                    val ch = rawStr[i]
                    val box = currentBoxes.getOrNull(i)
                    if (ch == ' ' || ch == '\t') {
                        if (!prevWasSpace) {
                            normText.append(' ')
                            normBoxes.add(null)
                            prevWasSpace = true
                        }
                    } else {
                        normText.append(ch)
                        normBoxes.add(box)
                        prevWasSpace = false
                    }
                }
                if (normText.isNotEmpty()) {
                    blocks.add(
                        ReflowedPdfBlock(
                            text = normText.toString(),
                            charBoxes = normBoxes,
                            isHeading = blockHeading,
                            isSubheading = blockSubheading,
                            isBullet = blockBullet
                        )
                    )
                }
            }
            currentText.clear()
            currentBoxes.clear()
            blockHeading = false
            blockSubheading = false
            blockBullet = false
        }

        fun alignedBoxesFor(seg: PdfVisualSegment): List<NormalizedPdfRect?> {
            val boxes = seg.charBoxes
            val len = seg.text.length
            return when {
                boxes.size == len -> boxes
                boxes.size > len -> boxes.take(len)
                else -> boxes + List(len - boxes.size) { boxes.lastOrNull() }
            }
        }

        lines.forEach { line ->
            val prev = prevLine
            if (prev == null) {
                currentText.append(line.seg.text)
                currentBoxes.addAll(alignedBoxesFor(line.seg))
                blockHeading = line.isHeading
                blockSubheading = line.isSubheading
                blockBullet = line.isBullet
                prevLine = line
                return@forEach
            }

            val dy = line.seg.y - prev.seg.y
            val jumpedColumn = dy < -prev.seg.fontSizePt * 1.5f
            val largeVerticalGap = dy > maxOf(typicalLineStep * 1.42f, prev.seg.fontSizePt * 1.95f)
            val prevWidth = prev.seg.maxX - prev.seg.minX
            val prevEndedShortSentence = prevWidth < typicalMaxWidth * 0.70f &&
                SENTENCE_END_REGEX.containsMatchIn(prev.seg.text)
            val indentedNewPara = !line.isBullet &&
                abs(prev.seg.minX - typicalLeftMargin) < prev.seg.fontSizePt * 0.9f &&
                (line.seg.minX - prev.seg.minX) > prev.seg.fontSizePt * 1.2f &&
                SENTENCE_END_REGEX.containsMatchIn(prev.seg.text)
            val roleChanged = line.isHeading != prev.isHeading ||
                line.isSubheading != prev.isSubheading ||
                line.isBullet

            val shouldBreak = jumpedColumn ||
                largeVerticalGap ||
                prevEndedShortSentence ||
                indentedNewPara ||
                roleChanged

            if (shouldBreak) {
                flushBlock()
                currentText.append(line.seg.text)
                currentBoxes.addAll(alignedBoxesFor(line.seg))
                blockHeading = line.isHeading
                blockSubheading = line.isSubheading
                blockBullet = line.isBullet
            } else {
                appendJoinedPdfSegment(
                    builder = currentText,
                    boxes = currentBoxes,
                    nextLine = line.seg.text,
                    nextBoxes = alignedBoxesFor(line.seg)
                )
            }
            prevLine = line
        }
        flushBlock()
        return blocks
    }

    private fun appendJoinedPdfSegment(
        builder: StringBuilder,
        boxes: MutableList<NormalizedPdfRect?>,
        nextLine: String,
        nextBoxes: List<NormalizedPdfRect?>
    ) {
        var startIdx = 0
        while (startIdx < nextLine.length && nextLine[startIdx].isWhitespace()) startIdx++
        var endIdx = nextLine.length
        while (endIdx > startIdx && nextLine[endIdx - 1].isWhitespace()) endIdx--
        if (startIdx >= endIdx) return

        val next = nextLine.substring(startIdx, endIdx)
        val trimmedNextBoxes = nextBoxes.subList(startIdx, endIdx)

        val current = builder.toString()
        val tailMatch = HYPHEN_TAIL_WORD_REGEX.find(current)
        val headMatch = ALPHA_HEAD_WORD_REGEX.find(next)
        if (tailMatch != null && headMatch != null && next.first().isLowerCase()) {
            val leftWord = tailMatch.groupValues[1]
            val rightWord = headMatch.groupValues[1]
            if (leftWord.equals(rightWord, ignoreCase = true)) {
                builder.append(next)
                boxes.addAll(trimmedNextBoxes)
            } else {
                builder.deleteCharAt(builder.length - 1)
                if (boxes.isNotEmpty()) {
                    boxes.removeAt(boxes.lastIndex)
                }
                builder.append(next)
                boxes.addAll(trimmedNextBoxes)
            }
        } else {
            if (builder.isNotEmpty() && !builder.endsWith(" ")) {
                builder.append(' ')
                boxes.add(null)
            }
            builder.append(next)
            boxes.addAll(trimmedNextBoxes)
        }
    }

    private fun mergeHighlightRectsForRange(
        charBoxes: List<NormalizedPdfRect?>,
        start: Int,
        endExclusive: Int
    ): List<NormalizedPdfRect> {
        val safeStart = start.coerceIn(0, charBoxes.size)
        val safeEnd = endExclusive.coerceIn(safeStart, charBoxes.size)
        if (safeStart >= safeEnd) return emptyList()

        val collected = mutableListOf<NormalizedPdfRect>()
        for (i in safeStart until safeEnd) {
            charBoxes[i]?.let { rect ->
                if (rect.width > 0f && rect.height > 0f) {
                    collected.add(rect)
                }
            }
        }
        if (collected.isEmpty()) return emptyList()

        fun padded(l: Float, t: Float, r: Float, b: Float): NormalizedPdfRect {
            val padL = (l - 0.003f).coerceIn(0f, 1f)
            val padT = (t - 0.0015f).coerceIn(0f, 1f)
            val padR = (r + 0.003f).coerceIn(padL, 1f)
            val padB = (b + 0.002f).coerceIn(padT, 1f)
            return NormalizedPdfRect(padL, padT, padR, padB)
        }

        val merged = mutableListOf<NormalizedPdfRect>()
        var curL = collected.first().left
        var curT = collected.first().top
        var curR = collected.first().right
        var curB = collected.first().bottom

        for (i in 1 until collected.size) {
            val box = collected[i]
            val sameLine = abs(box.top - curT) <= 0.018f && abs(box.bottom - curB) <= 0.018f
            val contiguousHoriz = box.left >= curL - 0.02f && (box.left - curR) <= 0.08f
            if (sameLine && contiguousHoriz) {
                curL = minOf(curL, box.left)
                curT = minOf(curT, box.top)
                curR = maxOf(curR, box.right)
                curB = maxOf(curB, box.bottom)
            } else {
                merged.add(padded(curL, curT, curR, curB))
                curL = box.left
                curT = box.top
                curR = box.right
                curB = box.bottom
            }
        }
        merged.add(padded(curL, curT, curR, curB))
        return merged
    }

    private fun appendJoinedLine(builder: StringBuilder, nextLine: String) {
        val next = nextLine.trim()
        if (next.isEmpty()) return
        val current = builder.toString()
        val tailMatch = HYPHEN_TAIL_WORD_REGEX.find(current)
        val headMatch = ALPHA_HEAD_WORD_REGEX.find(next)
        if (tailMatch != null && headMatch != null && next.first().isLowerCase()) {
            val leftWord = tailMatch.groupValues[1]
            val rightWord = headMatch.groupValues[1]
            if (leftWord.equals(rightWord, ignoreCase = true)) {
                // Keep intentional Malay reduplication hyphen (e.g. "murid-" + "murid" -> "murid-murid")
                builder.append(next)
            } else {
                // Merge soft line-wrap hyphenation ("meng-" + "asihi" -> "mengasihi")
                builder.deleteCharAt(builder.length - 1)
                builder.append(next)
            }
        } else {
            if (builder.isNotEmpty() && !builder.endsWith(" ")) {
                builder.append(' ')
            }
            builder.append(next)
        }
    }

    private fun cleanupOldReaderFiles(dir: File) {
        val cutoff = System.currentTimeMillis() - (2 * 60 * 60 * 1000L)
        dir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) {
                runCatching { file.delete() }
            }
        }
    }

    private fun splitPlainTextIntoBlocks(
        text: String,
        smartReflowWrappedProse: Boolean = false
    ): List<String> {
        if (text.isBlank()) return emptyList()
        val rawParagraphs = text.split(Regex("""\n\s*\n+"""))
        val result = mutableListOf<String>()
        for (rawPara in rawParagraphs) {
            val trimmed = rawPara.trim('\n', '\r')
            if (trimmed.isBlank()) continue
            val lines = trimmed.split('\n')
            if (smartReflowWrappedProse && shouldReflowWrappedProseLines(lines)) {
                val merged = StringBuilder()
                lines.forEach { rawLine ->
                    appendJoinedLine(merged, rawLine)
                }
                val reflowed = merged.toString().trim()
                if (reflowed.isNotBlank()) result.add(reflowed)
            } else if (lines.size <= MAX_TXT_LINES_PER_BLOCK) {
                result.add(trimmed)
            } else {
                lines.chunked(MAX_TXT_LINES_PER_BLOCK).forEach { chunk ->
                    val joined = chunk.joinToString("\n").trim('\n', '\r')
                    if (joined.isNotBlank()) result.add(joined)
                }
            }
        }
        return result
    }

    private fun shouldReflowWrappedProseLines(lines: List<String>): Boolean {
        if (lines.size < 2) return false
        val nonLastLines = lines.dropLast(1)
        if (lines.any { BULLET_LINE_REGEX.matches(it.trim()) }) return false
        val longLineCount = nonLastLines.count { it.trim().length >= 52 }
        return longLineCount * 2 >= nonLastLines.size && nonLastLines.none { it.trim().length < 24 }
    }

    private fun isLegacyOleOfficeHeader(rawBytes: ByteArray): Boolean {
        return rawBytes.size >= 4 &&
            rawBytes[0] == 0xD0.toByte() &&
            rawBytes[1] == 0xCF.toByte() &&
            rawBytes[2] == 0x11.toByte() &&
            rawBytes[3] == 0xE0.toByte()
    }

    private fun hasZipEntryPrefix(zipBytes: ByteArray, prefix: String): Boolean {
        return runCatching {
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val normalized = entry.name.replace('\\', '/').trimStart('/').lowercase(Locale.ROOT)
                    if (normalized.startsWith(prefix.lowercase(Locale.ROOT))) {
                        return@runCatching true
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            false
        }.getOrDefault(false)
    }

    private fun readPptxXmlEntries(zipBytes: ByteArray): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        var totalXmlBytes = 0
        val maxTotalXmlBytes = 24 * 1024 * 1024
        val maxEntryCount = 600
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null && entries.size < maxEntryCount && totalXmlBytes < maxTotalXmlBytes) {
                val normalizedName = entry.name.replace('\\', '/').trimStart('/').lowercase(Locale.ROOT)
                if (!entry.isDirectory && (normalizedName.endsWith(".xml") || normalizedName.endsWith(".rels"))) {
                    val data = readBounded(zip, MAX_DOCX_XML_BYTES)
                    totalXmlBytes += data.size
                    entries[normalizedName] = data
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return entries
    }

    private fun resolvePptxSlidePaths(xmlEntries: Map<String, ByteArray>): List<String> {
        val presRelsBytes = xmlEntries["ppt/_rels/presentation.xml.rels"]
        val presBytes = xmlEntries["ppt/presentation.xml"]
        if (presRelsBytes != null && presBytes != null) {
            val relTargets = parseOpenXmlRels(
                xmlStream = ByteArrayInputStream(presRelsBytes),
                baseDir = "ppt"
            ).associate { it.id to it.targetPath }

            val orderedFromPres = parsePresentationSlideRelIds(ByteArrayInputStream(presBytes))
                .mapNotNull { relId -> relTargets[relId]?.lowercase(Locale.ROOT) }
                .filter { it in xmlEntries }
                .distinct()
            if (orderedFromPres.isNotEmpty()) {
                return orderedFromPres
            }
        }

        val slideRegex = Regex("""^ppt/slides/slide(\d+)\.xml$""")
        return xmlEntries.keys
            .mapNotNull { path ->
                val match = slideRegex.matchEntire(path) ?: return@mapNotNull null
                val num = match.groupValues[1].toIntOrNull() ?: Int.MAX_VALUE
                num to path
            }
            .sortedBy { it.first }
            .map { it.second }
    }

    private fun resolvePptxNotesSlidePath(
        slidePath: String,
        xmlEntries: Map<String, ByteArray>
    ): String? {
        val slashIdx = slidePath.lastIndexOf('/')
        val dir = if (slashIdx > 0) slidePath.substring(0, slashIdx) else ""
        val file = if (slashIdx >= 0) slidePath.substring(slashIdx + 1) else slidePath
        val relsPath = if (dir.isNotEmpty()) "$dir/_rels/$file.rels" else "_rels/$file.rels"
        val relsBytes = xmlEntries[relsPath.lowercase(Locale.ROOT)] ?: return null
        val rels = parseOpenXmlRels(ByteArrayInputStream(relsBytes), baseDir = dir)
        return rels.firstOrNull { rel ->
            rel.type.contains("notesslide", ignoreCase = true) ||
                rel.targetPath.contains("notesslide", ignoreCase = true)
        }?.targetPath?.lowercase(Locale.ROOT)
    }

    private data class OpenXmlRelEntry(
        val id: String,
        val type: String,
        val targetPath: String
    )

    private fun parseOpenXmlRels(xmlStream: InputStream, baseDir: String): List<OpenXmlRelEntry> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(xmlStream, "UTF-8")

        val out = mutableListOf<OpenXmlRelEntry>()
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG && localXmlName(parser.name) == "Relationship") {
                val id = findXmlAttribute(parser, "Id").orEmpty()
                val type = findXmlAttribute(parser, "Type").orEmpty()
                val target = findXmlAttribute(parser, "Target").orEmpty()
                if (id.isNotBlank() && target.isNotBlank()) {
                    out.add(
                        OpenXmlRelEntry(
                            id = id,
                            type = type,
                            targetPath = normalizeZipTargetPath(baseDir, target)
                        )
                    )
                }
            }
            eventType = parser.next()
        }
        return out
    }

    private fun normalizeZipTargetPath(baseDir: String, rawTarget: String): String {
        val cleanTarget = rawTarget.replace('\\', '/')
        val combined = if (cleanTarget.startsWith("/")) {
            cleanTarget.trimStart('/')
        } else if (baseDir.isNotBlank()) {
            "$baseDir/$cleanTarget"
        } else {
            cleanTarget
        }
        val stack = ArrayDeque<String>()
        combined.split('/').forEach { part ->
            when (part) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    private fun parsePresentationSlideRelIds(xmlStream: InputStream): List<String> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(xmlStream, "UTF-8")

        val relIds = mutableListOf<String>()
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG && localXmlName(parser.name) == "sldId") {
                val relId = findXmlRelIdAttribute(parser)
                if (!relId.isNullOrBlank()) {
                    relIds.add(relId)
                }
            }
            eventType = parser.next()
        }
        return relIds
    }

    private fun findXmlRelIdAttribute(parser: XmlPullParser): String? {
        for (i in 0 until parser.attributeCount) {
            val rawName = parser.getAttributeName(i).orEmpty()
            if (rawName.equals("r:id", ignoreCase = true) || rawName.endsWith(":id", ignoreCase = true)) {
                return parser.getAttributeValue(i)
            }
        }
        for (i in 0 until parser.attributeCount) {
            val value = parser.getAttributeValue(i).orEmpty()
            if (value.startsWith("rId", ignoreCase = true)) {
                return value
            }
        }
        return null
    }

    private fun parsePptxXmlParagraphs(
        xmlStream: InputStream,
        isNotesSlide: Boolean
    ): List<RawDocxParagraph> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(xmlStream, "UTF-8")

        val paragraphs = mutableListOf<RawDocxParagraph>()
        var currentShapePhType: String? = null
        var skipDepth = 0
        var inParagraph = false
        var inParagraphProps = false
        var inTextElement = false
        var paraLevel = 0
        var hasExplicitBullet = false
        var hasBuNone = false
        val currentText = StringBuilder()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = localXmlName(parser.name)
                    if (skipDepth > 0) {
                        skipDepth++
                    } else if (tag == "Fallback" || tag == "fallback" || tag == "extLst") {
                        skipDepth = 1
                    } else if (tag == "fld") {
                        val fldType = findXmlAttribute(parser, "type").orEmpty().lowercase(Locale.ROOT)
                        if (fldType == "slidenum" || fldType.startsWith("datetime")) {
                            skipDepth = 1
                        }
                    } else {
                        when (tag) {
                            "sp" -> currentShapePhType = null
                            "ph" -> {
                                currentShapePhType = findXmlAttribute(parser, "type")
                                    ?.trim()
                                    ?.lowercase(Locale.ROOT)
                                    ?.ifBlank { "body" }
                                    ?: "body"
                            }
                            "p" -> {
                                inParagraph = true
                                inParagraphProps = false
                                inTextElement = false
                                paraLevel = 0
                                hasExplicitBullet = false
                                hasBuNone = false
                                currentText.clear()
                            }
                            "pPr" -> if (inParagraph) {
                                inParagraphProps = true
                                paraLevel = findXmlAttribute(parser, "lvl")?.toIntOrNull() ?: 0
                            }
                            "buChar", "buAutoNum", "buBlip" -> if (inParagraph && inParagraphProps) {
                                hasExplicitBullet = true
                            }
                            "buNone" -> if (inParagraph && inParagraphProps) {
                                hasBuNone = true
                            }
                            "t" -> if (inParagraph) inTextElement = true
                            "br" -> if (inParagraph) currentText.append('\n')
                            "tab" -> if (inParagraph) currentText.append("    ")
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (skipDepth == 0 && inParagraph && inTextElement) {
                        currentText.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = localXmlName(parser.name)
                    if (skipDepth > 0) {
                        skipDepth--
                    } else {
                        when (tag) {
                            "t" -> inTextElement = false
                            "pPr" -> inParagraphProps = false
                            "p" -> {
                                val ph = currentShapePhType
                                val skipShape = ph == "sldnum" ||
                                    ph == "ftr" ||
                                    ph == "dt" ||
                                    ph == "hdr" ||
                                    (isNotesSlide && ph == "sldimg")
                                if (inParagraph && !skipShape) {
                                    val isHeading = !isNotesSlide && (ph == "title" || ph == "ctrtitle")
                                    val isSubheading = !isNotesSlide && ph == "subtitle"
                                    val isBullet = !isHeading &&
                                        !isSubheading &&
                                        !hasBuNone &&
                                        (hasExplicitBullet || paraLevel > 0)
                                    paragraphs.add(
                                        RawDocxParagraph(
                                            text = currentText.toString(),
                                            isHeading = isHeading,
                                            isSubheading = isSubheading,
                                            isBullet = isBullet
                                        )
                                    )
                                }
                                inParagraph = false
                                inParagraphProps = false
                                inTextElement = false
                            }
                            "sp" -> currentShapePhType = null
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return paragraphs
    }

    private fun extractZipEntryBytes(zipBytes: ByteArray, targetEntryName: String): ByteArray? {
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name.equals(targetEntryName, ignoreCase = true)) {
                    return readBounded(zip, MAX_DOCX_XML_BYTES)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return null
    }

    private fun readBounded(stream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private data class RawDocxParagraph(
        val text: String,
        val isHeading: Boolean,
        val isSubheading: Boolean,
        val isBullet: Boolean,
        val startsNewPage: Boolean = false
    )

    private fun parseDocxXmlParagraphs(xmlStream: InputStream): List<RawDocxParagraph> {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser()
        parser.setInput(xmlStream, "UTF-8")

        val paragraphs = mutableListOf<RawDocxParagraph>()
        var inParagraph = false
        var inParagraphProps = false
        var inTextElement = false
        var skipDepth = 0
        var isHeading = false
        var isSubheading = false
        var isBullet = false
        var currentStartsNewPage = false
        var nextParaStartsNewPage = false
        val currentText = StringBuilder()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = localXmlName(parser.name)
                    if (skipDepth > 0) {
                        skipDepth++
                    } else if (tag == "delText" || tag == "instrText" || tag == "del") {
                        skipDepth = 1
                    } else {
                        when (tag) {
                            "p" -> {
                                inParagraph = true
                                inParagraphProps = false
                                inTextElement = false
                                isHeading = false
                                isSubheading = false
                                isBullet = false
                                currentStartsNewPage = nextParaStartsNewPage
                                nextParaStartsNewPage = false
                                currentText.clear()
                            }
                            "pPr" -> if (inParagraph) inParagraphProps = true
                            "pStyle" -> if (inParagraph && inParagraphProps) {
                                val styleVal = findXmlAttribute(parser, "val").orEmpty().trim().lowercase(Locale.ROOT)
                                when {
                                    styleVal == "title" || styleVal == "tajuk" || styleVal == "heading1" || styleVal == "1" -> {
                                        isHeading = true
                                    }
                                    styleVal == "subtitle" || styleVal.startsWith("heading") || styleVal.startsWith("tajuk") ||
                                        styleVal == "2" || styleVal == "3" -> {
                                        isSubheading = true
                                    }
                                }
                            }
                            "numPr" -> if (inParagraph && inParagraphProps) {
                                isBullet = true
                            }
                            "sectPr" -> if (inParagraph && inParagraphProps) {
                                nextParaStartsNewPage = true
                            }
                            "lastRenderedPageBreak" -> if (inParagraph) {
                                if (currentText.isNotBlank()) {
                                    paragraphs.add(
                                        RawDocxParagraph(
                                            text = currentText.toString(),
                                            isHeading = isHeading,
                                            isSubheading = isSubheading,
                                            isBullet = isBullet,
                                            startsNewPage = currentStartsNewPage
                                        )
                                    )
                                    currentText.clear()
                                    isHeading = false
                                    isSubheading = false
                                    isBullet = false
                                    currentStartsNewPage = true
                                } else {
                                    currentStartsNewPage = true
                                }
                            }
                            "t" -> if (inParagraph) inTextElement = true
                            "br" -> if (inParagraph) {
                                val brType = findXmlAttribute(parser, "type")
                                if (brType.equals("page", ignoreCase = true)) {
                                    if (currentText.isNotBlank()) {
                                        paragraphs.add(
                                            RawDocxParagraph(
                                                text = currentText.toString(),
                                                isHeading = isHeading,
                                                isSubheading = isSubheading,
                                                isBullet = isBullet,
                                                startsNewPage = currentStartsNewPage
                                            )
                                        )
                                        currentText.clear()
                                        isHeading = false
                                        isSubheading = false
                                        isBullet = false
                                        currentStartsNewPage = true
                                    } else {
                                        currentStartsNewPage = true
                                    }
                                } else {
                                    currentText.append('\n')
                                }
                            }
                            "cr" -> if (inParagraph) currentText.append('\n')
                            "tab" -> if (inParagraph) currentText.append("    ")
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (skipDepth == 0 && inParagraph && inTextElement) {
                        currentText.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = localXmlName(parser.name)
                    if (skipDepth > 0) {
                        skipDepth--
                    } else {
                        when (tag) {
                            "t" -> inTextElement = false
                            "pPr" -> inParagraphProps = false
                            "p" -> {
                                if (inParagraph) {
                                    paragraphs.add(
                                        RawDocxParagraph(
                                            text = currentText.toString(),
                                            isHeading = isHeading,
                                            isSubheading = isSubheading,
                                            isBullet = isBullet,
                                            startsNewPage = currentStartsNewPage
                                        )
                                    )
                                }
                                inParagraph = false
                                inParagraphProps = false
                                inTextElement = false
                            }
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return paragraphs
    }

    private fun countWords(text: String): Int {
        if (text.isBlank()) return 0
        var count = 0
        var inWord = false
        for (ch in text) {
            if (ch.isWhitespace()) {
                inWord = false
            } else if (!inWord) {
                count++
                inWord = true
            }
        }
        return count
    }

    private fun buildPagePreview(text: String): String {
        val clean = text.replace('\n', ' ').replace(Regex("""\s+"""), " ").trim()
        if (clean.length <= 64) return clean
        return "${clean.take(62).trim()}…"
    }

    private fun localXmlName(rawName: String?): String {
        val name = rawName.orEmpty()
        val colonIdx = name.indexOf(':')
        return if (colonIdx >= 0 && colonIdx + 1 < name.length) name.substring(colonIdx + 1) else name
    }

    private fun findXmlAttribute(parser: XmlPullParser, targetLocalName: String): String? {
        for (i in 0 until parser.attributeCount) {
            if (localXmlName(parser.getAttributeName(i)) == targetLocalName) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }

    private fun decodeTextBytes(bytes: ByteArray): String {
        val charset: Charset = when {
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE
            else -> Charsets.UTF_8
        }
        return String(bytes, charset)
    }

    private fun buildSnippetAround(text: String, start: Int, endExclusive: Int): String {
        val clean = text.replace('\n', ' ').replace(Regex("""\s+"""), " ").trim()
        if (clean.length <= 96) return clean
        val safeStart = (start - 28).coerceIn(0, clean.length)
        val safeEnd = (endExclusive + 48).coerceIn(safeStart, clean.length)
        val prefix = if (safeStart > 0) "…" else ""
        val suffix = if (safeEnd < clean.length) "…" else ""
        return "$prefix${clean.substring(safeStart, safeEnd).trim()}$suffix"
    }

    private fun deduplicateLocationsPreservingOrder(
        items: List<DocumentVerseLocation>
    ): List<DocumentVerseLocation> {
        val seen = linkedSetOf<String>()
        val out = mutableListOf<DocumentVerseLocation>()
        items.forEach { loc ->
            val key = "${loc.match.canonicalEnglishRef}::p${loc.pageNumber ?: 0}"
            if (seen.add(key)) {
                out.add(loc)
            }
        }
        return out
    }
}
