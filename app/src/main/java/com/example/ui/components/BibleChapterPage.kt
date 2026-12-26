package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BibleBookEntry
import com.example.data.BibleChapterFetchResult
import com.example.data.BibleVerseHighlight
import com.example.data.BibleVerseNote
import com.example.ui.i18n.tr
import com.example.ui.screens.resolveHighlightBackgroundColor
import com.example.ui.screens.resolveHighlightSwatchColor

data class BibleChapterPageState(
    val data: BibleChapterFetchResult.Success? = null,
    val isLoading: Boolean = true,
    val error: BibleChapterFetchResult.Error? = null
)

@Composable
fun BibleChapterPage(
    book: BibleBookEntry,
    chapter: Int,
    referenceLabel: String,
    activeTranslationCode: String,
    isCustomTranslationActive: Boolean,
    pageState: BibleChapterPageState,
    listState: LazyListState,
    fontScale: Float,
    isBoldText: Boolean,
    isFullscreen: Boolean,
    isDark: Boolean,
    trimmedSearch: String,
    selectedVerseNumbers: Set<Int>,
    savedVerseIds: Set<String>,
    highlightsById: Map<String, BibleVerseHighlight>,
    notesById: Map<String, BibleVerseNote> = emptyMap(),
    crossRefCounts: Map<Int, Int>,
    canGoPrev: Boolean,
    canGoNext: Boolean,
    scrollToVerseRequest: Int?,
    onScrollToVerseConsumed: () -> Unit,
    temporaryHighlightVerse: Int? = null,
    temporaryHighlightToken: Int = 0,
    onTemporaryHighlightFinished: (Int) -> Unit = {},
    onToggleVerseSelection: (Int) -> Unit,
    onOpenVerseCrossRefs: (verseNum: Int, verseText: String) -> Unit,
    onOpenVerseNote: (verseNum: Int, verseText: String) -> Unit = { _, _ -> },
    onGoPrev: () -> Unit,
    onGoNext: () -> Unit,
    onRetry: () -> Unit,
    onOpenExternal: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeChapter = pageState.data
    val verseFontSize = (17f * fontScale).sp
    val verseLineHeight = (27f * fontScale).sp
    val verseWeight = if (isBoldText) FontWeight.SemiBold else FontWeight.Normal

    val displayedVerses = remember(activeChapter?.verses, trimmedSearch) {
        val all = activeChapter?.verses.orEmpty()
        if (trimmedSearch.isBlank()) {
            all
        } else {
            val lower = trimmedSearch.lowercase()
            all.filter { (num, text) ->
                num.toString() == trimmedSearch || text.lowercase().contains(lower)
            }
        }
    }

    val tempHighlightAlpha = remember { Animatable(0f) }
    var activeTempHighlightVerse by remember { mutableStateOf<Int?>(null) }
    val isTempTargetVisible = remember(temporaryHighlightVerse, displayedVerses) {
        temporaryHighlightVerse != null && displayedVerses.any { it.first == temporaryHighlightVerse }
    }

    LaunchedEffect(scrollToVerseRequest, displayedVerses) {
        val targetVerse = scrollToVerseRequest ?: return@LaunchedEffect
        val idx = displayedVerses.indexOfFirst { it.first == targetVerse }
        if (idx >= 0) {
            // +1 accounts for chapter_header item at index 0
            runCatching { listState.animateScrollToItem((idx + 1).coerceAtLeast(0)) }
            onScrollToVerseConsumed()
        }
    }

    LaunchedEffect(temporaryHighlightToken, temporaryHighlightVerse, isTempTargetVisible) {
        val targetVerse = temporaryHighlightVerse
        if (targetVerse == null || !isTempTargetVisible) {
            activeTempHighlightVerse = null
            tempHighlightAlpha.snapTo(0f)
            return@LaunchedEffect
        }
        activeTempHighlightVerse = targetVerse
        tempHighlightAlpha.snapTo(0f)
        tempHighlightAlpha.animateTo(1f, animationSpec = tween(durationMillis = 180))
        delay(2400L)
        tempHighlightAlpha.animateTo(0f, animationSpec = tween(durationMillis = 420))
        activeTempHighlightVerse = null
        onTemporaryHighlightFinished(temporaryHighlightToken)
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        when {
            pageState.isLoading && activeChapter == null -> {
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

            pageState.error != null && activeChapter == null -> {
                val err = pageState.error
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
                            onClick = onRetry,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("bible_retry_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Cuba Lagi", "Retry"))
                        }
                        if (!isCustomTranslationActive && err.sourceUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onOpenExternal(err.sourceUrl) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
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
                val matchBg = MaterialTheme.colorScheme.secondaryContainer
                val matchFg = MaterialTheme.colorScheme.onSecondaryContainer

                SelectionContainer {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = if (isFullscreen) 56.dp else 8.dp,
                            bottom = if (isFullscreen) 48.dp else 120.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize()
                            .testTag("bible_chapter_list")
                    ) {
                        item(key = "chapter_header_${book.usfmCode}_$chapter") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 4.dp)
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
                            if (!isFullscreen) {
                                Text(
                                    text = tr(
                                        "Leret kiri/kanan tukar fasal • Ketik ayat untuk rujukan silang & alat • Leret 2 jari atas/bawah untuk skrin penuh.",
                                        "Swipe left/right for chapters • Tap verses for cross-refs & tools • 2-finger swipe up/down for fullscreen."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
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
                            val verseId = "$activeTranslationCode|${book.usfmCode}|$chapter|$verseNum"
                            val isSaved = verseId in savedVerseIds
                            val verseNote = notesById[verseId]
                            val crossRefCount = crossRefCounts[verseNum] ?: 0

                            val annotated = remember(
                                verseNum,
                                verseText,
                                isSaved,
                                isBoldText,
                                fontScale,
                                trimmedSearch,
                                matchBg,
                                matchFg
                            ) {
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
                            val tempAlpha = if (activeTempHighlightVerse == verseNum) tempHighlightAlpha.value else 0f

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
                                    .then(
                                        if (tempAlpha > 0.01f) {
                                            Modifier
                                                .background(
                                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f * tempAlpha),
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .border(
                                                    width = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f * tempAlpha),
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { onToggleVerseSelection(verseNum) }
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
                                    if (crossRefCount > 0) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable { onOpenVerseCrossRefs(verseNum, verseText) }
                                                .testTag("bible_crossref_badge_$verseNum")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CompareArrows,
                                                    contentDescription = tr(
                                                        "$crossRefCount rujukan silang",
                                                        "$crossRefCount cross-references"
                                                    ),
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Text(
                                                    text = crossRefCount.toString(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }
                                    }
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
                                    if (verseNote != null) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable { onOpenVerseNote(verseNum, verseText) }
                                                .testTag("bible_note_badge_$verseNum")
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.StickyNote2,
                                                    contentDescription = tr("Nota ayat", "Verse note"),
                                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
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

                        item(key = "chapter_footer_${book.usfmCode}_$chapter") {
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = onGoPrev,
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
                                    onClick = onGoNext,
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
                                        if (isExternalBibleCom) Modifier.clickable { onOpenExternal(activeChapter.sourceUrl) }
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
    }
}
