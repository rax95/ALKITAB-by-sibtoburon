package com.example

import android.content.Context
import android.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.DiscussionDocumentParser
import com.example.data.DiscussionDocumentType
import com.example.data.OriginalDocumentBitmapRenderer
import com.example.data.OriginalVisualDocument
import com.example.data.ParsedDiscussionDocument
import com.example.ui.components.DiscussionFileViewerDialog
import com.example.ui.components.PPTX_MIME_TYPE
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OriginalDocumentViewerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun docxParserAndBitmapRenderer_preserveLayoutAndTables() = runTest {
        val docxBytes = buildSampleDocxBytes(withPageBreak = true)
        val parsed = DiscussionDocumentParser.parseDocument(
            context = context,
            fileName = "warta.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            rawBytes = docxBytes
        ).getOrThrow() as ParsedDiscussionDocument.TextDocument

        val visual = parsed.originalVisualDocument as? OriginalVisualDocument.DocxDocument
        assertNotNull(visual)
        assertEquals(2, visual!!.visualPageCount)
        assertTrue(visual.pages[0].blocks.any { it is OriginalVisualDocument.DocxPageBlock.Table })

        val bmp1 = OriginalDocumentBitmapRenderer.renderPage(visual, 0, 720)
        val bmp2 = OriginalDocumentBitmapRenderer.renderPage(visual, 1, 720)
        assertNotNull(bmp1)
        assertNotNull(bmp2)
        assertEquals(720, bmp1!!.width)
        assertTrue(bmp1.height > bmp1.width) // portrait page
    }

    @Test
    fun pptxParserAndBitmapRenderer_preserveSlideAspectAndBackground() = runTest {
        val pptxBytes = buildSamplePptxBytes()
        val parsed = DiscussionDocumentParser.parseDocument(
            context = context,
            fileName = "khutbah.pptx",
            mimeType = PPTX_MIME_TYPE,
            rawBytes = pptxBytes
        ).getOrThrow() as ParsedDiscussionDocument.TextDocument

        val deck = parsed.originalVisualDocument as? OriginalVisualDocument.PptxDocument
        assertNotNull(deck)
        assertEquals(2, deck!!.visualPageCount)
        assertTrue(deck.aspectRatio > 1.7f) // 16:9 landscape
        assertEquals(0xFF1F4E79.toInt(), deck.slides[0].backgroundColorArgb)

        val slideBmp = OriginalDocumentBitmapRenderer.renderPage(deck, 0, 800)
        assertNotNull(slideBmp)
        assertEquals(800, slideBmp!!.width)
        assertTrue(slideBmp.width > slideBmp.height)
        assertEquals(0xFF1F4E79.toInt(), slideBmp.getPixel(4, 4))
    }

    @Test
    fun txtParserAndBitmapRenderer_preserveIndentationAndPagination() = runTest {
        val lines = (1..60).joinToString("\n") { idx ->
            "   Baris $idx   |   Amsal 3:${(idx % 9) + 1}"
        }
        val parsed = DiscussionDocumentParser.parseDocument(
            context = context,
            fileName = "jadual.txt",
            mimeType = "text/plain",
            rawBytes = lines.toByteArray(StandardCharsets.UTF_8)
        ).getOrThrow() as ParsedDiscussionDocument.TextDocument

        val visual = parsed.originalVisualDocument as? OriginalVisualDocument.TxtDocument
        assertNotNull(visual)
        assertEquals(2, visual!!.visualPageCount)
        assertTrue(visual.pages[0].lines[0].startsWith("   Baris 1   |"))

        val bmp = OriginalDocumentBitmapRenderer.renderPage(visual, 0, 720)
        assertNotNull(bmp)
        assertEquals(720, bmp!!.width)
        assertTrue(bmp.height > bmp.width)
        assertEquals(1, visual.pages[0].startLineNumber)
        assertEquals(49, visual.pages[1].startLineNumber)
    }

    @Test
    fun viewerOpensDocxInOriginalViewAndSupportsZoomAndModeToggle() {
        val encoded = Base64.getEncoder().encodeToString(buildSampleDocxBytes(withPageBreak = true))
        composeRule.setContent {
            MaterialTheme {
                DiscussionFileViewerDialog(
                    fileName = "warta.docx",
                    resolvedMimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    readableSize = "12 KB",
                    encodedBase64 = encoded,
                    onSaveToDevice = {},
                    onOpenExternally = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("doc_viewer_original_pages_list").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("doc_viewer_mode_pages").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_viewer_zoom_in").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("150%").assertIsDisplayed()

        // Switch to Text & Verses mode and back
        composeRule.onNodeWithTag("doc_viewer_mode_text").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("doc_viewer_text_list").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("doc_viewer_mode_pages").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("doc_viewer_original_pages_list").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
    }

    @Test
    fun viewerOpensPptxInOriginalSlidesView() {
        val encoded = Base64.getEncoder().encodeToString(buildSamplePptxBytes())
        composeRule.setContent {
            MaterialTheme {
                DiscussionFileViewerDialog(
                    fileName = "khutbah.pptx",
                    resolvedMimeType = PPTX_MIME_TYPE,
                    readableSize = "18 KB",
                    encodedBase64 = encoded,
                    onSaveToDevice = {},
                    onOpenExternally = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("doc_viewer_original_pages_list").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("doc_viewer_mode_pages").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_viewer_original_page_1").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_viewer_zoom_in").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("150%").assertIsDisplayed()
    }

    private fun buildSampleDocxBytes(withPageBreak: Boolean): ByteArray {
        val breakXml = if (withPageBreak) {
            """
            <w:p><w:r><w:br w:type="page"/></w:r></w:p>
            <w:p><w:r><w:t>Halaman Kedua Dokumen</w:t></w:r></w:p>
            """.trimIndent()
        } else {
            ""
        }
        val docXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading1"/><w:jc w:val="center"/></w:pPr>
                  <w:r><w:rPr><w:b/><w:color w:val="1A365D"/></w:rPr><w:t>Tajuk Utama Warta</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r><w:t>Sila rujuk Mazmur 23:1 untuk renungan minggu ini.</w:t></w:r>
                </w:p>
                <w:tbl>
                  <w:tblGrid><w:gridCol w:w="4000"/><w:gridCol w:w="4000"/></w:tblGrid>
                  <w:tr>
                    <w:tc><w:tcPr><w:shd w:val="clear" w:fill="EEF2F6"/></w:tcPr><w:p><w:r><w:t>Hari</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Ahad</w:t></w:r></w:p></w:tc>
                  </w:tr>
                </w:tbl>
                $breakXml
                <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/></w:sectPr>
              </w:body>
            </w:document>
        """.trimIndent().trim()

        return zipEntriesToBytes(
            "word/document.xml" to docXml
        )
    }

    private fun buildSamplePptxBytes(): ByteArray {
        val presentationXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <p:sldIdLst>
                <p:sldId id="256" r:id="rId1"/>
                <p:sldId id="257" r:id="rId2"/>
              </p:sldIdLst>
              <p:sldSz cx="12192000" cy="6858000"/>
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
              <p:cSld>
                <p:bg><p:bgPr><a:solidFill><a:srgbClr val="1F4E79"/></a:solidFill></p:bgPr></p:bg>
                <p:spTree>
                  <p:sp>
                    <p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr><p:ph type="ctrTitle"/></p:nvPr></p:nvSpPr>
                    <p:spPr>
                      <a:xfrm><a:off x="914400" y="1371600"/><a:ext cx="10363200" cy="1828800"/></a:xfrm>
                      <a:prstGeom prst="roundRect"/>
                      <a:solidFill><a:srgbClr val="2B6CB0"/></a:solidFill>
                    </p:spPr>
                    <p:txBody>
                      <a:bodyPr anchor="ctr"/>
                      <a:p><a:pPr algn="ctr"/><a:r><a:rPr sz="2800" b="1"><a:solidFill><a:srgbClr val="FFFFFF"/></a:solidFill></a:rPr><a:t>Kasih Kristus</a:t></a:r></a:p>
                    </p:txBody>
                  </p:sp>
                </p:spTree>
              </p:cSld>
            </p:sld>
        """.trimIndent()
        val slide2Xml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld>
                <p:spTree>
                  <p:sp>
                    <p:nvSpPr><p:cNvPr id="2" name="Body"/><p:cNvSpPr/><p:nvPr><p:ph type="body"/></p:nvPr></p:nvSpPr>
                    <p:spPr><a:xfrm><a:off x="914400" y="914400"/><a:ext cx="10363200" cy="3657600"/></a:xfrm></p:spPr>
                    <p:txBody>
                      <a:bodyPr/>
                      <a:p><a:r><a:t>Baca Yohanes 3:16 bersama.</a:t></a:r></a:p>
                    </p:txBody>
                  </p:sp>
                </p:spTree>
              </p:cSld>
            </p:sld>
        """.trimIndent()

        return zipEntriesToBytes(
            "ppt/presentation.xml" to presentationXml,
            "ppt/_rels/presentation.xml.rels" to presRelsXml,
            "ppt/slides/slide1.xml" to slide1Xml,
            "ppt/slides/slide2.xml" to slide2Xml
        )
    }

    private fun zipEntriesToBytes(vararg entries: Pair<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            entries.forEach { (path, xml) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}
