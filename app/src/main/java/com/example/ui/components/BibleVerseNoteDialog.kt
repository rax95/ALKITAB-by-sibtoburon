package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BibleVerseRepository
import com.example.ui.i18n.tr

@Composable
internal fun BibleVerseNoteDialog(
    referenceLabel: String,
    translationCode: String,
    verseText: String,
    initialNoteText: String,
    isEditingExisting: Boolean,
    onSave: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var draftNote by remember(referenceLabel, initialNoteText) {
        mutableStateOf(initialNoteText)
    }
    val trimmedNote = draftNote.trim()
    val maxChars = BibleVerseRepository.MAX_NOTE_TEXT_CHARS

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("bible_verse_note_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Filled.StickyNote2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (isEditingExisting) {
                    tr("Edit Nota Ayat", "Edit Verse Note")
                } else {
                    tr("Tambah Nota Ayat", "Add Verse Note")
                },
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SelectionContainer {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "$referenceLabel ($translationCode)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "\"$verseText\"",
                                style = MaterialTheme.typography.bodySmall,
                                fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = draftNote,
                    onValueChange = { next ->
                        if (next.length <= maxChars) {
                            draftNote = next
                        }
                    },
                    label = {
                        Text(tr("Nota peribadi anda", "Your personal note"))
                    },
                    placeholder = {
                        Text(
                            tr(
                                "Tulis renungan, tafsiran atau doa untuk ayat ini…",
                                "Write a reflection, study note, or prayer for this verse…"
                            )
                        )
                    },
                    minLines = 4,
                    maxLines = 8,
                    supportingText = {
                        Text("${draftNote.length} / $maxChars")
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bible_verse_note_input")
                )

                if (isEditingExisting && onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .align(Alignment.Start)
                            .testTag("bible_verse_note_delete_button")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Padam Nota", "Delete Note"))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(trimmedNote) },
                enabled = trimmedNote.isNotEmpty(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("bible_verse_note_save_button")
            ) {
                Text(tr("Simpan", "Save"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("bible_verse_note_cancel_button")
            ) {
                Text(tr("Batal", "Cancel"))
            }
        }
    )
}
