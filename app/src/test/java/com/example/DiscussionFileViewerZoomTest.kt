package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import com.example.ui.components.DiscussionFileViewerDialog
import com.example.ui.components.MAX_PDF_ZOOM_SCALE
import com.example.ui.components.MAX_READER_FONT_SIZE_SP
import com.example.ui.components.MIN_PDF_ZOOM_SCALE
import com.example.ui.components.MIN_READER_FONT_SIZE_SP
import com.example.ui.components.applyPdfPinchZoom
import com.example.ui.components.applyTextPinchFontSize
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DiscussionFileViewerZoomTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `applyPdfPinchZoom scales and clamps between 1x and 3x`() {
        assertEquals(1.5f, applyPdfPinchZoom(1.0f, 1.5f), 0.0001f)
        assertEquals(MAX_PDF_ZOOM_SCALE, applyPdfPinchZoom(2.5f, 1.5f), 0.0001f)
        assertEquals(MIN_PDF_ZOOM_SCALE, applyPdfPinchZoom(1.2f, 0.5f), 0.0001f)
        assertEquals(1.4f, applyPdfPinchZoom(1.4f, Float.NaN), 0.0001f)
        assertEquals(1.4f, applyPdfPinchZoom(1.4f, 0f), 0.0001f)
    }

    @Test
    fun `applyTextPinchFontSize scales and clamps between min and max sp`() {
        assertEquals(18.6f, applyTextPinchFontSize(15.5f, 1.2f), 0.01f)
        assertEquals(MAX_READER_FONT_SIZE_SP, applyTextPinchFontSize(26f, 1.5f), 0.0001f)
        assertEquals(MIN_READER_FONT_SIZE_SP, applyTextPinchFontSize(12f, 0.5f), 0.0001f)
        assertEquals(15.5f, applyTextPinchFontSize(15.5f, -1f), 0.0001f)
    }

    @Test
    fun `text mode pinch out increases font size and pinch in decreases font size`() {
        val sampleBytes = ("Nota Khutbah Minggu Ini\n\n" +
            "Kasih Tuhan kekal selamanya. Baca Mazmur 23:1-3 untuk renungan bersama.").toByteArray()
        val encoded = Base64.getEncoder().encodeToString(sampleBytes)

        composeRule.setContent {
            MaterialTheme {
                DiscussionFileViewerDialog(
                    fileName = "renungan.txt",
                    resolvedMimeType = "text/plain",
                    readableSize = "1 KB",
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

        // Original view opens by default with zoom pill at 100%
        composeRule.onNodeWithTag("doc_viewer_mode_pages").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_viewer_mode_text").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_viewer_zoom_reset").assertIsDisplayed()
        composeRule.onNodeWithText("100%").assertIsDisplayed()

        // Pinch out on Original View -> zoom percentage grows above 100%
        composeRule.onNodeWithTag("doc_viewer_original_pages_list").performTouchInput {
            val cy = centerY
            val cx = centerX
            val smallSpan = (width * 0.08f).coerceAtLeast(12f)
            val largeSpan = (width * 0.42f).coerceAtLeast(60f)
            pinch(
                start0 = Offset(cx - smallSpan, cy),
                end0 = Offset(cx - largeSpan, cy),
                start1 = Offset(cx + smallSpan, cy),
                end1 = Offset(cx + largeSpan, cy)
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("doc_viewer_pinch_hud").assertIsDisplayed()
        composeRule.onNodeWithText("100%").assertDoesNotExist()

        // Switch to Text & Verses mode to adjust text size via pinch
        composeRule.onNodeWithTag("doc_viewer_mode_text").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("doc_viewer_text_list").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Initial font size rounds 15.5 -> 16
        composeRule.onNodeWithTag("doc_viewer_font_size_label").assertIsDisplayed()
        composeRule.onNodeWithText("16").assertIsDisplayed()

        // Pinch out on the text reader -> font size grows beyond 16 sp
        composeRule.onNodeWithTag("doc_viewer_text_list").performTouchInput {
            val cy = centerY
            val cx = centerX
            val smallSpan = (width * 0.08f).coerceAtLeast(12f)
            val largeSpan = (width * 0.42f).coerceAtLeast(60f)
            pinch(
                start0 = Offset(cx - smallSpan, cy),
                end0 = Offset(cx - largeSpan, cy),
                start1 = Offset(cx + smallSpan, cy),
                end1 = Offset(cx + largeSpan, cy)
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("doc_viewer_pinch_hud").assertIsDisplayed()
        composeRule.onNodeWithText("16").assertDoesNotExist()
        composeRule.onNodeWithText("${MAX_READER_FONT_SIZE_SP.toInt()}").assertIsDisplayed()

        // Pinch in -> decreases font size back down cleanly
        composeRule.onNodeWithTag("doc_viewer_text_list").performTouchInput {
            val cy = centerY
            val cx = centerX
            val smallSpan = (width * 0.06f).coerceAtLeast(8f)
            val largeSpan = (width * 0.42f).coerceAtLeast(60f)
            pinch(
                start0 = Offset(cx - largeSpan, cy),
                end0 = Offset(cx - smallSpan, cy),
                start1 = Offset(cx + largeSpan, cy),
                end1 = Offset(cx + smallSpan, cy)
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("${MIN_READER_FONT_SIZE_SP.toInt()}").assertIsDisplayed()
    }
}
