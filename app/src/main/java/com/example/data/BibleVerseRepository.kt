package com.example.data

import android.content.Context
import androidx.core.content.edit
import androidx.core.text.HtmlCompat
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.AppLanguageManager
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

sealed interface BibleVerseFetchResult {
    data class Success(
        val reference: String,
        val text: String,
        val translationLabel: String,
        val sourceUrl: String = ""
    ) : BibleVerseFetchResult

    data class Error(
        val reference: String,
        val message: String
    ) : BibleVerseFetchResult
}

sealed interface BibleChapterFetchResult {
    data class Success(
        val book: BibleBookEntry,
        val chapter: Int,
        val referenceLabel: String,
        val verses: List<Pair<Int, String>>,
        val translationLabel: String,
        val sourceUrl: String
    ) : BibleChapterFetchResult

    data class Error(
        val referenceLabel: String,
        val message: String,
        val sourceUrl: String
    ) : BibleChapterFetchResult
}

data class SavedBibleVerse(
    val id: String,
    val usfmBook: String,
    val chapter: Int,
    val verseNumber: Int,
    val reference: String,
    val text: String,
    val translationCode: String,
    val savedAtMillis: Long
)

enum class BibleHighlightColor(
    val code: String,
    val labelMs: String,
    val labelEn: String
) {
    YELLOW("YELLOW", "Kuning", "Yellow"),
    GREEN("GREEN", "Hijau", "Green"),
    BLUE("BLUE", "Biru", "Blue"),
    PINK("PINK", "Merah Jambu", "Pink"),
    ORANGE("ORANGE", "Oren", "Orange"),
    PURPLE("PURPLE", "Ungu", "Purple");

    companion object {
        private val HEX_COLOR_REGEX = Regex("^#[0-9A-F]{6}$")

        fun fromCode(code: String?): BibleHighlightColor? {
            val clean = code?.trim()?.uppercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.code == clean }
        }

        fun normalizeColorCode(raw: String?): String? {
            val clean = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
            if (clean.isEmpty()) return null
            if (entries.any { it.code == clean }) return clean
            if (HEX_COLOR_REGEX.matches(clean)) return clean
            return null
        }
    }
}

data class BibleVerseHighlight(
    val id: String,
    val usfmBook: String,
    val chapter: Int,
    val verseNumber: Int,
    val reference: String,
    val text: String,
    val translationCode: String,
    val colorCode: String,
    val updatedAtMillis: Long
) {
    val color: BibleHighlightColor
        get() = BibleHighlightColor.fromCode(colorCode) ?: BibleHighlightColor.YELLOW
}

data class BibleVerseNote(
    val id: String,
    val usfmBook: String,
    val chapter: Int,
    val verseNumber: Int,
    val reference: String,
    val text: String,
    val translationCode: String,
    val noteText: String,
    val updatedAtMillis: Long
)

enum class BibleTranslation(
    val versionId: Int,
    val code: String,
    val displayName: String,
    val languageLabel: String,
    val aiDescription: String,
    val acceptLanguageHeader: String
) {
    BM(
        versionId = 402,
        code = "BM",
        displayName = "Alkitab Berita Baik",
        languageLabel = "Bahasa Melayu",
        aiDescription = "Alkitab Berita Baik (BM — Bahasa Melayu)",
        acceptLanguageHeader = "ms-MY,ms;q=0.9,en-US;q=0.8,en;q=0.7"
    ),
    TB(
        versionId = 306,
        code = "TB",
        displayName = "Alkitab Terjemahan Baru",
        languageLabel = "Bahasa Indonesia",
        aiDescription = "Alkitab Terjemahan Baru (TB — Bahasa Indonesia, LAI)",
        acceptLanguageHeader = "id-ID,id;q=0.9,ms-MY;q=0.8,en-US;q=0.7"
    ),
    BDK(
        versionId = 172,
        code = "BDK",
        displayName = "Buuk Do Kinorohingan",
        languageLabel = "Boros Dusun",
        aiDescription = "Buuk Do Kinorohingan (BDK — Boros Dusun / Kadazandusun, bible.com version 172)",
        acceptLanguageHeader = "ms-MY,ms;q=0.9,en-US;q=0.8,en;q=0.7"
    ),
    NIV(
        versionId = 111,
        code = "NIV",
        displayName = "New International Version",
        languageLabel = "English",
        aiDescription = "New International Version (NIV — English)",
        acceptLanguageHeader = "en-US,en;q=0.9"
    ),
    NLT(
        versionId = 116,
        code = "NLT",
        displayName = "New Living Translation",
        languageLabel = "English",
        aiDescription = "New Living Translation (NLT — English)",
        acceptLanguageHeader = "en-US,en;q=0.9"
    ),
    NKJV(
        versionId = 114,
        code = "NKJV",
        displayName = "New King James Version",
        languageLabel = "English",
        aiDescription = "New King James Version (NKJV — English)",
        acceptLanguageHeader = "en-US,en;q=0.9"
    );

    val baseUrl: String
        get() = "https://www.bible.com/bible/$versionId"

    val bibleComLabel: String
        get() = "$displayName ($code) • bible.com/$versionId"

    val fallbackLabel: String
        get() = "$displayName ($code)"

    companion object {
        val DEFAULT: BibleTranslation = BM

        fun fromCode(code: String?): BibleTranslation {
            val clean = code?.trim().orEmpty()
            return entries.firstOrNull { it.code.equals(clean, ignoreCase = true) } ?: DEFAULT
        }
    }
}

object BibleVerseRepository {

    const val BIBLE_COM_VERSION_ID = 402
    const val BIBLE_COM_BASE_URL = "https://www.bible.com/bible/$BIBLE_COM_VERSION_ID"

    private const val PREFS_NAME = "bible_verse_cache_v5"
    private const val PREFS_SETTINGS_NAME = "bible_verse_settings_v1"
    private const val PREFS_CHAPTER_CACHE_NAME = "bible_chapter_cache_v1"
    private const val PREFS_BOOKMARKS_NAME = "bible_bookmarks_v1"
    private const val PREFS_HIGHLIGHTS_NAME = "bible_highlights_v1"
    private const val PREFS_NOTES_NAME = "bible_notes_v1"
    private const val KEY_SELECTED_TRANSLATION = "selected_translation_code"
    private const val KEY_LAST_BOOK_USFM = "last_read_book_usfm"
    private const val KEY_LAST_CHAPTER = "last_read_chapter"
    private const val KEY_LEGACY_OWNER_UID = "legacy_bible_data_owner_uid"
    private const val KEY_CHAPTERS_MAP = "chapters_by_key_json"
    private const val KEY_SAVED_VERSES = "saved_verses_json"
    private const val KEY_HIGHLIGHTED_VERSES = "highlighted_verses_json"
    private const val KEY_RECENT_HIGHLIGHT_COLORS = "recent_highlight_colors_json"
    private const val KEY_VERSE_NOTES = "verse_notes_json"
    private const val KEY_VERSES_MAP = "verses_by_key_json"
    private const val MAX_CACHED_VERSES = 160
    private const val MAX_CACHED_CHAPTERS = 32
    private const val MAX_PERSISTED_CHAPTERS = 20
    internal const val MAX_SAVED_VERSES = 120
    internal const val MAX_HIGHLIGHTED_VERSES = 300
    internal const val MAX_RECENT_HIGHLIGHT_COLORS = 7
    internal const val MAX_VERSE_NOTES = 300
    internal const val MAX_NOTE_TEXT_CHARS = 4000
    private const val MAX_VERSES_PER_LOOKUP = 40
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val AI_TIMEOUT_MS = 15_000L
    private const val CHAPTER_AI_TIMEOUT_MS = 25_000L

    private val lock = Any()
    private val memoryCache = LinkedHashMap<String, BibleVerseFetchResult.Success>(64, 0.75f, true)
    private val chapterMemoryCache = LinkedHashMap<String, Map<Int, String>>(24, 0.75f, true)

    @Volatile
    private var activeUserScope: String? = null

    private fun sanitizeScopeUid(uid: String?): String? {
        val clean = uid?.trim()?.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")?.take(80)
        return clean?.takeIf { it.isNotBlank() }
    }

    /**
     * Scopes local bookmarks, highlights, and notes per signed-in Google account so switching
     * accounts on the same device never leaks one user's data into another user's cloud sync.
     * The first signed-in user on an upgraded device inherits legacy unscoped local data once.
     */
    fun setActiveUserScope(context: Context?, uid: String?) {
        val cleanUid = sanitizeScopeUid(uid)
        synchronized(lock) {
            activeUserScope = cleanUid
            if (cleanUid != null && context != null) {
                val appCtx = context.applicationContext ?: context
                val settings = appCtx.getSharedPreferences(PREFS_SETTINGS_NAME, Context.MODE_PRIVATE)
                val legacyOwner = settings.getString(KEY_LEGACY_OWNER_UID, null)
                if (legacyOwner.isNullOrBlank()) {
                    val legacyBm = appCtx.getSharedPreferences(PREFS_BOOKMARKS_NAME, Context.MODE_PRIVATE)
                    val legacyHl = appCtx.getSharedPreferences(PREFS_HIGHLIGHTS_NAME, Context.MODE_PRIVATE)
                    val bmRaw = legacyBm.getString(KEY_SAVED_VERSES, null)
                    val hlRaw = legacyHl.getString(KEY_HIGHLIGHTED_VERSES, null)
                    val userBm = appCtx.getSharedPreferences("${PREFS_BOOKMARKS_NAME}_$cleanUid", Context.MODE_PRIVATE)
                    val userHl = appCtx.getSharedPreferences("${PREFS_HIGHLIGHTS_NAME}_$cleanUid", Context.MODE_PRIVATE)
                    if (!bmRaw.isNullOrBlank() && userBm.getString(KEY_SAVED_VERSES, null).isNullOrBlank()) {
                        userBm.edit { putString(KEY_SAVED_VERSES, bmRaw) }
                    }
                    if (!hlRaw.isNullOrBlank() && userHl.getString(KEY_HIGHLIGHTED_VERSES, null).isNullOrBlank()) {
                        userHl.edit { putString(KEY_HIGHLIGHTED_VERSES, hlRaw) }
                    }
                    settings.edit { putString(KEY_LEGACY_OWNER_UID, cleanUid) }
                }
            }
        }
    }

    private fun bookmarksPrefsName(uidOverride: String? = null): String {
        val scope = sanitizeScopeUid(uidOverride) ?: activeUserScope
        return if (scope != null) "${PREFS_BOOKMARKS_NAME}_$scope" else PREFS_BOOKMARKS_NAME
    }

    private fun highlightsPrefsName(uidOverride: String? = null): String {
        val scope = sanitizeScopeUid(uidOverride) ?: activeUserScope
        return if (scope != null) "${PREFS_HIGHLIGHTS_NAME}_$scope" else PREFS_HIGHLIGHTS_NAME
    }

    private fun notesPrefsName(uidOverride: String? = null): String {
        val scope = sanitizeScopeUid(uidOverride) ?: activeUserScope
        return if (scope != null) "${PREFS_NOTES_NAME}_$scope" else PREFS_NOTES_NAME
    }

    @Volatile
    private var translationLoaded = false
    private val _selectedTranslation = MutableStateFlow(BibleTranslation.DEFAULT)
    val selectedTranslation: StateFlow<BibleTranslation> = _selectedTranslation.asStateFlow()

    fun ensureTranslationLoaded(context: Context): BibleTranslation {
        if (translationLoaded) return _selectedTranslation.value
        synchronized(lock) {
            if (!translationLoaded) {
                val prefs = (context.applicationContext ?: context)
                    .getSharedPreferences(PREFS_SETTINGS_NAME, Context.MODE_PRIVATE)
                val saved = BibleTranslation.fromCode(prefs.getString(KEY_SELECTED_TRANSLATION, null))
                _selectedTranslation.value = saved
                translationLoaded = true
            }
            return _selectedTranslation.value
        }
    }

    fun setSelectedTranslation(context: Context, translation: BibleTranslation) {
        synchronized(lock) {
            translationLoaded = true
            _selectedTranslation.value = translation
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(PREFS_SETTINGS_NAME, Context.MODE_PRIVATE)
            prefs.edit {
                putString(KEY_SELECTED_TRANSLATION, translation.code)
            }
        }
    }

    private val NEXT_DATA_REGEX = Regex(
        """<script\b[^>]*\bid\s*=\s*["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private val DATA_USFM_TAG_REGEX = Regex(
        """<([a-zA-Z0-9]+)\b([^>]*\bdata-usfm\s*=\s*["']([^"']+)["'][^>]*)>""",
        RegexOption.IGNORE_CASE
    )

    private val EXCLUDED_INNER_TAG_REGEX = Regex(
        """<([a-zA-Z0-9]+)\b([^>]*\bclass\s*=\s*["']([^"']*)["'][^>]*)>""",
        RegexOption.IGNORE_CASE
    )

    private val EXCLUDED_CLASS_TOKEN_REGEX = Regex(
        """(?:^|[\s_])(label|note|footnote|crossref|rq|f|fr|ft|fq|fv|x|xo|xt)(?:$|[\s_])""",
        RegexOption.IGNORE_CASE
    )

    private val aiSystemInstruction by lazy {
        content {
            text(
                """
                You are a precise Scripture lookup service.
                When given a Bible verse reference and a target translation:
                - Output ONLY the exact passage text from the exact target translation requested by the user. Do NOT substitute a different translation or language.
                - If multiple verses are requested, prefix each verse number in brackets like [9] ... [11] ...
                - Do NOT include commentary, greetings, devotionals, markdown fences, or follow-up questions.
                - If a reference is invalid (book/chapter/verse does not exist in Scripture), output exactly: INVALID_REFERENCE
                """.trimIndent()
            )
        }
    }

    private fun createAiModel(modelName: String, level: ThinkingLevel) = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = aiSystemInstruction
    )

    private val primaryAiModel by lazy {
        createAiModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val fallbackAiModel by lazy {
        createAiModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    fun bibleComUrlForChapter(
        book: BibleBookEntry,
        chapter: Int,
        translation: BibleTranslation = _selectedTranslation.value
    ): String {
        val safeChapter = chapter.coerceIn(1, BibleVerseDetector.chapterCountFor(book.usfmCode))
        return "${translation.baseUrl}/${book.usfmCode}.$safeChapter.${translation.code}"
    }

    fun getLastReadPassage(context: Context): Pair<String, Int> {
        val prefs = (context.applicationContext ?: context)
            .getSharedPreferences(PREFS_SETTINGS_NAME, Context.MODE_PRIVATE)
        val savedUsfm = prefs.getString(KEY_LAST_BOOK_USFM, null)?.trim()?.uppercase(Locale.ROOT)
        val book = BibleVerseDetector.bookByUsfm(savedUsfm) ?: BibleVerseDetector.bookByUsfm("JHN")!!
        val maxChapter = BibleVerseDetector.chapterCountFor(book.usfmCode)
        val chapter = prefs.getInt(KEY_LAST_CHAPTER, if (book.usfmCode == "JHN") 1 else 1).coerceIn(1, maxChapter)
        return book.usfmCode to chapter
    }

    fun saveLastReadPassage(context: Context, usfmCode: String, chapter: Int) {
        val book = BibleVerseDetector.bookByUsfm(usfmCode) ?: return
        val safeChapter = chapter.coerceIn(1, BibleVerseDetector.chapterCountFor(book.usfmCode))
        val prefs = (context.applicationContext ?: context)
            .getSharedPreferences(PREFS_SETTINGS_NAME, Context.MODE_PRIVATE)
        prefs.edit {
            putString(KEY_LAST_BOOK_USFM, book.usfmCode)
            putInt(KEY_LAST_CHAPTER, safeChapter)
        }
    }

    fun getSavedVerses(context: Context, userUid: String? = null): List<SavedBibleVerse> {
        synchronized(lock) {
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(bookmarksPrefsName(userUid), Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_SAVED_VERSES, null) ?: return emptyList()
            val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
            val out = mutableListOf<SavedBibleVerse>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val text = obj.optString("text").trim()
                if (id.isBlank() || text.isBlank()) continue
                out.add(
                    SavedBibleVerse(
                        id = id,
                        usfmBook = obj.optString("usfmBook").trim(),
                        chapter = obj.optInt("chapter", 1).coerceAtLeast(1),
                        verseNumber = obj.optInt("verseNumber", 1).coerceAtLeast(1),
                        reference = obj.optString("reference").trim(),
                        text = text,
                        translationCode = obj.optString("translationCode").ifBlank { BibleTranslation.DEFAULT.code },
                        savedAtMillis = obj.optLong("savedAtMillis", 0L)
                    )
                )
            }
            return out.sortedByDescending { it.savedAtMillis }
        }
    }

    fun toggleSavedVerse(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        verseNumber: Int,
        text: String,
        translation: BibleTranslation
    ): List<SavedBibleVerse> = toggleSavedVerseByCode(
        context = context,
        book = book,
        chapter = chapter,
        verseNumber = verseNumber,
        text = text,
        translationCode = translation.code,
        bookDisplayName = book.displayNameFor(translation)
    )

    fun toggleSavedVerseByCode(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        verseNumber: Int,
        text: String,
        translationCode: String,
        bookDisplayName: String
    ): List<SavedBibleVerse> {
        val cleanCode = translationCode.trim().uppercase(Locale.ROOT).ifBlank { BibleTranslation.DEFAULT.code }
        val id = "$cleanCode|${book.usfmCode}|$chapter|$verseNumber"
        val current = getSavedVerses(context).toMutableList()
        val existingIdx = current.indexOfFirst { it.id == id }
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
        } else {
            current.add(
                0,
                SavedBibleVerse(
                    id = id,
                    usfmBook = book.usfmCode,
                    chapter = chapter,
                    verseNumber = verseNumber,
                    reference = "$bookDisplayName $chapter:$verseNumber",
                    text = text.trim(),
                    translationCode = cleanCode,
                    savedAtMillis = System.currentTimeMillis()
                )
            )
        }
        val trimmed = current.take(MAX_SAVED_VERSES)
        synchronized(lock) {
            val arr = JSONArray()
            trimmed.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("usfmBook", item.usfmBook)
                        put("chapter", item.chapter)
                        put("verseNumber", item.verseNumber)
                        put("reference", item.reference)
                        put("text", item.text)
                        put("translationCode", item.translationCode)
                        put("savedAtMillis", item.savedAtMillis)
                    }
                )
            }
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(bookmarksPrefsName(), Context.MODE_PRIVATE)
            prefs.edit { putString(KEY_SAVED_VERSES, arr.toString()) }
        }
        return trimmed
    }

    fun getHighlights(context: Context, userUid: String? = null): List<BibleVerseHighlight> {
        synchronized(lock) {
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(highlightsPrefsName(userUid), Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_HIGHLIGHTED_VERSES, null) ?: return emptyList()
            val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
            val out = mutableListOf<BibleVerseHighlight>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val text = obj.optString("text").trim()
                val colorCode = BibleHighlightColor.normalizeColorCode(obj.optString("colorCode")) ?: continue
                if (id.isBlank() || text.isBlank()) continue
                out.add(
                    BibleVerseHighlight(
                        id = id,
                        usfmBook = obj.optString("usfmBook").trim(),
                        chapter = obj.optInt("chapter", 1).coerceAtLeast(1),
                        verseNumber = obj.optInt("verseNumber", 1).coerceAtLeast(1),
                        reference = obj.optString("reference").trim(),
                        text = text,
                        translationCode = obj.optString("translationCode").ifBlank { BibleTranslation.DEFAULT.code },
                        colorCode = colorCode,
                        updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
                    )
                )
            }
            return out.sortedByDescending { it.updatedAtMillis }
        }
    }

    fun getRecentHighlightColors(context: Context, userUid: String? = null): List<String> {
        synchronized(lock) {
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(highlightsPrefsName(userUid), Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_RECENT_HIGHLIGHT_COLORS, null) ?: return emptyList()
            val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val normalized = BibleHighlightColor.normalizeColorCode(arr.optString(i)) ?: continue
                if (out.none { it.equals(normalized, ignoreCase = true) }) {
                    out.add(normalized)
                }
                if (out.size >= MAX_RECENT_HIGHLIGHT_COLORS) break
            }
            return out
        }
    }

    fun recordRecentHighlightColor(
        context: Context,
        colorCode: String,
        userUid: String? = null
    ): List<String> {
        val normalized = BibleHighlightColor.normalizeColorCode(colorCode)
            ?: return getRecentHighlightColors(context, userUid)
        synchronized(lock) {
            val current = getRecentHighlightColors(context, userUid)
                .filterNot { it.equals(normalized, ignoreCase = true) }
            val updated = (listOf(normalized) + current).take(MAX_RECENT_HIGHLIGHT_COLORS)
            val arr = JSONArray()
            updated.forEach { arr.put(it) }
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(highlightsPrefsName(userUid), Context.MODE_PRIVATE)
            prefs.edit { putString(KEY_RECENT_HIGHLIGHT_COLORS, arr.toString()) }
            return updated
        }
    }

    fun setVerseHighlight(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        verseNumber: Int,
        text: String,
        translation: BibleTranslation,
        color: BibleHighlightColor?
    ): List<BibleVerseHighlight> = setVerseHighlightByCode(
        context = context,
        book = book,
        chapter = chapter,
        verseNumber = verseNumber,
        text = text,
        translationCode = translation.code,
        bookDisplayName = book.displayNameFor(translation),
        color = color
    )

    fun setVerseHighlightByCode(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        verseNumber: Int,
        text: String,
        translationCode: String,
        bookDisplayName: String,
        color: BibleHighlightColor?
    ): List<BibleVerseHighlight> = setVerseHighlightByColorCode(
        context = context,
        book = book,
        chapter = chapter,
        verseNumber = verseNumber,
        text = text,
        translationCode = translationCode,
        bookDisplayName = bookDisplayName,
        colorCode = color?.code
    )

    fun setVerseHighlightByColorCode(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        verseNumber: Int,
        text: String,
        translationCode: String,
        bookDisplayName: String,
        colorCode: String?
    ): List<BibleVerseHighlight> {
        val cleanCode = translationCode.trim().uppercase(Locale.ROOT).ifBlank { BibleTranslation.DEFAULT.code }
        val normalizedColor = BibleHighlightColor.normalizeColorCode(colorCode)
        val id = "$cleanCode|${book.usfmCode}|$chapter|$verseNumber"
        val current = getHighlights(context).toMutableList()
        val existingIdx = current.indexOfFirst { it.id == id }
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
        }
        if (normalizedColor != null) {
            current.add(
                0,
                BibleVerseHighlight(
                    id = id,
                    usfmBook = book.usfmCode,
                    chapter = chapter,
                    verseNumber = verseNumber,
                    reference = "$bookDisplayName $chapter:$verseNumber",
                    text = text.trim(),
                    translationCode = cleanCode,
                    colorCode = normalizedColor,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
        val trimmed = current.take(MAX_HIGHLIGHTED_VERSES)
        synchronized(lock) {
            val arr = JSONArray()
            trimmed.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("usfmBook", item.usfmBook)
                        put("chapter", item.chapter)
                        put("verseNumber", item.verseNumber)
                        put("reference", item.reference)
                        put("text", item.text)
                        put("translationCode", item.translationCode)
                        put("colorCode", item.colorCode)
                        put("updatedAtMillis", item.updatedAtMillis)
                    }
                )
            }
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(highlightsPrefsName(), Context.MODE_PRIVATE)
            prefs.edit { putString(KEY_HIGHLIGHTED_VERSES, arr.toString()) }
        }
        return trimmed
    }

    fun setVersesSavedBatch(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        verses: List<Pair<Int, String>>,
        translation: BibleTranslation,
        save: Boolean
    ): List<SavedBibleVerse> = setVersesSavedBatchByCode(
        context = context,
        book = book,
        chapter = chapter,
        verses = verses,
        translationCode = translation.code,
        bookDisplayName = book.displayNameFor(translation),
        save = save
    )

    fun setVersesSavedBatchByCode(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        verses: List<Pair<Int, String>>,
        translationCode: String,
        bookDisplayName: String,
        save: Boolean
    ): List<SavedBibleVerse> {
        if (verses.isEmpty()) return getSavedVerses(context)
        val cleanCode = translationCode.trim().uppercase(Locale.ROOT).ifBlank { BibleTranslation.DEFAULT.code }
        val idsToUpdate = verses.map { (num, _) -> "$cleanCode|${book.usfmCode}|$chapter|$num" }.toSet()
        val current = getSavedVerses(context).filterNot { it.id in idsToUpdate }.toMutableList()
        if (save) {
            val now = System.currentTimeMillis()
            val newItems = verses.sortedBy { it.first }.mapIndexed { index, (num, text) ->
                SavedBibleVerse(
                    id = "$cleanCode|${book.usfmCode}|$chapter|$num",
                    usfmBook = book.usfmCode,
                    chapter = chapter,
                    verseNumber = num,
                    reference = "$bookDisplayName $chapter:$num",
                    text = text.trim(),
                    translationCode = cleanCode,
                    savedAtMillis = now + (verses.size - index)
                )
            }
            current.addAll(0, newItems)
        }
        val trimmed = current.take(MAX_SAVED_VERSES)
        synchronized(lock) {
            val arr = JSONArray()
            trimmed.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("usfmBook", item.usfmBook)
                        put("chapter", item.chapter)
                        put("verseNumber", item.verseNumber)
                        put("reference", item.reference)
                        put("text", item.text)
                        put("translationCode", item.translationCode)
                        put("savedAtMillis", item.savedAtMillis)
                    }
                )
            }
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(bookmarksPrefsName(), Context.MODE_PRIVATE)
            prefs.edit { putString(KEY_SAVED_VERSES, arr.toString()) }
        }
        return trimmed
    }

    fun setVersesHighlightBatch(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        verses: List<Pair<Int, String>>,
        translation: BibleTranslation,
        color: BibleHighlightColor?
    ): List<BibleVerseHighlight> = setVersesHighlightBatchByCode(
        context = context,
        book = book,
        chapter = chapter,
        verses = verses,
        translationCode = translation.code,
        bookDisplayName = book.displayNameFor(translation),
        color = color
    )

    fun setVersesHighlightBatchByCode(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        verses: List<Pair<Int, String>>,
        translationCode: String,
        bookDisplayName: String,
        color: BibleHighlightColor?
    ): List<BibleVerseHighlight> = setVersesHighlightBatchByColorCode(
        context = context,
        book = book,
        chapter = chapter,
        verses = verses,
        translationCode = translationCode,
        bookDisplayName = bookDisplayName,
        colorCode = color?.code
    )

    fun setVersesHighlightBatchByColorCode(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        verses: List<Pair<Int, String>>,
        translationCode: String,
        bookDisplayName: String,
        colorCode: String?
    ): List<BibleVerseHighlight> {
        if (verses.isEmpty()) return getHighlights(context)
        val cleanCode = translationCode.trim().uppercase(Locale.ROOT).ifBlank { BibleTranslation.DEFAULT.code }
        val normalizedColor = BibleHighlightColor.normalizeColorCode(colorCode)
        val idsToUpdate = verses.map { (num, _) -> "$cleanCode|${book.usfmCode}|$chapter|$num" }.toSet()
        val current = getHighlights(context).filterNot { it.id in idsToUpdate }.toMutableList()
        if (normalizedColor != null) {
            val now = System.currentTimeMillis()
            val newItems = verses.sortedBy { it.first }.mapIndexed { index, (num, text) ->
                BibleVerseHighlight(
                    id = "$cleanCode|${book.usfmCode}|$chapter|$num",
                    usfmBook = book.usfmCode,
                    chapter = chapter,
                    verseNumber = num,
                    reference = "$bookDisplayName $chapter:$num",
                    text = text.trim(),
                    translationCode = cleanCode,
                    colorCode = normalizedColor,
                    updatedAtMillis = now + (verses.size - index)
                )
            }
            current.addAll(0, newItems)
        }
        val trimmed = current.take(MAX_HIGHLIGHTED_VERSES)
        synchronized(lock) {
            val arr = JSONArray()
            trimmed.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("usfmBook", item.usfmBook)
                        put("chapter", item.chapter)
                        put("verseNumber", item.verseNumber)
                        put("reference", item.reference)
                        put("text", item.text)
                        put("translationCode", item.translationCode)
                        put("colorCode", item.colorCode)
                        put("updatedAtMillis", item.updatedAtMillis)
                    }
                )
            }
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(highlightsPrefsName(), Context.MODE_PRIVATE)
            prefs.edit { putString(KEY_HIGHLIGHTED_VERSES, arr.toString()) }
        }
        return trimmed
    }

    internal fun buildVerseId(
        translationCode: String,
        usfmBook: String,
        chapter: Int,
        verseNumber: Int
    ): String {
        val cleanTrans = translationCode.trim().uppercase(Locale.ROOT).ifBlank { BibleTranslation.DEFAULT.code }
        val cleanBook = usfmBook.trim().uppercase(Locale.ROOT)
        return "$cleanTrans|$cleanBook|$chapter|$verseNumber"
    }

    internal fun sanitizeBibleDocId(rawId: String): String {
        val normalized = rawId.trim()
            .replace("|", "__")
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .trim('_')
            .ifBlank { "verse" }
        return normalized.take(128)
    }

    fun replaceSavedVerses(
        context: Context,
        items: List<SavedBibleVerse>,
        userUid: String? = null
    ): List<SavedBibleVerse> {
        val trimmed = items
            .distinctBy { it.id }
            .sortedByDescending { it.savedAtMillis }
            .take(MAX_SAVED_VERSES)
        synchronized(lock) {
            val arr = JSONArray()
            trimmed.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("usfmBook", item.usfmBook)
                        put("chapter", item.chapter)
                        put("verseNumber", item.verseNumber)
                        put("reference", item.reference)
                        put("text", item.text)
                        put("translationCode", item.translationCode)
                        put("savedAtMillis", item.savedAtMillis)
                    }
                )
            }
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(bookmarksPrefsName(userUid), Context.MODE_PRIVATE)
            prefs.edit { putString(KEY_SAVED_VERSES, arr.toString()) }
        }
        return trimmed
    }

    fun replaceHighlights(
        context: Context,
        items: List<BibleVerseHighlight>,
        userUid: String? = null
    ): List<BibleVerseHighlight> {
        val trimmed = items
            .mapNotNull { item ->
                val valid = BibleHighlightColor.normalizeColorCode(item.colorCode) ?: return@mapNotNull null
                item.copy(colorCode = valid)
            }
            .distinctBy { it.id }
            .sortedByDescending { it.updatedAtMillis }
            .take(MAX_HIGHLIGHTED_VERSES)
        synchronized(lock) {
            val arr = JSONArray()
            trimmed.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("usfmBook", item.usfmBook)
                        put("chapter", item.chapter)
                        put("verseNumber", item.verseNumber)
                        put("reference", item.reference)
                        put("text", item.text)
                        put("translationCode", item.translationCode)
                        put("colorCode", item.colorCode)
                        put("updatedAtMillis", item.updatedAtMillis)
                    }
                )
            }
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(highlightsPrefsName(userUid), Context.MODE_PRIVATE)
            prefs.edit { putString(KEY_HIGHLIGHTED_VERSES, arr.toString()) }
        }
        return trimmed
    }

    fun getNotes(context: Context, userUid: String? = null): List<BibleVerseNote> {
        synchronized(lock) {
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(notesPrefsName(userUid), Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_VERSE_NOTES, null) ?: return emptyList()
            val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
            val out = mutableListOf<BibleVerseNote>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val text = obj.optString("text").trim()
                val noteText = obj.optString("noteText").trim()
                if (id.isBlank() || text.isBlank() || noteText.isBlank()) continue
                out.add(
                    BibleVerseNote(
                        id = id,
                        usfmBook = obj.optString("usfmBook").trim(),
                        chapter = obj.optInt("chapter", 1).coerceAtLeast(1),
                        verseNumber = obj.optInt("verseNumber", 1).coerceAtLeast(1),
                        reference = obj.optString("reference").trim(),
                        text = text,
                        translationCode = obj.optString("translationCode").ifBlank { BibleTranslation.DEFAULT.code },
                        noteText = noteText.take(MAX_NOTE_TEXT_CHARS),
                        updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
                    )
                )
            }
            return out.sortedByDescending { it.updatedAtMillis }
        }
    }

    fun saveVerseNoteByCode(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        verseNumber: Int,
        verseText: String,
        translationCode: String,
        bookDisplayName: String,
        noteText: String
    ): List<BibleVerseNote> {
        val cleanCode = translationCode.trim().uppercase(Locale.ROOT).ifBlank { BibleTranslation.DEFAULT.code }
        val cleanNote = noteText.trim().take(MAX_NOTE_TEXT_CHARS)
        val id = buildVerseId(cleanCode, book.usfmCode, chapter, verseNumber)
        val current = getNotes(context).filterNot { it.id == id }.toMutableList()
        if (cleanNote.isNotEmpty()) {
            current.add(
                0,
                BibleVerseNote(
                    id = id,
                    usfmBook = book.usfmCode,
                    chapter = chapter,
                    verseNumber = verseNumber,
                    reference = "$bookDisplayName $chapter:$verseNumber".take(120),
                    text = verseText.trim().take(4000),
                    translationCode = cleanCode,
                    noteText = cleanNote,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
        return replaceNotes(context, current)
    }

    fun deleteVerseNote(
        context: Context,
        noteId: String
    ): List<BibleVerseNote> {
        val updated = getNotes(context).filterNot { it.id == noteId }
        return replaceNotes(context, updated)
    }

    fun replaceNotes(
        context: Context,
        items: List<BibleVerseNote>,
        userUid: String? = null
    ): List<BibleVerseNote> {
        val trimmed = items
            .filter { it.noteText.isNotBlank() && it.text.isNotBlank() }
            .distinctBy { it.id }
            .sortedByDescending { it.updatedAtMillis }
            .take(MAX_VERSE_NOTES)
        synchronized(lock) {
            val arr = JSONArray()
            trimmed.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("usfmBook", item.usfmBook)
                        put("chapter", item.chapter)
                        put("verseNumber", item.verseNumber)
                        put("reference", item.reference)
                        put("text", item.text)
                        put("translationCode", item.translationCode)
                        put("noteText", item.noteText.take(MAX_NOTE_TEXT_CHARS))
                        put("updatedAtMillis", item.updatedAtMillis)
                    }
                )
            }
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(notesPrefsName(userUid), Context.MODE_PRIVATE)
            prefs.edit { putString(KEY_VERSE_NOTES, arr.toString()) }
        }
        return trimmed
    }

    fun getCachedChapter(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        translation: BibleTranslation = ensureTranslationLoaded(context)
    ): BibleChapterFetchResult.Success? {
        val safeChapter = chapter.coerceIn(1, BibleVerseDetector.chapterCountFor(book.usfmCode))
        val chapterKey = "${translation.versionId}|${book.usfmCode}.$safeChapter"
        val refLabel = "${book.displayNameFor(translation)} $safeChapter"
        val sourceUrl = bibleComUrlForChapter(book, safeChapter, translation)

        getChapterFromMemory(chapterKey)?.takeIf { it.isNotEmpty() }?.let { cached ->
            return BibleChapterFetchResult.Success(
                book = book,
                chapter = safeChapter,
                referenceLabel = refLabel,
                verses = cached.entries.sortedBy { it.key }.map { it.key to it.value },
                translationLabel = translation.bibleComLabel,
                sourceUrl = sourceUrl
            )
        }

        val persisted = loadChapterFromPrefs(context, chapterKey) ?: return null
        if (persisted.first.isEmpty()) return null
        saveChapterToMemory(chapterKey, persisted.first)
        return BibleChapterFetchResult.Success(
            book = book,
            chapter = safeChapter,
            referenceLabel = refLabel,
            verses = persisted.first.entries.sortedBy { it.key }.map { it.key to it.value },
            translationLabel = persisted.second.ifBlank { translation.bibleComLabel },
            sourceUrl = sourceUrl
        )
    }

    suspend fun fetchChapter(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        translation: BibleTranslation = ensureTranslationLoaded(context),
        forceRefresh: Boolean = false
    ): BibleChapterFetchResult = withContext(Dispatchers.IO) {
        val safeChapter = chapter.coerceIn(1, BibleVerseDetector.chapterCountFor(book.usfmCode))
        val refLabel = "${book.displayNameFor(translation)} $safeChapter"
        val sourceUrl = bibleComUrlForChapter(book, safeChapter, translation)
        val chapterKey = "${translation.versionId}|${book.usfmCode}.$safeChapter"

        if (!forceRefresh) {
            getCachedChapter(context, book, safeChapter, translation)?.let { return@withContext it }
        }

        val urlsToTry = listOf(
            "${translation.baseUrl}/${book.usfmCode}.$safeChapter.${translation.code}",
            "${translation.baseUrl}/${book.usfmCode}.$safeChapter",
            "${translation.baseUrl}/${book.usfmCode}.$safeChapter.1"
        )
        var parsed: Map<Int, String> = emptyMap()
        var label = translation.bibleComLabel
        for (url in urlsToTry) {
            val html = fetchHtmlWithRedirects(url, translation.acceptLanguageHeader) ?: continue
            parsed = parseBibleComChapterHtml(html, book.usfmCode, safeChapter)
            if (parsed.isNotEmpty()) {
                val contentHtml = NEXT_DATA_REGEX.find(html)?.let { match ->
                    runCatching {
                        JSONObject(match.groupValues[1].trim())
                            .optJSONObject("props")
                            ?.optJSONObject("pageProps")
                            ?.optJSONObject("chapterInfo")
                            ?.optString("content")
                            .orEmpty()
                    }.getOrNull().orEmpty()
                }.orEmpty().ifBlank { html }
                BibleCrossReferenceRepository.extractAndStoreFromBibleComHtml(
                    context = context,
                    html = contentHtml,
                    usfmBook = book.usfmCode,
                    chapter = safeChapter
                )
                break
            }
        }

        if (parsed.isEmpty()) {
            val aiVerses = fetchChapterFromGemini(book, safeChapter, translation)
            if (aiVerses.isNotEmpty()) {
                parsed = aiVerses
                label = translation.fallbackLabel
            }
        }

        if (parsed.isNotEmpty()) {
            saveChapterToMemory(chapterKey, parsed)
            saveChapterToPrefs(context, chapterKey, parsed, label)
            BibleChapterFetchResult.Success(
                book = book,
                chapter = safeChapter,
                referenceLabel = refLabel,
                verses = parsed.entries.sortedBy { it.key }.map { it.key to it.value },
                translationLabel = label,
                sourceUrl = sourceUrl
            )
        } else {
            BibleChapterFetchResult.Error(
                referenceLabel = refLabel,
                message = AppLanguageManager.tr(
                    "Tidak dapat memuatkan $refLabel (${translation.code}) buat masa ini. Sila semak sambungan internet anda atau buka di bible.com.",
                    "Could not load $refLabel (${translation.code}) right now. Please check your internet connection or open it on bible.com."
                ),
                sourceUrl = sourceUrl
            )
        }
    }

    fun bibleComUrlForMatch(
        match: DetectedBibleVerseMatch,
        translation: BibleTranslation = _selectedTranslation.value
    ): String {
        if (match.usfmBook.isBlank() || match.chapter <= 0) return translation.baseUrl
        val firstVerse = expandVerseNumbers(match.verseSpec).firstOrNull()
        return if (firstVerse != null) {
            "${translation.baseUrl}/${match.usfmBook}.${match.chapter}.$firstVerse.${translation.code}"
        } else {
            "${translation.baseUrl}/${match.usfmBook}.${match.chapter}.${translation.code}"
        }
    }

    fun getCached(
        context: Context,
        match: DetectedBibleVerseMatch,
        lang: AppLanguage,
        translation: BibleTranslation = ensureTranslationLoaded(context)
    ): BibleVerseFetchResult.Success? {
        val normalizedKey = cacheKey(match.canonicalEnglishRef, translation)
        val legacyLangKey = legacyCacheKey(match.canonicalEnglishRef, lang, translation)
        val resolvedRef = match.referenceForTranslation(translation)
        synchronized(lock) {
            (memoryCache[normalizedKey] ?: memoryCache[legacyLangKey])?.let {
                return it.copy(reference = resolvedRef)
            }
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_VERSES_MAP, null) ?: return null
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
            val item = root.optJSONObject(normalizedKey)
                ?: root.optJSONObject(legacyLangKey)
                ?: AppLanguage.entries.firstNotNullOfOrNull { candidateLang ->
                    root.optJSONObject(legacyCacheKey(match.canonicalEnglishRef, candidateLang, translation))
                }
                ?: return null
            val text = item.optString("text").trim()
            val trans = item.optString("translation").trim()
            val srcUrl = item.optString("sourceUrl").trim()
            if (text.isBlank()) return null
            val entry = BibleVerseFetchResult.Success(
                reference = resolvedRef,
                text = text,
                translationLabel = trans.ifBlank { translation.bibleComLabel },
                sourceUrl = srcUrl.ifBlank { bibleComUrlForMatch(match, translation) }
            )
            memoryCache[normalizedKey] = entry
            return entry
        }
    }

    suspend fun fetchVerse(
        context: Context,
        match: DetectedBibleVerseMatch,
        lang: AppLanguage,
        translation: BibleTranslation = ensureTranslationLoaded(context)
    ): BibleVerseFetchResult = withContext(Dispatchers.IO) {
        getCached(context, match, lang, translation)?.let { return@withContext it }

        val displayRef = match.referenceForTranslation(translation)
        val resolved = fetchFromBibleCom(match, displayRef, translation)
            ?: fetchTranslationFromGemini(match, displayRef, translation)

        if (resolved != null) {
            saveToCache(context, cacheKey(match.canonicalEnglishRef, translation), resolved)
            resolved
        } else {
            BibleVerseFetchResult.Error(
                reference = displayRef,
                message = AppLanguageManager.tr(
                    "Tidak dapat memuatkan ayat ${translation.displayName} (${translation.code}) daripada bible.com/${translation.versionId} buat masa ini. Sila semak sambungan internet anda.",
                    "Could not load this ${translation.displayName} (${translation.code}) verse from bible.com/${translation.versionId} right now. Please check your internet connection."
                )
            )
        }
    }

    private fun fetchFromBibleCom(
        match: DetectedBibleVerseMatch,
        displayRef: String,
        translation: BibleTranslation
    ): BibleVerseFetchResult.Success? {
        val usfmBook = match.usfmBook.trim()
        val chapter = match.chapter
        if (usfmBook.isBlank() || chapter <= 0) return null

        val requestedVerses = expandVerseNumbers(match.verseSpec)
        if (requestedVerses.isEmpty()) return null

        val baseUrl = translation.baseUrl
        val chapterKey = "${translation.versionId}|$usfmBook.$chapter"
        val chapterVerses = getChapterFromMemory(chapterKey) ?: run {
            val urlsToTry = listOf(
                "$baseUrl/$usfmBook.$chapter.${translation.code}",
                "$baseUrl/$usfmBook.$chapter",
                "$baseUrl/$usfmBook.$chapter.${requestedVerses.first()}"
            )
            var parsed: Map<Int, String> = emptyMap()
            for (url in urlsToTry) {
                val html = fetchHtmlWithRedirects(url, translation.acceptLanguageHeader) ?: continue
                parsed = parseBibleComChapterHtml(html, usfmBook, chapter)
                if (parsed.isNotEmpty()) break
            }
            if (parsed.isNotEmpty()) {
                saveChapterToMemory(chapterKey, parsed)
            }
            parsed
        }

        if (chapterVerses.isEmpty()) return null

        val sourceUrl = bibleComUrlForMatch(match, translation)
        if (requestedVerses.size == 1) {
            val verseNum = requestedVerses.first()
            val text = chapterVerses[verseNum]?.trim().orEmpty()
            if (text.isBlank()) return null
            return BibleVerseFetchResult.Success(
                reference = displayRef,
                text = text,
                translationLabel = translation.bibleComLabel,
                sourceUrl = sourceUrl
            )
        }

        val collectedParts = mutableListOf<String>()
        val seenTexts = HashSet<String>()
        for (verseNum in requestedVerses) {
            val verseText = chapterVerses[verseNum]?.trim().orEmpty()
            if (verseText.isNotBlank() && seenTexts.add(verseText)) {
                collectedParts.add("[$verseNum] $verseText")
            }
        }
        if (collectedParts.isEmpty()) return null

        return BibleVerseFetchResult.Success(
            reference = displayRef,
            text = collectedParts.joinToString(" "),
            translationLabel = translation.bibleComLabel,
            sourceUrl = sourceUrl
        )
    }

    private fun fetchHtmlWithRedirects(initialUrl: String, acceptLanguage: String): String? {
        var currentUrl = initialUrl
        for (hop in 0 until 5) {
            val conn = (URL(currentUrl).openConnection() as? HttpURLConnection) ?: return null
            try {
                conn.instanceFollowRedirects = false
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.requestMethod = "GET"
                conn.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                conn.setRequestProperty(
                    "Accept",
                    "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
                )
                conn.setRequestProperty("Accept-Language", acceptLanguage)

                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")?.trim().orEmpty()
                    if (location.isBlank()) return null
                    currentUrl = URL(URL(currentUrl), location).toString()
                    continue
                }
                if (code !in 200..299) return null
                return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (_: Throwable) {
                return null
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    private fun parseBibleComChapterHtml(
        html: String,
        usfmBook: String,
        chapter: Int
    ): Map<Int, String> {
        if (html.isBlank()) return emptyMap()

        // 1. Prefer __NEXT_DATA__ embedded JSON (cleanest SSR payload on bible.com)
        val nextDataMatch = NEXT_DATA_REGEX.find(html)
        if (nextDataMatch != null) {
            val jsonText = nextDataMatch.groupValues[1].trim()
            val parsedFromNextData = runCatching {
                val root = JSONObject(jsonText)
                val pageProps = root.optJSONObject("props")?.optJSONObject("pageProps")
                val chapterInfo = pageProps?.optJSONObject("chapterInfo")

                val contentHtml = chapterInfo?.optString("content").orEmpty()
                val fromContentHtml = if (contentHtml.isNotBlank()) {
                    extractVersesFromUsfmHtml(contentHtml, usfmBook, chapter)
                } else {
                    emptyMap()
                }
                if (fromContentHtml.isNotEmpty()) {
                    return@runCatching fromContentHtml
                }

                val versesArray = chapterInfo?.optJSONArray("verses") ?: pageProps?.optJSONArray("verses")
                extractVersesFromJsonArray(versesArray, usfmBook, chapter)
            }.getOrNull().orEmpty()

            if (parsedFromNextData.isNotEmpty()) {
                return parsedFromNextData
            }
        }

        // 2. Fallback: parse rendered HTML ChapterContent elements directly
        return extractVersesFromUsfmHtml(html, usfmBook, chapter)
    }

    private fun extractVersesFromJsonArray(
        versesArray: JSONArray?,
        usfmBook: String,
        chapter: Int
    ): Map<Int, String> {
        if (versesArray == null || versesArray.length() == 0) return emptyMap()
        val result = linkedMapOf<Int, String>()
        val usfmPrefix = "${usfmBook.uppercase(Locale.ROOT)}.$chapter."

        for (i in 0 until versesArray.length()) {
            val obj = versesArray.optJSONObject(i) ?: continue
            val usfm = obj.optString("usfm").trim().uppercase(Locale.ROOT)
            val verseNum = obj.optInt("verseNumber", obj.optInt("number", 0)).takeIf { it > 0 }
                ?: usfm.removePrefix(usfmPrefix).takeWhile { it.isDigit() }.toIntOrNull()
                ?: continue

            val rawContent = obj.optString("content").ifBlank { obj.optString("text") }.trim()
            if (rawContent.isBlank()) continue
            val cleaned = cleanHtmlVerseFragment(rawContent, verseNum)
            if (cleaned.isNotBlank()) {
                val existing = result[verseNum]
                result[verseNum] = if (existing.isNullOrBlank()) cleaned else "$existing $cleaned"
            }
        }
        return result
    }

    private fun extractVersesFromUsfmHtml(
        html: String,
        usfmBook: String,
        chapter: Int
    ): Map<Int, String> {
        if (html.isBlank()) return emptyMap()
        val verses = linkedMapOf<Int, StringBuilder>()
        val verseRefPattern = Regex(
            """^${Regex.escape(usfmBook)}\.${chapter}\.(\d+)(?:[a-z])?$""",
            RegexOption.IGNORE_CASE
        )

        var cursor = 0
        while (cursor < html.length) {
            val match = DATA_USFM_TAG_REGEX.find(html, cursor) ?: break
            val tagName = match.groupValues[1]
            val fullTag = match.value
            val usfmAttr = match.groupValues[3]
            val contentStart = match.range.last + 1

            // Skip self-closing tags
            if (fullTag.endsWith("/>")) {
                cursor = contentStart
                continue
            }

            val verseNumbers = usfmAttr.split('+')
                .mapNotNull { token ->
                    verseRefPattern.matchEntire(token.trim())?.groupValues?.get(1)?.toIntOrNull()
                }
                .distinct()

            if (verseNumbers.isEmpty()) {
                // Chapter/book wrapper tag; continue scanning inside it
                cursor = contentStart
                continue
            }

            val balanced = extractBalancedInnerHtml(html, tagName, contentStart)
            if (balanced == null) {
                cursor = contentStart
                continue
            }

            val (innerHtml, nextCursor) = balanced
            val primaryVerse = verseNumbers.first()
            val cleaned = cleanHtmlVerseFragment(innerHtml, primaryVerse)
            if (cleaned.isNotBlank()) {
                for (vNum in verseNumbers) {
                    val sb = verses.getOrPut(vNum) { StringBuilder() }
                    if (sb.isNotEmpty()) sb.append(' ')
                    sb.append(cleaned)
                }
            }
            cursor = nextCursor
        }

        return verses.mapValues { (_, sb) ->
            sb.toString().replace(Regex("""\s+"""), " ").trim()
        }.filterValues { it.isNotBlank() }
    }

    private fun cleanHtmlVerseFragment(rawHtml: String, verseNum: Int): String {
        val withoutNotesAndLabels = stripExcludedClassElements(rawHtml)
        val normalizedBreaks = withoutNotesAndLabels
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""</(?:p|div)>""", RegexOption.IGNORE_CASE), " ")
        val decoded = HtmlCompat.fromHtml(normalizedBreaks, HtmlCompat.FROM_HTML_MODE_LEGACY)
            .toString()
            .replace('\u00A0', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
        return decoded.replace(Regex("""^$verseNum(?:\s+|(?=[^\d\s]))"""), "").trim()
    }

    private fun stripExcludedClassElements(html: String): String {
        val out = StringBuilder(html.length)
        var cursor = 0
        while (cursor < html.length) {
            val match = EXCLUDED_INNER_TAG_REGEX.find(html, cursor) ?: break
            val tagName = match.groupValues[1]
            val fullTag = match.value
            val classAttr = match.groupValues[3]

            val shouldStrip = EXCLUDED_CLASS_TOKEN_REGEX.containsMatchIn(classAttr)
            if (!shouldStrip) {
                out.append(html, cursor, match.range.last + 1)
                cursor = match.range.last + 1
                continue
            }

            out.append(html, cursor, match.range.first)
            val contentStart = match.range.last + 1
            if (fullTag.endsWith("/>")) {
                cursor = contentStart
                continue
            }

            val balanced = extractBalancedInnerHtml(html, tagName, contentStart)
            cursor = balanced?.second ?: contentStart
        }
        if (cursor < html.length) {
            out.append(html, cursor, html.length)
        }
        return out.toString()
    }

    private fun extractBalancedInnerHtml(
        html: String,
        tagName: String,
        contentStartIndex: Int
    ): Pair<String, Int>? {
        var depth = 1
        var idx = contentStartIndex
        val lowerTag = tagName.lowercase(Locale.ROOT)

        while (idx < html.length) {
            val lt = html.indexOf('<', idx)
            if (lt < 0) return null

            if (html.startsWith("<!--", lt)) {
                val commentEnd = html.indexOf("-->", lt + 4)
                idx = if (commentEnd < 0) html.length else commentEnd + 3
                continue
            }

            val gt = html.indexOf('>', lt + 1)
            if (gt < 0) return null

            val inside = html.substring(lt + 1, gt).trim()
            if (inside.startsWith("/")) {
                val closeName = inside.drop(1).trim().takeWhile { !it.isWhitespace() && it != '>' }
                if (closeName.equals(lowerTag, ignoreCase = true)) {
                    depth--
                    if (depth == 0) {
                        return html.substring(contentStartIndex, lt) to (gt + 1)
                    }
                }
            } else if (!inside.endsWith("/")) {
                val openName = inside.takeWhile { !it.isWhitespace() && it != '>' }
                if (openName.equals(lowerTag, ignoreCase = true)) {
                    depth++
                }
            }
            idx = gt + 1
        }
        return null
    }

    private fun expandVerseNumbers(verseSpec: String): List<Int> {
        if (verseSpec.isBlank()) return emptyList()
        val numbers = linkedSetOf<Int>()
        val normalized = verseSpec
            .replace('–', '-')
            .replace('—', '-')
            .replace(" ", "")

        for (part in normalized.split(',')) {
            if (part.isBlank()) continue
            if ('-' in part) {
                val bounds = part.split('-', limit = 2)
                val start = bounds.getOrNull(0)?.toIntOrNull() ?: continue
                val end = bounds.getOrNull(1)?.toIntOrNull() ?: continue
                val lo = minOf(start, end)
                val hi = maxOf(start, end).coerceAtMost(lo + MAX_VERSES_PER_LOOKUP - 1)
                for (v in lo..hi) {
                    if (numbers.size >= MAX_VERSES_PER_LOOKUP) break
                    numbers.add(v)
                }
            } else {
                part.toIntOrNull()?.let { v ->
                    if (numbers.size < MAX_VERSES_PER_LOOKUP) numbers.add(v)
                }
            }
        }
        return numbers.toList()
    }

    private suspend fun fetchTranslationFromGemini(
        match: DetectedBibleVerseMatch,
        displayRef: String,
        translation: BibleTranslation
    ): BibleVerseFetchResult.Success? {
        val prompt =
            "Provide ONLY the exact passage text from ${translation.aiDescription} (bible.com version ${translation.versionId}) for reference: $displayRef (English canonical: ${match.canonicalEnglishRef})."

        val models = listOf(primaryAiModel, fallbackAiModel)
        for (model in models) {
            try {
                val response = withTimeout(AI_TIMEOUT_MS) {
                    model.generateContent(prompt)
                }
                val raw = response.text?.trim().orEmpty()
                if (raw.isNotBlank() && !raw.contains("INVALID_REFERENCE", ignoreCase = true)) {
                    val cleaned = raw
                        .removeSurrounding("\"")
                        .replace(Regex("""^```[^\n]*\n?"""), "")
                        .replace(Regex("""```$"""), "")
                        .trim()
                    if (cleaned.isNotBlank()) {
                        return BibleVerseFetchResult.Success(
                            reference = displayRef,
                            text = cleaned,
                            translationLabel = translation.fallbackLabel,
                            sourceUrl = bibleComUrlForMatch(match, translation)
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Try next model
            }
        }
        return null
    }

    private suspend fun fetchChapterFromGemini(
        book: BibleBookEntry,
        chapter: Int,
        translation: BibleTranslation
    ): Map<Int, String> {
        val ref = "${book.displayNameFor(translation)} $chapter"
        val prompt =
            "Provide the complete chapter text for $ref (English canonical: ${book.englishName} $chapter) from ${translation.aiDescription} (bible.com version ${translation.versionId}). Format EVERY verse strictly as [1] verse text [2] verse text ... with no headings, commentary, or markdown fences."

        val models = listOf(primaryAiModel, fallbackAiModel)
        for (model in models) {
            try {
                val response = withTimeout(CHAPTER_AI_TIMEOUT_MS) {
                    model.generateContent(prompt)
                }
                val raw = response.text?.trim().orEmpty()
                if (raw.isNotBlank() && !raw.contains("INVALID_REFERENCE", ignoreCase = true)) {
                    val parsed = parseBracketedVerses(raw)
                    if (parsed.isNotEmpty()) return parsed
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Try next model
            }
        }
        return emptyMap()
    }

    internal fun parseBracketedVerses(raw: String): Map<Int, String> {
        val cleaned = raw
            .replace(Regex("""^```[^\n]*\n?"""), "")
            .replace(Regex("""```$"""), "")
            .trim()
        val markerRegex = Regex("""\[(\d{1,3})]\s*""")
        val matches = markerRegex.findAll(cleaned).toList()
        if (matches.isEmpty()) return emptyMap()
        val result = linkedMapOf<Int, String>()
        for (i in matches.indices) {
            val match = matches[i]
            val verseNum = match.groupValues[1].toIntOrNull() ?: continue
            val start = match.range.last + 1
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else cleaned.length
            val text = cleaned.substring(start, end)
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (verseNum > 0 && text.isNotBlank()) {
                result[verseNum] = text
            }
        }
        return result
    }

    private fun loadChapterFromPrefs(
        context: Context,
        chapterKey: String
    ): Pair<Map<Int, String>, String>? = synchronized(lock) {
        val prefs = (context.applicationContext ?: context)
            .getSharedPreferences(PREFS_CHAPTER_CACHE_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CHAPTERS_MAP, null) ?: return null
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val entry = root.optJSONObject(chapterKey) ?: return null
        val versesObj = entry.optJSONObject("verses") ?: return null
        val label = entry.optString("translation").trim()
        val map = linkedMapOf<Int, String>()
        versesObj.keys().forEach { k ->
            val vNum = k.toIntOrNull() ?: return@forEach
            val text = versesObj.optString(k).trim()
            if (text.isNotBlank()) map[vNum] = text
        }
        if (map.isEmpty()) null else map to label
    }

    private fun saveChapterToPrefs(
        context: Context,
        chapterKey: String,
        verses: Map<Int, String>,
        translationLabel: String
    ) {
        synchronized(lock) {
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(PREFS_CHAPTER_CACHE_NAME, Context.MODE_PRIVATE)
            val root = runCatching {
                val raw = prefs.getString(KEY_CHAPTERS_MAP, null)
                if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
            }.getOrElse { JSONObject() }

            val versesObj = JSONObject()
            verses.entries.sortedBy { it.key }.forEach { (num, text) ->
                versesObj.put(num.toString(), text)
            }
            root.put(
                chapterKey,
                JSONObject().apply {
                    put("translation", translationLabel)
                    put("cachedAt", System.currentTimeMillis())
                    put("verses", versesObj)
                }
            )
            while (root.length() > MAX_PERSISTED_CHAPTERS) {
                val oldestKey = root.keys().asSequence().firstOrNull() ?: break
                root.remove(oldestKey)
            }
            prefs.edit { putString(KEY_CHAPTERS_MAP, root.toString()) }
        }
    }

    private fun getChapterFromMemory(chapterKey: String): Map<Int, String>? =
        synchronized(lock) { chapterMemoryCache[chapterKey] }

    private fun saveChapterToMemory(chapterKey: String, verses: Map<Int, String>) {
        synchronized(lock) {
            chapterMemoryCache[chapterKey] = verses
            while (chapterMemoryCache.size > MAX_CACHED_CHAPTERS) {
                val oldestKey = chapterMemoryCache.keys.firstOrNull() ?: break
                chapterMemoryCache.remove(oldestKey)
            }
        }
    }

    private fun saveToCache(
        context: Context,
        key: String,
        value: BibleVerseFetchResult.Success
    ) {
        synchronized(lock) {
            memoryCache[key] = value
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val root = runCatching {
                val raw = prefs.getString(KEY_VERSES_MAP, null)
                if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
            }.getOrElse { JSONObject() }

            val item = JSONObject().apply {
                put("reference", value.reference)
                put("text", value.text)
                put("translation", value.translationLabel)
                put("sourceUrl", value.sourceUrl)
                put("cachedAt", System.currentTimeMillis())
            }
            root.put(key, item)

            while (root.length() > MAX_CACHED_VERSES) {
                val firstKey = root.keys().asSequence().firstOrNull() ?: break
                root.remove(firstKey)
            }

            prefs.edit {
                putString(KEY_VERSES_MAP, root.toString())
            }
        }
    }

    private fun cacheKey(
        canonicalEnglishRef: String,
        translation: BibleTranslation
    ): String = "${translation.versionId}|${canonicalEnglishRef.trim().lowercase(Locale.ROOT)}"

    private fun legacyCacheKey(
        canonicalEnglishRef: String,
        lang: AppLanguage,
        translation: BibleTranslation
    ): String = "${translation.versionId}|${canonicalEnglishRef.trim().lowercase(Locale.ROOT)}|${lang.code}"
}
