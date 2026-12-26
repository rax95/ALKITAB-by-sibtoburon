package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BibleBookEntry
import com.example.data.BibleTranslation
import com.example.data.BibleVerseDetector
import com.example.data.CustomBibleTranslation
import com.example.data.SavedBibleVerse
import com.example.data.TranslationDownloadState
import com.example.data.displayNameFor
import com.example.data.formatApkByteSize
import com.example.ui.i18n.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.ui.draw.clip
import com.example.data.BibleHighlightColor
import com.example.data.BibleVerseHighlight
import com.example.data.BibleVerseNote
import com.example.ui.theme.BibleHighlightBlueDark
import com.example.ui.theme.BibleHighlightBlueLight
import com.example.ui.theme.BibleHighlightBlueSwatch
import com.example.ui.theme.BibleHighlightGreenDark
import com.example.ui.theme.BibleHighlightGreenLight
import com.example.ui.theme.BibleHighlightGreenSwatch
import com.example.ui.theme.BibleHighlightOrangeDark
import com.example.ui.theme.BibleHighlightOrangeLight
import com.example.ui.theme.BibleHighlightOrangeSwatch
import com.example.ui.theme.BibleHighlightPinkDark
import com.example.ui.theme.BibleHighlightPinkLight
import com.example.ui.theme.BibleHighlightPinkSwatch
import com.example.ui.theme.BibleHighlightPurpleDark
import com.example.ui.theme.BibleHighlightPurpleLight
import com.example.ui.theme.BibleHighlightPurpleSwatch
import com.example.ui.theme.BibleHighlightYellowDark
import com.example.ui.theme.BibleHighlightYellowLight
import com.example.ui.theme.BibleHighlightYellowSwatch
import androidx.compose.material.icons.filled.Schedule
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun dateGroupKeyFor(timestampMillis: Long): String {
    if (timestampMillis <= 0L) return "EARLIER"
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timestampMillis }
    if (
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    ) {
        return "TODAY"
    }
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    if (
        yesterday.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        yesterday.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    ) {
        return "YESTERDAY"
    }
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMillis))
}

private fun formatDateGroupHeader(key: String, sampleMillis: Long, lang: AppLanguage): String = when (key) {
    "TODAY" -> if (lang == AppLanguage.EN) "Today" else "Hari Ini"
    "YESTERDAY" -> if (lang == AppLanguage.EN) "Yesterday" else "Semalam"
    "EARLIER" -> if (lang == AppLanguage.EN) "Earlier" else "Terdahulu"
    else -> {
        val locale = if (lang == AppLanguage.EN) Locale.ENGLISH else Locale.forLanguageTag("ms-MY")
        SimpleDateFormat("d MMM yyyy", locale).format(Date(sampleMillis))
    }
}

private fun formatVerseCreatedDateTime(timestampMillis: Long, lang: AppLanguage): String {
    if (timestampMillis <= 0L) return ""
    val locale = if (lang == AppLanguage.EN) Locale.ENGLISH else Locale.forLanguageTag("ms-MY")
    return SimpleDateFormat("d MMM yyyy • h:mm a", locale).format(Date(timestampMillis))
}

internal fun BibleHighlightColor.swatchColor(): androidx.compose.ui.graphics.Color = when (this) {
    BibleHighlightColor.YELLOW -> BibleHighlightYellowSwatch
    BibleHighlightColor.GREEN -> BibleHighlightGreenSwatch
    BibleHighlightColor.BLUE -> BibleHighlightBlueSwatch
    BibleHighlightColor.PINK -> BibleHighlightPinkSwatch
    BibleHighlightColor.ORANGE -> BibleHighlightOrangeSwatch
    BibleHighlightColor.PURPLE -> BibleHighlightPurpleSwatch
}

internal fun BibleHighlightColor.backgroundColor(isDark: Boolean): androidx.compose.ui.graphics.Color = when (this) {
    BibleHighlightColor.YELLOW -> if (isDark) BibleHighlightYellowDark else BibleHighlightYellowLight
    BibleHighlightColor.GREEN -> if (isDark) BibleHighlightGreenDark else BibleHighlightGreenLight
    BibleHighlightColor.BLUE -> if (isDark) BibleHighlightBlueDark else BibleHighlightBlueLight
    BibleHighlightColor.PINK -> if (isDark) BibleHighlightPinkDark else BibleHighlightPinkLight
    BibleHighlightColor.ORANGE -> if (isDark) BibleHighlightOrangeDark else BibleHighlightOrangeLight
    BibleHighlightColor.PURPLE -> if (isDark) BibleHighlightPurpleDark else BibleHighlightPurpleLight
}

internal fun resolveHighlightSwatchColor(colorCode: String): androidx.compose.ui.graphics.Color {
    BibleHighlightColor.fromCode(colorCode)?.let { return it.swatchColor() }
    val normalized = BibleHighlightColor.normalizeColorCode(colorCode)
    if (normalized != null && normalized.startsWith("#")) {
        return runCatching {
            androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(normalized))
        }.getOrDefault(BibleHighlightYellowSwatch)
    }
    return BibleHighlightYellowSwatch
}

internal fun resolveHighlightBackgroundColor(colorCode: String, isDark: Boolean): androidx.compose.ui.graphics.Color {
    BibleHighlightColor.fromCode(colorCode)?.let { return it.backgroundColor(isDark) }
    val swatch = resolveHighlightSwatchColor(colorCode)
    return swatch.copy(alpha = if (isDark) 0.28f else 0.22f)
}

private enum class BiblePickerMode {
    OLD_TESTAMENT,
    NEW_TESTAMENT,
    SAVED,
    HIGHLIGHTS,
    NOTES
}

private data class QuickPassageShortcut(
    val usfmCode: String,
    val chapter: Int,
    val labelMs: String,
    val labelEn: String
)

private val QUICK_PASSAGE_SHORTCUTS = listOf(
    QuickPassageShortcut("PSA", 23, "Mazmur 23", "Psalm 23"),
    QuickPassageShortcut("JHN", 3, "Yohanes 3", "John 3"),
    QuickPassageShortcut("PRO", 3, "Amsal 3", "Proverbs 3"),
    QuickPassageShortcut("ROM", 8, "Roma 8", "Romans 8"),
    QuickPassageShortcut("MAT", 5, "Matius 5", "Matthew 5"),
    QuickPassageShortcut("1CO", 13, "1 Korintus 13", "1 Cor 13")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BibleBookChapterPickerSheet(
    currentBook: BibleBookEntry,
    currentChapter: Int,
    translation: BibleTranslation,
    savedVerses: List<SavedBibleVerse>,
    highlightedVerses: List<BibleVerseHighlight> = emptyList(),
    notes: List<BibleVerseNote> = emptyList(),
    initialSavedTab: Boolean = false,
    onSelectPassage: (book: BibleBookEntry, chapter: Int) -> Unit,
    onSelectVerse: (book: BibleBookEntry, chapter: Int, verseNumber: Int) -> Unit = { book, chapter, _ ->
        onSelectPassage(book, chapter)
    },
    onSelectSavedVerse: (SavedBibleVerse) -> Unit,
    onRemoveSavedVerse: (SavedBibleVerse) -> Unit,
    onSelectHighlightedVerse: (BibleVerseHighlight) -> Unit = {},
    onRemoveHighlight: (BibleVerseHighlight) -> Unit = {},
    onSelectNote: (BibleVerseNote) -> Unit = {},
    onDeleteNote: (BibleVerseNote) -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isDark = isSystemInDarkTheme()
    var pickerMode by remember(currentBook, initialSavedTab) {
        mutableStateOf(
            when {
                initialSavedTab -> BiblePickerMode.SAVED
                BibleVerseDetector.isOldTestament(currentBook.usfmCode) -> BiblePickerMode.OLD_TESTAMENT
                else -> BiblePickerMode.NEW_TESTAMENT
            }
        )
    }
    var searchQuery by remember { mutableStateOf("") }
    var bookForChapterSelection by remember { mutableStateOf<BibleBookEntry?>(null) }

    val filteredBooks = remember(pickerMode, searchQuery, translation) {
        val query = searchQuery.trim().lowercase()
        BibleVerseDetector.allBooks.filter { entry ->
            val matchesTestament = when (pickerMode) {
                BiblePickerMode.OLD_TESTAMENT -> BibleVerseDetector.isOldTestament(entry.usfmCode)
                BiblePickerMode.NEW_TESTAMENT -> !BibleVerseDetector.isOldTestament(entry.usfmCode)
                BiblePickerMode.SAVED, BiblePickerMode.HIGHLIGHTS, BiblePickerMode.NOTES -> false
            }
            if (!matchesTestament && query.isEmpty()) return@filter false
            if (query.isEmpty()) return@filter true
            entry.displayNameFor(translation).lowercase().contains(query) ||
                entry.englishName.lowercase().contains(query) ||
                entry.malayName.lowercase().contains(query) ||
                entry.dusunName.lowercase().contains(query)
        }
    }

    val detectedVerseJump = remember(searchQuery, translation) {
        val trimmed = searchQuery.trim()
        if (trimmed.isEmpty()) return@remember null
        val match = BibleVerseDetector.extractDetectedBibleVerses(trimmed).firstOrNull() ?: return@remember null
        val bookEntry = BibleVerseDetector.bookByUsfm(match.usfmBook) ?: return@remember null
        val maxCh = BibleVerseDetector.chapterCountFor(bookEntry.usfmCode)
        val safeChapter = match.chapter.coerceIn(1, maxCh)
        val firstVerse = match.verseSpec.takeWhile { it.isDigit() }.toIntOrNull()?.takeIf { it > 0 }
        Triple(bookEntry, safeChapter, firstVerse)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        SelectionContainer {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .padding(horizontal = 16.dp)
        ) {
            val activeBook = bookForChapterSelection
            if (activeBook != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = { bookForChapterSelection = null },
                        modifier = Modifier.testTag("bible_picker_back_to_books")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("Kembali ke senarai kitab", "Back to books")
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeBook.displayNameFor(translation),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = tr("Pilih fasal", "Select a chapter"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("bible_picker_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = tr("Tutup", "Close")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                val chapterCount = BibleVerseDetector.chapterCountFor(activeBook.usfmCode)
                val chapters = remember(activeBook.usfmCode) { (1..chapterCount).toList() }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 56.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("bible_chapter_grid")
                ) {
                    items(chapters, key = { it }) { ch ->
                        val isCurrent = activeBook.usfmCode == currentBook.usfmCode && ch == currentChapter
                        Surface(
                            onClick = {
                                onSelectPassage(activeBook, ch)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (isCurrent) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier
                                .heightIn(min = 50.dp)
                                .testTag("bible_chapter_tile_$ch")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = ch.toString(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Pilih Kitab & Fasal", "Select Book & Chapter"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${translation.displayName} (${translation.code})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("bible_picker_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = tr("Tutup", "Close")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        FilterChip(
                            selected = pickerMode == BiblePickerMode.OLD_TESTAMENT,
                            onClick = { pickerMode = BiblePickerMode.OLD_TESTAMENT },
                            label = {
                                Text(
                                    text = tr("PL (39)", "OT (39)"),
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("bible_picker_tab_ot")
                        )
                    }
                    item {
                        FilterChip(
                            selected = pickerMode == BiblePickerMode.NEW_TESTAMENT,
                            onClick = { pickerMode = BiblePickerMode.NEW_TESTAMENT },
                            label = {
                                Text(
                                    text = tr("PB (27)", "NT (27)"),
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("bible_picker_tab_nt")
                        )
                    }
                    item {
                        FilterChip(
                            selected = pickerMode == BiblePickerMode.SAVED,
                            onClick = { pickerMode = BiblePickerMode.SAVED },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Bookmark,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = tr("Simpan (${savedVerses.size})", "Saved (${savedVerses.size})"),
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("bible_picker_tab_saved")
                        )
                    }
                    item {
                        FilterChip(
                            selected = pickerMode == BiblePickerMode.HIGHLIGHTS,
                            onClick = { pickerMode = BiblePickerMode.HIGHLIGHTS },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.FormatColorFill,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = tr("Sorot (${highlightedVerses.size})", "Highlights (${highlightedVerses.size})"),
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("bible_picker_tab_highlights")
                        )
                    }
                    item {
                        FilterChip(
                            selected = pickerMode == BiblePickerMode.NOTES,
                            onClick = { pickerMode = BiblePickerMode.NOTES },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.StickyNote2,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = tr("Nota (${notes.size})", "Notes (${notes.size})"),
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("bible_picker_tab_notes")
                        )
                    }
                }

                if (pickerMode != BiblePickerMode.SAVED &&
                    pickerMode != BiblePickerMode.HIGHLIGHTS &&
                    pickerMode != BiblePickerMode.NOTES
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = tr("Padam carian", "Clear search")
                                    )
                                }
                            }
                        },
                        placeholder = {
                            Text(tr("Cari kitab atau ayat (cth. Yohanes 3:16)…", "Search book or verse (e.g. John 3:16)…"))
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                val jump = detectedVerseJump
                                if (jump != null) {
                                    val (bookEntry, ch, v) = jump
                                    if (v != null) onSelectVerse(bookEntry, ch, v)
                                    else onSelectPassage(bookEntry, ch)
                                    onDismiss()
                                }
                            }
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bible_book_search_input")
                    )
                    if (detectedVerseJump != null) {
                        val (targetBook, targetChapter, targetVerse) = detectedVerseJump
                        val targetLabel = if (targetVerse != null) {
                            "${targetBook.displayNameFor(translation)} $targetChapter:$targetVerse"
                        } else {
                            "${targetBook.displayNameFor(translation)} $targetChapter"
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            onClick = {
                                if (targetVerse != null) onSelectVerse(targetBook, targetChapter, targetVerse)
                                else onSelectPassage(targetBook, targetChapter)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("bible_picker_jump_reference_chip")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = tr("Lompat ke $targetLabel", "Jump to $targetLabel"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    if (searchQuery.isBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bible_quick_passages_row")
                        ) {
                            items(QUICK_PASSAGE_SHORTCUTS, key = { "${it.usfmCode}_${it.chapter}" }) { shortcut ->
                                val bookEntry = BibleVerseDetector.bookByUsfm(shortcut.usfmCode)
                                if (bookEntry != null) {
                                    Surface(
                                        onClick = {
                                            onSelectPassage(bookEntry, shortcut.chapter)
                                            onDismiss()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("bible_quick_chip_${shortcut.usfmCode}_${shortcut.chapter}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = tr(shortcut.labelMs, shortcut.labelEn),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("bible_book_list")
                    ) {
                        items(filteredBooks, key = { it.usfmCode }) { entry ->
                            val isSelected = entry.usfmCode == currentBook.usfmCode
                            val chaptersCount = BibleVerseDetector.chapterCountFor(entry.usfmCode)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clickable {
                                        if (chaptersCount == 1) {
                                            onSelectPassage(entry, 1)
                                            onDismiss()
                                        } else {
                                            bookForChapterSelection = entry
                                        }
                                    }
                                    .testTag("bible_book_item_${entry.usfmCode}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.displayNameFor(translation),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        val secondaryName = when (translation) {
                                            BibleTranslation.BM, BibleTranslation.TB -> entry.englishName
                                            BibleTranslation.BDK -> "${entry.malayName} • ${entry.englishName}"
                                            BibleTranslation.NIV, BibleTranslation.NLT, BibleTranslation.NKJV -> entry.malayName
                                        }
                                        Text(
                                            text = "$secondaryName • $chaptersCount ${tr("fasal", "ch")}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (pickerMode == BiblePickerMode.SAVED) {
                    Spacer(modifier = Modifier.height(10.dp))
                    if (savedVerses.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(24.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bookmark,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = tr("Belum ada ayat disimpan", "No saved verses yet"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = tr(
                                        "Ketik mana-mana ayat semasa membaca untuk menyimpan atau berkongsi.",
                                        "Tap any verse while reading to bookmark or share it."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val appLang = LocalAppLanguage.current
                        val groupedSaved = remember(savedVerses) {
                            savedVerses
                                .sortedByDescending { it.savedAtMillis }
                                .groupBy { dateGroupKeyFor(it.savedAtMillis) }
                                .entries
                                .toList()
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("bible_saved_list")
                        ) {
                            groupedSaved.forEach { (groupKey, versesInGroup) ->
                                item(key = "saved_header_$groupKey") {
                                    Text(
                                        text = formatDateGroupHeader(
                                            key = groupKey,
                                            sampleMillis = versesInGroup.first().savedAtMillis,
                                            lang = appLang
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp)
                                    )
                                }
                                items(versesInGroup, key = { it.id }) { verse ->
                                    val timeLabel = remember(verse.savedAtMillis, appLang) {
                                        formatVerseCreatedDateTime(verse.savedAtMillis, appLang)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSelectSavedVerse(verse)
                                                onDismiss()
                                            }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.Top,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${verse.reference} (${verse.translationCode})",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                if (timeLabel.isNotBlank()) {
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Schedule,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Text(
                                                            text = timeLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = verse.text,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 3,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(onClick = { onRemoveSavedVerse(verse) }) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = tr("Buang simpanan", "Remove bookmark"),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (pickerMode == BiblePickerMode.HIGHLIGHTS) {
                    Spacer(modifier = Modifier.height(10.dp))
                    if (highlightedVerses.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(24.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FormatColorFill,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = tr("Belum ada ayat disorot", "No highlighted verses yet"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = tr(
                                        "Ketik mana-mana ayat dan pilih warna untuk menyorot.",
                                        "Tap any verse and choose a color to highlight it."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val appLang = LocalAppLanguage.current
                        val groupedHighlights = remember(highlightedVerses) {
                            highlightedVerses
                                .sortedByDescending { it.updatedAtMillis }
                                .groupBy { dateGroupKeyFor(it.updatedAtMillis) }
                                .entries
                                .toList()
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("bible_highlights_list")
                        ) {
                            groupedHighlights.forEach { (groupKey, highlightsInGroup) ->
                                item(key = "highlight_header_$groupKey") {
                                    Text(
                                        text = formatDateGroupHeader(
                                            key = groupKey,
                                            sampleMillis = highlightsInGroup.first().updatedAtMillis,
                                            lang = appLang
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp)
                                    )
                                }
                                items(highlightsInGroup, key = { it.id }) { highlight ->
                                    val swatchColor = resolveHighlightSwatchColor(highlight.colorCode)
                                    val bgColor = resolveHighlightBackgroundColor(highlight.colorCode, isDark)
                                    val timeLabel = remember(highlight.updatedAtMillis, appLang) {
                                        formatVerseCreatedDateTime(highlight.updatedAtMillis, appLang)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = bgColor,
                                        border = BorderStroke(
                                            1.dp,
                                            swatchColor.copy(alpha = 0.55f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSelectHighlightedVerse(highlight)
                                                onDismiss()
                                            }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.Top,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 4.dp, end = 10.dp)
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(swatchColor)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${highlight.reference} (${highlight.translationCode})",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                if (timeLabel.isNotBlank()) {
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Schedule,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Text(
                                                            text = timeLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = highlight.text,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 3,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(onClick = { onRemoveHighlight(highlight) }) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = tr("Buang sorotan", "Remove highlight"),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                    if (notes.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(24.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.StickyNote2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = tr("Belum ada nota ayat", "No verse notes yet"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = tr(
                                        "Ketik mana-mana ayat dan tekan Nota untuk menulis renungan peribadi.",
                                        "Tap any verse and choose Note to write a personal reflection."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val appLang = LocalAppLanguage.current
                        val groupedNotes = remember(notes) {
                            notes
                                .sortedByDescending { it.updatedAtMillis }
                                .groupBy { dateGroupKeyFor(it.updatedAtMillis) }
                                .entries
                                .toList()
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("bible_notes_list")
                        ) {
                            groupedNotes.forEach { (groupKey, notesInGroup) ->
                                item(key = "note_header_$groupKey") {
                                    Text(
                                        text = formatDateGroupHeader(
                                            key = groupKey,
                                            sampleMillis = notesInGroup.first().updatedAtMillis,
                                            lang = appLang
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp)
                                    )
                                }
                                items(notesInGroup, key = { it.id }) { note ->
                                    val timeLabel = remember(note.updatedAtMillis, appLang) {
                                        formatVerseCreatedDateTime(note.updatedAtMillis, appLang)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSelectNote(note)
                                                onDismiss()
                                            }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.Top,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.StickyNote2,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier
                                                    .padding(top = 2.dp, end = 10.dp)
                                                    .size(18.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${note.reference} (${note.translationCode})",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                if (timeLabel.isNotBlank()) {
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Schedule,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Text(
                                                            text = timeLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = note.noteText,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 4,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = note.text,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(onClick = { onDeleteNote(note) }) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = tr("Padam nota", "Delete note"),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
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
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BibleTranslationPickerSheet(
    selectedTranslation: BibleTranslation,
    activeCustomCode: String? = null,
    customTranslations: List<CustomBibleTranslation> = emptyList(),
    downloadedCodes: Set<String> = emptySet(),
    downloadStates: Map<String, TranslationDownloadState> = emptyMap(),
    isAdmin: Boolean = false,
    onSelect: (BibleTranslation) -> Unit,
    onSelectCustom: (CustomBibleTranslation) -> Unit = {},
    onDownloadCustom: (CustomBibleTranslation) -> Unit = {},
    onDeleteLocalCustom: (CustomBibleTranslation) -> Unit = {},
    onAdminUploadClick: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        SelectionContainer {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item(key = "header") {
                Column(modifier = Modifier.padding(bottom = 8.dp)) {
                    Text(
                        text = tr("Pilih Terjemahan Alkitab", "Select Bible Translation"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tr(
                            "Pilihan ini turut digunakan untuk rujukan ayat di seluruh aplikasi.",
                            "This choice is also used for verse popups across the app."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(BibleTranslation.entries, key = { "builtin_${it.code}" }) { option ->
                val selected = activeCustomCode == null && option == selectedTranslation
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable {
                            onSelect(option)
                            onDismiss()
                        }
                        .testTag("bible_translation_option_${option.code}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        ) {
                            Text(
                                text = option.code,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${option.languageLabel} • bible.com/${option.versionId}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = tr("Dipilih", "Selected"),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (customTranslations.isNotEmpty() || isAdmin) {
                item(key = "custom_header") {
                    Column(modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        Text(
                            text = tr("Terjemahan Tambahan (Muat Turun)", "Uploaded Translations"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr(
                                "Tekan muat turun untuk baca luar talian (.usfm.zip, SFM, PDB, EPUB, PDF, USFX, YES).",
                                "Tap download to read offline (.usfm.zip, SFM, PDB, EPUB, PDF, USFX, YES)."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (customTranslations.isEmpty() && isAdmin) {
                item(key = "custom_empty_admin") {
                    Text(
                        text = tr(
                            "Belum ada fail Alkitab dimuat naik.",
                            "No custom Bible translations uploaded yet."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }

            items(customTranslations, key = { "custom_${it.cleanCode}" }) { item ->
                val code = item.cleanCode
                val isDownloaded = code in downloadedCodes
                val isSelected = isDownloaded && activeCustomCode == code
                val dlState = downloadStates[code]
                val isDownloading = dlState is TranslationDownloadState.Downloading
                val isParsing = dlState is TranslationDownloadState.Parsing
                val dlError = (dlState as? TranslationDownloadState.Error)?.message

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .clickable(enabled = !isDownloading && !isParsing) {
                            if (isDownloaded) {
                                onSelectCustom(item)
                                onDismiss()
                            } else {
                                onDownloadCustom(item)
                            }
                        }
                        .testTag("bible_translation_custom_$code")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                }
                            ) {
                                Text(
                                    text = code,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(item.languageLabel.ifBlank { "Custom" })
                                        append(" • ")
                                        append(item.fileFormat.uppercase())
                                        if (item.fileSizeBytes > 0L) {
                                            append(" • ")
                                            append(formatApkByteSize(item.fileSizeBytes))
                                        }
                                        if (item.bookCount > 0) {
                                            append(" • ")
                                            append("${item.bookCount} ${tr("kitab", "books")}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            when {
                                isDownloading || isParsing -> {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                    }
                                }
                                isDownloaded -> {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = tr("Dipilih", "Selected"),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(end = 4.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.CloudDone,
                                            contentDescription = tr("Sedia luar talian", "Downloaded"),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(end = 4.dp).size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteLocalCustom(item) },
                                        modifier = Modifier.testTag("bible_translation_delete_local_$code")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = tr("Buang salinan luar talian", "Delete offline copy"),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                else -> {
                                    IconButton(
                                        onClick = { onDownloadCustom(item) },
                                        modifier = Modifier.testTag("bible_translation_download_$code")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Download,
                                            contentDescription = tr("Muat turun", "Download"),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        if (isDownloading) {
                            val prog = (dlState as TranslationDownloadState.Downloading).progress
                            Spacer(modifier = Modifier.height(6.dp))
                            if (prog != null) {
                                LinearProgressIndicator(
                                    progress = { prog },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(end = 10.dp)
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(end = 10.dp)
                                )
                            }
                            Text(
                                text = if (prog != null) {
                                    tr(
                                        "Memuat turun… ${(prog * 100).toInt()}%",
                                        "Downloading… ${(prog * 100).toInt()}%"
                                    )
                                } else {
                                    tr("Memuat turun…", "Downloading…")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        } else if (isParsing) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = tr("Memproses fail Alkitab…", "Processing Bible file…"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else if (!dlError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(end = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = dlError,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            if (isAdmin && onAdminUploadClick != null) {
                item(key = "admin_upload_button") {
                    Spacer(modifier = Modifier.height(6.dp))
                    FilledTonalButton(
                        onClick = {
                            onDismiss()
                            onAdminUploadClick()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("bible_translation_admin_upload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("Muat Naik Fail Alkitab (Admin)", "Upload Bible File (Admin)"))
                    }
                }
            }
        }
        }
    }
}
