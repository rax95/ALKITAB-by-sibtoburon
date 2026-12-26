package com.example.data

import java.util.Locale

data class BibleNavigationHistoryEntry(
    val usfmBook: String,
    val chapter: Int,
    val verseNumber: Int,
    val label: String
)

/**
 * Maps every (book, chapter) across the 66-book canon linearly to pager indices 0..1188,
 * enabling seamless left/right horizontal chapter swiping across book boundaries.
 */
object BibleCanonNavigator {

    private val books: List<BibleBookEntry> = BibleVerseDetector.allBooks

    private val startOffsets: IntArray
    private val chapterCounts: IntArray
    private val indexByUsfm: Map<String, Int>

    val totalChapters: Int

    init {
        startOffsets = IntArray(books.size)
        chapterCounts = IntArray(books.size)
        val map = HashMap<String, Int>(books.size * 2)
        var running = 0
        for (i in books.indices) {
            val book = books[i]
            val count = BibleVerseDetector.chapterCountFor(book.usfmCode).coerceAtLeast(1)
            startOffsets[i] = running
            chapterCounts[i] = count
            map[book.usfmCode.uppercase(Locale.ROOT)] = i
            running += count
        }
        indexByUsfm = map
        totalChapters = running
    }

    fun pageIndexFor(usfmBook: String, chapter: Int): Int {
        val bookIdx = indexByUsfm[usfmBook.trim().uppercase(Locale.ROOT)] ?: return 0
        val maxCh = chapterCounts[bookIdx]
        val safeCh = chapter.coerceIn(1, maxCh)
        return startOffsets[bookIdx] + (safeCh - 1)
    }

    fun passageForPage(pageIndex: Int): Pair<BibleBookEntry, Int> {
        val clamped = pageIndex.coerceIn(0, (totalChapters - 1).coerceAtLeast(0))
        var low = 0
        var high = books.lastIndex
        while (low <= high) {
            val mid = (low + high) ushr 1
            val start = startOffsets[mid]
            val end = start + chapterCounts[mid] - 1
            when {
                clamped < start -> high = mid - 1
                clamped > end -> low = mid + 1
                else -> return books[mid] to (clamped - start + 1)
            }
        }
        return books.first() to 1
    }

    fun pageIndexForDelta(currentPage: Int, delta: Int): Int =
        (currentPage + delta).coerceIn(0, (totalChapters - 1).coerceAtLeast(0))

    fun bookIndexFor(usfmBook: String): Int =
        indexByUsfm[usfmBook.trim().uppercase(Locale.ROOT)] ?: 0
}
