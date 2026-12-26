package com.example.data

import android.content.Context
import androidx.core.content.edit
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
import java.util.Locale

data class BibleCrossReference(
    val usfmBook: String,
    val chapter: Int,
    val verseSpec: String,
    val targetVerseNumber: Int,
    val themeLabel: String = "",
    val source: String = SOURCE_TSK
) {
    val id: String
        get() = "${usfmBook.uppercase(Locale.ROOT)}|$chapter|${verseSpec.trim()}"

    fun formattedReference(
        translation: BibleTranslation,
        useEnglishBookName: Boolean = false
    ): String {
        val book = BibleVerseDetector.bookByUsfm(usfmBook) ?: return "$usfmBook $chapter:$verseSpec"
        val bookName = if (useEnglishBookName) book.englishName else book.displayNameFor(translation)
        return "$bookName $chapter:$verseSpec"
    }

    fun toDetectedMatch(): DetectedBibleVerseMatch {
        val book = BibleVerseDetector.bookByUsfm(usfmBook)
        val enName = book?.englishName ?: usfmBook
        val bmName = book?.malayName ?: enName
        val bdkName = book?.dusunName ?: bmName
        return DetectedBibleVerseMatch(
            start = 0,
            endExclusive = 0,
            displayText = "$enName $chapter:$verseSpec",
            canonicalEnglishRef = "$enName $chapter:$verseSpec",
            canonicalMalayRef = "$bmName $chapter:$verseSpec",
            canonicalDusunRef = "$bdkName $chapter:$verseSpec",
            usfmBook = usfmBook.uppercase(Locale.ROOT),
            chapter = chapter,
            verseSpec = verseSpec
        )
    }

    companion object {
        const val SOURCE_BIBLE_COM = "bible.com"
        const val SOURCE_TSK = "TSK"
    }
}

object BibleCrossReferenceRepository {

    private const val PREFS_NAME = "bible_cross_refs_v1"
    private const val KEY_BY_VERSE = "cross_refs_by_verse_json"
    private const val KEY_INLINE_BY_CHAPTER = "inline_cross_refs_by_chapter_json"
    private const val MAX_CACHED_VERSES = 300
    private const val MAX_CACHED_CHAPTERS = 60
    private const val AI_TIMEOUT_MS = 18_000L

    private val lock = Any()
    private val verseMemoryCache = LinkedHashMap<String, List<BibleCrossReference>>(64, 0.75f, true)
    private val inlineChapterMemoryCache = LinkedHashMap<String, Map<Int, List<BibleCrossReference>>>(24, 0.75f, true)

    private val _inlineRefsVersion = MutableStateFlow(0)
    val inlineRefsVersion: StateFlow<Int> = _inlineRefsVersion.asStateFlow()

    private val DATA_USFM_TAG_REGEX = Regex(
        """<([a-zA-Z0-9]+)\b([^>]*\bdata-usfm\s*=\s*["']([^"']+)["'][^>]*)>""",
        RegexOption.IGNORE_CASE
    )
    private val CROSS_REF_SPAN_REGEX = Regex(
        """<([a-zA-Z0-9]+)\b[^>]*\bclass\s*=\s*["']([^"']*)["'][^>]*>""",
        RegexOption.IGNORE_CASE
    )
    private val CROSS_REF_CLASS_TOKEN_REGEX = Regex(
        """^(?:[a-zA-Z0-9]*_)?(?:crossref|rq|x|xt)(?:__[a-zA-Z0-9]+)?$""",
        RegexOption.IGNORE_CASE
    )
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val FIRST_NUMBER_REGEX = Regex("""\d{1,3}""")

    private val aiSystemInstruction by lazy {
        content {
            text(
                """
                You are a precise Scripture cross-reference engine modeled on the Treasury of Scripture Knowledge (TSK).
                Given a Bible verse reference and text, return 6 to 12 genuine, widely recognized biblical cross-references.
                Output ONLY a valid JSON array with no markdown fences and no commentary.
                Each object must have exactly these fields:
                - "usfm": standard 3-character uppercase USFM book code (e.g., GEN, EXO, PSA, ISA, MAT, MRK, LUK, JHN, ACT, ROM, 1CO, 2CO, GAL, EPH, PHP, COL, HEB, JAS, 1PE, 1JN, REV)
                - "chapter": integer chapter number
                - "verse": verse number or short range string (e.g. "16" or "1-3")
                - "theme": concise 1-2 word relationship tag (e.g. "Parallel", "Quote", "Fulfillment", "Promise", "Contrast", "Echo", "Context", "Theme")
                Never include the source verse itself. Only output real canonical references.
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

    fun verseKey(usfmBook: String, chapter: Int, verseNumber: Int): String =
        "${usfmBook.trim().uppercase(Locale.ROOT)}|$chapter|$verseNumber"

    private fun chapterKey(usfmBook: String, chapter: Int): String =
        "${usfmBook.trim().uppercase(Locale.ROOT)}|$chapter"

    /**
     * Extracts real cross-reference markers embedded in bible.com SSR HTML before note tags are stripped.
     */
    fun extractInlineCrossRefsFromHtml(
        html: String,
        usfmBook: String,
        chapter: Int
    ): Map<Int, List<BibleCrossReference>> {
        if (html.isBlank()) return emptyMap()
        val cleanBook = usfmBook.trim().uppercase(Locale.ROOT)
        val result = linkedMapOf<Int, MutableList<BibleCrossReference>>()
        val verseRefPattern = Regex(
            """^${Regex.escape(cleanBook)}\.$chapter\.(\d+)(?:[a-z])?$""",
            RegexOption.IGNORE_CASE
        )

        var cursor = 0
        while (cursor < html.length) {
            val match = DATA_USFM_TAG_REGEX.find(html, cursor) ?: break
            val tagName = match.groupValues[1]
            val fullTag = match.value
            val usfmAttr = match.groupValues[3]
            val contentStart = match.range.last + 1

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
                cursor = contentStart
                continue
            }

            val balanced = extractBalancedInnerHtml(html, tagName, contentStart)
            if (balanced == null) {
                cursor = contentStart
                continue
            }

            val (innerHtml, nextCursor) = balanced
            val extractedTexts = extractCrossRefTexts(innerHtml)
            if (extractedTexts.isNotEmpty()) {
                val parsedRefs = mutableListOf<BibleCrossReference>()
                val primaryVerse = verseNumbers.first()
                for (rawText in extractedTexts) {
                    val detected = BibleVerseDetector.extractDetectedBibleVerses(rawText)
                    for (m in detected) {
                        val targetBook = BibleVerseDetector.bookByUsfm(m.usfmBook) ?: continue
                        val maxCh = BibleVerseDetector.chapterCountFor(targetBook.usfmCode)
                        if (m.chapter !in 1..maxCh) continue
                        val firstVerse = FIRST_NUMBER_REGEX.find(m.verseSpec)?.value?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                        if (targetBook.usfmCode.equals(cleanBook, ignoreCase = true) &&
                            m.chapter == chapter &&
                            firstVerse == primaryVerse
                        ) {
                            continue
                        }
                        parsedRefs.add(
                            BibleCrossReference(
                                usfmBook = targetBook.usfmCode,
                                chapter = m.chapter,
                                verseSpec = m.verseSpec.ifBlank { firstVerse.toString() },
                                targetVerseNumber = firstVerse,
                                themeLabel = "",
                                source = BibleCrossReference.SOURCE_BIBLE_COM
                            )
                        )
                    }
                }
                if (parsedRefs.isNotEmpty()) {
                    for (vNum in verseNumbers) {
                        val bucket = result.getOrPut(vNum) { mutableListOf() }
                        val existingIds = bucket.map { it.id }.toMutableSet()
                        for (ref in parsedRefs) {
                            if (existingIds.add(ref.id)) {
                                bucket.add(ref)
                            }
                        }
                    }
                }
            }
            cursor = nextCursor
        }
        return result.filterValues { it.isNotEmpty() }
    }

    fun extractAndStoreFromBibleComHtml(
        context: Context,
        html: String,
        usfmBook: String,
        chapter: Int
    ) {
        if (html.isBlank()) return
        val extracted = extractInlineCrossRefsFromHtml(html, usfmBook, chapter)
        if (extracted.isEmpty()) return
        val chKey = chapterKey(usfmBook, chapter)
        synchronized(lock) {
            val prev = inlineChapterMemoryCache[chKey].orEmpty()
            val merged = LinkedHashMap<Int, List<BibleCrossReference>>(prev)
            extracted.forEach { (verseNum, newRefs) ->
                val combined = LinkedHashMap<String, BibleCrossReference>()
                merged[verseNum]?.forEach { combined[it.id] = it }
                newRefs.forEach { combined[it.id] = it }
                merged[verseNum] = combined.values.toList()
            }
            inlineChapterMemoryCache[chKey] = merged
            while (inlineChapterMemoryCache.size > MAX_CACHED_CHAPTERS) {
                val oldest = inlineChapterMemoryCache.keys.firstOrNull() ?: break
                inlineChapterMemoryCache.remove(oldest)
            }
            persistInlineChapterMapLocked(context, chKey, merged)
        }
        _inlineRefsVersion.value = _inlineRefsVersion.value + 1
    }

    fun getChapterCrossRefCounts(
        context: Context,
        usfmBook: String,
        chapter: Int
    ): Map<Int, Int> {
        val cleanBook = usfmBook.trim().uppercase(Locale.ROOT)
        val chKey = chapterKey(cleanBook, chapter)
        val counts = HashMap<Int, Int>()

        synchronized(lock) {
            val inline = inlineChapterMemoryCache[chKey] ?: loadInlineChapterFromPrefsLocked(context, chKey)?.also {
                inlineChapterMemoryCache[chKey] = it
            }
            inline?.forEach { (verseNum, refs) ->
                if (refs.isNotEmpty()) counts[verseNum] = maxOf(counts[verseNum] ?: 0, refs.size)
            }

            val prefix = "$cleanBook|$chapter|"
            verseMemoryCache.forEach { (key, refs) ->
                if (key.startsWith(prefix) && refs.isNotEmpty()) {
                    val vNum = key.removePrefix(prefix).toIntOrNull() ?: return@forEach
                    counts[vNum] = maxOf(counts[vNum] ?: 0, refs.size)
                }
            }
        }
        return counts
    }

    fun getCachedCrossRefsForVerse(
        context: Context,
        usfmBook: String,
        chapter: Int,
        verseNumber: Int
    ): List<BibleCrossReference> {
        val vKey = verseKey(usfmBook, chapter, verseNumber)
        val chKey = chapterKey(usfmBook, chapter)
        synchronized(lock) {
            val combined = LinkedHashMap<String, BibleCrossReference>()
            val memVerse = verseMemoryCache[vKey] ?: loadVerseFromPrefsLocked(context, vKey)?.also {
                verseMemoryCache[vKey] = it
            }
            memVerse?.forEach { combined[it.id] = it }

            val inlineMap = inlineChapterMemoryCache[chKey] ?: loadInlineChapterFromPrefsLocked(context, chKey)?.also {
                inlineChapterMemoryCache[chKey] = it
            }
            inlineMap?.get(verseNumber)?.forEach {
                if (!combined.containsKey(it.id)) combined[it.id] = it
            }
            return combined.values.toList()
        }
    }

    suspend fun fetchCrossReferences(
        context: Context,
        book: BibleBookEntry,
        chapter: Int,
        verseNumber: Int,
        verseText: String,
        forceRefresh: Boolean = false
    ): Result<List<BibleCrossReference>> = withContext(Dispatchers.IO) {
        val existingCached = getCachedCrossRefsForVerse(context, book.usfmCode, chapter, verseNumber)
        val hasTsk = existingCached.any { it.source == BibleCrossReference.SOURCE_TSK }
        if (!forceRefresh && hasTsk) {
            return@withContext Result.success(existingCached)
        }
        if (!forceRefresh && existingCached.isNotEmpty() && verseText.isBlank()) {
            return@withContext Result.success(existingCached)
        }

        val prompt = buildString {
            appendLine("Source Verse: ${book.englishName} (${book.usfmCode}) $chapter:$verseNumber")
            if (verseText.isNotBlank()) {
                appendLine("Text: \"${verseText.take(450)}\"")
            }
            appendLine("Return 6 to 12 accurate TSK cross-references as a strict JSON array.")
        }

        val aiResponseText = try {
            withTimeout(AI_TIMEOUT_MS) {
                primaryAiModel.generateContent(prompt).text.orEmpty()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            try {
                withTimeout(AI_TIMEOUT_MS) {
                    fallbackAiModel.generateContent(prompt).text.orEmpty()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                ""
            }
        }

        val parsedTsk = parseCrossRefJsonArray(
            rawJson = aiResponseText,
            sourceUsfm = book.usfmCode,
            sourceChapter = chapter,
            sourceVerse = verseNumber
        )

        val merged = LinkedHashMap<String, BibleCrossReference>()
        existingCached.filter { it.source == BibleCrossReference.SOURCE_BIBLE_COM }
            .forEach { merged[it.id] = it }
        parsedTsk.forEach { ref ->
            if (!merged.containsKey(ref.id)) merged[ref.id] = ref
        }
        if (parsedTsk.isEmpty()) {
            existingCached.forEach { if (!merged.containsKey(it.id)) merged[it.id] = it }
        }

        val finalList = merged.values.toList()
        if (parsedTsk.isNotEmpty()) {
            val vKey = verseKey(book.usfmCode, chapter, verseNumber)
            synchronized(lock) {
                verseMemoryCache[vKey] = finalList
                while (verseMemoryCache.size > MAX_CACHED_VERSES) {
                    val oldest = verseMemoryCache.keys.firstOrNull() ?: break
                    verseMemoryCache.remove(oldest)
                }
                persistVerseListLocked(context, vKey, finalList)
            }
            _inlineRefsVersion.value = _inlineRefsVersion.value + 1
        }

        if (finalList.isNotEmpty()) {
            Result.success(finalList)
        } else {
            Result.failure(
                IllegalStateException(
                    AppLanguageManager.tr(
                        "Tiada rujukan silang dapat dimuatkan buat masa ini. Semak sambungan internet anda.",
                        "Could not load cross-references right now. Please check your internet connection."
                    )
                )
            )
        }
    }

    internal fun parseCrossRefJsonArray(
        rawJson: String,
        sourceUsfm: String,
        sourceChapter: Int,
        sourceVerse: Int
    ): List<BibleCrossReference> {
        val cleaned = rawJson
            .replace(Regex("""```(?:json)?"""), "")
            .replace("```", "")
            .trim()
        if (cleaned.isBlank()) return emptyList()
        val start = cleaned.indexOf('[')
        val end = cleaned.lastIndexOf(']')
        if (start < 0 || end <= start) return emptyList()
        val slice = cleaned.substring(start, end + 1)
        val array = runCatching { JSONArray(slice) }.getOrNull() ?: return emptyList()

        val result = LinkedHashMap<String, BibleCrossReference>()
        val srcBookClean = sourceUsfm.trim().uppercase(Locale.ROOT)
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val rawBook = obj.optString("usfm").trim().uppercase(Locale.ROOT)
            val book = BibleVerseDetector.bookByUsfm(rawBook) ?: continue
            val ch = obj.optInt("chapter", 0)
            val maxCh = BibleVerseDetector.chapterCountFor(book.usfmCode)
            if (ch !in 1..maxCh) continue

            val verseRaw = obj.optString("verse").trim()
                .replace('–', '-')
                .replace('—', '-')
                .replace(Regex("""[^\d,\-]"""), "")
            val firstVerse = FIRST_NUMBER_REGEX.find(verseRaw)?.value?.toIntOrNull()?.takeIf { it in 1..200 } ?: continue
            val cleanSpec = verseRaw.ifBlank { firstVerse.toString() }

            // Exclude self-reference
            if (book.usfmCode.equals(srcBookClean, ignoreCase = true) &&
                ch == sourceChapter &&
                firstVerse == sourceVerse &&
                !cleanSpec.contains('-') &&
                !cleanSpec.contains(',')
            ) {
                continue
            }

            val theme = obj.optString("theme").trim().take(28)
            val ref = BibleCrossReference(
                usfmBook = book.usfmCode,
                chapter = ch,
                verseSpec = cleanSpec,
                targetVerseNumber = firstVerse,
                themeLabel = theme,
                source = BibleCrossReference.SOURCE_TSK
            )
            result.putIfAbsent(ref.id, ref)
        }
        return result.values.toList()
    }

    private fun extractCrossRefTexts(innerHtml: String): List<String> {
        val out = mutableListOf<String>()
        var cursor = 0
        while (cursor < innerHtml.length) {
            val match = CROSS_REF_SPAN_REGEX.find(innerHtml, cursor) ?: break
            val tagName = match.groupValues[1]
            val classAttr = match.groupValues[2]
            val fullTag = match.value
            val contentStart = match.range.last + 1
            val isCrossRefClass = classAttr.split(Regex("""\s+""")).any { token ->
                CROSS_REF_CLASS_TOKEN_REGEX.matches(token.trim())
            }
            if (!isCrossRefClass || fullTag.endsWith("/>")) {
                cursor = contentStart
                continue
            }
            val balanced = extractBalancedInnerHtml(innerHtml, tagName, contentStart)
            if (balanced == null) {
                cursor = contentStart
                continue
            }
            val (spanInner, nextCursor) = balanced
            val plain = spanInner
                .replace(HTML_TAG_REGEX, " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (plain.isNotBlank()) out.add(plain)
            cursor = nextCursor
        }
        return out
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
                val end = html.indexOf("-->", lt + 4)
                idx = if (end < 0) html.length else end + 3
                continue
            }
            val gt = html.indexOf('>', lt + 1)
            if (gt < 0) return null
            val inside = html.substring(lt + 1, gt).trim()
            if (inside.startsWith("/")) {
                val closeName = inside.drop(1).trim().takeWhile { !it.isWhitespace() && it != '>' }
                if (closeName.equals(lowerTag, ignoreCase = true)) {
                    depth--
                    if (depth == 0) return html.substring(contentStartIndex, lt) to (gt + 1)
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

    private fun refToJson(ref: BibleCrossReference): JSONObject = JSONObject().apply {
        put("usfm", ref.usfmBook)
        put("ch", ref.chapter)
        put("vs", ref.verseSpec)
        put("tv", ref.targetVerseNumber)
        put("th", ref.themeLabel)
        put("src", ref.source)
    }

    private fun jsonToRef(obj: JSONObject): BibleCrossReference? {
        val usfm = obj.optString("usfm").trim().uppercase(Locale.ROOT)
        val ch = obj.optInt("ch", 0)
        val vs = obj.optString("vs").trim()
        val tv = obj.optInt("tv", FIRST_NUMBER_REGEX.find(vs)?.value?.toIntOrNull() ?: 1)
        if (usfm.isBlank() || ch <= 0 || vs.isBlank()) return null
        return BibleCrossReference(
            usfmBook = usfm,
            chapter = ch,
            verseSpec = vs,
            targetVerseNumber = tv.coerceAtLeast(1),
            themeLabel = obj.optString("th").trim(),
            source = obj.optString("src").ifBlank { BibleCrossReference.SOURCE_TSK }
        )
    }

    private fun persistVerseListLocked(context: Context, key: String, list: List<BibleCrossReference>) {
        val prefs = (context.applicationContext ?: context)
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = runCatching {
            val raw = prefs.getString(KEY_BY_VERSE, null)
            if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
        }.getOrElse { JSONObject() }

        val arr = JSONArray()
        list.forEach { arr.put(refToJson(it)) }
        root.put(key, arr)
        while (root.length() > MAX_CACHED_VERSES) {
            val first = root.keys().asSequence().firstOrNull() ?: break
            root.remove(first)
        }
        prefs.edit { putString(KEY_BY_VERSE, root.toString()) }
    }

    private fun loadVerseFromPrefsLocked(context: Context, key: String): List<BibleCrossReference>? {
        val prefs = (context.applicationContext ?: context)
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_BY_VERSE, null) ?: return null
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val arr = root.optJSONArray(key) ?: return null
        val out = mutableListOf<BibleCrossReference>()
        for (i in 0 until arr.length()) {
            val ref = arr.optJSONObject(i)?.let(::jsonToRef) ?: continue
            out.add(ref)
        }
        return out.ifEmpty { null }
    }

    private fun persistInlineChapterMapLocked(
        context: Context,
        chKey: String,
        map: Map<Int, List<BibleCrossReference>>
    ) {
        val prefs = (context.applicationContext ?: context)
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = runCatching {
            val raw = prefs.getString(KEY_INLINE_BY_CHAPTER, null)
            if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
        }.getOrElse { JSONObject() }

        val chObj = JSONObject()
        map.forEach { (vNum, refs) ->
            val arr = JSONArray()
            refs.forEach { arr.put(refToJson(it)) }
            chObj.put(vNum.toString(), arr)
        }
        root.put(chKey, chObj)
        while (root.length() > MAX_CACHED_CHAPTERS) {
            val first = root.keys().asSequence().firstOrNull() ?: break
            root.remove(first)
        }
        prefs.edit { putString(KEY_INLINE_BY_CHAPTER, root.toString()) }
    }

    private fun loadInlineChapterFromPrefsLocked(
        context: Context,
        chKey: String
    ): Map<Int, List<BibleCrossReference>>? {
        val prefs = (context.applicationContext ?: context)
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_INLINE_BY_CHAPTER, null) ?: return null
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val chObj = root.optJSONObject(chKey) ?: return null
        val out = linkedMapOf<Int, List<BibleCrossReference>>()
        chObj.keys().forEach { k ->
            val vNum = k.toIntOrNull() ?: return@forEach
            val arr = chObj.optJSONArray(k) ?: return@forEach
            val list = mutableListOf<BibleCrossReference>()
            for (i in 0 until arr.length()) {
                val ref = arr.optJSONObject(i)?.let(::jsonToRef) ?: continue
                list.add(ref)
            }
            if (list.isNotEmpty()) out[vNum] = list
        }
        return out.ifEmpty { null }
    }
}
