package com.example.data

import android.content.Context
import android.text.Html
import android.util.Xml
import androidx.core.content.edit
import androidx.core.text.HtmlCompat
import com.example.ui.i18n.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.regex.Pattern

data class PedomanDevotional(
    val dateKey: String,
    val displayDate: String,
    val title: String,
    val bibleReading: String = "",
    val bibleVerseQuote: String = "",
    val bodyParagraphs: List<String> = emptyList(),
    val prayerOrInsight: String = "",
    val ilhamHeading: String = "ILHAM",
    val ilhamParagraphs: List<String> = emptyList(),
    val bibleInAYear: String = "",
    val author: String = "",
    val imageUrl: String? = null,
    val sourceUrl: String = PedomanHarianRepository.BASE_URL,
    val fetchedAtMillis: Long = System.currentTimeMillis(),
    val exactDateMatched: Boolean = true,
    val cycleKey: String = PedomanKuchingClock.current6AmCycleKey()
)

sealed interface PedomanFetchResult {
    data class Success(
        val devotional: PedomanDevotional,
        val fromCache: Boolean
    ) : PedomanFetchResult

    data class NotFoundOrError(
        val dateKey: String,
        val message: String,
        val archiveUrl: String,
        val fallbackCached: PedomanDevotional? = null
    ) : PedomanFetchResult
}

object PedomanKuchingClock {
    val KUCHING_TIMEZONE: TimeZone = TimeZone.getTimeZone("Asia/Kuching")
    private val UTC_TIMEZONE: TimeZone = TimeZone.getTimeZone("UTC")
    const val DAILY_REFRESH_HOUR_24 = 6
    const val DAILY_REFRESH_MINUTE = 0

    fun nowCalendar(): Calendar = Calendar.getInstance(KUCHING_TIMEZONE)

    fun todayDateKey(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance(KUCHING_TIMEZONE).apply { timeInMillis = nowMillis }
        return formatDateKey(cal)
    }

    fun formatDateKey(cal: Calendar): String = String.format(
        Locale.US,
        "%04d-%02d-%02d",
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH)
    )

    fun parseDateKeyParts(dateKey: String): Triple<Int, Int, Int>? {
        val parts = dateKey.trim().split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return Triple(y, m, d)
    }

    fun shiftDateKey(dateKey: String, deltaDays: Int): String {
        val parts = parseDateKeyParts(dateKey) ?: return todayDateKey()
        val cal = Calendar.getInstance(KUCHING_TIMEZONE).apply {
            clear()
            set(parts.first, parts.second - 1, parts.third, 12, 0, 0)
            add(Calendar.DAY_OF_MONTH, deltaDays)
        }
        return formatDateKey(cal)
    }

    fun current6AmCycleKey(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance(KUCHING_TIMEZONE).apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        if (hour < DAILY_REFRESH_HOUR_24) {
            cal.add(Calendar.DAY_OF_MONTH, -1)
        }
        return "${formatDateKey(cal)}@0600"
    }

    fun millisUntilNext6AmKuching(nowMillis: Long = System.currentTimeMillis()): Long {
        val next = Calendar.getInstance(KUCHING_TIMEZONE).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, DAILY_REFRESH_HOUR_24)
            set(Calendar.MINUTE, DAILY_REFRESH_MINUTE)
            set(Calendar.SECOND, 15)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis + 5_000L) {
                add(Calendar.DAY_OF_MONTH, 1)
            }
        }
        return (next.timeInMillis - nowMillis).coerceAtLeast(15_000L)
    }

    fun dateKeyToUtcPickerMillis(dateKey: String): Long {
        val parts = parseDateKeyParts(dateKey) ?: parseDateKeyParts(todayDateKey())!!
        val cal = Calendar.getInstance(UTC_TIMEZONE).apply {
            clear()
            set(parts.first, parts.second - 1, parts.third, 0, 0, 0)
        }
        return cal.timeInMillis
    }

    fun utcPickerMillisToDateKey(utcMillis: Long): String {
        val cal = Calendar.getInstance(UTC_TIMEZONE).apply {
            timeInMillis = utcMillis
        }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun todayMaxUtcPickerMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val todayParts = parseDateKeyParts(todayDateKey(nowMillis))!!
        val cal = Calendar.getInstance(UTC_TIMEZONE).apply {
            clear()
            set(todayParts.first, todayParts.second - 1, todayParts.third, 23, 59, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun currentYearKuching(): Int = nowCalendar().get(Calendar.YEAR)

    fun formatDisplayDate(dateKey: String, lang: AppLanguage): String {
        val parts = parseDateKeyParts(dateKey) ?: return dateKey
        val cal = Calendar.getInstance(KUCHING_TIMEZONE).apply {
            clear()
            set(parts.first, parts.second - 1, parts.third, 12, 0, 0)
        }
        val formatter = SimpleDateFormat("EEEE, d MMMM yyyy", lang.locale).apply {
            timeZone = KUCHING_TIMEZONE
        }
        return formatter.format(cal.time)
    }

    fun formatShortChipDate(dateKey: String, lang: AppLanguage): String {
        val parts = parseDateKeyParts(dateKey) ?: return dateKey
        val cal = Calendar.getInstance(KUCHING_TIMEZONE).apply {
            clear()
            set(parts.first, parts.second - 1, parts.third, 12, 0, 0)
        }
        val formatter = SimpleDateFormat("d MMM", lang.locale).apply {
            timeZone = KUCHING_TIMEZONE
        }
        return formatter.format(cal.time)
    }

    fun formatKuchingTimestamp(millis: Long, lang: AppLanguage): String {
        val cal = Calendar.getInstance(KUCHING_TIMEZONE).apply { timeInMillis = millis }
        val formatter = SimpleDateFormat("d MMM, h:mm a", lang.locale).apply {
            timeZone = KUCHING_TIMEZONE
        }
        return "${formatter.format(cal.time)} GMT+8"
    }

    fun dateKeyToEpochMillis6Am(dateKey: String): Long {
        val parts = parseDateKeyParts(dateKey) ?: return System.currentTimeMillis()
        val cal = Calendar.getInstance(KUCHING_TIMEZONE).apply {
            clear()
            set(parts.first, parts.second - 1, parts.third, DAILY_REFRESH_HOUR_24, DAILY_REFRESH_MINUTE, 0)
        }
        return cal.timeInMillis
    }
}

object PedomanHarianCache {
    private const val PREFS_NAME = "pedoman_harian_cache_v5"
    private const val KEY_DEVOTIONALS_MAP = "devotionals_by_date_json"
    private const val KEY_LAST_AUTO_CYCLE = "last_auto_refresh_cycle"
    private const val KEY_LAST_AUTO_REFRESH_MILLIS = "last_auto_refresh_millis"
    private const val KEY_SCHEDULED_CYCLE_KEY = "scheduled_6am_cycle_key"
    private const val MAX_CACHED_ENTRIES = 45

    private val lock = Any()

    private fun prefs(context: Context) =
        (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun warmUp(context: Context) {
        synchronized(lock) {
            prefs(context).getString(KEY_LAST_AUTO_CYCLE, null)
        }
    }

    fun getLastAutoRefreshCycle(context: Context): String? =
        prefs(context).getString(KEY_LAST_AUTO_CYCLE, null)

    fun getLastAutoRefreshMillis(context: Context): Long =
        prefs(context).getLong(KEY_LAST_AUTO_REFRESH_MILLIS, 0L)

    fun markAutoRefreshCycleCompleted(context: Context, cycleKey: String, atMillis: Long = System.currentTimeMillis()) {
        prefs(context).edit {
            putString(KEY_LAST_AUTO_CYCLE, cycleKey)
            putLong(KEY_LAST_AUTO_REFRESH_MILLIS, atMillis)
        }
    }

    fun getScheduled6AmCycleKey(context: Context): String? =
        prefs(context).getString(KEY_SCHEDULED_CYCLE_KEY, null)

    fun setScheduled6AmCycleKey(context: Context, cycleKey: String) {
        prefs(context).edit {
            putString(KEY_SCHEDULED_CYCLE_KEY, cycleKey)
        }
    }

    fun getCachedDevotional(context: Context, dateKey: String): PedomanDevotional? = synchronized(lock) {
        val root = readMapLocked(context)
        val obj = root.optJSONObject(dateKey) ?: return null
        return fromJson(obj)
    }

    fun getAllCachedDevotionals(context: Context, limit: Int = 10): List<PedomanDevotional> = synchronized(lock) {
        val root = readMapLocked(context)
        val list = mutableListOf<PedomanDevotional>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val obj = root.optJSONObject(k) ?: continue
            val item = fromJson(obj) ?: continue
            if (item.title.isNotBlank() && item.bodyParagraphs.isNotEmpty()) {
                list.add(item)
            }
        }
        return list
            .sortedByDescending { it.dateKey }
            .take(limit)
    }

    fun saveDevotional(context: Context, devotional: PedomanDevotional) = synchronized(lock) {
        val root = readMapLocked(context)
        root.put(devotional.dateKey, toJson(devotional))

        if (root.length() > MAX_CACHED_ENTRIES) {
            val entries = mutableListOf<Pair<String, Long>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val ts = root.optJSONObject(k)?.optLong("fetchedAtMillis", 0L) ?: 0L
                entries.add(k to ts)
            }
            entries.sortedBy { it.second }
                .take((entries.size - MAX_CACHED_ENTRIES).coerceAtLeast(0))
                .forEach { (oldKey, _) -> root.remove(oldKey) }
        }

        prefs(context).edit {
            putString(KEY_DEVOTIONALS_MAP, root.toString())
        }
    }

    fun needsRefreshForDate(
        context: Context,
        dateKey: String,
        todayKey: String = PedomanKuchingClock.todayDateKey(),
        forceRefresh: Boolean = false
    ): Boolean {
        if (forceRefresh) return true
        val cached = getCachedDevotional(context, dateKey) ?: return true
        if (dateKey != todayKey) {
            return !cached.exactDateMatched || cached.bodyParagraphs.isEmpty()
        }
        val currentCycle = PedomanKuchingClock.current6AmCycleKey()
        return cached.cycleKey != currentCycle || !cached.exactDateMatched || cached.bodyParagraphs.isEmpty()
    }

    private fun readMapLocked(context: Context): JSONObject {
        val raw = prefs(context).getString(KEY_DEVOTIONALS_MAP, null).orEmpty()
        if (raw.isBlank()) return JSONObject()
        return runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
    }

    private fun toJson(item: PedomanDevotional): JSONObject = JSONObject().apply {
        put("dateKey", item.dateKey)
        put("displayDate", item.displayDate)
        put("title", item.title)
        put("bibleReading", item.bibleReading)
        put("bibleVerseQuote", item.bibleVerseQuote)
        put("bodyParagraphs", JSONArray(item.bodyParagraphs))
        put("prayerOrInsight", item.prayerOrInsight)
        put("ilhamHeading", item.ilhamHeading)
        put("ilhamParagraphs", JSONArray(item.ilhamParagraphs))
        put("bibleInAYear", item.bibleInAYear)
        put("author", item.author)
        put("imageUrl", item.imageUrl ?: JSONObject.NULL)
        put("sourceUrl", item.sourceUrl)
        put("fetchedAtMillis", item.fetchedAtMillis)
        put("exactDateMatched", item.exactDateMatched)
        put("cycleKey", item.cycleKey)
    }

    private fun fromJson(obj: JSONObject): PedomanDevotional? {
        val dateKey = obj.optString("dateKey").trim()
        val title = obj.optString("title").trim()
        if (dateKey.isEmpty() || title.isEmpty()) return null
        val bodyParagraphs = readStringArray(obj.optJSONArray("bodyParagraphs"))
        val ilhamParagraphs = readStringArray(obj.optJSONArray("ilhamParagraphs"))
        return PedomanDevotional(
            dateKey = dateKey,
            displayDate = obj.optString("displayDate").ifBlank { dateKey },
            title = title,
            bibleReading = obj.optString("bibleReading"),
            bibleVerseQuote = obj.optString("bibleVerseQuote"),
            bodyParagraphs = bodyParagraphs,
            prayerOrInsight = obj.optString("prayerOrInsight"),
            ilhamHeading = obj.optString("ilhamHeading").ifBlank { "ILHAM" },
            ilhamParagraphs = ilhamParagraphs,
            bibleInAYear = obj.optString("bibleInAYear"),
            author = obj.optString("author"),
            imageUrl = obj.optString("imageUrl").takeIf { it.isNotBlank() && it != "null" },
            sourceUrl = obj.optString("sourceUrl").ifBlank { PedomanHarianRepository.archiveUrlForDate(dateKey) },
            fetchedAtMillis = obj.optLong("fetchedAtMillis", 0L),
            exactDateMatched = obj.optBoolean("exactDateMatched", true),
            cycleKey = obj.optString("cycleKey")
        )
    }

    private fun readStringArray(arr: JSONArray?): List<String> = buildList {
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val p = arr.optString(i).trim()
                if (p.isNotEmpty()) add(p)
            }
        }
    }
}

object PedomanHarianRepository {
    const val BASE_URL = "https://pedomanharian.org/"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private data class RawFeedEntry(
        val title: String,
        val link: String,
        val pubDateKey: String?,
        val author: String,
        val htmlContent: String,
        val imageUrl: String?
    )

    fun archiveUrlForDate(dateKey: String): String {
        val parts = PedomanKuchingClock.parseDateKeyParts(dateKey) ?: return BASE_URL
        return String.format(Locale.US, "%s%04d/%02d/%02d/", BASE_URL, parts.first, parts.second, parts.third)
    }

    suspend fun fetchDevotional(
        context: Context,
        dateKey: String,
        lang: AppLanguage = AppLanguage.MS,
        forceRefresh: Boolean = false
    ): PedomanFetchResult = withContext(Dispatchers.IO) {
        val todayKey = PedomanKuchingClock.todayDateKey()
        val cached = PedomanHarianCache.getCachedDevotional(context, dateKey)
        if (!PedomanHarianCache.needsRefreshForDate(context, dateKey, todayKey, forceRefresh) && cached != null) {
            return@withContext PedomanFetchResult.Success(
                devotional = cached.copy(
                    displayDate = PedomanKuchingClock.formatDisplayDate(dateKey, lang)
                ),
                fromCache = true
            )
        }

        val isToday = dateKey == todayKey
        val archiveUrl = archiveUrlForDate(dateKey)
        val cycleKey = PedomanKuchingClock.current6AmCycleKey()

        val fetchedEntry: Pair<RawFeedEntry, Boolean>? = runCatching {
            findRemoteEntryForDate(dateKey = dateKey, isToday = isToday)
        }.getOrNull()

        if (fetchedEntry != null) {
            val (entry, exactMatch) = fetchedEntry
            val normalized = buildDevotionalFromEntry(
                entry = entry,
                requestedDateKey = dateKey,
                lang = lang,
                exactDateMatched = exactMatch,
                cycleKey = cycleKey
            )
            if (normalized.bodyParagraphs.isNotEmpty() || normalized.title.isNotBlank()) {
                PedomanHarianCache.saveDevotional(context, normalized)
                if (isToday) {
                    PedomanHarianCache.markAutoRefreshCycleCompleted(context, cycleKey)
                }
                return@withContext PedomanFetchResult.Success(
                    devotional = normalized,
                    fromCache = false
                )
            }
        }

        if (cached != null) {
            return@withContext PedomanFetchResult.Success(
                devotional = cached.copy(
                    displayDate = PedomanKuchingClock.formatDisplayDate(dateKey, lang)
                ),
                fromCache = true
            )
        }

        val friendlyMessage = if (lang == AppLanguage.EN) {
            if (isToday) {
                "Unable to load today's devotional from pedomanharian.org. Please check your internet connection and try again."
            } else {
                "No devotional archive could be loaded from pedomanharian.org for ${PedomanKuchingClock.formatDisplayDate(dateKey, lang)}."
            }
        } else {
            if (isToday) {
                "Tidak dapat memuatkan renungan hari ini daripada pedomanharian.org. Sila semak sambungan internet dan cuba lagi."
            } else {
                "Renungan daripada pedomanharian.org untuk tarikh ${PedomanKuchingClock.formatDisplayDate(dateKey, lang)} tidak ditemui atau gagal dimuatkan."
            }
        }

        PedomanFetchResult.NotFoundOrError(
            dateKey = dateKey,
            message = friendlyMessage,
            archiveUrl = archiveUrl,
            fallbackCached = null
        )
    }

    /**
     * Fetches today's devotional plus recent days from pedomanharian.org for the Main tab's
     * "Renungan" feed. Uses local cache when already fresh and enriches remote entries so
     * paragraphs, closing prayers, ILHAM sections, and author signatures are intact.
     */
    suspend fun fetchRecentDevotionals(
        context: Context,
        lang: AppLanguage = AppLanguage.MS,
        maxItems: Int = 7
    ): List<PedomanDevotional> = withContext(Dispatchers.IO) {
        val todayKey = PedomanKuchingClock.todayDateKey()
        val cycleKey = PedomanKuchingClock.current6AmCycleKey()

        // Ensure today's devotional is fresh for the 6:00 AM GMT+8 Kuching cycle
        runCatching {
            fetchDevotional(context = context, dateKey = todayKey, lang = lang, forceRefresh = false)
        }

        val remoteEntries = runCatching {
            val wpJson = httpGet("${BASE_URL}wp-json/wp/v2/posts?per_page=$maxItems&_embed=1")
            if (!wpJson.isNullOrBlank() && wpJson.trimStart().startsWith("[")) {
                parseWpPostsJson(wpJson)
            } else {
                val rssText = httpGet("${BASE_URL}feed/")
                if (!rssText.isNullOrBlank() && rssText.contains("<item", ignoreCase = true)) {
                    parseRssFeed(rssText)
                } else {
                    emptyList()
                }
            }
        }.getOrDefault(emptyList())

        for (entry in remoteEntries.take(maxItems)) {
            if (!hasUsableBody(entry)) continue
            val entryDateKey = entry.pubDateKey ?: todayKey
            if (entryDateKey > todayKey) continue
            val existing = PedomanHarianCache.getCachedDevotional(context, entryDateKey)
            val alreadyFresh = existing != null &&
                existing.exactDateMatched &&
                existing.bodyParagraphs.isNotEmpty() &&
                (entryDateKey != todayKey || existing.cycleKey == cycleKey)
            if (!alreadyFresh) {
                val enriched = runCatching { enrichFromWebPage(entry) }.getOrDefault(entry)
                val normalized = buildDevotionalFromEntry(
                    entry = enriched,
                    requestedDateKey = entryDateKey,
                    lang = lang,
                    exactDateMatched = true,
                    cycleKey = cycleKey
                )
                if (normalized.bodyParagraphs.isNotEmpty() || normalized.title.isNotBlank()) {
                    PedomanHarianCache.saveDevotional(context, normalized)
                }
            }
        }

        PedomanHarianCache.getAllCachedDevotionals(context, limit = maxItems)
            .filter { it.dateKey <= todayKey }
            .map { item ->
                item.copy(displayDate = PedomanKuchingClock.formatDisplayDate(item.dateKey, lang))
            }
    }

    private fun findRemoteEntryForDate(
        dateKey: String,
        isToday: Boolean
    ): Pair<RawFeedEntry, Boolean>? {
        val parts = PedomanKuchingClock.parseDateKeyParts(dateKey)

        // 1. WordPress Date-Archive RSS2 feed (/YYYY/MM/DD/?feed=rss2) -> enrich from full web page HTML
        if (parts != null) {
            val dateRssUrl = "${archiveUrlForDate(dateKey)}?feed=rss2"
            val rssText = httpGet(dateRssUrl)
            if (!rssText.isNullOrBlank() && rssText.contains("<item", ignoreCase = true)) {
                val items = parseRssFeed(rssText)
                val exact = items.firstOrNull { itemMatchesDate(it, dateKey) } ?: items.firstOrNull()
                if (exact != null && hasUsableBody(exact)) {
                    val enriched = enrichFromWebPage(exact)
                    return enriched to itemMatchesDate(enriched, dateKey)
                }
            }
        }

        // 2. WordPress REST API (/wp-json/wp/v2/posts) -> enrich from full web page HTML
        val prevDate = PedomanKuchingClock.shiftDateKey(dateKey, -1)
        val wpUrls = buildList {
            add("${BASE_URL}wp-json/wp/v2/posts?after=${prevDate}T15:59:59Z&before=${dateKey}T16:00:01Z&per_page=10&_embed=1")
            add("${BASE_URL}wp-json/wp/v2/posts?after=${dateKey}T00:00:00&before=${dateKey}T23:59:59&per_page=10&_embed=1")
            if (isToday) {
                add("${BASE_URL}wp-json/wp/v2/posts?per_page=10&_embed=1")
            }
        }
        for (wpUrl in wpUrls) {
            val jsonText = httpGet(wpUrl)
            if (!jsonText.isNullOrBlank() && jsonText.trimStart().startsWith("[")) {
                val entries = parseWpPostsJson(jsonText)
                val exact = entries.firstOrNull { itemMatchesDate(it, dateKey) }
                if (exact != null && hasUsableBody(exact)) {
                    val enriched = enrichFromWebPage(exact)
                    return enriched to true
                }
                if (isToday && wpUrl.contains("per_page=10&_embed=1") && !wpUrl.contains("after=")) {
                    val latest = entries.firstOrNull { hasUsableBody(it) }
                    if (latest != null) {
                        val enriched = enrichFromWebPage(latest)
                        return enriched to itemMatchesDate(enriched, dateKey)
                    }
                }
            }
        }

        // 3. Date-Archive HTML page (/YYYY/MM/DD/)
        if (parts != null) {
            val archiveHtml = httpGet(archiveUrlForDate(dateKey))
            if (!archiveHtml.isNullOrBlank()) {
                val parsedArchive = parseHtmlPageOrArchive(
                    html = archiveHtml,
                    pageUrl = archiveUrlForDate(dateKey),
                    expectedDateKey = dateKey
                )
                if (parsedArchive != null && hasUsableBody(parsedArchive)) {
                    return parsedArchive to (itemMatchesDate(parsedArchive, dateKey) || parsedArchive.pubDateKey == null)
                }
            }
        }

        // 4. Main RSS Feed (/feed/) -> enrich from full web page HTML
        val mainFeedText = httpGet("${BASE_URL}feed/")
        if (!mainFeedText.isNullOrBlank() && mainFeedText.contains("<item", ignoreCase = true)) {
            val feedItems = parseRssFeed(mainFeedText)
            val exactFromFeed = feedItems.firstOrNull { itemMatchesDate(it, dateKey) }
            if (exactFromFeed != null && hasUsableBody(exactFromFeed)) {
                val enriched = enrichFromWebPage(exactFromFeed)
                return enriched to true
            }
            if (isToday) {
                val latestFromFeed = feedItems.firstOrNull { hasUsableBody(it) }
                if (latestFromFeed != null) {
                    val enriched = enrichFromWebPage(latestFromFeed)
                    return enriched to itemMatchesDate(enriched, dateKey)
                }
            }
        }

        // 5. Homepage HTML (today fallback)
        if (isToday) {
            val homeHtml = httpGet(BASE_URL)
            if (!homeHtml.isNullOrBlank()) {
                val homeEntry = parseHtmlPageOrArchive(
                    html = homeHtml,
                    pageUrl = BASE_URL,
                    expectedDateKey = dateKey
                )
                if (homeEntry != null && hasUsableBody(homeEntry)) {
                    return homeEntry to itemMatchesDate(homeEntry, dateKey)
                }
            }
        }

        return null
    }

    /**
     * WordPress RSS feeds and WP-JSON often omit template-rendered closing prayers, "ILHAM" sections,
     * and author signatures that appear on the full article web page. Fetching the article permalink
     * ensures the full devotional (including paragraphs, closing prayer, ILHAM, and author) is preserved.
     */
    private fun enrichFromWebPage(entry: RawFeedEntry): RawFeedEntry {
        val link = entry.link.trim()
        if (link.isBlank() || !link.startsWith("http")) return entry
        val fullHtml = httpGet(link) ?: return entry
        val pageEntry = extractArticleFromHtml(fullHtml, link) ?: return entry
        val existingPlain = stripHtmlTags(entry.htmlContent)
        val pagePlain = stripHtmlTags(pageEntry.htmlContent)
        val pageHasExtraSections = pagePlain.contains("ILHAM", ignoreCase = true) ||
            pagePlain.contains("INSIGHT", ignoreCase = true) ||
            pagePlain.length >= existingPlain.length - 40
        return if (pageHasExtraSections && pagePlain.length >= 60) {
            pageEntry.copy(
                title = pageEntry.title.ifBlank { entry.title },
                pubDateKey = pageEntry.pubDateKey ?: entry.pubDateKey,
                author = pageEntry.author.ifBlank { entry.author },
                imageUrl = pageEntry.imageUrl ?: entry.imageUrl
            )
        } else {
            entry
        }
    }

    private fun hasUsableBody(entry: RawFeedEntry): Boolean =
        entry.title.isNotBlank() && stripHtmlTags(entry.htmlContent).length >= 60

    private fun itemMatchesDate(entry: RawFeedEntry, targetDateKey: String): Boolean {
        if (entry.pubDateKey == targetDateKey) return true
        val parts = PedomanKuchingClock.parseDateKeyParts(targetDateKey) ?: return false
        val slashDate = String.format(Locale.US, "/%04d/%02d/%02d/", parts.first, parts.second, parts.third)
        val dashDate = String.format(Locale.US, "%04d-%02d-%02d", parts.first, parts.second, parts.third)
        return entry.link.contains(slashDate) || entry.link.contains(dashDate)
    }

    private fun parseWpPostsJson(rawJson: String): List<RawFeedEntry> {
        val arr = runCatching { JSONArray(rawJson) }.getOrNull() ?: return emptyList()
        val results = mutableListOf<RawFeedEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val titleHtml = obj.optJSONObject("title")?.optString("rendered").orEmpty()
            val title = decodeHtmlEntities(stripHtmlTags(titleHtml))
            val link = obj.optString("link").ifBlank { BASE_URL }
            val dateRaw = obj.optString("date").ifBlank { obj.optString("date_gmt") }
            val pubDateKey = extractIsoDateKey(dateRaw)
            val contentHtml = obj.optJSONObject("content")?.optString("rendered")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optJSONObject("excerpt")?.optString("rendered").orEmpty()

            var author = ""
            var imageUrl: String? = null
            val embedded = obj.optJSONObject("_embedded")
            if (embedded != null) {
                val authors = embedded.optJSONArray("author")
                if (authors != null && authors.length() > 0) {
                    author = decodeHtmlEntities(authors.optJSONObject(0)?.optString("name").orEmpty())
                }
                val media = embedded.optJSONArray("wp:featuredmedia")
                if (media != null && media.length() > 0) {
                    imageUrl = media.optJSONObject(0)?.optString("source_url")
                        ?.takeIf { it.startsWith("http") }
                }
            }
            if (imageUrl == null) {
                imageUrl = extractFirstImageUrl(contentHtml)
            }

            if (title.isNotBlank() && contentHtml.isNotBlank()) {
                results.add(
                    RawFeedEntry(
                        title = title,
                        link = link,
                        pubDateKey = pubDateKey,
                        author = author,
                        htmlContent = contentHtml,
                        imageUrl = imageUrl
                    )
                )
            }
        }
        return results
    }

    private fun parseRssFeed(xmlText: String): List<RawFeedEntry> {
        val items = mutableListOf<RawFeedEntry>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xmlText.trimStart()))

            var eventType = parser.eventType
            var insideItem = false
            var title = ""
            var link = ""
            var pubDate = ""
            var author = ""
            var description = ""
            var contentEncoded = ""
            var mediaImage: String? = null

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.orEmpty().lowercase(Locale.US)
                        if (tag == "item") {
                            insideItem = true
                            title = ""
                            link = ""
                            pubDate = ""
                            author = ""
                            description = ""
                            contentEncoded = ""
                            mediaImage = null
                        } else if (insideItem) {
                            when (tag) {
                                "title" -> title = readNextTextSafe(parser)
                                "link" -> link = readNextTextSafe(parser)
                                "pubdate" -> pubDate = readNextTextSafe(parser)
                                "dc:creator", "author" -> if (author.isBlank()) author = readNextTextSafe(parser)
                                "content:encoded" -> contentEncoded = readNextTextSafe(parser)
                                "description" -> description = readNextTextSafe(parser)
                                "media:content", "media:thumbnail", "enclosure" -> {
                                    val urlAttr = parser.getAttributeValue(null, "url").orEmpty()
                                    val typeAttr = parser.getAttributeValue(null, "type").orEmpty()
                                    if (urlAttr.startsWith("http") &&
                                        (typeAttr.isEmpty() || typeAttr.startsWith("image/"))
                                    ) {
                                        mediaImage = urlAttr
                                    }
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.equals("item", ignoreCase = true) && insideItem) {
                            val chosenHtml = contentEncoded.ifBlank { description }
                            val resolvedImg = mediaImage ?: extractFirstImageUrl(chosenHtml)
                            if (title.isNotBlank() && chosenHtml.isNotBlank()) {
                                items.add(
                                    RawFeedEntry(
                                        title = decodeHtmlEntities(stripHtmlTags(title)),
                                        link = link.trim().ifBlank { BASE_URL },
                                        pubDateKey = parseRssDateToKuchingKey(pubDate),
                                        author = decodeHtmlEntities(stripHtmlTags(author)),
                                        htmlContent = chosenHtml,
                                        imageUrl = resolvedImg
                                    )
                                )
                            }
                            insideItem = false
                        }
                    }
                }
                eventType = parser.next()
            }
        }
        return items
    }

    private fun readNextTextSafe(parser: XmlPullParser): String {
        return runCatching { parser.nextText() }.getOrDefault("").trim()
    }

    private fun parseHtmlPageOrArchive(
        html: String,
        pageUrl: String,
        expectedDateKey: String
    ): RawFeedEntry? {
        val candidateArticleLink = findArticleLinkInHtml(html, expectedDateKey)
        if (candidateArticleLink != null && !urlsEqual(candidateArticleLink, pageUrl)) {
            val articleHtml = httpGet(candidateArticleLink)
            if (!articleHtml.isNullOrBlank()) {
                val extracted = extractArticleFromHtml(articleHtml, candidateArticleLink)
                if (extracted != null && hasUsableBody(extracted)) {
                    return extracted
                }
            }
        }
        return extractArticleFromHtml(html, pageUrl)
    }

    private fun urlsEqual(a: String, b: String): Boolean =
        a.trim().trimEnd('/').equals(b.trim().trimEnd('/'), ignoreCase = true)

    private fun findArticleLinkInHtml(html: String, expectedDateKey: String): String? {
        val parts = PedomanKuchingClock.parseDateKeyParts(expectedDateKey)
        if (parts != null) {
            val slashDate = String.format(Locale.US, "%04d/%02d/%02d", parts.first, parts.second, parts.third)
            val dateRegex = Regex(
                """href\s*=\s*["'](https?://(?:www\.)?pedomanharian\.org/$slashDate/[^"'?#\s]+/?)["']""",
                RegexOption.IGNORE_CASE
            )
            val directMatch = dateRegex.find(html)?.groupValues?.getOrNull(1)
            if (directMatch != null) return directMatch
        }

        val bookmarkRegex = Regex(
            """<a[^>]+(?:rel\s*=\s*["'][^"']*bookmark[^"']*["']|class\s*=\s*["'][^"']*(?:entry-title|post-title|read-more)[^"']*["'])[^>]*href\s*=\s*["'](https?://(?:www\.)?pedomanharian\.org/[^"'?#\s]+/?)["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        bookmarkRegex.find(html)?.groupValues?.getOrNull(1)?.let { return it }

        val articleHeadingRegex = Regex(
            """<(?:article|h2|h3)[^>]*>.*?<a[^>]+href\s*=\s*["'](https?://(?:www\.)?pedomanharian\.org/(?:20\d{2}/\d{2}/\d{2}/[^"'?#\s]+|renungan[^"'?#\s]*)/?)["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        return articleHeadingRegex.find(html)?.groupValues?.getOrNull(1)
    }

    private fun extractArticleFromHtml(html: String, pageUrl: String): RawFeedEntry? {
        val title = extractMetaContent(html, "property", "og:title")
            ?.replace(Regex("""\s*[-–|]\s*Pedoman Harian.*$""", RegexOption.IGNORE_CASE), "")
            ?: extractTagText(html, """<h1[^>]*class\s*=\s*["'][^"']*entry-title[^"']*["'][^>]*>(.*?)</h1>""")
            ?: extractTagText(html, """<h1[^>]*>(.*?)</h1>""")
            ?: extractTagText(html, """<title[^>]*>(.*?)</title>""")
                ?.replace(Regex("""\s*[-–|]\s*Pedoman Harian.*$""", RegexOption.IGNORE_CASE), "")
            ?: return null

        val publishedMeta = extractMetaContent(html, "property", "article:published_time")
            ?: extractTagAttribute(html, """<time[^>]*datetime\s*=\s*["']([^"']+)["']""")
        val pubDateKey = extractIsoDateKey(publishedMeta.orEmpty())

        val rawAuthor = extractMetaContent(html, "name", "author")
            ?: extractTagText(html, """<a[^>]*rel\s*=\s*["']author["'][^>]*>(.*?)</a>""")
            ?: extractTagText(html, """<span[^>]*class\s*=\s*["'][^"']*author[^"']*["'][^>]*>(.*?)</span>""")
            ?: ""
        val author = decodeHtmlEntities(stripHtmlTags(rawAuthor)).trim().takeUnless { isAuthorNoise(it) }.orEmpty()

        val ogImage = extractMetaContent(html, "property", "og:image")
            ?.takeIf { it.startsWith("http") }

        // Prefer the full <article> or <main> container (stripped of navigation/comments/share bars)
        // so sibling template blocks like the closing prayer, "ILHAM", and author signature are included!
        val articleOrMainBlock = extractTagInner(html, "article")
            ?.let { stripChromeBlocks(it) }
            ?: extractTagInner(html, "main")?.let { stripChromeBlocks(it) }

        val entryContentFallback = extractDivByClassPrefix(html, "entry-content")
            ?: extractDivByClassPrefix(html, "post-content")
            ?: extractDivByClassPrefix(html, "td-post-content")
            ?: extractDivByClassPrefix(html, "elementor-widget-theme-post-content")

        val chosenHtml = when {
            !articleOrMainBlock.isNullOrBlank() && stripHtmlTags(articleOrMainBlock).length >= 80 -> articleOrMainBlock
            !entryContentFallback.isNullOrBlank() -> entryContentFallback
            else -> extractMetaContent(html, "property", "og:description").orEmpty()
        }

        val finalImage = ogImage ?: extractFirstImageUrl(chosenHtml)
        if (title.isBlank() || chosenHtml.isBlank()) return null

        return RawFeedEntry(
            title = decodeHtmlEntities(stripHtmlTags(title)),
            link = pageUrl,
            pubDateKey = pubDateKey,
            author = decodeHtmlEntities(stripHtmlTags(author)),
            htmlContent = chosenHtml,
            imageUrl = finalImage
        )
    }

    private fun stripChromeBlocks(html: String): String {
        var result = html
            .replace(Regex("""<!--.*?-->""", setOf(RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<script\b[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<style\b[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<noscript\b[^>]*>.*?</noscript>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<svg\b[^>]*>.*?</svg>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<audio\b[^>]*>.*?</audio>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<nav\b[^>]*>.*?</nav>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<footer\b[^>]*>.*?</footer>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<form\b[^>]*>.*?</form>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        // Cut off at comment sections or related-post wrappers if present
        val cutoffMarkers = listOf(
            Regex("""<div[^>]+id\s*=\s*["']comments["']""", RegexOption.IGNORE_CASE),
            Regex("""<section[^>]+id\s*=\s*["']comments["']""", RegexOption.IGNORE_CASE),
            Regex("""<div[^>]+class\s*=\s*["'][^"']*(?:comments-area|comment-respond|jp-relatedposts|related-posts|post-navigation)[^"']*["']""", RegexOption.IGNORE_CASE)
        )
        var earliestCutoff = result.length
        cutoffMarkers.forEach { marker ->
            val match = marker.find(result)
            if (match != null && match.range.first < earliestCutoff && match.range.first > 100) {
                earliestCutoff = match.range.first
            }
        }
        if (earliestCutoff < result.length) {
            result = result.substring(0, earliestCutoff)
        }
        return result
    }

    private fun extractMetaContent(html: String, attrName: String, attrValue: String): String? {
        val pattern1 = Pattern.compile(
            """<meta[^>]*$attrName\s*=\s*["']${Pattern.quote(attrValue)}["'][^>]*content\s*=\s*["']([^"']+)["']""",
            Pattern.CASE_INSENSITIVE or Pattern.DOTALL
        )
        val m1 = pattern1.matcher(html)
        if (m1.find()) return decodeHtmlEntities(m1.group(1).orEmpty()).takeIf { it.isNotBlank() }

        val pattern2 = Pattern.compile(
            """<meta[^>]*content\s*=\s*["']([^"']+)["'][^>]*$attrName\s*=\s*["']${Pattern.quote(attrValue)}["']""",
            Pattern.CASE_INSENSITIVE or Pattern.DOTALL
        )
        val m2 = pattern2.matcher(html)
        if (m2.find()) return decodeHtmlEntities(m2.group(1).orEmpty()).takeIf { it.isNotBlank() }
        return null
    }

    private fun extractTagAttribute(html: String, regexStr: String): String? {
        val regex = Regex(regexStr, setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        return regex.find(html)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun extractTagText(html: String, regexStr: String): String? {
        val regex = Regex(regexStr, setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val raw = regex.find(html)?.groupValues?.getOrNull(1) ?: return null
        return decodeHtmlEntities(stripHtmlTags(raw)).takeIf { it.isNotBlank() }
    }

    private fun extractTagInner(html: String, tagName: String): String? {
        val regex = Regex(
            "<$tagName\\b[^>]*>(.*?)</$tagName>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        return regex.find(html)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    private fun extractDivByClassPrefix(html: String, className: String): String? {
        val startRegex = Regex(
            """<div\b[^>]*class\s*=\s*["'][^"']*\b$className\b[^"']*["'][^>]*>""",
            RegexOption.IGNORE_CASE
        )
        val match = startRegex.find(html) ?: return null
        val contentStart = match.range.last + 1
        var depth = 1
        var idx = contentStart
        val tagRegex = Regex("""<(/?)div\b[^>]*>""", RegexOption.IGNORE_CASE)
        while (idx < html.length && depth > 0) {
            val nextTag = tagRegex.find(html, idx) ?: break
            val isClosing = nextTag.groupValues[1] == "/"
            if (isClosing) {
                depth--
                if (depth == 0) {
                    return html.substring(contentStart, nextTag.range.first)
                }
            } else if (!nextTag.value.endsWith("/>")) {
                depth++
            }
            idx = nextTag.range.last + 1
        }
        return null
    }

    private fun htmlToCleanLines(htmlFragment: String): List<String> {
        val cleaned = htmlFragment
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(Regex("""<!--.*?-->""", setOf(RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<script\b[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<style\b[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<noscript\b[^>]*>.*?</noscript>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<audio\b[^>]*>.*?</audio>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<div[^>]*class=["'][^"']*(?:sharedaddy|jp-relatedposts|addtoany|social|share-buttons|post-share)[^"']*["'][^>]*>.*?</div>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            // Flatten whitespace *inside* HTML source formatting without merging block boundaries:
            .replace(Regex("""[ \t]*\n+[ \t]*"""), " ")
            // Now insert explicit newline markers ONLY at real HTML paragraph/block/line breaks:
            .replace(Regex("""<(?:br|hr)\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</(?:p|div|h[1-6]|li|blockquote|tr|section|figcaption)>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<(?:p|h[1-6]|li|blockquote)\b[^>]*>""", RegexOption.IGNORE_CASE), "\n")

        return cleaned
            .split('\n')
            .map { rawLine ->
                decodeHtmlEntities(stripHtmlTags(rawLine))
                    .replace(Regex("""^[<\-!\s>]*--?>\s*"""), "")
                    .replace(
                        Regex("""^\d{1,2}[/-]\d{1,2}[/-]\d{2,4}(?:\s*[|•·\-–]?\s*(?:[SMTWTFAISRKJ](?:\s+[SMTWTFAISRKJ]){5,6}|[SMTWTFAISRKJ]{6,7}))\s*"""),
                        ""
                    )
                    .replace(Regex("""[ \t\u00A0]+"""), " ")
                    .trim()
            }
            .filter { it.isNotBlank() }
    }

    private fun buildDevotionalFromEntry(
        entry: RawFeedEntry,
        requestedDateKey: String,
        lang: AppLanguage,
        exactDateMatched: Boolean,
        cycleKey: String
    ): PedomanDevotional {
        val blockQuotes = mutableListOf<String>()
        val quoteRegex = Regex("""<blockquote\b[^>]*>(.*?)</blockquote>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        quoteRegex.findAll(entry.htmlContent).forEach { m ->
            val q = htmlToCleanLines(m.groupValues[1])
                .filterNot { isUnwantedArtifactLine(it) }
                .joinToString("\n")
                .trim()
            if (q.isNotBlank()) blockQuotes.add(q)
        }

        val footerStopWords = listOf(
            "tinggalkan balasan",
            "leave a reply",
            "pos berkaitan",
            "related posts",
            "artikel berkaitan",
            "navigasi pos",
            "post navigation",
            "langgan buletin",
            "daftar buletin",
            "kembali ke senarai",
            "bacaan sebelumnya",
            "bacaan seterusnya"
        )
        val noiseExactLines = setOf(
            "kongsi ini:",
            "share this:",
            "kongsikan:",
            "cetak",
            "print",
            "emel",
            "email",
            "baca lagi",
            "read more",
            "lihat penulis lain",
            "lihat semua penulis",
            "see other authors",
            "muat turun mp3",
            "download mp3",
            "-->",
            "<!--"
        )

        val rawLines = htmlToCleanLines(entry.htmlContent)
        val bibleReading = extractDailyBibleReading(rawLines, footerStopWords)
        val allLines = mutableListOf<String>()
        var skipYearlyReadingContinuation = false
        for (line in rawLines) {
            val lower = line.lowercase(Locale.ROOT)
            if (footerStopWords.any { lower.startsWith(it) }) break
            if (skipYearlyReadingContinuation) {
                skipYearlyReadingContinuation = false
                if (looksLikeYearlyReadingContinuation(line)) {
                    continue
                }
            }
            if (lower in noiseExactLines ||
                lower.startsWith("© our daily bread") ||
                lower.startsWith("© pedoman harian") ||
                isUnwantedArtifactLine(line)
            ) {
                if (endsWithYearlyReadingHeading(lower)) {
                    skipYearlyReadingContinuation = true
                }
                continue
            }
            allLines.add(line)
        }

        var bibleVerseQuote = ""
        val bibleInAYear = ""
        var resolvedAuthor = entry.author.trim().takeUnless { isAuthorNoise(it) }.orEmpty()
        var ilhamHeading = "ILHAM"
        val bodyParagraphs = mutableListOf<String>()
        val prayerCandidates = mutableListOf<String>()
        val ilhamRawParagraphs = mutableListOf<String>()
        var inIlhamSection = false

        for (line in allLines) {
            val lower = line.lowercase(Locale.ROOT)

            if (line.equals(entry.title, ignoreCase = true) && bodyParagraphs.isEmpty() && !inIlhamSection) {
                continue
            }

            if (!inIlhamSection && (
                    line.equals("ILHAM", ignoreCase = true) ||
                        line.equals("INSIGHT", ignoreCase = true) ||
                        lower.startsWith("ilham:") ||
                        lower.startsWith("insight:")
                    )
            ) {
                inIlhamSection = true
                ilhamHeading = if (line.equals("INSIGHT", ignoreCase = true) || lower.startsWith("insight:")) {
                    "INSIGHT"
                } else {
                    "ILHAM"
                }
                val afterColon = if (":" in line) line.substringAfter(":").trim() else ""
                if (afterColon.isNotBlank() && !isUnwantedArtifactLine(afterColon)) {
                    ilhamRawParagraphs.add(afterColon)
                }
                continue
            }

            if (inIlhamSection) {
                ilhamRawParagraphs.add(line)
                continue
            }

            when {
                isReadingMetadataLine(lower) -> {
                    // Intentionally omitted from devotional card (shortcode / Baca / Bacaan Alkitab Setahun / MP3 chrome)
                }
                bibleVerseQuote.isEmpty() && (
                    lower.startsWith("ayat kunci:") ||
                        lower.startsWith("ayat hafalan:") ||
                        lower.startsWith("ayat tema:") ||
                        lower.startsWith("firman tuhan:")
                    ) -> {
                    bibleVerseQuote = line.substringAfter(":").trim().ifBlank { line }
                }
                lower.startsWith("doa:") ||
                    lower.startsWith("pokok doa:") ||
                    lower.startsWith("wawasan:") ||
                    lower.startsWith("renungkan:") ||
                    lower.startsWith("fikirkan:") -> {
                    prayerCandidates.add(line)
                }
                resolvedAuthor.isBlank() && lower.startsWith("oleh ") && line.length <= 60 -> {
                    val candidate = line.removePrefix("Oleh ").removePrefix("oleh ").trim()
                    if (!isAuthorNoise(candidate)) {
                        resolvedAuthor = candidate
                    }
                }
                else -> {
                    bodyParagraphs.add(line)
                }
            }
        }

        // Remove any trailing author signature from ILHAM or from bodyParagraphs
        if (ilhamRawParagraphs.size >= 2) {
            val maybeAuthor = ilhamRawParagraphs.last()
            if (looksLikeAuthorSignature(maybeAuthor)) {
                resolvedAuthor = maybeAuthor.removePrefix("Oleh ").removePrefix("oleh ").trim()
                ilhamRawParagraphs.removeAt(ilhamRawParagraphs.lastIndex)
            }
        }
        if (bodyParagraphs.size >= 2 &&
            looksLikeAuthorSignature(bodyParagraphs.last()) &&
            !looksLikeClosingPrayer(bodyParagraphs.last())
        ) {
            val maybeAuthor = bodyParagraphs.last()
            if (resolvedAuthor.isBlank()) {
                resolvedAuthor = maybeAuthor.removePrefix("Oleh ").removePrefix("oleh ").trim()
            }
            bodyParagraphs.removeAt(bodyParagraphs.lastIndex)
        }

        // Detect closing prayer right at the end of bodyParagraphs (even when it does not start with "Doa:")
        if (prayerCandidates.isEmpty() && bodyParagraphs.size >= 2) {
            val lastBody = bodyParagraphs.last()
            if ((lastBody.equals("Amin.", ignoreCase = true) || lastBody.equals("Amen.", ignoreCase = true) ||
                    lastBody.equals("Amin", ignoreCase = true) || lastBody.equals("Amen", ignoreCase = true)) &&
                bodyParagraphs.size >= 3 &&
                looksLikeClosingPrayer(bodyParagraphs[bodyParagraphs.lastIndex - 1])
            ) {
                val combinedPrayer = "${bodyParagraphs[bodyParagraphs.lastIndex - 1]} $lastBody"
                prayerCandidates.add(combinedPrayer)
                bodyParagraphs.removeAt(bodyParagraphs.lastIndex)
                bodyParagraphs.removeAt(bodyParagraphs.lastIndex)
            } else if (looksLikeClosingPrayer(lastBody)) {
                prayerCandidates.add(lastBody)
                bodyParagraphs.removeAt(bodyParagraphs.lastIndex)
            }
        }

        // Fallback: check blockquotes for an explicit closing prayer
        if (prayerCandidates.isEmpty()) {
            val quotePrayer = blockQuotes.lastOrNull { looksLikeClosingPrayer(it) }
            if (quotePrayer != null) {
                prayerCandidates.add(quotePrayer)
            }
        }

        // If a blockquote wasn't the closing prayer itself and no explicit Ayat Kunci was found, use it cleanly
        val prayerText = prayerCandidates.joinToString("\n\n").trim()
        if (bibleVerseQuote.isBlank() && blockQuotes.isNotEmpty()) {
            val candidateQuote = blockQuotes.first()
            if (candidateQuote != prayerText && !looksLikeClosingPrayer(candidateQuote)) {
                bibleVerseQuote = candidateQuote
            }
        }

        // Deduplicate prayer/verse if already extracted into dedicated section
        val cleanedBody = bodyParagraphs
            .filter { p -> p != bibleVerseQuote && p != prayerText }
            .distinct()

        if (cleanedBody.isEmpty() && bibleVerseQuote.isNotBlank()) {
            return PedomanDevotional(
                dateKey = requestedDateKey,
                displayDate = PedomanKuchingClock.formatDisplayDate(
                    if (exactDateMatched) requestedDateKey else (entry.pubDateKey ?: requestedDateKey),
                    lang
                ),
                title = entry.title.ifBlank { "Pedoman Harian" },
                bibleReading = bibleReading,
                bibleVerseQuote = "",
                bodyParagraphs = listOf(bibleVerseQuote),
                prayerOrInsight = prayerText,
                ilhamHeading = ilhamHeading,
                ilhamParagraphs = ilhamRawParagraphs.distinct(),
                bibleInAYear = bibleInAYear,
                author = resolvedAuthor,
                imageUrl = entry.imageUrl,
                sourceUrl = entry.link.ifBlank { archiveUrlForDate(requestedDateKey) },
                fetchedAtMillis = System.currentTimeMillis(),
                exactDateMatched = exactDateMatched,
                cycleKey = cycleKey
            )
        }

        val resolvedDateKey = if (exactDateMatched) requestedDateKey else (entry.pubDateKey ?: requestedDateKey)

        return PedomanDevotional(
            dateKey = requestedDateKey,
            displayDate = PedomanKuchingClock.formatDisplayDate(resolvedDateKey, lang),
            title = entry.title.ifBlank { "Pedoman Harian" },
            bibleReading = bibleReading,
            bibleVerseQuote = bibleVerseQuote,
            bodyParagraphs = cleanedBody,
            prayerOrInsight = prayerText,
            ilhamHeading = ilhamHeading,
            ilhamParagraphs = ilhamRawParagraphs.distinct(),
            bibleInAYear = bibleInAYear,
            author = resolvedAuthor,
            imageUrl = entry.imageUrl,
            sourceUrl = entry.link.ifBlank { archiveUrlForDate(requestedDateKey) },
            fetchedAtMillis = System.currentTimeMillis(),
            exactDateMatched = exactDateMatched,
            cycleKey = cycleKey
        )
    }

    internal fun extractDailyBibleReading(
        rawLines: List<String>,
        footerStopWords: List<String> = emptyList()
    ): String {
        val readingPrefixRegex = Regex("""(?i)^(?:baca|bacaan|pembacaan|nas)\s*:\s*(.*)$""")
        val trailingMetadataRegex = Regex(
            """(?i)\s*(?:\||•|·|\b(?:baca(?:an)?\s+(?:alkitab\s+)?(?:dalam\s+)?(?:setahun|tahunan|1\s*tahun)|alkitab\s+(?:dalam\s+)?(?:setahun|tahunan)|bible\s+in\s+a\s+year|muat\s+turun\s+mp3|download\s+mp3)\b).*$"""
        )
        for (i in rawLines.indices) {
            val line = rawLines[i].trim()
            if (line.isEmpty()) continue
            val lower = line.lowercase(Locale.ROOT)
            if (footerStopWords.any { lower.startsWith(it) }) break
            if (lower.startsWith("bacaan alkitab") ||
                lower.startsWith("baca alkitab") ||
                lower.startsWith("alkitab dalam setahun") ||
                lower.startsWith("alkitab setahun") ||
                lower.startsWith("alkitab tahunan") ||
                lower.startsWith("bacaan setahun") ||
                lower.startsWith("bacaan tahunan") ||
                lower.startsWith("bacaan 1 tahun") ||
                lower.startsWith("bible in a year")
            ) {
                continue
            }
            val match = readingPrefixRegex.matchEntire(line) ?: continue
            var candidate = match.groupValues[1].trim()
            if (candidate.isEmpty() && i + 1 < rawLines.size) {
                candidate = rawLines[i + 1].trim()
            }
            candidate = candidate
                .replace(trailingMetadataRegex, "")
                .trim()
                .trimEnd('|', ';', ',', '•', '·', '–', '-')
                .trim()
            if (candidate.isNotBlank() &&
                !candidate.startsWith("-->") &&
                !candidate.startsWith("<!--")
            ) {
                return candidate
            }
        }
        return ""
    }

    private fun endsWithYearlyReadingHeading(lower: String): Boolean {
        val cleaned = lower.trimEnd('|', ' ', ':', '•', '·', '–', '-')
        return cleaned.endsWith("bacaan alkitab setahun") ||
            cleaned.endsWith("baca alkitab setahun") ||
            cleaned.endsWith("bacaan alkitab tahunan") ||
            cleaned.endsWith("baca alkitab tahunan") ||
            cleaned.endsWith("bacaan alkitab") ||
            cleaned.endsWith("alkitab dalam setahun") ||
            cleaned.endsWith("bible in a year")
    }

    private fun looksLikeYearlyReadingContinuation(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.length > 90) return false
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.startsWith("setahun:") || lower.startsWith("tahunan:")) return true
        if (trimmed.endsWith(".") || trimmed.endsWith("!") || trimmed.endsWith("?") || trimmed.contains('[')) {
            return false
        }
        return trimmed.any { it.isDigit() } && !trimmed.contains(':')
    }

    private fun isReadingMetadataLine(lower: String): Boolean {
        return lower.startsWith("baca:") ||
            lower.startsWith("baca :") ||
            lower.startsWith("baca alkitab") ||
            lower.startsWith("bacaan alkitab") ||
            lower.startsWith("bacaan:") ||
            lower.startsWith("bacaan :") ||
            lower.startsWith("pembacaan:") ||
            lower.startsWith("nas:") ||
            lower.startsWith("alkitab dalam setahun") ||
            lower.startsWith("alkitab setahun") ||
            lower.startsWith("alkitab tahunan") ||
            lower.startsWith("bacaan setahun") ||
            lower.startsWith("bacaan tahunan") ||
            lower.startsWith("bacaan 1 tahun") ||
            lower.startsWith("setahun:") ||
            lower.startsWith("tahunan:") ||
            lower.startsWith("bible in a year") ||
            lower.contains("| bacaan alkitab setahun") ||
            lower.contains("bacaan alkitab setahun:") ||
            lower.contains("baca alkitab tahunan") ||
            lower.contains("bacaan alkitab tahunan")
    }

    private fun isUnwantedArtifactLine(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return true
        val lower = trimmed.lowercase(Locale.ROOT)
        if (trimmed.startsWith("-->") || trimmed.startsWith("<!--") || trimmed == "->") return true
        if (lower.contains("muat turun mp3") ||
            lower.contains("download mp3") ||
            lower.contains("muat turun audio") ||
            lower.contains("download audio")
        ) {
            return true
        }
        if (lower.contains("lihat penulis lain") ||
            lower.contains("lihat penulis-penulis lain") ||
            lower.contains("lihat semua penulis") ||
            lower.contains("see other authors") ||
            lower.contains("more from this author")
        ) {
            return true
        }
        if (isReadingMetadataLine(lower)) return true
        // Strip date + weekday strip bars from pedomanharian.org (e.g. "10/12/2026 S M T W T F S", "10/12/2026", "S M T W T F S", "AISRKJS")
        if (Regex("""^\d{1,2}[/-]\d{1,2}[/-]\d{2,4}(?:\s*[|•·\-–]?\s*(?:[SMTWTFAISRKJ](?:\s+[SMTWTFAISRKJ]){5,6}|[SMTWTFAISRKJ]{6,7}))?$""").matches(trimmed)) {
            return true
        }
        if (Regex("""^[SMTWTFAISRKJ](?:\s+[SMTWTFAISRKJ]){5,6}$""").matches(trimmed)) {
            return true
        }
        // Strip short uppercase alphanumeric template codes (e.g., "AISRKJS", "SMTWTFS") without touching "ILHAM" / "INSIGHT"
        if (!trimmed.equals("ILHAM", ignoreCase = true) &&
            !trimmed.equals("INSIGHT", ignoreCase = true) &&
            Regex("""^[A-Z0-9_-]{3,16}$""").matches(trimmed)
        ) {
            return true
        }
        return false
    }

    private fun isAuthorNoise(author: String): Boolean {
        val trimmed = author.trim()
        if (trimmed.isEmpty()) return true
        val lower = trimmed.lowercase(Locale.ROOT)
        return lower.contains("lihat penulis") ||
            lower.contains("other author") ||
            lower.contains("muat turun") ||
            lower.contains("mp3") ||
            lower.contains("-->") ||
            lower.contains("<!--") ||
            Regex("""^[A-Z0-9_-]{3,16}$""").matches(trimmed)
    }

    private fun looksLikeClosingPrayer(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 550) return false
        // Exclude Bible verse quotes ending with a reference bracket like "[ Imamat 19:34 ]"
        if (Regex("""\[\s*[^\]]*\d+:\d+[^\]]*\]\s*$""").containsMatchIn(trimmed)) return false

        val unquoted = trimmed
            .trimStart('"', '“', '”', '‘', '’', '\'')
            .trim()
        val lower = unquoted.lowercase(Locale.ROOT)

        val directVocativeStarters = listOf(
            "bapa,", "ya bapa",
            "tuhan,", "tuhan yesus,", "tuhan yesus yang", "ya tuhan",
            "allah,", "ya allah", "yesus,", "ya yesus", "roh kudus,",
            "terima kasih tuhan", "terima kasih bapa", "terima kasih, bapa", "terima kasih, tuhan",
            "terima kasih ya", "syukur kepada-mu", "segala syukur",
            "dear god", "father,", "lord,", "heavenly father"
        )
        if (directVocativeStarters.any { lower.startsWith(it) }) return true

        val addressesGodSecondPerson = lower.contains("-mu") ||
            lower.contains("engkau") ||
            lower.contains("tuhan") ||
            lower.contains("bapa") ||
            lower.contains("yesus") ||
            lower.contains("allah") ||
            lower.contains("lord") ||
            lower.contains("father") ||
            lower.contains("god")

        val imperativePrayerStarters = listOf(
            "bapa ", "tuhan ", "allah ",
            "tolonglah ", "bantulah ", "ajarlah ", "pimpinlah ", "bimbinglah ",
            "kuatkanlah ", "jadikanlah ", "bukalah ", "berkatilah ", "ampunilah ",
            "pakailah ", "kurniakanlah ", "ingatkanlah ", "tunjukkanlah ",
            "mampukanlah ", "gerakkanlah ", "sentuhlah ", "lindungilah ",
            "terima kasih ", "semoga ", "kiranya ",
            "help me ", "help us ", "teach me ", "teach us ", "thank you "
        )
        if (imperativePrayerStarters.any { lower.startsWith(it) } && addressesGodSecondPerson) {
            return true
        }

        val isQuoted = trimmed.startsWith("”") || trimmed.startsWith("“") || trimmed.startsWith("\"")
        val endsWithAmen = lower.endsWith("amin.") || lower.endsWith("amin") ||
            lower.endsWith("amen.") || lower.endsWith("amen")

        return (isQuoted || endsWithAmen) && addressesGodSecondPerson
    }

    private fun looksLikeAuthorSignature(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.length !in 3..55) return false
        if (isAuthorNoise(trimmed) || isUnwantedArtifactLine(trimmed)) return false
        if (trimmed.endsWith(".") || trimmed.endsWith("!") || trimmed.endsWith("?") || trimmed.endsWith(",")) {
            return false
        }
        val words = trimmed.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (words.size !in 1..5) return false
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.startsWith("http") || lower.contains(":")) return false
        return true
    }

    private fun extractFirstImageUrl(html: String): String? {
        val imgRegex = Regex("""<img[^>]+src\s*=\s*["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
        for (match in imgRegex.findAll(html)) {
            val url = match.groupValues[1]
            val lower = url.lowercase(Locale.ROOT)
            if (!lower.contains("emoji") &&
                !lower.contains("gravatar") &&
                !lower.contains("avatar") &&
                !lower.contains("1x1") &&
                !lower.endsWith(".svg")
            ) {
                return url
            }
        }
        return null
    }

    private fun extractIsoDateKey(raw: String): String? {
        val m = Regex("""(\d{4}-\d{2}-\d{2})""").find(raw) ?: return null
        return m.groupValues[1]
    }

    private fun parseRssDateToKuchingKey(raw: String): String? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, d MMM yyyy HH:mm:ss Z",
            "dd MMM yyyy HH:mm:ss Z",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.parse(clean)
            }.getOrNull()
            if (parsed != null) {
                return PedomanKuchingClock.todayDateKey(parsed.time)
            }
        }
        return extractIsoDateKey(clean)
    }

    private fun stripHtmlTags(html: String): String =
        html.replace(Regex("""<[^>]+>"""), " ")

    private fun decodeHtmlEntities(input: String): String {
        if (input.isBlank()) return ""
        return runCatching {
            HtmlCompat.fromHtml(input, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
        }.getOrElse {
            @Suppress("DEPRECATION")
            Html.fromHtml(input).toString().trim()
        }
    }

    private fun httpGet(urlString: String): String? {
        var currentUrl = urlString
        var redirects = 0
        while (redirects < 4) {
            val conn = (URL(currentUrl).openConnection() as? HttpURLConnection) ?: return null
            try {
                conn.instanceFollowRedirects = true
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.requestMethod = "GET"
                conn.setRequestProperty("User-Agent", USER_AGENT)
                conn.setRequestProperty("Accept", "application/json, application/rss+xml, application/xml, text/html, */*")
                conn.setRequestProperty("Accept-Language", "ms-MY,ms;q=0.9,en;q=0.8")
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: return null
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    return null
                }
                return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
        return null
    }
}
