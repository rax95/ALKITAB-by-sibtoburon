package com.example.data

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.example.ui.i18n.AppLanguageManager
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class StrongsWordEntry(
    val strongsNumber: String,
    val sourceWord: String,
    val lemma: String,
    val transliteration: String,
    val pronunciation: String,
    val gloss: String,
    val partOfSpeech: String = ""
) {
    val isHebrew: Boolean get() = strongsNumber.startsWith("H", ignoreCase = true)
    val languageLabel: String get() = if (isHebrew) "Hebrew" else "Greek"
}

data class StrongsDefinition(
    val strongsNumber: String,
    val lexeme: String,
    val transliteration: String,
    val pronunciation: String,
    val shortDefinition: String,
    val definitionText: String,
    val source: String = SOURCE_BDBT
) {
    val isHebrew: Boolean get() = strongsNumber.startsWith("H", ignoreCase = true)

    companion object {
        const val SOURCE_BDBT = "BDBT"
    }
}

object BibleStrongsRepository {

    private const val TAG = "BibleStrongsRepository"
    private const val PREFS_NAME = "bible_strongs_v1"
    private const val KEY_VERSE_INTERLINEAR = "verse_strongs_json"
    private const val KEY_DEFINITIONS = "strongs_defs_json"
    private const val MAX_CACHED_VERSES = 200
    private const val MAX_CACHED_DEFS = 250
    private const val MAX_HEBREW_NUMBER = 8674
    private const val MAX_GREEK_NUMBER = 5624
    private const val HTTP_TIMEOUT_MS = 12_000
    private const val PRIMARY_AI_TIMEOUT_MS = 25_000L
    private const val FALLBACK_AI_TIMEOUT_MS = 35_000L

    private val OLD_TESTAMENT_USFM = setOf(
        "GEN", "EXO", "LEV", "NUM", "DEU", "JOS", "JDG", "RUT", "1SA", "2SA",
        "1KI", "2KI", "1CH", "2CH", "EZR", "NEH", "EST", "JOB", "PSA", "PRO",
        "ECC", "SNG", "ISA", "JER", "LAM", "EZK", "DAN", "HOS", "JOL", "AMO",
        "OBA", "JON", "MIC", "NAM", "HAB", "ZEP", "HAG", "ZEC", "MAL"
    )

    private val STRONGS_CODE_REGEX = Regex("""^([HGhg])\s*0*(\d{1,5})$""")
    private val TRANSIENT_HTTP_STATUS_REGEX = Regex("""\b(?:429|503|504)\b""")
    private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("""\b(?:400|401|403)\b""")
    private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
        "unavailable", "overloaded", "high demand", "resource exhausted",
        "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
    )

    private val lock = Any()
    private val verseCache = LinkedHashMap<String, List<StrongsWordEntry>>(48, 0.75f, true)
    private val defCache = LinkedHashMap<String, List<StrongsDefinition>>(64, 0.75f, true)

    private val interlinearSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "words" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "strongs" to Schema.string(description = "Strong's number like H7225 or G26"),
                            "sourceWord" to Schema.string(description = "Word or short phrase from the supplied verse text"),
                            "lemma" to Schema.string(description = "Original Hebrew or Greek lexical form"),
                            "transliteration" to Schema.string(description = "Latin transliteration"),
                            "pronunciation" to Schema.string(description = "Phonetic pronunciation guide"),
                            "gloss" to Schema.string(description = "Short literal meaning (1-4 words)"),
                            "pos" to Schema.string(description = "Part of speech, e.g. Noun, Verb, Adj")
                        ),
                        optionalProperties = listOf("pronunciation", "pos")
                    ),
                    description = "Key content words mapped to canonical Strong's numbers in verse order"
                )
            )
        )
    }

    private val interlinearSystemInstruction by lazy {
        content {
            text(
                """
                You are a precise biblical interlinear concordance assistant using Strong's Exhaustive Concordance numbering.
                For Old Testament verses, output ONLY valid Hebrew/Aramaic Strong's numbers (H1 to H8674).
                For New Testament verses, output ONLY valid Greek Strong's numbers (G1 to G5624).
                List 6 to 16 key meaningful words from the verse in canonical order, accurately mapping each word/phrase in the provided verse text to its true Strong's number, original lemma, transliteration, pronunciation, concise gloss, and part of speech.
                Do not invent Strong's numbers. Only include well-established canonical entries.
                """.trimIndent()
            )
        }
    }

    private fun createInterlinearModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = interlinearSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = interlinearSystemInstruction
        )

    private val primaryInterlinearModel by lazy {
        createInterlinearModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackInterlinearModel by lazy {
        createInterlinearModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    fun isOldTestament(usfmBook: String): Boolean =
        OLD_TESTAMENT_USFM.contains(usfmBook.trim().uppercase(Locale.ROOT))

    fun normalizeStrongsNumber(raw: String): String? {
        val m = STRONGS_CODE_REGEX.matchEntire(raw.trim()) ?: return null
        val prefix = m.groupValues[1].uppercase(Locale.ROOT)
        val num = m.groupValues[2].toIntOrNull() ?: return null
        val max = if (prefix == "H") MAX_HEBREW_NUMBER else MAX_GREEK_NUMBER
        if (num !in 1..max) return null
        return "$prefix$num"
    }

    private fun verseKey(usfmBook: String, chapter: Int, verseNumber: Int): String =
        "${usfmBook.trim().uppercase(Locale.ROOT)}|$chapter|$verseNumber"

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.ROOT)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_AI_TIMEOUT_MS) { block(primaryInterlinearModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Strong's model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary Strong's model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_AI_TIMEOUT_MS) { block(fallbackInterlinearModel) }
    }

    fun getCachedVerseStrongs(
        context: Context,
        usfmBook: String,
        chapter: Int,
        verseNumber: Int
    ): List<StrongsWordEntry> {
        val key = verseKey(usfmBook, chapter, verseNumber)
        synchronized(lock) {
            verseCache[key]?.let { return it }
            val loaded = loadVerseFromPrefsLocked(context, key)
            if (loaded != null) verseCache[key] = loaded
            return loaded.orEmpty()
        }
    }

    suspend fun fetchVerseStrongs(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        verseNumber: Int,
        verseText: String,
        forceRefresh: Boolean = false
    ): Result<List<StrongsWordEntry>> = withContext(Dispatchers.IO) {
        val key = verseKey(book.usfmCode, chapter, verseNumber)
        if (!forceRefresh) {
            val cached = getCachedVerseStrongs(context, book.usfmCode, chapter, verseNumber)
            if (cached.isNotEmpty()) return@withContext Result.success(cached)
        }

        val isOt = isOldTestament(book.usfmCode)
        val testamentLabel = if (isOt) "Old Testament (use H# Hebrew/Aramaic numbers)" else "New Testament (use G# Greek numbers)"
        val prompt = buildString {
            appendLine("Verse: ${book.englishName} (${book.usfmCode}) $chapter:$verseNumber")
            appendLine("Testament: $testamentLabel")
            if (verseText.isNotBlank()) {
                appendLine("Verse Text: \"${verseText.take(600)}\"")
            }
            appendLine("Return the key Strong's concordance word entries as JSON.")
        }

        try {
            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            val entries = parseVerseStrongsJson(jsonString, isOt)
            if (entries.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException(
                        AppLanguageManager.tr(
                            "Tiada padanan nombor Strong ditemui untuk ayat ini.",
                            "No Strong's concordance entries could be resolved for this verse."
                        )
                    )
                )
            }
            synchronized(lock) {
                verseCache[key] = entries
                while (verseCache.size > MAX_CACHED_VERSES) {
                    val oldest = verseCache.keys.firstOrNull() ?: break
                    verseCache.remove(oldest)
                }
                persistVerseLocked(context, key, entries)
            }
            Result.success(entries)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Strong's interlinear request timed out", e)
            Result.failure(
                IllegalStateException(
                    AppLanguageManager.tr(
                        "Permintaan Strong's tamat masa. Sila cuba lagi.",
                        "Strong's lookup timed out. Please try again."
                    )
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch Strong's interlinear data", e)
            Result.failure(e)
        }
    }

    /**
     * Fetches authoritative Strong's definitions directly from Bolls Bible's public BDBT lexicon
     * (Brown-Driver-Briggs Hebrew Definitions & Thayer's Greek Definitions).
     */
    suspend fun fetchDefinitionOrSearch(
        context: Context,
        rawQuery: String,
        forceRefresh: Boolean = false
    ): Result<List<StrongsDefinition>> = withContext(Dispatchers.IO) {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return@withContext Result.success(emptyList())

        val normalizedCode = normalizeStrongsNumber(trimmed)
        val effectiveQuery = normalizedCode ?: trimmed
        val cacheKey = effectiveQuery.lowercase(Locale.ROOT)

        if (!forceRefresh) {
            synchronized(lock) {
                val cached = defCache[cacheKey] ?: loadDefsFromPrefsLocked(context, cacheKey)?.also {
                    defCache[cacheKey] = it
                }
                if (!cached.isNullOrEmpty()) return@withContext Result.success(cached)
            }
        }

        val encoded = URLEncoder.encode(effectiveQuery, "UTF-8").replace("+", "%20")
        val endpoint = "https://bolls.life/dictionary-definition/BDBT/$encoded/"
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = HTTP_TIMEOUT_MS
                readTimeout = HTTP_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android; AlkitabBibleApp)")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException(
                        AppLanguageManager.tr(
                            "Pelayan kamus Strong memulangkan ralat HTTP $code.",
                            "Strong's lexicon service returned HTTP $code."
                        )
                    )
                )
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val defs = parseBdbtJsonResponse(body)
            if (defs.isNotEmpty()) {
                synchronized(lock) {
                    defCache[cacheKey] = defs
                    while (defCache.size > MAX_CACHED_DEFS) {
                        val oldest = defCache.keys.firstOrNull() ?: break
                        defCache.remove(oldest)
                    }
                    persistDefsLocked(context, cacheKey, defs)
                }
            }
            Result.success(defs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query BDBT lexicon for '$effectiveQuery'", e)
            Result.failure(
                IllegalStateException(
                    e.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal menghubungi kamus BDBT Strong. Semak sambungan internet anda.",
                        "Failed to reach BDBT Strong's lexicon. Please check your internet connection."
                    )
                )
            )
        } finally {
            conn?.disconnect()
        }
    }

    internal fun parseVerseStrongsJson(rawJson: String, isOldTestament: Boolean): List<StrongsWordEntry> {
        if (rawJson.isBlank()) return emptyList()
        val array = runCatching {
            val trimmed = rawJson.trim()
            if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                JSONObject(trimmed).optJSONArray("words")
            }
        }.getOrNull() ?: return emptyList()

        val expectedPrefix = if (isOldTestament) "H" else "G"
        val out = mutableListOf<StrongsWordEntry>()
        val seenPair = HashSet<String>()

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val strongs = normalizeStrongsNumber(obj.optString("strongs")) ?: continue
            if (!strongs.startsWith(expectedPrefix)) continue
            val lemma = obj.optString("lemma").trim()
            val gloss = obj.optString("gloss").trim()
            val sourceWord = obj.optString("sourceWord").trim()
            val translit = obj.optString("transliteration").trim()
            val pron = obj.optString("pronunciation").trim()
            val pos = obj.optString("pos").trim()
            if (lemma.isBlank() && gloss.isBlank()) continue
            val dedupeKey = "$strongs|${sourceWord.lowercase(Locale.ROOT)}"
            if (!seenPair.add(dedupeKey)) continue
            out.add(
                StrongsWordEntry(
                    strongsNumber = strongs,
                    sourceWord = sourceWord,
                    lemma = lemma,
                    transliteration = translit,
                    pronunciation = pron,
                    gloss = gloss,
                    partOfSpeech = pos
                )
            )
        }
        return out
    }

    internal fun parseBdbtJsonResponse(rawJson: String): List<StrongsDefinition> {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) return emptyList()
        val array = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
        val out = LinkedHashMap<String, StrongsDefinition>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val topicRaw = obj.optString("topic").trim()
            val strongs = normalizeStrongsNumber(topicRaw) ?: topicRaw.uppercase(Locale.ROOT)
            if (strongs.isBlank()) continue
            val lexeme = obj.optString("lexeme").trim()
            val translit = obj.optString("transliteration").trim()
            val pron = obj.optString("pronunciation").trim()
            val shortDef = cleanLexiconHtml(obj.optString("short_definition"))
            val defText = cleanLexiconHtml(obj.optString("definition"))
            if (defText.isBlank() && shortDef.isBlank()) continue
            out.putIfAbsent(
                strongs,
                StrongsDefinition(
                    strongsNumber = strongs,
                    lexeme = lexeme,
                    transliteration = translit,
                    pronunciation = pron,
                    shortDefinition = shortDef,
                    definitionText = defText,
                    source = StrongsDefinition.SOURCE_BDBT
                )
            )
        }
        return out.values.toList()
    }

    internal fun cleanLexiconHtml(html: String): String {
        if (html.isBlank()) return ""
        return html
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</?(?:p|div|li|ol|ul|tr|h[1-6])\b[^>]*>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<[^>]+>"""), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace(Regex("""[ \t]+\n"""), "\n")
            .replace(Regex("""\n[ \t]+"""), "\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .replace(Regex("""[ \t]{2,}"""), " ")
            .trim()
    }

    private fun entryToJson(e: StrongsWordEntry): JSONObject = JSONObject().apply {
        put("s", e.strongsNumber)
        put("w", e.sourceWord)
        put("l", e.lemma)
        put("t", e.transliteration)
        put("p", e.pronunciation)
        put("g", e.gloss)
        put("pos", e.partOfSpeech)
    }

    private fun jsonToEntry(o: JSONObject): StrongsWordEntry? {
        val s = normalizeStrongsNumber(o.optString("s")) ?: return null
        return StrongsWordEntry(
            strongsNumber = s,
            sourceWord = o.optString("w"),
            lemma = o.optString("l"),
            transliteration = o.optString("t"),
            pronunciation = o.optString("p"),
            gloss = o.optString("g"),
            partOfSpeech = o.optString("pos")
        )
    }

    private fun defToJson(d: StrongsDefinition): JSONObject = JSONObject().apply {
        put("s", d.strongsNumber)
        put("l", d.lexeme)
        put("t", d.transliteration)
        put("p", d.pronunciation)
        put("sd", d.shortDefinition)
        put("dt", d.definitionText)
        put("src", d.source)
    }

    private fun jsonToDef(o: JSONObject): StrongsDefinition? {
        val s = o.optString("s").trim()
        if (s.isBlank()) return null
        return StrongsDefinition(
            strongsNumber = s,
            lexeme = o.optString("l"),
            transliteration = o.optString("t"),
            pronunciation = o.optString("p"),
            shortDefinition = o.optString("sd"),
            definitionText = o.optString("dt"),
            source = o.optString("src").ifBlank { StrongsDefinition.SOURCE_BDBT }
        )
    }

    private fun persistVerseLocked(context: Context, key: String, entries: List<StrongsWordEntry>) {
        val prefs = (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = runCatching {
            val raw = prefs.getString(KEY_VERSE_INTERLINEAR, null)
            if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
        }.getOrElse { JSONObject() }
        val arr = JSONArray()
        entries.forEach { arr.put(entryToJson(it)) }
        root.put(key, arr)
        while (root.length() > MAX_CACHED_VERSES) {
            val first = root.keys().asSequence().firstOrNull() ?: break
            root.remove(first)
        }
        prefs.edit { putString(KEY_VERSE_INTERLINEAR, root.toString()) }
    }

    private fun loadVerseFromPrefsLocked(context: Context, key: String): List<StrongsWordEntry>? {
        val prefs = (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_VERSE_INTERLINEAR, null) ?: return null
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val arr = root.optJSONArray(key) ?: return null
        val out = mutableListOf<StrongsWordEntry>()
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let(::jsonToEntry)?.let(out::add)
        }
        return out.ifEmpty { null }
    }

    private fun persistDefsLocked(context: Context, key: String, defs: List<StrongsDefinition>) {
        val prefs = (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = runCatching {
            val raw = prefs.getString(KEY_DEFINITIONS, null)
            if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
        }.getOrElse { JSONObject() }
        val arr = JSONArray()
        defs.forEach { arr.put(defToJson(it)) }
        root.put(key, arr)
        while (root.length() > MAX_CACHED_DEFS) {
            val first = root.keys().asSequence().firstOrNull() ?: break
            root.remove(first)
        }
        prefs.edit { putString(KEY_DEFINITIONS, root.toString()) }
    }

    private fun loadDefsFromPrefsLocked(context: Context, key: String): List<StrongsDefinition>? {
        val prefs = (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_DEFINITIONS, null) ?: return null
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val arr = root.optJSONArray(key) ?: return null
        val out = mutableListOf<StrongsDefinition>()
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let(::jsonToDef)?.let(out::add)
        }
        return out.ifEmpty { null }
    }
}
