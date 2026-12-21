package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BibleTranslation
import com.example.data.BibleVerseDetector
import com.example.data.BibleVerseFetchResult
import com.example.data.BibleVerseRepository
import com.example.data.DetectedBibleVerseMatch
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import kotlin.math.abs
import kotlin.math.roundToInt

data class DetectedLinkMatch(
    val start: Int,
    val endExclusive: Int,
    val displayText: String,
    val resolvedUrl: String
)

private sealed interface InlineSpanEntry {
    val start: Int
    val endExclusive: Int

    data class WebUrl(val link: DetectedLinkMatch) : InlineSpanEntry {
        override val start: Int get() = link.start
        override val endExclusive: Int get() = link.endExclusive
    }

    data class BibleVerse(val verse: DetectedBibleVerseMatch) : InlineSpanEntry {
        override val start: Int get() = verse.start
        override val endExclusive: Int get() = verse.endExclusive
    }
}

private data class ActiveBibleVersePopup(
    val match: DetectedBibleVerseMatch,
    val anchorRectInText: Rect
)

private val URL_REGEX = Regex(
    """(?i)\b(?:https?://|www\.)[^\s<>"{}|\\^`\[\]]+"""
)

fun extractDetectedLinks(text: String): List<DetectedLinkMatch> {
    if (text.isBlank()) return emptyList()
    return URL_REGEX.findAll(text).mapNotNull { match ->
        var raw = match.value
        var end = match.range.last + 1
        while (raw.isNotEmpty()) {
            val last = raw.last()
            val shouldTrim = when (last) {
                '.', ',', ';', ':', '!', '?' -> true
                ')' -> raw.count { it == '(' } < raw.count { it == ')' }
                else -> false
            }
            if (shouldTrim) {
                raw = raw.dropLast(1)
                end -= 1
            } else {
                break
            }
        }
        if (raw.isBlank()) return@mapNotNull null
        val resolved = if (raw.startsWith("http://", ignoreCase = true) ||
            raw.startsWith("https://", ignoreCase = true)
        ) {
            raw
        } else {
            "https://$raw"
        }
        DetectedLinkMatch(
            start = match.range.first,
            endExclusive = end,
            displayText = raw,
            resolvedUrl = resolved
        )
    }.toList()
}

@Composable
fun LinkifiedText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    linkColor: Color = MaterialTheme.colorScheme.primary,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    bibleContextHint: String? = null,
    enableBibleVerseDetection: Boolean = true,
    highlightQuery: String = ""
) {
    val uriHandler = LocalUriHandler.current
    val cleanQuery = remember(highlightQuery) { highlightQuery.trim() }
    val links = remember(text) { extractDetectedLinks(text) }
    val verseMatches = remember(text, bibleContextHint, links, enableBibleVerseDetection) {
        if (!enableBibleVerseDetection) {
            emptyList()
        } else {
            val excluded = links.map { it.start until it.endExclusive }
            BibleVerseDetector.extractDetectedBibleVerses(
                text = text,
                bibleContextHint = bibleContextHint,
                excludedRanges = excluded
            )
        }
    }
    val searchRanges = remember(text, cleanQuery) {
        if (cleanQuery.isEmpty() || text.isEmpty()) {
            emptyList()
        } else {
            val found = mutableListOf<IntRange>()
            var searchFrom = 0
            while (searchFrom < text.length) {
                val idx = text.indexOf(cleanQuery, startIndex = searchFrom, ignoreCase = true)
                if (idx < 0) break
                val end = (idx + cleanQuery.length).coerceAtMost(text.length)
                if (end > idx) {
                    found.add(idx until end)
                }
                searchFrom = end
            }
            found
        }
    }

    if (links.isEmpty() && verseMatches.isEmpty() && searchRanges.isEmpty()) {
        Text(
            text = text,
            modifier = modifier,
            color = color,
            style = style,
            fontWeight = fontWeight,
            fontFamily = fontFamily,
            maxLines = maxLines,
            overflow = overflow
        )
        return
    }

    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var textCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var activeVersePopup by remember(text) { mutableStateOf<ActiveBibleVersePopup?>(null) }

    val linkStyles = remember(linkColor) {
        TextLinkStyles(
            style = SpanStyle(
                color = linkColor,
                textDecoration = TextDecoration.Underline,
                fontWeight = FontWeight.Medium
            )
        )
    }

    val verseStyles = remember(linkColor) {
        TextLinkStyles(
            style = SpanStyle(
                color = linkColor,
                background = linkColor.copy(alpha = 0.12f),
                textDecoration = TextDecoration.Underline,
                fontWeight = FontWeight.SemiBold
            )
        )
    }

    val searchHighlightBg = MaterialTheme.colorScheme.tertiaryContainer
    val searchHighlightFg = MaterialTheme.colorScheme.onTertiaryContainer

    val spans = remember(links, verseMatches) {
        (links.map { InlineSpanEntry.WebUrl(it) } + verseMatches.map { InlineSpanEntry.BibleVerse(it) })
            .sortedBy { it.start }
    }

    val annotated: AnnotatedString = remember(
        text,
        spans,
        searchRanges,
        linkStyles,
        verseStyles,
        searchHighlightBg,
        searchHighlightFg,
        uriHandler
    ) {
        buildAnnotatedString {
            var cursor = 0
            spans.forEach { entry ->
                if (entry.start < cursor) return@forEach
                if (entry.start > cursor) {
                    append(text.substring(cursor, entry.start))
                }
                when (entry) {
                    is InlineSpanEntry.WebUrl -> {
                        val link = entry.link
                        val linkAnnotation = LinkAnnotation.Url(
                            url = link.resolvedUrl,
                            styles = linkStyles,
                            linkInteractionListener = {
                                runCatching { uriHandler.openUri(link.resolvedUrl) }
                            }
                        )
                        withLink(linkAnnotation) {
                            append(link.displayText)
                        }
                    }

                    is InlineSpanEntry.BibleVerse -> {
                        val verse = entry.verse
                        val verseAnnotation = LinkAnnotation.Clickable(
                            tag = "bible_verse_${verse.canonicalEnglishRef}",
                            styles = verseStyles,
                            linkInteractionListener = {
                                val layout = textLayoutResult
                                val anchorRect = if (layout != null && verse.start < text.length) {
                                    val safeStart = verse.start.coerceIn(0, text.length - 1)
                                    val safeEnd = (verse.endExclusive - 1).coerceIn(safeStart, text.length - 1)
                                    val startBox = layout.getBoundingBox(safeStart)
                                    val endBox = layout.getBoundingBox(safeEnd)
                                    if (abs(startBox.top - endBox.top) < 6f) {
                                        Rect(
                                            left = minOf(startBox.left, endBox.left),
                                            top = minOf(startBox.top, endBox.top),
                                            right = maxOf(startBox.right, endBox.right),
                                            bottom = maxOf(startBox.bottom, endBox.bottom)
                                        )
                                    } else {
                                        startBox
                                    }
                                } else {
                                    Rect.Zero
                                }
                                activeVersePopup = ActiveBibleVersePopup(
                                    match = verse,
                                    anchorRectInText = anchorRect
                                )
                            }
                        )
                        withLink(verseAnnotation) {
                            append(verse.displayText)
                        }
                    }
                }
                cursor = entry.endExclusive
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }

            if (searchRanges.isNotEmpty()) {
                val highlightStyle = SpanStyle(
                    background = searchHighlightBg,
                    color = searchHighlightFg,
                    fontWeight = FontWeight.Bold
                )
                searchRanges.forEach { range ->
                    addStyle(
                        style = highlightStyle,
                        start = range.first,
                        end = range.last + 1
                    )
                }
            }
        }
    }

    Text(
        text = annotated,
        modifier = modifier.onGloballyPositioned { coords ->
            textCoordinates = coords
        },
        color = color,
        style = style,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = { layout ->
            textLayoutResult = layout
        }
    )

    val currentPopup = activeVersePopup
    if (currentPopup != null) {
        BibleVerseAnchoredPopup(
            popup = currentPopup,
            textCoordinates = textCoordinates,
            onDismiss = { activeVersePopup = null }
        )
    }
}

@Composable
fun BibleVersePreviewPopup(
    match: DetectedBibleVerseMatch,
    anchorCoordinates: LayoutCoordinates? = null,
    onDismiss: () -> Unit
) {
    val anchorRect = remember(anchorCoordinates) {
        val size = anchorCoordinates?.takeIf { it.isAttached }?.size
        if (size != null && size.width > 0 && size.height > 0) {
            Rect(0f, 0f, size.width.toFloat(), size.height.toFloat())
        } else {
            Rect.Zero
        }
    }
    BibleVerseAnchoredPopup(
        popup = ActiveBibleVersePopup(
            match = match,
            anchorRectInText = anchorRect
        ),
        textCoordinates = anchorCoordinates,
        onDismiss = onDismiss
    )
}

@Composable
private fun BibleVerseAnchoredPopup(
    popup: ActiveBibleVersePopup,
    textCoordinates: LayoutCoordinates?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val density = LocalDensity.current
    val uriHandler = LocalUriHandler.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    remember(context) { BibleVerseRepository.ensureTranslationLoaded(context) }
    val selectedTranslation by BibleVerseRepository.selectedTranslation.collectAsStateWithLifecycle()

    var translationMenuExpanded by remember { mutableStateOf(false) }
    val popupAnchorTracker = remember {
        object {
            var popupOriginInWindow: IntOffset = IntOffset.Zero
            var triggerBoundsInPopup: Rect = Rect.Zero
        }
    }
    var retryNonce by remember { mutableIntStateOf(0) }
    var copiedNotice by remember(popup.match, selectedTranslation) { mutableStateOf(false) }
    var fetchState by remember(popup.match.canonicalEnglishRef, lang, selectedTranslation) {
        mutableStateOf<BibleVerseFetchResult?>(
            BibleVerseRepository.getCached(context, popup.match, lang, selectedTranslation)
        )
    }

    LaunchedEffect(popup.match.canonicalEnglishRef, lang, selectedTranslation, retryNonce) {
        val cached = BibleVerseRepository.getCached(context, popup.match, lang, selectedTranslation)
        if (cached != null) {
            fetchState = cached
        } else {
            fetchState = null
            fetchState = BibleVerseRepository.fetchVerse(context, popup.match, lang, selectedTranslation)
        }
    }

    val edgeMarginPx = with(density) { 12.dp.roundToPx() }
    val gapPx = with(density) { 8.dp.roundToPx() }
    val topSafeMarginPx = with(density) { 36.dp.roundToPx() }

    val positionProvider = remember(popup.anchorRectInText, textCoordinates, edgeMarginPx, gapPx, topSafeMarginPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val attachedWindowTopLeft = textCoordinates?.takeIf { it.isAttached }?.localToWindow(Offset.Zero)
                val verseTopY: Int
                val verseBottomY: Int
                val verseCenterX: Int

                if (attachedWindowTopLeft != null && popup.anchorRectInText != Rect.Zero) {
                    verseTopY = (attachedWindowTopLeft.y + popup.anchorRectInText.top).roundToInt()
                    verseBottomY = (attachedWindowTopLeft.y + popup.anchorRectInText.bottom).roundToInt()
                    verseCenterX = (attachedWindowTopLeft.x + (popup.anchorRectInText.left + popup.anchorRectInText.right) / 2f).roundToInt()
                } else {
                    verseTopY = anchorBounds.top
                    verseBottomY = anchorBounds.bottom
                    verseCenterX = (anchorBounds.left + anchorBounds.right) / 2
                }

                val maxX = (windowSize.width - popupContentSize.width - edgeMarginPx).coerceAtLeast(edgeMarginPx)
                val targetX = (verseCenterX - popupContentSize.width / 2).coerceIn(edgeMarginPx, maxX)

                // Always prefer placing the popup directly ABOVE the clicked verse
                val aboveY = verseTopY - popupContentSize.height - gapPx
                val maxY = (windowSize.height - popupContentSize.height - edgeMarginPx).coerceAtLeast(topSafeMarginPx)
                val targetY = if (aboveY >= topSafeMarginPx) {
                    aboveY
                } else {
                    (verseBottomY + gapPx).coerceIn(topSafeMarginPx, maxY)
                }

                val resolved = IntOffset(targetX, targetY)
                popupAnchorTracker.popupOriginInWindow = resolved
                return resolved
            }
        }
    }

    val headerRef = BibleVerseDetector.formatReferenceForTranslation(
        match = popup.match,
        translation = selectedTranslation
    )

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = {
            translationMenuExpanded = false
            onDismiss()
        },
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            ),
            modifier = Modifier
                .widthIn(min = 248.dp, max = 336.dp)
                .testTag("bible_verse_popup_card")
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val arrowRotation by animateFloatAsState(
                        targetValue = if (translationMenuExpanded) 180f else 0f,
                        label = "bible_translation_chevron"
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { translationMenuExpanded = !translationMenuExpanded }
                            .padding(end = 4.dp)
                            .testTag("bible_verse_translation_selector")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MenuBook,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = headerRef,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("bible_verse_popup_reference")
                            )
                            val subtitle = when (val state = fetchState) {
                                is BibleVerseFetchResult.Success -> state.translationLabel
                                else -> selectedTranslation.bibleComLabel
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    popupAnchorTracker.triggerBoundsInPopup = coords.boundsInWindow()
                                }
                            ) {
                                Text(
                                    text = if (copiedNotice) {
                                        tr("Disalin!", "Copied!")
                                    } else {
                                        subtitle
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (copiedNotice || translationMenuExpanded) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (!copiedNotice) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = tr("Pilih terjemahan Alkitab", "Choose Bible translation"),
                                        tint = if (translationMenuExpanded) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier
                                            .size(16.dp)
                                            .rotate(arrowRotation)
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val successState = fetchState as? BibleVerseFetchResult.Success
                        val openUrl = successState?.sourceUrl?.takeIf { it.isNotBlank() }
                            ?: BibleVerseRepository.bibleComUrlForMatch(popup.match, selectedTranslation)
                        IconButton(
                            onClick = {
                                runCatching { uriHandler.openUri(openUrl) }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("bible_verse_popup_open_source")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = tr("Buka di bible.com", "Open on bible.com"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        if (successState != null) {
                            IconButton(
                                onClick = {
                                    clipboard.setText(
                                        AnnotatedString("${successState.reference} (${selectedTranslation.code})\n${successState.text}")
                                    )
                                    copiedNotice = true
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("bible_verse_popup_copy")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = tr("Salin ayat", "Copy verse"),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("bible_verse_popup_close")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = tr("Tutup ayat", "Close verse"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                when (val state = fetchState) {
                    null -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = tr("Memuatkan ayat Alkitab…", "Loading Bible verse…"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    is BibleVerseFetchResult.Success -> {
                        val scrollState = rememberScrollState()
                        SelectionContainer {
                            Text(
                                text = state.text,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 14.5.sp,
                                    lineHeight = 22.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                                    .verticalScroll(scrollState)
                            )
                        }
                    }

                    is BibleVerseFetchResult.Error -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            TextButton(
                                onClick = { retryNonce++ },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text(tr("Cuba Lagi", "Retry"))
                            }
                        }
                    }
                }
            }
        }
    }

    if (translationMenuExpanded) {
        val dropdownGapPx = with(density) { 4.dp.roundToPx() }
        val dropdownPositionProvider = remember(popupAnchorTracker, edgeMarginPx, dropdownGapPx, topSafeMarginPx) {
            object : PopupPositionProvider {
                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowSize: IntSize,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize
                ): IntOffset {
                    val origin = popupAnchorTracker.popupOriginInWindow
                    val trigger = popupAnchorTracker.triggerBoundsInPopup
                    val rawX = if (trigger != Rect.Zero) {
                        origin.x + trigger.left.roundToInt()
                    } else {
                        origin.x + edgeMarginPx
                    }
                    val belowY = if (trigger != Rect.Zero) {
                        origin.y + trigger.bottom.roundToInt() + dropdownGapPx
                    } else {
                        origin.y + topSafeMarginPx
                    }
                    val aboveY = if (trigger != Rect.Zero) {
                        origin.y + trigger.top.roundToInt() - popupContentSize.height - dropdownGapPx
                    } else {
                        belowY
                    }
                    val maxX = (windowSize.width - popupContentSize.width - edgeMarginPx).coerceAtLeast(edgeMarginPx)
                    val targetX = rawX.coerceIn(edgeMarginPx, maxX)
                    val maxY = (windowSize.height - popupContentSize.height - edgeMarginPx).coerceAtLeast(topSafeMarginPx)
                    val targetY = if (belowY <= maxY) {
                        belowY.coerceAtLeast(topSafeMarginPx)
                    } else {
                        aboveY.coerceIn(topSafeMarginPx, maxY)
                    }
                    return IntOffset(targetX, targetY)
                }
            }
        }

        // Sibling Popup attached to the Activity window avoids resizing the verse card or nested-window crashes
        Popup(
            popupPositionProvider = dropdownPositionProvider,
            onDismissRequest = { translationMenuExpanded = false },
            properties = PopupProperties(
                focusable = true,
                dismissOnBackPress = true,
                dismissOnClickOutside = true
            )
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 6.dp,
                shadowElevation = 14.dp,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
                ),
                modifier = Modifier
                    .widthIn(min = 104.dp, max = 132.dp)
                    .heightIn(max = 320.dp)
                    .testTag("bible_verse_translation_dropdown")
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp)
                ) {
                    BibleTranslation.entries.forEach { option ->
                        val isSelected = option == selectedTranslation
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .background(
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                    } else {
                                        Color.Transparent
                                    }
                                )
                                .clickable {
                                    translationMenuExpanded = false
                                    if (option != selectedTranslation) {
                                        BibleVerseRepository.setSelectedTranslation(context, option)
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("bible_verse_translation_option_${option.code.lowercase()}")
                        ) {
                            Text(
                                text = option.code,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = tr("Dipilih", "Selected"),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
