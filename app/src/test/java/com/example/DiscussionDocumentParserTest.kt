package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.DiscussionDocumentParser
import com.example.data.DiscussionDocumentType
import com.example.data.ParsedDiscussionDocument
import com.example.ui.components.DISCUSSION_DOCUMENT_PICKER_MIMES
import com.example.ui.components.DiscussionFileUtils
import com.example.ui.components.PPTX_MIME_TYPE
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DiscussionDocumentParserTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun parseTxt_propagatesBibleContextAcrossParagraphs() = runTest {
        val sampleTxt = """
            Nota Renungan Harian
            
            Yesus berkata dalam Yohanes 14:15 agar kita mengasihi-Nya.
            
            Penolong yang dijanjikan ialah Roh Kebenaran (ayat 16-17).
            
            Lihat juga Yeremia (8:12; baca 10:17) serta perjanjian baru (baca 8:1, 6, 13).
        """.trimIndent()

        val result = DiscussionDocumentParser.parseDocument(
            context = context,
            fileName = "renungan.txt",
            mimeType = "text/plain",
            rawBytes = sampleTxt.toByteArray(StandardCharsets.UTF_8)
        )

        val doc = result.getOrThrow() as ParsedDiscussionDocument.TextDocument
        assertEquals(DiscussionDocumentType.TXT, doc.type)
        assertEquals(
            listOf(
                "John 14:15",
                "John 14:16-17",
                "Jeremiah 8:12",
                "Jeremiah 10:17",
                "Jeremiah 8:1,6,13"
            ),
            doc.verseLocations.map { it.match.canonicalEnglishRef }
        )
    }

    @Test
    fun parseDocx_extractsHeadingsBulletsAndDetectsBibleVerses() = runTest {
        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                  <w:r><w:t>Bahan Kumpulan Sel</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r><w:t>Bacaan utama: Yohanes 14:15</w:t></w:r>
                  <w:del><w:delText>Teks dipadam 1:1</w:delText></w:del>
                </w:p>
                <w:p>
                  <w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr></w:pPr>
                  <w:r><w:t>Renungkan janji Penolong (ayat 16-17).</w:t></w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(documentXml.toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
        }

        val result = DiscussionDocumentParser.parseDocument(
            context = context,
            fileName = "panduan_sel.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            rawBytes = baos.toByteArray()
        )

        val doc = result.getOrThrow() as ParsedDiscussionDocument.TextDocument
        assertEquals(DiscussionDocumentType.DOCX, doc.type)
        assertTrue(doc.paragraphs[0].isHeading)
        assertEquals("Bahan Kumpulan Sel", doc.paragraphs[0].text)
        assertTrue(doc.paragraphs[2].isBullet)
        assertEquals("• Renungkan janji Penolong (ayat 16-17).", doc.paragraphs[2].text)
        assertEquals(
            listOf("John 14:15", "John 14:16-17"),
            doc.verseLocations.map { it.match.canonicalEnglishRef }
        )
    }

    @Test
    fun parsePdf_extractsTextAcrossPagesAndDetectsVerses() = runTest {
        PDFBoxResourceLoader.init(context.applicationContext)
        val pdfBytes = ByteArrayOutputStream().use { out ->
            PDDocument().use { pdDoc ->
                val page1 = PDPage()
                pdDoc.addPage(page1)
                PDPageContentStream(pdDoc, page1).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 12f)
                    stream.newLineAtOffset(50f, 700f)
                    stream.showText("Pembacaan: Yohanes 14:15")
                    stream.endText()
                }

                val page2 = PDPage()
                pdDoc.addPage(page2)
                PDPageContentStream(pdDoc, page2).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 12f)
                    stream.newLineAtOffset(50f, 700f)
                    stream.showText("Sambungan janji Roh Kebenaran (ayat 16-17)")
                    stream.endText()
                }

                pdDoc.save(out)
            }
            out.toByteArray()
        }

        val result = DiscussionDocumentParser.parseDocument(
            context = context,
            fileName = "khotbah.pdf",
            mimeType = "application/pdf",
            rawBytes = pdfBytes
        )

        val doc = result.getOrThrow() as ParsedDiscussionDocument.PdfDocument
        assertEquals(DiscussionDocumentType.PDF, doc.type)
        assertEquals(2, doc.pageCount)
        assertEquals(listOf("John 14:15"), doc.pages[0].detectedVerses.map { it.canonicalEnglishRef })
        assertEquals(listOf("John 14:16-17"), doc.pages[1].detectedVerses.map { it.canonicalEnglishRef })
        assertEquals(listOf("John 14:15", "John 14:16-17"), doc.verseLocations.map { it.match.canonicalEnglishRef })

        assertTrue(doc.pages[0].verseHighlights.isNotEmpty())
        assertTrue(doc.pages[1].verseHighlights.isNotEmpty())
        (doc.pages[0].verseHighlights + doc.pages[1].verseHighlights).forEach { hl ->
            assertTrue(hl.rects.isNotEmpty())
            hl.rects.forEach { r ->
                assertTrue(r.left in 0f..1f && r.right in 0f..1f && r.right > r.left)
                assertTrue(r.top in 0f..1f && r.bottom in 0f..1f && r.bottom > r.top)
            }
        }
    }

    @Test
    fun parsePdf_reflowsSoftHyphenation_andDetectsHeadingsAndBullets() = runTest {
        PDFBoxResourceLoader.init(context.applicationContext)
        val pdfBytes = ByteArrayOutputStream().use { out ->
            PDDocument().use { pdDoc ->
                val page = PDPage()
                pdDoc.addPage(page)
                PDPageContentStream(pdDoc, page).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA_BOLD, 18f)
                    stream.newLineAtOffset(50f, 740f)
                    stream.showText("Renungan Minggu")
                    stream.endText()

                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 11f)
                    stream.newLineAtOffset(50f, 700f)
                    stream.showText("Yesus mengajar murid-")
                    stream.newLineAtOffset(0f, -14f)
                    stream.showText("murid supaya meng-")
                    stream.newLineAtOffset(0f, -14f)
                    stream.showText("asihi sesama dalam Yohanes 13:34-35.")
                    stream.endText()

                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 11f)
                    stream.newLineAtOffset(50f, 640f)
                    stream.showText("1. Kasih tanpa syarat (ayat 34).")
                    stream.endText()
                }
                pdDoc.save(out)
            }
            out.toByteArray()
        }

        val result = DiscussionDocumentParser.parseDocument(
            context = context,
            fileName = "reflow.pdf",
            mimeType = "application/pdf",
            rawBytes = pdfBytes
        )

        val doc = result.getOrThrow() as ParsedDiscussionDocument.PdfDocument
        assertTrue(doc.paragraphs.any { it.isHeading && it.text == "Renungan Minggu" })
        val bodyPara = doc.paragraphs.first { it.text.contains("Yohanes 13:34-35") }
        assertTrue(bodyPara.text.contains("murid-murid"))
        assertTrue(bodyPara.text.contains("mengasihi"))
        assertTrue(doc.paragraphs.any { it.isBullet && it.text.contains("Kasih tanpa syarat") })
        assertEquals(listOf("John 13:34-35", "John 13:34"), doc.verseLocations.map { it.match.canonicalEnglishRef })
        assertEquals(1, doc.pageMarkers.size)
        assertEquals(2, doc.pageMarkers[0].verseCount)
    }

    @Test
    fun parseDocx_detectsExplicitPageBreaks_andBuildsPageMarkers() = runTest {
        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                  <w:r><w:t>Bahagian Satu</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r><w:t>Baca Yohanes 3:16.</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r><w:br w:type="page"/></w:r>
                </w:p>
                <w:p>
                  <w:r><w:t>Sambungan halaman kedua mengenai kasih (ayat 17).</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r><w:lastRenderedPageBreak/><w:t>Penutup halaman ketiga di Roma 8:28.</w:t></w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(documentXml.toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
        }

        val result = DiscussionDocumentParser.parseDocument(
            context = context,
            fileName = "berhalaman.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            rawBytes = baos.toByteArray()
        )

        val doc = result.getOrThrow() as ParsedDiscussionDocument.TextDocument
        assertEquals(3, doc.pageCount)
        assertEquals(listOf(1, 2, 3), doc.pageMarkers.map { it.pageNumber })
        assertEquals(1, doc.pageMarkers[0].verseCount)
        assertEquals(1, doc.pageMarkers[1].verseCount)
        assertEquals(1, doc.pageMarkers[2].verseCount)
        assertEquals(
            listOf("John 3:16", "John 3:17", "Romans 8:28"),
            doc.verseLocations.map { it.match.canonicalEnglishRef }
        )
    }

    @Test
    fun parseDocx_longDocumentWithoutExplicitBreaks_estimatesMultiplePages() = runTest {
        val sb = StringBuilder()
        sb.append(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>"""
        )
        for (i in 1..14) {
            sb.append(
                "<w:p><w:r><w:t>Perenggan $i mengandungi bahan renungan panjang untuk bacaan jemaat " +
                    "supaya iman bertumbuh kukuh dalam firman Tuhan serta kasih persaudaraan setiap hari " +
                    "di dalam persekutuan gereja yang melayani masyarakat sekeliling dengan penuh sukacita.</w:t></w:r></w:p>"
            )
        }
        sb.append("</w:body></w:document>")

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
        }

        val result = DiscussionDocumentParser.parseDocument(
            context = context,
            fileName = "panjang.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            rawBytes = baos.toByteArray()
        )

        val doc = result.getOrThrow() as ParsedDiscussionDocument.TextDocument
        assertTrue(doc.pageCount >= 2)
        assertEquals(doc.pageCount, doc.pageMarkers.size)
        assertEquals(1, doc.pageMarkers.first().pageNumber)
        assertEquals(doc.pageCount, doc.pageMarkers.last().pageNumber)
    }

    @Test
    fun parsePptx_extractsSlidesSpeakerNotes_andPropagatesBibleContext() = runTest {
        val presentationXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <p:sldIdLst>
                <p:sldId id="256" r:id="rId1"/>
                <p:sldId id="257" r:id="rId2"/>
              </p:sldIdLst>
            </p:presentation>
        """.trimIndent()

        val presRelsXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide1.xml"/>
              <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide2.xml"/>
            </Relationships>
        """.trimIndent()

        val slide1Xml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld><p:spTree>
                <p:sp>
                  <p:nvSpPr><p:cNvPr id="2" name="Title 1"/><p:nvPr><p:ph type="ctrTitle"/></p:nvPr></p:nvSpPr>
                  <p:txBody><a:p><a:r><a:t>Kasih Dalam Kristus</a:t></a:r></a:p></p:txBody>
                </p:sp>
                <p:sp>
                  <p:nvSpPr><p:cNvPr id="3" name="Content 2"/><p:nvPr><p:ph type="body"/></p:nvPr></p:nvSpPr>
                  <p:txBody>
                    <a:p><a:pPr lvl="0"><a:buChar char="•"/></a:pPr><a:r><a:t>Baca Yohanes 14:15 bersama.</a:t></a:r></a:p>
                  </p:txBody>
                </p:sp>
                <p:sp>
                  <p:nvSpPr><p:cNvPr id="4" name="Slide Number"/><p:nvPr><p:ph type="sldNum"/></p:nvPr></p:nvSpPr>
                  <p:txBody><a:p><a:fld type="slidenum"><a:t>1</a:t></a:fld></a:p></p:txBody>
                </p:sp>
              </p:spTree></p:cSld>
            </p:sld>
        """.trimIndent()

        val slide2Xml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld><p:spTree>
                <p:sp>
                  <p:nvSpPr><p:cNvPr id="2" name="Title 1"/><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
                  <p:txBody><a:p><a:r><a:t>Janji Roh Kebenaran</a:t></a:r></a:p></p:txBody>
                </p:sp>
                <p:sp>
                  <p:nvSpPr><p:cNvPr id="3" name="Body 2"/><p:nvPr><p:ph type="body"/></p:nvPr></p:nvSpPr>
                  <p:txBody>
                    <a:p><a:pPr lvl="1"/><a:r><a:t>Penolong akan menyertai kita (ayat 16-17).</a:t></a:r></a:p>
                  </p:txBody>
                </p:sp>
              </p:spTree></p:cSld>
            </p:sld>
        """.trimIndent()

        val slide2RelsXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/notesSlide" Target="../notesSlides/notesSlide2.xml"/>
            </Relationships>
        """.trimIndent()

        val notes2Xml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:notes xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                     xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld><p:spTree>
                <p:sp>
                  <p:nvSpPr><p:cNvPr id="2" name="Slide Image"/><p:nvPr><p:ph type="sldImg"/></p:nvPr></p:nvSpPr>
                  <p:txBody><a:p><a:r><a:t>Abai Teks Gambar</a:t></a:r></a:p></p:txBody>
                </p:sp>
                <p:sp>
                  <p:nvSpPr><p:cNvPr id="3" name="Notes Placeholder"/><p:nvPr><p:ph type="body"/></p:nvPr></p:nvSpPr>
                  <p:txBody><a:p><a:r><a:t>Tekankan juga pengharapan dalam Roma 8:28.</a:t></a:r></a:p></p:txBody>
                </p:sp>
              </p:spTree></p:cSld>
            </p:notes>
        """.trimIndent()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            fun addEntry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
            addEntry("ppt/presentation.xml", presentationXml)
            addEntry("ppt/_rels/presentation.xml.rels", presRelsXml)
            addEntry("ppt/slides/slide1.xml", slide1Xml)
            addEntry("ppt/slides/slide2.xml", slide2Xml)
            addEntry("ppt/slides/_rels/slide2.xml.rels", slide2RelsXml)
            addEntry("ppt/notesSlides/notesSlide2.xml", notes2Xml)
        }

        val result = DiscussionDocumentParser.parseDocument(
            context = context,
            fileName = "khotbah_belia.pptx",
            mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            rawBytes = baos.toByteArray()
        )

        val doc = result.getOrThrow() as ParsedDiscussionDocument.TextDocument
        assertEquals(DiscussionDocumentType.PPTX, doc.type)
        assertEquals(2, doc.pageCount)
        assertEquals(listOf(1, 2), doc.pageMarkers.map { it.pageNumber })
        assertEquals("Kasih Dalam Kristus", doc.pageMarkers[0].preview)
        assertEquals("Janji Roh Kebenaran", doc.pageMarkers[1].preview)
        assertTrue(doc.paragraphs.any { it.isHeading && it.text == "Kasih Dalam Kristus" && it.pageNumber == 1 })
        assertTrue(doc.paragraphs.any { it.isBullet && it.text.contains("Yohanes 14:15") })
        assertTrue(doc.paragraphs.none { it.text.contains("Abai Teks Gambar") })
        assertTrue(doc.paragraphs.any { it.text.contains("Roma 8:28") && it.pageNumber == 2 })
        assertEquals(
            listOf("John 14:15", "John 14:16-17", "Romans 8:28"),
            doc.verseLocations.map { it.match.canonicalEnglishRef }
        )
    }

    @Test
    fun parsePptx_rejectsLegacyBinaryPptFormat() = runTest {
        val oleBytes = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(), 0xA1.toByte())
        val result = DiscussionDocumentParser.parseDocument(
            context = context,
            fileName = "lama.ppt",
            mimeType = "application/vnd.ms-powerpoint",
            rawBytes = oleBytes
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun discussionFileUtils_resolvesPptxAcrossCanonicalAndOemMimeTypes() {
        assertTrue(PPTX_MIME_TYPE in DISCUSSION_DOCUMENT_PICKER_MIMES)
        assertEquals(
            PPTX_MIME_TYPE,
            DiscussionFileUtils.resolveDocumentMimeType(PPTX_MIME_TYPE, "slides")
        )
        assertEquals(
            PPTX_MIME_TYPE,
            DiscussionFileUtils.resolveDocumentMimeType("application/octet-stream", "Khotbah.PPTX")
        )
        assertEquals(
            PPTX_MIME_TYPE,
            DiscussionFileUtils.resolveDocumentMimeType("application/x-mspowerpoint", "presentation")
        )
        assertEquals("PPTX", DiscussionFileUtils.fileTypeBadgeLabel("application/octet-stream", "slides.pptx"))
    }
}
