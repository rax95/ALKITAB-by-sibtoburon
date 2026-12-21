package com.example.data

import android.graphics.Color
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt

object OriginalOfficeParser {

    private const val MAX_XML_ENTRY_BYTES = 12 * 1024 * 1024
    private const val MAX_SINGLE_MEDIA_BYTES = 8 * 1024 * 1024
    private const val MAX_TOTAL_MEDIA_BYTES = 24 * 1024 * 1024
    private const val MAX_ZIP_ENTRIES = 700
    private const val EMU_PER_POINT = 12700f

    fun buildOriginalTxtDocument(rawPlainText: String): OriginalVisualDocument.TxtDocument {
        val normalized = rawPlainText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace("\t", "    ")

        val rawLines = normalized.split('\n')
        val maxLineNumDigits = rawLines.size.coerceAtLeast(1).toString().length.coerceAtLeast(2)
        val longestRawLen = rawLines.maxOfOrNull { it.length } ?: 0

        val pageWidthPt = if (longestRawLen > 76) 680f else 595.3f
        val pageHeightPt = 841.9f
        val fontSizePt = if (longestRawLen > 76) 9.4f else 10.2f
        val wrapCol = if (longestRawLen > 76) 94 else 80
        val linesPerPage = 48

        val visualLines = mutableListOf<String>()
        val visualLineNumbers = mutableListOf<Int?>()

        rawLines.forEachIndexed { idx, line ->
            val oneBased = idx + 1
            if (line.length <= wrapCol) {
                visualLines.add(line)
                visualLineNumbers.add(oneBased)
            } else {
                var cursor = 0
                var firstChunk = true
                while (cursor < line.length) {
                    val end = (cursor + wrapCol).coerceAtMost(line.length)
                    visualLines.add(line.substring(cursor, end))
                    visualLineNumbers.add(if (firstChunk) oneBased else null)
                    firstChunk = false
                    cursor = end
                }
            }
        }

        if (visualLines.isEmpty()) {
            visualLines.add("")
            visualLineNumbers.add(1)
        }

        val pages = mutableListOf<OriginalVisualDocument.TxtVisualPage>()
        var idx = 0
        var pageNum = 1
        while (idx < visualLines.size) {
            val end = (idx + linesPerPage).coerceAtMost(visualLines.size)
            val pageLines = visualLines.subList(idx, end)
            val pageNums = visualLineNumbers.subList(idx, end)
            val startNum = pageNums.firstOrNull { it != null } ?: 1
            pages.add(
                OriginalVisualDocument.TxtVisualPage(
                    pageNumber = pageNum++,
                    startLineNumber = startNum,
                    lines = pageLines,
                    lineNumbers = pageNums
                )
            )
            idx = end
        }

        return OriginalVisualDocument.TxtDocument(
            pageWidthPt = pageWidthPt,
            pageHeightPt = pageHeightPt,
            fontSizePt = fontSizePt,
            maxLineNumberDigits = maxLineNumDigits,
            pages = pages
        )
    }

    private data class OfficeZipContent(
        val entries: Map<String, ByteArray>
    ) {
        fun getIgnoreCase(path: String): ByteArray? = entries[path.lowercase(Locale.ROOT)]
    }

    private fun readOfficeZipContent(
        zipBytes: ByteArray,
        mediaPrefix: String
    ): OfficeZipContent {
        val map = linkedMapOf<String, ByteArray>()
        var totalMedia = 0
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null && map.size < MAX_ZIP_ENTRIES) {
                if (!entry.isDirectory) {
                    val norm = entry.name.replace('\\', '/').trimStart('/').lowercase(Locale.ROOT)
                    when {
                        norm.endsWith(".xml") || norm.endsWith(".rels") -> {
                            map[norm] = readBounded(zip, MAX_XML_ENTRY_BYTES)
                        }
                        norm.startsWith(mediaPrefix.lowercase(Locale.ROOT)) && isSupportedRasterExtension(norm) -> {
                            if (totalMedia < MAX_TOTAL_MEDIA_BYTES) {
                                val data = readBounded(zip, MAX_SINGLE_MEDIA_BYTES)
                                if (data.isNotEmpty() && data.size <= MAX_SINGLE_MEDIA_BYTES) {
                                    map[norm] = data
                                    totalMedia += data.size
                                }
                            }
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return OfficeZipContent(map)
    }

    private fun isSupportedRasterExtension(path: String): Boolean {
        return path.endsWith(".png") ||
            path.endsWith(".jpg") ||
            path.endsWith(".jpeg") ||
            path.endsWith(".webp") ||
            path.endsWith(".bmp") ||
            path.endsWith(".gif")
    }

    private data class DocxStyleDef(
        val basedOn: String? = null,
        val fontSizePt: Float? = null,
        val bold: Boolean? = null,
        val italic: Boolean? = null,
        val colorArgb: Int? = null,
        val align: OriginalTextAlign? = null,
        val spaceBeforePt: Float? = null,
        val spaceAfterPt: Float? = null,
        val fontFamily: OriginalFontStyle? = null
    )

    private data class DocxResolvedStyle(
        val fontSizePt: Float = 11f,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val colorArgb: Int? = null,
        val align: OriginalTextAlign = OriginalTextAlign.START,
        val spaceBeforePt: Float = 0f,
        val spaceAfterPt: Float = 5f,
        val fontFamily: OriginalFontStyle = OriginalFontStyle.SANS
    )

    private data class DocxPageSettings(
        val widthPt: Float = 595.3f,
        val heightPt: Float = 841.9f,
        val marginLeftPt: Float = 56f,
        val marginTopPt: Float = 56f,
        val marginRightPt: Float = 56f,
        val marginBottomPt: Float = 56f
    )

    fun buildOriginalDocxDocument(rawBytes: ByteArray): OriginalVisualDocument.DocxDocument {
        val zip = readOfficeZipContent(rawBytes, mediaPrefix = "word/media/")
        val documentBytes = zip.getIgnoreCase("word/document.xml")
            ?: return OriginalVisualDocument.DocxDocument(
                pageWidthPt = 595.3f,
                pageHeightPt = 841.9f,
                marginLeftPt = 56f,
                marginTopPt = 56f,
                marginRightPt = 56f,
                marginBottomPt = 56f,
                pages = listOf(
                    OriginalVisualDocument.DocxVisualPage(pageNumber = 1, blocks = emptyList())
                )
            )

        val relsMap = zip.getIgnoreCase("word/_rels/document.xml.rels")?.let { relBytes ->
            parseOpenXmlRels(ByteArrayInputStream(relBytes), baseDir = "word")
                .associate { it.id to it.targetPath.lowercase(Locale.ROOT) }
        }.orEmpty()

        val rawStyles = zip.getIgnoreCase("word/styles.xml")?.let { styleBytes ->
            parseDocxStyles(ByteArrayInputStream(styleBytes))
        }.orEmpty()

        val (pageSettings, blocks) = parseDocxVisualBlocks(
            xmlStream = ByteArrayInputStream(documentBytes),
            rawStyles = rawStyles,
            relsMap = relsMap,
            zip = zip
        )

        val contentWidthPt = (pageSettings.widthPt - pageSettings.marginLeftPt - pageSettings.marginRightPt)
            .coerceAtLeast(180f)
        val printableHeightPt = (pageSettings.heightPt - pageSettings.marginTopPt - pageSettings.marginBottomPt)
            .coerceAtLeast(240f)

        val paginatedPages = paginateDocxBlocks(
            blocks = blocks,
            contentWidthPt = contentWidthPt,
            printableHeightPt = printableHeightPt
        )

        return OriginalVisualDocument.DocxDocument(
            pageWidthPt = pageSettings.widthPt,
            pageHeightPt = pageSettings.heightPt,
            marginLeftPt = pageSettings.marginLeftPt,
            marginTopPt = pageSettings.marginTopPt,
            marginRightPt = pageSettings.marginRightPt,
            marginBottomPt = pageSettings.marginBottomPt,
            pages = paginatedPages
        )
    }

    private fun parseDocxStyles(xmlStream: InputStream): Map<String, DocxStyleDef> {
        val parser = newXmlPullParser(xmlStream)
        val result = linkedMapOf<String, DocxStyleDef>()
        var currentStyleId: String? = null
        var basedOn: String? = null
        var inRPr = false
        var inPPr = false
        var fontSizePt: Float? = null
        var bold: Boolean? = null
        var italic: Boolean? = null
        var colorArgb: Int? = null
        var align: OriginalTextAlign? = null
        var spaceBeforePt: Float? = null
        var spaceAfterPt: Float? = null
        var fontFamily: OriginalFontStyle? = null

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (localXmlName(parser.name)) {
                        "style" -> {
                            currentStyleId = findXmlAttribute(parser, "styleId")?.trim()?.lowercase(Locale.ROOT)
                            basedOn = null
                            inRPr = false
                            inPPr = false
                            fontSizePt = null
                            bold = null
                            italic = null
                            colorArgb = null
                            align = null
                            spaceBeforePt = null
                            spaceAfterPt = null
                            fontFamily = null
                        }
                        "basedOn" -> if (currentStyleId != null) {
                            basedOn = findXmlAttribute(parser, "val")?.trim()?.lowercase(Locale.ROOT)
                        }
                        "rPr" -> if (currentStyleId != null) inRPr = true
                        "pPr" -> if (currentStyleId != null) inPPr = true
                        "b" -> if (inRPr) bold = findXmlAttribute(parser, "val")?.let { it != "0" && it != "false" } ?: true
                        "i" -> if (inRPr) italic = findXmlAttribute(parser, "val")?.let { it != "0" && it != "false" } ?: true
                        "sz" -> if (inRPr) {
                            fontSizePt = findXmlAttribute(parser, "val")?.toFloatOrNull()?.div(2f)?.coerceIn(7f, 44f)
                        }
                        "color" -> if (inRPr) {
                            colorArgb = parseHexRgb(findXmlAttribute(parser, "val"))
                        }
                        "rFonts" -> if (inRPr) {
                            val fontName = findXmlAttribute(parser, "ascii") ?: findXmlAttribute(parser, "hAnsi")
                            fontFamily = classifyFontFamily(fontName)
                        }
                        "jc" -> if (inPPr) {
                            align = parseWordAlign(findXmlAttribute(parser, "val"))
                        }
                        "spacing" -> if (inPPr) {
                            findXmlAttribute(parser, "before")?.toFloatOrNull()?.let {
                                spaceBeforePt = (it / 20f).coerceIn(0f, 36f)
                            }
                            findXmlAttribute(parser, "after")?.toFloatOrNull()?.let {
                                spaceAfterPt = (it / 20f).coerceIn(0f, 36f)
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (localXmlName(parser.name)) {
                        "rPr" -> inRPr = false
                        "pPr" -> inPPr = false
                        "style" -> {
                            currentStyleId?.let { id ->
                                result[id] = DocxStyleDef(
                                    basedOn = basedOn,
                                    fontSizePt = fontSizePt,
                                    bold = bold,
                                    italic = italic,
                                    colorArgb = colorArgb,
                                    align = align,
                                    spaceBeforePt = spaceBeforePt,
                                    spaceAfterPt = spaceAfterPt,
                                    fontFamily = fontFamily
                                )
                            }
                            currentStyleId = null
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return result
    }

    private fun resolveDocxStyle(
        styleId: String?,
        rawStyles: Map<String, DocxStyleDef>
    ): DocxResolvedStyle {
        val cleanId = styleId?.trim()?.lowercase(Locale.ROOT)
        val chain = mutableListOf<DocxStyleDef>()
        var cursor = cleanId
        val visited = hashSetOf<String>()
        while (cursor != null && visited.add(cursor)) {
            val def = rawStyles[cursor] ?: break
            chain.add(def)
            cursor = def.basedOn
        }
        chain.reverse()

        var base = when {
            cleanId == "title" || cleanId == "tajuk" -> DocxResolvedStyle(
                fontSizePt = 20f,
                bold = true,
                spaceBeforePt = 4f,
                spaceAfterPt = 10f
            )
            cleanId == "subtitle" -> DocxResolvedStyle(
                fontSizePt = 13.5f,
                italic = true,
                colorArgb = 0xFF4A5568.toInt(),
                spaceAfterPt = 8f
            )
            cleanId == "heading1" || cleanId == "1" -> DocxResolvedStyle(
                fontSizePt = 15.5f,
                bold = true,
                colorArgb = 0xFF1A365D.toInt(),
                spaceBeforePt = 10f,
                spaceAfterPt = 6f
            )
            cleanId == "heading2" || cleanId == "2" -> DocxResolvedStyle(
                fontSizePt = 13.5f,
                bold = true,
                colorArgb = 0xFF2B4C7E.toInt(),
                spaceBeforePt = 8f,
                spaceAfterPt = 5f
            )
            cleanId?.startsWith("heading") == true || cleanId == "3" -> DocxResolvedStyle(
                fontSizePt = 12f,
                bold = true,
                spaceBeforePt = 6f,
                spaceAfterPt = 4f
            )
            else -> DocxResolvedStyle()
        }

        chain.forEach { def ->
            base = base.copy(
                fontSizePt = def.fontSizePt ?: base.fontSizePt,
                bold = def.bold ?: base.bold,
                italic = def.italic ?: base.italic,
                colorArgb = def.colorArgb ?: base.colorArgb,
                align = def.align ?: base.align,
                spaceBeforePt = def.spaceBeforePt ?: base.spaceBeforePt,
                spaceAfterPt = def.spaceAfterPt ?: base.spaceAfterPt,
                fontFamily = def.fontFamily ?: base.fontFamily
            )
        }
        return base
    }

    private fun parseDocxVisualBlocks(
        xmlStream: InputStream,
        rawStyles: Map<String, DocxStyleDef>,
        relsMap: Map<String, String>,
        zip: OfficeZipContent
    ): Pair<DocxPageSettings, List<OriginalVisualDocument.DocxPageBlock>> {
        val parser = newXmlPullParser(xmlStream)
        val blocks = mutableListOf<OriginalVisualDocument.DocxPageBlock>()
        var pageSettings = DocxPageSettings()

        var skipDepth = 0
        var inTable = false
        var inTableGrid = false
        val tableColWidthsPt = mutableListOf<Float>()
        val tableRows = mutableListOf<OriginalTableRow>()
        var inTableRow = false
        val currentRowCells = mutableListOf<OriginalTableCell>()
        var inTableCell = false
        val currentCellParas = mutableListOf<OriginalStyledParagraph>()
        var currentCellFillArgb: Int? = null
        var currentCellBorderArgb: Int? = null
        var inTcPr = false

        var inParagraph = false
        var inPPr = false
        var inPBdr = false
        var inRun = false
        var inRPr = false
        var inText = false
        var inDrawingOrPict = false

        var paraStyleId: String? = null
        var paraAlign: OriginalTextAlign? = null
        var paraLeftIndentPt = 0f
        var paraFirstIndentPt = 0f
        var paraSpaceBeforePt: Float? = null
        var paraSpaceAfterPt: Float? = null
        var paraLineSpacingMult = 1.20f
        var paraShadingArgb: Int? = null
        var paraBottomBorderArgb: Int? = null
        var paraNumId: String? = null
        val listCounters = mutableMapOf<String, Int>()
        var currentStartsNewPage = false
        var pendingPageBreakForNextBlock = false

        val paraRuns = mutableListOf<OriginalStyledRun>()
        var runText = StringBuilder()
        var runBold: Boolean? = null
        var runItalic: Boolean? = null
        var runUnderline = false
        var runStrike = false
        var runSizePt: Float? = null
        var runColorArgb: Int? = null
        var runHighlightArgb: Int? = null
        var runFontFamily: OriginalFontStyle? = null

        var drawingWidthPt = 240f
        var drawingHeightPt = 160f

        fun flushRun() {
            val txt = runText.toString()
            if (txt.isNotEmpty()) {
                val base = resolveDocxStyle(paraStyleId, rawStyles)
                paraRuns.add(
                    OriginalStyledRun(
                        text = txt,
                        fontSizePt = runSizePt ?: base.fontSizePt,
                        bold = runBold ?: base.bold,
                        italic = runItalic ?: base.italic,
                        underline = runUnderline,
                        strike = runStrike,
                        colorArgb = runColorArgb ?: base.colorArgb,
                        highlightColorArgb = runHighlightArgb,
                        fontFamily = runFontFamily ?: base.fontFamily
                    )
                )
            }
            runText = StringBuilder()
        }

        fun buildCurrentParagraph(): OriginalStyledParagraph {
            flushRun()
            val base = resolveDocxStyle(paraStyleId, rawStyles)
            val bulletPrefix = when {
                paraNumId == null -> ""
                paraNumId == "bullet" -> "•"
                else -> {
                    val nextNum = (listCounters[paraNumId] ?: 0) + 1
                    listCounters[paraNumId!!] = nextNum
                    "$nextNum."
                }
            }
            val effectiveLeftIndent = if (bulletPrefix.isNotEmpty() && paraLeftIndentPt < 10f) {
                14f
            } else {
                paraLeftIndentPt
            }
            val nonEmptyRuns = if (paraRuns.isNotEmpty()) {
                paraRuns.toList()
            } else {
                listOf(
                    OriginalStyledRun(
                        text = " ",
                        fontSizePt = (base.fontSizePt * 0.65f).coerceAtLeast(7f)
                    )
                )
            }
            return OriginalStyledParagraph(
                runs = nonEmptyRuns,
                align = paraAlign ?: base.align,
                bulletPrefix = bulletPrefix,
                leftIndentPt = effectiveLeftIndent,
                firstLineIndentPt = paraFirstIndentPt,
                spaceBeforePt = paraSpaceBeforePt ?: base.spaceBeforePt,
                spaceAfterPt = paraSpaceAfterPt ?: base.spaceAfterPt,
                lineSpacingMultiplier = paraLineSpacingMult,
                shadingColorArgb = paraShadingArgb,
                bottomBorderColorArgb = paraBottomBorderArgb
            )
        }

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = localXmlName(parser.name)
                    if (skipDepth > 0) {
                        skipDepth++
                    } else if (tag == "delText" || tag == "instrText" || tag == "del" || tag == "Fallback") {
                        skipDepth = 1
                    } else {
                        when (tag) {
                            "pgSz" -> {
                                val wTwips = findXmlAttribute(parser, "w")?.toFloatOrNull()
                                val hTwips = findXmlAttribute(parser, "h")?.toFloatOrNull()
                                if (wTwips != null && hTwips != null && wTwips > 1000f && hTwips > 1000f) {
                                    pageSettings = pageSettings.copy(
                                        widthPt = (wTwips / 20f).coerceIn(360f, 1200f),
                                        heightPt = (hTwips / 20f).coerceIn(420f, 1600f)
                                    )
                                }
                            }
                            "pgMar" -> {
                                val l = findXmlAttribute(parser, "left")?.toFloatOrNull()?.div(20f)
                                val t = findXmlAttribute(parser, "top")?.toFloatOrNull()?.div(20f)
                                val r = findXmlAttribute(parser, "right")?.toFloatOrNull()?.div(20f)
                                val b = findXmlAttribute(parser, "bottom")?.toFloatOrNull()?.div(20f)
                                pageSettings = pageSettings.copy(
                                    marginLeftPt = l?.coerceIn(24f, 144f) ?: pageSettings.marginLeftPt,
                                    marginTopPt = t?.coerceIn(24f, 144f) ?: pageSettings.marginTopPt,
                                    marginRightPt = r?.coerceIn(24f, 144f) ?: pageSettings.marginRightPt,
                                    marginBottomPt = b?.coerceIn(24f, 144f) ?: pageSettings.marginBottomPt
                                )
                            }
                            "tbl" -> if (!inTable) {
                                inTable = true
                                tableColWidthsPt.clear()
                                tableRows.clear()
                            }
                            "tblGrid" -> if (inTable) inTableGrid = true
                            "gridCol" -> if (inTableGrid) {
                                val wPt = findXmlAttribute(parser, "w")?.toFloatOrNull()?.div(20f) ?: 100f
                                tableColWidthsPt.add(wPt.coerceAtLeast(24f))
                            }
                            "tr" -> if (inTable) {
                                inTableRow = true
                                currentRowCells.clear()
                            }
                            "tc" -> if (inTableRow) {
                                inTableCell = true
                                currentCellParas.clear()
                                currentCellFillArgb = null
                                currentCellBorderArgb = null
                            }
                            "tcPr" -> if (inTableCell && !inParagraph) inTcPr = true
                            "p" -> {
                                inParagraph = true
                                inPPr = false
                                inPBdr = false
                                inRun = false
                                inRPr = false
                                inText = false
                                paraStyleId = null
                                paraAlign = null
                                paraLeftIndentPt = 0f
                                paraFirstIndentPt = 0f
                                paraSpaceBeforePt = null
                                paraSpaceAfterPt = null
                                paraLineSpacingMult = 1.20f
                                paraShadingArgb = null
                                paraBottomBorderArgb = null
                                paraNumId = null
                                paraRuns.clear()
                                currentStartsNewPage = pendingPageBreakForNextBlock
                                pendingPageBreakForNextBlock = false
                            }
                            "pPr" -> if (inParagraph) inPPr = true
                            "pBdr" -> if (inParagraph && inPPr) inPBdr = true
                            "bottom" -> if (inParagraph && inPBdr) {
                                val valAttr = findXmlAttribute(parser, "val")
                                if (!valAttr.equals("none", ignoreCase = true) && !valAttr.equals("nil", ignoreCase = true)) {
                                    paraBottomBorderArgb = parseHexRgb(findXmlAttribute(parser, "color")) ?: 0xFFB0BEC5.toInt()
                                }
                            }
                            "pStyle" -> if (inParagraph && inPPr) {
                                paraStyleId = findXmlAttribute(parser, "val")?.trim()?.lowercase(Locale.ROOT)
                            }
                            "jc" -> if (inParagraph && inPPr) {
                                paraAlign = parseWordAlign(findXmlAttribute(parser, "val"))
                            }
                            "ind" -> if (inParagraph && inPPr) {
                                findXmlAttribute(parser, "left")?.toFloatOrNull()?.let {
                                    paraLeftIndentPt = (it / 20f).coerceIn(0f, 180f)
                                }
                                findXmlAttribute(parser, "firstLine")?.toFloatOrNull()?.let {
                                    paraFirstIndentPt = (it / 20f).coerceIn(0f, 64f)
                                }
                            }
                            "spacing" -> if (inParagraph && inPPr) {
                                findXmlAttribute(parser, "before")?.toFloatOrNull()?.let {
                                    paraSpaceBeforePt = (it / 20f).coerceIn(0f, 40f)
                                }
                                findXmlAttribute(parser, "after")?.toFloatOrNull()?.let {
                                    paraSpaceAfterPt = (it / 20f).coerceIn(0f, 40f)
                                }
                                val lineVal = findXmlAttribute(parser, "line")?.toFloatOrNull()
                                val rule = findXmlAttribute(parser, "lineRule")
                                if (lineVal != null && (rule == null || rule == "auto")) {
                                    paraLineSpacingMult = (lineVal / 240f).coerceIn(1.0f, 1.8f)
                                }
                            }
                            "shd" -> {
                                val fill = parseHexRgb(findXmlAttribute(parser, "fill"))
                                if (inTcPr && fill != null) {
                                    currentCellFillArgb = fill
                                } else if (inParagraph && inPPr && fill != null) {
                                    paraShadingArgb = fill
                                }
                            }
                            "numPr" -> if (inParagraph && inPPr) {
                                paraNumId = "bullet"
                            }
                            "numId" -> if (inParagraph && inPPr) {
                                val idVal = findXmlAttribute(parser, "val")?.trim()
                                if (!idVal.isNullOrBlank() && idVal != "0") {
                                    // Most templates use small numId for bullets or numbered items; render clean bullet unless ilvl=0 numbered style
                                    paraNumId = "bullet"
                                }
                            }
                            "sectPr" -> if (inParagraph && inPPr) {
                                pendingPageBreakForNextBlock = true
                            }
                            "lastRenderedPageBreak" -> if (!inTableCell) {
                                if (paraRuns.any { it.text.isNotBlank() } || runText.isNotEmpty()) {
                                    blocks.add(
                                        OriginalVisualDocument.DocxPageBlock.Paragraph(
                                            paragraph = buildCurrentParagraph(),
                                            startsNewPage = currentStartsNewPage
                                        )
                                    )
                                    paraRuns.clear()
                                    currentStartsNewPage = true
                                } else {
                                    currentStartsNewPage = true
                                }
                            }
                            "r" -> if (inParagraph) {
                                inRun = true
                                inRPr = false
                                runText = StringBuilder()
                                runBold = null
                                runItalic = null
                                runUnderline = false
                                runStrike = false
                                runSizePt = null
                                runColorArgb = null
                                runHighlightArgb = null
                                runFontFamily = null
                            }
                            "rPr" -> if (inRun) inRPr = true
                            "b" -> if (inRun && inRPr) {
                                runBold = findXmlAttribute(parser, "val")?.let { it != "0" && it != "false" } ?: true
                            }
                            "i" -> if (inRun && inRPr) {
                                runItalic = findXmlAttribute(parser, "val")?.let { it != "0" && it != "false" } ?: true
                            }
                            "u" -> if (inRun && inRPr) {
                                val v = findXmlAttribute(parser, "val")
                                runUnderline = !v.equals("none", ignoreCase = true)
                            }
                            "strike", "dstrike" -> if (inRun && inRPr) {
                                runStrike = findXmlAttribute(parser, "val")?.let { it != "0" && it != "false" } ?: true
                            }
                            "sz" -> if (inRun && inRPr) {
                                runSizePt = findXmlAttribute(parser, "val")?.toFloatOrNull()?.div(2f)?.coerceIn(7f, 44f)
                            }
                            "color" -> if (inRun && inRPr) {
                                runColorArgb = parseHexRgb(findXmlAttribute(parser, "val"))
                            }
                            "highlight" -> if (inRun && inRPr) {
                                runHighlightArgb = parseWordHighlightColor(findXmlAttribute(parser, "val"))
                            }
                            "rFonts" -> if (inRun && inRPr) {
                                val fontName = findXmlAttribute(parser, "ascii") ?: findXmlAttribute(parser, "hAnsi")
                                runFontFamily = classifyFontFamily(fontName)
                            }
                            "drawing", "pict" -> if (inRun && !inTableCell) {
                                inDrawingOrPict = true
                                drawingWidthPt = 260f
                                drawingHeightPt = 160f
                            }
                            "extent" -> if (inDrawingOrPict) {
                                val cx = findXmlAttribute(parser, "cx")?.toFloatOrNull()
                                val cy = findXmlAttribute(parser, "cy")?.toFloatOrNull()
                                if (cx != null && cy != null && cx > 0f && cy > 0f) {
                                    drawingWidthPt = (cx / EMU_PER_POINT).coerceIn(32f, 540f)
                                    drawingHeightPt = (cy / EMU_PER_POINT).coerceIn(24f, 640f)
                                }
                            }
                            "blip", "imagedata" -> if (inDrawingOrPict) {
                                val rId = findXmlAttribute(parser, "embed") ?: findXmlAttribute(parser, "id")
                                val targetPath = rId?.let { relsMap[it] }
                                val imgBytes = targetPath?.let { zip.getIgnoreCase(it) }
                                if (imgBytes != null && imgBytes.isNotEmpty()) {
                                    blocks.add(
                                        OriginalVisualDocument.DocxPageBlock.Image(
                                            imageBytes = imgBytes,
                                            widthPt = drawingWidthPt,
                                            heightPt = drawingHeightPt,
                                            align = paraAlign ?: OriginalTextAlign.CENTER,
                                            startsNewPage = currentStartsNewPage
                                        )
                                    )
                                    currentStartsNewPage = false
                                }
                            }
                            "t" -> if (inRun) inText = true
                            "br" -> if (inRun) {
                                val brType = findXmlAttribute(parser, "type")
                                if (brType.equals("page", ignoreCase = true) && !inTableCell) {
                                    if (paraRuns.any { it.text.isNotBlank() } || runText.isNotEmpty()) {
                                        blocks.add(
                                            OriginalVisualDocument.DocxPageBlock.Paragraph(
                                                paragraph = buildCurrentParagraph(),
                                                startsNewPage = currentStartsNewPage
                                            )
                                        )
                                        paraRuns.clear()
                                        currentStartsNewPage = true
                                    } else {
                                        currentStartsNewPage = true
                                    }
                                } else {
                                    runText.append('\n')
                                }
                            }
                            "cr" -> if (inRun) runText.append('\n')
                            "tab" -> if (inRun) runText.append("    ")
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (skipDepth == 0 && inRun && inText) {
                        runText.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = localXmlName(parser.name)
                    if (skipDepth > 0) {
                        skipDepth--
                    } else {
                        when (tag) {
                            "t" -> inText = false
                            "rPr" -> inRPr = false
                            "drawing", "pict" -> inDrawingOrPict = false
                            "r" -> {
                                flushRun()
                                inRun = false
                                inRPr = false
                                inText = false
                            }
                            "pBdr" -> inPBdr = false
                            "pPr" -> inPPr = false
                            "p" -> {
                                if (inParagraph) {
                                    val para = buildCurrentParagraph()
                                    if (inTableCell) {
                                        currentCellParas.add(para)
                                    } else {
                                        blocks.add(
                                            OriginalVisualDocument.DocxPageBlock.Paragraph(
                                                paragraph = para,
                                                startsNewPage = currentStartsNewPage
                                            )
                                        )
                                    }
                                }
                                inParagraph = false
                            }
                            "tcPr" -> inTcPr = false
                            "tc" -> {
                                if (inTableCell) {
                                    currentRowCells.add(
                                        OriginalTableCell(
                                            paragraphs = currentCellParas.toList(),
                                            fillColorArgb = currentCellFillArgb,
                                            borderColorArgb = currentCellBorderArgb
                                        )
                                    )
                                }
                                inTableCell = false
                            }
                            "tr" -> {
                                if (inTableRow && currentRowCells.isNotEmpty()) {
                                    tableRows.add(OriginalTableRow(currentRowCells.toList()))
                                }
                                inTableRow = false
                            }
                            "tblGrid" -> inTableGrid = false
                            "tbl" -> {
                                if (inTable && tableRows.isNotEmpty()) {
                                    val colCount = maxOf(
                                        tableColWidthsPt.size,
                                        tableRows.maxOfOrNull { it.cells.size } ?: 1
                                    ).coerceAtLeast(1)
                                    val ratios = if (tableColWidthsPt.size == colCount) {
                                        val sum = tableColWidthsPt.sum().coerceAtLeast(1f)
                                        tableColWidthsPt.map { it / sum }
                                    } else {
                                        List(colCount) { 1f / colCount }
                                    }
                                    blocks.add(
                                        OriginalVisualDocument.DocxPageBlock.Table(
                                            colWidthRatios = ratios,
                                            rows = tableRows.toList(),
                                            startsNewPage = currentStartsNewPage
                                        )
                                    )
                                    currentStartsNewPage = false
                                }
                                inTable = false
                            }
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        return pageSettings to blocks
    }

    private fun paginateDocxBlocks(
        blocks: List<OriginalVisualDocument.DocxPageBlock>,
        contentWidthPt: Float,
        printableHeightPt: Float
    ): List<OriginalVisualDocument.DocxVisualPage> {
        if (blocks.isEmpty()) {
            return listOf(
                OriginalVisualDocument.DocxVisualPage(pageNumber = 1, blocks = emptyList())
            )
        }

        val pages = mutableListOf<OriginalVisualDocument.DocxVisualPage>()
        var currentPageBlocks = mutableListOf<OriginalVisualDocument.DocxPageBlock>()
        var usedHeight = 0f

        blocks.forEach { block ->
            val blockHeight = try {
                OriginalDocumentBitmapRenderer.measureDocxBlockHeightPt(block, contentWidthPt)
            } catch (_: Throwable) {
                estimateDocxBlockHeightPt(block, contentWidthPt)
            }.coerceAtLeast(8f)

            val forceBreak = block.startsNewPage && currentPageBlocks.isNotEmpty()
            val overflowBreak = currentPageBlocks.isNotEmpty() && (usedHeight + blockHeight > printableHeightPt)

            if (forceBreak || overflowBreak) {
                pages.add(
                    OriginalVisualDocument.DocxVisualPage(
                        pageNumber = pages.size + 1,
                        blocks = currentPageBlocks.toList()
                    )
                )
                currentPageBlocks = mutableListOf()
                usedHeight = 0f
            }

            currentPageBlocks.add(block)
            usedHeight += blockHeight
        }

        if (currentPageBlocks.isNotEmpty() || pages.isEmpty()) {
            pages.add(
                OriginalVisualDocument.DocxVisualPage(
                    pageNumber = pages.size + 1,
                    blocks = currentPageBlocks.toList()
                )
            )
        }

        return pages
    }

    private fun estimateDocxBlockHeightPt(
        block: OriginalVisualDocument.DocxPageBlock,
        contentWidthPt: Float
    ): Float {
        return when (block) {
            is OriginalVisualDocument.DocxPageBlock.Paragraph -> {
                val p = block.paragraph
                val text = buildString {
                    if (p.bulletPrefix.isNotBlank()) append(p.bulletPrefix).append(' ')
                    p.runs.forEach { append(it.text) }
                }
                val avgFont = p.runs.firstOrNull()?.fontSizePt ?: 11f
                val availW = (contentWidthPt - p.leftIndentPt).coerceAtLeast(60f)
                val charsPerLine = (availW / (avgFont * 0.52f)).toInt().coerceAtLeast(12)
                val explicitLines = text.split('\n').sumOf { line ->
                    ((line.length + charsPerLine - 1) / charsPerLine).coerceAtLeast(1)
                }.coerceAtLeast(1)
                p.spaceBeforePt + (explicitLines * avgFont * p.lineSpacingMultiplier) + p.spaceAfterPt
            }
            is OriginalVisualDocument.DocxPageBlock.Image -> {
                val aspect = block.widthPt / block.heightPt.coerceAtLeast(1f)
                val fittedW = block.widthPt.coerceIn(24f, contentWidthPt)
                val fittedH = (fittedW / aspect.coerceAtLeast(0.1f)).coerceAtLeast(24f)
                fittedH + block.spaceAfterPt
            }
            is OriginalVisualDocument.DocxPageBlock.Table -> {
                val rows = block.rows.size.coerceAtLeast(1)
                (rows * 26f) + block.spaceAfterPt
            }
        }
    }

    // -------------------------------------------------------------------------
    // PPTX Original Slide Deck Builder
    // -------------------------------------------------------------------------

    private data class PptxBoxBounds(
        val leftNorm: Float,
        val topNorm: Float,
        val widthNorm: Float,
        val heightNorm: Float
    )

    private data class PptxBackground(
        val colorArgb: Int? = null,
        val imageBytes: ByteArray? = null
    )

    private data class PptxLayoutTemplate(
        val background: PptxBackground = PptxBackground(),
        val placeholderBounds: Map<String, PptxBoxBounds> = emptyMap()
    )

    fun buildOriginalPptxDeck(
        rawBytes: ByteArray,
        orderedSlidePaths: List<String>
    ): OriginalVisualDocument.PptxDocument {
        val zip = readOfficeZipContent(rawBytes, mediaPrefix = "ppt/media/")

        val (slideWidthEmu, slideHeightEmu) = zip.getIgnoreCase("ppt/presentation.xml")
            ?.let { parsePptxSlideSizeEmu(ByteArrayInputStream(it)) }
            ?: (12192000f to 6858000f) // default 16:9 widescreen

        val slideWidthPt = (slideWidthEmu / EMU_PER_POINT).coerceIn(320f, 1600f)
        val slideHeightPt = (slideHeightEmu / EMU_PER_POINT).coerceIn(240f, 1200f)

        val themeEntry = zip.entries.entries
            .firstOrNull { it.key.startsWith("ppt/theme/theme") && it.key.endsWith(".xml") }
            ?.value
        val themeColors = if (themeEntry != null) {
            parsePptxThemeColors(ByteArrayInputStream(themeEntry))
        } else {
            defaultPptxThemeColors()
        }

        val slides = orderedSlidePaths.mapIndexed { idx, slidePath ->
            val slideNum = idx + 1
            val normSlidePath = slidePath.lowercase(Locale.ROOT)
            val slideBytes = zip.getIgnoreCase(normSlidePath)
            val slideRels = readRelsMapForPart(zip, normSlidePath)
            val layoutPath = slideRels.values.firstOrNull { it.contains("slidelayout") }
            val layoutRels = layoutPath?.let { readRelsMapForPart(zip, it) }.orEmpty()
            val masterPath = layoutRels.values.firstOrNull { it.contains("slidemaster") }
            val masterRels = masterPath?.let { readRelsMapForPart(zip, it) }.orEmpty()

            val masterTemplate = masterPath?.let { mp ->
                zip.getIgnoreCase(mp)?.let { bytes ->
                    parsePptxTemplate(ByteArrayInputStream(bytes), masterRels, zip, themeColors, slideWidthEmu, slideHeightEmu)
                }
            } ?: PptxLayoutTemplate()

            val layoutTemplate = layoutPath?.let { lp ->
                zip.getIgnoreCase(lp)?.let { bytes ->
                    parsePptxTemplate(ByteArrayInputStream(bytes), layoutRels, zip, themeColors, slideWidthEmu, slideHeightEmu)
                }
            } ?: PptxLayoutTemplate()

            val mergedPlaceholders = masterTemplate.placeholderBounds + layoutTemplate.placeholderBounds
            val fallbackBg = when {
                layoutTemplate.background.colorArgb != null || layoutTemplate.background.imageBytes != null ->
                    layoutTemplate.background
                masterTemplate.background.colorArgb != null || masterTemplate.background.imageBytes != null ->
                    masterTemplate.background
                else -> PptxBackground(colorArgb = Color.WHITE)
            }

            if (slideBytes != null) {
                parsePptxVisualSlide(
                    slideNumber = slideNum,
                    xmlStream = ByteArrayInputStream(slideBytes),
                    relsMap = slideRels,
                    zip = zip,
                    themeColors = themeColors,
                    slideWidthEmu = slideWidthEmu,
                    slideHeightEmu = slideHeightEmu,
                    fallbackBg = fallbackBg,
                    placeholderBounds = mergedPlaceholders
                )
            } else {
                OriginalVisualDocument.PptxSlide(
                    slideNumber = slideNum,
                    backgroundColorArgb = Color.WHITE,
                    elements = emptyList()
                )
            }
        }

        return OriginalVisualDocument.PptxDocument(
            slideWidthPt = slideWidthPt,
            slideHeightPt = slideHeightPt,
            slides = slides.ifEmpty {
                listOf(
                    OriginalVisualDocument.PptxSlide(
                        slideNumber = 1,
                        backgroundColorArgb = Color.WHITE,
                        elements = emptyList()
                    )
                )
            }
        )
    }

    private fun readRelsMapForPart(zip: OfficeZipContent, partPath: String): Map<String, String> {
        val slash = partPath.lastIndexOf('/')
        val dir = if (slash > 0) partPath.substring(0, slash) else ""
        val file = if (slash >= 0) partPath.substring(slash + 1) else partPath
        val relsPath = if (dir.isNotEmpty()) "$dir/_rels/$file.rels" else "_rels/$file.rels"
        val bytes = zip.getIgnoreCase(relsPath) ?: return emptyMap()
        return parseOpenXmlRels(ByteArrayInputStream(bytes), baseDir = dir)
            .associate { it.id to it.targetPath.lowercase(Locale.ROOT) }
    }

    private fun parsePptxSlideSizeEmu(xmlStream: InputStream): Pair<Float, Float>? {
        val parser = newXmlPullParser(xmlStream)
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG && localXmlName(parser.name) == "sldSz") {
                val cx = findXmlAttribute(parser, "cx")?.toFloatOrNull()
                val cy = findXmlAttribute(parser, "cy")?.toFloatOrNull()
                if (cx != null && cy != null && cx > 100000f && cy > 100000f) {
                    return cx to cy
                }
            }
            eventType = parser.next()
        }
        return null
    }

    private fun defaultPptxThemeColors(): Map<String, Int> = mapOf(
        "dk1" to 0xFF1F2429.toInt(),
        "lt1" to Color.WHITE,
        "dk2" to 0xFF1F497D.toInt(),
        "lt2" to 0xFFEEECE1.toInt(),
        "accent1" to 0xFF4F81BD.toInt(),
        "accent2" to 0xFFC0504D.toInt(),
        "accent3" to 0xFF9BBB59.toInt(),
        "accent4" to 0xFF8064A2.toInt(),
        "accent5" to 0xFF4BACC6.toInt(),
        "accent6" to 0xFFF79646.toInt(),
        "tx1" to 0xFF1F2429.toInt(),
        "bg1" to Color.WHITE,
        "tx2" to 0xFF1F497D.toInt(),
        "bg2" to 0xFFEEECE1.toInt()
    )

    private fun parsePptxThemeColors(xmlStream: InputStream): Map<String, Int> {
        val map = defaultPptxThemeColors().toMutableMap()
        val parser = newXmlPullParser(xmlStream)
        var inClrScheme = false
        var currentKey: String? = null
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = localXmlName(parser.name)
                    when {
                        tag == "clrScheme" -> inClrScheme = true
                        inClrScheme && tag in setOf("dk1", "lt1", "dk2", "lt2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6") -> {
                            currentKey = tag
                        }
                        inClrScheme && currentKey != null && tag == "srgbClr" -> {
                            parseHexRgb(findXmlAttribute(parser, "val"))?.let { map[currentKey] = it }
                        }
                        inClrScheme && currentKey != null && tag == "sysClr" -> {
                            parseHexRgb(findXmlAttribute(parser, "lastClr"))?.let { map[currentKey] = it }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = localXmlName(parser.name)
                    if (tag == "clrScheme") {
                        inClrScheme = false
                    } else if (tag == currentKey) {
                        currentKey = null
                    }
                }
            }
            eventType = parser.next()
        }
        map["dk1"]?.let { map["tx1"] = it }
        map["lt1"]?.let { map["bg1"] = it }
        map["dk2"]?.let { map["tx2"] = it }
        map["lt2"]?.let { map["bg2"] = it }
        return map
    }

    private fun parsePptxTemplate(
        xmlStream: InputStream,
        relsMap: Map<String, String>,
        zip: OfficeZipContent,
        themeColors: Map<String, Int>,
        slideWidthEmu: Float,
        slideHeightEmu: Float
    ): PptxLayoutTemplate {
        val parser = newXmlPullParser(xmlStream)
        var bg = PptxBackground()
        val placeholders = mutableMapOf<String, PptxBoxBounds>()

        var inBg = false
        var inSp = false
        var inSpPr = false
        var inXfrm = false
        var currentPhKey: String? = null
        var offX = 0f
        var offY = 0f
        var extW = 0f
        var extH = 0f
        var hasXfrm = false

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = localXmlName(parser.name)
                    when {
                        tag == "bg" -> inBg = true
                        inBg && tag == "srgbClr" -> {
                            parseHexRgb(findXmlAttribute(parser, "val"))?.let {
                                bg = bg.copy(colorArgb = it)
                            }
                        }
                        inBg && tag == "schemeClr" -> {
                            resolveThemeColor(findXmlAttribute(parser, "val"), themeColors)?.let {
                                bg = bg.copy(colorArgb = it)
                            }
                        }
                        inBg && tag == "blip" -> {
                            val rId = findXmlAttribute(parser, "embed")
                            val imgBytes = rId?.let { relsMap[it] }?.let { zip.getIgnoreCase(it) }
                            if (imgBytes != null && imgBytes.isNotEmpty()) {
                                bg = bg.copy(imageBytes = imgBytes)
                            }
                        }
                        tag == "sp" -> {
                            inSp = true
                            inSpPr = false
                            inXfrm = false
                            currentPhKey = null
                            hasXfrm = false
                        }
                        inSp && tag == "ph" -> {
                            val phType = findXmlAttribute(parser, "type")?.trim()?.lowercase(Locale.ROOT) ?: "body"
                            val phIdx = findXmlAttribute(parser, "idx")?.trim().orEmpty()
                            currentPhKey = if (phIdx.isNotEmpty()) "$phType:$phIdx" else phType
                        }
                        inSp && tag == "spPr" -> inSpPr = true
                        inSpPr && tag == "xfrm" -> inXfrm = true
                        inXfrm && tag == "off" -> {
                            offX = findXmlAttribute(parser, "x")?.toFloatOrNull() ?: 0f
                            offY = findXmlAttribute(parser, "y")?.toFloatOrNull() ?: 0f
                            hasXfrm = true
                        }
                        inXfrm && tag == "ext" -> {
                            extW = findXmlAttribute(parser, "cx")?.toFloatOrNull() ?: 0f
                            extH = findXmlAttribute(parser, "cy")?.toFloatOrNull() ?: 0f
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = localXmlName(parser.name)
                    when (tag) {
                        "bg" -> inBg = false
                        "xfrm" -> inXfrm = false
                        "spPr" -> inSpPr = false
                        "sp" -> {
                            val key = currentPhKey
                            if (key != null && hasXfrm && extW > 0f && extH > 0f) {
                                val bounds = PptxBoxBounds(
                                    leftNorm = (offX / slideWidthEmu).coerceIn(0f, 0.98f),
                                    topNorm = (offY / slideHeightEmu).coerceIn(0f, 0.98f),
                                    widthNorm = (extW / slideWidthEmu).coerceIn(0.02f, 1f),
                                    heightNorm = (extH / slideHeightEmu).coerceIn(0.02f, 1f)
                                )
                                placeholders[key] = bounds
                                val typeOnly = key.substringBefore(':')
                                placeholders.putIfAbsent(typeOnly, bounds)
                            }
                            inSp = false
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return PptxLayoutTemplate(bg, placeholders)
    }

    private enum class PptxColorTarget {
        NONE, BG, SHAPE_FILL, SHAPE_BORDER, RUN_COLOR, RUN_HIGHLIGHT
    }

    private fun parsePptxVisualSlide(
        slideNumber: Int,
        xmlStream: InputStream,
        relsMap: Map<String, String>,
        zip: OfficeZipContent,
        themeColors: Map<String, Int>,
        slideWidthEmu: Float,
        slideHeightEmu: Float,
        fallbackBg: PptxBackground,
        placeholderBounds: Map<String, PptxBoxBounds>
    ): OriginalVisualDocument.PptxSlide {
        val parser = newXmlPullParser(xmlStream)
        val elements = mutableListOf<OriginalVisualDocument.PptxElement>()

        var slideBgColor: Int? = fallbackBg.colorArgb
        var slideBgImage: ByteArray? = fallbackBg.imageBytes
        var skipDepth = 0

        var inBg = false
        var colorTarget = PptxColorTarget.NONE

        // Shape state (<p:sp> or <p:pic>)
        var currentElementTag: String? = null // "sp" or "pic"
        var inSpPr = false
        var inSpXfrm = false
        var inLn = false
        var inTxBody = false
        var inBodyPr = false

        var phType: String? = null
        var phIdx: String? = null
        var hasXfrm = false
        var offX = 0f
        var offY = 0f
        var extW = 0f
        var extH = 0f

        var shapeFillArgb: Int? = null
        var shapeBorderArgb: Int? = null
        var shapeBorderWidthPt = 1f
        var shapeIsRoundRect = false
        var shapeVerticalAnchor = OriginalVerticalAnchor.TOP
        var marginLeftPt = 7.2f
        var marginTopPt = 3.6f
        var marginRightPt = 7.2f
        var marginBottomPt = 3.6f
        var picImageBytes: ByteArray? = null

        val shapeParagraphs = mutableListOf<OriginalStyledParagraph>()
        var inParagraph = false
        var inPPr = false
        var paraAlign = OriginalTextAlign.START
        var paraLevel = 0
        var paraHasBullet = false
        var paraBuNone = false
        var paraBulletChar = "•"
        var paraAutoNumIdx = 0
        var paraSpaceBeforePt = 0f
        var paraSpaceAfterPt = 4f
        val paraRuns = mutableListOf<OriginalStyledRun>()

        var inRun = false
        var inRPr = false
        var inText = false
        var runText = StringBuilder()
        var runSizePt: Float? = null
        var runBold = false
        var runItalic = false
        var runUnderline = false
        var runStrike = false
        var runColorArgb: Int? = null
        var runHighlightArgb: Int? = null
        var runFontFamily = OriginalFontStyle.SANS

        // Table state (<p:graphicFrame> / <a:tbl>)
        var inGraphicFrame = false
        var inGfXfrm = false
        var gfHasXfrm = false
        var gfOffX = 0f
        var gfOffY = 0f
        var gfExtW = 0f
        var gfExtH = 0f
        var inTable = false
        val tableColWidthsEmu = mutableListOf<Float>()
        val tableRows = mutableListOf<OriginalTableRow>()
        var inTableRow = false
        val rowCells = mutableListOf<OriginalTableCell>()
        var inTableCell = false
        val cellParas = mutableListOf<OriginalStyledParagraph>()
        var cellFillArgb: Int? = null
        var inTcPr = false

        fun isTitlePlaceholder(): Boolean = phType == "title" || phType == "ctrtitle"
        fun isSubtitlePlaceholder(): Boolean = phType == "subtitle"

        fun defaultRunFontSize(): Float = when {
            isTitlePlaceholder() -> 24f
            isSubtitlePlaceholder() -> 15f
            inTableCell -> 10.5f
            else -> 13.5f
        }

        fun flushRun() {
            val txt = runText.toString()
            if (txt.isNotEmpty()) {
                paraRuns.add(
                    OriginalStyledRun(
                        text = txt,
                        fontSizePt = runSizePt ?: defaultRunFontSize(),
                        bold = runBold || isTitlePlaceholder(),
                        italic = runItalic,
                        underline = runUnderline,
                        strike = runStrike,
                        colorArgb = runColorArgb,
                        highlightColorArgb = runHighlightArgb,
                        fontFamily = runFontFamily
                    )
                )
            }
            runText = StringBuilder()
        }

        fun flushParagraph() {
            flushRun()
            val hasBullet = !isTitlePlaceholder() && !isSubtitlePlaceholder() && !paraBuNone &&
                (paraHasBullet || paraLevel > 0)
            val prefix = when {
                !hasBullet -> ""
                paraAutoNumIdx > 0 -> "$paraAutoNumIdx."
                else -> paraBulletChar
            }
            val align = if (isTitlePlaceholder() && paraAlign == OriginalTextAlign.START && phType == "ctrtitle") {
                OriginalTextAlign.CENTER
            } else {
                paraAlign
            }
            val nonEmpty = if (paraRuns.isNotEmpty()) {
                paraRuns.toList()
            } else {
                listOf(OriginalStyledRun(text = " ", fontSizePt = defaultRunFontSize() * 0.65f))
            }
            val para = OriginalStyledParagraph(
                runs = nonEmpty,
                align = align,
                bulletPrefix = prefix,
                leftIndentPt = (paraLevel * 14f) + if (prefix.isNotEmpty()) 10f else 0f,
                spaceBeforePt = paraSpaceBeforePt,
                spaceAfterPt = paraSpaceAfterPt,
                lineSpacingMultiplier = 1.18f
            )
            if (inTableCell) {
                cellParas.add(para)
            } else {
                shapeParagraphs.add(para)
            }
        }

        fun resolveElementBounds(): PptxBoxBounds {
            if (hasXfrm && extW > 0f && extH > 0f) {
                return PptxBoxBounds(
                    leftNorm = (offX / slideWidthEmu).coerceIn(0f, 0.98f),
                    topNorm = (offY / slideHeightEmu).coerceIn(0f, 0.98f),
                    widthNorm = (extW / slideWidthEmu).coerceIn(0.02f, 1f),
                    heightNorm = (extH / slideHeightEmu).coerceIn(0.02f, 1f)
                )
            }
            val idxKey = if (!phType.isNullOrBlank() && !phIdx.isNullOrBlank()) "$phType:$phIdx" else null
            val fromTemplate = (idxKey?.let { placeholderBounds[it] })
                ?: phType?.let { placeholderBounds[it] }
            if (fromTemplate != null) return fromTemplate

            return when (phType) {
                "ctrtitle" -> PptxBoxBounds(0.08f, 0.24f, 0.84f, 0.24f)
                "title" -> PptxBoxBounds(0.06f, 0.05f, 0.88f, 0.14f)
                "subtitle" -> PptxBoxBounds(0.10f, 0.50f, 0.80f, 0.20f)
                "sldnum", "ftr", "dt" -> PptxBoxBounds(0.06f, 0.90f, 0.88f, 0.07f)
                else -> PptxBoxBounds(0.06f, 0.22f, 0.88f, 0.68f)
            }
        }

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = localXmlName(parser.name)
                    if (skipDepth > 0) {
                        skipDepth++
                    } else if (tag == "Fallback" || tag == "extLst") {
                        skipDepth = 1
                    } else {
                        when (tag) {
                            "bg" -> inBg = true
                            "bgPr", "bgRef" -> if (inBg) colorTarget = PptxColorTarget.BG

                            "sp", "pic" -> if (!inTableCell) {
                                currentElementTag = tag
                                inSpPr = false
                                inSpXfrm = false
                                inLn = false
                                inTxBody = false
                                inBodyPr = false
                                phType = null
                                phIdx = null
                                hasXfrm = false
                                offX = 0f
                                offY = 0f
                                extW = 0f
                                extH = 0f
                                shapeFillArgb = null
                                shapeBorderArgb = null
                                shapeBorderWidthPt = 1f
                                shapeIsRoundRect = false
                                shapeVerticalAnchor = OriginalVerticalAnchor.TOP
                                marginLeftPt = 7.2f
                                marginTopPt = 3.6f
                                marginRightPt = 7.2f
                                marginBottomPt = 3.6f
                                picImageBytes = null
                                shapeParagraphs.clear()
                            }

                            "ph" -> if (currentElementTag == "sp") {
                                phType = findXmlAttribute(parser, "type")?.trim()?.lowercase(Locale.ROOT)?.ifBlank { "body" } ?: "body"
                                phIdx = findXmlAttribute(parser, "idx")?.trim()
                            }

                            "graphicFrame" -> {
                                inGraphicFrame = true
                                inGfXfrm = false
                                gfHasXfrm = false
                                tableColWidthsEmu.clear()
                                tableRows.clear()
                            }

                            "spPr" -> if (currentElementTag != null) {
                                inSpPr = true
                                inLn = false
                            }

                            "xfrm" -> {
                                if (inSpPr) inSpXfrm = true
                                else if (inGraphicFrame && !inTable) inGfXfrm = true
                            }

                            "off" -> {
                                val x = findXmlAttribute(parser, "x")?.toFloatOrNull() ?: 0f
                                val y = findXmlAttribute(parser, "y")?.toFloatOrNull() ?: 0f
                                if (inSpXfrm) {
                                    offX = x
                                    offY = y
                                    hasXfrm = true
                                } else if (inGfXfrm) {
                                    gfOffX = x
                                    gfOffY = y
                                    gfHasXfrm = true
                                }
                            }

                            "ext" -> {
                                val cx = findXmlAttribute(parser, "cx")?.toFloatOrNull() ?: 0f
                                val cy = findXmlAttribute(parser, "cy")?.toFloatOrNull() ?: 0f
                                if (inSpXfrm) {
                                    extW = cx
                                    extH = cy
                                } else if (inGfXfrm) {
                                    gfExtW = cx
                                    gfExtH = cy
                                }
                            }

                            "prstGeom" -> if (inSpPr) {
                                val prst = findXmlAttribute(parser, "prst").orEmpty().lowercase(Locale.ROOT)
                                shapeIsRoundRect = prst.contains("roundrect") || prst == "ellipse"
                            }

                            "ln" -> if (inSpPr) {
                                inLn = true
                                colorTarget = PptxColorTarget.SHAPE_BORDER
                                findXmlAttribute(parser, "w")?.toFloatOrNull()?.let { wEmu ->
                                    shapeBorderWidthPt = (wEmu / EMU_PER_POINT).coerceIn(0.6f, 6f)
                                }
                            }

                            "solidFill" -> {
                                colorTarget = when {
                                    inBg -> PptxColorTarget.BG
                                    inRPr -> PptxColorTarget.RUN_COLOR
                                    inTcPr -> PptxColorTarget.SHAPE_FILL
                                    inLn -> PptxColorTarget.SHAPE_BORDER
                                    inSpPr -> PptxColorTarget.SHAPE_FILL
                                    else -> colorTarget
                                }
                            }

                            "highlight" -> if (inRPr) colorTarget = PptxColorTarget.RUN_HIGHLIGHT

                            "noFill" -> {
                                if (inSpPr && !inLn) shapeFillArgb = null
                                else if (inLn) shapeBorderArgb = null
                                else if (inTcPr) cellFillArgb = null
                            }

                            "srgbClr", "schemeClr" -> {
                                val rawCol = if (tag == "srgbClr") {
                                    parseHexRgb(findXmlAttribute(parser, "val"))
                                } else {
                                    resolveThemeColor(findXmlAttribute(parser, "val"), themeColors)
                                }
                                if (rawCol != null) {
                                    when (colorTarget) {
                                        PptxColorTarget.BG -> slideBgColor = rawCol
                                        PptxColorTarget.SHAPE_FILL -> {
                                            if (inTcPr) cellFillArgb = rawCol else shapeFillArgb = rawCol
                                        }
                                        PptxColorTarget.SHAPE_BORDER -> shapeBorderArgb = rawCol
                                        PptxColorTarget.RUN_COLOR -> runColorArgb = rawCol
                                        PptxColorTarget.RUN_HIGHLIGHT -> runHighlightArgb = rawCol
                                        PptxColorTarget.NONE -> Unit
                                    }
                                }
                            }

                            "blip" -> {
                                val rId = findXmlAttribute(parser, "embed")
                                val imgBytes = rId?.let { relsMap[it] }?.let { zip.getIgnoreCase(it) }
                                if (imgBytes != null && imgBytes.isNotEmpty()) {
                                    if (inBg) {
                                        slideBgImage = imgBytes
                                    } else if (currentElementTag == "pic") {
                                        picImageBytes = imgBytes
                                    }
                                }
                            }

                            "txBody" -> if (currentElementTag == "sp") inTxBody = true
                            "bodyPr" -> if (inTxBody) {
                                inBodyPr = true
                                shapeVerticalAnchor = when (findXmlAttribute(parser, "anchor")?.lowercase(Locale.ROOT)) {
                                    "ctr" -> OriginalVerticalAnchor.CENTER
                                    "b" -> OriginalVerticalAnchor.BOTTOM
                                    else -> OriginalVerticalAnchor.TOP
                                }
                                findXmlAttribute(parser, "lIns")?.toFloatOrNull()?.let {
                                    marginLeftPt = (it / EMU_PER_POINT).coerceIn(0f, 36f)
                                }
                                findXmlAttribute(parser, "tIns")?.toFloatOrNull()?.let {
                                    marginTopPt = (it / EMU_PER_POINT).coerceIn(0f, 36f)
                                }
                                findXmlAttribute(parser, "rIns")?.toFloatOrNull()?.let {
                                    marginRightPt = (it / EMU_PER_POINT).coerceIn(0f, 36f)
                                }
                                findXmlAttribute(parser, "bIns")?.toFloatOrNull()?.let {
                                    marginBottomPt = (it / EMU_PER_POINT).coerceIn(0f, 36f)
                                }
                            }

                            "tbl" -> if (inGraphicFrame) {
                                inTable = true
                                tableColWidthsEmu.clear()
                                tableRows.clear()
                            }
                            "gridCol" -> if (inTable) {
                                val w = findXmlAttribute(parser, "w")?.toFloatOrNull()?.coerceAtLeast(1f) ?: 1000000f
                                tableColWidthsEmu.add(w)
                            }
                            "tr" -> if (inTable) {
                                inTableRow = true
                                rowCells.clear()
                            }
                            "tc" -> if (inTableRow) {
                                inTableCell = true
                                cellParas.clear()
                                cellFillArgb = null
                            }
                            "tcPr" -> if (inTableCell && !inParagraph) inTcPr = true

                            "p" -> if (inTxBody || inTableCell) {
                                inParagraph = true
                                inPPr = false
                                paraAlign = OriginalTextAlign.START
                                paraLevel = 0
                                paraHasBullet = false
                                paraBuNone = false
                                paraBulletChar = "•"
                                paraAutoNumIdx = 0
                                paraSpaceBeforePt = 0f
                                paraSpaceAfterPt = 4f
                                paraRuns.clear()
                            }

                            "pPr" -> if (inParagraph) {
                                inPPr = true
                                paraAlign = parseDrawingAlign(findXmlAttribute(parser, "algn"))
                                paraLevel = findXmlAttribute(parser, "lvl")?.toIntOrNull()?.coerceIn(0, 5) ?: 0
                            }
                            "buChar" -> if (inParagraph && inPPr) {
                                paraHasBullet = true
                                paraBulletChar = findXmlAttribute(parser, "char")?.takeIf { it.isNotBlank() } ?: "•"
                            }
                            "buAutoNum" -> if (inParagraph && inPPr) {
                                paraHasBullet = true
                                paraAutoNumIdx++
                            }
                            "buNone" -> if (inParagraph && inPPr) {
                                paraBuNone = true
                            }

                            "r", "fld" -> if (inParagraph) {
                                inRun = true
                                inRPr = false
                                runText = StringBuilder()
                                runSizePt = null
                                runBold = false
                                runItalic = false
                                runUnderline = false
                                runStrike = false
                                runColorArgb = null
                                runHighlightArgb = null
                                runFontFamily = OriginalFontStyle.SANS
                            }

                            "rPr", "defRPr" -> if (inRun || (inParagraph && inPPr)) {
                                inRPr = true
                                if (inRun) {
                                    findXmlAttribute(parser, "sz")?.toFloatOrNull()?.let {
                                        runSizePt = (it / 100f).coerceIn(7f, 64f)
                                    }
                                    findXmlAttribute(parser, "b")?.let {
                                        runBold = it != "0" && it != "false"
                                    }
                                    findXmlAttribute(parser, "i")?.let {
                                        runItalic = it != "0" && it != "false"
                                    }
                                    findXmlAttribute(parser, "u")?.let {
                                        runUnderline = it != "none"
                                    }
                                    findXmlAttribute(parser, "strike")?.let {
                                        runStrike = it != "noStrike" && it != "none"
                                    }
                                }
                            }
                            "latin" -> if (inRun && inRPr) {
                                runFontFamily = classifyFontFamily(findXmlAttribute(parser, "typeface"))
                            }

                            "t" -> if (inRun) inText = true
                            "br" -> if (inRun || inParagraph) runText.append('\n')
                            "tab" -> if (inRun) runText.append("    ")
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (skipDepth == 0 && inRun && inText) {
                        runText.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = localXmlName(parser.name)
                    if (skipDepth > 0) {
                        skipDepth--
                    } else {
                        when (tag) {
                            "bg" -> {
                                inBg = false
                                colorTarget = PptxColorTarget.NONE
                            }
                            "solidFill", "highlight" -> colorTarget = PptxColorTarget.NONE
                            "t" -> inText = false
                            "rPr", "defRPr" -> inRPr = false
                            "r", "fld" -> {
                                if (inRun) flushRun()
                                inRun = false
                                inRPr = false
                                inText = false
                            }
                            "pPr" -> inPPr = false
                            "p" -> {
                                if (inParagraph) flushParagraph()
                                inParagraph = false
                            }
                            "tcPr" -> inTcPr = false
                            "tc" -> {
                                if (inTableCell) {
                                    rowCells.add(
                                        OriginalTableCell(
                                            paragraphs = cellParas.toList(),
                                            fillColorArgb = cellFillArgb
                                        )
                                    )
                                }
                                inTableCell = false
                            }
                            "tr" -> {
                                if (inTableRow && rowCells.isNotEmpty()) {
                                    tableRows.add(OriginalTableRow(rowCells.toList()))
                                }
                                inTableRow = false
                            }
                            "tbl" -> {
                                if (inTable && tableRows.isNotEmpty()) {
                                    val colCount = maxOf(
                                        tableColWidthsEmu.size,
                                        tableRows.maxOfOrNull { it.cells.size } ?: 1
                                    ).coerceAtLeast(1)
                                    val ratios = if (tableColWidthsEmu.size == colCount) {
                                        val sum = tableColWidthsEmu.sum().coerceAtLeast(1f)
                                        tableColWidthsEmu.map { it / sum }
                                    } else {
                                        List(colCount) { 1f / colCount }
                                    }
                                    val bounds = if (gfHasXfrm && gfExtW > 0f && gfExtH > 0f) {
                                        PptxBoxBounds(
                                            leftNorm = (gfOffX / slideWidthEmu).coerceIn(0f, 0.98f),
                                            topNorm = (gfOffY / slideHeightEmu).coerceIn(0f, 0.98f),
                                            widthNorm = (gfExtW / slideWidthEmu).coerceIn(0.05f, 1f),
                                            heightNorm = (gfExtH / slideHeightEmu).coerceIn(0.05f, 1f)
                                        )
                                    } else {
                                        PptxBoxBounds(0.06f, 0.22f, 0.88f, 0.66f)
                                    }
                                    elements.add(
                                        OriginalVisualDocument.PptxElement.TableBox(
                                            leftNorm = bounds.leftNorm,
                                            topNorm = bounds.topNorm,
                                            widthNorm = bounds.widthNorm,
                                            heightNorm = bounds.heightNorm,
                                            colWidthRatios = ratios,
                                            rows = tableRows.toList()
                                        )
                                    )
                                }
                                inTable = false
                            }
                            "graphicFrame" -> {
                                inGraphicFrame = false
                                inGfXfrm = false
                            }
                            "bodyPr" -> inBodyPr = false
                            "txBody" -> inTxBody = false
                            "ln" -> {
                                inLn = false
                                colorTarget = PptxColorTarget.NONE
                            }
                            "xfrm" -> {
                                inSpXfrm = false
                                inGfXfrm = false
                            }
                            "spPr" -> inSpPr = false
                            "sp", "pic" -> if (tag == currentElementTag) {
                                val bounds = resolveElementBounds()
                                if (tag == "pic") {
                                    val img = picImageBytes
                                    if (img != null && img.isNotEmpty()) {
                                        elements.add(
                                            OriginalVisualDocument.PptxElement.ImageBox(
                                                leftNorm = bounds.leftNorm,
                                                topNorm = bounds.topNorm,
                                                widthNorm = bounds.widthNorm,
                                                heightNorm = bounds.heightNorm,
                                                imageBytes = img,
                                                borderColorArgb = shapeBorderArgb,
                                                borderWidthPt = shapeBorderWidthPt
                                            )
                                        )
                                    }
                                } else {
                                    val hasVisibleText = shapeParagraphs.any { p ->
                                        p.runs.any { it.text.isNotBlank() }
                                    }
                                    val hasDecoration = shapeFillArgb != null || shapeBorderArgb != null
                                    if (hasVisibleText || hasDecoration) {
                                        elements.add(
                                            OriginalVisualDocument.PptxElement.TextShape(
                                                leftNorm = bounds.leftNorm,
                                                topNorm = bounds.topNorm,
                                                widthNorm = bounds.widthNorm,
                                                heightNorm = bounds.heightNorm,
                                                fillColorArgb = shapeFillArgb,
                                                borderColorArgb = shapeBorderArgb,
                                                borderWidthPt = shapeBorderWidthPt,
                                                isRoundRect = shapeIsRoundRect,
                                                verticalAnchor = shapeVerticalAnchor,
                                                marginLeftPt = marginLeftPt,
                                                marginTopPt = marginTopPt,
                                                marginRightPt = marginRightPt,
                                                marginBottomPt = marginBottomPt,
                                                paragraphs = if (hasVisibleText) shapeParagraphs.toList() else emptyList()
                                            )
                                        )
                                    }
                                }
                                currentElementTag = null
                            }
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        return OriginalVisualDocument.PptxSlide(
            slideNumber = slideNumber,
            backgroundColorArgb = slideBgColor ?: Color.WHITE,
            backgroundImageBytes = slideBgImage,
            elements = elements
        )
    }

    // -------------------------------------------------------------------------
    // Shared XML / Color Helpers
    // -------------------------------------------------------------------------

    private data class OpenXmlRelEntry(
        val id: String,
        val type: String,
        val targetPath: String
    )

    private fun parseOpenXmlRels(xmlStream: InputStream, baseDir: String): List<OpenXmlRelEntry> {
        val parser = newXmlPullParser(xmlStream)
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

    private fun resolveThemeColor(name: String?, themeColors: Map<String, Int>): Int? {
        val key = name?.trim()?.lowercase(Locale.ROOT) ?: return null
        return themeColors[key] ?: when (key) {
            "tx1" -> themeColors["dk1"]
            "bg1" -> themeColors["lt1"]
            "tx2" -> themeColors["dk2"]
            "bg2" -> themeColors["lt2"]
            else -> null
        }
    }

    private fun parseHexRgb(raw: String?): Int? {
        val clean = raw?.trim()?.removePrefix("#") ?: return null
        if (clean.length != 6 || clean.equals("auto", ignoreCase = true)) return null
        val rgb = clean.toIntOrNull(16) ?: return null
        return (0xFF shl 24) or rgb
    }

    private fun parseWordHighlightColor(raw: String?): Int? {
        return when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "yellow" -> 0xFFFFFF66.toInt()
            "green" -> 0xFFA5F3A5.toInt()
            "cyan" -> 0xFF9DF7F7.toInt()
            "magenta" -> 0xFFF7A6F7.toInt()
            "blue" -> 0xFFA6C8FF.toInt()
            "red" -> 0xFFFFADAD.toInt()
            "lightgray", "lightGray" -> 0xFFE2E6EA.toInt()
            else -> null
        }
    }

    private fun parseWordAlign(raw: String?): OriginalTextAlign {
        return when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "center" -> OriginalTextAlign.CENTER
            "right", "end" -> OriginalTextAlign.END
            "both", "distribute" -> OriginalTextAlign.JUSTIFY
            else -> OriginalTextAlign.START
        }
    }

    private fun parseDrawingAlign(raw: String?): OriginalTextAlign {
        return when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "ctr" -> OriginalTextAlign.CENTER
            "r" -> OriginalTextAlign.END
            "just", "dist" -> OriginalTextAlign.JUSTIFY
            else -> OriginalTextAlign.START
        }
    }

    private fun classifyFontFamily(fontName: String?): OriginalFontStyle {
        val lower = fontName?.lowercase(Locale.ROOT).orEmpty()
        return when {
            lower.contains("mono") || lower.contains("courier") || lower.contains("consolas") -> OriginalFontStyle.MONO
            lower.contains("serif") || lower.contains("georgia") || lower.contains("times") ||
                lower.contains("garamond") || lower.contains("cambria") -> OriginalFontStyle.SERIF
            else -> OriginalFontStyle.SANS
        }
    }

    private fun newXmlPullParser(stream: InputStream): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        return factory.newPullParser().apply { setInput(stream, "UTF-8") }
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
}
