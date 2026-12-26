package com.example

import com.example.data.BibleStrongsRepository
import com.example.data.StrongsDefinition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BibleStrongsTest {

    @Test
    fun normalizeStrongsNumber_validatesPrefixPaddingAndBounds() {
        assertEquals("G26", BibleStrongsRepository.normalizeStrongsNumber("g0026"))
        assertEquals("H7225", BibleStrongsRepository.normalizeStrongsNumber(" H 7225 "))
        assertEquals("H8674", BibleStrongsRepository.normalizeStrongsNumber("H8674"))
        assertEquals("G5624", BibleStrongsRepository.normalizeStrongsNumber("G5624"))

        assertNull(BibleStrongsRepository.normalizeStrongsNumber("H0"))
        assertNull(BibleStrongsRepository.normalizeStrongsNumber("G0"))
        assertNull(BibleStrongsRepository.normalizeStrongsNumber("H8675"))
        assertNull(BibleStrongsRepository.normalizeStrongsNumber("G5625"))
        assertNull(BibleStrongsRepository.normalizeStrongsNumber("X123"))
        assertNull(BibleStrongsRepository.normalizeStrongsNumber("love"))
    }

    @Test
    fun isOldTestament_splits39OldAnd27NewTestamentBooks() {
        assertTrue(BibleStrongsRepository.isOldTestament("GEN"))
        assertTrue(BibleStrongsRepository.isOldTestament("mal"))
        assertTrue(BibleStrongsRepository.isOldTestament("PSA"))
        assertFalse(BibleStrongsRepository.isOldTestament("MAT"))
        assertFalse(BibleStrongsRepository.isOldTestament("JHN"))
        assertFalse(BibleStrongsRepository.isOldTestament("REV"))
    }

    @Test
    fun parseBdbtJsonResponse_cleansHtmlAndMapsFields() {
        val raw = """
            [
              {
                "topic": "G0026",
                "lexeme": "ἀγάπη",
                "transliteration": "agapē",
                "pronunciation": "ag-ah'-pay",
                "short_definition": "love, goodwill",
                "definition": "<b>ἀγάπη</b><br>1) brotherly love, affection, good will&nbsp;&amp;&nbsp;benevolence.<br>2) the love of God."
              }
            ]
        """.trimIndent()

        val defs = BibleStrongsRepository.parseBdbtJsonResponse(raw)
        assertEquals(1, defs.size)
        val d = defs.first()
        assertEquals("G26", d.strongsNumber)
        assertEquals("ἀγάπη", d.lexeme)
        assertEquals("agapē", d.transliteration)
        assertEquals("ag-ah'-pay", d.pronunciation)
        assertEquals("love, goodwill", d.shortDefinition)
        assertEquals(StrongsDefinition.SOURCE_BDBT, d.source)
        assertTrue(d.definitionText.contains("brotherly love, affection, good will & benevolence."))
        assertTrue(d.definitionText.contains("\n"))
        assertFalse(d.definitionText.contains("<b>"))
    }

    @Test
    fun parseVerseStrongsJson_enforcesTestamentPrefixAndDeduplicates() {
        val raw = """
            {
              "words": [
                {"strongs": "G2316", "sourceWord": "God", "lemma": "θεός", "transliteration": "theos", "pronunciation": "theh'-os", "gloss": "God", "pos": "Noun"},
                {"strongs": "G0025", "sourceWord": "loved", "lemma": "ἀγαπάω", "transliteration": "agapaō", "pronunciation": "ag-ap-ah'-o", "gloss": "to love", "pos": "Verb"},
                {"strongs": "G25", "sourceWord": "loved", "lemma": "ἀγαπάω", "transliteration": "agapaō", "pronunciation": "ag-ap-ah'-o", "gloss": "to love", "pos": "Verb"},
                {"strongs": "H430", "sourceWord": "Elohim", "lemma": "אֱלֹהִים", "transliteration": "elohim", "pronunciation": "", "gloss": "God", "pos": "Noun"},
                {"strongs": "G9999", "sourceWord": "bad", "lemma": "bad", "transliteration": "bad", "pronunciation": "", "gloss": "bad", "pos": "Noun"}
              ]
            }
        """.trimIndent()

        val ntEntries = BibleStrongsRepository.parseVerseStrongsJson(raw, isOldTestament = false)
        assertEquals(listOf("G2316", "G25"), ntEntries.map { it.strongsNumber })

        val otEntries = BibleStrongsRepository.parseVerseStrongsJson(raw, isOldTestament = true)
        assertEquals(listOf("H430"), otEntries.map { it.strongsNumber })
    }
}
