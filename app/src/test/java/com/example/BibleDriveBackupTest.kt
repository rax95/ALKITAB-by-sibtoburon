package com.example

import android.content.Context
import com.example.data.BibleVerseDetector
import com.example.data.BibleVerseHighlight
import com.example.data.BibleVerseNote
import com.example.data.BibleVerseRepository
import com.example.data.SavedBibleVerse
import com.example.data.buildBibleBackupJson
import com.example.data.mergeBibleBookmarks
import com.example.data.mergeBibleHighlights
import com.example.data.mergeBibleNotes
import com.example.data.parseBibleBackupJson
import com.example.data.parseDriveHttpError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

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
        val notes = listOf(
            BibleVerseNote(
                id = "BM|JHN|3|16",
                usfmBook = "JHN",
                chapter = 3,
                verseNumber = 16,
                reference = "Yohanes 3:16",
                text = "Karena begitu besar kasih Allah.",
                translationCode = "BM",
                noteText = "Kasih karunia yang tidak terhingga.",
                updatedAtMillis = 1_700_000_008_000L
            )
        )

        val json = buildBibleBackupJson(
            bookmarks = bookmarks,
            highlights = highlights,
            notes = notes,
            exportedAtMillis = 1_700_000_010_000L,
            ownerEmail = "user@example.com"
        )
        val parsed = parseBibleBackupJson(json).getOrThrow()

        assertEquals(1, parsed.bookmarks.size)
        assertEquals("BM|JHN|3|16", parsed.bookmarks.first().id)
        assertEquals(1, parsed.highlights.size)
        assertEquals("YELLOW", parsed.highlights.first().colorCode)
        assertEquals(1, parsed.notes.size)
        assertEquals("Kasih karunia yang tidak terhingga.", parsed.notes.first().noteText)
        assertEquals("user@example.com", parsed.ownerEmail)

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
              ],
              "notes": [
                {"usfmBook": "JHN", "chapter": 3, "verseNumber": 16, "reference": "Yohanes 3:16", "text": "Verse text", "noteText": "   "},
                {"usfmBook": "jhn", "chapter": 3, "verseNumber": 16, "reference": "Yohanes 3:16", "text": "Verse text", "translationCode": "bm", "noteText": "Saved note", "updatedAtMillis": 700}
              ]
            }
        """.trimIndent()
        val parsedNoisy = parseBibleBackupJson(noisyJson).getOrThrow()
        assertEquals(1, parsedNoisy.bookmarks.size)
        assertEquals("BM|ROM|8|28", parsedNoisy.bookmarks.first().id)
        assertEquals(1, parsedNoisy.highlights.size)
        assertEquals("GREEN", parsedNoisy.highlights.first().colorCode)
        assertEquals(1, parsedNoisy.notes.size)
        assertEquals("Saved note", parsedNoisy.notes.first().noteText)
    }

    @Test
    fun backupJson_v1WithoutNotesRemainsCompatible() {
        val v1Json = """
            {
              "schemaVersion": 1,
              "exportedAtMillis": 1700000000000,
              "bookmarks": [
                {"usfmBook": "PSA", "chapter": 23, "verseNumber": 1, "reference": "Mazmur 23:1", "text": "TUHAN adalah gembalaku.", "translationCode": "TB", "savedAtMillis": 100}
              ],
              "highlights": []
            }
        """.trimIndent()
        val parsed = parseBibleBackupJson(v1Json).getOrThrow()
        assertEquals(1, parsed.bookmarks.size)
        assertTrue(parsed.highlights.isEmpty())
        assertTrue(parsed.notes.isEmpty())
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

        val olderNote = BibleVerseNote("BM|JHN|3|16", "JHN", 3, 16, "Yohanes 3:16", "Text", "BM", "Old note", 100L)
        val newerNote = BibleVerseNote("BM|JHN|3|16", "JHN", 3, 16, "Yohanes 3:16", "Text", "BM", "Updated note", 400L)
        val blankNote = BibleVerseNote("TB|PSA|23|1", "PSA", 23, 1, "Mazmur 23:1", "Other", "TB", "   ", 500L)

        val mergedNotes = mergeBibleNotes(listOf(olderNote), listOf(newerNote, blankNote))
        assertEquals(1, mergedNotes.size)
        assertEquals("Updated note", mergedNotes.first().noteText)
    }

    @Test
    fun parseDriveHttpError_usesProvidedAccountEmailHint() {
        val quotaBody = """{"error":{"errors":[{"reason":"storageQuotaExceeded"}],"message":"Quota exceeded"}}"""
        val error = parseDriveHttpError(403, quotaBody, accountEmailHint = "member@example.com")
        assertTrue(error.userMessage.contains("member@example.com"))
        assertFalse(error.userMessage.contains("raxx3004@gmail.com"))
    }

    @Test
    fun perUserScope_isolatesBookmarksHighlightsAndNotes() {
        val context: Context = RuntimeEnvironment.getApplication()
        val john = BibleVerseDetector.bookByUsfm("JHN")!!
        val psalm = BibleVerseDetector.bookByUsfm("PSA")!!

        // User A writes bookmark, highlight, and note
        BibleVerseRepository.setActiveUserScope(context, "user_alpha")
        BibleVerseRepository.toggleSavedVerseByCode(context, john, 3, 16, "Alpha verse", "BM", "Yohanes")
        BibleVerseRepository.setVerseHighlightByColorCode(context, john, 3, 16, "Alpha verse", "BM", "Yohanes", "YELLOW")
        BibleVerseRepository.saveVerseNoteByCode(context, john, 3, 16, "Alpha verse", "BM", "Yohanes", "Alpha private note")

        assertEquals(1, BibleVerseRepository.getSavedVerses(context).size)
        assertEquals(1, BibleVerseRepository.getHighlights(context).size)
        assertEquals(1, BibleVerseRepository.getNotes(context).size)

        // Switching to User B sees empty storage and never leaks User A's items
        BibleVerseRepository.setActiveUserScope(context, "user_beta")
        assertTrue(BibleVerseRepository.getSavedVerses(context).isEmpty())
        assertTrue(BibleVerseRepository.getHighlights(context).isEmpty())
        assertTrue(BibleVerseRepository.getNotes(context).isEmpty())

        BibleVerseRepository.saveVerseNoteByCode(context, psalm, 23, 1, "Beta verse", "TB", "Mazmur", "Beta private note")
        assertEquals(1, BibleVerseRepository.getNotes(context).size)
        assertEquals("Beta private note", BibleVerseRepository.getNotes(context).first().noteText)

        // Switching back to User A still sees only User A's data
        BibleVerseRepository.setActiveUserScope(context, "user_alpha")
        assertEquals(1, BibleVerseRepository.getNotes(context).size)
        assertEquals("Alpha private note", BibleVerseRepository.getNotes(context).first().noteText)
    }
}
