package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AdminBibleUploadState
import com.example.data.BibleFileFormat
import com.example.data.CustomBibleTranslation
import com.example.data.formatApkByteSize
import com.example.data.isValidTranslationCode
import com.example.data.sanitizeTranslationCode
import com.example.ui.i18n.tr

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminBibleTranslationCard(
    uploadState: AdminBibleUploadState,
    customTranslations: List<CustomBibleTranslation>,
    onPickFile: (Uri) -> Unit,
    onConfirmUpload: (code: String, displayName: String, languageLabel: String) -> Unit,
    onCancelUpload: () -> Unit,
    onDeleteCloudTranslation: (CustomBibleTranslation) -> Unit,
    modifier: Modifier = Modifier
) {
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onPickFile(uri)
        }
    }

    var pendingDelete by remember { mutableStateOf<CustomBibleTranslation?>(null) }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_bible_translation_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Muat Naik Terjemahan Alkitab", "Upload Bible Translation"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "Pengguna boleh menekan muat turun dalam senarai versi Alkitab.",
                            "Users can download uploaded versions directly from the translation list."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Supported format pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BibleFileFormat.entries.forEach { fmt ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = fmt.displayExtension,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Text(
                text = tr(
                    "Fail berbilang kitab boleh dimuat naik sebagai .usfm.zip, .sfm.zip, atau .usfx.zip.",
                    "Multi-book Bibles can be uploaded as .usfm.zip, .sfm.zip, or .usfx.zip archives."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            when (uploadState) {
                is AdminBibleUploadState.Idle,
                is AdminBibleUploadState.Success,
                is AdminBibleUploadState.Error -> {
                    if (uploadState is AdminBibleUploadState.Success) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = tr(
                                        "${uploadState.translation.displayName} (${uploadState.translation.cleanCode}) berjaya diterbitkan!",
                                        "${uploadState.translation.displayName} (${uploadState.translation.cleanCode}) published!"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    if (uploadState is AdminBibleUploadState.Error) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = uploadState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("admin_bible_pick_file_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("Pilih Fail Alkitab", "Choose Bible File"))
                    }
                }

                is AdminBibleUploadState.Parsing -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = tr("Membaca & mengesahkan fail Alkitab…", "Parsing & validating Bible file…"),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                is AdminBibleUploadState.Ready -> {
                    val parsed = uploadState.parsedData
                    var codeInput by remember(uploadState.tempFile.absolutePath) {
                        mutableStateOf(sanitizeTranslationCode(parsed.suggestedCode.orEmpty()))
                    }
                    var nameInput by remember(uploadState.tempFile.absolutePath) {
                        mutableStateOf(parsed.suggestedName.orEmpty().take(100))
                    }
                    var languageInput by remember(uploadState.tempFile.absolutePath) {
                        mutableStateOf("Custom")
                    }

                    LaunchedEffect(uploadState.tempFile.absolutePath) {
                        codeInput = sanitizeTranslationCode(parsed.suggestedCode.orEmpty())
                        nameInput = parsed.suggestedName.orEmpty().take(100)
                    }

                    val codeValid = isValidTranslationCode(codeInput)
                    val nameValid = nameInput.trim().length >= 2
                    val langValid = languageInput.trim().length >= 2

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uploadState.originalFileName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tr(
                                        "${parsed.format.label} • ${formatApkByteSize(uploadState.fileSizeBytes)} • ${parsed.bookCount} kitab • ${parsed.chapterCount} fasal • ${parsed.verseCount} ayat",
                                        "${parsed.format.label} • ${formatApkByteSize(uploadState.fileSizeBytes)} • ${parsed.bookCount} books • ${parsed.chapterCount} ch • ${parsed.verseCount} verses"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = onCancelUpload,
                                modifier = Modifier.testTag("admin_bible_cancel_ready_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = tr("Batal", "Cancel")
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = sanitizeTranslationCode(it) },
                        label = { Text(tr("Kod Versi (2–12 huruf/angka)", "Version Code (2–12 letters/digits)")) },
                        placeholder = { Text("e.g. KJV, BDK, TB2") },
                        singleLine = true,
                        isError = codeInput.isNotEmpty() && !codeValid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_bible_code_input")
                    )

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it.take(100) },
                        label = { Text(tr("Nama Terjemahan", "Translation Display Name")) },
                        singleLine = true,
                        isError = nameInput.isNotEmpty() && !nameValid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_bible_name_input")
                    )

                    OutlinedTextField(
                        value = languageInput,
                        onValueChange = { languageInput = it.take(60) },
                        label = { Text(tr("Bahasa", "Language")) },
                        placeholder = { Text("e.g. Bahasa Melayu, English") },
                        singleLine = true,
                        isError = languageInput.isNotEmpty() && !langValid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_bible_language_input")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onCancelUpload,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(tr("Batal", "Cancel"))
                        }
                        FilledTonalButton(
                            onClick = {
                                onConfirmUpload(
                                    codeInput,
                                    nameInput.trim(),
                                    languageInput.trim()
                                )
                            },
                            enabled = codeValid && nameValid && langValid,
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_bible_upload_publish_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Muat Naik & Terbit", "Upload & Publish"), maxLines = 1)
                        }
                    }
                }

                is AdminBibleUploadState.Authorizing -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = tr("Meminta kebenaran Google Drive…", "Requesting Google Drive permission…"),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                is AdminBibleUploadState.Uploading -> {
                    val progress = uploadState.progress
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tr(
                                "Memuat naik ke Google Drive… ${(progress * 100).toInt()}%",
                                "Uploading to Google Drive… ${(progress * 100).toInt()}%"
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "${formatApkByteSize(uploadState.bytesUploaded)} / ${formatApkByteSize(uploadState.totalBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is AdminBibleUploadState.SavingCatalog -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = tr("Menyimpan katalog ke awan…", "Publishing translation to catalog…"),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            if (customTranslations.isNotEmpty()) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    text = tr(
                        "Terjemahan Diterbitkan (${customTranslations.size})",
                        "Published Translations (${customTranslations.size})"
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    customTranslations.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_published_bible_${item.cleanCode}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = item.cleanCode,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.fileFormat} • ${formatApkByteSize(item.fileSizeBytes)} • ${item.bookCount} ${tr("kitab", "books")} • ${item.chapterCount} ${tr("fasal", "ch")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { pendingDelete = item },
                                    modifier = Modifier.testTag("admin_delete_bible_${item.cleanCode}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = tr("Padam dari katalog", "Remove from catalog"),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = {
                Text(tr("Padam Terjemahan?", "Delete Translation?"))
            },
            text = {
                SelectionContainer {
                    Text(
                        tr(
                            "\"${target.displayName} (${target.cleanCode})\" akan dibuang daripada senarai muat turun untuk semua pengguna.",
                            "\"${target.displayName} (${target.cleanCode})\" will be removed from the download list for all users."
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        onDeleteCloudTranslation(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(tr("Padam", "Delete"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(tr("Batal", "Cancel"))
                }
            }
        )
    }
}
