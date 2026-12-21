package com.example

import com.example.data.BibleTranslation
import com.example.data.BibleVerseDetector
import com.example.data.BibleVerseRepository
import com.example.data.DetectedBibleVerseMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BibleVerseDetectorTest {

    @Test
    fun `bdk translation 172 metadata and bible com url resolve accurately`() {
        val bdk = BibleTranslation.BDK
        assertEquals(172, bdk.versionId)
        assertEquals("BDK", bdk.code)
        assertEquals("Buuk Do Kinorohingan", bdk.displayName)
        assertEquals("https://www.bible.com/bible/172", bdk.baseUrl)
        assertEquals("Buuk Do Kinorohingan (BDK) • bible.com/172", bdk.bibleComLabel)
        assertEquals(bdk, BibleTranslation.fromCode("BDK"))
        assertEquals(bdk, BibleTranslation.fromCode(" bdk "))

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
        assertEquals(
            "https://www.bible.com/bible/172/JHN.3.16.BDK",
            BibleVerseRepository.bibleComUrlForMatch(match, bdk)
        )
    }

    @Test
    fun contextualAyat_afterMultiDigitExplicitReference_preservesFullChapter() {
        val text =
            "Yesus berfirman kepada murid-murid-Nya, \"Jika kamu mengasihi-Ku, kamu akan mematuhi " +
                "perintah-perintah-Ku\" (Yohanes 14:15). Dia menambah, \"Aku akan memohon kepada Bapa " +
                "dan Bapa akan mengurniaimu Penolong yang akan menyertaimu selama-lamanya. Penolong " +
                "itu Roh Kebenaran\" (ayat 16-17). Roh Tuhan \"tetap di dalam [kita] dan akan ada di " +
                "dalam diri [kita]\" (ayat 17), untuk menolong kita melayani-Nya."

        val matches = BibleVerseDetector.extractDetectedBibleVerses(text)

        assertEquals(listOf("John 14:15", "John 14:16-17", "John 14:17"), matches.map { it.canonicalEnglishRef })
        assertEquals(listOf("Yohanes 14:15", "Yohanes 14:16-17", "Yohanes 14:17"), matches.map { it.canonicalMalayRef })
    }

    @Test
    fun contextualAyat_usingPriorParagraphHint_preservesMultiDigitChapter() {
        val priorParagraph = "Baca: Yohanes 14:15\n\"Jika kamu mengasihi-Ku...\" (Yohanes 14:15)."
        val nextParagraph = "Penolong itu Roh Kebenaran (ayat 16-17) dan tinggal bersama kita (ayat 17)."

        val matches = BibleVerseDetector.extractDetectedBibleVerses(
            text = nextParagraph,
            bibleContextHint = priorParagraph
        )

        assertEquals(listOf("John 14:16-17", "John 14:17"), matches.map { it.canonicalEnglishRef })
    }

    @Test
    fun numberedBookAndThreeDigitChapter_doNotBacktrack() {
        val text = "Dalam 1 Yohanes 2:15 kita diingatkan (ayat 16). Mazmur 119:105 menjadi pelita (ayat 106-112)."

        val matches = BibleVerseDetector.extractDetectedBibleVerses(text)

        assertEquals(
            listOf("1 John 2:15", "1 John 2:16", "Psalms 119:105", "Psalms 119:106-112"),
            matches.map { it.canonicalEnglishRef }
        )
    }

    @Test
    fun yearFollowingBookName_doesNotTriggerFalseChapterContext() {
        val text = "Dalam Yohanes 14:15 Yesus mengajar. Pada persidangan Yohanes 2026 kita berkumpul (ayat 17)."

        val matches = BibleVerseDetector.extractDetectedBibleVerses(text)

        assertEquals(listOf("John 14:15", "John 14:17"), matches.map { it.canonicalEnglishRef })
    }

    @Test
    fun contextualChapterSwitch_updatesSubsequentAyatChapter() {
        val text = "Mula-mula Yohanes 14:15, kemudian (16:13), dan seterusnya (ayat 14)."

        val matches = BibleVerseDetector.extractDetectedBibleVerses(text)

        assertEquals(listOf("John 14:15", "John 16:13", "John 16:14"), matches.map { it.canonicalEnglishRef })
        assertTrue(matches.all { it.usfmBook == "JHN" })
    }

    @Test
    fun bookFollowedByMultiReferenceParenWithBaca_andFollowUpParen_resolvesAll() {
        val text =
            "kata-kata Yeremia (8:12; baca 10:17) untuk menegaskan bahawa melalui penyelamatan " +
                "Yesus, Imam Besar perjanjian baru (baca 8:1, 6, 13), penebusan yang sempurna telah tersedia."

        val matches = BibleVerseDetector.extractDetectedBibleVerses(text)

        assertEquals(
            listOf("Jeremiah 8:12", "Jeremiah 10:17", "Jeremiah 8:1,6,13"),
            matches.map { it.canonicalEnglishRef }
        )
        assertEquals(
            listOf("Yeremia 8:12", "Yeremia 10:17", "Yeremia 8:1, 6, 13"),
            matches.map { it.canonicalMalayRef }
        )
    }

    @Test
    fun bookParenContext_acrossParagraphs_andMixedExplicitInsideParen() {
        val prior = "Firman melalui Yeremia (8:12; baca 10:17)."
        val followUp = "Lihat penggenapannya (baca 8:1, 6, 13) dan juga (Yeremia 31:31; 33:3)."

        val matches = BibleVerseDetector.extractDetectedBibleVerses(
            text = followUp,
            bibleContextHint = prior
        )

        assertEquals(
            listOf("Jeremiah 8:1,6,13", "Jeremiah 31:31", "Jeremiah 33:3"),
            matches.map { it.canonicalEnglishRef }
        )
    }

    @Test
    fun commaSeparatedChaptersAndClockTimeExclusions_workAccurately() {
        val text = "Baca Yeremia (8:12, 10:17) tetapi ibadah bermula (pukul 8:30 malam) dan (9:00 AM)."

        val matches = BibleVerseDetector.extractDetectedBibleVerses(text)

        assertEquals(
            listOf("Jeremiah 8:12", "Jeremiah 10:17"),
            matches.map { it.canonicalEnglishRef }
        )
    }

    @Test
    fun malayConnectorDan_doesNotTriggerFalseDanielMatch() {
        val text = "Renungan diambil daripada Yohanes 3:16 dan 4:10 serta Yeremia 8:12 dan (10:17)."

        val matches = BibleVerseDetector.extractDetectedBibleVerses(text)

        assertEquals(
            listOf("John 3:16", "John 4:10", "Jeremiah 8:12", "Jeremiah 10:17"),
            matches.map { it.canonicalEnglishRef }
        )
    }

    @Test
    fun chainedChapterVerse_andWrappedParenAndProseAyat_resolveAccurately() {
        val text =
            "Bacaan Yohanes 14:15; 15:1-5 serta Yohanes 14 ayat 16-17.\n" +
                "Juga rujuk ay. 18 dan vv. 19-20.\n" +
                "Firman Yeremia (8:12; baca 10:17) disambung (baca 8:1, 6,\n13).\n" +
                "Tambahan: Mzm 23:1-3, KPR 2:38 dan Yudas 24-25."

        val matches = BibleVerseDetector.extractDetectedBibleVerses(text)

        assertEquals(
            listOf(
                "John 14:15",
                "John 15:1-5",
                "John 14:16-17",
                "John 14:18",
                "John 14:19-20",
                "Jeremiah 8:12",
                "Jeremiah 10:17",
                "Jeremiah 8:1,6,13",
                "Psalms 23:1-3",
                "Acts 2:38",
                "Jude 1:24-25"
            ),
            matches.map { it.canonicalEnglishRef }
        )
    }

    @Test
    fun referenceForTranslation_followsBibleTranslationInsteadOfAppLanguage() {
        val johnMatches = BibleVerseDetector.extractDetectedBibleVerses("Baca John 1:1 dan Mazmur 23:1 serta Wahyu 21:4.")
        assertEquals(3, johnMatches.size)

        val john = johnMatches[0]
        assertEquals("Yohanes 1:1", john.referenceForTranslation(BibleTranslation.BM))
        assertEquals("Yohanes 1:1", john.referenceForTranslation(BibleTranslation.TB))
        assertEquals("Yohanis 1:1", john.referenceForTranslation(BibleTranslation.BDK))
        assertEquals("John 1:1", john.referenceForTranslation(BibleTranslation.NIV))
        assertEquals("John 1:1", john.referenceForTranslation(BibleTranslation.NLT))
        assertEquals("John 1:1", john.referenceForTranslation(BibleTranslation.NKJV))

        val psalm = johnMatches[1]
        assertEquals("Mazmur 23:1", psalm.referenceForTranslation(BibleTranslation.BM))
        assertEquals("Sinding 23:1", psalm.referenceForTranslation(BibleTranslation.BDK))
        assertEquals("Psalms 23:1", psalm.referenceForTranslation(BibleTranslation.NIV))

        val rev = johnMatches[2]
        assertEquals("Wahyu 21:4", rev.referenceForTranslation(BibleTranslation.TB))
        assertEquals("Pinointalang 21:4", rev.referenceForTranslation(BibleTranslation.BDK))
        assertEquals("Revelation 21:4", rev.referenceForTranslation(BibleTranslation.NKJV))

        // Manually constructed match (canonicalDusunRef defaults to canonicalMalayRef) still formats BDK via USFM
        val manualMatch = DetectedBibleVerseMatch(
            start = 0,
            endExclusive = 8,
            displayText = "John 1:1",
            canonicalEnglishRef = "John 1:1",
            canonicalMalayRef = "Yohanes 1:1",
            usfmBook = "JHN",
            chapter = 1,
            verseSpec = "1"
        )
        assertEquals("Yohanis 1:1", manualMatch.referenceForTranslation(BibleTranslation.BDK))
        assertEquals("Yohanes 1:1", manualMatch.referenceForTranslation(BibleTranslation.BM))
        assertEquals("John 1:1", manualMatch.referenceForTranslation(BibleTranslation.NIV))
    }

    @Test
    fun dusunBookNames_areDetectedAndFormattedAccurately() {
        val text = "Basao Yohanis 1:1, Sinding 23:1 om Pinointalang 21:4."
        val matches = BibleVerseDetector.extractDetectedBibleVerses(text)

        assertEquals(listOf("John 1:1", "Psalms 23:1", "Revelation 21:4"), matches.map { it.canonicalEnglishRef })
        assertEquals(
            listOf("Yohanis 1:1", "Sinding 23:1", "Pinointalang 21:4"),
            matches.map { it.referenceForTranslation(BibleTranslation.BDK) }
        )
        assertEquals(
            listOf("Yohanes 1:1", "Mazmur 23:1", "Wahyu 21:4"),
            matches.map { it.referenceForTranslation(BibleTranslation.BM) }
        )
    }
}

