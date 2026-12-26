package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BibleBookEntry
import com.example.data.BibleChapterFetchResult
import com.example.data.BibleCrossReference
import com.example.data.BibleCrossReferenceRepository
import com.example.data.BibleTranslation
import com.example.data.BibleVerseDetector
import com.example.data.BibleVerseFetchResult
import com.example.data.BibleVerseRepository
import com.example.data.CustomBibleTranslation
import com.example.data.CustomBibleTranslationManager
import com.example.ui.i18n.AppLanguageManager
import com.example.ui.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BibleCrossReferencesSheet(
    sourceBook: BibleBookEntry,
    sourceChapter: Int,
    sourceVerseNumber: Int,
    sourceReferenceLabel: String,
    sourceVerseText: String,
    translation: BibleTranslation,
    activeCustomTranslation: CustomBibleTranslation?,
    onNavigateToCrossRef: (BibleCrossReference) -> Unit,
    onCopyText: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val activeTranslationCode = activeCustomTranslation?.cleanCode ?: translation.code
    var refreshNonce by remember { mutableIntStateOf(0) }
    var crossRefs by remember(sourceBook.usfmCode, sourceChapter, sourceVerseNumber) {
        mutableStateOf(
            BibleCrossReferenceRepository.getCachedCrossRefsForVerse(
                context = context,
                usfmBook = sourceBook.usfmCode,
                chapter = sourceChapter,
                verseNumber = sourceVerseNumber
            )
        )
    }
    var isLoadingRefs by remember { mutableStateOf(crossRefs.isEmpty()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val previewTexts = remember(sourceBook.usfmCode, sourceChapter, sourceVerseNumber, activeTranslationCode) {
        mutableStateMapOf<String, String>()
    }
    val previewLoadingIds = remember(sourceBook.usfmCode, sourceChapter, sourceVerseNumber, activeTranslationCode) {
        mutableStateMapOf<String, Boolean>()
    }

    LaunchedEffect(sourceBook.usfmCode, sourceChapter, sourceVerseNumber, refreshNonce) {
        val force = refreshNonce > 0
        errorMessage = null
        if (crossRefs.isEmpty() || force) {
            isLoadingRefs = true
        }
        val result = BibleCrossReferenceRepository.fetchCrossReferences(
            context = context,
            book = sourceBook,
            chapter = sourceChapter,
            verseNumber = sourceVerseNumber,
            verseText = sourceVerseText,
            forceRefresh = force
        )
        result.onSuccess { list ->
            crossRefs = list
            errorMessage = null
        }.onFailure { err ->
            if (crossRefs.isEmpty()) {
                errorMessage = err.localizedMessage ?: AppLanguageManager.tr(
                    "Gagal memuatkan rujukan silang.",
                    "Failed to load cross-references."
                )
            }
        }
        isLoadingRefs = false
    }

    // Fetch live preview verse texts in the active translation (offline-first, capped concurrency)
    LaunchedEffect(crossRefs, translation, activeCustomTranslation?.cleanCode) {
        if (crossRefs.isEmpty()) return@LaunchedEffect
        val appCtx = context.applicationContext ?: context
        val semaphore = Semaphore(permits = 3)
        val lang = AppLanguageManager.current()
        crossRefs.forEach { ref ->
            if (previewTexts.containsKey(ref.id)) return@forEach
            previewLoadingIds[ref.id] = true
            launch {
                semaphore.withPermit {
                    val resolvedText = withContext(Dispatchers.IO) {
                        val customMeta = activeCustomTranslation
                        if (customMeta != null) {
                            val targetBook = BibleVerseDetector.bookByUsfm(ref.usfmBook) ?: return@withContext ""
                            val offline = CustomBibleTranslationManager.loadChapterOffline(
                                context = appCtx,
                                code = customMeta.cleanCode,
                                book = targetBook,
                                chapter = ref.chapter
                            )
                            if (offline is BibleChapterFetchResult.Success) {
                                offline.verses.firstOrNull { it.first == ref.targetVerseNumber }?.second.orEmpty()
                            } else {
                                ""
                            }
                        } else {
                            val match = ref.toDetectedMatch()
                            val cached = BibleVerseRepository.getCached(appCtx, match, lang, translation)
                            if (cached != null) {
                                cached.text
                            } else {
                                when (val fetched = BibleVerseRepository.fetchVerse(appCtx, match, lang, translation)) {
                                    is BibleVerseFetchResult.Success -> fetched.text
                                    is BibleVerseFetchResult.Error -> ""
                                }
                            }
                        }
                    }
                    previewTexts[ref.id] = resolvedText
                    previewLoadingIds[ref.id] = false
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("bible_cross_references_sheet")
    ) {
        SelectionContainer {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CompareArrows,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Rujukan Silang", "Cross-References"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$sourceReferenceLabel • $activeTranslationCode",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (crossRefs.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            val summary = buildString {
                                appendLine(AppLanguageManager.tr("Rujukan Silang untuk $sourceReferenceLabel:", "Cross-references for $sourceReferenceLabel:"))
                                crossRefs.forEach { ref ->
                                    val label = ref.formattedReference(translation, activeCustomTranslation != null)
                                    val preview = previewTexts[ref.id]?.takeIf { it.isNotBlank() }
                                    if (preview != null) {
                                        appendLine("• $label — $preview")
                                    } else {
                                        appendLine("• $label")
                                    }
                                }
                            }.trimEnd()
                            onCopyText(summary)
                        },
                        modifier = Modifier.testTag("crossref_copy_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = tr("Salin semua rujukan", "Copy all cross-references")
                        )
                    }
                }
                IconButton(
                    onClick = { refreshNonce++ },
                    enabled = !isLoadingRefs,
                    modifier = Modifier.testTag("crossref_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = tr("Muat semula rujukan silang", "Refresh cross-references")
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("crossref_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = tr("Tutup", "Close")
                    )
                }
            }

            if (sourceVerseText.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "\"$sourceVerseText\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(10.dp))

            when {
                isLoadingRefs && crossRefs.isEmpty() -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = tr(
                                "Mencari rujukan silang untuk $sourceReferenceLabel…",
                                "Finding cross-references for $sourceReferenceLabel…"
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                errorMessage != null && crossRefs.isEmpty() -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = { refreshNonce++ },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("crossref_retry_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Cuba Lagi", "Retry"))
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 460.dp)
                    ) {
                        if (isLoadingRefs) {
                            item(key = "refreshing_banner") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(vertical = 4.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Text(
                                        text = tr("Memuatkan rujukan silang TSK tambahan…", "Loading additional TSK cross-references…"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        items(crossRefs, key = { it.id }) { ref ->
                            val displayRef = ref.formattedReference(translation, activeCustomTranslation != null)
                            val previewText = previewTexts[ref.id].orEmpty()
                            val isPreviewLoading = previewLoadingIds[ref.id] == true

                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateToCrossRef(ref) }
                                    .testTag("crossref_item_${ref.usfmBook}_${ref.chapter}_${ref.targetVerseNumber}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = displayRef,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (ref.themeLabel.isNotBlank()) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = MaterialTheme.colorScheme.secondaryContainer
                                            ) {
                                                Text(
                                                    text = ref.themeLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = ref.source,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.weight(1f))
                                        IconButton(
                                            onClick = {
                                                val quote = if (previewText.isNotBlank()) {
                                                    "\"$previewText\" — $displayRef ($activeTranslationCode)"
                                                } else {
                                                    "$displayRef ($activeTranslationCode)"
                                                }
                                                onCopyText(quote)
                                            },
                                            modifier = Modifier.testTag("crossref_copy_${ref.usfmBook}_${ref.chapter}_${ref.targetVerseNumber}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = tr("Salin ayat rujukan", "Copy reference verse"),
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = tr("Pergi ke ayat", "Jump to verse"),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .padding(end = 8.dp)
                                                .size(18.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(2.dp))
                                    when {
                                        previewText.isNotBlank() -> {
                                            Text(
                                                text = previewText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(end = 10.dp)
                                            )
                                        }
                                        isPreviewLoading -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(vertical = 2.dp)
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(12.dp),
                                                    strokeWidth = 1.5.dp
                                                )
                                                Text(
                                                    text = tr("Memuatkan teks ayat…", "Loading verse text…"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        else -> {
                                            Text(
                                                text = tr("Ketik untuk lompat ke ayat ini.", "Tap to jump to this verse."),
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
            }
        }
        }
    }
}
