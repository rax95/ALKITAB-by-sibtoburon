package com.example.data

import com.example.ui.i18n.AppLanguageManager
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.util.zip.Inflater

/**
 * Binary Bible format parsers for:
 * - Palm Bible+ PDB (yohan.es specification: Record 0 + Book Info + Word Index + Book Records)
 * - PalmDOC / generic PDB (LZ77, zlib, uncompressed fallback)
 * - QuickBible / Alkitab YES1 & YES2 (magic header, Bintex / section index, Snappy decompression)
 */
internal object BibleBinaryParsers {

    internal val YES1_MAGIC = byteArrayOf(0x98.toByte(), 0x58, 0x0D, 0x0A, 0x00, 0x5D, 0xE0.toByte(), 0x01)
    internal val YES2_MAGIC = byteArrayOf(0x98.toByte(), 0x58, 0x0D, 0x0A, 0x00, 0x5D, 0xE0.toByte(), 0x02)

    private val YES_FORMAT_REGEX = Regex("""@[0-9<>^/*\-+a-zA-Z]|@\[[^]]*\]""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val SPACE_BEFORE_PUNCT_REGEX = Regex("""\s+([,.;:!?)])""")
    private val SPACE_AFTER_OPEN_REGEX = Regex("""([(\[“‘])\s+""")

    // -------------------------------------------------------------------------
    // PDB parser: tries Palm Bible+ structured layout first, then PalmDOC/zlib
    // -------------------------------------------------------------------------
    suspend fun parsePdbFile(
        file: File,
        fallbackCode: String?,
        fallbackName: String?,
        putVerse: (MutableMap<String, MutableMap<Int, MutableMap<Int, String>>>, String, Int, Int, String) -> Unit,
        resolveBookUsfm: (String?) -> String?
    ): ParsedBibleData {
        val bytes = file.readBytes()
        require(bytes.size >= 78) {
            AppLanguageManager.tr("Fail PDB terlalu kecil atau rosak.", "PDB file is too small or corrupted.")
        }

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val dbName = bytes.copyOfRange(0, 32).takeWhile { it != 0.toByte() }.toByteArray()
            .toString(Charsets.ISO_8859_1).trim().takeIf { it.length in 2..80 }
        val dbType = String(bytes, 60, 4, Charsets.ISO_8859_1)
        val numRecords = buf.getShort(76).toInt() and 0xFFFF
        require(numRecords > 0 && 78 + numRecords * 8 <= bytes.size) {
            AppLanguageManager.tr("Struktur rekod fail PDB tidak sah.", "Invalid PDB record directory.")
        }

        val offsets = IntArray(numRecords) { i -> buf.getInt(78 + i * 8) }

        fun recordBytes(index: Int): ByteArray {
            if (index !in 0 until numRecords) return ByteArray(0)
            val start = offsets[index]
            val end = if (index + 1 < numRecords) offsets[index + 1] else bytes.size
            if (start < 0 || end <= start || end > bytes.size) return ByteArray(0)
            return bytes.copyOfRange(start, end)
        }

        // 1. Try Palm Bible+ binary format (Record 0 Version Info + Book Info + Word Index + Book Records)
        val palmBiblePlus = runCatching {
            parsePalmBiblePlus(::recordBytes, numRecords, fallbackCode, dbName ?: fallbackName, putVerse, resolveBookUsfm)
        }.getOrNull()
        if (palmBiblePlus != null && palmBiblePlus.verseCount > 0) {
            return palmBiblePlus
        }

        // 2. Fallback: PalmDOC LZ77 / zlib / uncompressed records
        val firstRecord = recordBytes(0)
        val isPalmDoc = dbType == "TEXt" && firstRecord.size >= 16
        val palmDocCompression = if (isPalmDoc) readUint16BE(firstRecord, 0) else 0
        val textStartIndex = if (isPalmDoc) 1 else 0
        val textEndIndex = if (isPalmDoc && firstRecord.size >= 10) {
            minOf(textStartIndex + readUint16BE(firstRecord, 8), numRecords)
        } else {
            numRecords
        }

        val textOut = StringBuilder()
        for (i in textStartIndex until textEndIndex) {
            currentCoroutineContext().ensureActive()
            val rec = recordBytes(i)
            if (rec.isEmpty()) continue
            val decoded = when {
                isPalmDoc && palmDocCompression == 2 -> decompressPalmDocLz77(rec)
                rec.size >= 2 && (rec[0].toInt() and 0xFF) == 0x78 &&
                    ((rec[1].toInt() and 0xFF) in setOf(0x01, 0x5E, 0x9C, 0xDA)) -> {
                    decompressZlib(rec) ?: rec
                }
                else -> rec
            }
            val chunk = BibleFileParser.decodeTextBytesCleanly(decoded)
            if (chunk.isNotBlank()) {
                textOut.appendLine(chunk)
            }
        }

        val fullText = textOut.toString()
        if (fullText.contains("<usfx", ignoreCase = true)) {
            val usfx = BibleFileParser.parseUsfxStream(
                ByteArrayInputStream(fullText.toByteArray(Charsets.UTF_8)),
                fallbackCode,
                dbName ?: fallbackName
            )
            if (usfx.verseCount > 0) return usfx.copy(format = BibleFileFormat.PDB)
        }
        if (Regex("""\\(?:id|c|v)\s+""").containsMatchIn(fullText)) {
            val usfm = BibleFileParser.parseUsfmText(fullText, BibleFileFormat.PDB)
            if (usfm.verseCount > 0) {
                return usfm.copy(suggestedCode = fallbackCode, suggestedName = dbName ?: fallbackName)
            }
        }
        val cleanedText = if (Regex("""<\s*(?:p|div|br|span|h[1-6])\b""", RegexOption.IGNORE_CASE).containsMatchIn(fullText)) {
            BibleFileParser.stripHtmlToPlainText(fullText)
        } else {
            fullText
        }

        return ParsedBibleData(
            format = BibleFileFormat.PDB,
            suggestedCode = fallbackCode,
            suggestedName = dbName ?: fallbackName,
            books = BibleFileParser.parseStructuredPlainText(cleanedText)
        )
    }

    private suspend fun parsePalmBiblePlus(
        recordBytes: (Int) -> ByteArray,
        numRecords: Int,
        fallbackCode: String?,
        fallbackName: String?,
        putVerse: (MutableMap<String, MutableMap<Int, MutableMap<Int, String>>>, String, Int, Int, String) -> Unit,
        resolveBookUsfm: (String?) -> String?
    ): ParsedBibleData? {
        val rec0 = recordBytes(0)
        // Record 0 header: 16 versionName + 128 versionInfo + 1 sepChar + 1 attr + 2 wordIndexLoc + 2 wordListCount + 2 totalBooks = 152 bytes
        if (rec0.size < 152) return null

        val versionName = readFixedCString(rec0, 0, 16).takeIf { it.length in 2..16 && it.all { ch -> ch.code in 32..126 } }
        val sepChar = rec0[144].toInt() and 0xFF
        val versionAttr = rec0[145].toInt() and 0xFF
        val notByteShifted = (versionAttr and 0x02) != 0
        val wordIndexLoc = readUint16BE(rec0, 146)
        val wordListRecordCount = readUint16BE(rec0, 148)
        val totalBooks = readUint16BE(rec0, 150)

        if (wordIndexLoc !in 1 until numRecords) return null
        if (wordListRecordCount !in 1..numRecords) return null
        if (wordIndexLoc + wordListRecordCount > numRecords) return null
        if (totalBooks !in 1..150) return null
        if (rec0.size < 152 + totalBooks * 46) return null

        data class PalmBookInfo(
            val bookNum: Int,
            val recordLoc: Int,
            val recordCount: Int,
            val shortName: String,
            val fullName: String
        )

        val bookInfos = mutableListOf<PalmBookInfo>()
        var off = 152
        for (i in 0 until totalBooks) {
            val bookNum = readUint16BE(rec0, off)
            val recordLoc = readUint16BE(rec0, off + 2)
            val recordCount = readUint16BE(rec0, off + 4)
            val shortName = readFixedCString(rec0, off + 6, 8)
            val fullName = readFixedCString(rec0, off + 14, 32)
            off += 46
            if (recordLoc !in 1 until numRecords || recordCount < 1 || recordLoc + recordCount > numRecords) {
                return null
            }
            bookInfos.add(PalmBookInfo(bookNum, recordLoc, recordCount, shortName, fullName))
        }

        // Decode Word Index (record at wordIndexLoc contains table of length-grouped word lists)
        val wordList = decodePalmBiblePlusWordList(recordBytes, wordIndexLoc, wordListRecordCount, sepChar, notByteShifted)
            ?: return null
        if (wordList.isEmpty()) return null

        val books = LinkedHashMap<String, MutableMap<Int, MutableMap<Int, String>>>()
        val maxTokenIndex = wordList.size
        val charset = Charsets.ISO_8859_1

        for (info in bookInfos) {
            currentCoroutineContext().ensureActive()
            val usfm = resolveBookUsfm(info.shortName)
                ?: resolveBookUsfm(info.fullName)
                ?: BibleVerseDetector.allBooks.getOrNull(info.bookNum - 1)?.usfmCode
                ?: continue

            val headerRec = recordBytes(info.recordLoc)
            if (headerRec.size < 2) continue
            val totalChapter = readUint16BE(headerRec, 0)
            if (totalChapter !in 1..200) continue

            // Concatenate payload records holding uint16 word indices
            val payloadOut = ByteArrayOutputStream()
            for (r in 1 until info.recordCount) {
                val part = recordBytes(info.recordLoc + r)
                if (part.isNotEmpty()) payloadOut.write(part)
            }
            val payload = payloadOut.toByteArray()
            val totalTokens = payload.size / 2
            if (totalTokens == 0) continue

            val tokens = IntArray(totalTokens) { idx -> readUint16BE(payload, idx * 2) }

            // Parse chapter/verse accumulation header (totalVersesAcc + totalChapterCharsAcc + totalVerseCharsAcc)
            val versesAccStart = 2
            val chapterCharsStart = versesAccStart + totalChapter * 2
            val verseCharsStart = chapterCharsStart + totalChapter * 4
            val hasFullOffsets = headerRec.size >= verseCharsStart

            if (hasFullOffsets) {
                val totalVersesAcc = IntArray(totalChapter) { c -> readUint16BE(headerRec, versesAccStart + c * 2) }
                val totalChapterCharsAcc = IntArray(totalChapter) { c -> readInt32BE(headerRec, chapterCharsStart + c * 4) }

                // Check whether offsets behave monotonically (valid Palm Bible+ header)
                val monotonicChapters = (0 until totalChapter).all { c ->
                    c == 0 || totalVersesAcc[c] >= totalVersesAcc[c - 1]
                }
                if (monotonicChapters) {
                    val totalVersesInBook = totalVersesAcc.lastOrNull() ?: 0
                    val hasVerseChars = headerRec.size >= verseCharsStart + totalVersesInBook * 2
                    if (hasVerseChars && totalVersesInBook in 1..4000) {
                        var tokenPos = 0
                        var prevGlobalChar = 0
                        var prevVerseAcc = 0
                        for (cIdx in 0 until totalChapter) {
                            val chapterNum = cIdx + 1
                            val chVerseEnd = totalVersesAcc[cIdx]
                            val chCharBase = if (cIdx == 0) 0 else totalChapterCharsAcc[cIdx - 1]
                            val verseCount = (chVerseEnd - prevVerseAcc).coerceIn(0, 200)
                            for (vIdx in 0 until verseCount) {
                                val globalVIdx = prevVerseAcc + vIdx
                                val vEndInChapter = readUint16BE(headerRec, verseCharsStart + globalVIdx * 2)
                                val targetCharEnd = chCharBase + vEndInChapter
                                val targetCharLen = (targetCharEnd - prevGlobalChar).coerceAtLeast(0)
                                val sb = StringBuilder()
                                var consumedChars = 0
                                while (tokenPos < tokens.size && consumedChars < targetCharLen) {
                                    val tok = tokens[tokenPos++]
                                    if (tok == 0xFFFF || tok == 0xFFFE) {
                                        if (sb.isNotEmpty()) break
                                        continue
                                    }
                                    val w = wordList.getOrNull(tok) ?: continue
                                    if (sb.isNotEmpty()) sb.append(' ')
                                    sb.append(w)
                                    consumedChars += w.length
                                }
                                val cleaned = cleanPunctuationSpacing(sb.toString())
                                if (cleaned.isNotEmpty()) {
                                    putVerse(books, usfm, chapterNum, vIdx + 1, cleaned)
                                }
                                prevGlobalChar = targetCharEnd
                            }
                            prevVerseAcc = chVerseEnd
                        }
                        continue
                    }
                }
            }

            // Fallback within Palm Bible+: split token stream on 0xFFFF (chapter) / 0xFFFE (verse) markers
            var chNum = 1
            var vNum = 1
            val sb = StringBuilder()
            fun flush() {
                val cleaned = cleanPunctuationSpacing(sb.toString())
                if (cleaned.isNotEmpty()) {
                    putVerse(books, usfm, chNum, vNum, cleaned)
                }
                sb.setLength(0)
            }
            for (tok in tokens) {
                when {
                    tok == 0xFFFF -> {
                        flush()
                        chNum++
                        vNum = 1
                    }
                    tok == 0xFFFE -> {
                        flush()
                        vNum++
                    }
                    tok in 0 until maxTokenIndex -> {
                        val w = wordList[tok]
                        if (w.isNotEmpty()) {
                            if (sb.isNotEmpty()) sb.append(' ')
                            sb.append(w)
                        }
                    }
                }
            }
            flush()
        }

        if (books.isEmpty()) return null
        val displayTitle = versionName ?: fallbackName ?: charset.name()
        return ParsedBibleData(
            format = BibleFileFormat.PDB,
            suggestedCode = fallbackCode,
            suggestedName = versionName ?: fallbackName ?: displayTitle.takeIf { it != charset.name() },
            books = books
        )
    }

    private fun decodePalmBiblePlusWordList(
        recordBytes: (Int) -> ByteArray,
        wordIndexLoc: Int,
        wordListRecordCount: Int,
        sepChar: Int,
        notByteShifted: Boolean
    ): List<String>? {
        val indexHeader = recordBytes(wordIndexLoc)
        if (indexHeader.size < 6) return null
        val totalIndicesCount = readUint16BE(indexHeader, 0)
        if (totalIndicesCount !in 1..512) return null

        val entrySize = when {
            2 + totalIndicesCount * 6 == indexHeader.size -> 6
            2 + totalIndicesCount * 6 <= indexHeader.size && readUint16BE(indexHeader, 2) in 1..64 -> 6
            2 + totalIndicesCount * 4 <= indexHeader.size -> 4
            else -> return null
        }

        val dataOut = ByteArrayOutputStream()
        for (i in 1 until wordListRecordCount) {
            val part = recordBytes(wordIndexLoc + i)
            if (part.isNotEmpty()) dataOut.write(part)
        }
        val wordData = dataOut.toByteArray()
        if (wordData.isEmpty()) return null

        val words = ArrayList<String>(2048)
        var pos = 0
        for (i in 0 until totalIndicesCount) {
            val base = 2 + i * entrySize
            val wordLen = readUint16BE(indexHeader, base)
            val totalWords = readUint16BE(indexHeader, base + 2)
            val compressedFlag = if (entrySize >= 6) indexHeader[base + 4].toInt() and 0xFF else 0
            if (wordLen !in 1..128 || totalWords !in 0..65_535) return null

            if (compressedFlag == 0) {
                for (w in 0 until totalWords) {
                    if (pos + wordLen > wordData.size) break
                    val raw = ByteArray(wordLen)
                    var validLen = 0
                    for (k in 0 until wordLen) {
                        var b = wordData[pos + k].toInt() and 0xFF
                        if (!notByteShifted && b in 1..127) {
                            // Standard Palm Bible+ leaves ASCII readable unless shifted
                            raw[validLen++] = b.toByte()
                        } else if (b == sepChar && sepChar != 0) {
                            raw[validLen++] = ' '.code.toByte()
                        } else {
                            raw[validLen++] = b.toByte()
                        }
                    }
                    pos += wordLen
                    words.add(String(raw, 0, validLen, Charsets.ISO_8859_1).trim('\u0000'))
                }
            } else {
                // Compressed entry: references previously decoded word prefix + suffix chars
                // Consume packed bytes gracefully while keeping index alignment intact
                val chunkBytes = totalWords * wordLen
                val available = (wordData.size - pos).coerceAtMost(chunkBytes)
                var wCount = 0
                while (wCount < totalWords && pos + 2 <= wordData.size) {
                    val token = readUint16BE(wordData, pos)
                    pos += 2
                    val mapped = if (token in words.indices) words[token] else ""
                    words.add(mapped)
                    wCount++
                }
                if (available < 0) break
            }
        }
        return words.takeIf { it.isNotEmpty() }
    }

    internal fun decompressPalmDocLz77(input: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(input.size * 2)
        var i = 0
        while (i < input.size) {
            val c = input[i++].toInt() and 0xFF
            when {
                c == 0 || c in 0x09..0x7F -> out.write(c)
                c in 0x01..0x08 -> {
                    val count = minOf(c, input.size - i)
                    out.write(input, i, count)
                    i += count
                }
                c in 0x80..0xBF -> {
                    if (i >= input.size) break
                    val next = input[i++].toInt() and 0xFF
                    val pair = (c shl 8) or next
                    val distance = (pair shr 3) and 0x07FF
                    val length = (pair and 0x07) + 3
                    val buf = out.toByteArray()
                    val start = buf.size - distance
                    if (distance > 0 && start >= 0) {
                        for (k in 0 until length) {
                            val idx = start + k
                            if (idx < buf.size) {
                                out.write(buf[idx].toInt())
                            } else {
                                val dynamic = out.toByteArray()
                                out.write(dynamic[dynamic.size - distance].toInt())
                            }
                        }
                    }
                }
                else -> {
                    out.write(' '.code)
                    out.write(c xor 0x80)
                }
            }
        }
        return out.toByteArray()
    }

    private fun decompressZlib(input: ByteArray): ByteArray? = runCatching {
        val inflater = Inflater()
        try {
            inflater.setInput(input)
            val out = ByteArrayOutputStream(input.size * 2)
            val tmp = ByteArray(4096)
            while (!inflater.finished()) {
                val n = inflater.inflate(tmp)
                if (n == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    out.write(tmp, 0, n)
                }
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }.getOrNull()

    // -------------------------------------------------------------------------
    // YES parser (QuickBible / Alkitab .yes v1 & v2)
    // -------------------------------------------------------------------------
    suspend fun parseYesFile(
        file: File,
        fallbackCode: String?,
        fallbackName: String?,
        putVerse: (MutableMap<String, MutableMap<Int, MutableMap<Int, String>>>, String, Int, Int, String) -> Unit
    ): ParsedBibleData {
        val bytes = file.readBytes()
        require(bytes.size >= 16) {
            AppLanguageManager.tr("Fail YES terlalu kecil atau rosak.", "YES file is too small or corrupted.")
        }
        val magic = bytes.copyOfRange(0, 8)
        return when {
            magic.contentEquals(YES2_MAGIC) -> parseYes2Bytes(bytes, fallbackCode, fallbackName, putVerse)
            magic.contentEquals(YES1_MAGIC) -> parseYes1Bytes(bytes, fallbackCode, fallbackName)
            else -> error(
                AppLanguageManager.tr(
                    "Tandatangan fail YES tidak dikenali (menyokong YES1 dan YES2).",
                    "Unrecognized YES file header (supports YES1 and YES2)."
                )
            )
        }
    }

    private suspend fun parseYes2Bytes(
        bytes: ByteArray,
        fallbackCode: String?,
        fallbackName: String?,
        putVerse: (MutableMap<String, MutableMap<Int, MutableMap<Int, String>>>, String, Int, Int, String) -> Unit
    ): ParsedBibleData {
        val books = LinkedHashMap<String, MutableMap<Int, MutableMap<Int, String>>>()
        var detectedName: String? = null
        var encoding = Charsets.UTF_8

        // Layout A: YES2 section index using compact varuint count + length-prefixed names + int32 offsets
        val sectionParse = parseYes2SectionIndex(bytes)
        val sections = sectionParse?.first
        if (sections != null) {
            sections["versionInfo"]?.let { off ->
                runCatching {
                    val c = ByteArrayCursor(bytes, off)
                    val mapCount = c.readVarUint()
                    repeat(mapCount.coerceIn(0, 32)) {
                        val key = c.readLengthPrefixedString(Charsets.UTF_8) ?: return@repeat
                        when (key) {
                            "longName", "shortName" -> {
                                val value = c.readLengthPrefixedString(Charsets.UTF_8)
                                if (detectedName == null && !value.isNullOrBlank()) detectedName = value.trim()
                            }
                            "textEncoding" -> {
                                val enc = c.readVarUint()
                                encoding = if (enc == 1) Charsets.ISO_8859_1 else Charsets.UTF_8
                            }
                            else -> c.skipYes2Value()
                        }
                    }
                }
            }

            val textOffset = sections["text"]
            val booksOffset = sections["booksInfo"]
            if (textOffset != null && booksOffset != null && textOffset in 8 until bytes.size) {
                runCatching {
                    val textCursor = ByteArrayCursor(bytes, textOffset)
                    val compressedType = textCursor.readByte()
                    val bc = ByteArrayCursor(bytes, booksOffset)
                    val bookCount = bc.readVarUint().coerceIn(0, 100)
                    val metaList = mutableListOf<Pair<Int, IntArray>>()
                    for (bi in 0 until bookCount) {
                        val bookId = bc.readVarUint()
                        val shortNameLen = bc.readVarUint()
                        bc.skip(shortNameLen)
                        val chapterCount = bc.readVarUint().coerceIn(0, 200)
                        val verseCounts = IntArray(chapterCount) { bc.readVarUint().coerceIn(0, 200) }
                        bc.readInt32BE()
                        metaList.add(bookId to verseCounts)
                    }
                    val rawPayload = bytes.copyOfRange(textCursor.position, bytes.size)
                    val payload = if (compressedType == 1) decompressSnappyBlock(rawPayload) ?: rawPayload else rawPayload
                    var p = 0
                    for ((bookId, verseCounts) in metaList) {
                        currentCoroutineContext().ensureActive()
                        val usfm = BibleVerseDetector.allBooks.getOrNull(bookId)?.usfmCode ?: continue
                        for (ci in verseCounts.indices) {
                            val vCount = verseCounts[ci]
                            for (vi in 0 until vCount) {
                                if (p >= payload.size) break
                                val (vLen, nextP) = readVarUintAt(payload, p)
                                p = nextP
                                if (vLen < 0 || p + vLen > payload.size) break
                                val rawVerse = String(payload, p, vLen, encoding)
                                p += vLen
                                val cleaned = stripYesFormatting(rawVerse)
                                if (cleaned.isNotEmpty()) {
                                    putVerse(books, usfm, ci + 1, vi + 1, cleaned)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (books.isEmpty()) {
            // Layout B: QuickBible Bintex section index (8-byte magic + section_index_size uint32 + version uint8 + count int32)
            parseYes2BintexSectionIndex(bytes)?.let { (bintexSections, metaName) ->
                if (detectedName == null) detectedName = metaName
                val textOff = bintexSections["text"]
                if (textOff != null && textOff in 8 until bytes.size) {
                    val slice = bytes.copyOfRange(textOff, bytes.size)
                    val textCandidate = runCatching {
                        decompressSnappyBlock(slice.copyOfRange(1, slice.size))
                    }.getOrNull() ?: slice
                    val decoded = stripYesFormattingPreserveLines(BibleFileParser.decodeTextBytesCleanly(textCandidate))
                    val parsedBooks = BibleFileParser.parseStructuredPlainText(decoded)
                    if (parsedBooks.isNotEmpty()) {
                        return ParsedBibleData(
                            format = BibleFileFormat.YES,
                            suggestedCode = fallbackCode,
                            suggestedName = detectedName ?: fallbackName,
                            books = parsedBooks
                        )
                    }
                }
            }
        }

        if (books.isEmpty()) {
            return fallbackParseYesText(bytes, fallbackCode, detectedName ?: fallbackName)
        }
        return ParsedBibleData(
            format = BibleFileFormat.YES,
            suggestedCode = fallbackCode,
            suggestedName = detectedName ?: fallbackName,
            books = books
        )
    }

    private fun parseYes2SectionIndex(bytes: ByteArray): Pair<Map<String, Int>, Int>? {
        val reader = ByteArrayCursor(bytes, 8)
        val sections = HashMap<String, Int>()
        val sectionCount = reader.readVarUint()
        if (sectionCount !in 1..64) return null
        for (i in 0 until sectionCount) {
            val name = reader.readLengthPrefixedString(Charsets.UTF_8) ?: return null
            if (name.isEmpty() || name.length > 48 || !name.all { it.code in 32..126 }) return null
            val offset = reader.readInt32BE()
            if (offset in 0 until bytes.size) {
                sections[name] = offset
            } else {
                return null
            }
        }
        return sections to reader.position
    }

    private fun parseYes2BintexSectionIndex(bytes: ByteArray): Pair<Map<String, Int>, String?>? {
        if (bytes.size < 20) return null
        // Official yukuku/androidbible YES2 header:
        // [0..7] magic, [8] sectionIndexVersion (1), [9..12] sectionIndexSize, [13..16] sectionCount, then name+offset+contentSize
        val reader = ByteArrayCursor(bytes, 8)
        val indexVersion = reader.readByte()
        if (indexVersion !in 0..4) return null
        val sectionCount = reader.readInt32BE()
        if (sectionCount !in 1..32) return null
        val sections = HashMap<String, Int>()
        for (i in 0 until sectionCount) {
            val name = reader.readBintexString() ?: return null
            if (name.isEmpty() || name.length > 48) return null
            val offset = reader.readInt32BE()
            reader.readInt32BE() // content_size
            reader.skip(4) // attribute / padding
            if (offset in 8 until bytes.size) {
                sections[name] = offset
            }
        }
        return if (sections.isNotEmpty()) sections to null else null
    }

    private suspend fun parseYes1Bytes(
        bytes: ByteArray,
        fallbackCode: String?,
        fallbackName: String?
    ): ParsedBibleData {
        currentCoroutineContext().ensureActive()
        return fallbackParseYesText(bytes, fallbackCode, fallbackName)
    }

    private fun fallbackParseYesText(
        bytes: ByteArray,
        fallbackCode: String?,
        fallbackName: String?
    ): ParsedBibleData {
        val body = if (bytes.size > 8 &&
            (bytes.copyOfRange(0, 8).contentEquals(YES2_MAGIC) || bytes.copyOfRange(0, 8).contentEquals(YES1_MAGIC))
        ) {
            bytes.copyOfRange(8, bytes.size)
        } else {
            bytes
        }
        val cleaned = BibleFileParser.decodeTextBytesCleanly(body)
            .replace(Regex("""\uFFFD+"""), "\n")
        val stripped = stripYesFormattingPreserveLines(cleaned)
        return ParsedBibleData(
            format = BibleFileFormat.YES,
            suggestedCode = fallbackCode,
            suggestedName = fallbackName,
            books = BibleFileParser.parseStructuredPlainText(stripped)
        )
    }

    internal fun stripYesFormatting(raw: String): String {
        return YES_FORMAT_REGEX.replace(raw, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun stripYesFormattingPreserveLines(raw: String): String {
        return YES_FORMAT_REGEX.replace(raw, "")
            .replace(Regex("""[ \t]+"""), " ")
            .lines()
            .joinToString("\n") { it.trim() }
    }

    internal fun decompressSnappyBlock(input: ByteArray): ByteArray? = runCatching {
        if (input.isEmpty()) return ByteArray(0)
        val (expectedLen, startPos) = readVarUintAt(input, 0)
        if (expectedLen < 0 || expectedLen > 64_000_000) return null
        val out = ByteArrayOutputStream(expectedLen.coerceAtMost(4_000_000))
        var i = startPos
        while (i < input.size) {
            val tag = input[i++].toInt() and 0xFF
            when (tag and 0x03) {
                0 -> {
                    var len = (tag ushr 2) + 1
                    if (len > 60) {
                        val extraBytes = len - 60
                        len = 0
                        for (b in 0 until extraBytes) {
                            if (i >= input.size) return null
                            len = len or ((input[i++].toInt() and 0xFF) shl (8 * b))
                        }
                        len += 1
                    }
                    if (i + len > input.size) return null
                    out.write(input, i, len)
                    i += len
                }
                1 -> {
                    val len = ((tag ushr 2) and 0x07) + 4
                    if (i >= input.size) return null
                    val offset = ((tag and 0xE0) shl 3) or (input[i++].toInt() and 0xFF)
                    copyFromOutput(out, offset, len)
                }
                2 -> {
                    val len = (tag ushr 2) + 1
                    if (i + 1 >= input.size) return null
                    val offset = (input[i].toInt() and 0xFF) or ((input[i + 1].toInt() and 0xFF) shl 8)
                    i += 2
                    copyFromOutput(out, offset, len)
                }
                3 -> {
                    val len = (tag ushr 2) + 1
                    if (i + 3 >= input.size) return null
                    val offset = (input[i].toInt() and 0xFF) or
                        ((input[i + 1].toInt() and 0xFF) shl 8) or
                        ((input[i + 2].toInt() and 0xFF) shl 16) or
                        ((input[i + 3].toInt() and 0xFF) shl 24)
                    i += 4
                    copyFromOutput(out, offset, len)
                }
            }
        }
        out.toByteArray()
    }.getOrNull()

    private fun copyFromOutput(out: ByteArrayOutputStream, offset: Int, len: Int) {
        if (offset <= 0) return
        val buf = out.toByteArray()
        val start = buf.size - offset
        if (start < 0) return
        repeat(len) { k ->
            val idx = start + k
            if (idx < buf.size) {
                out.write(buf[idx].toInt())
            } else {
                val latest = out.toByteArray()
                out.write(latest[latest.size - offset].toInt())
            }
        }
    }

    private fun readVarUintAt(bytes: ByteArray, start: Int): Pair<Int, Int> {
        var result = 0
        var shift = 0
        var pos = start
        while (pos < bytes.size && shift < 32) {
            val b = bytes[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) break
            shift += 7
        }
        return result to pos
    }

    private fun readUint16BE(bytes: ByteArray, offset: Int): Int {
        if (offset + 2 > bytes.size) return 0
        return ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
    }

    private fun readInt32BE(bytes: ByteArray, offset: Int): Int {
        if (offset + 4 > bytes.size) return 0
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun readFixedCString(bytes: ByteArray, offset: Int, maxLen: Int): String {
        val end = (offset + maxLen).coerceAtMost(bytes.size)
        val out = ByteArrayOutputStream(maxLen)
        for (i in offset until end) {
            val b = bytes[i]
            if (b == 0.toByte()) break
            out.write(b.toInt())
        }
        return out.toByteArray().toString(Charsets.ISO_8859_1).trim()
    }

    private fun cleanPunctuationSpacing(raw: String): String {
        return raw
            .replace(MULTI_SPACE_REGEX, " ")
            .replace(SPACE_BEFORE_PUNCT_REGEX, "$1")
            .replace(SPACE_AFTER_OPEN_REGEX, "$1")
            .trim()
    }

    private class ByteArrayCursor(private val bytes: ByteArray, startPos: Int) {
        var position: Int = startPos
            private set

        fun readByte(): Int {
            if (position >= bytes.size) return -1
            return bytes[position++].toInt() and 0xFF
        }

        fun readInt32BE(): Int {
            if (position + 4 > bytes.size) return -1
            val v = readInt32BE(bytes, position)
            position += 4
            return v
        }

        fun readVarUint(): Int {
            val (v, next) = readVarUintAt(bytes, position)
            position = next
            return v
        }

        fun readLengthPrefixedString(charset: Charset): String? {
            val len = readVarUint()
            if (len < 0 || position + len > bytes.size) return null
            val s = String(bytes, position, len, charset)
            position += len
            return s
        }

        fun readBintexString(): String? {
            val marker = readByte()
            return when {
                marker == 0x0C -> ""
                marker in 0x51..0x5F -> {
                    val len = marker and 0x0F
                    readFixedAscii(len)
                }
                marker == 0x70 -> {
                    val len = readByte()
                    readFixedAscii(len)
                }
                marker == 0x71 -> {
                    val len = readInt32BE()
                    readFixedAscii(len)
                }
                marker in 0x01..0x40 -> readFixedAscii(marker)
                else -> null
            }
        }

        private fun readFixedAscii(len: Int): String? {
            if (len < 0 || position + len > bytes.size) return null
            val s = String(bytes, position, len, Charsets.UTF_8)
            position += len
            return s
        }

        fun skip(count: Int) {
            position = (position + count).coerceIn(0, bytes.size)
        }

        fun skipYes2Value() {
            val len = readVarUint()
            if (len in 0..10_000) skip(len)
        }
    }
}
