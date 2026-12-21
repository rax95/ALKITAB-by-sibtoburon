package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.BibleTranslation
import com.example.data.BibleVerseRepository
import com.example.data.DetectedBibleVerseMatch
import com.example.ui.components.BibleVersePreviewPopup
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.theme.BuletinSibTheme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BibleTranslationUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `translation selector lists BDK 172 and switches active translation`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BibleVerseRepository.setSelectedTranslation(context, BibleTranslation.BM)

        val cacheJson = JSONObject().apply {
            put(
                "402|john 3:16|ms",
                JSONObject().apply {
                    put("reference", "Yohanes 3:16")
                    put("text", "Kerana Allah sangat mengasihi dunia ini...")
                    put("translation", BibleTranslation.BM.bibleComLabel)
                    put("sourceUrl", "https://www.bible.com/bible/402/JHN.3.16.BM")
                }
            )
            put(
                "172|john 3:16|ms",
                JSONObject().apply {
                    put("reference", "Yohanes 3:16")
                    put("text", "Tu ogumu kopio o kosianan do Kinorohingan dotid pomogunan...")
                    put("translation", BibleTranslation.BDK.bibleComLabel)
                    put("sourceUrl", "https://www.bible.com/bible/172/JHN.3.16.BDK")
                }
            )
        }
        context.getSharedPreferences("bible_verse_cache_v5", Context.MODE_PRIVATE)
            .edit()
            .putString("verses_by_key_json", cacheJson.toString())
            .commit()

        val match = DetectedBibleVerseMatch(
            start = 0,
            endExclusive = 12,
            displayText = "Yohanes 3:16",
            canonicalEnglishRef = "John 3:16",
            canonicalMalayRef = "Yohanes 3:16",
            usfmBook = "JHN",
            chapter = 3,
            verseSpec = "16"
        )

        composeRule.setContent {
            BuletinSibTheme {
                CompositionLocalProvider(LocalAppLanguage provides AppLanguage.MS) {
                    BibleVersePreviewPopup(
                        match = match,
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("bible_verse_popup_card").assertIsDisplayed()
        composeRule.onNodeWithTag("bible_verse_translation_selector").performClick()
        composeRule.onNodeWithTag("bible_verse_translation_dropdown").assertIsDisplayed()
        composeRule.onNodeWithTag("bible_verse_translation_option_bdk").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("bible_verse_translation_option_bdk").performClick()
        composeRule.waitForIdle()

        assertEquals(BibleTranslation.BDK, BibleVerseRepository.selectedTranslation.value)
        composeRule.onNodeWithText("Buuk Do Kinorohingan (BDK) • bible.com/172").assertIsDisplayed()
        composeRule.onNodeWithText("Tu ogumu kopio o kosianan do Kinorohingan dotid pomogunan...").assertIsDisplayed()
        composeRule.onNodeWithText("Yohanis 3:16").assertIsDisplayed()
    }

    @Test
    fun `popup reference name follows bible translation version rather than app language`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BibleVerseRepository.setSelectedTranslation(context, BibleTranslation.BM)

        val cacheJson = JSONObject().apply {
            put(
                "402|john 1:1",
                JSONObject().apply {
                    // Even if legacy cached JSON had English reference, repository & UI resolve BM name
                    put("reference", "John 1:1")
                    put("text", "Pada mulanya sudah ada Firman...")
                    put("translation", BibleTranslation.BM.bibleComLabel)
                    put("sourceUrl", "https://www.bible.com/bible/402/JHN.1.1.BM")
                }
            )
            put(
                "172|john 1:1",
                JSONObject().apply {
                    put("reference", "Yohanis 1:1")
                    put("text", "Ontok di timpuun i', nga' haro mantad no i Boros...")
                    put("translation", BibleTranslation.BDK.bibleComLabel)
                    put("sourceUrl", "https://www.bible.com/bible/172/JHN.1.1.BDK")
                }
            )
            put(
                "111|john 1:1",
                JSONObject().apply {
                    put("reference", "John 1:1")
                    put("text", "In the beginning was the Word...")
                    put("translation", BibleTranslation.NIV.bibleComLabel)
                    put("sourceUrl", "https://www.bible.com/bible/111/JHN.1.1.NIV")
                }
            )
        }
        context.getSharedPreferences("bible_verse_cache_v5", Context.MODE_PRIVATE)
            .edit()
            .putString("verses_by_key_json", cacheJson.toString())
            .commit()

        val match = DetectedBibleVerseMatch(
            start = 0,
            endExclusive = 8,
            displayText = "John 1:1",
            canonicalEnglishRef = "John 1:1",
            canonicalMalayRef = "Yohanes 1:1",
            canonicalDusunRef = "Yohanis 1:1",
            usfmBook = "JHN",
            chapter = 1,
            verseSpec = "1"
        )

        val cachedBmUnderEn = BibleVerseRepository.getCached(context, match, AppLanguage.EN, BibleTranslation.BM)
        assertEquals("Yohanes 1:1", cachedBmUnderEn?.reference)

        // App language is English, but Bible translation is BM -> must display "Yohanes 1:1", not "John 1:1"
        composeRule.setContent {
            BuletinSibTheme {
                CompositionLocalProvider(LocalAppLanguage provides AppLanguage.EN) {
                    BibleVersePreviewPopup(
                        match = match,
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("bible_verse_popup_card").assertIsDisplayed()
        composeRule.onNodeWithTag("bible_verse_popup_reference", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Yohanes 1:1").assertIsDisplayed()
        composeRule.onNodeWithText("John 1:1").assertDoesNotExist()

        // Switch to BDK -> must display "Yohanis 1:1"
        composeRule.onNodeWithTag("bible_verse_translation_selector").performClick()
        composeRule.onNodeWithTag("bible_verse_translation_option_bdk").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Yohanis 1:1").assertIsDisplayed()

        // Switch to NIV (still under English or any app language) -> must display "John 1:1"
        composeRule.onNodeWithTag("bible_verse_translation_selector").performClick()
        composeRule.onNodeWithTag("bible_verse_translation_option_niv").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("John 1:1").assertIsDisplayed()
    }
}

