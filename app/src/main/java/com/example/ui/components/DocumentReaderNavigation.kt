package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.DocumentPageMarker
import com.example.ui.i18n.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun DocumentFastScrollbar(
    listState: LazyListState,
    labelForItemIndex: (Int) -> String,
    modifier: Modifier = Modifier,
    thumbTestTag: String = "doc_viewer_fast_scrollbar"
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val isScrollable by remember(listState) {
        derivedStateOf {
            listState.layoutInfo.totalItemsCount > 1 &&
                (listState.canScrollForward || listState.canScrollBackward)
        }
    }

    if (!isScrollable) return

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var showActiveState by remember { mutableStateOf(false) }

    val isScrolling by remember(listState) {
        derivedStateOf { listState.isScrollInProgress }
    }

    LaunchedEffect(isScrolling, isDragging) {
        if (isScrolling || isDragging) {
            showActiveState = true
        } else {
            delay(1300)
            showActiveState = false
        }
    }

    val scrollFraction by remember(listState) {
        derivedStateOf {
            val layout = listState.layoutInfo
            val total = layout.totalItemsCount
            if (total <= 1) {
                0f
            } else if (!listState.canScrollForward) {
                1f
            } else if (!listState.canScrollBackward) {
                0f
            } else {
                val visibleCount = layout.visibleItemsInfo.size.coerceAtLeast(1)
                val firstInfo = layout.visibleItemsInfo.firstOrNull()
                val partialOffset = if (firstInfo != null && firstInfo.size > 0) {
                    (listState.firstVisibleItemScrollOffset.toFloat() / firstInfo.size.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val denominator = (total - visibleCount).coerceAtLeast(1).toFloat()
                ((listState.firstVisibleItemIndex + partialOffset) / denominator).coerceIn(0f, 1f)
            }
        }
    }

    val effectiveFraction = if (isDragging) dragFraction else scrollFraction
    val handleAlpha by animateFloatAsState(
        targetValue = if (showActiveState) 1f else 0.58f,
        label = "fast_scroll_alpha"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .padding(vertical = 8.dp, horizontal = 4.dp)
    ) {
        val trackHeightPx = with(density) { maxHeight.toPx() }
        val thumbHeightDp = 48.dp
        val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
        val maxThumbOffsetPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val thumbOffsetPx = (effectiveFraction * maxThumbOffsetPx).roundToInt()

        val totalItems = listState.layoutInfo.totalItemsCount.coerceAtLeast(1)
        val currentIdx = if (isDragging) {
            (dragFraction * (totalItems - 1)).roundToInt().coerceIn(0, totalItems - 1)
        } else {
            listState.firstVisibleItemIndex.coerceIn(0, totalItems - 1)
        }
        val currentLabel = labelForItemIndex(currentIdx)

        fun scrollToFraction(fraction: Float) {
            val clamped = fraction.coerceIn(0f, 1f)
            dragFraction = clamped
            val targetIdx = (clamped * (totalItems - 1)).roundToInt().coerceIn(0, totalItems - 1)
            scope.launch {
                listState.scrollToItem(targetIdx)
            }
        }

        // Floating pill bubble to the left of the thumb when scrolling or dragging
        AnimatedVisibility(
            visible = (isDragging || showActiveState) && currentLabel.isNotBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 36.dp)
                .offset {
                    IntOffset(
                        x = 0,
                        y = (thumbOffsetPx + (thumbHeightPx / 2f).roundToInt() - with(density) { 18.dp.roundToPx() })
                            .coerceIn(0, maxThumbOffsetPx.roundToInt())
                    )
                }
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.inverseSurface,
                shadowElevation = 6.dp
            ) {
                Text(
                    text = currentLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Draggable right-edge track & pill handle
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxHeight()
                .width(28.dp)
                .alpha(handleAlpha)
                .pointerInput(totalItems, maxThumbOffsetPx) {
                    detectTapGestures { offset ->
                        val frac = ((offset.y - thumbHeightPx / 2f) / maxThumbOffsetPx).coerceIn(0f, 1f)
                        scrollToFraction(frac)
                    }
                }
                .pointerInput(totalItems, maxThumbOffsetPx) {
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            isDragging = true
                            val frac = ((startOffset.y - thumbHeightPx / 2f) / maxThumbOffsetPx).coerceIn(0f, 1f)
                            scrollToFraction(frac)
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val frac = ((change.position.y - thumbHeightPx / 2f) / maxThumbOffsetPx).coerceIn(0f, 1f)
                            scrollToFraction(frac)
                        }
                    )
                }
                .testTag(thumbTestTag)
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                color = if (isDragging) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isDragging) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                shadowElevation = if (isDragging) 6.dp else 3.dp,
                modifier = Modifier
                    .offset { IntOffset(x = 0, y = thumbOffsetPx) }
                    .width(24.dp)
                    .height(thumbHeightDp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.UnfoldMore,
                        contentDescription = tr("Tatal pantas", "Fast scroll"),
                        tint = if (isDragging) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PageSelectorControlGroup(
    currentPage: Int,
    totalPages: Int,
    isSlideMode: Boolean = false,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    onOpenPagePicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
    ) {
        if (totalPages > 1) {
            IconButton(
                onClick = onPreviousPage,
                enabled = currentPage > 1,
                modifier = Modifier
                    .size(32.dp)
                    .testTag("doc_viewer_prev_page")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = if (isSlideMode) {
                        tr("Slaid sebelum", "Previous slide")
                    } else {
                        tr("Halaman sebelum", "Previous page")
                    },
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
            modifier = Modifier
                .defaultMinSize(minHeight = 32.dp)
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onOpenPagePicker)
                .testTag("doc_viewer_page_selector_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (isSlideMode) {
                        tr("Slaid $currentPage/$totalPages", "Slide $currentPage/$totalPages")
                    } else {
                        tr("Hal. $currentPage/$totalPages", "Pg. $currentPage/$totalPages")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (totalPages > 1) {
            IconButton(
                onClick = onNextPage,
                enabled = currentPage < totalPages,
                modifier = Modifier
                    .size(32.dp)
                    .testTag("doc_viewer_next_page")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = if (isSlideMode) {
                        tr("Slaid seterusnya", "Next slide")
                    } else {
                        tr("Halaman seterusnya", "Next page")
                    },
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun DocumentPageSelectorSheet(
    pageCount: Int,
    currentPage: Int,
    markers: List<DocumentPageMarker>,
    isSlideMode: Boolean = false,
    onClose: () -> Unit,
    onSelectPage: (Int) -> Unit
) {
    var pageInput by remember(currentPage) { mutableStateOf(currentPage.toString()) }
    val parsedTarget = pageInput.trim().toIntOrNull()
    val isValidTarget = parsedTarget != null && parsedTarget in 1..pageCount

    val resolvedMarkers = remember(pageCount, markers) {
        if (markers.size >= pageCount) {
            markers.take(pageCount)
        } else {
            val byPage = markers.associateBy { it.pageNumber }
            (1..pageCount).map { num ->
                byPage[num] ?: DocumentPageMarker(pageNumber = num, paragraphIndex = 0)
            }
        }
    }

    fun submitInput() {
        val target = pageInput.trim().toIntOrNull()
        if (target != null && target in 1..pageCount) {
            onSelectPage(target)
        }
    }

    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 8.dp,
        shadowElevation = 16.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .heightIn(max = 480.dp)
            .navigationBarsPadding()
            .testTag("doc_viewer_page_selector_sheet")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
            ) {
                Text(
                    text = if (isSlideMode) {
                        tr("Pilih Slaid ($pageCount)", "Select Slide ($pageCount)")
                    } else {
                        tr("Pilih Halaman ($pageCount)", "Select Page ($pageCount)")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = tr("Tutup", "Close")
                    )
                }
            }

            if (pageCount > 1) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    OutlinedTextField(
                        value = pageInput,
                        onValueChange = { raw ->
                            if (raw.length <= 5 && raw.all { it.isDigit() }) {
                                pageInput = raw
                            }
                        },
                        label = {
                            Text(
                                text = if (isSlideMode) {
                                    tr("Pergi ke slaid (1–$pageCount)", "Go to slide (1–$pageCount)")
                                } else {
                                    tr("Pergi ke halaman (1–$pageCount)", "Go to page (1–$pageCount)")
                                },
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(onGo = { submitInput() }),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("doc_viewer_page_jump_input")
                    )
                    Button(
                        onClick = { submitInput() },
                        enabled = isValidTarget,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("doc_viewer_page_jump_confirm")
                    ) {
                        Text(tr("Pergi", "Go"))
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = resolvedMarkers,
                    key = { it.pageNumber }
                ) { marker ->
                    val isCurrent = marker.pageNumber == currentPage
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        },
                        border = BorderStroke(
                            width = if (isCurrent) 1.5.dp else 1.dp,
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectPage(marker.pageNumber) }
                            .testTag("doc_viewer_page_option_${marker.pageNumber}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${marker.pageNumber}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCurrent) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isSlideMode) {
                                        tr("Slaid ${marker.pageNumber}", "Slide ${marker.pageNumber}")
                                    } else {
                                        tr("Halaman ${marker.pageNumber}", "Page ${marker.pageNumber}")
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                if (marker.preview.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = marker.preview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (marker.verseCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MenuBook,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "${marker.verseCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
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
