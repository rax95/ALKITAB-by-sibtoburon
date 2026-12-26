package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatColorReset
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.MenuBook
import com.example.ui.components.BibleBottomStudyBarState
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BibleCanonNavigator
import com.example.data.BibleChapterFetchResult
import com.example.data.BibleCrossReferenceRepository
import com.example.data.BibleNavigationHistoryEntry
import com.example.data.BibleTranslation
import com.example.data.BibleVerseDetector
import com.example.data.BibleVerseHighlight
import com.example.data.BibleVerseNote
import com.example.data.BibleVerseRepository
import com.example.data.CustomBibleTranslation
import com.example.data.CustomBibleTranslationManager
import com.example.data.SavedBibleVerse
import com.example.data.displayNameFor
import com.example.ui.components.BibleChapterPage
import com.example.ui.components.BibleChapterPageState
import com.example.ui.components.BibleColorWheelDialog
import com.example.ui.components.BibleCrossReferencesSheet
import com.example.ui.components.BibleStrongsSheet
import com.example.ui.components.BibleVerseAiCard
import com.example.ui.components.BibleVerseNoteDialog
import com.example.ui.components.ColorWheelIcon
import com.example.ui.components.ExpressivePageHeader
import com.example.ui.components.bibleReaderGestures
import com.example.ui.i18n.AppLanguageManager
import com.example.ui.i18n.tr
import com.example.viewmodel.BibleVerseAiUiState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ActiveCrossRefRequest(
    val verseNumber: Int,
    val verseText: String
)

private data class ActiveStrongsRequest(
    val verseNumber: Int?,
    val verseText: String
)

private data class ActiveNoteTarget(
    val usfmBook: String,
    val chapter: Int,
    val verseNumber: Int,
    val verseText: String,
    val bookDisplayName: String,
    val translationCode: String
)

@Composable
fun BibleScreen(
    verseAiState: BibleVerseAiUiState = BibleVerseAiUiState(),
    syncedSavedVerses: List<SavedBibleVerse>? = null,
    syncedHighlights: List<BibleVerseHighlight>? = null,
    syncedNotes: List<BibleVerseNote>? = null,
    onSyncBookmarksChange: (updated: List<SavedBibleVerse>, addedOrUpdated: List<SavedBibleVerse>, removedIds: List<String>) -> Unit = { _, _, _ -> },
    onSyncHighlightsChange: (updated: List<BibleVerseHighlight>, addedOrUpdated: List<BibleVerseHighlight>, removedIds: List<String>) -> Unit = { _, _, _ -> },
    onSyncNotesChange: (updated: List<BibleVerseNote>, addedOrUpdated: List<BibleVerseNote>, removedIds: List<String>) -> Unit = { _, _, _ -> },
    onExplainVerse: (verseId: String, referenceLabel: String, verseText: String, translationCode: String) -> Unit = { _, _, _, _ -> },
    onClearVerseAi: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    customTranslations: List<CustomBibleTranslation> = emptyList(),
    isAdmin: Boolean = false,
    onDownloadCustomTranslation: (CustomBibleTranslation) -> Unit = {},
    onAdminUploadBibleTranslationClick: (() -> Unit)? = null,
    isFullscreen: Boolean = false,
    onSetFullscreen: (Boolean) -> Unit = {},
    onStudyBarStateChange: (BibleBottomStudyBarState?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val selectedTranslation by BibleVerseRepository.selectedTranslation.collectAsStateWithLifecycle()
    val activeCustomCode by CustomBibleTranslationManager.activeCustomTranslationCode.collectAsStateWithLifecycle()
    val downloadedCustomTranslations by CustomBibleTranslationManager.downloadedTranslations.collectAsStateWithLifecycle()
    val translationDownloadStates by CustomBibleTranslationManager.downloadStates.collectAsStateWithLifecycle()
    val inlineCrossRefsVersion by BibleCrossReferenceRepository.inlineRefsVersion.collectAsStateWithLifecycle()

    val activeCustomTranslation = remember(activeCustomCode, downloadedCustomTranslations) {
        activeCustomCode?.let { code -> downloadedCustomTranslations.firstOrNull { it.cleanCode == code } }
    }
    val activeTranslationCode = activeCustomTranslation?.cleanCode ?: selectedTranslation.code
    val activeTranslationDisplayName = activeCustomTranslation?.displayName ?: selectedTranslation.displayName
    val downloadedCodes = remember(downloadedCustomTranslations) {
        downloadedCustomTranslations.map { it.cleanCode }.toSet()
    }
    val mergedCustomTranslations = remember(customTranslations, downloadedCustomTranslations) {
        val map = LinkedHashMap<String, CustomBibleTranslation>()
        customTranslations.forEach { map[it.cleanCode] = it }
        downloadedCustomTranslations.forEach { local ->
            if (!map.containsKey(local.cleanCode)) map[local.cleanCode] = local
        }
        map.values.sortedBy { it.displayName.lowercase() }
    }

    var currentBookUsfm by rememberSaveable { mutableStateOf("JHN") }
    var currentChapter by rememberSaveable { mutableIntStateOf(1) }
    var hasLoadedInitialPassage by rememberSaveable { mutableStateOf(false) }
    var forceRefreshNonce by remember { mutableIntStateOf(0) }

    val initialPage = remember { BibleCanonNavigator.pageIndexFor(currentBookUsfm, currentChapter) }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { BibleCanonNavigator.totalChapters }
    )
    var suppressNextSettledClear by remember { mutableStateOf(false) }
    var pendingScrollToVerse by remember { mutableStateOf<Pair<Int, Int>?>(null) } // pageIndex to verseNum
    var temporaryHighlight by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) } // pageIndex, verseNum, token
    var temporaryHighlightNonce by remember { mutableIntStateOf(0) }
    val pageListStates = remember { HashMap<Int, LazyListState>() }
    val pageChapterStates = remember { mutableStateMapOf<String, BibleChapterPageState>() }
    val crossRefBackStack = remember { mutableStateListOf<BibleNavigationHistoryEntry>() }
    var activeCrossRefRequest by remember { mutableStateOf<ActiveCrossRefRequest?>(null) }
    var activeStrongsRequest by remember { mutableStateOf<ActiveStrongsRequest?>(null) }
    var activeNoteTarget by remember { mutableStateOf<ActiveNoteTarget?>(null) }

    var showBookPicker by remember { mutableStateOf(false) }
    var openPickerOnSavedTab by remember { mutableStateOf(false) }
    var showTranslationPicker by remember { mutableStateOf(false) }
    var showColorWheelDialog by remember { mutableStateOf(false) }
    var showChapterSearch by rememberSaveable { mutableStateOf(false) }
    var showFullscreenHint by remember { mutableStateOf(false) }
    var fullscreenHintNonce by remember { mutableIntStateOf(0) }

    var chapterSearchQuery by rememberSaveable(currentBookUsfm, currentChapter, activeTranslationCode) {
        mutableStateOf("")
    }
    var selectedVerseNumbers by rememberSaveable(
        currentBookUsfm,
        currentChapter,
        activeTranslationCode,
        stateSaver = listSaver(
            save = { it.sorted() },
            restore = { it.toSet() }
        )
    ) {
        mutableStateOf(emptySet<Int>())
    }

    val isDark = isSystemInDarkTheme()
    var savedVerses by remember { mutableStateOf<List<SavedBibleVerse>>(emptyList()) }
    val savedVerseIds = remember(savedVerses) { savedVerses.map { it.id }.toSet() }
    var highlightedVerses by remember { mutableStateOf<List<BibleVerseHighlight>>(emptyList()) }
    val highlightsById = remember(highlightedVerses) { highlightedVerses.associateBy { it.id } }
    var recentHighlightColors by remember { mutableStateOf<List<String>>(emptyList()) }
    val displayedRecentColors = remember(recentHighlightColors, highlightedVerses) {
        if (recentHighlightColors.isNotEmpty()) {
            recentHighlightColors.take(BibleVerseRepository.MAX_RECENT_HIGHLIGHT_COLORS)
        } else {
            highlightedVerses
                .sortedByDescending { it.updatedAtMillis }
                .map { it.colorCode }
                .distinctBy { it.uppercase() }
                .take(BibleVerseRepository.MAX_RECENT_HIGHLIGHT_COLORS)
        }
    }
    var verseNotes by remember { mutableStateOf<List<BibleVerseNote>>(emptyList()) }
    val notesById = remember(verseNotes) { verseNotes.associateBy { it.id } }

    var fontScale by rememberSaveable { mutableFloatStateOf(1.0f) }
    val currentFontScale by rememberUpdatedState(fontScale)
    var isPinching by remember { mutableStateOf(false) }
    var showZoomIndicator by remember { mutableStateOf(false) }
    var zoomIndicatorNonce by remember { mutableIntStateOf(0) }
    var isBoldText by rememberSaveable { mutableStateOf(false) }

    val latestIsFullscreen by rememberUpdatedState(isFullscreen)
    val latestOnSetFullscreen by rememberUpdatedState(onSetFullscreen)
    val latestOnStudyBarStateChange by rememberUpdatedState(onStudyBarStateChange)

    // Always exit fullscreen and clear contextual study bar when leaving the Bible tab / disposing
    DisposableEffect(Unit) {
        onDispose {
            latestOnSetFullscreen(false)
            latestOnStudyBarStateChange(null)
        }
    }

    LaunchedEffect(zoomIndicatorNonce, isPinching) {
        if (showZoomIndicator && !isPinching) {
            delay(1100L)
            showZoomIndicator = false
        }
    }

    LaunchedEffect(fullscreenHintNonce) {
        if (fullscreenHintNonce > 0) {
            showFullscreenHint = true
            delay(2200L)
            showFullscreenHint = false
        }
    }

    LaunchedEffect(context) {
        val appCtx = context.applicationContext ?: context
        data class InitialBibleState(
            val lastPassage: Pair<String, Int>,
            val saved: List<SavedBibleVerse>,
            val highlights: List<BibleVerseHighlight>,
            val recentColors: List<String>,
            val notes: List<BibleVerseNote>,
            val fontScale: Float,
            val boldText: Boolean
        )
        val initial = withContext(Dispatchers.IO) {
            CustomBibleTranslationManager.ensureLoaded(appCtx)
            InitialBibleState(
                lastPassage = BibleVerseRepository.getLastReadPassage(appCtx),
                saved = BibleVerseRepository.getSavedVerses(appCtx),
                highlights = BibleVerseRepository.getHighlights(appCtx),
                recentColors = BibleVerseRepository.getRecentHighlightColors(appCtx),
                notes = BibleVerseRepository.getNotes(appCtx),
                fontScale = NewsReaderPreferences.getFontScale(appCtx),
                boldText = NewsReaderPreferences.isBoldTextEnabled(appCtx)
            )
        }
        if (!hasLoadedInitialPassage) {
            currentBookUsfm = initial.lastPassage.first
            currentChapter = initial.lastPassage.second
            val targetPage = BibleCanonNavigator.pageIndexFor(initial.lastPassage.first, initial.lastPassage.second)
            if (pagerState.currentPage != targetPage) {
                suppressNextSettledClear = true
                pagerState.scrollToPage(targetPage)
            }
            hasLoadedInitialPassage = true
        }
        savedVerses = initial.saved
        highlightedVerses = initial.highlights
        recentHighlightColors = initial.recentColors
        verseNotes = initial.notes
        fontScale = initial.fontScale
        isBoldText = initial.boldText
    }

    LaunchedEffect(syncedSavedVerses) {
        if (syncedSavedVerses != null) savedVerses = syncedSavedVerses
    }

    LaunchedEffect(syncedHighlights) {
        if (syncedHighlights != null) highlightedVerses = syncedHighlights
    }

    LaunchedEffect(syncedNotes) {
        if (syncedNotes != null) verseNotes = syncedNotes
    }

    val currentBook = remember(currentBookUsfm) {
        BibleVerseDetector.bookByUsfm(currentBookUsfm) ?: BibleVerseDetector.allBooks.first()
    }
    val currentPageIndex = remember(currentBook.usfmCode, currentChapter) {
        BibleCanonNavigator.pageIndexFor(currentBook.usfmCode, currentChapter)
    }
    val canGoPrev = currentPageIndex > 0
    val canGoNext = currentPageIndex < BibleCanonNavigator.totalChapters - 1

    val activeBookDisplayName = remember(currentBook, selectedTranslation, activeCustomTranslation) {
        if (activeCustomTranslation != null) currentBook.englishName
        else currentBook.displayNameFor(selectedTranslation)
    }
    val referenceLabel = remember(activeBookDisplayName, currentChapter) {
        "$activeBookDisplayName $currentChapter"
    }
    val chapterUrl = remember(currentBook, currentChapter, selectedTranslation) {
        BibleVerseRepository.bibleComUrlForChapter(currentBook, currentChapter, selectedTranslation)
    }

    fun pageKeyFor(translationCode: String, usfm: String, chapter: Int): String =
        "$translationCode|$usfm|$chapter"

    fun triggerTemporaryHighlight(pageIndex: Int, verseNum: Int) {
        temporaryHighlightNonce += 1
        temporaryHighlight = Triple(pageIndex, verseNum, temporaryHighlightNonce)
    }

    fun navigateToChapter(
        usfm: String,
        chapter: Int,
        targetVerse: Int? = null,
        selectTargetVerse: Boolean = false,
        temporaryHighlightTargetVerse: Boolean = false
    ) {
        val targetBook = BibleVerseDetector.bookByUsfm(usfm) ?: return
        val safeChapter = chapter.coerceIn(1, BibleVerseDetector.chapterCountFor(targetBook.usfmCode))
        val targetPage = BibleCanonNavigator.pageIndexFor(targetBook.usfmCode, safeChapter)
        val isAdjacent = abs(targetPage - pagerState.currentPage) == 1

        currentBookUsfm = targetBook.usfmCode
        currentChapter = safeChapter
        chapterSearchQuery = ""
        onClearVerseAi()
        BibleVerseRepository.saveLastReadPassage(context, targetBook.usfmCode, safeChapter)

        if (targetVerse != null && targetVerse > 0) {
            pendingScrollToVerse = targetPage to targetVerse
            if (temporaryHighlightTargetVerse) {
                triggerTemporaryHighlight(targetPage, targetVerse)
            }
            if (selectTargetVerse) {
                selectedVerseNumbers = setOf(targetVerse)
                suppressNextSettledClear = true
            } else {
                selectedVerseNumbers = emptySet()
            }
        } else {
            selectedVerseNumbers = emptySet()
        }

        if (pagerState.currentPage != targetPage) {
            coroutineScope.launch {
                if (isAdjacent) {
                    pagerState.animateScrollToPage(targetPage)
                } else {
                    pagerState.scrollToPage(targetPage)
                }
            }
        }
    }

    fun goToPreviousChapter() {
        if (!canGoPrev) return
        val (prevBook, prevCh) = BibleCanonNavigator.passageForPage(currentPageIndex - 1)
        navigateToChapter(prevBook.usfmCode, prevCh)
    }

    fun goToNextChapter() {
        if (!canGoNext) return
        val (nextBook, nextCh) = BibleCanonNavigator.passageForPage(currentPageIndex + 1)
        navigateToChapter(nextBook.usfmCode, nextCh)
    }

    fun popCrossRefHistory() {
        val entry = crossRefBackStack.removeLastOrNull() ?: return
        navigateToChapter(
            usfm = entry.usfmBook,
            chapter = entry.chapter,
            targetVerse = entry.verseNumber,
            selectTargetVerse = false,
            temporaryHighlightTargetVerse = true
        )
    }

    // Back handler: exit fullscreen first, otherwise pop cross-reference navigation stack
    BackHandler(enabled = isFullscreen || crossRefBackStack.isNotEmpty()) {
        if (isFullscreen) {
            onSetFullscreen(false)
        } else if (crossRefBackStack.isNotEmpty()) {
            popCrossRefHistory()
        }
    }

    // Sync state when user swipes horizontally between chapters
    LaunchedEffect(pagerState.settledPage, hasLoadedInitialPassage) {
        if (!hasLoadedInitialPassage) return@LaunchedEffect
        val (swipedBook, swipedChapter) = BibleCanonNavigator.passageForPage(pagerState.settledPage)
        val changed = !swipedBook.usfmCode.equals(currentBookUsfm, ignoreCase = true) || swipedChapter != currentChapter
        if (changed) {
            currentBookUsfm = swipedBook.usfmCode
            currentChapter = swipedChapter
            chapterSearchQuery = ""
            onClearVerseAi()
            if (suppressNextSettledClear) {
                suppressNextSettledClear = false
            } else {
                selectedVerseNumbers = emptySet()
            }
            BibleVerseRepository.saveLastReadPassage(context, swipedBook.usfmCode, swipedChapter)
        } else {
            suppressNextSettledClear = false
        }
    }

    // Helper to load a single page into pageChapterStates (offline-first + cache)
    suspend fun loadPageChapter(
        pageIndex: Int,
        forceRefresh: Boolean
    ) {
        val appCtx = context.applicationContext ?: context
        val (book, chapter) = BibleCanonNavigator.passageForPage(pageIndex)
        val customMeta = activeCustomTranslation
        val code = customMeta?.cleanCode ?: selectedTranslation.code
        val key = pageKeyFor(code, book.usfmCode, chapter)
        val existing = pageChapterStates[key]

        if (!forceRefresh && existing?.data != null) return

        if (customMeta != null) {
            pageChapterStates[key] = (existing ?: BibleChapterPageState()).copy(isLoading = true, error = null)
            val offlineResult = withContext(Dispatchers.IO) {
                CustomBibleTranslationManager.loadChapterOffline(
                    context = appCtx,
                    code = customMeta.cleanCode,
                    book = book,
                    chapter = chapter
                )
            }
            pageChapterStates[key] = when (offlineResult) {
                is BibleChapterFetchResult.Success -> BibleChapterPageState(data = offlineResult, isLoading = false, error = null)
                is BibleChapterFetchResult.Error -> BibleChapterPageState(data = null, isLoading = false, error = offlineResult)
                null -> BibleChapterPageState(
                    data = null,
                    isLoading = false,
                    error = BibleChapterFetchResult.Error(
                        referenceLabel = "${book.englishName} $chapter",
                        message = AppLanguageManager.tr(
                            "Fail terjemahan ${customMeta.cleanCode} belum dimuat turun.",
                            "Translation ${customMeta.cleanCode} is not downloaded."
                        ),
                        sourceUrl = customMeta.downloadUrl
                    )
                )
            }
            return
        }

        val cached = withContext(Dispatchers.IO) {
            BibleVerseRepository.ensureTranslationLoaded(appCtx)
            BibleVerseRepository.getCachedChapter(appCtx, book, chapter, selectedTranslation)
        }
        if (!forceRefresh && cached != null) {
            pageChapterStates[key] = BibleChapterPageState(data = cached, isLoading = false, error = null)
            return
        }

        pageChapterStates[key] = BibleChapterPageState(
            data = if (forceRefresh) cached else null,
            isLoading = true,
            error = null
        )

        when (
            val result = BibleVerseRepository.fetchChapter(
                context = appCtx,
                book = book,
                chapter = chapter,
                translation = selectedTranslation,
                forceRefresh = forceRefresh
            )
        ) {
            is BibleChapterFetchResult.Success -> {
                pageChapterStates[key] = BibleChapterPageState(data = result, isLoading = false, error = null)
            }
            is BibleChapterFetchResult.Error -> {
                val prevData = pageChapterStates[key]?.data
                if (prevData == null) {
                    pageChapterStates[key] = BibleChapterPageState(data = null, isLoading = false, error = result)
                } else {
                    pageChapterStates[key] = BibleChapterPageState(data = prevData, isLoading = false, error = null)
                    if (pageIndex == pagerState.settledPage) onShowMessage(result.message)
                }
            }
        }
    }

    // Force-refresh active page when refreshNonce bumps
    LaunchedEffect(forceRefreshNonce) {
        if (forceRefreshNonce > 0 && hasLoadedInitialPassage) {
            loadPageChapter(pagerState.currentPage, forceRefresh = true)
        }
    }

    // Silently prefetch adjacent chapters for silky left/right swiping
    LaunchedEffect(pagerState.settledPage, activeTranslationCode, hasLoadedInitialPassage) {
        if (!hasLoadedInitialPassage) return@LaunchedEffect
        val settled = pagerState.settledPage
        val candidates = listOf(settled - 1, settled + 1).filter { it in 0 until BibleCanonNavigator.totalChapters }
        candidates.forEach { adj ->
            launch { loadPageChapter(adj, forceRefresh = false) }
        }
    }

    fun openExternalBibleCom(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            onShowMessage(
                AppLanguageManager.tr(
                    "Tidak dapat membuka pelayar untuk pautan bible.com.",
                    "Could not open browser for bible.com link."
                )
            )
        }
    }

    fun shareText(text: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(intent, referenceLabel))
        }.onFailure {
            onShowMessage(
                AppLanguageManager.tr(
                    "Tidak dapat berkongsi teks buat masa ini.",
                    "Unable to share text right now."
                )
            )
        }
    }

    val currentPageKey = pageKeyFor(activeTranslationCode, currentBook.usfmCode, currentChapter)
    val activeChapter = pageChapterStates[currentPageKey]?.data
    val activeSelectedVerses = remember(selectedVerseNumbers, activeChapter) {
        if (selectedVerseNumbers.isEmpty()) return@remember emptyList()
        activeChapter?.verses?.filter { it.first in selectedVerseNumbers }.orEmpty()
    }
    val selectedVerseIds = remember(activeSelectedVerses, activeTranslationCode, currentBook.usfmCode, currentChapter) {
        activeSelectedVerses.map { (num, _) -> "$activeTranslationCode|${currentBook.usfmCode}|$currentChapter|$num" }
    }
    val formattedSelectionRange = remember(activeSelectedVerses) {
        formatVerseNumberRanges(activeSelectedVerses.map { it.first })
    }
    val selectionReferenceLabel = remember(referenceLabel, formattedSelectionRange) {
        if (formattedSelectionRange.isBlank()) referenceLabel else "$referenceLabel:$formattedSelectionRange"
    }
    val selectionAiKey = remember(activeTranslationCode, currentBook.usfmCode, currentChapter, activeSelectedVerses) {
        if (activeSelectedVerses.isEmpty()) ""
        else "$activeTranslationCode|${currentBook.usfmCode}|$currentChapter|${activeSelectedVerses.joinToString(",") { it.first.toString() }}"
    }

    val firstSelectedVerse = activeSelectedVerses.firstOrNull()
    val firstSelectedNoteId = remember(firstSelectedVerse, activeTranslationCode, currentBook.usfmCode, currentChapter) {
        firstSelectedVerse?.let {
            BibleVerseRepository.buildVerseId(
                activeTranslationCode,
                currentBook.usfmCode,
                currentChapter,
                it.first
            )
        }
    }
    val hasExistingNoteForSelection = firstSelectedNoteId != null && notesById.containsKey(firstSelectedNoteId)
    val latestFirstSelectedVerse by rememberUpdatedState(firstSelectedVerse)
    val latestBookUsfm by rememberUpdatedState(currentBook.usfmCode)
    val latestChapter by rememberUpdatedState(currentChapter)
    val latestBookDisplayName by rememberUpdatedState(activeBookDisplayName)
    val latestTranslationCode by rememberUpdatedState(activeTranslationCode)

    LaunchedEffect(firstSelectedVerse != null, hasExistingNoteForSelection) {
        if (firstSelectedVerse != null) {
            latestOnStudyBarStateChange(
                BibleBottomStudyBarState(
                    hasExistingNote = hasExistingNoteForSelection,
                    onNoteClick = {
                        val target = latestFirstSelectedVerse ?: return@BibleBottomStudyBarState
                        activeNoteTarget = ActiveNoteTarget(
                            usfmBook = latestBookUsfm,
                            chapter = latestChapter,
                            verseNumber = target.first,
                            verseText = target.second,
                            bookDisplayName = latestBookDisplayName,
                            translationCode = latestTranslationCode
                        )
                    },
                    onCrossRefClick = {
                        val target = latestFirstSelectedVerse ?: return@BibleBottomStudyBarState
                        activeCrossRefRequest = ActiveCrossRefRequest(
                            verseNumber = target.first,
                            verseText = target.second
                        )
                    },
                    onStrongsClick = {
                        val target = latestFirstSelectedVerse ?: return@BibleBottomStudyBarState
                        activeStrongsRequest = ActiveStrongsRequest(
                            verseNumber = target.first,
                            verseText = target.second
                        )
                    }
                )
            )
        } else {
            latestOnStudyBarStateChange(null)
        }
    }

    val density = LocalDensity.current
    var controlsHeightPx by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("bible_screen")
    ) {
        // Header (hidden smoothly in fullscreen mode)
        AnimatedVisibility(
            visible = !isFullscreen,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                ExpressivePageHeader(
                    title = tr("Alkitab", "Bible"),
                    subtitle = "$activeTranslationDisplayName ($activeTranslationCode)" +
                        if (activeCustomTranslation != null) " • ${tr("Luar Talian", "Offline")}" else "",
                    trailing = {
                        IconButton(
                            onClick = {
                                activeStrongsRequest = ActiveStrongsRequest(
                                    verseNumber = null,
                                    verseText = ""
                                )
                            },
                            modifier = Modifier.testTag("bible_strongs_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MenuBook,
                                contentDescription = tr("Konkordans Strong", "Strong's Concordance")
                            )
                        }
                        IconButton(
                            onClick = {
                                openPickerOnSavedTab = true
                                showBookPicker = true
                            },
                            modifier = Modifier.testTag("bible_saved_verses_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (savedVerses.isNotEmpty()) {
                                        Badge {
                                            Text(if (savedVerses.size > 99) "99+" else savedVerses.size.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BookmarkBorder,
                                    contentDescription = tr("Ayat disimpan", "Saved verses")
                                )
                            }
                        }
                        IconButton(
                            onClick = { forceRefreshNonce++ },
                            modifier = Modifier.testTag("bible_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = tr("Muat semula fasal", "Refresh chapter")
                            )
                        }
                        IconButton(
                            onClick = { openExternalBibleCom(chapterUrl) },
                            modifier = Modifier.testTag("bible_open_external_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = tr("Buka di bible.com", "Open on bible.com")
                            )
                        }
                    },
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 6.dp)
                )
            }
        }

        // Control bars + selection overlay bar
        Box(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .then(if (isFullscreen && activeSelectedVerses.isNotEmpty()) Modifier.statusBarsPadding().padding(top = 8.dp) else Modifier)
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = !isFullscreen,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { controlsHeightPx = it.height }
                ) {
                    // Compact reader tools bar
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 2.dp)
                            .fillMaxWidth()
                            .testTag("bible_tools_bar")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Surface(
                                onClick = { showTranslationPicker = true },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("bible_translation_chip")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Translate,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = activeTranslationCode,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val canDecrease = fontScale > NewsReaderPreferences.MIN_FONT_SCALE + 0.01f
                                val canIncrease = fontScale < NewsReaderPreferences.MAX_FONT_SCALE - 0.01f
                                val decreaseLabel = tr("Kecilkan teks", "Decrease text size")
                                val increaseLabel = tr("Besarkan teks", "Increase text size")

                                IconButton(
                                    onClick = {
                                        val next = (fontScale - NewsReaderPreferences.FONT_SCALE_STEP)
                                            .coerceAtLeast(NewsReaderPreferences.MIN_FONT_SCALE)
                                        fontScale = next
                                        NewsReaderPreferences.setFontScale(context, next)
                                        showZoomIndicator = true
                                        zoomIndicatorNonce++
                                    },
                                    enabled = canDecrease,
                                    modifier = Modifier
                                        .semantics { contentDescription = decreaseLabel }
                                        .testTag("bible_font_decrease")
                                ) {
                                    Text(
                                        text = "t",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val next = (fontScale + NewsReaderPreferences.FONT_SCALE_STEP)
                                            .coerceAtMost(NewsReaderPreferences.MAX_FONT_SCALE)
                                        fontScale = next
                                        NewsReaderPreferences.setFontScale(context, next)
                                        showZoomIndicator = true
                                        zoomIndicatorNonce++
                                    },
                                    enabled = canIncrease,
                                    modifier = Modifier
                                        .semantics { contentDescription = increaseLabel }
                                        .testTag("bible_font_increase")
                                ) {
                                    Text(
                                        text = "T",
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val next = !isBoldText
                                        isBoldText = next
                                        NewsReaderPreferences.setBoldTextEnabled(context, next)
                                    },
                                    modifier = Modifier.testTag("bible_bold_toggle")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isBoldText) MaterialTheme.colorScheme.primaryContainer
                                                else Color.Transparent
                                            )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.FormatBold,
                                            contentDescription = tr("Tebalkan teks", "Toggle bold text"),
                                            tint = if (isBoldText) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        showChapterSearch = !showChapterSearch
                                        if (!showChapterSearch) chapterSearchQuery = ""
                                    },
                                    modifier = Modifier.testTag("bible_search_toggle_button")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (showChapterSearch) MaterialTheme.colorScheme.primaryContainer
                                                else Color.Transparent
                                            )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Search,
                                            contentDescription = tr("Cari dalam fasal", "Search in chapter"),
                                            tint = if (showChapterSearch) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    AnimatedVisibility(visible = showChapterSearch) {
                        val trimmedQuery = chapterSearchQuery.trim()
                        val parsedSearchRef = remember(trimmedQuery) {
                            if (trimmedQuery.isEmpty()) return@remember null
                            val m = BibleVerseDetector.extractDetectedBibleVerses(trimmedQuery).firstOrNull()
                                ?: return@remember null
                            val b = BibleVerseDetector.bookByUsfm(m.usfmBook) ?: return@remember null
                            val ch = m.chapter.coerceIn(1, BibleVerseDetector.chapterCountFor(b.usfmCode))
                            val v = m.verseSpec.takeWhile { it.isDigit() }.toIntOrNull()?.takeIf { it > 0 }
                            Triple(b, ch, v)
                        }
                        val exactVerseNumberInChapter = remember(trimmedQuery, activeChapter?.verses) {
                            val num = trimmedQuery.toIntOrNull() ?: return@remember null
                            if (activeChapter?.verses?.any { it.first == num } == true) num else null
                        }
                        fun submitChapterSearchJump() {
                            if (parsedSearchRef != null) {
                                val (b, ch, v) = parsedSearchRef
                                keyboardController?.hide()
                                showChapterSearch = false
                                chapterSearchQuery = ""
                                navigateToChapter(
                                    usfm = b.usfmCode,
                                    chapter = ch,
                                    targetVerse = v,
                                    selectTargetVerse = false,
                                    temporaryHighlightTargetVerse = v != null
                                )
                                return
                            }
                            if (exactVerseNumberInChapter != null) {
                                keyboardController?.hide()
                                showChapterSearch = false
                                chapterSearchQuery = ""
                                val targetPage = BibleCanonNavigator.pageIndexFor(currentBook.usfmCode, currentChapter)
                                selectedVerseNumbers = emptySet()
                                pendingScrollToVerse = targetPage to exactVerseNumberInChapter
                                triggerTemporaryHighlight(targetPage, exactVerseNumberInChapter)
                                return
                            }
                            if (trimmedQuery.isNotEmpty()) {
                                val lower = trimmedQuery.lowercase()
                                val firstMatchVerse = activeChapter?.verses?.firstOrNull { (num, text) ->
                                    num.toString() == trimmedQuery || text.lowercase().contains(lower)
                                }?.first
                                if (firstMatchVerse != null) {
                                    keyboardController?.hide()
                                    showChapterSearch = false
                                    chapterSearchQuery = ""
                                    val targetPage = BibleCanonNavigator.pageIndexFor(currentBook.usfmCode, currentChapter)
                                    selectedVerseNumbers = emptySet()
                                    pendingScrollToVerse = targetPage to firstMatchVerse
                                    triggerTemporaryHighlight(targetPage, firstMatchVerse)
                                }
                            }
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = chapterSearchQuery,
                                onValueChange = { chapterSearchQuery = it },
                                singleLine = true,
                                leadingIcon = {
                                    Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = {
                                            if (chapterSearchQuery.isNotEmpty()) chapterSearchQuery = ""
                                            else showChapterSearch = false
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = tr("Padam carian", "Clear search")
                                        )
                                    }
                                },
                                placeholder = {
                                    Text(
                                        tr(
                                            "Cari perkataan, nombor ayat atau rujukan…",
                                            "Search words, verse number, or reference…"
                                        )
                                    )
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = { submitChapterSearchJump() }
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .fillMaxWidth()
                                    .testTag("bible_chapter_search_input")
                            )
                            val jumpChipLabel = when {
                                parsedSearchRef != null -> {
                                    val (b, ch, v) = parsedSearchRef
                                    val name = b.displayNameFor(selectedTranslation)
                                    if (v != null) tr("Lompat ke $name $ch:$v", "Jump to $name $ch:$v")
                                    else tr("Lompat ke $name $ch", "Jump to $name $ch")
                                }
                                exactVerseNumberInChapter != null -> tr(
                                    "Lompat ke $referenceLabel:$exactVerseNumberInChapter",
                                    "Jump to $referenceLabel:$exactVerseNumberInChapter"
                                )
                                else -> null
                            }
                            if (jumpChipLabel != null) {
                                Surface(
                                    onClick = { submitChapterSearchJump() },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 6.dp)
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("bible_chapter_search_jump_chip")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Search,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = jumpChipLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Compact book & chapter selector bar
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            IconButton(
                                onClick = { goToPreviousChapter() },
                                enabled = canGoPrev,
                                modifier = Modifier.testTag("bible_prev_chapter_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = tr("Fasal sebelumnya", "Previous chapter")
                                )
                            }

                            Surface(
                                onClick = {
                                    openPickerOnSavedTab = false
                                    showBookPicker = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("bible_book_chapter_selector")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoStories,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = referenceLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { goToNextChapter() },
                                enabled = canGoNext,
                                modifier = Modifier.testTag("bible_next_chapter_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = tr("Fasal seterusnya", "Next chapter")
                                )
                            }
                        }
                    }
                }
            }

            // Overlay selected verse(s) action bar (works both normally and in fullscreen!)
            androidx.compose.animation.AnimatedVisibility(
                visible = activeSelectedVerses.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                if (activeSelectedVerses.isNotEmpty()) {
                    val selectionCount = activeSelectedVerses.size
                    val allSaved = selectedVerseIds.all { it in savedVerseIds }
                    val activeHighlights = selectedVerseIds.mapNotNull { highlightsById[it] }
                    val commonHighlightColorCode = if (
                        activeHighlights.size == selectionCount &&
                        activeHighlights.map { it.colorCode.uppercase() }.distinct().size == 1
                    ) {
                        activeHighlights.first().colorCode
                    } else {
                        null
                    }
                    val anyHighlighted = activeHighlights.isNotEmpty()
                    val formattedQuote = formatMultiVerseQuote(
                        selectionRef = selectionReferenceLabel,
                        verses = activeSelectedVerses,
                        translationCode = activeTranslationCode
                    )
                    val combinedVerseTextForAi = if (selectionCount == 1) {
                        activeSelectedVerses.first().second
                    } else {
                        activeSelectedVerses.joinToString(" ") { (num, text) -> "[$num] $text" }
                    }
                    val minOverlayHeight = if (isFullscreen) 0.dp else with(density) { controlsHeightPx.toDp() }

                    val applyHighlightColorCode: (String?) -> Unit = { nextColorCode ->
                        val prev = highlightedVerses
                        val updated = BibleVerseRepository.setVersesHighlightBatchByColorCode(
                            context = context,
                            book = currentBook,
                            chapter = currentChapter,
                            verses = activeSelectedVerses,
                            translationCode = activeTranslationCode,
                            bookDisplayName = activeBookDisplayName,
                            colorCode = nextColorCode
                        )
                        highlightedVerses = updated
                        if (nextColorCode != null) {
                            recentHighlightColors = BibleVerseRepository.recordRecentHighlightColor(context, nextColorCode)
                        }
                        val prevById = prev.associateBy { it.id }
                        val updatedIds = updated.map { it.id }.toSet()
                        val addedOrUpdated = updated.filter {
                            val old = prevById[it.id]
                            old == null || it.updatedAtMillis > old.updatedAtMillis || it.colorCode != old.colorCode
                        }
                        val removedIds = prev.map { it.id }.filterNot { it in updatedIds }
                        onSyncHighlightsChange(updated, addedOrUpdated, removedIds)
                        onShowMessage(
                            if (nextColorCode == null) {
                                if (selectionCount == 1) AppLanguageManager.tr("Sorotan dibuang.", "Highlight removed.")
                                else AppLanguageManager.tr("Sorotan dibuang untuk $selectionCount ayat.", "Highlights removed for $selectionCount verses.")
                            } else {
                                if (selectionCount == 1) AppLanguageManager.tr("Ayat disorot.", "Verse highlighted.")
                                else AppLanguageManager.tr("$selectionCount ayat disorot.", "$selectionCount verses highlighted.")
                            }
                        )
                        selectedVerseNumbers = emptySet()
                        if (verseAiState.verseId == selectionAiKey) onClearVerseAi()
                    }

                    val clearSelection = {
                        selectedVerseNumbers = emptySet()
                        if (verseAiState.verseId == selectionAiKey) onClearVerseAi()
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .fillMaxWidth()
                            .heightIn(min = minOverlayHeight)
                            .testTag("bible_verse_action_bar")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 4.dp, top = 4.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectionReferenceLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (selectionCount > 1) {
                                        Text(
                                            text = tr("$selectionCount ayat dipilih", "$selectionCount verses selected"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (selectionCount > 1) {
                                    IconButton(
                                        onClick = clearSelection,
                                        modifier = Modifier.testTag("bible_verse_deselect_all_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Deselect,
                                            contentDescription = tr("Nyahpilih semua ($selectionCount)", "Deselect all ($selectionCount)")
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        onExplainVerse(
                                            selectionAiKey,
                                            selectionReferenceLabel,
                                            combinedVerseTextForAi,
                                            activeTranslationCode
                                        )
                                    },
                                    modifier = Modifier.testTag("bible_verse_ai_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = tr("Tafsir ayat dengan AI", "Explain verse with AI"),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val shouldSave = !allSaved
                                        val prev = savedVerses
                                        val updated = BibleVerseRepository.setVersesSavedBatchByCode(
                                            context = context,
                                            book = currentBook,
                                            chapter = currentChapter,
                                            verses = activeSelectedVerses,
                                            translationCode = activeTranslationCode,
                                            bookDisplayName = activeBookDisplayName,
                                            save = shouldSave
                                        )
                                        savedVerses = updated
                                        val prevById = prev.associateBy { it.id }
                                        val updatedIds = updated.map { it.id }.toSet()
                                        val addedOrUpdated = updated.filter { prevById[it.id] == null || it.savedAtMillis > prevById[it.id]!!.savedAtMillis }
                                        val removedIds = prev.map { it.id }.filterNot { it in updatedIds }
                                        onSyncBookmarksChange(updated, addedOrUpdated, removedIds)
                                        onShowMessage(
                                            if (shouldSave) {
                                                if (selectionCount == 1) AppLanguageManager.tr("Ayat disimpan.", "Verse bookmarked.")
                                                else AppLanguageManager.tr("$selectionCount ayat disimpan.", "$selectionCount verses bookmarked.")
                                            } else {
                                                if (selectionCount == 1) AppLanguageManager.tr("Ayat dibuang daripada simpanan.", "Verse removed from saved.")
                                                else AppLanguageManager.tr("$selectionCount ayat dibuang daripada simpanan.", "$selectionCount verses removed from saved.")
                                            }
                                        )
                                        clearSelection()
                                    },
                                    modifier = Modifier.testTag("bible_verse_bookmark_button")
                                ) {
                                    Icon(
                                        imageVector = if (allSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                        contentDescription = tr("Simpan ayat", "Bookmark verses")
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        @Suppress("DEPRECATION")
                                        clipboard.setText(AnnotatedString(formattedQuote))
                                        onShowMessage(
                                            if (selectionCount == 1) AppLanguageManager.tr("Ayat disalin.", "Verse copied.")
                                            else AppLanguageManager.tr("$selectionCount ayat disalin.", "$selectionCount verses copied.")
                                        )
                                    },
                                    modifier = Modifier.testTag("bible_verse_copy_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = tr("Salin ayat", "Copy verses")
                                    )
                                }
                                IconButton(
                                    onClick = { shareText(formattedQuote) },
                                    modifier = Modifier.testTag("bible_verse_share_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = tr("Kongsi ayat", "Share verses")
                                    )
                                }
                                IconButton(
                                    onClick = clearSelection,
                                    modifier = Modifier.testTag("bible_verse_clear_selection_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = tr("Batal pilihan", "Clear selection")
                                    )
                                }
                            }

                            // Scrollable study & highlight action row (Color Wheel, Cross-Ref, Strong's)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(start = 14.dp, end = 12.dp, bottom = 8.dp)
                                    .testTag("bible_highlight_color_row")
                            ) {
                                val colorWheelLabel = tr("Roda warna sorotan", "Highlight color wheel")
                                IconButton(
                                    onClick = { showColorWheelDialog = true },
                                    modifier = Modifier
                                        .semantics { contentDescription = colorWheelLabel }
                                        .testTag("bible_highlight_color_wheel_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        ColorWheelIcon(diameter = 28.dp)
                                        if (commonHighlightColorCode != null) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .size(11.dp)
                                                    .clip(CircleShape)
                                                    .background(resolveHighlightSwatchColor(commonHighlightColorCode))
                                                    .border(
                                                        width = 1.5.dp,
                                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                                        shape = CircleShape
                                                    )
                                            )
                                        }
                                    }
                                }
                                if (displayedRecentColors.isNotEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                                        modifier = Modifier.testTag("bible_recent_highlight_colors_row")
                                    ) {
                                        displayedRecentColors.forEachIndexed { idx, colorCode ->
                                            val swatchColor = resolveHighlightSwatchColor(colorCode)
                                            val isSelectedColor = commonHighlightColorCode?.equals(colorCode, ignoreCase = true) == true
                                            val swatchDesc = tr("Sorot warna terkini ${idx + 1}", "Recent highlight color ${idx + 1}")
                                            val useDarkCheck = (0.299f * swatchColor.red + 0.587f * swatchColor.green + 0.114f * swatchColor.blue) > 0.6f
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .clickable { applyHighlightColorCode(colorCode) }
                                                    .semantics { contentDescription = swatchDesc }
                                                    .testTag("bible_recent_color_$idx")
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(26.dp)
                                                        .clip(CircleShape)
                                                        .background(swatchColor)
                                                        .border(
                                                            width = if (isSelectedColor) 2.5.dp else 1.2.dp,
                                                            color = if (isSelectedColor) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                                                            },
                                                            shape = CircleShape
                                                        )
                                                ) {
                                                    if (isSelectedColor) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Check,
                                                            contentDescription = null,
                                                            tint = if (useDarkCheck) Color.Black else Color.White,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (anyHighlighted) {
                                    IconButton(
                                        onClick = { applyHighlightColorCode(null) },
                                        modifier = Modifier.testTag("bible_highlight_clear_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.FormatColorReset,
                                            contentDescription = tr("Buang sorotan", "Clear highlight"),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (showColorWheelDialog) {
                        val initialWheelColor = commonHighlightColorCode
                            ?.let { resolveHighlightSwatchColor(it) }
                            ?: Color(0xFFFFD54F)
                        BibleColorWheelDialog(
                            initialColor = initialWheelColor,
                            recentColors = displayedRecentColors,
                            previewReference = selectionReferenceLabel,
                            previewVerseText = combinedVerseTextForAi,
                            showClearHighlight = anyHighlighted,
                            onApplyColorHex = { hex ->
                                showColorWheelDialog = false
                                applyHighlightColorCode(hex)
                            },
                            onClearHighlight = {
                                showColorWheelDialog = false
                                applyHighlightColorCode(null)
                            },
                            onDismiss = { showColorWheelDialog = false }
                        )
                    }
                }
            }
        }

        // Cross-reference back navigation breadcrumb pill (QuickBible style)
        val lastBackEntry = crossRefBackStack.lastOrNull()
        AnimatedVisibility(visible = lastBackEntry != null) {
            if (lastBackEntry != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Surface(
                        onClick = { popCrossRefHistory() },
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("bible_crossref_back_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = tr("Kembali", "Back"),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = tr("Kembali ke ${lastBackEntry.label}", "Back to ${lastBackEntry.label}"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        val showAiCard = activeSelectedVerses.isNotEmpty() && verseAiState.verseId == selectionAiKey
        AnimatedVisibility(visible = showAiCard) {
            if (activeSelectedVerses.isNotEmpty() && showAiCard) {
                val combinedText = if (activeSelectedVerses.size == 1) {
                    activeSelectedVerses.first().second
                } else {
                    activeSelectedVerses.joinToString(" ") { (num, text) -> "[$num] $text" }
                }
                BibleVerseAiCard(
                    state = verseAiState,
                    onRetry = {
                        onExplainVerse(
                            selectionAiKey,
                            selectionReferenceLabel,
                            combinedText,
                            activeTranslationCode
                        )
                    },
                    onCopy = { insight ->
                        @Suppress("DEPRECATION")
                        clipboard.setText(AnnotatedString("$selectionReferenceLabel\n\n$insight"))
                        onShowMessage(AppLanguageManager.tr("Tafsir AI disalin.", "AI insight copied."))
                    },
                    onDismiss = onClearVerseAi,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .widthIn(max = 760.dp)
                        .align(Alignment.CenterHorizontally)
                )
            }
        }

        // Main HorizontalPager reader with two-finger swipe up/down fullscreen + pinch-to-zoom
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .bibleReaderGestures(
                    onTwoFingerVerticalSwipe = {
                        val nextFullscreen = !latestIsFullscreen
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        latestOnSetFullscreen(nextFullscreen)
                        if (nextFullscreen) {
                            fullscreenHintNonce++
                        } else {
                            showFullscreenHint = false
                        }
                    },
                    onPinchStart = {
                        isPinching = true
                        showZoomIndicator = true
                    },
                    onPinchZoomStep = { zoom ->
                        val nextScale = (currentFontScale * zoom).coerceIn(
                            NewsReaderPreferences.MIN_FONT_SCALE,
                            NewsReaderPreferences.MAX_FONT_SCALE
                        )
                        fontScale = nextScale
                        showZoomIndicator = true
                    },
                    onPinchEnd = {
                        NewsReaderPreferences.setFontScale(context, currentFontScale)
                        isPinching = false
                        zoomIndicatorNonce++
                    }
                )
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                key = { it },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("bible_chapter_pager")
            ) { pageIndex ->
                val (pageBook, pageChapter) = remember(pageIndex) {
                    BibleCanonNavigator.passageForPage(pageIndex)
                }
                val pageBookName = remember(pageBook, selectedTranslation, activeCustomTranslation) {
                    if (activeCustomTranslation != null) pageBook.englishName
                    else pageBook.displayNameFor(selectedTranslation)
                }
                val pageRefLabel = remember(pageBookName, pageChapter) { "$pageBookName $pageChapter" }
                val pageKey = remember(activeTranslationCode, pageBook.usfmCode, pageChapter) {
                    pageKeyFor(activeTranslationCode, pageBook.usfmCode, pageChapter)
                }
                val pageState = pageChapterStates[pageKey] ?: BibleChapterPageState(isLoading = true)
                val listState = remember(pageIndex) {
                    pageListStates.getOrPut(pageIndex) { LazyListState() }
                }
                val crossRefCounts = remember(context, pageBook.usfmCode, pageChapter, inlineCrossRefsVersion) {
                    BibleCrossReferenceRepository.getChapterCrossRefCounts(
                        context = context,
                        usfmBook = pageBook.usfmCode,
                        chapter = pageChapter
                    )
                }

                LaunchedEffect(pageKey, hasLoadedInitialPassage) {
                    if (hasLoadedInitialPassage) {
                        loadPageChapter(pageIndex, forceRefresh = false)
                    }
                }

                val isCurrentPage = pageBook.usfmCode.equals(currentBook.usfmCode, ignoreCase = true) && pageChapter == currentChapter
                val scrollTarget = pendingScrollToVerse?.takeIf { it.first == pageIndex }?.second
                val pageTempHighlight = temporaryHighlight?.takeIf { it.first == pageIndex }

                BibleChapterPage(
                    book = pageBook,
                    chapter = pageChapter,
                    referenceLabel = pageRefLabel,
                    activeTranslationCode = activeTranslationCode,
                    isCustomTranslationActive = activeCustomTranslation != null,
                    pageState = pageState,
                    listState = listState,
                    fontScale = fontScale,
                    isBoldText = isBoldText,
                    isFullscreen = isFullscreen,
                    isDark = isDark,
                    trimmedSearch = if (isCurrentPage) chapterSearchQuery.trim() else "",
                    selectedVerseNumbers = if (isCurrentPage) selectedVerseNumbers else emptySet(),
                    savedVerseIds = savedVerseIds,
                    highlightsById = highlightsById,
                    notesById = notesById,
                    crossRefCounts = crossRefCounts,
                    canGoPrev = pageIndex > 0,
                    canGoNext = pageIndex < BibleCanonNavigator.totalChapters - 1,
                    scrollToVerseRequest = scrollTarget,
                    onScrollToVerseConsumed = {
                        if (pendingScrollToVerse?.first == pageIndex) pendingScrollToVerse = null
                    },
                    temporaryHighlightVerse = pageTempHighlight?.second,
                    temporaryHighlightToken = pageTempHighlight?.third ?: 0,
                    onTemporaryHighlightFinished = { finishedToken ->
                        if (temporaryHighlight?.third == finishedToken) {
                            temporaryHighlight = null
                        }
                    },
                    onToggleVerseSelection = { verseNum ->
                        if (!isCurrentPage) {
                            currentBookUsfm = pageBook.usfmCode
                            currentChapter = pageChapter
                            selectedVerseNumbers = setOf(verseNum)
                        } else {
                            selectedVerseNumbers = if (verseNum in selectedVerseNumbers) {
                                selectedVerseNumbers - verseNum
                            } else {
                                selectedVerseNumbers + verseNum
                            }
                        }
                    },
                    onOpenVerseCrossRefs = { verseNum, verseText ->
                        currentBookUsfm = pageBook.usfmCode
                        currentChapter = pageChapter
                        activeCrossRefRequest = ActiveCrossRefRequest(
                            verseNumber = verseNum,
                            verseText = verseText
                        )
                    },
                    onOpenVerseNote = { verseNum, verseText ->
                        currentBookUsfm = pageBook.usfmCode
                        currentChapter = pageChapter
                        activeNoteTarget = ActiveNoteTarget(
                            usfmBook = pageBook.usfmCode,
                            chapter = pageChapter,
                            verseNumber = verseNum,
                            verseText = verseText,
                            bookDisplayName = pageBookName,
                            translationCode = activeTranslationCode
                        )
                    },
                    onGoPrev = { goToPreviousChapter() },
                    onGoNext = { goToNextChapter() },
                    onRetry = {
                        coroutineScope.launch { loadPageChapter(pageIndex, forceRefresh = true) }
                    },
                    onOpenExternal = ::openExternalBibleCom
                )
            }

            // Minimal translucent corner bar when in fullscreen mode (always accessible exit!)
            androidx.compose.animation.AnimatedVisibility(
                visible = isFullscreen && activeSelectedVerses.isEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("bible_fullscreen_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 14.dp, end = 2.dp)
                    ) {
                        Text(
                            text = "$referenceLabel • $activeTranslationCode",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        IconButton(
                            onClick = { onSetFullscreen(false) },
                            modifier = Modifier.testTag("bible_exit_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FullscreenExit,
                                contentDescription = tr("Keluar skrin penuh", "Exit fullscreen"),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Auto-fading fullscreen hint pill
            androidx.compose.animation.AnimatedVisibility(
                visible = showFullscreenHint && isFullscreen,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    shadowElevation = 6.dp
                ) {
                    Text(
                        text = tr(
                            "Leret dua jari atas atau bawah untuk keluar skrin penuh",
                            "Swipe up or down with two fingers to exit fullscreen"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }

            // Floating pinch-to-zoom font scale indicator
            androidx.compose.animation.AnimatedVisibility(
                visible = showZoomIndicator,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    shadowElevation = 6.dp,
                    modifier = Modifier.testTag("bible_zoom_indicator")
                ) {
                    Text(
                        text = "${(fontScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }

    // Cross-references bottom sheet
    activeCrossRefRequest?.let { req ->
        val srcRefLabel = "$referenceLabel:${req.verseNumber}"
        BibleCrossReferencesSheet(
            sourceBook = currentBook,
            sourceChapter = currentChapter,
            sourceVerseNumber = req.verseNumber,
            sourceReferenceLabel = srcRefLabel,
            sourceVerseText = req.verseText,
            translation = selectedTranslation,
            activeCustomTranslation = activeCustomTranslation,
            onNavigateToCrossRef = { ref ->
                // Push current location onto QuickBible-style back stack
                crossRefBackStack.add(
                    BibleNavigationHistoryEntry(
                        usfmBook = currentBook.usfmCode,
                        chapter = currentChapter,
                        verseNumber = req.verseNumber,
                        label = srcRefLabel
                    )
                )
                if (crossRefBackStack.size > 12) {
                    crossRefBackStack.removeAt(0)
                }
                activeCrossRefRequest = null
                navigateToChapter(
                    usfm = ref.usfmBook,
                    chapter = ref.chapter,
                    targetVerse = ref.targetVerseNumber,
                    selectTargetVerse = false,
                    temporaryHighlightTargetVerse = true
                )
            },
            onCopyText = { textToCopy ->
                @Suppress("DEPRECATION")
                clipboard.setText(AnnotatedString(textToCopy))
                onShowMessage(AppLanguageManager.tr("Rujukan silang disalin.", "Cross-reference copied."))
            },
            onDismiss = { activeCrossRefRequest = null }
        )
    }

    // Strong's Concordance & BDBT Lexicon bottom sheet
    activeStrongsRequest?.let { req ->
        val srcLabel = if (req.verseNumber != null) {
            "$referenceLabel:${req.verseNumber}"
        } else {
            tr("Kamus Strong", "Strong's Lexicon")
        }
        BibleStrongsSheet(
            sourceBook = currentBook,
            sourceChapter = currentChapter,
            sourceVerseNumber = req.verseNumber,
            sourceReferenceLabel = srcLabel,
            sourceVerseText = req.verseText,
            activeTranslationCode = activeTranslationCode,
            onCopyText = { textToCopy ->
                @Suppress("DEPRECATION")
                clipboard.setText(AnnotatedString(textToCopy))
                onShowMessage(AppLanguageManager.tr("Definisi Strong disalin.", "Strong's definition copied."))
            },
            onDismiss = { activeStrongsRequest = null }
        )
    }

    // Verse note editor dialog
    activeNoteTarget?.let { target ->
        val noteId = BibleVerseRepository.buildVerseId(
            target.translationCode,
            target.usfmBook,
            target.chapter,
            target.verseNumber
        )
        val existingNote = notesById[noteId]
        val noteRefLabel = "${target.bookDisplayName} ${target.chapter}:${target.verseNumber}"
        BibleVerseNoteDialog(
            referenceLabel = noteRefLabel,
            translationCode = target.translationCode,
            verseText = target.verseText,
            initialNoteText = existingNote?.noteText.orEmpty(),
            isEditingExisting = existingNote != null,
            onSave = { cleanNote ->
                val targetBook = BibleVerseDetector.bookByUsfm(target.usfmBook)
                if (targetBook != null) {
                    val prev = verseNotes
                    val updated = BibleVerseRepository.saveVerseNoteByCode(
                        context = context,
                        book = targetBook,
                        chapter = target.chapter,
                        verseNumber = target.verseNumber,
                        verseText = target.verseText,
                        translationCode = target.translationCode,
                        bookDisplayName = target.bookDisplayName,
                        noteText = cleanNote
                    )
                    verseNotes = updated
                    val prevById = prev.associateBy { it.id }
                    val updatedIds = updated.map { it.id }.toSet()
                    val addedOrUpdated = updated.filter {
                        val old = prevById[it.id]
                        old == null || it.updatedAtMillis > old.updatedAtMillis || it.noteText != old.noteText
                    }
                    val removedIds = prev.map { it.id }.filterNot { it in updatedIds }
                    onSyncNotesChange(updated, addedOrUpdated, removedIds)
                    onShowMessage(AppLanguageManager.tr("Nota ayat disimpan.", "Verse note saved."))
                }
                activeNoteTarget = null
            },
            onDelete = if (existingNote != null) {
                {
                    val prev = verseNotes
                    val updated = BibleVerseRepository.deleteVerseNote(context, existingNote.id)
                    verseNotes = updated
                    val updatedIds = updated.map { it.id }.toSet()
                    val removedIds = prev.map { it.id }.filterNot { it in updatedIds }
                    onSyncNotesChange(updated, emptyList(), removedIds)
                    onShowMessage(AppLanguageManager.tr("Nota ayat dipadam.", "Verse note deleted."))
                    activeNoteTarget = null
                }
            } else null,
            onDismiss = { activeNoteTarget = null }
        )
    }

    if (showBookPicker) {
        BibleBookChapterPickerSheet(
            currentBook = currentBook,
            currentChapter = currentChapter,
            translation = selectedTranslation,
            savedVerses = savedVerses,
            highlightedVerses = highlightedVerses,
            notes = verseNotes,
            initialSavedTab = openPickerOnSavedTab,
            onSelectPassage = { book, chapter -> navigateToChapter(book.usfmCode, chapter) },
            onSelectVerse = { book, chapter, verse ->
                navigateToChapter(
                    usfm = book.usfmCode,
                    chapter = chapter,
                    targetVerse = verse,
                    selectTargetVerse = false,
                    temporaryHighlightTargetVerse = true
                )
            },
            onSelectSavedVerse = { saved ->
                val customMatch = downloadedCustomTranslations.firstOrNull {
                    it.cleanCode.equals(saved.translationCode, ignoreCase = true)
                }
                if (customMatch != null) {
                    CustomBibleTranslationManager.setActiveCustomTranslation(context, customMatch.cleanCode)
                } else {
                    CustomBibleTranslationManager.setActiveCustomTranslation(context, null)
                    val targetTranslation = BibleTranslation.fromCode(saved.translationCode)
                    BibleVerseRepository.setSelectedTranslation(context, targetTranslation)
                }
                navigateToChapter(saved.usfmBook, saved.chapter, targetVerse = saved.verseNumber, selectTargetVerse = true, temporaryHighlightTargetVerse = true)
            },
            onRemoveSavedVerse = { saved ->
                val targetBook = BibleVerseDetector.bookByUsfm(saved.usfmBook)
                if (targetBook != null) {
                    val prev = savedVerses
                    val isCustomCode = BibleTranslation.entries.none { it.code.equals(saved.translationCode, ignoreCase = true) }
                    val updated = BibleVerseRepository.toggleSavedVerseByCode(
                        context = context,
                        book = targetBook,
                        chapter = saved.chapter,
                        verseNumber = saved.verseNumber,
                        text = saved.text,
                        translationCode = saved.translationCode,
                        bookDisplayName = if (isCustomCode) targetBook.englishName else targetBook.displayNameFor(BibleTranslation.fromCode(saved.translationCode))
                    )
                    savedVerses = updated
                    val updatedIds = updated.map { it.id }.toSet()
                    val removedIds = prev.map { it.id }.filterNot { it in updatedIds }
                    val added = updated.filter { u -> prev.none { it.id == u.id } }
                    onSyncBookmarksChange(updated, added, removedIds)
                }
            },
            onSelectHighlightedVerse = { highlight ->
                val customMatch = downloadedCustomTranslations.firstOrNull {
                    it.cleanCode.equals(highlight.translationCode, ignoreCase = true)
                }
                if (customMatch != null) {
                    CustomBibleTranslationManager.setActiveCustomTranslation(context, customMatch.cleanCode)
                } else {
                    CustomBibleTranslationManager.setActiveCustomTranslation(context, null)
                    val targetTranslation = BibleTranslation.fromCode(highlight.translationCode)
                    BibleVerseRepository.setSelectedTranslation(context, targetTranslation)
                }
                navigateToChapter(highlight.usfmBook, highlight.chapter, targetVerse = highlight.verseNumber, selectTargetVerse = true, temporaryHighlightTargetVerse = true)
            },
            onRemoveHighlight = { highlight ->
                val targetBook = BibleVerseDetector.bookByUsfm(highlight.usfmBook)
                if (targetBook != null) {
                    val prev = highlightedVerses
                    val isCustomCode = BibleTranslation.entries.none { it.code.equals(highlight.translationCode, ignoreCase = true) }
                    val updated = BibleVerseRepository.setVerseHighlightByCode(
                        context = context,
                        book = targetBook,
                        chapter = highlight.chapter,
                        verseNumber = highlight.verseNumber,
                        text = highlight.text,
                        translationCode = highlight.translationCode,
                        bookDisplayName = if (isCustomCode) targetBook.englishName else targetBook.displayNameFor(BibleTranslation.fromCode(highlight.translationCode)),
                        color = null
                    )
                    highlightedVerses = updated
                    val updatedIds = updated.map { it.id }.toSet()
                    val removedIds = prev.map { it.id }.filterNot { it in updatedIds }
                    onSyncHighlightsChange(updated, emptyList(), removedIds)
                }
            },
            onSelectNote = { note ->
                val customMatch = downloadedCustomTranslations.firstOrNull {
                    it.cleanCode.equals(note.translationCode, ignoreCase = true)
                }
                if (customMatch != null) {
                    CustomBibleTranslationManager.setActiveCustomTranslation(context, customMatch.cleanCode)
                } else {
                    CustomBibleTranslationManager.setActiveCustomTranslation(context, null)
                    val targetTranslation = BibleTranslation.fromCode(note.translationCode)
                    BibleVerseRepository.setSelectedTranslation(context, targetTranslation)
                }
                navigateToChapter(note.usfmBook, note.chapter, targetVerse = note.verseNumber, selectTargetVerse = true, temporaryHighlightTargetVerse = true)
            },
            onDeleteNote = { note ->
                val prev = verseNotes
                val updated = BibleVerseRepository.deleteVerseNote(context, note.id)
                verseNotes = updated
                val updatedIds = updated.map { it.id }.toSet()
                val removedIds = prev.map { it.id }.filterNot { it in updatedIds }
                onSyncNotesChange(updated, emptyList(), removedIds)
                onShowMessage(AppLanguageManager.tr("Nota ayat dipadam.", "Verse note deleted."))
            },
            onDismiss = {
                showBookPicker = false
                openPickerOnSavedTab = false
            }
        )
    }

    if (showTranslationPicker) {
        BibleTranslationPickerSheet(
            selectedTranslation = selectedTranslation,
            activeCustomCode = activeCustomTranslation?.cleanCode,
            customTranslations = mergedCustomTranslations,
            downloadedCodes = downloadedCodes,
            downloadStates = translationDownloadStates,
            isAdmin = isAdmin,
            onSelect = { translation ->
                CustomBibleTranslationManager.setActiveCustomTranslation(context, null)
                BibleVerseRepository.setSelectedTranslation(context, translation)
            },
            onSelectCustom = { custom ->
                CustomBibleTranslationManager.setActiveCustomTranslation(context, custom.cleanCode)
                onClearVerseAi()
            },
            onDownloadCustom = onDownloadCustomTranslation,
            onDeleteLocalCustom = { custom ->
                CustomBibleTranslationManager.deleteLocalTranslation(context, custom.cleanCode)
                onShowMessage(
                    AppLanguageManager.tr(
                        "Salinan luar talian ${custom.cleanCode} dibuang.",
                        "Offline copy of ${custom.cleanCode} removed."
                    )
                )
            },
            onAdminUploadClick = onAdminUploadBibleTranslationClick,
            onDismiss = { showTranslationPicker = false }
        )
    }
}

private fun formatVerseNumberRanges(numbers: List<Int>): String {
    val sorted = numbers.distinct().sorted()
    if (sorted.isEmpty()) return ""
    val parts = mutableListOf<String>()
    var start = sorted.first()
    var end = start
    for (i in 1 until sorted.size) {
        val current = sorted[i]
        if (current == end + 1) {
            end = current
        } else {
            parts.add(if (start == end) "$start" else "$start–$end")
            start = current
            end = current
        }
    }
    parts.add(if (start == end) "$start" else "$start–$end")
    return parts.joinToString(", ")
}

private fun formatMultiVerseQuote(
    selectionRef: String,
    verses: List<Pair<Int, String>>,
    translationCode: String
): String {
    if (verses.size == 1) {
        return "\"${verses.first().second}\" — $selectionRef ($translationCode)"
    }
    return buildString {
        appendLine("$selectionRef ($translationCode)")
        verses.forEach { (num, text) ->
            appendLine("$num $text")
        }
    }.trimEnd()
}
