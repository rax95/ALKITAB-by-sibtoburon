package com.example

import com.example.data.BibleVerseHighlight
import com.example.data.BibleVerseRepository
import com.example.data.SavedBibleVerse
import com.example.data.buildBibleBackupJson
import com.example.data.mergeBibleBookmarks
import com.example.data.mergeBibleHighlights
import com.example.data.parseBibleBackupJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BibleDriveBackupTest {

    @Test
    fun sanitizeBibleDocId_replacesPipesAndInvalidChars() {
        assertEquals("BM__JHN__3__16", BibleVerseRepository.sanitizeBibleDocId("BM|JHN|3|16"))
        assertEquals("TB__1CO__13__4", BibleVerseRepository.sanitizeBibleDocId("TB|1CO|13|4"))
        assertTrue(BibleVerseRepository.sanitizeBibleDocId("NIV|PSA|23|1!@#").matches(Regex("^[a-zA-Z0-9_\\-]+$")))
    }

    @Test
    fun backupJson_roundTripAndFiltersInvalidEntries() {
        val bookmarks = listOf(
            SavedBibleVerse(
                id = "BM|JHN|3|16",
                usfmBook = "JHN",
                chapter = 3,
                verseNumber = 16,
                reference = "Yohanes 3:16",
                text = "Karena begitu besar kasih Allah.",
                translationCode = "BM",
                savedAtMillis = 1_700_000_000_000L
            )
        )
        val highlights = listOf(
            BibleVerseHighlight(
                id = "TB|PSA|23|1",
                usfmBook = "PSA",
                chapter = 23,
                verseNumber = 1,
                reference = "Mazmur 23:1",
                text = "TUHAN adalah gembalaku.",
                translationCode = "TB",
                colorCode = "YELLOW",
                updatedAtMillis = 1_700_000_005_000L
            )
        )

        val json = buildBibleBackupJson(bookmarks, highlights, exportedAtMillis = 1_700_000_010_000L)
        val parsed = parseBibleBackupJson(json).getOrThrow()

        assertEquals(1, parsed.bookmarks.size)
        assertEquals("BM|JHN|3|16", parsed.bookmarks.first().id)
        assertEquals(1, parsed.highlights.size)
        assertEquals("YELLOW", parsed.highlights.first().colorCode)

        val noisyJson = """
            {
              "bookmarks": [
                {"usfmBook": "x", "chapter": 1, "verseNumber": 1, "reference": "Bad", "text": "Too short"},
                {"usfmBook": "JHN", "chapter": 0, "verseNumber": 1, "reference": "Bad", "text": "Chapter 0"},
                {"usfmBook": "rom", "chapter": 8, "verseNumber": 28, "reference": "Roma 8:28", "text": "Good verse", "translationCode": "bm", "savedAtMillis": 500}
              ],
              "highlights": [
                {"usfmBook": "PSA", "chapter": 23, "verseNumber": 1, "reference": "Mazmur 23:1", "text": "Bad color", "colorCode": "MAGENTA"},
                {"usfmBook": "PSA", "chapter": 23, "verseNumber": 2, "reference": "Mazmur 23:2", "text": "Good highlight", "translationCode": "TB", "colorCode": "green", "updatedAtMillis": 600}
              ]
            }
        """.trimIndent()
        val parsedNoisy = parseBibleBackupJson(noisyJson).getOrThrow()
        assertEquals(1, parsedNoisy.bookmarks.size)
        assertEquals("BM|ROM|8|28", parsedNoisy.bookmarks.first().id)
        assertEquals(1, parsedNoisy.highlights.size)
        assertEquals("GREEN", parsedNoisy.highlights.first().colorCode)
    }

    @Test
    fun mergeBibleData_prefersNewerTimestampsAndDeduplicates() {
        val olderBm = SavedBibleVerse("BM|JHN|3|16", "JHN", 3, 16, "Yohanes 3:16", "Old", "BM", 100L)
        val newerBm = SavedBibleVerse("BM|JHN|3|16", "JHN", 3, 16, "Yohanes 3:16", "New", "BM", 200L)
        val otherBm = SavedBibleVerse("TB|PSA|23|1", "PSA", 23, 1, "Mazmur 23:1", "Other", "TB", 150L)

        val mergedBm = mergeBibleBookmarks(listOf(olderBm, otherBm), listOf(newerBm))
        assertEquals(2, mergedBm.size)
        assertEquals("New", mergedBm.first().text)

        val olderHl = BibleVerseHighlight("BM|JHN|3|16", "JHN", 3, 16, "Yohanes 3:16", "Text", "BM", "YELLOW", 100L)
        val newerHl = BibleVerseHighlight("BM|JHN|3|16", "JHN", 3, 16, "Yohanes 3:16", "Text", "BM", "BLUE", 300L)

        val mergedHl = mergeBibleHighlights(listOf(olderHl), listOf(newerHl))
        assertEquals(1, mergedHl.size)
        assertEquals("BLUE", mergedHl.first().colorCode)
    }
}
