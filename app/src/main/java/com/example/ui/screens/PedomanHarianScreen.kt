package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.PedomanDevotional
import com.example.data.PedomanFetchResult
import com.example.data.PedomanHarianCache
import com.example.data.PedomanHarianRepository
import com.example.data.PedomanKuchingClock
import com.example.ui.components.ExpressiveCalendarDatePickerDialog
import com.example.ui.components.ExpressivePageHeader
import com.example.ui.components.LinkifiedText
import com.example.ui.i18n.AppLanguageManager
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.expressivePressScale
import com.example.viewmodel.PedomanAiUiState
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PedomanHarianScreen(
    pedomanAiState: PedomanAiUiState = PedomanAiUiState(),
    onSummarizePedoman: (PedomanDevotional) -> Unit = {},
    onClearPedomanAi: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var todayKey by remember { mutableStateOf(PedomanKuchingClock.todayDateKey()) }
    var currentCycleKey by remember { mutableStateOf(PedomanKuchingClock.current6AmCycleKey()) }
    var selectedDateKey by rememberSaveable { mutableStateOf(PedomanKuchingClock.todayDateKey()) }
    var forceRefreshNonce by remember { mutableIntStateOf(0) }
    var showCalendarDialog by remember { mutableStateOf(false) }

    var devotional by remember {
        mutableStateOf<PedomanDevotional?>(
            PedomanHarianCache.getCachedDevotional(context, selectedDateKey)
        )
    }
    var isLoading by remember { mutableStateOf(devotional == null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lastArchiveUrl by remember {
        mutableStateOf(PedomanHarianRepository.archiveUrlForDate(selectedDateKey))
    }

    var fontScale by rememberSaveable {
        mutableFloatStateOf(NewsReaderPreferences.getFontScale(context))
    }
    var isBoldText by rememberSaveable {
        mutableStateOf(NewsReaderPreferences.isBoldTextEnabled(context))
    }

    // Auto-trigger 6:00 AM GMT+8 (Kuching) live refresh if user is inside the tab across 6:00 AM
    LaunchedEffect(Unit) {
        while (true) {
            val delayMs = PedomanKuchingClock.millisUntilNext6AmKuching()
            delay(delayMs.coerceAtMost(30 * 60 * 1000L))
            val latestToday = PedomanKuchingClock.todayDateKey()
            val latestCycle = PedomanKuchingClock.current6AmCycleKey()
            val wasOnOldToday = selectedDateKey == todayKey
            todayKey = latestToday
            if (latestCycle != currentCycleKey) {
                currentCycleKey = latestCycle
                if (wasOnOldToday) {
                    selectedDateKey = latestToday
                }
                forceRefreshNonce++
            }
        }
    }

    LaunchedEffect(selectedDateKey, currentCycleKey, forceRefreshNonce, lang) {
        val force = forceRefreshNonce > 0
        val cachedForDate = PedomanHarianCache.getCachedDevotional(context, selectedDateKey)
        if (cachedForDate != null) {
            devotional = cachedForDate.copy(
                displayDate = PedomanKuchingClock.formatDisplayDate(selectedDateKey, lang)
            )
            errorMessage = null
        } else {
            devotional = null
            errorMessage = null
        }

        isLoading = cachedForDate == null ||
            PedomanHarianCache.needsRefreshForDate(context, selectedDateKey, todayKey, force)

        when (
            val result = PedomanHarianRepository.fetchDevotional(
                context = context,
                dateKey = selectedDateKey,
                lang = lang,
                forceRefresh = force
            )
        ) {
            is PedomanFetchResult.Success -> {
                devotional = result.devotional
                errorMessage = null
                lastArchiveUrl = result.devotional.sourceUrl
            }
            is PedomanFetchResult.NotFoundOrError -> {
                lastArchiveUrl = result.archiveUrl
                if (devotional == null) {
                    errorMessage = result.message
                } else {
                    onShowMessage(result.message)
                }
            }
        }
        isLoading = false
    }

    val isViewingToday = selectedDateKey == todayKey
    val quickDateKeys = remember(todayKey) {
        (0..6).map { offset -> PedomanKuchingClock.shiftDateKey(todayKey, -offset) }
    }

    fun openExternalUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.onFailure {
            onShowMessage(
                AppLanguageManager.tr(
                    "Tidak dapat membuka pelayar web.",
                    "Unable to open web browser."
                )
            )
        }
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxSize()
            .testTag("pedoman_harian_screen")
    ) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 104.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
        ) {
            item(key = "pedoman_header") {
                ExpressivePageHeader(
                    eyebrow = tr(
                        "pedomanharian.org • Kemas kini 6:00 PG MYT",
                        "pedomanharian.org • 6:00 AM GMT+8"
                    ),
                    eyebrowIcon = Icons.Filled.AutoStories,
                    title = tr("Pedoman Harian", "Pedoman Harian"),
                    trailing = {
                        IconButton(
                            onClick = { forceRefreshNonce++ },
                            enabled = !isLoading,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pedoman_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = tr("Muat semula renungan", "Refresh devotional"),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { openExternalUrl(devotional?.sourceUrl ?: lastArchiveUrl) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pedoman_open_web_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = tr("Buka di pedomanharian.org", "Open on pedomanharian.org"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            }

            item(key = "pedoman_date_navigator") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 2.dp,
                    shadowElevation = 2.dp,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = {
                                    selectedDateKey = PedomanKuchingClock.shiftDateKey(selectedDateKey, -1)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pedoman_prev_day_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = tr("Hari sebelumnya", "Previous day")
                                )
                            }

                            Surface(
                                onClick = { showCalendarDialog = true },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .expressivePressScale(pressedScale = 0.97f)
                                    .testTag("pedoman_calendar_picker_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CalendarMonth,
                                        contentDescription = tr("Pilih tarikh kalendar", "Pick calendar date"),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (isViewingToday) {
                                            tr(
                                                "Hari Ini • ${PedomanKuchingClock.formatShortChipDate(selectedDateKey, lang)}",
                                                "Today • ${PedomanKuchingClock.formatShortChipDate(selectedDateKey, lang)}"
                                            )
                                        } else {
                                            PedomanKuchingClock.formatDisplayDate(selectedDateKey, lang)
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    if (!isViewingToday) {
                                        val nextKey = PedomanKuchingClock.shiftDateKey(selectedDateKey, 1)
                                        selectedDateKey = if (nextKey > todayKey) todayKey else nextKey
                                    }
                                },
                                enabled = !isViewingToday,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pedoman_next_day_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = tr("Hari berikutnya", "Next day")
                                )
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(quickDateKeys, key = { it }) { dateKey ->
                                val isSelected = dateKey == selectedDateKey
                                val chipLabel = when (dateKey) {
                                    todayKey -> tr("Hari Ini", "Today")
                                    PedomanKuchingClock.shiftDateKey(todayKey, -1) -> tr("Semalam", "Yesterday")
                                    else -> PedomanKuchingClock.formatShortChipDate(dateKey, lang)
                                }
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedDateKey = dateKey },
                                    shape = RoundedCornerShape(50),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = Color.Transparent,
                                        selectedBorderColor = Color.Transparent
                                    ),
                                    label = {
                                        Text(
                                            text = chipLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.75f),
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("pedoman_date_chip_$dateKey")
                                )
                            }

                            item(key = "calendar_more_chip") {
                                FilterChip(
                                    selected = selectedDateKey !in quickDateKeys,
                                    onClick = { showCalendarDialog = true },
                                    shape = RoundedCornerShape(50),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.CalendarMonth,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tr("Kalendar", "Calendar"),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item(key = "pedoman_reader_controls") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (devotional != null) Icons.Filled.CloudDone else Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (devotional != null) {
                                    tr(
                                        "Disegerakkan ${PedomanKuchingClock.formatKuchingTimestamp(devotional!!.fetchedAtMillis, lang)}",
                                        "Synced ${PedomanKuchingClock.formatKuchingTimestamp(devotional!!.fetchedAtMillis, lang)}"
                                    )
                                } else {
                                    tr("Jadual harian: 6:00 PG GMT+8", "Daily refresh: 6:00 AM GMT+8")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val next = (fontScale - 0.1f).coerceAtLeast(NewsReaderPreferences.MIN_FONT_SCALE)
                                    fontScale = next
                                    NewsReaderPreferences.setFontScale(context, next)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pedoman_font_decrease")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FormatSize,
                                    contentDescription = tr("Kecilkan teks", "Decrease text size"),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val next = (fontScale + 0.1f).coerceAtMost(NewsReaderPreferences.MAX_FONT_SCALE)
                                    fontScale = next
                                    NewsReaderPreferences.setFontScale(context, next)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pedoman_font_increase")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FormatSize,
                                    contentDescription = tr("Besarkan teks", "Increase text size"),
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val nextBold = !isBoldText
                                    isBoldText = nextBold
                                    NewsReaderPreferences.setBoldTextEnabled(context, nextBold)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pedoman_font_bold_toggle")
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isBoldText) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        Color.Transparent
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.FormatBold,
                                            contentDescription = tr("Teks tebal", "Bold text"),
                                            tint = if (isBoldText) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                            if (devotional != null) {
                                IconButton(
                                    onClick = {
                                        val item = devotional ?: return@IconButton
                                        clipboard.setText(AnnotatedString(buildPedomanCopyText(item)))
                                        onShowMessage(
                                            AppLanguageManager.tr(
                                                "Renungan disalin ke papan klip.",
                                                "Devotional copied to clipboard."
                                            )
                                        )
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("pedoman_copy_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = tr("Salin renungan", "Copy devotional"),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isLoading && devotional != null) {
                item(key = "pedoman_refresh_indicator") {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                    )
                }
            }

            when {
                isLoading && devotional == null -> {
                    item(key = "pedoman_loading_card") {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 48.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = tr(
                                        "Memuatkan renungan daripada pedomanharian.org...",
                                        "Loading devotional from pedomanharian.org..."
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                devotional != null -> {
                    val active = devotional!!
                    item(key = "pedoman_ai_summary_${active.dateKey}") {
                        PedomanAiSummarySection(
                            devotional = active,
                            aiState = pedomanAiState,
                            onSummarize = { onSummarizePedoman(active) },
                            onClear = onClearPedomanAi,
                            onCopyResult = { text ->
                                clipboard.setText(AnnotatedString(text))
                                onShowMessage(
                                    AppLanguageManager.tr(
                                        "Ringkasan AI disalin ke papan klip.",
                                        "AI summary copied to clipboard."
                                    )
                                )
                            }
                        )
                    }
                    item(key = "pedoman_article_${active.dateKey}") {
                        PedomanDevotionalContentCard(
                            devotional = active,
                            isViewingToday = isViewingToday,
                            fontScale = fontScale,
                            isBoldText = isBoldText,
                            onJumpToToday = { selectedDateKey = todayKey },
                            onOpenWebsite = { openExternalUrl(active.sourceUrl) }
                        )
                    }
                }

                errorMessage != null -> {
                    item(key = "pedoman_error_card") {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            tonalElevation = 1.dp,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(60.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.MenuBook,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = tr("Renungan Tidak Tersedia", "Devotional Unavailable"),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Button(
                                        onClick = { forceRefreshNonce++ },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(tr("Cuba Lagi", "Retry"))
                                    }
                                    OutlinedButton(
                                        onClick = { showCalendarDialog = true },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CalendarMonth,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(tr("Pilih Tarikh", "Pick Date"))
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { openExternalUrl(lastArchiveUrl) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(tr("Buka pedomanharian.org", "Open pedomanharian.org"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCalendarDialog) {
        val initialMillis = remember(selectedDateKey) {
            PedomanKuchingClock.dateKeyToUtcPickerMillis(selectedDateKey)
        }
        val maxSelectableUtcMillis = remember(todayKey) {
            PedomanKuchingClock.todayMaxUtcPickerMillis()
        }
        val currentYear = remember { PedomanKuchingClock.currentYearKuching() }

        ExpressiveCalendarDatePickerDialog(
            title = tr("Pilih Tarikh Renungan", "Select Devotional Date"),
            initialSelectedDateMillis = initialMillis,
            yearRange = 2015..currentYear,
            maxUtcMillis = maxSelectableUtcMillis,
            isSelectableDate = { utcTimeMillis -> utcTimeMillis <= maxSelectableUtcMillis },
            confirmLabel = tr("Baca Tarikh Ini", "Read This Date"),
            onConfirm = { picked ->
                val pickedKey = PedomanKuchingClock.utcPickerMillisToDateKey(picked)
                selectedDateKey = if (pickedKey > todayKey) todayKey else pickedKey
                showCalendarDialog = false
            },
            onDismiss = { showCalendarDialog = false },
            secondaryActionLabel = if (!isViewingToday) tr("Hari Ini", "Today") else null,
            onSecondaryAction = if (!isViewingToday) {
                {
                    selectedDateKey = todayKey
                    showCalendarDialog = false
                }
            } else null,
            confirmTestTag = "pedoman_calendar_confirm_button"
        )
    }
}

internal fun buildPedomanCopyText(item: PedomanDevotional): String = buildString {
    appendLine(item.title)
    appendLine(item.displayDate)
    if (item.bibleReading.isNotBlank()) {
        appendLine("Baca: ${item.bibleReading}")
    }
    if (item.bibleVerseQuote.isNotBlank()) {
        appendLine("\"${item.bibleVerseQuote}\"")
    }
    appendLine()
    item.bodyParagraphs.forEach {
        appendLine(it)
        appendLine()
    }
    if (item.prayerOrInsight.isNotBlank()) {
        appendLine("--------------------------------")
        appendLine(item.prayerOrInsight)
        appendLine("--------------------------------")
        appendLine()
    }
    if (item.ilhamParagraphs.isNotEmpty()) {
        if (item.prayerOrInsight.isBlank()) {
            appendLine("--------------------------------")
        }
        appendLine(item.ilhamHeading.ifBlank { "ILHAM" })
        appendLine()
        item.ilhamParagraphs.forEach { p ->
            appendLine(p)
            appendLine()
        }
        if (item.author.isNotBlank()) {
            appendLine(item.author)
            appendLine()
        }
    }
    append(item.sourceUrl)
}

@Composable
internal fun PedomanDevotionalContentCard(
    devotional: PedomanDevotional,
    isViewingToday: Boolean,
    fontScale: Float,
    isBoldText: Boolean,
    onJumpToToday: () -> Unit,
    onOpenWebsite: () -> Unit
) {
    val context = LocalContext.current
    val bodyFontSize = (16f * fontScale).sp
    val bodyLineHeight = (26f * fontScale).sp
    val bodyWeight = if (isBoldText) FontWeight.Bold else FontWeight.Normal

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 2.dp,
            shadowElevation = 3.dp,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pedoman_devotional_card")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!devotional.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = remember(context, devotional.imageUrl) {
                            ImageRequest.Builder(context)
                                .data(devotional.imageUrl)
                                .crossfade(true)
                                .build()
                        },
                        contentDescription = devotional.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(20.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = devotional.displayDate,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }

                        if (!isViewingToday) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onJumpToToday)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Today,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = tr("Hari Ini", "Today"),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = devotional.title,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = (24f * fontScale.coerceAtMost(1.25f)).sp,
                            lineHeight = (31f * fontScale.coerceAtMost(1.25f)).sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (devotional.bibleReading.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pedoman_bible_reading_row")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MenuBook,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = tr("Baca:", "Read:"),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = (14f * fontScale.coerceAtMost(1.25f)).sp
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                LinkifiedText(
                                    text = devotional.bibleReading,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = (14.5f * fontScale.coerceAtMost(1.25f)).sp,
                                        lineHeight = (20f * fontScale.coerceAtMost(1.25f)).sp,
                                        fontWeight = if (isBoldText) FontWeight.Bold else FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (devotional.author.isNotBlank() && devotional.ilhamParagraphs.isEmpty()) {
                        Text(
                            text = tr("Oleh ${devotional.author}", "By ${devotional.author}"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = !devotional.exactDateMatched) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = tr(
                                    "Menunjukkan renungan terkini yang diterbitkan di pedomanharian.org setakat ini.",
                                    "Showing the latest devotional currently published on pedomanharian.org."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    if (devotional.bibleVerseQuote.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(14.dp)) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .heightIn(min = 36.dp)
                                        .background(
                                            color = MaterialTheme.colorScheme.secondary,
                                            shape = RoundedCornerShape(4.dp)
                                        )
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.FormatQuote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = tr("Ayat Kunci", "Key Verse"),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    SelectionContainer {
                                        LinkifiedText(
                                            text = devotional.bibleVerseQuote,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = FontFamily.SansSerif,
                                                fontSize = bodyFontSize,
                                                lineHeight = bodyLineHeight,
                                                fontStyle = FontStyle.Italic,
                                                fontWeight = if (isBoldText) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    val bodyPrefixContexts = remember(devotional.bibleReading, devotional.bibleVerseQuote, devotional.bodyParagraphs) {
                        val list = ArrayList<String>(devotional.bodyParagraphs.size)
                        val sb = StringBuilder()
                        if (devotional.bibleReading.isNotBlank()) {
                            sb.appendLine(devotional.bibleReading)
                        }
                        if (devotional.bibleVerseQuote.isNotBlank()) {
                            sb.appendLine(devotional.bibleVerseQuote)
                        }
                        devotional.bodyParagraphs.forEach { p ->
                            list.add(sb.toString())
                            sb.appendLine(p)
                        }
                        list
                    }

                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            devotional.bodyParagraphs.forEachIndexed { index, paragraph ->
                                LinkifiedText(
                                    text = paragraph,
                                    bibleContextHint = bodyPrefixContexts.getOrNull(index),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = bodyFontSize,
                                        lineHeight = bodyLineHeight,
                                        fontWeight = bodyWeight
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    val fullBodyContext = remember(devotional.bibleReading, devotional.bibleVerseQuote, devotional.bodyParagraphs) {
                        buildString {
                            if (devotional.bibleReading.isNotBlank()) appendLine(devotional.bibleReading)
                            if (devotional.bibleVerseQuote.isNotBlank()) appendLine(devotional.bibleVerseQuote)
                            devotional.bodyParagraphs.forEach { appendLine(it) }
                        }
                    }

                    if (devotional.prayerOrInsight.isNotBlank()) {
                        DashedHorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .testTag("pedoman_prayer_dashed_divider")
                        )

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.42f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pedoman_prayer_section")
                        ) {
                            SelectionContainer {
                                LinkifiedText(
                                    text = devotional.prayerOrInsight,
                                    bibleContextHint = fullBodyContext,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = bodyFontSize,
                                        lineHeight = bodyLineHeight,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = if (isBoldText) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }

                        if (devotional.ilhamParagraphs.isEmpty()) {
                            DashedHorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .testTag("pedoman_prayer_bottom_dashed_divider")
                            )
                        }
                    }

                    if (devotional.ilhamParagraphs.isNotEmpty()) {
                        DashedHorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .testTag("pedoman_ilham_dashed_divider")
                        )

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.32f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pedoman_ilham_section")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = devotional.ilhamHeading.ifBlank { "ILHAM" },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.2.sp,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }

                                val ilhamPrefixContexts = remember(fullBodyContext, devotional.ilhamParagraphs) {
                                    val list = ArrayList<String>(devotional.ilhamParagraphs.size)
                                    val sb = StringBuilder(fullBodyContext)
                                    devotional.ilhamParagraphs.forEach { p ->
                                        list.add(sb.toString())
                                        sb.appendLine(p)
                                    }
                                    list
                                }

                                SelectionContainer {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        devotional.ilhamParagraphs.forEachIndexed { index, paragraph ->
                                            LinkifiedText(
                                                text = paragraph,
                                                bibleContextHint = ilhamPrefixContexts.getOrNull(index),
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontSize = bodyFontSize,
                                                    lineHeight = bodyLineHeight,
                                                    fontWeight = bodyWeight
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }

                                if (devotional.author.isNotBlank()) {
                                    Text(
                                        text = devotional.author,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (devotional.prayerOrInsight.isBlank() || devotional.ilhamParagraphs.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Sumber Rasmi", "Official Source"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "pedomanharian.org",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        FilledTonalButton(
                            onClick = onOpenWebsite,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Baca di Web", "Read on Web"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashedHorizontalDivider(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
    ) {
        val dashPx = 6.dp.toPx()
        val gapPx = 5.dp.toPx()
        val strokePx = 1.5.dp.toPx()
        drawLine(
            color = color.copy(alpha = 0.85f),
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = strokePx,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashPx, gapPx), 0f)
        )
    }
}

@Composable
internal fun PedomanAiSummarySection(
    devotional: PedomanDevotional,
    aiState: PedomanAiUiState,
    onSummarize: () -> Unit,
    onClear: () -> Unit,
    onCopyResult: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isActiveForThisDate = aiState.dateKey == devotional.dateKey
    val isLoadingThisDate = isActiveForThisDate && aiState.isLoading

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isActiveForThisDate && aiState.errorMessage == null) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            border = BorderStroke(
                1.dp,
                if (isActiveForThisDate && aiState.errorMessage == null) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .expressivePressScale(pressedScale = 0.98f)
                .clip(RoundedCornerShape(16.dp))
                .clickable(enabled = !isLoadingThisDate, onClick = onSummarize)
                .testTag("pedoman_ai_summary_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        isLoadingThisDate -> tr("Meringkaskan Renungan…", "Summarizing Devotional…")
                        isActiveForThisDate && aiState.text.isNotBlank() -> tr("Jana Semula Ringkasan AI", "Regenerate AI Summary")
                        else -> tr("Ringkasan AI", "AI Summary")
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        AnimatedVisibility(visible = isActiveForThisDate) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (aiState.errorMessage != null) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
                },
                border = BorderStroke(
                    1.dp,
                    if (aiState.errorMessage != null) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pedoman_ai_result_card")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (aiState.errorMessage != null) {
                                    Icons.Filled.ErrorOutline
                                } else {
                                    Icons.Filled.AutoAwesome
                                },
                                contentDescription = null,
                                tint = if (aiState.errorMessage != null) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = tr("Ringkasan Gemini AI", "Gemini AI Summary"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (aiState.errorMessage != null) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (aiState.text.isNotBlank() && !aiState.isLoading) {
                                IconButton(
                                    onClick = { onCopyResult(aiState.text) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("pedoman_ai_copy_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = tr("Salin ringkasan AI", "Copy AI summary"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onClear,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pedoman_ai_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = tr("Tutup ringkasan AI", "Close AI summary"),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (aiState.isLoading && aiState.text.isBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = tr(
                                    "Menyediakan ringkasan renungan dengan Gemini…",
                                    "Summarizing devotional with Gemini…"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (aiState.errorMessage != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = aiState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            TextButton(
                                onClick = onSummarize,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(tr("Cuba Lagi", "Retry"))
                            }
                        }
                    } else if (aiState.text.isNotBlank()) {
                        if (aiState.isLoading) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(50))
                            )
                        }
                        SelectionContainer {
                            LinkifiedText(
                                text = aiState.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

