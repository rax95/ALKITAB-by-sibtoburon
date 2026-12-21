package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val UTC_TZ: TimeZone = TimeZone.getTimeZone("UTC")
private val KUCHING_TZ: TimeZone = TimeZone.getTimeZone("Asia/Kuching")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpressiveCalendarDatePickerDialog(
    title: String,
    initialSelectedDateMillis: Long?,
    yearRange: IntRange,
    confirmLabel: String,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
    isSelectableDate: (Long) -> Boolean = { true },
    maxUtcMillis: Long? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    confirmTestTag: String = "calendar_confirm_button"
) {
    val lang = LocalAppLanguage.current

    val todayUtcMillis = remember {
        val kuchingNow = Calendar.getInstance(KUCHING_TZ)
        utcDateMillis(
            year = kuchingNow.get(Calendar.YEAR),
            monthZeroBased = kuchingNow.get(Calendar.MONTH),
            dayOfMonth = kuchingNow.get(Calendar.DAY_OF_MONTH)
        )
    }

    val normalizedInitialUtc = remember(initialSelectedDateMillis, todayUtcMillis) {
        normalizeUtcDateMillis(initialSelectedDateMillis ?: todayUtcMillis)
    }

    var selectedUtcMillis by remember(normalizedInitialUtc) {
        mutableLongStateOf(normalizedInitialUtc)
    }

    val initialCal = remember(normalizedInitialUtc) {
        Calendar.getInstance(UTC_TZ).apply { timeInMillis = normalizedInitialUtc }
    }
    var displayedYear by remember(normalizedInitialUtc) {
        mutableIntStateOf(initialCal.get(Calendar.YEAR).coerceIn(yearRange.first, yearRange.last))
    }
    var displayedMonth by remember(normalizedInitialUtc) {
        mutableIntStateOf(initialCal.get(Calendar.MONTH))
    }
    var showMonthYearSelector by remember { mutableStateOf(false) }

    val selectedDateDayLabel = remember(selectedUtcMillis, lang) {
        formatDateWithDayName(selectedUtcMillis, lang)
    }

    val monthYearHeaderLabel = remember(displayedYear, displayedMonth, lang) {
        val cal = Calendar.getInstance(UTC_TZ).apply {
            clear()
            set(displayedYear, displayedMonth, 1, 0, 0, 0)
        }
        val fmt = SimpleDateFormat("MMMM yyyy", lang.locale).apply {
            timeZone = UTC_TZ
        }
        fmt.format(cal.time).replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(lang.locale) else it.toString()
        }
    }

    val canGoPrevMonth = remember(displayedYear, displayedMonth, yearRange) {
        displayedYear > yearRange.first || displayedMonth > Calendar.JANUARY
    }
    val canGoNextMonth = remember(displayedYear, displayedMonth, yearRange, maxUtcMillis) {
        val nextYear = if (displayedMonth == Calendar.DECEMBER) displayedYear + 1 else displayedYear
        val nextMonth = if (displayedMonth == Calendar.DECEMBER) Calendar.JANUARY else displayedMonth + 1
        if (nextYear > yearRange.last) {
            false
        } else if (maxUtcMillis != null) {
            utcDateMillis(nextYear, nextMonth, 1) <= maxUtcMillis
        } else {
            true
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            ),
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .testTag("expressive_calendar_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp, bottom = 14.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )

                Spacer(Modifier.height(10.dp))

                // Selected date + day banner (e.g. "10/12/2026, Khamis"), replacing the SMTWTFS row
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .testTag("calendar_selected_date_day_label")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = selectedDateDayLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // Month + Year controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 4.dp)
                ) {
                    Surface(
                        onClick = { showMonthYearSelector = !showMonthYearSelector },
                        shape = RoundedCornerShape(50),
                        color = if (showMonthYearSelector) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("calendar_month_year_toggle")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = monthYearHeaderLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Filled.ArrowDropDown,
                                contentDescription = tr("Pilih bulan dan tahun", "Select month and year"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (!showMonthYearSelector) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (canGoPrevMonth) {
                                        if (displayedMonth == Calendar.JANUARY) {
                                            displayedYear -= 1
                                            displayedMonth = Calendar.DECEMBER
                                        } else {
                                            displayedMonth -= 1
                                        }
                                    }
                                },
                                enabled = canGoPrevMonth,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("calendar_prev_month_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = tr("Bulan sebelumnya", "Previous month")
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (canGoNextMonth) {
                                        if (displayedMonth == Calendar.DECEMBER) {
                                            displayedYear += 1
                                            displayedMonth = Calendar.JANUARY
                                        } else {
                                            displayedMonth += 1
                                        }
                                    }
                                },
                                enabled = canGoNextMonth,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("calendar_next_month_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = tr("Bulan berikutnya", "Next month")
                                )
                            }
                        }
                    }
                }

                AnimatedContent(
                    targetState = showMonthYearSelector,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "calendar_mode_transition"
                ) { selectingMonthYear ->
                    if (selectingMonthYear) {
                        MonthYearPickerSection(
                            displayedYear = displayedYear,
                            displayedMonth = displayedMonth,
                            yearRange = yearRange,
                            maxUtcMillis = maxUtcMillis,
                            lang = lang,
                            onSelectMonth = { month ->
                                displayedMonth = month
                                showMonthYearSelector = false
                            },
                            onSelectYear = { year ->
                                displayedYear = year
                                if (maxUtcMillis != null && utcDateMillis(year, displayedMonth, 1) > maxUtcMillis) {
                                    val maxCal = Calendar.getInstance(UTC_TZ).apply { timeInMillis = maxUtcMillis }
                                    if (year == maxCal.get(Calendar.YEAR)) {
                                        displayedMonth = maxCal.get(Calendar.MONTH)
                                    }
                                }
                            }
                        )
                    } else {
                        CalendarDayGridSection(
                            displayedYear = displayedYear,
                            displayedMonth = displayedMonth,
                            selectedUtcMillis = selectedUtcMillis,
                            todayUtcMillis = todayUtcMillis,
                            isSelectableDate = isSelectableDate,
                            onSelectDay = { dayUtcMillis ->
                                selectedUtcMillis = dayUtcMillis
                            }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    if (secondaryActionLabel != null && onSecondaryAction != null) {
                        TextButton(
                            onClick = onSecondaryAction,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(secondaryActionLabel)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(tr("Batal", "Cancel"))
                    }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = { onConfirm(selectedUtcMillis) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(confirmTestTag)
                    ) {
                        Text(confirmLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayGridSection(
    displayedYear: Int,
    displayedMonth: Int,
    selectedUtcMillis: Long,
    todayUtcMillis: Long,
    isSelectableDate: (Long) -> Boolean,
    onSelectDay: (Long) -> Unit
) {
    val cells = remember(displayedYear, displayedMonth) {
        val cal = Calendar.getInstance(UTC_TZ).apply {
            clear()
            set(displayedYear, displayedMonth, 1, 0, 0, 0)
        }
        val firstDayOfWeekOffset = cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY // 0..6
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val totalSlots = ((firstDayOfWeekOffset + daysInMonth + 6) / 7) * 7
        List(totalSlots) { index ->
            val dayNum = index - firstDayOfWeekOffset + 1
            if (dayNum in 1..daysInMonth) dayNum else null
        }
    }

    val weeks = remember(cells) { cells.chunked(7) }

    // Note: Intentionally omits the SMTWTFS weekday header row; the selected date + day name
    // (e.g. "10/12/2026, Khamis") is displayed prominently above the grid.
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag("calendar_day_grid")
    ) {
        weeks.forEach { week ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                week.forEach { dayNum ->
                    if (dayNum == null) {
                        Spacer(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                        )
                    } else {
                        val dayUtcMillis = utcDateMillis(displayedYear, displayedMonth, dayNum)
                        val isSelected = dayUtcMillis == selectedUtcMillis
                        val isToday = dayUtcMillis == todayUtcMillis
                        val enabled = isSelectableDate(dayUtcMillis)

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .then(
                                    when {
                                        isSelected -> Modifier.background(
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = CircleShape
                                        )
                                        isToday -> Modifier.border(
                                            width = 1.5.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = CircleShape
                                        )
                                        else -> Modifier
                                    }
                                )
                                .clickable(enabled = enabled) {
                                    onSelectDay(dayUtcMillis)
                                }
                                .testTag("calendar_day_$dayNum")
                        ) {
                            Text(
                                text = dayNum.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = when {
                                    isSelected || isToday -> FontWeight.Bold
                                    else -> FontWeight.Medium
                                },
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
                                    isToday -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthYearPickerSection(
    displayedYear: Int,
    displayedMonth: Int,
    yearRange: IntRange,
    maxUtcMillis: Long?,
    lang: AppLanguage,
    onSelectMonth: (Int) -> Unit,
    onSelectYear: (Int) -> Unit
) {
    val yearsDescending = remember(yearRange, maxUtcMillis) {
        val maxYear = maxUtcMillis?.let {
            Calendar.getInstance(UTC_TZ).apply { timeInMillis = it }.get(Calendar.YEAR)
        }?.coerceAtMost(yearRange.last) ?: yearRange.last
        (yearRange.first..maxYear).reversed().toList()
    }
    val yearGridState = rememberLazyGridState()

    LaunchedEffect(displayedYear, yearsDescending) {
        val idx = yearsDescending.indexOf(displayedYear)
        if (idx >= 0) {
            yearGridState.scrollToItem(idx)
        }
    }

    val monthLabels = remember(lang) {
        val fmt = SimpleDateFormat("MMM", lang.locale).apply { timeZone = UTC_TZ }
        (Calendar.JANUARY..Calendar.DECEMBER).map { monthIdx ->
            val cal = Calendar.getInstance(UTC_TZ).apply {
                clear()
                set(2026, monthIdx, 1, 0, 0, 0)
            }
            monthIdx to fmt.format(cal.time).replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(lang.locale) else it.toString()
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            monthLabels.forEach { (monthIdx, label) ->
                val isSelectedMonth = monthIdx == displayedMonth
                val monthAllowed = maxUtcMillis == null || utcDateMillis(displayedYear, monthIdx, 1) <= maxUtcMillis
                Surface(
                    onClick = { if (monthAllowed) onSelectMonth(monthIdx) },
                    enabled = monthAllowed,
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        isSelectedMonth -> MaterialTheme.colorScheme.primary
                        monthAllowed -> MaterialTheme.colorScheme.surfaceContainerLowest
                        else -> MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = if (isSelectedMonth) null else BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelectedMonth) FontWeight.Bold else FontWeight.Medium,
                        color = when {
                            isSelectedMonth -> MaterialTheme.colorScheme.onPrimary
                            !monthAllowed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        LazyVerticalGrid(
            state = yearGridState,
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
        ) {
            items(yearsDescending, key = { it }) { year ->
                val isSelectedYear = year == displayedYear
                Surface(
                    onClick = { onSelectYear(year) },
                    shape = RoundedCornerShape(50),
                    color = if (isSelectedYear) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    },
                    border = if (isSelectedYear) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    },
                    modifier = Modifier.heightIn(min = 42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = year.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelectedYear) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelectedYear) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun formatDateWithDayName(utcMillis: Long, lang: AppLanguage): String {
    val date = Date(utcMillis)
    val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply {
        timeZone = UTC_TZ
    }
    val dayFmt = SimpleDateFormat("EEEE", lang.locale).apply {
        timeZone = UTC_TZ
    }
    val dayName = dayFmt.format(date).replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(lang.locale) else it.toString()
    }
    return "${dateFmt.format(date)}, $dayName"
}

private fun utcDateMillis(year: Int, monthZeroBased: Int, dayOfMonth: Int): Long {
    val cal = Calendar.getInstance(UTC_TZ).apply {
        clear()
        set(year, monthZeroBased, dayOfMonth, 0, 0, 0)
    }
    return cal.timeInMillis
}

private fun normalizeUtcDateMillis(utcMillis: Long): Long {
    val cal = Calendar.getInstance(UTC_TZ).apply { timeInMillis = utcMillis }
    return utcDateMillis(
        year = cal.get(Calendar.YEAR),
        monthZeroBased = cal.get(Calendar.MONTH),
        dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
    )
}
