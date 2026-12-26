package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BibleBookEntry
import com.example.data.BibleStrongsRepository
import com.example.data.StrongsDefinition
import com.example.data.StrongsWordEntry
import com.example.ui.i18n.AppLanguageManager
import com.example.ui.i18n.tr

private val SAMPLE_STRONGS_CODES = listOf("G26", "G3056", "G2316", "H430", "H2617", "H7225")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BibleStrongsSheet(
    sourceBook: BibleBookEntry,
    sourceChapter: Int,
    sourceVerseNumber: Int?,
    sourceReferenceLabel: String,
    sourceVerseText: String,
    activeTranslationCode: String,
    onCopyText: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hasVerseContext = sourceVerseNumber != null && sourceVerseNumber > 0

    var selectedTab by remember(hasVerseContext) { mutableIntStateOf(if (hasVerseContext) 0 else 1) }

    // Verse Interlinear state
    var interlinearWords by remember(sourceBook.usfmCode, sourceChapter, sourceVerseNumber) {
        mutableStateOf(
            if (hasVerseContext) {
                BibleStrongsRepository.getCachedVerseStrongs(context, sourceBook.usfmCode, sourceChapter, sourceVerseNumber!!)
            } else emptyList()
        )
    }
    var isLoadingInterlinear by remember { mutableStateOf(false) }
    var interlinearError by remember { mutableStateOf<String?>(null) }
    var interlinearRefreshNonce by remember { mutableIntStateOf(0) }

    var selectedEntry by remember(sourceBook.usfmCode, sourceChapter, sourceVerseNumber) {
        mutableStateOf<StrongsWordEntry?>(null)
    }
    var activeEntryDefs by remember { mutableStateOf<List<StrongsDefinition>>(emptyList()) }
    var isLoadingEntryDef by remember { mutableStateOf(false) }
    var entryDefError by remember { mutableStateOf<String?>(null) }

    // Lexicon search state
    var searchQuery by remember { mutableStateOf("") }
    var submittedSearchQuery by remember { mutableStateOf("") }
    var searchNonce by remember { mutableIntStateOf(0) }
    var searchResults by remember { mutableStateOf<List<StrongsDefinition>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    // Load interlinear words for verse context
    LaunchedEffect(sourceBook.usfmCode, sourceChapter, sourceVerseNumber, interlinearRefreshNonce) {
        if (!hasVerseContext) return@LaunchedEffect
        val vNum = sourceVerseNumber!!
        val force = interlinearRefreshNonce > 0
        if (!force && interlinearWords.isNotEmpty()) {
            if (selectedEntry == null) selectedEntry = interlinearWords.first()
            return@LaunchedEffect
        }
        isLoadingInterlinear = true
        interlinearError = null
        BibleStrongsRepository.fetchVerseStrongs(
            context = context,
            book = sourceBook,
            chapter = sourceChapter,
            verseNumber = vNum,
            verseText = sourceVerseText,
            forceRefresh = force
        ).onSuccess { list ->
            interlinearWords = list
            if (selectedEntry == null || list.none { it.strongsNumber == selectedEntry?.strongsNumber }) {
                selectedEntry = list.firstOrNull()
            }
        }.onFailure { err ->
            interlinearError = err.localizedMessage ?: AppLanguageManager.tr(
                "Gagal memuatkan analisis Strong's.",
                "Failed to load Strong's concordance entries."
            )
        }
        isLoadingInterlinear = false
    }

    // Load authoritative BDBT definition for selected word chip
    LaunchedEffect(selectedEntry?.strongsNumber) {
        val code = selectedEntry?.strongsNumber ?: return@LaunchedEffect
        isLoadingEntryDef = true
        entryDefError = null
        activeEntryDefs = emptyList()
        BibleStrongsRepository.fetchDefinitionOrSearch(context, code)
            .onSuccess { defs -> activeEntryDefs = defs }
            .onFailure { err ->
                entryDefError = err.localizedMessage ?: AppLanguageManager.tr(
                    "Gagal memuatkan definisi BDBT.",
                    "Failed to load BDBT definition."
                )
            }
        isLoadingEntryDef = false
    }

    // Run direct BDBT dictionary search
    LaunchedEffect(submittedSearchQuery, searchNonce) {
        val q = submittedSearchQuery.trim()
        if (q.isBlank()) return@LaunchedEffect
        isSearching = true
        searchError = null
        BibleStrongsRepository.fetchDefinitionOrSearch(context, q, forceRefresh = searchNonce > 1)
            .onSuccess { defs -> searchResults = defs }
            .onFailure { err ->
                searchError = err.localizedMessage ?: AppLanguageManager.tr(
                    "Gagal mencari kamus Strong.",
                    "Failed to search Strong's lexicon."
                )
            }
        isSearching = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("bible_strongs_sheet")
    ) {
        SelectionContainer {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            // Sheet Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Konkordans Strong", "Strong's Concordance"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (hasVerseContext) {
                            "$sourceReferenceLabel • BDBT"
                        } else {
                            tr("Brown-Driver-Briggs & Thayer (BDBT)", "Brown-Driver-Briggs & Thayer (BDBT)")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (hasVerseContext && selectedTab == 0) {
                    IconButton(
                        onClick = { interlinearRefreshNonce++ },
                        enabled = !isLoadingInterlinear,
                        modifier = Modifier.testTag("strongs_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = tr("Muat semula", "Refresh")
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("strongs_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = tr("Tutup", "Close")
                    )
                }
            }

            if (hasVerseContext) {
                Spacer(modifier = Modifier.height(4.dp))
                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = {
                            Text(
                                text = tr("Ayat Ini", "This Verse"),
                                maxLines = 1,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        modifier = Modifier.testTag("strongs_tab_verse")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = {
                            Text(
                                text = tr("Cari Kamus", "Lexicon Search"),
                                maxLines = 1,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        modifier = Modifier.testTag("strongs_tab_search")
                    )
                }
            } else {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "strongs_tab_content"
            ) { tab ->
                if (tab == 0 && hasVerseContext) {
                    VerseInterlinearView(
                        sourceVerseText = sourceVerseText,
                        sourceBook = sourceBook,
                        words = interlinearWords,
                        selectedEntry = selectedEntry,
                        isLoadingWords = isLoadingInterlinear,
                        wordsError = interlinearError,
                        activeDefs = activeEntryDefs,
                        isLoadingDef = isLoadingEntryDef,
                        defError = entryDefError,
                        onSelectEntry = { selectedEntry = it },
                        onRetryWords = { interlinearRefreshNonce++ },
                        onOpenInSearch = { code ->
                            searchQuery = code
                            submittedSearchQuery = code
                            searchNonce++
                            selectedTab = 1
                        },
                        onCopyText = onCopyText
                    )
                } else {
                    StrongsSearchView(
                        query = searchQuery,
                        submittedQuery = submittedSearchQuery,
                        results = searchResults,
                        isSearching = isSearching,
                        error = searchError,
                        onQueryChange = { searchQuery = it },
                        onSubmitSearch = { q ->
                            val clean = q.trim()
                            if (clean.isNotBlank()) {
                                keyboard?.hide()
                                searchQuery = clean
                                submittedSearchQuery = clean
                                searchNonce++
                            }
                        },
                        onCopyText = onCopyText
                    )
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerseInterlinearView(
    sourceVerseText: String,
    sourceBook: BibleBookEntry,
    words: List<StrongsWordEntry>,
    selectedEntry: StrongsWordEntry?,
    isLoadingWords: Boolean,
    wordsError: String?,
    activeDefs: List<StrongsDefinition>,
    isLoadingDef: Boolean,
    defError: String?,
    onSelectEntry: (StrongsWordEntry) -> Unit,
    onRetryWords: () -> Unit,
    onOpenInSearch: (String) -> Unit,
    onCopyText: (String) -> Unit
) {
    val isOt = BibleStrongsRepository.isOldTestament(sourceBook.usfmCode)
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 240.dp, max = 560.dp)
    ) {
        if (sourceVerseText.isNotBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "“$sourceVerseText”",
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isOt) {
                                tr("Bahasa Asal: Ibrani / Aram (H#)", "Original Language: Hebrew / Aramaic (H#)")
                            } else {
                                tr("Bahasa Asal: Yunani (G#)", "Original Language: Greek (G#)")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        when {
            isLoadingWords && words.isEmpty() -> {
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = tr(
                                "Memetakan kata asal & nombor Strong…",
                                "Mapping original words & Strong's numbers…"
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            wordsError != null && words.isEmpty() -> {
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp, horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = wordsError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onRetryWords,
                            modifier = Modifier.testTag("strongs_retry_button")
                        ) {
                            Text(tr("Cuba Lagi", "Retry"))
                        }
                    }
                }
            }

            words.isNotEmpty() -> {
                item {
                    Text(
                        text = tr(
                            "Ketik perkataan untuk membaca kamus BDBT:",
                            "Tap a word to view its BDBT lexicon entry:"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        words.forEach { entry ->
                            val isSelected = selectedEntry?.strongsNumber == entry.strongsNumber &&
                                selectedEntry.sourceWord == entry.sourceWord
                            Surface(
                                onClick = { onSelectEntry(entry) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                    }
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("strongs_chip_${entry.strongsNumber}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = entry.strongsNumber,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            }
                                        )
                                        if (entry.lemma.isNotBlank()) {
                                            Text(
                                                text = entry.lemma,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    val subtitle = buildString {
                                        if (entry.gloss.isNotBlank()) append(entry.gloss)
                                        if (entry.sourceWord.isNotBlank() && !entry.sourceWord.equals(entry.gloss, true)) {
                                            if (isNotEmpty()) append(" • ")
                                            append(entry.sourceWord)
                                        }
                                    }
                                    if (subtitle.isNotBlank()) {
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Selected entry detail card
                selectedEntry?.let { entry ->
                    item(key = "detail_${entry.strongsNumber}") {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = entry.strongsNumber,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = entry.lemma,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            val text = buildString {
                                                append("${entry.strongsNumber} ${entry.lemma}")
                                                if (entry.transliteration.isNotBlank()) append(" (${entry.transliteration})")
                                                if (entry.gloss.isNotBlank()) append(" — ${entry.gloss}")
                                                val def = activeDefs.firstOrNull()?.definitionText
                                                if (!def.isNullOrBlank()) {
                                                    appendLine()
                                                    appendLine()
                                                    append(def)
                                                }
                                            }
                                            onCopyText(text)
                                        },
                                        modifier = Modifier.testTag("strongs_copy_entry_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = tr("Salin definisi", "Copy definition"),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                if (entry.transliteration.isNotBlank() || entry.pronunciation.isNotBlank() || entry.partOfSpeech.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = listOfNotNull(
                                            entry.transliteration.takeIf { it.isNotBlank() },
                                            entry.pronunciation.takeIf { it.isNotBlank() }?.let { "/$it/" },
                                            entry.partOfSpeech.takeIf { it.isNotBlank() }
                                        ).joinToString("  •  "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                                when {
                                    isLoadingDef -> {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = tr("Memuatkan definisi BDBT…", "Loading BDBT lexicon definition…"),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    activeDefs.isNotEmpty() -> {
                                        val def = activeDefs.first()
                                        if (def.shortDefinition.isNotBlank()) {
                                            Text(
                                                text = def.shortDefinition,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                        }
                                        Text(
                                            text = def.definitionText,
                                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = tr("Sumber: Kamus BDBT (bolls.life)", "Source: BDBT Lexicon (bolls.life)"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                            )
                                            Surface(
                                                onClick = { onOpenInSearch(entry.strongsNumber) },
                                                shape = RoundedCornerShape(50),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 12.dp)
                                                ) {
                                                    Text(
                                                        text = tr("Cari Penuh", "Full Lookup"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    defError != null -> {
                                        Text(
                                            text = defError,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }

                                    else -> {
                                        Text(
                                            text = entry.gloss.ifBlank {
                                                tr("Tiada entri BDBT terperinci ditemui.", "No detailed BDBT entry found.")
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun StrongsSearchView(
    query: String,
    submittedQuery: String,
    results: List<StrongsDefinition>,
    isSearching: Boolean,
    error: String?,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onCopyText: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 280.dp, max = 560.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = {
                Text(tr("Contoh: G26, H7225, agape, light", "e.g. G26, H7225, agape, light"))
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotBlank()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("Padam", "Clear"))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch(query) }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("strongs_search_input")
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            SAMPLE_STRONGS_CODES.forEach { sample ->
                FilterChip(
                    selected = submittedQuery.equals(sample, ignoreCase = true),
                    onClick = { onSubmitSearch(sample) },
                    label = { Text(sample, fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            when {
                isSearching -> {
                    item {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
                        }
                    }
                }

                error != null -> {
                    item {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp)
                        ) {
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(onClick = { onSubmitSearch(submittedQuery.ifBlank { query }) }) {
                                Text(tr("Cuba Lagi", "Retry"))
                            }
                        }
                    }
                }

                submittedQuery.isBlank() -> {
                    item {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp, horizontal = 16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                modifier = Modifier.size(38.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = tr(
                                    "Cari nombor Strong (H1–H8674 / G1–G5624), perkataan Inggeris, atau huruf asal Ibrani/Yunani terus dari kamus BDBT.",
                                    "Search any Strong's number (H1–H8674 / G1–G5624), English keyword, or original Hebrew/Greek lemma from the BDBT lexicon."
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                results.isEmpty() -> {
                    item {
                        Text(
                            text = tr(
                                "Tiada hasil ditemui untuk \"$submittedQuery\".",
                                "No entries found for \"$submittedQuery\"."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp)
                        )
                    }
                }

                else -> {
                    items(results, key = { it.strongsNumber }) { def ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (def.isHebrew) {
                                            MaterialTheme.colorScheme.tertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.primaryContainer
                                        }
                                    ) {
                                        Text(
                                            text = def.strongsNumber,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (def.isHebrew) {
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = def.lexeme,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            onCopyText("${def.strongsNumber} ${def.lexeme} (${def.transliteration})\n${def.definitionText}")
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = tr("Salin definisi", "Copy definition"),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (def.transliteration.isNotBlank() || def.pronunciation.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = listOfNotNull(
                                            def.transliteration.takeIf { it.isNotBlank() },
                                            def.pronunciation.takeIf { it.isNotBlank() }?.let { "/$it/" }
                                        ).joinToString("  •  "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (def.shortDefinition.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = def.shortDefinition,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = def.definitionText,
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
