package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.APK_BACKUP_ALLOWED_EMAIL
import com.example.data.AdminBibleUploadState
import com.example.data.ActiveUsersCheckState
import com.example.data.ActiveUsersDriveSyncState
import com.example.data.ActiveUsersSummary
import com.example.data.ApkDriveBackupState
import com.example.data.AppVersionConfig
import com.example.data.BibleDriveBackupState
import com.example.data.BibleDriveRestoreState
import com.example.data.CustomBibleTranslation
import com.example.data.FellowshipGroup
import com.example.data.ImageUtils
import com.example.data.isApkBackupAvailableForSession
import com.example.data.rememberBase64ImageBitmap
import com.example.data.UserBookmark
import com.example.data.UserProfile
import com.example.data.WebAppConfig
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.components.ActiveUsersCheckCard
import com.example.ui.components.AdminApkDriveBackupCard
import com.example.ui.components.AdminBibleTranslationCard
import com.example.ui.components.AppVersionFooterCard
import com.example.ui.components.BibleDriveBackupCard
import com.example.ui.components.ExpressivePageHeader
import com.example.ui.components.PhotoSourceChooserDialog
import com.example.ui.components.WebAppShareCard
import com.example.ui.components.rememberCameraCaptureLauncher
import com.example.ui.i18n.AppLanguageManager
import com.example.ui.i18n.CompactLanguageTogglePill
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.expressivePressScale
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileAdminScreen(
    isGuest: Boolean,
    uid: String?,
    email: String?,
    googleDisplayName: String?,
    userProfile: UserProfile?,
    bookmarks: List<UserBookmark>,
    appVersionConfig: AppVersionConfig?,
    isBusy: Boolean,
    isAdmin: Boolean = false,
    onSaveProfile: (String, FellowshipGroup, () -> Unit) -> Unit,
    onUpdateProfilePhoto: (String?, () -> Unit) -> Unit,
    onProfilePhotoError: (String) -> Unit,
    onOpenBookmark: (UserBookmark) -> Unit,
    onRemoveBookmark: (UserBookmark, onDone: () -> Unit) -> Unit,
    onOpenUpdateNotice: () -> Unit,
    onUidCopied: () -> Unit,
    onGoogleSignInSuccess: () -> Unit,
    onSignOutClick: () -> Unit,
    activeUsersCheckState: ActiveUsersCheckState = ActiveUsersCheckState.Idle,
    activeUsersDriveSyncState: ActiveUsersDriveSyncState = ActiveUsersDriveSyncState.Idle,
    onCheckActiveUsers: () -> Unit = {},
    onSaveActiveUsersReportToDrive: (ActiveUsersSummary) -> Unit = {},
    apkBackupState: ApkDriveBackupState = ApkDriveBackupState.Idle,
    onBackupApkToDrive: () -> Unit = {},
    bibleBookmarkCount: Int = 0,
    bibleHighlightCount: Int = 0,
    bibleNoteCount: Int = 0,
    isBibleCloudSynced: Boolean = false,
    bibleDriveBackupState: BibleDriveBackupState = BibleDriveBackupState.Idle,
    bibleDriveRestoreState: BibleDriveRestoreState = BibleDriveRestoreState.Idle,
    onBackupBibleToDrive: () -> Unit = {},
    onRestoreBibleFromDrive: () -> Unit = {},
    onOpenDriveBackupLink: (String) -> Unit = {},
    onCopyDriveBackupLink: (String) -> Unit = {},
    adminBibleUploadState: AdminBibleUploadState = AdminBibleUploadState.Idle,
    customBibleTranslations: List<CustomBibleTranslation> = emptyList(),
    onPickBibleTranslationFile: (Uri) -> Unit = {},
    onConfirmUploadBibleTranslation: (code: String, displayName: String, languageLabel: String) -> Unit = { _, _, _ -> },
    onCancelBibleUpload: () -> Unit = {},
    onDeleteCloudBibleTranslation: (CustomBibleTranslation) -> Unit = {},
    webAppConfig: WebAppConfig? = null,
    onSaveWebAppUrl: (String, (Result<Unit>) -> Unit) -> Unit = { _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onWebAppFeedback: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (isGuest || uid.isNullOrBlank()) {
        GuestAccountView(
            appVersionConfig = appVersionConfig,
            webAppConfig = webAppConfig,
            onWebAppFeedback = onWebAppFeedback,
            onOpenUpdateNotice = onOpenUpdateNotice,
            onGoogleSignInSuccess = onGoogleSignInSuccess,
            apkBackupState = apkBackupState,
            onBackupApkToDrive = onBackupApkToDrive,
            onOpenDriveBackupLink = onOpenDriveBackupLink,
            onCopyDriveBackupLink = onCopyDriveBackupLink,
            modifier = modifier
        )
    } else {

    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    val currentDisplayName = userProfile?.displayName?.takeIf { it.isNotBlank() }
        ?: googleDisplayName?.takeIf { it.isNotBlank() }
        ?: "ALKITAB by raxx User"
    val currentGroup = userProfile?.resolvedGroup() ?: FellowshipGroup.UMUM
    val currentPhotoBase64 = userProfile?.photoBase64?.takeIf { it.isNotBlank() }
    val avatarBitmap = rememberBase64ImageBitmap(currentPhotoBase64)

    var showAccountProfileDialog by remember { mutableStateOf(false) }
    var showAvatarSourceDialog by remember { mutableStateOf(false) }
    var isUpdatingPhoto by remember { mutableStateOf(false) }
    var pendingRemoveBookmark by remember { mutableStateOf<UserBookmark?>(null) }
    var pendingConfirmRemoveProfilePhoto by remember { mutableStateOf(false) }

    fun handlePickedAvatarUri(uri: Uri?, onCleanup: (() -> Unit)? = null) {
        if (uri == null) {
            onCleanup?.invoke()
            return
        }
        isUpdatingPhoto = true
        scope.launch {
            val encodedResult = try {
                ImageUtils.encodeUriToBase64(
                    context = context,
                    uri = uri,
                    maxBase64Length = 120_000,
                    initialMaxDimensionPx = 420
                )
            } finally {
                onCleanup?.invoke()
            }
            encodedResult.onSuccess { encoded ->
                onUpdateProfilePhoto(encoded.base64) {
                    isUpdatingPhoto = false
                }
            }.onFailure { err ->
                isUpdatingPhoto = false
                onProfilePhotoError(
                    err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal memproses gambar profil daripada peranti.",
                        "Failed to process profile photo from device."
                    )
                )
            }
        }
    }

    val openAvatarDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> handlePickedAvatarUri(uri) }

    val avatarPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> handlePickedAvatarUri(uri) }

    val launchAvatarCamera = rememberCameraCaptureLauncher(
        onPhotoCaptured = { uri, cleanup -> handlePickedAvatarUri(uri, cleanup) },
        onError = { message -> onProfilePhotoError(message) }
    )

    fun launchAvatarGalleryPicker() {
        if (isUpdatingPhoto || isBusy) return
        try {
            avatarPhotoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (_: ActivityNotFoundException) {
            openAvatarDocLauncher.launch(arrayOf("image/*"))
        }
    }

    fun launchAvatarCameraPicker() {
        if (isUpdatingPhoto || isBusy) return
        launchAvatarCamera()
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .testTag("account_list")
        ) {
            // Top bar with compact BM / EN toggle in top-right corner
            item(key = "account_top_bar") {
                ExpressivePageHeader(
                    title = tr("Akaun", "Account"),
                    trailing = {
                        CompactLanguageTogglePill(
                            selectedLanguage = lang,
                            onSelectLanguage = { AppLanguageManager.setLanguage(context, it) },
                            darkBackdrop = false,
                            tagPrefix = "account"
                        )
                    }
                )
            }

            // 1. Account Identity Header (Tap avatar to change photo, tap name to open Account Profile)
            item(key = "account_header") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val initials = currentDisplayName.trim().take(2).uppercase().ifBlank { "AR" }

                            // Top-left clickable Profile Photo Avatar
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(58.dp)
                                    .testTag("account_profile_avatar_button")
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primaryContainer),
                                    modifier = Modifier
                                        .size(58.dp)
                                        .expressivePressScale(pressedScale = 0.94f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable(enabled = !isUpdatingPhoto && !isBusy) {
                                            showAvatarSourceDialog = true
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (avatarBitmap != null) {
                                            Image(
                                                bitmap = avatarBitmap,
                                                contentDescription = tr("Tukar gambar profil", "Change profile photo"),
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text(
                                                text = initials,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                        }
                                        if (isUpdatingPhoto) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color.Black.copy(alpha = 0.45f))
                                            ) {
                                                CircularProgressIndicator(
                                                    color = Color.White,
                                                    strokeWidth = 2.5.dp,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondary,
                                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surfaceContainerLowest),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(20.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.PhotoCamera,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondary,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            // Clickable Top User Name area -> Opens Member Profile Editor Dialog
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showAccountProfileDialog = true }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .testTag("account_profile_name_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = currentDisplayName,
                                        style = MaterialTheme.typography.titleLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = tr("Edit profil akaun", "Edit account profile"),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                if (!email.isNullOrBlank()) {
                                    Text(
                                        text = email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = if (isAdmin) {
                                            tr("Admin • Akaun Google", "Admin • Google Account")
                                        } else {
                                            tr("Akaun Google", "Google Account")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    clipboard.setText(AnnotatedString(uid))
                                    onUidCopied()
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = tr(
                                        "ID Pengguna (UID): Ketik untuk salin",
                                        "User ID (UID): Tap to copy"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = tr("Salin UID", "Copy UID"),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 1a. Bible Sync & Google Drive Backup (available to all signed-in Google users)
            item(key = "bible_drive_backup_section") {
                BibleDriveBackupCard(
                    bookmarkCount = bibleBookmarkCount,
                    highlightCount = bibleHighlightCount,
                    noteCount = bibleNoteCount,
                    accountEmail = email,
                    isCloudSynced = isBibleCloudSynced,
                    backupState = bibleDriveBackupState,
                    restoreState = bibleDriveRestoreState,
                    onBackupClick = onBackupBibleToDrive,
                    onRestoreClick = onRestoreBibleFromDrive,
                    onOpenDriveLink = onOpenDriveBackupLink,
                    onCopyDriveLink = onCopyDriveBackupLink
                )
            }

            // 1b. Admin Active Users Check (Google-signed-in accounts only + Drive report sync)
            if (isAdmin) {
                item(key = "admin_active_users_check") {
                    ActiveUsersCheckCard(
                        checkState = activeUsersCheckState,
                        driveSyncState = activeUsersDriveSyncState,
                        onCheckNow = onCheckActiveUsers,
                        onSaveReportToDrive = onSaveActiveUsersReportToDrive,
                        onOpenDriveLink = onOpenDriveBackupLink,
                        onCopyDriveLink = onCopyDriveBackupLink
                    )
                }

                // 1c. Admin Bible Translation File Uploader & Catalog Manager
                item(key = "admin_bible_translation_upload") {
                    AdminBibleTranslationCard(
                        uploadState = adminBibleUploadState,
                        customTranslations = customBibleTranslations,
                        onPickFile = onPickBibleTranslationFile,
                        onConfirmUpload = onConfirmUploadBibleTranslation,
                        onCancelUpload = onCancelBibleUpload,
                        onDeleteCloudTranslation = onDeleteCloudBibleTranslation
                    )
                }
            }

            // 2. APK Google Drive Backup (available only for authorized account)
            if (isApkBackupAvailableForSession(isGuest = false, uid = uid, email = email)) {
                item(key = "account_apk_drive_backup") {
                    AdminApkDriveBackupCard(
                        backupState = apkBackupState,
                        onBackupClick = onBackupApkToDrive,
                        onOpenDriveLink = onOpenDriveBackupLink,
                        onCopyDriveLink = onCopyDriveBackupLink,
                        subtitleText = tr(
                            "Sandarkan fail APK ke Google Drive ($APK_BACKUP_ALLOWED_EMAIL).",
                            "Back up the app APK to Google Drive ($APK_BACKUP_ALLOWED_EMAIL)."
                        ),
                        cardTestTag = "account_apk_drive_backup_card",
                        buttonTestTag = "account_backup_apk_drive_button"
                    )
                }
            }

            // 3. Saved Bookmarks (non-Bible saved items like discussions)
            val discussionBookmarks = bookmarks.filter { it.itemType == "DISCUSSION" }
            if (discussionBookmarks.isNotEmpty()) {
                item(key = "bookmarks_section") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Bookmark,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = tr(
                                        "Perbincangan Tersimpan (${discussionBookmarks.size})",
                                        "Saved Discussions (${discussionBookmarks.size})"
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                discussionBookmarks.forEach { bookmark ->
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenBookmark(bookmark) }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Bookmark,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = bookmark.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = tr("Perbincangan", "Discussion"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(
                                                onClick = { pendingRemoveBookmark = bookmark },
                                                enabled = !isBusy,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("remove_bookmark_${bookmark.itemId}")
                                            ) {
                                                Icon(
                                                    Icons.Filled.Delete,
                                                    contentDescription = tr("Padam simpanan", "Remove bookmark"),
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

            item(key = "web_app_share_section") {
                WebAppShareCard(
                    webAppConfig = webAppConfig,
                    isAdmin = isAdmin,
                    onCopySuccess = onWebAppFeedback,
                    onSaveWebAppUrl = onSaveWebAppUrl
                )
            }

            // 4. Compact Footer Row: App Version + Sign Out side-by-side with equal height
            item(key = "app_version_and_sign_out_section") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                ) {
                    AppVersionFooterCard(
                        versionConfig = appVersionConfig,
                        onOpenUpdateNotice = onOpenUpdateNotice,
                        compact = true,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )

                    OutlinedButton(
                        onClick = onSignOutClick,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxHeight()
                            .heightIn(min = 52.dp)
                            .expressivePressScale()
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = tr("Log Keluar", "Sign Out"),
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showAccountProfileDialog) {
        AccountProfileDialog(
            initialDisplayName = currentDisplayName,
            initialGroup = currentGroup,
            email = email,
            photoBase64 = currentPhotoBase64,
            isBusy = isBusy,
            isUpdatingPhoto = isUpdatingPhoto,
            onTakePhotoClick = { launchAvatarCameraPicker() },
            onChooseGalleryClick = { launchAvatarGalleryPicker() },
            onOpenPhotoSourceDialog = { showAvatarSourceDialog = true },
            onRemovePhotoClick = {
                pendingConfirmRemoveProfilePhoto = true
            },
            onDismiss = { showAccountProfileDialog = false },
            onSave = { newName, newGroup ->
                onSaveProfile(newName, newGroup) {
                    showAccountProfileDialog = false
                }
            }
        )
    }

    if (showAvatarSourceDialog) {
        PhotoSourceChooserDialog(
            title = tr("Kemas Kini Gambar Profil", "Update Profile Photo"),
            subtitle = tr(
                "Pilih untuk mengambil gambar terus daripada kamera atau muat naik daripada galeri.",
                "Choose to take a new photo with your camera or upload one from your gallery."
            ),
            hasExistingPhoto = !currentPhotoBase64.isNullOrBlank(),
            onTakePhotoClick = { launchAvatarCameraPicker() },
            onChooseGalleryClick = { launchAvatarGalleryPicker() },
            onRemovePhotoClick = {
                pendingConfirmRemoveProfilePhoto = true
            },
            onDismiss = { showAvatarSourceDialog = false },
            tagPrefix = "profile_avatar"
        )
    }

    pendingRemoveBookmark?.let { bmToRemove ->
        AlertDialog(
            onDismissRequest = { if (!isBusy) pendingRemoveBookmark = null },
            title = { Text(tr("Padam Simpanan?", "Remove Bookmark?")) },
            text = {
                Text(
                    tr(
                        "Buang \"${bmToRemove.title}\" daripada senarai tersimpan anda?",
                        "Remove \"${bmToRemove.title}\" from your saved bookmarks?"
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveBookmark(bmToRemove) {
                            pendingRemoveBookmark = null
                        }
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_remove_bookmark_button")
                ) {
                    Text(tr("Padam", "Remove"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingRemoveBookmark = null },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("cancel_remove_bookmark_button")
                ) {
                    Text(tr("Batal", "Cancel"))
                }
            }
        )
    }

    if (pendingConfirmRemoveProfilePhoto) {
        AlertDialog(
            onDismissRequest = { if (!isBusy && !isUpdatingPhoto) pendingConfirmRemoveProfilePhoto = false },
            title = { Text(tr("Padam Gambar Profil?", "Remove Profile Photo?")) },
            text = {
                Text(
                    tr(
                        "Adakah anda pasti mahu memadam gambar profil anda?",
                        "Are you sure you want to remove your profile photo?"
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isUpdatingPhoto = true
                        onUpdateProfilePhoto(null) {
                            isUpdatingPhoto = false
                            pendingConfirmRemoveProfilePhoto = false
                        }
                    },
                    enabled = !isBusy && !isUpdatingPhoto,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_remove_profile_photo_button")
                ) {
                    Text(tr("Padam", "Delete"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingConfirmRemoveProfilePhoto = false },
                    enabled = !isBusy && !isUpdatingPhoto,
                    modifier = Modifier.testTag("cancel_remove_profile_photo_button")
                ) {
                    Text(tr("Batal", "Cancel"))
                }
            }
        )
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountProfileDialog(
    initialDisplayName: String,
    initialGroup: FellowshipGroup,
    email: String?,
    photoBase64: String?,
    isBusy: Boolean,
    isUpdatingPhoto: Boolean,
    onTakePhotoClick: () -> Unit,
    onChooseGalleryClick: () -> Unit,
    onOpenPhotoSourceDialog: () -> Unit,
    onRemovePhotoClick: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, FellowshipGroup) -> Unit
) {
    val lang = LocalAppLanguage.current
    var draftName by remember(initialDisplayName) { mutableStateOf(initialDisplayName) }
    val avatarBitmap = rememberBase64ImageBitmap(photoBase64)
    val initials = draftName.trim().take(2).uppercase().ifBlank { "G" }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("account_profile_dialog"),
        title = {
            Text(
                text = tr("Profil Akaun Google", "Google Account Profile"),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Avatar preview + quick photo controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primaryContainer),
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isUpdatingPhoto && !isBusy) { onOpenPhotoSourceDialog() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (avatarBitmap != null) {
                                Image(
                                    bitmap = avatarBitmap,
                                    contentDescription = tr("Gambar profil", "Profile photo"),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            if (isUpdatingPhoto) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.45f))
                                ) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (!email.isNullOrBlank()) {
                            Text(
                                text = email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onTakePhotoClick,
                                enabled = !isUpdatingPhoto && !isBusy,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("dialog_camera_profile_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoCamera,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = tr("Kamera", "Camera"),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            OutlinedButton(
                                onClick = onChooseGalleryClick,
                                enabled = !isUpdatingPhoto && !isBusy,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("dialog_change_profile_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = tr("Galeri", "Gallery"),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            if (!photoBase64.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = onRemovePhotoClick,
                                    enabled = !isUpdatingPhoto && !isBusy,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("dialog_remove_profile_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = tr("Padam foto profil", "Remove profile photo"),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    label = { Text(tr("Nama Paparan", "Display Name")) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_profile_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(draftName, initialGroup) },
                enabled = !isBusy && !isUpdatingPhoto && draftName.trim().isNotEmpty(),
                modifier = Modifier.testTag("save_profile_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isBusy) tr("Menyimpan…", "Saving…") else tr("Simpan Profil", "Save Profile"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Batal", "Cancel"))
            }
        }
    )
}

@Composable
private fun GuestAccountView(
    appVersionConfig: AppVersionConfig?,
    webAppConfig: WebAppConfig? = null,
    onWebAppFeedback: (String) -> Unit = {},
    onOpenUpdateNotice: () -> Unit,
    onGoogleSignInSuccess: () -> Unit,
    apkBackupState: ApkDriveBackupState = ApkDriveBackupState.Idle,
    onBackupApkToDrive: () -> Unit = {},
    onOpenDriveBackupLink: (String) -> Unit = {},
    onCopyDriveBackupLink: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isSigningIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .testTag("guest_account_list")
        ) {
            item(key = "guest_top_bar") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = tr("Akaun", "Account"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    CompactLanguageTogglePill(
                        selectedLanguage = lang,
                        onSelectLanguage = { AppLanguageManager.setLanguage(context, it) },
                        darkBackdrop = false,
                        tagPrefix = "account_guest"
                    )
                }
            }

            item(key = "guest_identity_card") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Visibility,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = tr("Akaun Tetamu ALKITAB by raxx", "ALKITAB by raxx Guest Account"),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = tr("Mod Tetamu", "Guest Mode"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = tr(
                                "Anda sedang menggunakan Alkitab, Pedoman Harian, dan Perbincangan tanpa perlu log masuk. Hanya pengguna yang log masuk dengan akaun Google dikira sebagai pengguna aktif.",
                                "You are using Bible, Pedoman, and Discussions without signing in. Only users signed in with a Google account are counted as active users."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        if (signInError != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = signInError ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = {
                                signInError = null
                                isSigningIn = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isSigningIn = false
                                        onGoogleSignInSuccess()
                                    },
                                    onAuthError = { err ->
                                        isSigningIn = false
                                        signInError = err
                                    },
                                    scope = scope,
                                    onAuthCancelled = {
                                        isSigningIn = false
                                    }
                                )
                            },
                            enabled = !isSigningIn,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("guest_upgrade_google_button")
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(tr("Menyambung akaun Google…", "Connecting Google account…"))
                            } else {
                                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    tr("Log Masuk dengan Google", "Sign In with Google"),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            item(key = "guest_apk_drive_backup") {
                AdminApkDriveBackupCard(
                    backupState = apkBackupState,
                    onBackupClick = onBackupApkToDrive,
                    onOpenDriveLink = onOpenDriveBackupLink,
                    onCopyDriveLink = onCopyDriveBackupLink,
                    subtitleText = tr(
                        "Sandarkan fail APK ke Google Drive ($APK_BACKUP_ALLOWED_EMAIL) tanpa perlu log masuk akaun aplikasi.",
                        "Back up the app APK to Google Drive ($APK_BACKUP_ALLOWED_EMAIL) without signing into the app."
                    ),
                    cardTestTag = "guest_apk_drive_backup_card",
                    buttonTestTag = "guest_backup_apk_drive_button"
                )
            }

            item(key = "guest_web_app_share_section") {
                WebAppShareCard(
                    webAppConfig = webAppConfig,
                    isAdmin = false,
                    onCopySuccess = onWebAppFeedback
                )
            }

            item(key = "guest_app_version_section") {
                AppVersionFooterCard(
                    versionConfig = appVersionConfig,
                    onOpenUpdateNotice = onOpenUpdateNotice
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
