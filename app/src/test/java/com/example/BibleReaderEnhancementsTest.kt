package com.example

import com.example.data.BibleCanonNavigator
import com.example.data.BibleCrossReference
import com.example.data.BibleCrossReferenceRepository
import com.example.data.BibleVerseDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BibleReaderEnhancementsTest {

    @Test
    fun canonNavigator_covers1189ChaptersAcross66BooksWithRoundTripIntegrity() {
        assertEquals(66, BibleVerseDetector.allBooks.size)
        assertEquals(1189, BibleCanonNavigator.totalChapters)

        assertEquals(0, BibleCanonNavigator.pageIndexFor("GEN", 1))
        assertEquals(1188, BibleCanonNavigator.pageIndexFor("REV", 22))

        val (firstBook, firstCh) = BibleCanonNavigator.passageForPage(0)
        assertEquals("GEN", firstBook.usfmCode)
        assertEquals(1, firstCh)

        val (lastBook, lastCh) = BibleCanonNavigator.passageForPage(1188)
        assertEquals("REV", lastBook.usfmCode)
        assertEquals(22, lastCh)

        // Seamless round-trip for every single chapter in the 66-book canon
        for (page in 0 until BibleCanonNavigator.totalChapters) {
            val (book, ch) = BibleCanonNavigator.passageForPage(page)
            assertEquals("Mismatch at page $page (${book.usfmCode} $ch)", page, BibleCanonNavigator.pageIndexFor(book.usfmCode, ch))
        }
    }

    @Test
    fun canonNavigator_swipesAcrossBookBoundariesAndClampsEnds() {
        val john21 = BibleCanonNavigator.pageIndexFor("JHN", 21)
        val acts1 = BibleCanonNavigator.pageIndexForDelta(john21, +1)
        val (nextBook, nextCh) = BibleCanonNavigator.passageForPage(acts1)
        assertEquals("ACT", nextBook.usfmCode)
        assertEquals(1, nextCh)

        val john1 = BibleCanonNavigator.pageIndexFor("JHN", 1)
        val luke24 = BibleCanonNavigator.pageIndexForDelta(john1, -1)
        val (prevBook, prevCh) = BibleCanonNavigator.passageForPage(luke24)
        assertEquals("LUK", prevBook.usfmCode)
        assertEquals(24, prevCh)

        assertEquals(0, BibleCanonNavigator.pageIndexForDelta(0, -5))
        assertEquals(1188, BibleCanonNavigator.pageIndexForDelta(1188, +5))
    }

    @Test
    fun crossRefJsonParser_validatesCanonBoundsFiltersSelfAndDeduplicates() {
        val raw = """
            ```json
            [
              {"usfm": "JHN", "chapter": 3, "verse": "16", "theme": "Self"},
              {"usfm": "ROM", "chapter": 5, "verse": "8", "theme": "Love"},
              {"usfm": "rom", "chapter": 5, "verse": "8", "theme": "Duplicate"},
              {"usfm": "FAKE", "chapter": 1, "verse": "1", "theme": "BadBook"},
              {"usfm": "GEN", "chapter": 999, "verse": "1", "theme": "BadChapter"},
              {"usfm": "1JN", "chapter": 4, "verse": "9–10", "theme": "Parallel"}
            ]
            ```
        """.trimIndent()

        val parsed = BibleCrossReferenceRepository.parseCrossRefJsonArray(
            rawJson = raw,
            sourceUsfm = "JHN",
            sourceChapter = 3,
            sourceVerse = 16
        )

        assertEquals(2, parsed.size)
        assertEquals("ROM", parsed[0].usfmBook)
        assertEquals(5, parsed[0].chapter)
        assertEquals("8", parsed[0].verseSpec)
        assertEquals("Love", parsed[0].themeLabel)
        assertEquals(BibleCrossReference.SOURCE_TSK, parsed[0].source)

        assertEquals("1JN", parsed[1].usfmBook)
        assertEquals(4, parsed[1].chapter)
        assertEquals("9-10", parsed[1].verseSpec)
        assertEquals(9, parsed[1].targetVerseNumber)
    }

    @Test
    fun inlineBibleComHtmlParser_extractsCrossRefsPerVerseAndSkipsSelf() {
        val html = """
            <div class="chapter">
              <span class="verse" data-usfm="JHN.3.16">
                <span class="label">16</span>
                <span class="note x"><span class="label">#</span><span class="xt">John 3:16; Rom 5:8; 1 John 4:9-10</span></span>
                <span class="content">For God so loved the world...</span>
              </span>
              <span class="verse" data-usfm="JHN.3.17">
                <span class="label">17</span>
                <span class="rq">Luke 19:10</span>
                <span class="content">For God did not send his Son...</span>
              </span>
            </div>
        """.trimIndent()

        val map = BibleCrossReferenceRepository.extractInlineCrossRefsFromHtml(
            html = html,
            usfmBook = "JHN",
            chapter = 3
        )

        assertTrue(map.containsKey(16))
        val v16Refs = map[16].orEmpty()
        assertEquals(listOf("ROM", "1JN"), v16Refs.map { it.usfmBook })
        assertEquals(listOf("8", "9-10"), v16Refs.map { it.verseSpec })
        assertTrue(v16Refs.all { it.source == BibleCrossReference.SOURCE_BIBLE_COM })

        assertTrue(map.containsKey(17))
        val v17Refs = map[17].orEmpty()
        assertEquals(listOf("LUK"), v17Refs.map { it.usfmBook })
        assertEquals(19, v17Refs.first().chapter)
        assertEquals("10", v17Refs.first().verseSpec)
    }
}
