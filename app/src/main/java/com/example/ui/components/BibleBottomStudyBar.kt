package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.i18n.tr
import com.example.ui.theme.ExpressiveMotion

@Immutable
data class BibleBottomStudyBarState(
    val hasExistingNote: Boolean,
    val onNoteClick: () -> Unit,
    val onCrossRefClick: () -> Unit,
    val onStrongsClick: () -> Unit
)

/**
 * Floating contextual study bar displayed directly over the bottom tab bar location
 * when one or more Bible verses are selected. Provides quick access to Note, Cross-Ref,
 * and Strong's concordance actions with the same capsule silhouette as ExpressiveFloatingNavBar.
 */
@Composable
fun BibleBottomStudyOverlayBar(
    state: BibleBottomStudyBarState,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag("bible_bottom_study_overlay_bar")
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            ),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                BibleBottomStudyActionItem(
                    icon = Icons.Filled.StickyNote2,
                    label = if (state.hasExistingNote) tr("Edit Nota", "Edit Note") else tr("Nota", "Note"),
                    contentDescription = tr("Nota Ayat", "Verse Note"),
                    highlighted = state.hasExistingNote,
                    onClick = state.onNoteClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bible_verse_note_button")
                )
                BibleBottomStudyActionItem(
                    icon = Icons.Rounded.CompareArrows,
                    label = tr("Rujukan", "Cross-Ref"),
                    contentDescription = tr("Rujukan Silang", "Cross-references"),
                    highlighted = false,
                    onClick = state.onCrossRefClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bible_verse_crossref_button")
                )
                BibleBottomStudyActionItem(
                    icon = Icons.Rounded.MenuBook,
                    label = "Strong's",
                    contentDescription = tr("Konkordans Strong", "Strong's Concordance"),
                    highlighted = false,
                    onClick = state.onStrongsClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bible_verse_strongs_button")
                )
            }
        }
    }
}

@Composable
private fun BibleBottomStudyActionItem(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillColor by animateColorAsState(
        targetValue = if (highlighted) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "study_bar_pill_color"
    )
    val contentColor by animateColorAsState(
        targetValue = if (highlighted) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "study_bar_content_color"
    )
    val labelColor by animateColorAsState(
        targetValue = if (highlighted) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = ExpressiveMotion.effectsDefault(),
        label = "study_bar_label_color"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (highlighted) 1.08f else 1f,
        animationSpec = ExpressiveMotion.spatialFast(),
        label = "study_bar_icon_scale"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(pillColor)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = contentColor,
                    modifier = Modifier
                        .size(22.dp)
                        .scale(iconScale)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = labelColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
