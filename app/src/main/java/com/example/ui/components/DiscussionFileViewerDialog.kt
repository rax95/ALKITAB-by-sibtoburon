package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.BibleVerseDetector
import com.example.data.BibleVerseRepository
import com.example.data.DetectedBibleVerseMatch
import com.example.data.DiscussionDocumentParser
import com.example.data.DiscussionDocumentType
import com.example.data.DocumentVerseLocation
import com.example.data.OriginalDocumentBitmapRenderer
import com.example.data.OriginalVisualDocument
import com.example.data.ParsedDiscussionDocument
import com.example.data.ParsedDocParagraph
import com.example.data.ParsedPdfPage
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.AppLanguageManager
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.viewmodel.DocumentAiUiState
import com.example.viewmodel.MAX_DOCUMENT_AI_IMAGE_PAGES
import com.example.viewmodel.selectSampledPdfPageIndices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val MIN_PDF_ZOOM_SCALE = 1f
internal const val MAX_PDF_ZOOM_SCALE = 3f
internal const val MIN_READER_FONT_SIZE_SP = 11f
internal const val MAX_READER_FONT_SIZE_SP = 30f

internal fun applyPdfPinchZoom(currentScale: Float, zoomDelta: Float): Float {
    if (!zoomDelta.isFinite() || zoomDelta <= 0f) {
        return currentScale.coerceIn(MIN_PDF_ZOOM_SCALE, MAX_PDF_ZOOM_SCALE)
    }
    return (currentScale * zoomDelta).coerceIn(MIN_PDF_ZOOM_SCALE, MAX_PDF_ZOOM_SCALE)
}

internal fun applyTextPinchFontSize(currentSizeSp: Float, zoomDelta: Float): Float {
    if (!zoomDelta.isFinite() || zoomDelta <= 0f) {
        return currentSizeSp.coerceIn(MIN_READER_FONT_SIZE_SP, MAX_READER_FONT_SIZE_SP)
    }
    return (currentSizeSp * zoomDelta).coerceIn(MIN_READER_FONT_SIZE_SP, MAX_READER_FONT_SIZE_SP)
}

private enum class DocumentReaderMode {
    PAGES,
    TEXT
}

private enum class ReaderThemeMode {
    SYSTEM,
    PAPER,
    SEPIA,
    DARK
}

private enum class ReaderFontStyle {
    SANS,
    SERIF,
    MONO
}

private data class ReaderPaletteColors(
    val background: Color,
    val cardSurface: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val divider: Color
)

@Composable
private fun resolveReaderPalette(themeMode: ReaderThemeMode): ReaderPaletteColors {
    return when (themeMode) {
        ReaderThemeMode.SYSTEM -> ReaderPaletteColors(
            background = MaterialTheme.colorScheme.background,
            cardSurface = MaterialTheme.colorScheme.surfaceContainerLow,
            textPrimary = MaterialTheme.colorScheme.onSurface,
            textSecondary = MaterialTheme.colorScheme.onSurfaceVariant,
            accent = MaterialTheme.colorScheme.primary,
            divider = MaterialTheme.colorScheme.outlineVariant
        )
        ReaderThemeMode.PAPER -> ReaderPaletteColors(
            background = Color(0xFFFAF7F0),
            cardSurface = Color(0xFFF1ECE0),
            textPrimary = Color(0xFF1F2421),
            textSecondary = Color(0xFF5A5F59),
            accent = MaterialTheme.colorScheme.primary,
            divider = Color(0xFFDED6C6)
        )
        ReaderThemeMode.SEPIA -> ReaderPaletteColors(
            background = Color(0xFFF3E9D2),
            cardSurface = Color(0xFFE9DCBE),
            textPrimary = Color(0xFF3A2D1E),
            textSecondary = Color(0xFF6B5842),
            accent = Color(0xFF8C4A19),
            divider = Color(0xFFD3C3A3)
        )
        ReaderThemeMode.DARK -> ReaderPaletteColors(
            background = Color(0xFF121518),
            cardSurface = Color(0xFF1B2026),
            textPrimary = Color(0xFFE6EAEE),
            textSecondary = Color(0xFF9AA3AD),
            accent = Color(0xFF7CC4FA),
            divider = Color(0xFF2D333B)
        )
    }
}

private data class DocumentVersePopupTarget(
    val match: DetectedBibleVerseMatch,
    val anchorCoordinates: LayoutCoordinates? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscussionFileViewerDialog(
    fileName: String,
    resolvedMimeType: String,
    readableSize: String,
    encodedBase64: String,
    onSaveToDevice: () -> Unit,
    onOpenExternally: () -> Unit,
    onDismiss: () -> Unit,
    documentAiState: DocumentAiUiState = DocumentAiUiState(),
    onSummarizeDocument: ((documentKey: String, doc: ParsedDiscussionDocument, sampledPageBitmaps: List<Bitmap>) -> Unit)? = null,
    onClearDocumentAi: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val documentKey = remember(fileName, resolvedMimeType, encodedBase64) {
        "${fileName}_${resolvedMimeType}_${encodedBase64.length}_${encodedBase64.hashCode()}"
    }

    var parsedDoc by remember(fileName, encodedBase64) { mutableStateOf<ParsedDiscussionDocument?>(null) }
    var parseError by remember(fileName, encodedBase64) { mutableStateOf<String?>(null) }
    var isLoading by remember(fileName, encodedBase64) { mutableStateOf(true) }

    var readerMode by rememberSaveable(documentKey) { mutableStateOf(DocumentReaderMode.PAGES) }
    var pageZoomScale by rememberSaveable(documentKey) { mutableFloatStateOf(1f) }
    var highlightVersesOnPages by rememberSaveable { mutableStateOf(true) }
    var activePdfHighlightKey by remember { mutableStateOf<String?>(null) }

    var fontSizeSp by rememberSaveable { mutableFloatStateOf(15.5f) }
    var readerFontStyle by rememberSaveable { mutableStateOf(ReaderFontStyle.SANS) }
    var readerThemeMode by rememberSaveable { mutableStateOf(ReaderThemeMode.SYSTEM) }
    var copiedBannerText by remember { mutableStateOf<String?>(null) }
    var isPinchingActive by remember { mutableStateOf(false) }
    var showPinchHud by remember { mutableStateOf(false) }

    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeSearchResultIdx by rememberSaveable { mutableIntStateOf(0) }
    var showVersesPanel by remember { mutableStateOf(false) }
    var showPageSelectorSheet by remember { mutableStateOf(false) }
    var showAiSummarySheet by remember(documentKey) { mutableStateOf(false) }
    var isPreparingAiPages by remember(documentKey) { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var activeVersePopup by remember { mutableStateOf<DocumentVersePopupTarget?>(null) }

    val pageListState = rememberLazyListState()
    val textListState = rememberLazyListState()

    LaunchedEffect(copiedBannerText) {
        if (copiedBannerText != null) {
            delay(2200)
            copiedBannerText = null
        }
    }

    LaunchedEffect(isPinchingActive, pageZoomScale, fontSizeSp) {
        if (!isPinchingActive && showPinchHud) {
            delay(950)
            showPinchHud = false
        }
    }

    LaunchedEffect(fileName, resolvedMimeType, encodedBase64) {
        isLoading = true
        parseError = null
        parsedDoc = null

        val bytes = withContext(Dispatchers.IO) {
            DiscussionFileUtils.decodeDiscussionFileBytes(encodedBase64)
        }
        if (bytes == null || bytes.isEmpty()) {
            parseError = AppLanguageManager.tr(
                "Gagal menyahkod fail untuk paparan dalam aplikasi.",
                "Failed to decode file for in-app viewing."
            )
            isLoading = false
            return@LaunchedEffect
        }

        val result = DiscussionDocumentParser.parseDocument(
            context = context,
            fileName = fileName,
            mimeType = resolvedMimeType,
            rawBytes = bytes
        )
        result.onSuccess { doc ->
            parsedDoc = doc
            if (doc is ParsedDiscussionDocument.TextDocument && doc.type == DiscussionDocumentType.TXT) {
                readerFontStyle = ReaderFontStyle.SANS
            }
        }.onFailure { err ->
            parseError = err.localizedMessage ?: AppLanguageManager.tr(
                "Tidak dapat membuka fail ini dalam pembaca.",
                "Unable to open this file in the reader."
            )
        }
        isLoading = false
    }

    val badgeLabel = remember(resolvedMimeType, fileName) {
        DiscussionFileUtils.fileTypeBadgeLabel(resolvedMimeType, fileName)
    }

    val doc = parsedDoc
    val textVisualDoc = (doc as? ParsedDiscussionDocument.TextDocument)?.originalVisualDocument
    val supportsOriginalMode = doc is ParsedDiscussionDocument.PdfDocument || textVisualDoc != null
    val isOriginalModeActive = doc != null && supportsOriginalMode && readerMode == DocumentReaderMode.PAGES
    val isTextModeActive = doc != null && !isOriginalModeActive
    val isSlideDocument = doc?.type == DiscussionDocumentType.PPTX
    val originalPageCount = when {
        doc is ParsedDiscussionDocument.PdfDocument -> doc.pageCount.coerceAtLeast(1)
        textVisualDoc != null -> textVisualDoc.visualPageCount.coerceAtLeast(1)
        else -> 1
    }
    val totalPages = if (isOriginalModeActive) {
        originalPageCount
    } else {
        (doc?.pageCount ?: 1).coerceAtLeast(1)
    }
    val supportsPageSelection = doc != null &&
        (totalPages > 1 ||
            doc is ParsedDiscussionDocument.PdfDocument ||
            doc.type == DiscussionDocumentType.DOCX ||
            doc.type == DiscussionDocumentType.PPTX)
    val originalPagesHeaderOffset = remember(doc) {
        when {
            doc is ParsedDiscussionDocument.PdfDocument &&
                (doc.pages.all { it.extractedText.isBlank() } || doc.verseLocations.isNotEmpty()) -> 1
            doc is ParsedDiscussionDocument.TextDocument &&
                doc.originalVisualDocument != null &&
                doc.verseLocations.isNotEmpty() -> 1
            else -> 0
        }
    }
    val textHeaderOffset = 1

    val currentPageNumber by remember(doc, isOriginalModeActive, originalPagesHeaderOffset, originalPageCount, totalPages, pageListState, textListState) {
        androidx.compose.runtime.derivedStateOf {
            if (doc == null) {
                1
            } else if (isOriginalModeActive) {
                (pageListState.firstVisibleItemIndex - originalPagesHeaderOffset + 1).coerceIn(1, originalPageCount)
            } else {
                val paraIdx = (textListState.firstVisibleItemIndex - textHeaderOffset)
                    .coerceIn(0, (doc.paragraphs.lastIndex).coerceAtLeast(0))
                (doc.paragraphs.getOrNull(paraIdx)?.pageNumber ?: 1).coerceIn(1, totalPages)
            }
        }
    }

    fun jumpToDocumentPage(targetPage: Int, animate: Boolean = true) {
        val activeDoc = doc ?: return
        val maxPage = if (isOriginalModeActive) originalPageCount else activeDoc.pageCount.coerceAtLeast(1)
        val clamped = targetPage.coerceIn(1, maxPage)
        scope.launch {
            if (isOriginalModeActive) {
                val itemIdx = (originalPagesHeaderOffset + clamped - 1)
                    .coerceIn(0, (originalPagesHeaderOffset + originalPageCount - 1).coerceAtLeast(0))
                if (animate) {
                    pageListState.animateScrollToItem(itemIdx)
                } else {
                    pageListState.scrollToItem(itemIdx)
                }
            } else {
                val markerIdx = activeDoc.pageMarkers.firstOrNull { it.pageNumber == clamped }?.paragraphIndex
                    ?: activeDoc.paragraphs.indexOfFirst { it.pageNumber == clamped }.coerceAtLeast(0)
                val itemIdx = (textHeaderOffset + markerIdx)
                    .coerceIn(0, (activeDoc.paragraphs.size + textHeaderOffset - 1).coerceAtLeast(0))
                if (animate) {
                    textListState.animateScrollToItem(itemIdx)
                } else {
                    textListState.scrollToItem(itemIdx)
                }
            }
        }
    }

    val matchingParagraphIndices = remember(doc, searchQuery) {
        val cleanQuery = searchQuery.trim()
        if (doc == null || cleanQuery.isBlank()) {
            emptyList()
        } else {
            doc.paragraphs.mapIndexedNotNull { idx, para ->
                if (!para.isPageDivider && para.text.contains(cleanQuery, ignoreCase = true)) idx else null
            }
        }
    }

    LaunchedEffect(matchingParagraphIndices) {
        activeSearchResultIdx = 0
        val firstIdx = matchingParagraphIndices.firstOrNull()
        if (firstIdx != null && isTextModeActive) {
            textListState.animateScrollToItem(textHeaderOffset + firstIdx)
        }
    }

    val aiMatchesCurrentDoc = documentAiState.documentKey == documentKey
    val hasActiveOrCompletedAi = aiMatchesCurrentDoc &&
        (documentAiState.isLoading || documentAiState.text.isNotBlank() || documentAiState.errorMessage != null)
    val isAiBusy = isPreparingAiPages || (aiMatchesCurrentDoc && documentAiState.isLoading)

    fun triggerAiSummary(forceRefresh: Boolean = false) {
        val activeDoc = doc ?: return
        val summarize = onSummarizeDocument ?: return
        showAiSummarySheet = true
        showVersesPanel = false
        showPageSelectorSheet = false
        showOverflowMenu = false
        if (!forceRefresh && (hasActiveOrCompletedAi || isPreparingAiPages)) {
            return
        }
        scope.launch {
            val sampledBitmaps = if (
                activeDoc is ParsedDiscussionDocument.PdfDocument &&
                activeDoc.pages.all { it.extractedText.isBlank() }
            ) {
                isPreparingAiPages = true
                try {
                    renderSampledPdfPagesForAi(activeDoc.tempPdfFile, activeDoc.pageCount)
                } finally {
                    isPreparingAiPages = false
                }
            } else {
                emptyList()
            }
            summarize(documentKey, activeDoc, sampledBitmaps)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler {
            when {
                activeVersePopup != null -> {
                    activeVersePopup = null
                    activePdfHighlightKey = null
                }
                showAiSummarySheet -> showAiSummarySheet = false
                showPageSelectorSheet -> showPageSelectorSheet = false
                showVersesPanel -> showVersesPanel = false
                showSearchBar -> {
                    showSearchBar = false
                    searchQuery = ""
                }
                else -> onDismiss()
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    Column {
                        TopAppBar(
                            title = {
                                Column {
                                    Text(
                                        text = fileName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subtitleParts = buildList {
                                        add(badgeLabel)
                                        if (readableSize.isNotBlank()) add(readableSize)
                                        if (doc != null && doc.pageCount > 0) {
                                            if (doc.type == DiscussionDocumentType.PPTX) {
                                                add(tr("${doc.pageCount} slaid", "${doc.pageCount} slides"))
                                            } else if (doc is ParsedDiscussionDocument.PdfDocument) {
                                                add(tr("${doc.pageCount} halaman", "${doc.pageCount} pages"))
                                            }
                                        }
                                        if (doc != null && doc.verseLocations.isNotEmpty()) {
                                            add(
                                                tr(
                                                    "${doc.verseLocations.size} ayat Alkitab",
                                                    "${doc.verseLocations.size} Bible verses"
                                                )
                                            )
                                        }
                                    }
                                    Text(
                                        text = subtitleParts.joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            navigationIcon = {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.testTag("doc_viewer_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_navigate_back)
                                    )
                                }
                            },
                            actions = {
                                if (doc != null && onSummarizeDocument != null) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .padding(end = 2.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = if (showAiSummarySheet || hasActiveOrCompletedAi) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                                            },
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = if (showAiSummarySheet || hasActiveOrCompletedAi) {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                                }
                                            ),
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                                                .clip(RoundedCornerShape(50))
                                                .clickable {
                                                    if (showAiSummarySheet) {
                                                        showAiSummarySheet = false
                                                    } else {
                                                        triggerAiSummary(forceRefresh = false)
                                                    }
                                                }
                                                .testTag("doc_viewer_ai_summary_button")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                if (isAiBusy) {
                                                    CircularProgressIndicator(
                                                        strokeWidth = 2.dp,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Filled.AutoAwesome,
                                                        contentDescription = tr("Ringkasan AI Dokumen", "AI Document Summary"),
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                                Text(
                                                    text = "AI",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }

                                if (doc != null && doc.verseLocations.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier
                                            .padding(end = 4.dp)
                                            .defaultMinSize(minHeight = 40.dp)
                                            .clip(RoundedCornerShape(50))
                                            .clickable { showVersesPanel = !showVersesPanel }
                                            .testTag("doc_viewer_verses_button")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MenuBook,
                                                contentDescription = tr("Ayat Alkitab dikesan", "Detected Bible verses"),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "${doc.verseLocations.size}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }

                                if (isTextModeActive) {
                                    IconButton(
                                        onClick = {
                                            showSearchBar = !showSearchBar
                                            if (!showSearchBar) searchQuery = ""
                                        },
                                        modifier = Modifier.testTag("doc_viewer_search_button")
                                    ) {
                                        Icon(
                                            imageVector = if (showSearchBar) Icons.Filled.Close else Icons.Filled.Search,
                                            contentDescription = tr("Cari dalam dokumen", "Search in document")
                                        )
                                    }
                                }

                                Box {
                                    IconButton(
                                        onClick = { showOverflowMenu = true },
                                        modifier = Modifier.testTag("doc_viewer_more_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MoreVert,
                                            contentDescription = tr("Pilihan dokumen", "Document options")
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false }
                                    ) {
                                        if (doc != null && onSummarizeDocument != null) {
                                            DropdownMenuItem(
                                                text = { Text(tr("Ringkasan AI (Gemini)", "AI Summary (Gemini)")) },
                                                leadingIcon = {
                                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                                                },
                                                onClick = { triggerAiSummary(forceRefresh = false) },
                                                modifier = Modifier.testTag("doc_viewer_ai_menu")
                                            )
                                        }
                                        if (isTextModeActive) {
                                            DropdownMenuItem(
                                                text = {
                                                    val styleLabel = when (readerFontStyle) {
                                                        ReaderFontStyle.SANS -> tr("Fon: Sans -> Serif", "Font: Sans -> Serif")
                                                        ReaderFontStyle.SERIF -> tr("Fon: Serif -> Mono", "Font: Serif -> Mono")
                                                        ReaderFontStyle.MONO -> tr("Fon: Mono -> Sans", "Font: Mono -> Sans")
                                                    }
                                                    Text(styleLabel)
                                                },
                                                leadingIcon = {
                                                    Icon(Icons.Filled.TextFields, contentDescription = null)
                                                },
                                                onClick = {
                                                    readerFontStyle = when (readerFontStyle) {
                                                        ReaderFontStyle.SANS -> ReaderFontStyle.SERIF
                                                        ReaderFontStyle.SERIF -> ReaderFontStyle.MONO
                                                        ReaderFontStyle.MONO -> ReaderFontStyle.SANS
                                                    }
                                                    showOverflowMenu = false
                                                },
                                                modifier = Modifier.testTag("doc_viewer_toggle_font")
                                            )
                                            DropdownMenuItem(
                                                text = { Text(tr("Salin Semua Teks", "Copy All Text")) },
                                                leadingIcon = {
                                                    Icon(Icons.Filled.ContentCopy, contentDescription = null)
                                                },
                                                onClick = {
                                                    val copiedText = doc.paragraphs
                                                        .filter { !it.isPageDivider && it.text.isNotBlank() }
                                                        .joinToString("\n\n") { it.text }
                                                    if (copiedText.isNotBlank()) {
                                                        clipboard.setText(AnnotatedString(copiedText))
                                                        copiedBannerText = AppLanguageManager.tr(
                                                            "Semua teks dokumen disalin",
                                                            "Document text copied"
                                                        )
                                                    }
                                                    showOverflowMenu = false
                                                },
                                                modifier = Modifier.testTag("doc_viewer_copy_all_text")
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(tr("Simpan ke Peranti", "Save to Device")) },
                                            leadingIcon = {
                                                Icon(Icons.Filled.Download, contentDescription = null)
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                onSaveToDevice()
                                            },
                                            modifier = Modifier.testTag("doc_viewer_save_menu")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(tr("Buka dengan Aplikasi Lain", "Open with Another App")) },
                                            leadingIcon = {
                                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                onOpenExternally()
                                            },
                                            modifier = Modifier.testTag("doc_viewer_external_menu")
                                        )
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                            )
                        )

                        // Secondary contextual controls bar
                        if (doc != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        if (supportsOriginalMode) {
                                            val originalModeLabel = when (doc.type) {
                                                DiscussionDocumentType.PDF -> tr("Halaman PDF", "PDF Pages")
                                                DiscussionDocumentType.PPTX -> tr("Slaid Asal", "Original Slides")
                                                DiscussionDocumentType.DOCX -> tr("Halaman Asal", "Original Pages")
                                                DiscussionDocumentType.TXT -> tr("Paparan Asal", "Original View")
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                ReaderModePill(
                                                    label = originalModeLabel,
                                                    selected = readerMode == DocumentReaderMode.PAGES,
                                                    onClick = {
                                                        readerMode = DocumentReaderMode.PAGES
                                                        showSearchBar = false
                                                    },
                                                    modifier = Modifier.testTag("doc_viewer_mode_pages")
                                                )
                                                ReaderModePill(
                                                    label = tr("Teks & Ayat", "Text & Verses"),
                                                    selected = readerMode == DocumentReaderMode.TEXT,
                                                    onClick = { readerMode = DocumentReaderMode.TEXT },
                                                    modifier = Modifier.testTag("doc_viewer_mode_text")
                                                )
                                            }

                                            if (readerMode == DocumentReaderMode.PAGES) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    if (doc is ParsedDiscussionDocument.PdfDocument &&
                                                        doc.pages.any { it.verseHighlights.isNotEmpty() }
                                                    ) {
                                                        Surface(
                                                            shape = RoundedCornerShape(50),
                                                            color = if (highlightVersesOnPages) {
                                                                MaterialTheme.colorScheme.primaryContainer
                                                            } else {
                                                                MaterialTheme.colorScheme.surfaceContainerLowest
                                                            },
                                                            border = BorderStroke(
                                                                1.dp,
                                                                if (highlightVersesOnPages) {
                                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                                                } else {
                                                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                                                }
                                                            ),
                                                            modifier = Modifier
                                                                .padding(end = 4.dp)
                                                                .defaultMinSize(minHeight = 32.dp)
                                                                .clip(RoundedCornerShape(50))
                                                                .clickable { highlightVersesOnPages = !highlightVersesOnPages }
                                                                .testTag("doc_viewer_toggle_pdf_highlights")
                                                        ) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = if (highlightVersesOnPages) {
                                                                        Icons.Filled.Visibility
                                                                    } else {
                                                                        Icons.Filled.VisibilityOff
                                                                    },
                                                                    contentDescription = tr("Sorot ayat dalam halaman", "Highlight verses on pages"),
                                                                    tint = if (highlightVersesOnPages) {
                                                                        MaterialTheme.colorScheme.primary
                                                                    } else {
                                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                                    },
                                                                    modifier = Modifier.size(14.dp)
                                                                )
                                                                Text(
                                                                    text = tr("Sorot", "Highlight"),
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = if (highlightVersesOnPages) {
                                                                        MaterialTheme.colorScheme.primary
                                                                    } else {
                                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            pageZoomScale = (pageZoomScale - 0.5f).coerceAtLeast(MIN_PDF_ZOOM_SCALE)
                                                        },
                                                        enabled = pageZoomScale > MIN_PDF_ZOOM_SCALE,
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .testTag("doc_viewer_zoom_out")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.ZoomOut,
                                                            contentDescription = tr("Kecilkan", "Zoom out"),
                                                            modifier = Modifier.size(17.dp)
                                                        )
                                                    }
                                                    Text(
                                                        text = "${(pageZoomScale * 100).roundToInt()}%",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (pageZoomScale > 1.01f) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickable(enabled = pageZoomScale > 1.01f) {
                                                                pageZoomScale = MIN_PDF_ZOOM_SCALE
                                                            }
                                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                                            .testTag("doc_viewer_zoom_reset")
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            pageZoomScale = (pageZoomScale + 0.5f).coerceAtMost(MAX_PDF_ZOOM_SCALE)
                                                        },
                                                        enabled = pageZoomScale < MAX_PDF_ZOOM_SCALE,
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .testTag("doc_viewer_zoom_in")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.ZoomIn,
                                                            contentDescription = tr("Besarkan", "Zoom in"),
                                                            modifier = Modifier.size(17.dp)
                                                        )
                                                    }
                                                }
                                            } else {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    ReaderThemeSwatchRow(
                                                        selectedMode = readerThemeMode,
                                                        onSelectMode = { readerThemeMode = it }
                                                    )
                                                    TextFontSizeStepper(
                                                        fontSizeSp = fontSizeSp,
                                                        onDecrease = {
                                                            fontSizeSp = (fontSizeSp - 1.5f).coerceAtLeast(MIN_READER_FONT_SIZE_SP)
                                                        },
                                                        onIncrease = {
                                                            fontSizeSp = (fontSizeSp + 1.5f).coerceAtMost(MAX_READER_FONT_SIZE_SP)
                                                        }
                                                    )
                                                }
                                            }
                                        } else {
                                            ReaderThemeSwatchRow(
                                                selectedMode = readerThemeMode,
                                                onSelectMode = { readerThemeMode = it }
                                            )
                                            TextFontSizeStepper(
                                                fontSizeSp = fontSizeSp,
                                                onDecrease = {
                                                    fontSizeSp = (fontSizeSp - 1.5f).coerceAtLeast(MIN_READER_FONT_SIZE_SP)
                                                },
                                                onIncrease = {
                                                    fontSizeSp = (fontSizeSp + 1.5f).coerceAtMost(MAX_READER_FONT_SIZE_SP)
                                                }
                                            )
                                        }
                                    }

                                    if (supportsPageSelection) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                                        val currentMarker = remember(doc, currentPageNumber) {
                                            doc.pageMarkers.firstOrNull { it.pageNumber == currentPageNumber }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            PageSelectorControlGroup(
                                                currentPage = currentPageNumber,
                                                totalPages = totalPages,
                                                isSlideMode = isSlideDocument,
                                                onPreviousPage = { jumpToDocumentPage(currentPageNumber - 1) },
                                                onNextPage = { jumpToDocumentPage(currentPageNumber + 1) },
                                                onOpenPagePicker = { showPageSelectorSheet = true }
                                            )
                                            val previewLabel = currentMarker?.preview.orEmpty()
                                            Text(
                                                text = if (previewLabel.isNotBlank()) {
                                                    previewLabel
                                                } else if (isSlideDocument) {
                                                    tr("Ketik untuk pilih slaid", "Tap to select slide")
                                                } else {
                                                    tr("Ketik untuk pilih halaman", "Tap to select page")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(start = 10.dp)
                                                    .clickable { showPageSelectorSheet = true }
                                            )
                                        }
                                    }

                                    AnimatedVisibility(visible = showSearchBar && isTextModeActive) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = searchQuery,
                                                onValueChange = { searchQuery = it },
                                                placeholder = {
                                                    Text(
                                                        text = tr("Cari perkataan atau ayat…", "Search text or verse…"),
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                },
                                                singleLine = true,
                                                textStyle = MaterialTheme.typography.bodySmall,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                                                ),
                                                trailingIcon = {
                                                    if (searchQuery.isNotEmpty()) {
                                                        IconButton(onClick = { searchQuery = "" }) {
                                                            Icon(
                                                                imageVector = Icons.Filled.Close,
                                                                contentDescription = tr("Padam carian", "Clear search"),
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("doc_viewer_search_input")
                                            )

                                            if (searchQuery.isNotBlank()) {
                                                Text(
                                                    text = if (matchingParagraphIndices.isEmpty()) {
                                                        "0/0"
                                                    } else {
                                                        "${activeSearchResultIdx + 1}/${matchingParagraphIndices.size}"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                IconButton(
                                                    onClick = {
                                                        if (matchingParagraphIndices.isNotEmpty()) {
                                                            val prev = if (activeSearchResultIdx - 1 < 0) {
                                                                matchingParagraphIndices.lastIndex
                                                            } else {
                                                                activeSearchResultIdx - 1
                                                            }
                                                            activeSearchResultIdx = prev
                                                            scope.launch {
                                                                textListState.animateScrollToItem(
                                                                    textHeaderOffset + matchingParagraphIndices[prev]
                                                                )
                                                            }
                                                        }
                                                    },
                                                    enabled = matchingParagraphIndices.isNotEmpty(),
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.KeyboardArrowUp,
                                                        contentDescription = tr("Padanan sebelum", "Previous match")
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        if (matchingParagraphIndices.isNotEmpty()) {
                                                            val next = (activeSearchResultIdx + 1) % matchingParagraphIndices.size
                                                            activeSearchResultIdx = next
                                                            scope.launch {
                                                                textListState.animateScrollToItem(
                                                                    textHeaderOffset + matchingParagraphIndices[next]
                                                                )
                                                            }
                                                        }
                                                    },
                                                    enabled = matchingParagraphIndices.isNotEmpty(),
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                                        contentDescription = tr("Padanan seterusnya", "Next match")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                }
                            }
                        } else {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                },
                containerColor = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("discussion_file_viewer_dialog")
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when {
                        isLoading -> {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp)
                            ) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = tr("Membuka dokumen…", "Opening document…"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        parseError != null -> {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (badgeLabel == "PDF") Icons.Filled.PictureAsPdf else Icons.Filled.Description,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = parseError ?: "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(18.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(onClick = onSaveToDevice) {
                                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(tr("Simpan", "Save"))
                                    }
                                    Button(onClick = onOpenExternally) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(tr("Aplikasi Lain", "External App"))
                                    }
                                }
                            }
                        }

                        doc is ParsedDiscussionDocument.PdfDocument && readerMode == DocumentReaderMode.PAGES -> {
                            PdfPagesReaderPane(
                                doc = doc,
                                zoomScale = pageZoomScale,
                                highlightVersesOnPages = highlightVersesOnPages,
                                activeHighlightKey = activePdfHighlightKey,
                                listState = pageListState,
                                headerOffset = originalPagesHeaderOffset,
                                onToggleDoubleTapZoom = {
                                    pageZoomScale = if (pageZoomScale > 1.05f) MIN_PDF_ZOOM_SCALE else 2f
                                },
                                onPinchStart = {
                                    isPinchingActive = true
                                    showPinchHud = true
                                },
                                onPinchZoomDelta = { zoomDelta ->
                                    pageZoomScale = applyPdfPinchZoom(pageZoomScale, zoomDelta)
                                },
                                onPinchEnd = {
                                    isPinchingActive = false
                                },
                                onHighlightClick = { highlightKey, match, coords ->
                                    activePdfHighlightKey = highlightKey
                                    activeVersePopup = DocumentVersePopupTarget(match, coords)
                                },
                                onOpenAllVerses = { showVersesPanel = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        doc is ParsedDiscussionDocument.TextDocument &&
                            textVisualDoc != null &&
                            readerMode == DocumentReaderMode.PAGES -> {
                            OfficeOriginalPagesReaderPane(
                                doc = doc,
                                visualDoc = textVisualDoc,
                                documentKey = documentKey,
                                zoomScale = pageZoomScale,
                                listState = pageListState,
                                headerOffset = originalPagesHeaderOffset,
                                onToggleDoubleTapZoom = {
                                    pageZoomScale = if (pageZoomScale > 1.05f) MIN_PDF_ZOOM_SCALE else 2f
                                },
                                onPinchStart = {
                                    isPinchingActive = true
                                    showPinchHud = true
                                },
                                onPinchZoomDelta = { zoomDelta ->
                                    pageZoomScale = applyPdfPinchZoom(pageZoomScale, zoomDelta)
                                },
                                onPinchEnd = {
                                    isPinchingActive = false
                                },
                                onOpenAllVerses = { showVersesPanel = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        doc != null -> {
                            val activeMatchParagraphIdx = matchingParagraphIndices.getOrNull(activeSearchResultIdx)
                            DocumentTextReaderPane(
                                doc = doc,
                                listState = textListState,
                                lang = lang,
                                fontSizeSp = fontSizeSp,
                                fontStyle = readerFontStyle,
                                themeMode = readerThemeMode,
                                searchQuery = searchQuery.trim(),
                                activeMatchParagraphIndex = activeMatchParagraphIdx,
                                onPinchStart = {
                                    isPinchingActive = true
                                    showPinchHud = true
                                },
                                onPinchFontScaleDelta = { zoomDelta ->
                                    fontSizeSp = applyTextPinchFontSize(fontSizeSp, zoomDelta)
                                },
                                onPinchEnd = {
                                    isPinchingActive = false
                                },
                                onQuickVerseClick = { verse, coords ->
                                    activeVersePopup = DocumentVersePopupTarget(verse, coords)
                                },
                                onJumpToPdfPage = if (supportsOriginalMode) {
                                    { targetPageNum ->
                                        readerMode = DocumentReaderMode.PAGES
                                        showSearchBar = false
                                        val clamped = targetPageNum.coerceIn(1, originalPageCount)
                                        scope.launch {
                                            val pageIndex = (originalPagesHeaderOffset + clamped - 1)
                                                .coerceIn(0, (originalPagesHeaderOffset + originalPageCount - 1).coerceAtLeast(0))
                                            pageListState.scrollToItem(pageIndex)
                                        }
                                    }
                                } else null,
                                onSwitchToPdfPageView = if (supportsOriginalMode) {
                                    { readerMode = DocumentReaderMode.PAGES }
                                } else null,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showPinchHud && doc != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.92f),
                            shadowElevation = 6.dp,
                            modifier = Modifier.testTag("doc_viewer_pinch_hud")
                        ) {
                            val hudText = if (isOriginalModeActive) {
                                tr(
                                    "Zum ${(pageZoomScale * 100).roundToInt()}%",
                                    "Zoom ${(pageZoomScale * 100).roundToInt()}%"
                                )
                            } else {
                                tr(
                                    "Saiz teks ${fontSizeSp.roundToInt()} sp",
                                    "Text size ${fontSizeSp.roundToInt()} sp"
                                )
                            }
                            Text(
                                text = hudText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.inverseOnSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = copiedBannerText != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 20.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.inverseSurface,
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.inverseOnSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = copiedBannerText.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.inverseOnSurface
                                )
                            }
                        }
                    }
                }
            }

            // In-dialog Detected Bible Verses Sheet, Page Selector Sheet & AI Summary Sheet scrim
            AnimatedVisibility(
                visible = (showVersesPanel || showPageSelectorSheet || showAiSummarySheet) && doc != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable {
                            showVersesPanel = false
                            showPageSelectorSheet = false
                            showAiSummarySheet = false
                        }
                )
            }

            AnimatedVisibility(
                visible = showAiSummarySheet && doc != null && onSummarizeDocument != null,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it }),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                if (doc != null && onSummarizeDocument != null) {
                    val activeAiState = if (aiMatchesCurrentDoc) documentAiState else DocumentAiUiState(documentKey = documentKey)
                    DocumentAiSummarySheet(
                        fileName = fileName,
                        badgeLabel = badgeLabel,
                        isSlideDocument = isSlideDocument,
                        pageCount = doc.pageCount,
                        isPreparingPages = isPreparingAiPages,
                        aiState = activeAiState,
                        onRefresh = { triggerAiSummary(forceRefresh = true) },
                        onCopy = { summaryText ->
                            clipboard.setText(AnnotatedString(summaryText))
                            copiedBannerText = AppLanguageManager.tr(
                                "Ringkasan AI disalin",
                                "AI summary copied"
                            )
                        },
                        onClose = { showAiSummarySheet = false },
                        onClear = {
                            showAiSummarySheet = false
                            onClearDocumentAi?.invoke()
                        }
                    )
                }
            }

            AnimatedVisibility(
                visible = showVersesPanel && doc != null,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it }),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                if (doc != null) {
                    DetectedDocumentVersesSheet(
                        verseLocations = doc.verseLocations,
                        showPageBadges = doc.type != DiscussionDocumentType.TXT,
                        isSlideDocument = isSlideDocument,
                        lang = lang,
                        onClose = { showVersesPanel = false },
                        onTapVerse = { loc, coords ->
                            activeVersePopup = DocumentVersePopupTarget(loc.match, coords)
                        },
                        onJumpToLocation = { loc ->
                            showVersesPanel = false
                            scope.launch {
                                if (isOriginalModeActive && loc.pageNumber != null) {
                                    val targetPage = (originalPagesHeaderOffset + loc.pageNumber - 1)
                                        .coerceIn(0, (originalPagesHeaderOffset + originalPageCount - 1).coerceAtLeast(0))
                                    pageListState.animateScrollToItem(targetPage)
                                } else if (loc.paragraphIndex != null) {
                                    if (isOriginalModeActive) {
                                        readerMode = DocumentReaderMode.TEXT
                                    }
                                    textListState.animateScrollToItem(
                                        (textHeaderOffset + loc.paragraphIndex)
                                            .coerceIn(0, (doc.paragraphs.size + textHeaderOffset - 1).coerceAtLeast(0))
                                    )
                                }
                            }
                        }
                    )
                }
            }

            AnimatedVisibility(
                visible = showPageSelectorSheet && supportsPageSelection && doc != null,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it }),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                if (doc != null) {
                    DocumentPageSelectorSheet(
                        pageCount = totalPages,
                        currentPage = currentPageNumber,
                        markers = doc.pageMarkers,
                        isSlideMode = isSlideDocument,
                        onClose = { showPageSelectorSheet = false },
                        onSelectPage = { chosenPage ->
                            showPageSelectorSheet = false
                            jumpToDocumentPage(chosenPage, animate = false)
                        }
                    )
                }
            }

            // Anchored Bible Verse Popup (works both from Pdf Page highlights, chips, Verse Sheet, and Links)
            val popupTarget = activeVersePopup
            if (popupTarget != null) {
                BibleVersePreviewPopup(
                    match = popupTarget.match,
                    anchorCoordinates = popupTarget.anchorCoordinates,
                    onDismiss = {
                        activeVersePopup = null
                        activePdfHighlightKey = null
                    }
                )
            }
        }
    }
}

@Composable
private fun ReaderModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = if (selected) {
            null
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        },
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun ReaderThemeSwatchRow(
    selectedMode: ReaderThemeMode,
    onSelectMode: (ReaderThemeMode) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        ReaderThemeMode.entries.forEach { mode ->
            val selected = selectedMode == mode
            val swatchColor = when (mode) {
                ReaderThemeMode.SYSTEM -> MaterialTheme.colorScheme.surfaceContainerHighest
                ReaderThemeMode.PAPER -> Color(0xFFFAF7F0)
                ReaderThemeMode.SEPIA -> Color(0xFFF3E9D2)
                ReaderThemeMode.DARK -> Color(0xFF1A1E24)
            }
            val label = when (mode) {
                ReaderThemeMode.SYSTEM -> tr("Tema Sistem", "System Theme")
                ReaderThemeMode.PAPER -> tr("Kertas Putih", "White Paper")
                ReaderThemeMode.SEPIA -> tr("Sepia Hangat", "Warm Sepia")
                ReaderThemeMode.DARK -> tr("Mod Gelap", "Dark Mode")
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { onSelectMode(mode) }
                    .testTag("doc_viewer_theme_${mode.name.lowercase()}")
            ) {
                Surface(
                    shape = CircleShape,
                    color = swatchColor,
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier.size(20.dp)
                ) {
                    if (selected) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = label,
                                tint = if (mode == ReaderThemeMode.DARK) Color(0xFF7CC4FA) else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextFontSizeStepper(
    fontSizeSp: Float,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        IconButton(
            onClick = onDecrease,
            enabled = fontSizeSp > MIN_READER_FONT_SIZE_SP,
            modifier = Modifier
                .size(36.dp)
                .testTag("doc_viewer_font_decrease")
        ) {
            Icon(
                imageVector = Icons.Filled.TextDecrease,
                contentDescription = tr("Kecilkan teks", "Decrease text size"),
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = "${fontSizeSp.roundToInt()}",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("doc_viewer_font_size_label")
        )
        IconButton(
            onClick = onIncrease,
            enabled = fontSizeSp < MAX_READER_FONT_SIZE_SP,
            modifier = Modifier
                .size(36.dp)
                .testTag("doc_viewer_font_increase")
        ) {
            Icon(
                imageVector = Icons.Filled.TextIncrease,
                contentDescription = tr("Besarkan teks", "Increase text size"),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun Modifier.pinchScaleGesture(
    enabled: Boolean = true,
    onPinchStart: () -> Unit = {},
    onPinchZoomDelta: (Float) -> Unit,
    onPinchEnd: () -> Unit = {}
): Modifier {
    if (!enabled) return this
    val latestOnPinchStart by rememberUpdatedState(onPinchStart)
    val latestOnPinchZoomDelta by rememberUpdatedState(onPinchZoomDelta)
    val latestOnPinchEnd by rememberUpdatedState(onPinchEnd)

    return this.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var isPinching = false
            try {
                do {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val pressedCount = event.changes.count { it.pressed }
                    if (pressedCount >= 2) {
                        if (!isPinching) {
                            isPinching = true
                            latestOnPinchStart()
                        }
                        val zoomChange = event.calculateZoom()
                        if (zoomChange.isFinite() && abs(zoomChange - 1f) > 0.002f) {
                            latestOnPinchZoomDelta(zoomChange)
                        }
                        event.changes.forEach { it.consume() }
                    } else if (isPinching) {
                        event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            } finally {
                if (isPinching) {
                    latestOnPinchEnd()
                }
            }
        }
    }
}

private class PdfRenderSession(
    private val file: File
) {
    private val mutex = Mutex()
    private val pfd: ParcelFileDescriptor =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer: PdfRenderer = PdfRenderer(pfd)
    private val cache = object : LruCache<String, ImageBitmap>(8) {}

    val pageCount: Int get() = renderer.pageCount

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        if (pageIndex < 0 || pageIndex >= pageCount) return@withContext null
        val safeTargetWidth = targetWidthPx.coerceIn(320, 2200)
        val cacheKey = "${pageIndex}_$safeTargetWidth"
        synchronized(cache) {
            cache.get(cacheKey)
        }?.let { return@withContext it }

        mutex.withLock {
            synchronized(cache) {
                cache.get(cacheKey)
            }?.let { return@withLock it }

            runCatching {
                renderer.openPage(pageIndex).use { page ->
                    val pageWidth = page.width.coerceAtLeast(1)
                    val pageHeight = page.height.coerceAtLeast(1)
                    val scale = safeTargetWidth.toFloat() / pageWidth.toFloat()
                    val bmpWidth = safeTargetWidth
                    val bmpHeight = (pageHeight * scale).roundToInt().coerceIn(1, 4096)
                    val bitmap = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(AndroidColor.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val img = bitmap.asImageBitmap()
                    synchronized(cache) {
                        cache.put(cacheKey, img)
                    }
                    img
                }
            }.getOrNull()
        }
    }

    fun close() {
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}

@Composable
private fun PdfPagesReaderPane(
    doc: ParsedDiscussionDocument.PdfDocument,
    zoomScale: Float,
    highlightVersesOnPages: Boolean,
    activeHighlightKey: String?,
    listState: LazyListState,
    headerOffset: Int,
    onToggleDoubleTapZoom: () -> Unit,
    onPinchStart: () -> Unit,
    onPinchZoomDelta: (Float) -> Unit,
    onPinchEnd: () -> Unit,
    onHighlightClick: (String, DetectedBibleVerseMatch, LayoutCoordinates?) -> Unit,
    onOpenAllVerses: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val session = remember(doc.tempPdfFile.absolutePath) {
        runCatching { PdfRenderSession(doc.tempPdfFile) }.getOrNull()
    }

    DisposableEffect(session) {
        onDispose {
            session?.close()
        }
    }

    if (session == null) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier.padding(24.dp)
        ) {
            Text(
                text = tr(
                    "Tidak dapat memaparkan halaman PDF ini secara visual.",
                    "Unable to visually render pages for this PDF."
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val allTextBlank = remember(doc.pages) {
        doc.pages.all { it.extractedText.isBlank() }
    }
    val pageLabelPrefix = tr("Hal.", "Pg.")

    BoxWithConstraints(
        modifier = modifier.pinchScaleGesture(
            onPinchStart = onPinchStart,
            onPinchZoomDelta = onPinchZoomDelta,
            onPinchEnd = onPinchEnd
        )
    ) {
        val basePageWidthDp = (maxWidth - 34.dp).coerceAtLeast(240.dp).coerceAtMost(860.dp)
        val zoomedWidthDp = basePageWidthDp * zoomScale
        val renderQualityMultiplier = if (zoomScale > 1.85f) 2.5f else 1.75f
        val renderTargetPx = with(density) { (basePageWidthDp * renderQualityMultiplier).toPx().roundToInt() }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 12.dp, end = 22.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .testTag("doc_viewer_pdf_pages_list")
        ) {
            if (allTextBlank) {
                item(key = "pdf_image_only_notice") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 860.dp)
                    ) {
                        Text(
                            text = tr(
                                "PDF ini kelihatan seperti dokumen imbasan/imej tanpa lapisan teks boleh dikesan.",
                                "This PDF appears to be an image/scanned document without an embedded text layer for verse detection."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            } else if (doc.verseLocations.isNotEmpty()) {
                item(key = "pdf_verse_banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 860.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenAllVerses)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = tr(
                                    "${doc.verseLocations.size} ayat Alkitab dikesan. Ketik sorotan ayat pada halaman atau lihat senarai.",
                                    "${doc.verseLocations.size} Bible verses detected. Tap highlighted verses on pages or view list."
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            itemsIndexed(
                items = doc.pages,
                key = { _, page -> "pdf_page_${page.pageNumber}" }
            ) { index, page ->
                var renderedBitmap by remember(doc.tempPdfFile.absolutePath, page.pageNumber) {
                    mutableStateOf<ImageBitmap?>(null)
                }

                LaunchedEffect(doc.tempPdfFile.absolutePath, page.pageNumber, renderTargetPx) {
                    renderedBitmap = session.renderPage(index, renderTargetPx)
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 860.dp)
                        .testTag("doc_viewer_pdf_page_${page.pageNumber}")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = tr(
                                    "Halaman ${page.pageNumber} / ${doc.pageCount}",
                                    "Page ${page.pageNumber} / ${doc.pageCount}"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (page.detectedVerses.isNotEmpty()) {
                                val uniqueCount = remember(page.detectedVerses) {
                                    page.detectedVerses.distinctBy { it.canonicalEnglishRef }.size
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = tr("$uniqueCount ayat", "$uniqueCount verses"),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                        val bitmap = renderedBitmap
                        val horizontalScroll = rememberScrollState()
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White)
                                .then(
                                    if (zoomScale > 1.05f) {
                                        Modifier.horizontalScroll(horizontalScroll)
                                    } else {
                                        Modifier
                                    }
                                )
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onDoubleTap = { onToggleDoubleTapZoom() }
                                    )
                                }
                        ) {
                            if (bitmap != null) {
                                val aspectRatio = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()
                                val targetHeightDp = (zoomedWidthDp / aspectRatio).coerceAtLeast(140.dp)
                                val highlightAccent = MaterialTheme.colorScheme.primary

                                Box(
                                    modifier = Modifier
                                        .width(zoomedWidthDp)
                                        .height(targetHeightDp)
                                ) {
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = tr(
                                            "Halaman PDF ${page.pageNumber}",
                                            "PDF Page ${page.pageNumber}"
                                        ),
                                        contentScale = ContentScale.FillBounds,
                                        modifier = Modifier.fillMaxSize()
                                    )

                                    if (highlightVersesOnPages && page.verseHighlights.isNotEmpty()) {
                                        page.verseHighlights.forEachIndexed { hIdx, highlight ->
                                            val exactKey = "${page.pageNumber}_${highlight.match.canonicalEnglishRef}_${highlight.match.start}"
                                            val refKey = "${page.pageNumber}_${highlight.match.canonicalEnglishRef}"
                                            val isSelected = activeHighlightKey == exactKey || activeHighlightKey == refKey
                                            val fillAlpha = if (isSelected) 0.36f else 0.19f
                                            val underlineColor = if (isSelected) {
                                                highlightAccent
                                            } else {
                                                highlightAccent.copy(alpha = 0.85f)
                                            }

                                            highlight.rects.forEachIndexed { rIdx, rect ->
                                                val leftDp = zoomedWidthDp * rect.left
                                                val topDp = targetHeightDp * rect.top
                                                val rectWidthDp = (zoomedWidthDp * rect.width).coerceAtLeast(14.dp)
                                                val rectHeightDp = (targetHeightDp * rect.height).coerceAtLeast(11.dp)
                                                var highlightCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

                                                Box(
                                                    modifier = Modifier
                                                        .offset(
                                                            x = (leftDp - 2.dp).coerceAtLeast(0.dp),
                                                            y = (topDp - 3.dp).coerceAtLeast(0.dp)
                                                        )
                                                        .width(rectWidthDp + 4.dp)
                                                        .height(rectHeightDp + 6.dp)
                                                        .onGloballyPositioned { highlightCoords = it }
                                                        .clickable {
                                                            onHighlightClick(exactKey, highlight.match, highlightCoords)
                                                        }
                                                        .padding(horizontal = 2.dp, vertical = 3.dp)
                                                        .clip(RoundedCornerShape(3.dp))
                                                        .background(highlightAccent.copy(alpha = fillAlpha))
                                                        .drawBehind {
                                                            val strokePx = (if (isSelected) 2.2.dp else 1.4.dp).toPx()
                                                            drawLine(
                                                                color = underlineColor,
                                                                start = Offset(0f, size.height - strokePx / 2f),
                                                                end = Offset(size.width, size.height - strokePx / 2f),
                                                                strokeWidth = strokePx
                                                            )
                                                        }
                                                        .testTag("pdf_page_${page.pageNumber}_verse_highlight_${hIdx}_$rIdx")
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(260.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "pdf_bottom_spacer") {
                Spacer(Modifier.height(24.dp))
            }
        }

        DocumentFastScrollbar(
            listState = listState,
            labelForItemIndex = { itemIdx ->
                val pageNum = (itemIdx - headerOffset + 1).coerceIn(1, doc.pageCount.coerceAtLeast(1))
                "$pageLabelPrefix $pageNum / ${doc.pageCount}"
            },
            thumbTestTag = "doc_viewer_pdf_fast_scrollbar",
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }
}

private class OfficeRenderSession(
    private val visualDoc: OriginalVisualDocument
) {
    private val mutex = Mutex()
    private val cache = object : LruCache<String, ImageBitmap>(8) {}

    val pageCount: Int get() = visualDoc.visualPageCount

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        if (pageIndex < 0 || pageIndex >= pageCount) return@withContext null
        val safeTargetWidth = targetWidthPx.coerceIn(360, 2200)
        val cacheKey = "${pageIndex}_$safeTargetWidth"
        synchronized(cache) {
            cache.get(cacheKey)
        }?.let { return@withContext it }

        mutex.withLock {
            synchronized(cache) {
                cache.get(cacheKey)
            }?.let { return@withLock it }

            runCatching {
                OriginalDocumentBitmapRenderer.renderPage(visualDoc, pageIndex, safeTargetWidth)
                    ?.asImageBitmap()
                    ?.also { img ->
                        synchronized(cache) {
                            cache.put(cacheKey, img)
                        }
                    }
            }.getOrNull()
        }
    }

    fun clear() {
        synchronized(cache) {
            cache.evictAll()
        }
    }
}

@Composable
private fun OfficeOriginalPagesReaderPane(
    doc: ParsedDiscussionDocument.TextDocument,
    visualDoc: OriginalVisualDocument,
    documentKey: String,
    zoomScale: Float,
    listState: LazyListState,
    headerOffset: Int,
    onToggleDoubleTapZoom: () -> Unit,
    onPinchStart: () -> Unit,
    onPinchZoomDelta: (Float) -> Unit,
    onPinchEnd: () -> Unit,
    onOpenAllVerses: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val session = remember(documentKey, visualDoc) {
        OfficeRenderSession(visualDoc)
    }

    DisposableEffect(session) {
        onDispose {
            session.clear()
        }
    }

    val totalVisualCount = visualDoc.visualPageCount.coerceAtLeast(1)
    val isSlideMode = doc.type == DiscussionDocumentType.PPTX
    val fastScrollPrefix = if (isSlideMode) tr("Slaid", "Slide") else tr("Hal.", "Pg.")

    BoxWithConstraints(
        modifier = modifier.pinchScaleGesture(
            onPinchStart = onPinchStart,
            onPinchZoomDelta = onPinchZoomDelta,
            onPinchEnd = onPinchEnd
        )
    ) {
        val basePageWidthDp = (maxWidth - 34.dp).coerceAtLeast(240.dp).coerceAtMost(860.dp)
        val zoomedWidthDp = basePageWidthDp * zoomScale
        val renderQualityMultiplier = if (zoomScale > 1.85f) 2.5f else 1.75f
        val renderTargetPx = with(density) { (basePageWidthDp * renderQualityMultiplier).toPx().roundToInt() }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 12.dp, end = 22.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .testTag("doc_viewer_original_pages_list")
        ) {
            if (doc.verseLocations.isNotEmpty()) {
                item(key = "office_verse_banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 860.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenAllVerses)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = tr(
                                    "${doc.verseLocations.size} ayat Alkitab dikesan. Ketik untuk lihat senarai ayat atau tukar ke Teks & Ayat.",
                                    "${doc.verseLocations.size} Bible verses detected. Tap to view verses or switch to Text & Verses."
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            items(
                count = totalVisualCount,
                key = { idx -> "office_visual_page_${idx + 1}" }
            ) { index ->
                val pageNumber = index + 1
                var renderedBitmap by remember(documentKey, pageNumber) {
                    mutableStateOf<ImageBitmap?>(null)
                }

                LaunchedEffect(documentKey, pageNumber, renderTargetPx) {
                    renderedBitmap = session.renderPage(index, renderTargetPx)
                }

                val pageVerseCount = remember(doc.verseLocations, pageNumber, isSlideMode, doc.type) {
                    if (doc.type == DiscussionDocumentType.PPTX || doc.type == DiscussionDocumentType.DOCX) {
                        doc.verseLocations
                            .filter { it.pageNumber == pageNumber }
                            .distinctBy { it.match.canonicalEnglishRef }
                            .size
                    } else {
                        0
                    }
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 860.dp)
                        .testTag("doc_viewer_original_page_$pageNumber")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = if (isSlideMode) {
                                    tr(
                                        "Slaid $pageNumber / $totalVisualCount",
                                        "Slide $pageNumber / $totalVisualCount"
                                    )
                                } else {
                                    tr(
                                        "Halaman $pageNumber / $totalVisualCount",
                                        "Page $pageNumber / $totalVisualCount"
                                    )
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (pageVerseCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = tr("$pageVerseCount ayat", "$pageVerseCount verses"),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                        val bitmap = renderedBitmap
                        val horizontalScroll = rememberScrollState()
                        val targetHeightDp = (zoomedWidthDp / visualDoc.aspectRatio).coerceAtLeast(140.dp)

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White)
                                .then(
                                    if (zoomScale > 1.05f) {
                                        Modifier.horizontalScroll(horizontalScroll)
                                    } else {
                                        Modifier
                                    }
                                )
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onDoubleTap = { onToggleDoubleTapZoom() }
                                    )
                                }
                        ) {
                            if (bitmap != null) {
                                Box(
                                    modifier = Modifier
                                        .width(zoomedWidthDp)
                                        .height(targetHeightDp)
                                ) {
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = if (isSlideMode) {
                                            tr("Slaid asal $pageNumber", "Original Slide $pageNumber")
                                        } else {
                                            tr("Halaman asal $pageNumber", "Original Page $pageNumber")
                                        },
                                        contentScale = ContentScale.FillBounds,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(targetHeightDp.coerceAtMost(280.dp))
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "office_bottom_spacer") {
                Spacer(Modifier.height(24.dp))
            }
        }

        DocumentFastScrollbar(
            listState = listState,
            labelForItemIndex = { itemIdx ->
                val pageNum = (itemIdx - headerOffset + 1).coerceIn(1, totalVisualCount)
                "$fastScrollPrefix $pageNum / $totalVisualCount"
            },
            thumbTestTag = "doc_viewer_original_fast_scrollbar",
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }
}

@Composable
private fun DocumentTextReaderPane(
    doc: ParsedDiscussionDocument,
    listState: LazyListState,
    lang: AppLanguage,
    fontSizeSp: Float,
    fontStyle: ReaderFontStyle,
    themeMode: ReaderThemeMode,
    searchQuery: String,
    activeMatchParagraphIndex: Int?,
    onPinchStart: () -> Unit,
    onPinchFontScaleDelta: (Float) -> Unit,
    onPinchEnd: () -> Unit,
    onQuickVerseClick: (DetectedBibleVerseMatch, LayoutCoordinates?) -> Unit,
    onJumpToPdfPage: ((Int) -> Unit)?,
    onSwitchToPdfPageView: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    if (doc.paragraphs.isEmpty() || doc.paragraphs.all { it.isPageDivider }) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = modifier.padding(24.dp)
        ) {
            Text(
                text = tr(
                    "Tiada teks dapat diekstrak daripada dokumen ini.",
                    "No selectable text could be extracted from this document."
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (onSwitchToPdfPageView != null) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = onSwitchToPdfPageView) {
                    val backLabel = when (doc.type) {
                        DiscussionDocumentType.PDF -> tr("Kembali ke Paparan Halaman PDF", "Back to PDF Page View")
                        DiscussionDocumentType.PPTX -> tr("Kembali ke Slaid Asal", "Back to Original Slides")
                        else -> tr("Kembali ke Paparan Asal", "Back to Original View")
                    }
                    Text(backLabel)
                }
            }
        }
        return
    }

    val context = LocalContext.current
    remember(context) { BibleVerseRepository.ensureTranslationLoaded(context) }
    val selectedTranslation by BibleVerseRepository.selectedTranslation.collectAsStateWithLifecycle()

    val palette = resolveReaderPalette(themeMode)
    val fontFamily = when (fontStyle) {
        ReaderFontStyle.SANS -> FontFamily.SansSerif
        ReaderFontStyle.SERIF -> FontFamily.Serif
        ReaderFontStyle.MONO -> FontFamily.Monospace
    }

    val wordCount = remember(doc.paragraphs) {
        doc.paragraphs
            .asSequence()
            .filter { !it.isPageDivider && it.text.isNotBlank() }
            .sumOf { para -> para.text.trim().split(Regex("""\s+""")).count { it.isNotEmpty() } }
    }
    val readMinutes = remember(wordCount) {
        ((wordCount + 179) / 180).coerceAtLeast(1)
    }
    val uniqueQuickVerses = remember(doc.verseLocations) {
        doc.verseLocations.map { it.match }.distinctBy { it.canonicalEnglishRef }
    }
    val pdfWarning = (doc as? ParsedDiscussionDocument.PdfDocument)?.extractionWarning
    val pageLabelPrefix = if (doc.type == DiscussionDocumentType.PPTX) {
        tr("Slaid", "Slide")
    } else {
        tr("Hal.", "Pg.")
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .pinchScaleGesture(
                onPinchStart = onPinchStart,
                onPinchZoomDelta = onPinchFontScaleDelta,
                onPinchEnd = onPinchEnd
            )
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 26.dp, top = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .testTag("doc_viewer_text_list")
        ) {
            item(key = "reader_overview_header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.cardSurface,
                        border = BorderStroke(1.dp, palette.divider.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = tr(
                                    "$wordCount patah perkataan • ~$readMinutes min bacaan",
                                    "$wordCount words • ~$readMinutes min read"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = palette.textSecondary
                            )
                            if (uniqueQuickVerses.isNotEmpty()) {
                                Text(
                                    text = tr(
                                        "${uniqueQuickVerses.size} rujukan unik",
                                        "${uniqueQuickVerses.size} unique refs"
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accent
                                )
                            }
                        }
                    }

                    if (!pdfWarning.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = pdfWarning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    if (uniqueQuickVerses.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("doc_viewer_text_quick_verses")
                        ) {
                            items(
                                items = uniqueQuickVerses,
                                key = { it.canonicalEnglishRef }
                            ) { verse ->
                                val label = BibleVerseDetector.formatReferenceForTranslation(
                                    match = verse,
                                    translation = selectedTranslation
                                )
                                var chipCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = palette.accent.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 34.dp)
                                        .onGloballyPositioned { chipCoords = it }
                                        .clip(RoundedCornerShape(50))
                                        .clickable { onQuickVerseClick(verse, chipCoords) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MenuBook,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.accent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            itemsIndexed(
                items = doc.paragraphs,
                key = { _, p -> p.id }
            ) { index, paragraph ->
                if (paragraph.isPageDivider) {
                    val pageNum = paragraph.pageNumber
                    val pageVerseCount = remember(paragraph.detectedVerses) {
                        paragraph.detectedVerses.distinctBy { it.canonicalEnglishRef }.size
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 2.dp)
                    ) {
                        HorizontalDivider(
                            color = palette.divider.copy(alpha = 0.65f),
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = palette.cardSurface,
                            border = BorderStroke(1.dp, palette.divider.copy(alpha = 0.65f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = paragraph.text,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textSecondary
                                )
                                if (pageVerseCount > 0) {
                                    Text(
                                        text = "• " + tr("$pageVerseCount ayat", "$pageVerseCount verses"),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.accent
                                    )
                                }
                            }
                        }
                        if (onJumpToPdfPage != null && pageNum != null) {
                            val jumpLabel = when (doc.type) {
                                DiscussionDocumentType.PDF -> tr("Lihat PDF", "View PDF")
                                DiscussionDocumentType.PPTX -> tr("Lihat Slaid", "View Slide")
                                else -> tr("Lihat Asal", "View Original")
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = palette.accent.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onJumpToPdfPage(pageNum) }
                                    .testTag("doc_viewer_jump_pdf_page_$pageNum")
                            ) {
                                Text(
                                    text = jumpLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accent,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                        HorizontalDivider(
                            color = palette.divider.copy(alpha = 0.65f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    val isSearchMatch = searchQuery.isNotBlank() &&
                        paragraph.text.contains(searchQuery, ignoreCase = true)
                    val isFocusedMatch = activeMatchParagraphIndex == index

                    val paragraphModifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isFocusedMatch) {
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            } else if (isSearchMatch) {
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.cardSurface)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            } else if (paragraph.isBullet) {
                                Modifier.padding(start = 10.dp)
                            } else {
                                Modifier
                            }
                        )

                    val baseStyle = when {
                        paragraph.isHeading -> MaterialTheme.typography.titleMedium.copy(
                            fontSize = (fontSizeSp + 4.5f).sp,
                            lineHeight = ((fontSizeSp + 4.5f) * 1.36f).sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fontFamily
                        )
                        paragraph.isSubheading -> MaterialTheme.typography.titleSmall.copy(
                            fontSize = (fontSizeSp + 1.8f).sp,
                            lineHeight = ((fontSizeSp + 1.8f) * 1.40f).sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = fontFamily
                        )
                        else -> MaterialTheme.typography.bodyMedium.copy(
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.58f).sp,
                            fontFamily = fontFamily
                        )
                    }

                    val textColor = when {
                        paragraph.isHeading -> palette.textPrimary
                        paragraph.isSubheading -> palette.accent
                        else -> palette.textPrimary.copy(alpha = 0.92f)
                    }

                    SelectionContainer {
                        LinkifiedText(
                            text = paragraph.text,
                            style = baseStyle,
                            color = textColor,
                            linkColor = palette.accent,
                            bibleContextHint = paragraph.bibleContextHint,
                            enableBibleVerseDetection = true,
                            highlightQuery = searchQuery,
                            modifier = paragraphModifier
                        )
                    }
                }
            }

            item(key = "doc_text_bottom_spacer") {
                Spacer(Modifier.height(28.dp))
            }
        }

        DocumentFastScrollbar(
            listState = listState,
            labelForItemIndex = { itemIdx ->
                if (doc.pageCount > 1) {
                    val paraIdx = (itemIdx - 1).coerceIn(0, (doc.paragraphs.lastIndex).coerceAtLeast(0))
                    val p = (doc.paragraphs.getOrNull(paraIdx)?.pageNumber ?: 1).coerceIn(1, doc.pageCount)
                    "$pageLabelPrefix $p / ${doc.pageCount}"
                } else {
                    val denom = (doc.paragraphs.size).coerceAtLeast(1).toFloat()
                    val pct = (((itemIdx - 1).coerceAtLeast(0) / denom) * 100f).roundToInt().coerceIn(0, 100)
                    "$pct%"
                }
            },
            thumbTestTag = "doc_viewer_text_fast_scrollbar",
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }
}

@Composable
private fun DetectedDocumentVersesSheet(
    verseLocations: List<DocumentVerseLocation>,
    showPageBadges: Boolean,
    isSlideDocument: Boolean,
    lang: AppLanguage,
    onClose: () -> Unit,
    onTapVerse: (DocumentVerseLocation, LayoutCoordinates?) -> Unit,
    onJumpToLocation: (DocumentVerseLocation) -> Unit
) {
    val context = LocalContext.current
    remember(context) { BibleVerseRepository.ensureTranslationLoaded(context) }
    val selectedTranslation by BibleVerseRepository.selectedTranslation.collectAsStateWithLifecycle()

    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 8.dp,
        shadowElevation = 16.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .heightIn(max = 460.dp)
            .navigationBarsPadding()
            .testTag("doc_viewer_verses_sheet")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tr(
                            "Ayat Alkitab Dikesan (${verseLocations.size})",
                            "Detected Bible Verses (${verseLocations.size})"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = tr("Tutup", "Close")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    items = verseLocations,
                    key = { idx, loc -> "${loc.match.canonicalEnglishRef}_${loc.pageNumber ?: 0}_$idx" }
                ) { idx, loc ->
                    val refLabel = BibleVerseDetector.formatReferenceForTranslation(
                        match = loc.match,
                        translation = selectedTranslation
                    )
                    var rowCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { rowCoords = it }
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onTapVerse(loc, rowCoords) }
                            .testTag("doc_viewer_verse_sheet_item_$idx")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = refLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (!loc.match.displayText.equals(refLabel, ignoreCase = true)) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                        ) {
                                            Text(
                                                text = loc.match.displayText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    if (showPageBadges && loc.pageNumber != null) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = if (isSlideDocument) {
                                                    tr("Slaid ${loc.pageNumber}", "Slide ${loc.pageNumber}")
                                                } else {
                                                    tr("Hal. ${loc.pageNumber}", "Pg. ${loc.pageNumber}")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                if (loc.snippet.isNotBlank()) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = loc.snippet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (loc.pageNumber != null || loc.paragraphIndex != null) {
                                IconButton(
                                    onClick = { onJumpToLocation(loc) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MyLocation,
                                        contentDescription = tr("Pergi ke lokasi", "Jump to location"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
}

private suspend fun renderSampledPdfPagesForAi(
    tempPdfFile: File,
    pageCount: Int
): List<Bitmap> = withContext(Dispatchers.IO) {
    val indices = selectSampledPdfPageIndices(pageCount, MAX_DOCUMENT_AI_IMAGE_PAGES)
    if (indices.isEmpty()) return@withContext emptyList()
    val bitmaps = mutableListOf<Bitmap>()
    runCatching {
        ParcelFileDescriptor.open(tempPdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val actualCount = renderer.pageCount
                indices.filter { it in 0 until actualCount }.forEach { pageIdx ->
                    renderer.openPage(pageIdx).use { page ->
                        val pageWidth = page.width.coerceAtLeast(1)
                        val pageHeight = page.height.coerceAtLeast(1)
                        val targetWidth = 768
                        val scale = targetWidth.toFloat() / pageWidth.toFloat()
                        val targetHeight = (pageHeight * scale).roundToInt().coerceIn(1, 1400)
                        val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmaps.add(bmp)
                    }
                }
            }
        }
    }
    bitmaps
}

@Composable
private fun DocumentAiSummarySheet(
    fileName: String,
    badgeLabel: String,
    isSlideDocument: Boolean,
    pageCount: Int,
    isPreparingPages: Boolean,
    aiState: DocumentAiUiState,
    onRefresh: () -> Unit,
    onCopy: (String) -> Unit,
    onClose: () -> Unit,
    onClear: () -> Unit
) {
    val isBusy = isPreparingPages || aiState.isLoading
    val hasError = !isBusy && aiState.errorMessage != null
    val metaSubtitle = buildList {
        add(badgeLabel)
        if (pageCount > 0) {
            if (isSlideDocument) {
                add(tr("$pageCount slaid", "$pageCount slides"))
            } else if (badgeLabel == "PDF" || badgeLabel == "DOCX") {
                add(tr("$pageCount halaman", "$pageCount pages"))
            }
        }
        add(fileName)
    }.joinToString(" • ")

    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 8.dp,
        shadowElevation = 16.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .heightIn(min = 210.dp, max = 540.dp)
            .navigationBarsPadding()
            .testTag("doc_viewer_ai_summary_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (hasError) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (hasError) {
                                    Icons.Filled.ErrorOutline
                                } else {
                                    Icons.Filled.AutoAwesome
                                },
                                contentDescription = null,
                                tint = if (hasError) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = tr("Ringkasan Gemini AI", "Gemini AI Summary"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isBusy && aiState.text.isNotBlank()) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Text(
                            text = metaSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isBusy) {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("doc_viewer_ai_summary_refresh")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = tr("Jana semula ringkasan", "Regenerate summary"),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (!isBusy && aiState.text.isNotBlank()) {
                        IconButton(
                            onClick = { onCopy(aiState.text) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("doc_viewer_ai_summary_copy")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = tr("Salin ringkasan AI", "Copy AI summary"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("doc_viewer_ai_summary_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = tr("Tutup", "Close"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                when {
                    isBusy && aiState.text.isBlank() -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                                .testTag("doc_viewer_ai_summary_loading")
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (isPreparingPages) {
                                    tr(
                                        "Menyediakan halaman dokumen untuk analisis Gemini…",
                                        "Preparing document pages for Gemini analysis…"
                                    )
                                } else {
                                    tr(
                                        "Meringkaskan kandungan dokumen dengan Gemini…",
                                        "Summarizing document content with Gemini…"
                                    )
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    aiState.errorMessage != null -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Text(
                                    text = aiState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = onRefresh,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("doc_viewer_ai_summary_retry")
                                    ) {
                                        Text(tr("Cuba Lagi", "Try Again"))
                                    }
                                    TextButton(
                                        onClick = onClear,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(tr("Tutup", "Dismiss"))
                                    }
                                }
                            }
                        }
                    }

                    aiState.text.isNotBlank() -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SelectionContainer(
                                modifier = Modifier.padding(14.dp)
                            ) {
                                LinkifiedText(
                                    text = aiState.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    enableBibleVerseDetection = true,
                                    modifier = Modifier.testTag("doc_viewer_ai_summary_text")
                                )
                            }
                        }
                        if (!isBusy) {
                            Text(
                                text = tr(
                                    "Ringkasan dijana oleh Gemini AI berdasarkan kandungan dokumen yang dibuka.",
                                    "Summary generated by Gemini AI from the opened document content."
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
