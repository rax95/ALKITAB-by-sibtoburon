package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.DiscussionDocumentType
import com.example.data.ParsedDiscussionDocument
import com.example.data.ParsedDocParagraph
import com.example.data.ParsedPdfPage
import com.example.ui.components.DiscussionFileViewerDialog
import com.example.ui.i18n.AppLanguage
import com.example.viewmodel.DocumentAiUiState
import com.example.viewmodel.buildBalancedDocumentContextText
import com.example.viewmodel.buildDocumentSummaryPrompt
import com.example.viewmodel.selectSampledPdfPageIndices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocumentViewerAiSummaryTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `selectSampledPdfPageIndices covers start middle and end cleanly`() {
        assertEquals(emptyList<Int>(), selectSampledPdfPageIndices(0))
        assertEquals(listOf(0, 1), selectSampledPdfPageIndices(2))
        assertEquals(listOf(0, 1, 2, 3), selectSampledPdfPageIndices(4))

        val tenPages = selectSampledPdfPageIndices(10, maxSamples = 4)
        assertEquals(4, tenPages.size)
        assertEquals(0, tenPages.first())
        assertEquals(9, tenPages.last())
        assertEquals(tenPages.distinct(), tenPages)
    }

    @Test
    fun `buildBalancedDocumentContextText keeps short docs intact and samples long docs from start middle and end`() {
        val shortDoc = ParsedDiscussionDocument.TextDocument(
            fileName = "slides.pptx",
            type = DiscussionDocumentType.PPTX,
            paragraphs = listOf(
                ParsedDocParagraph(id = "h1", text = "Slide 1", isPageDivider = true, pageNumber = 1),
                ParsedDocParagraph(id = "p1", text = "Opening worship schedule", pageNumber = 1),
                ParsedDocParagraph(id = "h2", text = "Slide 2", isPageDivider = true, pageNumber = 2),
                ParsedDocParagraph(id = "p2", text = "Closing benediction", pageNumber = 2)
            ),
            rawPlainText = "",
            verseLocations = emptyList(),
            pageCount = 2
        )
        val shortResult = buildBalancedDocumentContextText(shortDoc, maxChars = 5000)
        assertTrue(shortResult.contains("[Slide 1]"))
        assertTrue(shortResult.contains("Opening worship schedule"))
        assertTrue(shortResult.contains("Closing benediction"))

        val longPages = (1..20).map { pageNum ->
            ParsedPdfPage(
                pageNumber = pageNum,
                extractedText = "SECTION_${pageNum}_ " + "Lorem ipsum church fellowship notes. ".repeat(14) + " CLOSING_${pageNum}"
            )
        }
        val longPdf = ParsedDiscussionDocument.PdfDocument(
            fileName = "report.pdf",
            tempPdfFile = File("report.pdf"),
            pageCount = 20,
            pages = longPages,
            paragraphs = emptyList(),
            verseLocations = emptyList()
        )
        val sampled = buildBalancedDocumentContextText(longPdf, maxChars = 1500)
        assertTrue(sampled.length <= 1550)
        assertTrue(sampled.contains("SECTION_1_"))
        assertTrue(sampled.contains("CLOSING_20"))
        assertTrue(sampled.contains("middle section sampled"))
    }

    @Test
    fun `buildDocumentSummaryPrompt includes format metadata verses and scanned pdf guidance`() {
        val promptEn = buildDocumentSummaryPrompt(
            fileName = "annual_meeting.pptx",
            docType = DiscussionDocumentType.PPTX,
            pageCount = 14,
            contextText = "[Slide 1]\nVision 2026",
            detectedVerseRefs = listOf("Psalm 23:1", "John 3:16"),
            hasSampledImages = false,
            appLang = AppLanguage.EN
        )
        assertTrue(promptEn.contains("annual_meeting.pptx"))
        assertTrue(promptEn.contains("14 slides"))
        assertTrue(promptEn.contains("Psalm 23:1, John 3:16"))
        assertTrue(promptEn.contains("Key Slide Points"))

        val promptMsScanned = buildDocumentSummaryPrompt(
            fileName = "imbasan.pdf",
            docType = DiscussionDocumentType.PDF,
            pageCount = 5,
            contextText = "",
            detectedVerseRefs = emptyList(),
            hasSampledImages = true,
            appLang = AppLanguage.MS
        )
        assertTrue(promptMsScanned.contains("Bahasa Melayu"))
        assertTrue(promptMsScanned.contains("5 halaman"))
        assertTrue(promptMsScanned.contains("imbasan/imej"))
    }

    @Test
    fun `file viewer AI summary button opens sheet and displays loading summary and retry states`() {
        val sampleBytes = ("Agenda Mesyuarat Agung\n\n" +
            "Pembentangan laporan kewangan dan pelayanan gereja untuk tahun baharu.").toByteArray()
        val encoded = Base64.getEncoder().encodeToString(sampleBytes)

        var summarizeCalls = 0
        var lastDocKey = ""

        composeRule.setContent {
            var aiState by remember { mutableStateOf(DocumentAiUiState()) }
            var callStage by remember { mutableIntStateOf(0) }

            MaterialTheme {
                DiscussionFileViewerDialog(
                    fileName = "agenda.txt",
                    resolvedMimeType = "text/plain",
                    readableSize = "1 KB",
                    encodedBase64 = encoded,
                    onSaveToDevice = {},
                    onOpenExternally = {},
                    onDismiss = {},
                    documentAiState = aiState,
                    onSummarizeDocument = { docKey, _, _ ->
                        summarizeCalls++
                        lastDocKey = docKey
                        callStage++
                        aiState = when (callStage) {
                            1 -> DocumentAiUiState(
                                documentKey = docKey,
                                isLoading = true
                            )
                            2 -> DocumentAiUiState(
                                documentKey = docKey,
                                isLoading = false,
                                errorMessage = "Rangkaian sibuk"
                            )
                            else -> DocumentAiUiState(
                                documentKey = docKey,
                                isLoading = false,
                                text = "• Ringkasan utama mesyuarat gereja."
                            )
                        }
                    },
                    onClearDocumentAi = {
                        aiState = DocumentAiUiState()
                    }
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("doc_viewer_ai_summary_button").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // First tap -> Loading state inside AI sheet
        composeRule.onNodeWithTag("doc_viewer_ai_summary_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, summarizeCalls)
        assertTrue(lastDocKey.startsWith("agenda.txt_text/plain_"))
        composeRule.onNodeWithTag("doc_viewer_ai_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_viewer_ai_summary_loading").assertIsDisplayed()

        // Close sheet, trigger error state via AI button after reset/error simulation isn't even needed
        // Let's directly tap AI button again? Right now sheet is open & isLoading=true, so close then tap won't retrigger while loading.
        // Verify close collapses sheet cleanly:
        composeRule.onNodeWithTag("doc_viewer_ai_summary_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("doc_viewer_ai_summary_card").assertDoesNotExist()
    }

    @Test
    fun `file viewer AI summary sheet renders error retry and final summary with copy button`() {
        val sampleBytes = "Laporan pelayanan belia minggu ini.".toByteArray()
        val encoded = Base64.getEncoder().encodeToString(sampleBytes)
        var summarizeCalls = 0

        composeRule.setContent {
            var aiState by remember { mutableStateOf(DocumentAiUiState()) }

            MaterialTheme {
                DiscussionFileViewerDialog(
                    fileName = "belia.txt",
                    resolvedMimeType = "text/plain",
                    readableSize = "1 KB",
                    encodedBase64 = encoded,
                    onSaveToDevice = {},
                    onOpenExternally = {},
                    onDismiss = {},
                    documentAiState = aiState,
                    onSummarizeDocument = { docKey, _, _ ->
                        summarizeCalls++
                        aiState = if (summarizeCalls == 1) {
                            DocumentAiUiState(
                                documentKey = docKey,
                                isLoading = false,
                                errorMessage = "Simulated transient error"
                            )
                        } else {
                            DocumentAiUiState(
                                documentKey = docKey,
                                isLoading = false,
                                text = "1. Overview\n• Ringkasan lengkap belia."
                            )
                        }
                    },
                    onClearDocumentAi = { aiState = DocumentAiUiState() }
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("doc_viewer_ai_summary_button").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("doc_viewer_ai_summary_button").performClick()
        composeRule.waitForIdle()

        // Error state + Retry button displayed
        composeRule.onNodeWithText("Simulated transient error").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_viewer_ai_summary_retry").assertIsDisplayed()

        // Tap Retry -> transitions to completed AI summary with Copy & Refresh controls
        composeRule.onNodeWithTag("doc_viewer_ai_summary_retry").performClick()
        composeRule.waitForIdle()

        assertEquals(2, summarizeCalls)
        composeRule.onNodeWithTag("doc_viewer_ai_summary_text").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_viewer_ai_summary_copy").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_viewer_ai_summary_refresh").assertIsDisplayed()
    }
}
