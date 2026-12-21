package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatColorReset
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BibleChapterFetchResult
import com.example.data.BibleHighlightColor
import com.example.data.BibleTranslation
import com.example.data.BibleVerseDetector
import com.example.data.BibleVerseHighlight
import com.example.data.BibleVerseRepository
import com.example.data.CustomBibleTranslation
import com.example.data.CustomBibleTranslationManager
import com.example.data.SavedBibleVerse
import com.example.data.displayNameFor
import com.example.ui.components.BibleColorWheelDialog
import com.example.ui.components.BibleVerseAiCard
import com.example.ui.components.ColorWheelIcon
import com.example.ui.components.ExpressivePageHeader
import com.example.ui.i18n.AppLanguageManager
import com.example.ui.i18n.tr
import com.example.viewmodel.BibleVerseAiUiState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun BibleScreen(
    verseAiState: BibleVerseAiUiState = BibleVerseAiUiState(),
    syncedSavedVerses: List<SavedBibleVerse>? = null,
    syncedHighlights: List<BibleVerseHighlight>? = null,
    onSyncBookmarksChange: (updated: List<SavedBibleVerse>, addedOrUpdated: List<SavedBibleVerse>, removedIds: List<String>) -> Unit = { _, _, _ -> },
    onSyncHighlightsChange: (updated: List<BibleVerseHighlight>, addedOrUpdated: List<BibleVerseHighlight>, removedIds: List<String>) -> Unit = { _, _, _ -> },
    onExplainVerse: (verseId: String, referenceLabel: String, verseText: String, translationCode: String) -> Unit = { _, _, _, _ -> },
    onClearVerseAi: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    customTranslations: List<CustomBibleTranslation> = emptyList(),
    isAdmin: Boolean = false,
    onDownloadCustomTranslation: (CustomBibleTranslation) -> Unit = {},
    onAdminUploadBibleTranslationClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    val selectedTranslation by BibleVerseRepository.selectedTranslation.collectAsStateWithLifecycle()
    val activeCustomCode by CustomBibleTranslationManager.activeCustomTranslationCode.collectAsStateWithLifecycle()
    val downloadedCustomTranslations by CustomBibleTranslationManager.downloadedTranslations.collectAsStateWithLifecycle()
    val translationDownloadStates by CustomBibleTranslationManager.downloadStates.collectAsStateWithLifecycle()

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

    var showBookPicker by remember { mutableStateOf(false) }
    var openPickerOnSavedTab by remember { mutableStateOf(false) }
    var showTranslationPicker by remember { mutableStateOf(false) }
    var showColorWheelDialog by remember { mutableStateOf(false) }
    var showChapterSearch by rememberSaveable { mutableStateOf(false) }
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

    var fontScale by rememberSaveable { mutableFloatStateOf(1.0f) }
    val currentFontScale by rememberUpdatedState(fontScale)
    var isPinching by remember { mutableStateOf(false) }
    var showZoomIndicator by remember { mutableStateOf(false) }
    var zoomIndicatorNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(zoomIndicatorNonce, isPinching) {
        if (showZoomIndicator && !isPinching) {
            delay(1100L)
            showZoomIndicator = false
        }
    }
    var isBoldText by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(context) {
        val appCtx = context.applicationContext ?: context
        data class InitialBibleState(
            val lastPassage: Pair<String, Int>,
            val saved: List<SavedBibleVerse>,
            val highlights: List<BibleVerseHighlight>,
            val fontScale: Float,
            val boldText: Boolean
        )
        val initial = withContext(Dispatchers.IO) {
            CustomBibleTranslationManager.ensureLoaded(appCtx)
            InitialBibleState(
                lastPassage = BibleVerseRepository.getLastReadPassage(appCtx),
                saved = BibleVerseRepository.getSavedVerses(appCtx),
                highlights = BibleVerseRepository.getHighlights(appCtx),
                fontScale = NewsReaderPreferences.getFontScale(appCtx),
                boldText = NewsReaderPreferences.isBoldTextEnabled(appCtx)
            )
        }
        if (!hasLoadedInitialPassage) {
            currentBookUsfm = initial.lastPassage.first
            currentChapter = initial.lastPassage.second
            hasLoadedInitialPassage = true
        }
        savedVerses = initial.saved
        highlightedVerses = initial.highlights
        fontScale = initial.fontScale
        isBoldText = initial.boldText
    }

    LaunchedEffect(syncedSavedVerses) {
        if (syncedSavedVerses != null) {
            savedVerses = syncedSavedVerses
        }
    }

    LaunchedEffect(syncedHighlights) {
        if (syncedHighlights != null) {
            highlightedVerses = syncedHighlights
        }
    }

    val currentBook = remember(currentBookUsfm) {
        BibleVerseDetector.bookByUsfm(currentBookUsfm) ?: BibleVerseDetector.allBooks.first()
    }
    val allBooks = BibleVerseDetector.allBooks
    val bookIndex = remember(currentBook.usfmCode) {
        allBooks.indexOfFirst { it.usfmCode == currentBook.usfmCode }.coerceAtLeast(0)
    }
    val maxChapter = remember(currentBook.usfmCode) {
        BibleVerseDetector.chapterCountFor(currentBook.usfmCode)
    }
    val canGoPrev = bookIndex > 0 || currentChapter > 1
    val canGoNext = bookIndex < allBooks.lastIndex || currentChapter < maxChapter

    var chapterData by remember { mutableStateOf<BibleChapterFetchResult.Success?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorResult by remember { mutableStateOf<BibleChapterFetchResult.Error?>(null) }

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

    fun navigateToChapter(usfm: String, chapter: Int) {
        val targetBook = BibleVerseDetector.bookByUsfm(usfm) ?: return
        val safeChapter = chapter.coerceIn(1, BibleVerseDetector.chapterCountFor(targetBook.usfmCode))
        currentBookUsfm = targetBook.usfmCode
        currentChapter = safeChapter
        selectedVerseNumbers = emptySet()
        chapterSearchQuery = ""
        onClearVerseAi()
        BibleVerseRepository.saveLastReadPassage(context, targetBook.usfmCode, safeChapter)
    }

    fun goToPreviousChapter() {
        if (currentChapter > 1) {
            navigateToChapter(currentBook.usfmCode, currentChapter - 1)
        } else if (bookIndex > 0) {
            val prevBook = allBooks[bookIndex - 1]
            navigateToChapter(prevBook.usfmCode, BibleVerseDetector.chapterCountFor(prevBook.usfmCode))
        }
    }

    fun goToNextChapter() {
        if (currentChapter < maxChapter) {
            navigateToChapter(currentBook.usfmCode, currentChapter + 1)
        } else if (bookIndex < allBooks.lastIndex) {
            val nextBook = allBooks[bookIndex + 1]
            navigateToChapter(nextBook.usfmCode, 1)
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

    LaunchedEffect(
        currentBook.usfmCode,
        currentChapter,
        selectedTranslation,
        activeCustomTranslation?.cleanCode,
        forceRefreshNonce,
        hasLoadedInitialPassage
    ) {
        if (!hasLoadedInitialPassage) return@LaunchedEffect
        val appCtx = context.applicationContext ?: context
        val customMeta = activeCustomTranslation
        if (customMeta != null) {
            errorResult = null
            isLoading = true
            val offlineResult = withContext(Dispatchers.IO) {
                CustomBibleTranslationManager.loadChapterOffline(
                    context = appCtx,
                    code = customMeta.cleanCode,
                    book = currentBook,
                    chapter = currentChapter
                )
            }
            when (offlineResult) {
                is BibleChapterFetchResult.Success -> {
                    chapterData = offlineResult
                    errorResult = null
                    listState.scrollToItem(0)
                }
                is BibleChapterFetchResult.Error -> {
                    chapterData = null
                    errorResult = offlineResult
                }
                null -> {
                    chapterData = null
                    errorResult = BibleChapterFetchResult.Error(
                        referenceLabel = referenceLabel,
                        message = AppLanguageManager.tr(
                            "Fail terjemahan ${customMeta.cleanCode} belum dimuat turun.",
                            "Translation ${customMeta.cleanCode} is not downloaded."
                        ),
                        sourceUrl = customMeta.downloadUrl
                    )
                }
            }
            isLoading = false
            return@LaunchedEffect
        }

        val force = forceRefreshNonce > 0
        val cached = withContext(Dispatchers.IO) {
            BibleVerseRepository.ensureTranslationLoaded(appCtx)
            BibleVerseRepository.getCachedChapter(appCtx, currentBook, currentChapter, selectedTranslation)
        }
        if (!force && cached != null) {
            chapterData = cached
            errorResult = null
            isLoading = false
            listState.scrollToItem(0)
            return@LaunchedEffect
        }

        if (force) {
            chapterData = cached
        } else {
            chapterData = null
        }
        errorResult = null
        isLoading = true

        when (
            val result = BibleVerseRepository.fetchChapter(
                context = context,
                book = currentBook,
                chapter = currentChapter,
                translation = selectedTranslation,
                forceRefresh = force
            )
        ) {
            is BibleChapterFetchResult.Success -> {
                chapterData = result
                errorResult = null
                listState.scrollToItem(0)
            }
            is BibleChapterFetchResult.Error -> {
                if (chapterData == null) {
                    errorResult = result
                } else {
                    onShowMessage(result.message)
                }
            }
        }
        isLoading = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("bible_screen")
    ) {
        ExpressivePageHeader(
            title = tr("Alkitab", "Bible"),
            subtitle = "$activeTranslationDisplayName ($activeTranslationCode)" +
                if (activeCustomTranslation != null) " • ${tr("Luar Talian", "Offline")}" else "",
            trailing = {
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
                .align(Alignment.CenterHorizontally)
                .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 6.dp)
        )

        // Hoist selection state so the action bar can overlay both control bars
        val activeChapter = chapterData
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

        val density = LocalDensity.current
        var controlsHeightPx by remember { mutableIntStateOf(0) }

        Box(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { controlsHeightPx = it.height }
            ) {
                // Compact reader tools bar: translation, text size (t / T), bold, and search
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
            OutlinedTextField(
                value = chapterSearchQuery,
                onValueChange = { chapterSearchQuery = it },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    if (chapterSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { chapterSearchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = tr("Padam carian", "Clear search")
                            )
                        }
                    } else {
                        IconButton(onClick = { showChapterSearch = false }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = tr("Tutup carian", "Close search")
                            )
                        }
                    }
                },
                placeholder = {
                    Text(
                        tr(
                            "Cari perkataan atau nombor ayat dalam $referenceLabel…",
                            "Search words or verse number in $referenceLabel…"
                        )
                    )
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .fillMaxWidth()
                    .testTag("bible_chapter_search_input")
            )
        }

        // Compact reader control bar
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

            // Overlay selected verse(s) action bar directly above both control bars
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
                    val minOverlayHeight = with(density) { controlsHeightPx.toDp() }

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
                                if (selectionCount == 1) {
                                    AppLanguageManager.tr("Sorotan dibuang.", "Highlight removed.")
                                } else {
                                    AppLanguageManager.tr(
                                        "Sorotan dibuang untuk $selectionCount ayat.",
                                        "Highlights removed for $selectionCount verses."
                                    )
                                }
                            } else {
                                if (selectionCount == 1) {
                                    AppLanguageManager.tr("Ayat disorot.", "Verse highlighted.")
                                } else {
                                    AppLanguageManager.tr(
                                        "$selectionCount ayat disorot.",
                                        "$selectionCount verses highlighted."
                                    )
                                }
                            }
                        )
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
                        val clearSelection = {
                            selectedVerseNumbers = emptySet()
                            if (verseAiState.verseId == selectionAiKey) onClearVerseAi()
                        }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 0.dp)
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
                                        text = tr(
                                            "$selectionCount ayat dipilih",
                                            "$selectionCount verses selected"
                                        ),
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
                                        contentDescription = tr(
                                            "Nyahpilih semua ($selectionCount)",
                                            "Deselect all ($selectionCount)"
                                        )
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
                                    val msg = if (shouldSave) {
                                        if (selectionCount == 1) {
                                            AppLanguageManager.tr("Ayat disimpan.", "Verse bookmarked.")
                                        } else {
                                            AppLanguageManager.tr(
                                                "$selectionCount ayat disimpan.",
                                                "$selectionCount verses bookmarked."
                                            )
                                        }
                                    } else {
                                        if (selectionCount == 1) {
                                            AppLanguageManager.tr("Ayat dibuang daripada simpanan.", "Verse removed from saved.")
                                        } else {
                                            AppLanguageManager.tr(
                                                "$selectionCount ayat dibuang daripada simpanan.",
                                                "$selectionCount verses removed from saved."
                                            )
                                        }
                                    }
                                    onShowMessage(msg)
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
                                        if (selectionCount == 1) {
                                            AppLanguageManager.tr("Ayat disalin.", "Verse copied.")
                                        } else {
                                            AppLanguageManager.tr(
                                                "$selectionCount ayat disalin.",
                                                "$selectionCount verses copied."
                                            )
                                        }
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

                        // Highlight color wheel chooser row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 8.dp, bottom = 6.dp)
                                .testTag("bible_highlight_color_row")
                        ) {
                            Text(
                                text = tr("Sorot:", "Highlight:"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                            )
                            Surface(
                                onClick = { showColorWheelDialog = true },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("bible_highlight_color_wheel_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    ColorWheelIcon(diameter = 24.dp)
                                    Text(
                                        text = tr("Roda Warna", "Color Wheel"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (commonHighlightColorCode != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(resolveHighlightSwatchColor(commonHighlightColorCode))
                                                .border(
                                                    width = 1.dp,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                                                    shape = CircleShape
                                                )
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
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

                    if (showColorWheelDialog) {
                        val initialWheelColor = commonHighlightColorCode
                            ?.let { resolveHighlightSwatchColor(it) }
                            ?: Color(0xFFFFD54F)
                        BibleColorWheelDialog(
                            initialColor = initialWheelColor,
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

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var pinchingThisGesture = false
                        var latestScale = currentFontScale
                        do {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoom = event.calculateZoom()
                                if (abs(zoom - 1f) > 0.005f) {
                                    pinchingThisGesture = true
                                    isPinching = true
                                    showZoomIndicator = true
                                    latestScale = (currentFontScale * zoom).coerceIn(
                                        NewsReaderPreferences.MIN_FONT_SCALE,
                                        NewsReaderPreferences.MAX_FONT_SCALE
                                    )
                                    fontScale = latestScale
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        if (pinchingThisGesture) {
                            NewsReaderPreferences.setFontScale(context, latestScale)
                            isPinching = false
                            zoomIndicatorNonce++
                        }
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                isLoading && activeChapter == null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = tr(
                                "Memuatkan $referenceLabel ($activeTranslationCode)…",
                                "Loading $referenceLabel ($activeTranslationCode)…"
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                errorResult != null && activeChapter == null -> {
                    val err = errorResult!!
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = err.referenceLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = err.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { forceRefreshNonce++ },
                                modifier = Modifier.testTag("bible_retry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("Cuba Lagi", "Retry"))
                            }
                            if (activeCustomTranslation == null) {
                                OutlinedButton(onClick = { openExternalBibleCom(err.sourceUrl) }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("bible.com")
                                }
                            }
                        }
                    }
                }

                activeChapter != null -> {
                    val verseFontSize = (17f * fontScale).sp
                    val verseLineHeight = (27f * fontScale).sp
                    val verseWeight = if (isBoldText) FontWeight.SemiBold else FontWeight.Normal
                    val trimmedSearch = chapterSearchQuery.trim()
                    val displayedVerses = remember(activeChapter.verses, trimmedSearch) {
                        if (trimmedSearch.isBlank()) {
                            activeChapter.verses
                        } else {
                            val lower = trimmedSearch.lowercase()
                            activeChapter.verses.filter { (num, text) ->
                                num.toString() == trimmedSearch || text.lowercase().contains(lower)
                            }
                        }
                    }
                    val matchBg = MaterialTheme.colorScheme.secondaryContainer
                    val matchFg = MaterialTheme.colorScheme.onSecondaryContainer

                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 120.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxSize()
                                .testTag("bible_chapter_list")
                        ) {
                            item(key = "chapter_header") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 6.dp)
                                ) {
                                    Text(
                                        text = activeChapter.referenceLabel,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = if (trimmedSearch.isBlank()) {
                                            "${activeChapter.verses.size} ${tr("ayat", "verses")}"
                                        } else {
                                            "${displayedVerses.size}/${activeChapter.verses.size} ${tr("padanan", "matches")}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = tr(
                                        "Ketik satu atau lebih ayat untuk sorot, simpan, salin, kongsi, atau Tafsir AI.",
                                        "Tap one or more verses to highlight, bookmark, copy, share, or AI study."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }

                            if (displayedVerses.isEmpty() && trimmedSearch.isNotBlank()) {
                                item(key = "no_search_results") {
                                    Text(
                                        text = tr(
                                            "Tiada ayat yang sepadan dengan \"$trimmedSearch\".",
                                            "No verses match \"$trimmedSearch\"."
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 32.dp)
                                    )
                                }
                            }

                            items(displayedVerses, key = { it.first }) { (verseNum, verseText) ->
                                val isSelected = verseNum in selectedVerseNumbers
                                val verseId = "$activeTranslationCode|${currentBook.usfmCode}|$currentChapter|$verseNum"
                                val isSaved = verseId in savedVerseIds

                                val annotated = remember(verseNum, verseText, isSaved, isBoldText, fontScale, trimmedSearch, matchBg, matchFg) {
                                    buildAnnotatedString {
                                        withStyle(
                                            SpanStyle(
                                                fontSize = (12f * fontScale).sp,
                                                fontWeight = FontWeight.Bold,
                                                baselineShift = BaselineShift.Superscript
                                            )
                                        ) {
                                            append("$verseNum ")
                                        }
                                        if (trimmedSearch.isNotBlank()) {
                                            val lowerText = verseText.lowercase()
                                            val lowerQuery = trimmedSearch.lowercase()
                                            var cursor = 0
                                            while (cursor < verseText.length) {
                                                val found = lowerText.indexOf(lowerQuery, cursor)
                                                if (found < 0) {
                                                    append(verseText.substring(cursor))
                                                    break
                                                }
                                                if (found > cursor) {
                                                    append(verseText.substring(cursor, found))
                                                }
                                                withStyle(
                                                    SpanStyle(
                                                        background = matchBg,
                                                        color = matchFg,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                ) {
                                                    append(verseText.substring(found, found + lowerQuery.length))
                                                }
                                                cursor = found + lowerQuery.length
                                            }
                                        } else {
                                            append(verseText)
                                        }
                                    }
                                }

                                val verseHighlight = highlightsById[verseId]
                                val highlightBg = verseHighlight?.let { resolveHighlightBackgroundColor(it.colorCode, isDark) }
                                val highlightBorderColor = verseHighlight?.let { resolveHighlightSwatchColor(it.colorCode).copy(alpha = 0.55f) }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            when {
                                                highlightBg != null -> highlightBg
                                                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                isSaved -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.28f)
                                                else -> MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0f)
                                            }
                                        )
                                        .then(
                                            when {
                                                isSelected -> Modifier.border(
                                                    width = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                highlightBorderColor != null -> Modifier.border(
                                                    width = 1.dp,
                                                    color = highlightBorderColor,
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                else -> Modifier
                                            }
                                        )
                                        .clickable {
                                            selectedVerseNumbers = if (isSelected) {
                                                selectedVerseNumbers - verseNum
                                            } else {
                                                selectedVerseNumbers + verseNum
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp)
                                        .testTag("bible_verse_item_$verseNum")
                                ) {
                                    Row(verticalAlignment = Alignment.Top) {
                                        Text(
                                            text = annotated,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontSize = verseFontSize,
                                                lineHeight = verseLineHeight,
                                                fontWeight = verseWeight
                                            ),
                                            color = MaterialTheme.colorScheme.onBackground,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isSelected && selectedVerseNumbers.size > 1) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = tr("Dipilih", "Selected"),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .padding(top = 4.dp)
                                                    .size(16.dp)
                                            )
                                        }
                                        if (isSaved) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Filled.Bookmark,
                                                contentDescription = tr("Ayat disimpan", "Saved verse"),
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier
                                                    .padding(top = 4.dp)
                                                    .size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            item(key = "chapter_footer") {
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedButton(
                                        onClick = { goToPreviousChapter() },
                                        enabled = canGoPrev,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                            contentDescription = null
                                        )
                                        Text(tr("Sebelum", "Previous"), maxLines = 1)
                                    }
                                    FilledTonalButton(
                                        onClick = { goToNextChapter() },
                                        enabled = canGoNext,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Text(tr("Seterusnya", "Next"), maxLines = 1)
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                val isExternalBibleCom = activeChapter.sourceUrl.startsWith("https://www.bible.com", ignoreCase = true)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (isExternalBibleCom) Modifier.clickable { openExternalBibleCom(activeChapter.sourceUrl) }
                                            else Modifier
                                        )
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                    ) {
                                        Text(
                                            text = activeChapter.translationLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isExternalBibleCom) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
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

    if (showBookPicker) {
        BibleBookChapterPickerSheet(
            currentBook = currentBook,
            currentChapter = currentChapter,
            translation = selectedTranslation,
            savedVerses = savedVerses,
            highlightedVerses = highlightedVerses,
            initialSavedTab = openPickerOnSavedTab,
            onSelectPassage = { book, chapter -> navigateToChapter(book.usfmCode, chapter) },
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
                navigateToChapter(saved.usfmBook, saved.chapter)
                selectedVerseNumbers = setOf(saved.verseNumber)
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
                navigateToChapter(highlight.usfmBook, highlight.chapter)
                selectedVerseNumbers = setOf(highlight.verseNumber)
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
