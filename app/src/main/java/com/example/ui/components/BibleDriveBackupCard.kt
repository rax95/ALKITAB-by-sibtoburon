package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BIBLE_DRIVE_BACKUP_FILE_NAME
import com.example.data.BIBLE_DRIVE_BACKUP_FOLDER_NAME
import com.example.data.BibleDriveBackupState
import com.example.data.BibleDriveRestoreState
import com.example.ui.i18n.tr
import com.example.ui.theme.expressivePressScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BibleDriveBackupCard(
    bookmarkCount: Int,
    highlightCount: Int,
    noteCount: Int = 0,
    accountEmail: String? = null,
    isCloudSynced: Boolean,
    backupState: BibleDriveBackupState,
    restoreState: BibleDriveRestoreState,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onOpenDriveLink: (String) -> Unit,
    onCopyDriveLink: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isBackingUp = backupState is BibleDriveBackupState.Authorizing ||
        backupState is BibleDriveBackupState.Uploading
    val isRestoring = restoreState is BibleDriveRestoreState.Authorizing ||
        restoreState is BibleDriveRestoreState.Restoring
    val isAnyBusy = isBackingUp || isRestoring

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        shadowElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("bible_drive_backup_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.CloudDone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Segerak & Sandaran Alkitab", "Bible Sync & Backup"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (!accountEmail.isNullOrBlank()) {
                            tr(
                                "Peribadi untuk $accountEmail",
                                "Private to $accountEmail"
                            )
                        } else {
                            tr(
                                "Auto-segerak & sandaran Google Drive per pengguna",
                                "Per-user auto-sync & Google Drive backup"
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Live Counts + Auto-sync badge
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bookmark,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = bookmarkCount.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr("Penanda", "Bookmarks"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BorderColor,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = highlightCount.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr("Sorotan", "Highlights"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.StickyNote2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = noteCount.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr("Nota", "Notes"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Firebase Sync Status Pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isCloudSynced) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Sync,
                        contentDescription = null,
                        tint = if (isCloudSynced) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isCloudSynced) {
                            tr(
                                "Auto-segerak penanda, sorotan & nota aktif untuk akaun ini.",
                                "Auto-sync for bookmarks, highlights & notes is active for this account."
                            )
                        } else {
                            tr(
                                "Menyegerakkan penanda, sorotan & nota dengan Firebase...",
                                "Syncing bookmarks, highlights & notes with Firebase..."
                            )
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isCloudSynced) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            // Backup & Restore Actions
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onBackupClick,
                    enabled = !isAnyBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .expressivePressScale()
                        .testTag("bible_drive_backup_button")
                ) {
                    if (isBackingUp) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when (backupState) {
                            is BibleDriveBackupState.Authorizing -> tr("Mengesahkan...", "Authorizing...")
                            is BibleDriveBackupState.Uploading -> tr("Menyandar...", "Backing up...")
                            else -> tr("Sandar Drive", "Back Up")
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onRestoreClick,
                    enabled = !isAnyBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .expressivePressScale()
                        .testTag("bible_drive_restore_button")
                ) {
                    if (isRestoring) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when (restoreState) {
                            is BibleDriveRestoreState.Authorizing -> tr("Mengesahkan...", "Authorizing...")
                            is BibleDriveRestoreState.Restoring -> tr("Memulih...", "Restoring...")
                            else -> tr("Pulih Drive", "Restore")
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = tr(
                    "Folder Google Drive: $BIBLE_DRIVE_BACKUP_FOLDER_NAME / $BIBLE_DRIVE_BACKUP_FILE_NAME",
                    "Google Drive folder: $BIBLE_DRIVE_BACKUP_FOLDER_NAME / $BIBLE_DRIVE_BACKUP_FILE_NAME"
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Backup Status Feedback
            when (backupState) {
                is BibleDriveBackupState.Success -> {
                    val timeLabel = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US)
                        .format(Date(backupState.syncedAtMillis))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = tr(
                                    "Sandaran berjaya ($timeLabel): ${backupState.bookmarkCount} penanda, ${backupState.highlightCount} sorotan, ${backupState.noteCount} nota.",
                                    "Backed up ($timeLabel): ${backupState.bookmarkCount} bookmarks, ${backupState.highlightCount} highlights, ${backupState.noteCount} notes."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            val link = backupState.webViewLink
                            if (!link.isNullOrBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(
                                        onClick = { onOpenDriveLink(link) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("bible_drive_open_link_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(tr("Buka Drive", "Open Drive"))
                                    }
                                    TextButton(
                                        onClick = { onCopyDriveLink(link) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("bible_drive_copy_link_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(tr("Salin Pautan", "Copy Link"))
                                    }
                                }
                            }
                        }
                    }
                }

                is BibleDriveBackupState.Error -> {
                    Text(
                        text = backupState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                else -> Unit
            }

            // Restore Status Feedback
            when (restoreState) {
                is BibleDriveRestoreState.Success -> {
                    val timeLabel = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US)
                        .format(Date(restoreState.restoredAtMillis))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tr(
                                "Dipulihkan ($timeLabel): ${restoreState.bookmarkCount} penanda, ${restoreState.highlightCount} sorotan, ${restoreState.noteCount} nota digabungkan.",
                                "Restored ($timeLabel): ${restoreState.bookmarkCount} bookmarks, ${restoreState.highlightCount} highlights, ${restoreState.noteCount} notes merged."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                is BibleDriveRestoreState.Error -> {
                    Text(
                        text = restoreState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                else -> Unit
            }
        }
    }
}
