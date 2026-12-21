package com.example

import com.example.data.BibleBinaryParsers
import com.example.data.BibleFileFormat
import com.example.data.BibleFileParser
import com.example.data.isTrustedBibleDownloadUrl
import com.example.data.isValidTranslationCode
import com.example.data.sanitizeTranslationCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BibleFileParserTest {

    @Test
    fun `format detection supports all 7 Bible extensions including double zip extensions`() {
        assertEquals(BibleFileFormat.USFM, BibleFileFormat.fromFileName("kjv.usfm.zip"))
        assertEquals(BibleFileFormat.USFM, BibleFileFormat.fromFileName("eng-kjv_usfm.zip"))
        assertEquals(BibleFileFormat.USFM, BibleFileFormat.fromFileName("kjv.usfm"))
        assertEquals(BibleFileFormat.SFM, BibleFileFormat.fromFileName("tb.sfm.zip"))
        assertEquals(BibleFileFormat.SFM, BibleFileFormat.fromFileName("tb.SFM"))
        assertEquals(BibleFileFormat.PDB, BibleFileFormat.fromFileName("alkitab.pdb"))
        assertEquals(BibleFileFormat.EPUB, BibleFileFormat.fromFileName("bible.epub"))
        assertEquals(BibleFileFormat.PDF, BibleFileFormat.fromFileName("bible.pdf"))
        assertEquals(BibleFileFormat.USFX, BibleFileFormat.fromFileName("web.usfx.zip"))
        assertEquals(BibleFileFormat.USFX, BibleFileFormat.fromFileName("web.usfx"))
        assertEquals(BibleFileFormat.USFX, BibleFileFormat.fromFileName("web.xml"))
        assertEquals(BibleFileFormat.YES, BibleFileFormat.fromFileName("tb_id.yes"))
        assertEquals(BibleFileFormat.USFM, BibleFileFormat.fromFileName("usfm_bundle.zip"))

        assertTrue(BibleFileFormat.USFM.matchesFileName("kjv.usfm.zip"))
        assertFalse(BibleFileFormat.USFM.matchesFileName("tb.sfm.zip"))
        assertFalse(BibleFileFormat.USFM.matchesFileName("web.usfx.zip"))
        assertFalse(BibleFileFormat.USFM.matchesFileName("bible.pdf"))
        assertTrue(BibleFileFormat.SFM.matchesFileName("tb.sfm.zip"))
        assertFalse(BibleFileFormat.SFM.matchesFileName("kjv.usfm.zip"))
        assertTrue(BibleFileFormat.USFX.matchesFileName("web.usfx.zip"))
        assertEquals("usfm.zip", BibleFileFormat.USFM.tempFileExtensionFor("kjv.usfm.zip"))
        assertEquals("application/zip", BibleFileFormat.USFM.mimeTypeForFileName("kjv.usfm.zip"))
        assertEquals("text/plain", BibleFileFormat.USFM.mimeTypeForFileName("kjv.usfm"))
    }

    @Test
    fun `parseUsfmText extracts verses ranges inline words and strips footnotes and cross references`() {
        val sample = """
            \id JHN - King James Version
            \h John
            \c 3
            \p \v 16 For \w God|lemma="theos" strong="G2316"\w* so loved the world,\f + \fr 3:16 \ft Or, gave\f* that he gave his only begotten Son.\x + \xo 3:16 \xt Rom. 5:8\x*
            \v 17-18 For God sent not his Son into the world to condemn the world.
            \id GEN
            \c 1
            \v 1
            In the beginning God created the heaven and the earth.
        """.trimIndent()

        val parsed = BibleFileParser.parseUsfmText(sample, BibleFileFormat.USFM)
        assertEquals(2, parsed.bookCount)
        assertEquals(2, parsed.chapterCount)
        assertEquals(3, parsed.verseCount)
        assertEquals(
            "For God so loved the world, that he gave his only begotten Son.",
            parsed.books["JHN"]?.get(3)?.get(16)
        )
        assertEquals(
            "(vv. 17–18) For God sent not his Son into the world to condemn the world.",
            parsed.books["JHN"]?.get(3)?.get(17)
        )
        assertEquals(
            "In the beginning God created the heaven and the earth.",
            parsed.books["GEN"]?.get(1)?.get(1)
        )
    }

    @Test
    fun `parseUsfmOrArchive reads multi-book usfm zip with nested directories and ignores macOS junk`() = runTest {
        val tmpZip = File.createTempFile("sample_bundle", ".usfm.zip")
        try {
            ZipOutputStream(tmpZip.outputStream()).use { zos ->
                fun add(name: String, content: String) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(content.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                add("__MACOSX/._01-GEN.usfm", "junk")
                add(
                    "eng-kjv_usfm/02-GEN.usfm",
                    """
                    \id GEN - Sample KJV
                    \c 1
                    \v 1 In the beginning God created the heaven and the earth.
                    """.trimIndent()
                )
                add(
                    "eng-kjv_usfm/43-JHN.usfm",
                    """
                    \id JHN
                    \c 3
                    \v 16 For God so loved the world.
                    """.trimIndent()
                )
            }
            val parsed = BibleFileParser.parseUsfmOrArchive(tmpZip, BibleFileFormat.USFM, "KJV", "Sample KJV")
            assertEquals(BibleFileFormat.USFM, parsed.format)
            assertEquals(2, parsed.bookCount)
            assertEquals(2, parsed.verseCount)
            assertEquals("In the beginning God created the heaven and the earth.", parsed.books["GEN"]?.get(1)?.get(1))
            assertEquals("For God so loved the world.", parsed.books["JHN"]?.get(3)?.get(16))
        } finally {
            tmpZip.delete()
        }
    }

    @Test
    fun `parseUsfxStream parses books chapters verse ranges while skipping footnotes`() = runTest {
        val usfx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <usfx>
              <book id="PSA">
                <c id="23"/>
                <p>
                  <v id="1"/>The LORD is my shepherd;<f>note</f> I shall not want.<ve/>
                  <v id="2-3"/>He maketh me to lie down in green pastures.<ve/>
                </p>
              </book>
            </usfx>
        """.trimIndent()

        val parsed = BibleFileParser.parseUsfxStream(ByteArrayInputStream(usfx.toByteArray(Charsets.UTF_8)))
        assertEquals(1, parsed.bookCount)
        assertEquals(1, parsed.chapterCount)
        assertEquals(2, parsed.verseCount)
        assertEquals(
            "The LORD is my shepherd; I shall not want.",
            parsed.books["PSA"]?.get(23)?.get(1)
        )
        assertEquals(
            "(vv. 2–3) He maketh me to lie down in green pastures.",
            parsed.books["PSA"]?.get(23)?.get(2)
        )
    }

    @Test
    fun `parseEpubFile parses eBible style XHTML chapters and strips footnotes`() = runTest {
        val tmpEpub = File.createTempFile("sample_ebible", ".epub")
        try {
            ZipOutputStream(tmpEpub.outputStream()).use { zos ->
                fun add(name: String, content: String) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(content.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                add(
                    "META-INF/container.xml",
                    """<container><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>"""
                )
                add(
                    "OEBPS/content.opf",
                    """
                    <package>
                      <metadata><dc:title>Sample EPUB Bible</dc:title></metadata>
                      <manifest>
                        <item id="jhn3" href="JHN03.xhtml"/>
                      </manifest>
                      <spine><itemref idref="jhn3"/></spine>
                    </package>
                    """.trimIndent()
                )
                add(
                    "OEBPS/JHN03.xhtml",
                    """
                    <html><body>
                      <h1>John 3</h1>
                      <p>
                        <span class="verse" id="V16">16</span> For God so loved the world,<span class="footnote">Greek: kosmos</span> that he gave his Son.
                        <span class="verse" id="V17">17</span> For God sent not his Son to condemn the world.
                      </p>
                    </body></html>
                    """.trimIndent()
                )
            }
            val parsed = BibleFileParser.parseEpubFile(tmpEpub, "SEB", "Sample EPUB Bible")
            assertEquals("Sample EPUB Bible", parsed.suggestedName)
            assertEquals(1, parsed.bookCount)
            assertEquals(2, parsed.verseCount)
            assertEquals(
                "For God so loved the world, that he gave his Son.",
                parsed.books["JHN"]?.get(3)?.get(16)
            )
            assertEquals(
                "For God sent not his Son to condemn the world.",
                parsed.books["JHN"]?.get(3)?.get(17)
            )
        } finally {
            tmpEpub.delete()
        }
    }

    @Test
    fun `parsePdbFile decodes Palm Bible Plus header word index and book records`() = runTest {
        // Minimal valid Palm Bible+ PDB with 1 book (GEN), 1 chapter, 2 verses using 3-letter words
        val tmpPdb = File.createTempFile("sample_palm", ".pdb")
        try {
            // Word list: 4 words of length 3 ("God", "was", "and", "let")
            val words = listOf("God", "was", "and", "let")
            val rec1WordIndex = ByteBuffer.allocate(2 + 6).order(ByteOrder.BIG_ENDIAN).apply {
                putShort(1) // totalIndicesCount = 1
                putShort(3) // wordLength = 3
                putShort(words.size.toShort()) // totalWords = 4
                put(0) // uncompressed
                put(0) // ignored
            }.array()
            val rec2WordData = words.joinToString("").toByteArray(Charsets.ISO_8859_1)

            // Book header: 1 chapter, 2 verses, cumulative chapter chars = 12, verse chars = [6, 12]
            val rec3BookHeader = ByteBuffer.allocate(2 + 2 + 4 + 4).order(ByteOrder.BIG_ENDIAN).apply {
                putShort(1) // totalChapter = 1
                putShort(2) // totalVersesAcc[0] = 2
                putInt(12)  // totalChapterCharsAcc[0] = 12
                putShort(6) // v1 ends at char 6 ("Godwas")
                putShort(12) // v2 ends at char 12 ("andlet")
            }.array()
            // Tokens: 0 ("God"), 1 ("was"), 2 ("and"), 3 ("let")
            val rec4BookTokens = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).apply {
                putShort(0); putShort(1); putShort(2); putShort(3)
            }.array()

            // Record 0: 16 name + 128 info + 1 sep + 1 attr + 2 wordIdxLoc + 2 wordRecCount + 2 totalBooks + 46 bookInfo
            val rec0 = ByteBuffer.allocate(152 + 46).order(ByteOrder.BIG_ENDIAN).apply {
                val name = "TestPalm".toByteArray(Charsets.ISO_8859_1)
                put(name)
                position(144)
                put(0) // sepChar
                put(0x02) // notByteShifted
                putShort(1) // wordIndexLoc = record 1
                putShort(2) // wordListRecordCount = 2 (records 1 & 2)
                putShort(1) // totalBooks = 1
                // BookInfo
                putShort(1) // bookNum = 1 (GEN)
                putShort(3) // bookRecordLoc = record 3
                putShort(2) // bookRecordCount = 2 (records 3 & 4)
                put("GEN".toByteArray(Charsets.ISO_8859_1))
                position(152 + 14)
                put("Genesis".toByteArray(Charsets.ISO_8859_1))
            }.array()

            val records = listOf(rec0, rec1WordIndex, rec2WordData, rec3BookHeader, rec4BookTokens)
            val headerSize = 78 + records.size * 8
            val out = ByteArrayOutputStream()
            val pdbHeader = ByteBuffer.allocate(headerSize).order(ByteOrder.BIG_ENDIAN)
            pdbHeader.put("TestPalm".toByteArray(Charsets.ISO_8859_1))
            pdbHeader.position(60)
            pdbHeader.put("bibl".toByteArray(Charsets.ISO_8859_1))
            pdbHeader.position(76)
            pdbHeader.putShort(records.size.toShort())
            var curOffset = headerSize
            for (r in records) {
                pdbHeader.putInt(curOffset)
                pdbHeader.putInt(0) // attributes + unique ID
                curOffset += r.size
            }
            out.write(pdbHeader.array())
            records.forEach { out.write(it) }
            tmpPdb.writeBytes(out.toByteArray())

            val parsed = BibleBinaryParsers.parsePdbFile(
                file = tmpPdb,
                fallbackCode = "TPB",
                fallbackName = "TestPalm",
                putVerse = { books, usfm, ch, v, txt ->
                    books.getOrPut(usfm) { LinkedHashMap() }.getOrPut(ch) { LinkedHashMap() }[v] = txt
                },
                resolveBookUsfm = BibleFileParser::resolveBookUsfm
            )
            assertEquals("TestPalm", parsed.suggestedName)
            assertEquals(1, parsed.bookCount)
            assertEquals(2, parsed.verseCount)
            assertEquals("God was", parsed.books["GEN"]?.get(1)?.get(1))
            assertEquals("and let", parsed.books["GEN"]?.get(1)?.get(2))
        } finally {
            tmpPdb.delete()
        }
    }

    @Test
    fun `parseYesFile recognizes YES2 magic header and extracts verses cleanly`() = runTest {
        val tmpYes = File.createTempFile("sample_yes2", ".yes")
        try {
            val content = "John 3:16 @9For God so loved the world.@0\n".toByteArray(Charsets.UTF_8)
            val payload = ByteArrayOutputStream().apply {
                write(BibleBinaryParsers.YES2_MAGIC)
                write(ByteArray(12)) // padding header bytes
                write(content)
            }.toByteArray()
            tmpYes.writeBytes(payload)

            val parsed = BibleBinaryParsers.parseYesFile(
                file = tmpYes,
                fallbackCode = "TY2",
                fallbackName = "Sample YES2",
                putVerse = { books, usfm, ch, v, txt ->
                    books.getOrPut(usfm) { LinkedHashMap() }.getOrPut(ch) { LinkedHashMap() }[v] = txt
                }
            )
            assertEquals(BibleFileFormat.YES, parsed.format)
            assertEquals(1, parsed.bookCount)
            assertEquals("For God so loved the world.", parsed.books["JHN"]?.get(3)?.get(16))
        } finally {
            tmpYes.delete()
        }
    }

    @Test
    fun `cleanPdfExtractedText removes page numbers joins hyphenated breaks and splits inline verses`() {
        val raw = """
            Genesis 1
            1 In the begin-
            ning God created the heaven. 2 And the earth was without form.
            42
        """.trimIndent()
        val cleaned = BibleFileParser.cleanPdfExtractedText(raw)
        val books = BibleFileParser.parseStructuredPlainText(cleaned)
        assertEquals("In the beginning God created the heaven.", books["GEN"]?.get(1)?.get(1))
        assertEquals("And the earth was without form.", books["GEN"]?.get(1)?.get(2))
    }

    @Test
    fun `parseStructuredPlainText recognizes English and Malay references`() {
        val text = """
            John 3:16 For God so loved the world.
            Yohanes 3:17 Kerana Allah mengutus Anak-Nya.

            Mazmur
            Fasal 23
            1 TUHAN ialah gembalaku.
            2 Dia membaringkan aku di padang rumput hijau.
        """.trimIndent()

        val books = BibleFileParser.parseStructuredPlainText(text)
        assertEquals("For God so loved the world.", books["JHN"]?.get(3)?.get(16))
        assertEquals("Kerana Allah mengutus Anak-Nya.", books["JHN"]?.get(3)?.get(17))
        assertEquals("TUHAN ialah gembalaku.", books["PSA"]?.get(23)?.get(1))
        assertEquals("Dia membaringkan aku di padang rumput hijau.", books["PSA"]?.get(23)?.get(2))
    }

    @Test
    fun `decompressPalmDocLz77 handles literals space-pairs and backreferences`() {
        val compressed = byteArrayOf(
            0x05, 'h'.code.toByte(), 'e'.code.toByte(), 'l'.code.toByte(), 'l'.code.toByte(), 'o'.code.toByte(),
            (0xC0 or 'w'.code).toByte(),
            0x01, ' '.code.toByte(),
            0x80.toByte(), 0x32.toByte()
        )
        val out = String(BibleFileParser.decompressPalmDocLz77(compressed), Charsets.US_ASCII)
        assertTrue(out.startsWith("hello w "))
        assertEquals(13, out.length)
    }

    @Test
    fun `decompressSnappyBlock decodes literals and copy-1-byte-offset`() {
        val snappy = byteArrayOf(
            0x09,
            0x10, 'a'.code.toByte(), 'b'.code.toByte(), 'c'.code.toByte(), 'd'.code.toByte(), ' '.code.toByte(),
            0x01, 0x05
        )
        val out = BibleFileParser.decompressSnappyBlock(snappy)
        assertNotNull(out)
        assertEquals("abcd abcd", String(out!!, Charsets.US_ASCII))
    }

    @Test
    fun `translation code and download url validators enforce rules invariants`() {
        assertEquals("KJV2024", sanitizeTranslationCode(" kjv-2024! "))
        assertTrue(isValidTranslationCode("KJV"))
        assertTrue(isValidTranslationCode("TB2"))
        assertFalse(isValidTranslationCode("A"))
        assertFalse(isValidTranslationCode("KJV_1"))

        assertTrue(isTrustedBibleDownloadUrl("https://drive.google.com/uc?export=download&id=abc123"))
        assertTrue(isTrustedBibleDownloadUrl("https://drive.usercontent.google.com/download?id=abc123"))
        assertTrue(isTrustedBibleDownloadUrl("https://www.googleapis.com/drive/v3/files/abc?alt=media"))
        assertFalse(isTrustedBibleDownloadUrl("http://drive.google.com/uc?id=abc"))
        assertFalse(isTrustedBibleDownloadUrl("https://evil.example.com/bible.usfm"))
    }
}
