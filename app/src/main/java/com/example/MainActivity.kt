package com.example

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.data.APK_BACKUP_ALLOWED_EMAIL
import com.example.data.ActiveUsersCheckState
import com.example.data.ActiveUsersDriveReporter
import com.example.data.ActiveUsersDriveSyncState
import com.example.data.ActiveUsersSummary
import com.example.data.AdminBibleUploadState
import com.example.data.ApkDriveBackupManager
import com.example.data.ApkDriveBackupState
import com.example.data.BibleDriveBackupManager
import com.example.data.BibleDriveBackupState
import com.example.data.BibleDriveRestoreState
import com.example.data.BibleFileParser
import com.example.data.BulletinRepository
import com.example.data.CustomBibleTranslation
import com.example.data.CustomBibleTranslationManager
import com.example.data.DriveHttpException
import com.example.data.formatApkByteSize
import com.example.data.isApkBackupAvailableForSession
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.example.ui.auth.signOutUser
import com.example.ui.components.AppUpdateAvailableDialog
import com.example.ui.components.BibleBottomStudyBarState
import com.example.ui.components.BibleBottomStudyOverlayBar
import com.example.ui.components.ExpressiveFloatingNavBar
import com.example.ui.components.ExpressiveFloatingNavRail
import com.example.ui.components.ExpressiveNavItem
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.AppLanguageManager
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.screens.BibleScreen
import com.example.ui.screens.DiscussionsScreen
import com.example.ui.screens.PedomanHarianScreen
import com.example.ui.screens.ProfileAdminScreen
import com.example.ui.theme.BuletinSibTheme
import com.example.ui.theme.ExpressiveMotion
import com.example.viewmodel.BulletinViewModel
import com.example.viewmodel.GeminiAssistantViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PendingDriveAction {
    APK_BACKUP,
    ACTIVE_USERS_REPORT,
    BIBLE_BACKUP,
    BIBLE_RESTORE,
    BIBLE_TRANSLATION_UPLOAD
}

private enum class BulletinTab(
    val route: String,
    val labelMs: String,
    val labelEn: String,
    val selectedIcon: ImageVector? = null,
    val unselectedIcon: ImageVector? = null,
    @DrawableRes val selectedDrawableRes: Int? = null,
    @DrawableRes val unselectedDrawableRes: Int? = null
) {
    BIBLE(
        route = "bible",
        labelMs = "Alkitab",
        labelEn = "Bible",
        selectedDrawableRes = R.drawable.ic_tab_cross_filled,
        unselectedDrawableRes = R.drawable.ic_tab_cross_outlined
    ),
    PEDOMAN("pedoman", "Pedoman", "Pedoman", Icons.Filled.MenuBook, Icons.Outlined.MenuBook),
    DISCUSSIONS("discussions", "Perbincangan", "Discussions", Icons.Filled.Forum, Icons.Outlined.Forum),
    ACCOUNT("account", "Akaun", "Account", Icons.Filled.Person, Icons.Outlined.Person);

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.EN) labelEn else labelMs
}

@Composable
private fun BulletinTabIcon(
    tab: BulletinTab,
    selected: Boolean,
    contentDescription: String
) {
    val drawableRes = if (selected) tab.selectedDrawableRes else tab.unselectedDrawableRes
    if (drawableRes != null) {
        Icon(
            painter = painterResource(id = drawableRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(24.dp)
        )
    } else {
        val vector = if (selected) tab.selectedIcon else tab.unselectedIcon
        if (vector != null) {
            Icon(
                imageVector = vector,
                contentDescription = contentDescription
            )
        }
    }
}

class MainActivity : ComponentActivity() {
    private val firstFramesRendered = CompletableDeferred<Unit>()
    private val prewarmedFirestore = CompletableDeferred<FirebaseFirestore?>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyEdgeToEdgeTheme()

        AppLanguageManager.init(this)
        val appCtx = applicationContext
        val launchIntentCopy = intent?.let { Intent(it) }
        lifecycleScope.launch(Dispatchers.IO) {
            // Let the first Compose frames commit cleanly so WindowManager SurfaceSyncGroup (#2/#3)
            // never stalls behind synchronous AppCheck/Firestore/WorkManager initialization.
            firstFramesRendered.await()
            runCatching { configureAppCheck(appCtx, launchIntentCopy) }
            runCatching {
                val databaseId = appCtx.getString(R.string.firestore_database_id)
                FirebaseFirestore.getInstance(databaseId)
            }.onSuccess { db ->
                prewarmedFirestore.complete(db)
            }.onFailure {
                prewarmedFirestore.complete(null)
            }
            // Warm up SharedPreferences on background IO thread so subsequent reads are instant memory hits
            runCatching {
                val uid = Firebase.auth.currentUser?.uid
                com.example.ui.screens.NewsReaderPreferences.getFontScale(appCtx)
                com.example.data.PedomanHarianCache.warmUp(appCtx)
                com.example.data.BibleVerseRepository.ensureTranslationLoaded(appCtx)
                com.example.notifications.PedomanDailyScheduler.ensureScheduled(appCtx)
            }
            // If past 6:00 AM GMT+8 (Kuching) cycle and today's devotional isn't fresh yet, pre-fetch silently
            launch(Dispatchers.IO) {
                runCatching {
                    val todayKey = com.example.data.PedomanKuchingClock.todayDateKey()
                    if (com.example.data.PedomanHarianCache.needsRefreshForDate(appCtx, todayKey)) {
                        com.example.data.PedomanHarianRepository.fetchDevotional(
                            context = appCtx,
                            dateKey = todayKey,
                            lang = AppLanguageManager.current(),
                            forceRefresh = false
                        )
                    }
                }
            }
        }

        setContent {
            val currentLanguage by AppLanguageManager.language.collectAsStateWithLifecycle()

            CompositionLocalProvider(LocalAppLanguage provides currentLanguage) {
                BuletinSibTheme(
                    darkTheme = isSystemInDarkTheme()
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AppContent(
                            onFirstFramesRendered = { firstFramesRendered.complete(Unit) },
                            awaitPrewarmedFirestore = { prewarmedFirestore.await() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")) {
            val appCtx = applicationContext
            lifecycleScope.launch(Dispatchers.IO) {
                configureAppCheck(appCtx, intent)
            }
        }
    }

    private fun applyEdgeToEdgeTheme() {
        val barStyle = SystemBarStyle.auto(
            android.graphics.Color.TRANSPARENT,
            android.graphics.Color.TRANSPARENT
        )
        enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle
        )
    }
}

@Composable
fun AppContent(
    onFirstFramesRendered: () -> Unit = {},
    awaitPrewarmedFirestore: suspend () -> FirebaseFirestore? = { null }
) {
    var isBackendReady by remember { mutableStateOf(false) }
    var warmedDb by remember { mutableStateOf<FirebaseFirestore?>(null) }
    var currentUser by remember { mutableStateOf<FirebaseUser?>(null) }
    var initialTab by rememberSaveable { mutableStateOf(BulletinTab.BIBLE) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        onFirstFramesRendered()
        val db = awaitPrewarmedFirestore()
        val initialUser = withContext(Dispatchers.IO) {
            runCatching { Firebase.auth.currentUser }.getOrNull()
        }
        warmedDb = db
        currentUser = initialUser
        isBackendReady = true
    }

    DisposableEffect(isBackendReady) {
        if (!isBackendReady) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            Firebase.auth.addAuthStateListener(listener)
            onDispose { Firebase.auth.removeAuthStateListener(listener) }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (!isBackendReady) {
            InstantStartupBibleShell(
                selectedTab = initialTab,
                onSelectTab = { initialTab = it }
            )
        } else {
            val user = currentUser
            // Key by uid (or guest session key) so account switches cleanly tear down & recreate ViewModel/listeners
            val sessionKey = user?.uid ?: "guest_readonly_session"
            key(sessionKey) {
                BuletinMainShell(
                    currentUser = user,
                    sessionKey = sessionKey,
                    prewarmedDb = warmedDb,
                    initialTab = initialTab,
                    onGoogleSignInSuccess = {
                        currentUser = Firebase.auth.currentUser
                    },
                    onSignedOut = {
                        currentUser = null
                    }
                )
            }
        }
    }
}

@Composable
private fun InstantStartupBibleShell(
    selectedTab: BulletinTab,
    onSelectTab: (BulletinTab) -> Unit
) {
    val appLang = LocalAppLanguage.current
    val startupTabs = remember { BulletinTab.entries }
    val navItems = remember(startupTabs, appLang) {
        startupTabs.map { tab ->
            ExpressiveNavItem(
                id = tab,
                route = tab.route,
                label = tab.label(appLang),
                badgeCount = 0,
                icon = { selected, contentDesc ->
                    BulletinTabIcon(
                        tab = tab,
                        selected = selected,
                        contentDescription = contentDesc
                    )
                }
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useNavRail) {
                    ExpressiveFloatingNavBar(
                        items = navItems,
                        selectedId = selectedTab,
                        onSelect = onSelectTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                if (useNavRail) {
                    ExpressiveFloatingNavRail(
                        items = navItems,
                        selectedId = selectedTab,
                        appName = stringResource(R.string.app_name),
                        onSelect = onSelectTab
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    BibleScreen()
                }
            }
        }
    }
}

@Composable
private fun BuletinMainShell(
    currentUser: FirebaseUser?,
    sessionKey: String,
    prewarmedDb: FirebaseFirestore?,
    initialTab: BulletinTab,
    onGoogleSignInSuccess: () -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val credentialManagerLazy = remember(context) { lazy { CredentialManager.create(context) } }

    val viewModel: BulletinViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = prewarmedDb ?: FirebaseFirestore.getInstance(
                    app.getString(R.string.firestore_database_id)
                )
                BulletinViewModel(
                    repository = BulletinRepository(db),
                    currentUserId = currentUser?.uid,
                    userEmail = currentUser?.email,
                    userDisplayName = currentUser?.displayName,
                    emailVerified = currentUser?.isEmailVerified ?: false,
                    appContext = app.applicationContext
                )
            }
        }
    )
    val geminiViewModel: GeminiAssistantViewModel = viewModel(key = "gemini_$sessionKey")
    val discussionAiState by geminiViewModel.discussionAiState.collectAsStateWithLifecycle()
    val pedomanAiState by geminiViewModel.pedomanAiState.collectAsStateWithLifecycle()
    val documentAiState by geminiViewModel.documentAiState.collectAsStateWithLifecycle()
    val bibleVerseAiState by geminiViewModel.bibleVerseAiState.collectAsStateWithLifecycle()

    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val adminMembers by viewModel.adminMembers.collectAsStateWithLifecycle()
    val appVersionConfig by viewModel.appVersionConfig.collectAsStateWithLifecycle()
    val webAppConfig by viewModel.webAppConfig.collectAsStateWithLifecycle()
    val activeUsersCheckState by viewModel.activeUsersCheckState.collectAsStateWithLifecycle()
    val discussionsState by viewModel.discussionsState.collectAsStateWithLifecycle()
    val discussionSearchQuery by viewModel.discussionSearchQuery.collectAsStateWithLifecycle()
    val discussionReplyCounts by viewModel.discussionReplyCounts.collectAsStateWithLifecycle()
    val activeDiscussionReplies by viewModel.activeDiscussionReplies.collectAsStateWithLifecycle()
    val likedDiscussionPostIds by viewModel.likedDiscussionPostIds.collectAsStateWithLifecycle()
    val likedDiscussionReplyKeys by viewModel.likedDiscussionReplyKeys.collectAsStateWithLifecycle()
    val isPostingDiscussionReply by viewModel.isPostingDiscussionReply.collectAsStateWithLifecycle()
    val bibleBookmarks by viewModel.bibleBookmarks.collectAsStateWithLifecycle()
    val bibleHighlights by viewModel.bibleHighlights.collectAsStateWithLifecycle()
    val bibleNotes by viewModel.bibleNotes.collectAsStateWithLifecycle()
    val isBibleCloudSynced by viewModel.isBibleCloudSynced.collectAsStateWithLifecycle()
    val customBibleTranslations by viewModel.customBibleTranslations.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(initialTab) }
    var isBibleFullscreen by rememberSaveable { mutableStateOf(false) }
    var bibleStudyBarState by remember { mutableStateOf<BibleBottomStudyBarState?>(null) }
    var lastBibleStudyBarState by remember { mutableStateOf<BibleBottomStudyBarState?>(null) }
    val activeBibleFullscreen = isBibleFullscreen && currentTab == BulletinTab.BIBLE
    val view = LocalView.current
    val isGuest = currentUser == null
    val visibleTabs = remember { BulletinTab.entries }
    var focusedDiscussionId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(bibleStudyBarState) {
        if (bibleStudyBarState != null) {
            lastBibleStudyBarState = bibleStudyBarState
        }
    }

    LaunchedEffect(currentTab) {
        if (currentTab != BulletinTab.BIBLE) {
            if (isBibleFullscreen) {
                isBibleFullscreen = false
            }
            bibleStudyBarState = null
        }
    }

    DisposableEffect(activeBibleFullscreen, view) {
        val window = ApkDriveBackupManager.findActivity(view.context)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (activeBibleFullscreen) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            val disposeWindow = ApkDriveBackupManager.findActivity(view.context)?.window
            disposeWindow?.let {
                WindowCompat.getInsetsController(it, view)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Drive Backup, Bible Translation Upload & Active Users Modal States
    var apkBackupState by remember { mutableStateOf<ApkDriveBackupState>(ApkDriveBackupState.Idle) }
    var activeUsersDriveSyncState by remember { mutableStateOf<ActiveUsersDriveSyncState>(ActiveUsersDriveSyncState.Idle) }
    var bibleDriveBackupState by remember { mutableStateOf<BibleDriveBackupState>(BibleDriveBackupState.Idle) }
    var bibleDriveRestoreState by remember { mutableStateOf<BibleDriveRestoreState>(BibleDriveRestoreState.Idle) }
    var adminBibleUploadState by remember { mutableStateOf<AdminBibleUploadState>(AdminBibleUploadState.Idle) }
    var pendingBibleUploadMeta by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var pendingBibleUploadReady by remember { mutableStateOf<AdminBibleUploadState.Ready?>(null) }
    var pendingDriveAction by remember { mutableStateOf(PendingDriveAction.APK_BACKUP) }
    var pendingDriveReportSummary by remember { mutableStateOf<ActiveUsersSummary?>(null) }
    var dismissedUpdateVersionCode by rememberSaveable { mutableStateOf(0) }
    var forceShowUpdateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(context) {
        withContext(Dispatchers.IO) {
            CustomBibleTranslationManager.ensureLoaded(context.applicationContext ?: context)
        }
    }

    // Keep returning Google-signed-in users marked as active
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, currentUser?.uid) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.touchActiveSession()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isAdmin, currentTab) {
        if (isAdmin && currentTab == BulletinTab.ACCOUNT && activeUsersCheckState is ActiveUsersCheckState.Idle) {
            viewModel.checkActiveUsers()
        }
    }

    fun startApkDriveUploadWithToken(accessToken: String) {
        if (!isApkBackupAvailableForSession(
                isGuest = currentUser == null,
                uid = currentUser?.uid,
                email = currentUser?.email
            )
        ) {
            val deniedMsg = AppLanguageManager.tr(
                "Akses sandaran APK hanya dibenarkan untuk mod tetamu atau akaun $APK_BACKUP_ALLOWED_EMAIL.",
                "APK backup is restricted to Guest Mode or $APK_BACKUP_ALLOWED_EMAIL."
            )
            apkBackupState = ApkDriveBackupState.Error(deniedMsg)
            viewModel.showSnackbar(deniedMsg)
            return
        }

        val apkRes = ApkDriveBackupManager.resolveInstalledApkInfo(context)
        val apkInfo = apkRes.getOrElse { err ->
            val errMsg = err.localizedMessage ?: AppLanguageManager.tr(
                "Gagal membaca fail APK.",
                "Failed to read APK file."
            )
            apkBackupState = ApkDriveBackupState.Error(errMsg)
            viewModel.showSnackbar(errMsg)
            return
        }

        scope.launch {
            apkBackupState = ApkDriveBackupState.Uploading(
                fileName = apkInfo.fileName,
                bytesUploaded = 0L,
                totalBytes = apkInfo.sizeBytes
            )
            val uploadRes = ApkDriveBackupManager.uploadApkToGoogleDrive(
                accessToken = accessToken,
                apkInfo = apkInfo,
                onProgress = { uploaded, total ->
                    apkBackupState = ApkDriveBackupState.Uploading(
                        fileName = apkInfo.fileName,
                        bytesUploaded = uploaded,
                        totalBytes = total
                    )
                }
            )
            uploadRes.onSuccess { success ->
                apkBackupState = success
                viewModel.showSnackbar(
                    AppLanguageManager.tr(
                        "APK berjaya disandarkan ke Google Drive (${formatApkByteSize(success.sizeBytes)}).",
                        "APK backed up to Google Drive (${formatApkByteSize(success.sizeBytes)})."
                    )
                )
            }.onFailure { err ->
                if (err is DriveHttpException && err.errorInfo.shouldClearToken) {
                    ApkDriveBackupManager.clearCachedToken(context, accessToken)
                }
                val msg = err.localizedMessage ?: AppLanguageManager.tr(
                    "Gagal memuat naik APK ke Google Drive.",
                    "Failed to upload APK to Google Drive."
                )
                apkBackupState = ApkDriveBackupState.Error(msg)
                viewModel.showSnackbar(msg)
            }
        }
    }

    fun startActiveUsersDriveUploadWithToken(accessToken: String, summary: ActiveUsersSummary) {
        scope.launch {
            activeUsersDriveSyncState = ActiveUsersDriveSyncState.Uploading
            ActiveUsersDriveReporter.uploadReportToGoogleDrive(
                accessToken = accessToken,
                summary = summary
            ).onSuccess { success ->
                activeUsersDriveSyncState = success
                viewModel.showSnackbar(
                    AppLanguageManager.tr(
                        "Laporan pengguna aktif disimpan ke Google Drive (${success.totalUsers} pengguna).",
                        "Active users report saved to Google Drive (${success.totalUsers} users)."
                    )
                )
            }.onFailure { err ->
                if (err is DriveHttpException && err.errorInfo.shouldClearToken) {
                    ApkDriveBackupManager.clearCachedToken(context, accessToken)
                }
                val msg = err.localizedMessage ?: AppLanguageManager.tr(
                    "Gagal menyimpan laporan pengguna aktif ke Google Drive.",
                    "Failed to save active users report to Google Drive."
                )
                activeUsersDriveSyncState = ActiveUsersDriveSyncState.Error(msg)
                viewModel.showSnackbar(msg)
            }
        }
    }

    fun startBibleDriveBackupWithToken(accessToken: String) {
        scope.launch {
            bibleDriveBackupState = BibleDriveBackupState.Uploading
            BibleDriveBackupManager.uploadBackupToGoogleDrive(
                accessToken = accessToken,
                bookmarks = bibleBookmarks,
                highlights = bibleHighlights,
                notes = bibleNotes,
                accountEmail = currentUser?.email
            ).onSuccess { success ->
                bibleDriveBackupState = success
                viewModel.showSnackbar(
                    AppLanguageManager.tr(
                        "Sandaran Alkitab disimpan ke Google Drive (${success.bookmarkCount} penanda, ${success.highlightCount} sorotan, ${success.noteCount} nota).",
                        "Bible backup saved to Google Drive (${success.bookmarkCount} bookmarks, ${success.highlightCount} highlights, ${success.noteCount} notes)."
                    )
                )
            }.onFailure { err ->
                if (err is DriveHttpException && err.errorInfo.shouldClearToken) {
                    ApkDriveBackupManager.clearCachedToken(context, accessToken)
                }
                val msg = err.localizedMessage ?: AppLanguageManager.tr(
                    "Gagal menyandar penanda, sorotan & nota Alkitab ke Google Drive.",
                    "Failed to back up Bible bookmarks, highlights & notes to Google Drive."
                )
                bibleDriveBackupState = BibleDriveBackupState.Error(msg)
                viewModel.showSnackbar(msg)
            }
        }
    }

    fun startBibleDriveRestoreWithToken(accessToken: String) {
        scope.launch {
            bibleDriveRestoreState = BibleDriveRestoreState.Restoring
            BibleDriveBackupManager.restoreBackupFromGoogleDrive(
                accessToken = accessToken,
                accountEmail = currentUser?.email
            )
                .onSuccess { payload ->
                    val (totalBookmarks, totalHighlights, totalNotes) = viewModel.applyRestoredBibleData(
                        restoredBookmarks = payload.bookmarks,
                        restoredHighlights = payload.highlights,
                        restoredNotes = payload.notes
                    )
                    bibleDriveRestoreState = BibleDriveRestoreState.Success(
                        bookmarkCount = totalBookmarks,
                        highlightCount = totalHighlights,
                        noteCount = totalNotes,
                        restoredAtMillis = System.currentTimeMillis()
                    )
                    viewModel.showSnackbar(
                        AppLanguageManager.tr(
                            "Dipulihkan dari Google Drive: $totalBookmarks penanda, $totalHighlights sorotan, $totalNotes nota.",
                            "Restored from Google Drive: $totalBookmarks bookmarks, $totalHighlights highlights, $totalNotes notes."
                        )
                    )
                }.onFailure { err ->
                    if (err is DriveHttpException && err.errorInfo.shouldClearToken) {
                        ApkDriveBackupManager.clearCachedToken(context, accessToken)
                    }
                    val msg = err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal memulihkan sandaran Alkitab daripada Google Drive.",
                        "Failed to restore Bible backup from Google Drive."
                    )
                    bibleDriveRestoreState = BibleDriveRestoreState.Error(msg)
                    viewModel.showSnackbar(msg)
                }
        }
    }

    fun startBibleTranslationUploadWithToken(accessToken: String) {
        val ready = pendingBibleUploadReady
        val meta = pendingBibleUploadMeta
        val signedInUser = currentUser
        if (ready == null || meta == null || signedInUser == null || !isAdmin) {
            adminBibleUploadState = AdminBibleUploadState.Idle
            return
        }
        val (code, displayName, languageLabel) = meta
        val parsed = ready.parsedData
        scope.launch {
            adminBibleUploadState = AdminBibleUploadState.Uploading(0L, ready.fileSizeBytes)
            val uploadRes = CustomBibleTranslationManager.uploadTranslationToDrive(
                accessToken = accessToken,
                file = ready.tempFile,
                code = code,
                displayName = displayName,
                format = parsed.format,
                originalFileName = ready.originalFileName,
                onProgress = { uploaded, total ->
                    adminBibleUploadState = AdminBibleUploadState.Uploading(uploaded, total)
                }
            )
            uploadRes.onSuccess { (fileId, downloadUrl) ->
                adminBibleUploadState = AdminBibleUploadState.SavingCatalog
                val uploaderName = userProfile?.displayName?.takeIf { it.isNotBlank() }
                    ?: signedInUser.displayName?.takeIf { it.isNotBlank() }
                    ?: "Admin"
                val catalogItem = CustomBibleTranslation(
                    id = code,
                    code = code,
                    displayName = displayName,
                    languageLabel = languageLabel,
                    fileFormat = parsed.format.label,
                    fileName = ready.originalFileName,
                    fileSizeBytes = ready.fileSizeBytes.coerceAtLeast(1L),
                    driveFileId = fileId,
                    downloadUrl = downloadUrl,
                    bookCount = parsed.bookCount,
                    chapterCount = parsed.chapterCount,
                    uploadedBy = signedInUser.uid,
                    uploaderName = uploaderName
                )
                viewModel.saveCustomBibleTranslation(catalogItem) { saveRes ->
                    saveRes.onSuccess {
                        scope.launch {
                            CustomBibleTranslationManager.installParsedBible(
                                context = context.applicationContext ?: context,
                                meta = catalogItem,
                                parsed = parsed
                            )
                            runCatching { ready.tempFile.delete() }
                            pendingBibleUploadReady = null
                            pendingBibleUploadMeta = null
                            adminBibleUploadState = AdminBibleUploadState.Success(catalogItem)
                            viewModel.showSnackbar(
                                AppLanguageManager.tr(
                                    "Terjemahan ${catalogItem.displayName} (${catalogItem.cleanCode}) berjaya diterbitkan!",
                                    "Translation ${catalogItem.displayName} (${catalogItem.cleanCode}) published!"
                                )
                            )
                        }
                    }.onFailure { err ->
                        val msg = err.localizedMessage ?: AppLanguageManager.tr(
                            "Gagal menerbitkan katalog terjemahan.",
                            "Failed to publish translation catalog entry."
                        )
                        adminBibleUploadState = AdminBibleUploadState.Error(msg)
                        viewModel.showSnackbar(msg)
                    }
                }
            }.onFailure { err ->
                if (err is DriveHttpException && err.errorInfo.shouldClearToken) {
                    ApkDriveBackupManager.clearCachedToken(context, accessToken)
                }
                val msg = err.localizedMessage ?: AppLanguageManager.tr(
                    "Gagal memuat naik fail Alkitab ke Google Drive.",
                    "Failed to upload Bible file to Google Drive."
                )
                adminBibleUploadState = AdminBibleUploadState.Error(msg)
                viewModel.showSnackbar(msg)
            }
        }
    }

    fun handlePickBibleTranslationFile(uri: Uri) {
        if (!isAdmin || currentUser == null) return
        scope.launch {
            adminBibleUploadState = AdminBibleUploadState.Parsing
            val copyRes = withContext(Dispatchers.IO) {
                CustomBibleTranslationManager.copyUriToTempFile(context, uri)
            }
            copyRes.onSuccess { (tempFile, originalName) ->
                val parseRes = withContext(Dispatchers.IO) {
                    BibleFileParser.parseFile(context, tempFile, originalName)
                }
                parseRes.onSuccess { parsed ->
                    val ready = AdminBibleUploadState.Ready(
                        tempFile = tempFile,
                        originalFileName = originalName,
                        fileSizeBytes = tempFile.length(),
                        parsedData = parsed
                    )
                    pendingBibleUploadReady = ready
                    adminBibleUploadState = ready
                }.onFailure { err ->
                    runCatching { tempFile.delete() }
                    val msg = err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal membaca fail Alkitab.",
                        "Failed to parse Bible file."
                    )
                    adminBibleUploadState = AdminBibleUploadState.Error(msg)
                    viewModel.showSnackbar(msg)
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: AppLanguageManager.tr(
                    "Fail tidak disokong atau gagal dibuka.",
                    "Unsupported file or unable to open."
                )
                adminBibleUploadState = AdminBibleUploadState.Error(msg)
                viewModel.showSnackbar(msg)
            }
        }
    }

    fun handleCancelBibleUpload() {
        pendingBibleUploadReady?.tempFile?.let { runCatching { it.delete() } }
        pendingBibleUploadReady = null
        pendingBibleUploadMeta = null
        adminBibleUploadState = AdminBibleUploadState.Idle
    }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val action = pendingDriveAction
        val data = activityResult.data
        if (activityResult.resultCode != Activity.RESULT_OK || data == null) {
            when (action) {
                PendingDriveAction.ACTIVE_USERS_REPORT -> activeUsersDriveSyncState = ActiveUsersDriveSyncState.Idle
                PendingDriveAction.BIBLE_BACKUP -> bibleDriveBackupState = BibleDriveBackupState.Idle
                PendingDriveAction.BIBLE_RESTORE -> bibleDriveRestoreState = BibleDriveRestoreState.Idle
                PendingDriveAction.APK_BACKUP -> apkBackupState = ApkDriveBackupState.Idle
                PendingDriveAction.BIBLE_TRANSLATION_UPLOAD -> {
                    adminBibleUploadState = pendingBibleUploadReady ?: AdminBibleUploadState.Idle
                }
            }
            viewModel.showSnackbar(
                AppLanguageManager.tr(
                    "Kebenaran Google Drive dibatalkan.",
                    "Google Drive authorization cancelled."
                )
            )
            return@rememberLauncherForActivityResult
        }
        try {
            val authResult = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            ApkDriveBackupManager.extractTokenIfScopeGranted(authResult)
                .onSuccess { token ->
                    when (action) {
                        PendingDriveAction.ACTIVE_USERS_REPORT -> {
                            val summary = pendingDriveReportSummary
                            if (summary != null) {
                                startActiveUsersDriveUploadWithToken(token, summary)
                            } else {
                                activeUsersDriveSyncState = ActiveUsersDriveSyncState.Idle
                            }
                        }
                        PendingDriveAction.BIBLE_BACKUP -> startBibleDriveBackupWithToken(token)
                        PendingDriveAction.BIBLE_RESTORE -> startBibleDriveRestoreWithToken(token)
                        PendingDriveAction.APK_BACKUP -> startApkDriveUploadWithToken(token)
                        PendingDriveAction.BIBLE_TRANSLATION_UPLOAD -> startBibleTranslationUploadWithToken(token)
                    }
                }
                .onFailure { err ->
                    val badToken = authResult.accessToken
                    if (!badToken.isNullOrBlank()) {
                        ApkDriveBackupManager.clearCachedTokenAsync(context, badToken)
                    }
                    val msg = err.localizedMessage ?: AppLanguageManager.tr(
                        "Kebenaran Google Drive tidak diberikan.",
                        "Google Drive permission was not granted."
                    )
                    when (action) {
                        PendingDriveAction.ACTIVE_USERS_REPORT -> activeUsersDriveSyncState = ActiveUsersDriveSyncState.Error(msg)
                        PendingDriveAction.BIBLE_BACKUP -> bibleDriveBackupState = BibleDriveBackupState.Error(msg)
                        PendingDriveAction.BIBLE_RESTORE -> bibleDriveRestoreState = BibleDriveRestoreState.Error(msg)
                        PendingDriveAction.APK_BACKUP -> apkBackupState = ApkDriveBackupState.Error(msg)
                        PendingDriveAction.BIBLE_TRANSLATION_UPLOAD -> adminBibleUploadState = AdminBibleUploadState.Error(msg)
                    }
                    viewModel.showSnackbar(msg)
                }
        } catch (err: ApiException) {
            val msg = err.localizedMessage ?: AppLanguageManager.tr(
                "Pengesahan Google Drive gagal (${err.statusCode}).",
                "Google Drive authorization failed (${err.statusCode})."
            )
            when (action) {
                PendingDriveAction.ACTIVE_USERS_REPORT -> activeUsersDriveSyncState = ActiveUsersDriveSyncState.Error(msg)
                PendingDriveAction.BIBLE_BACKUP -> bibleDriveBackupState = BibleDriveBackupState.Error(msg)
                PendingDriveAction.BIBLE_RESTORE -> bibleDriveRestoreState = BibleDriveRestoreState.Error(msg)
                PendingDriveAction.APK_BACKUP -> apkBackupState = ApkDriveBackupState.Error(msg)
                PendingDriveAction.BIBLE_TRANSLATION_UPLOAD -> adminBibleUploadState = AdminBibleUploadState.Error(msg)
            }
            viewModel.showSnackbar(msg)
        }
    }

    fun triggerBibleTranslationUpload(code: String, displayName: String, languageLabel: String) {
        if (!isAdmin || currentUser == null) return
        if (pendingBibleUploadReady == null) return
        val activity = ApkDriveBackupManager.findActivity(context)
        if (activity == null) {
            val msg = AppLanguageManager.tr(
                "Tidak dapat memulakan kebenaran Google Drive daripada konteks semasa.",
                "Unable to start Google Drive authorization from the current context."
            )
            adminBibleUploadState = AdminBibleUploadState.Error(msg)
            viewModel.showSnackbar(msg)
            return
        }
        pendingBibleUploadMeta = Triple(code, displayName, languageLabel)
        pendingDriveAction = PendingDriveAction.BIBLE_TRANSLATION_UPLOAD
        adminBibleUploadState = AdminBibleUploadState.Authorizing
        ApkDriveBackupManager.requestDriveAuthorization(
            activity = activity,
            accountEmail = currentUser.email,
            onAuthorized = { token -> startBibleTranslationUploadWithToken(token) },
            onResolutionRequired = { pendingIntent ->
                driveAuthLauncher.launch(
                    IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                )
            },
            onError = { msg ->
                adminBibleUploadState = AdminBibleUploadState.Error(msg)
                viewModel.showSnackbar(msg)
            }
        )
    }

    fun handleDownloadCustomTranslation(item: CustomBibleTranslation) {
        scope.launch {
            val res = CustomBibleTranslationManager.downloadAndInstallTranslation(
                context = context.applicationContext ?: context,
                translation = item
            )
            res.onSuccess { installed ->
                CustomBibleTranslationManager.setActiveCustomTranslation(context, installed.cleanCode)
                viewModel.showSnackbar(
                    AppLanguageManager.tr(
                        "${installed.displayName} (${installed.cleanCode}) dimuat turun dan sedia dibaca luar talian!",
                        "${installed.displayName} (${installed.cleanCode}) downloaded and ready offline!"
                    )
                )
            }.onFailure { err ->
                viewModel.showSnackbar(
                    err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal memuat turun ${item.cleanCode}.",
                        "Failed to download ${item.cleanCode}."
                    )
                )
            }
        }
    }

    fun triggerApkDriveBackup() {
        if (apkBackupState is ApkDriveBackupState.Authorizing || apkBackupState is ApkDriveBackupState.Uploading) {
            return
        }
        if (!isApkBackupAvailableForSession(
                isGuest = currentUser == null,
                uid = currentUser?.uid,
                email = currentUser?.email
            )
        ) {
            val deniedMsg = AppLanguageManager.tr(
                "Akses sandaran APK hanya dibenarkan untuk mod tetamu atau akaun $APK_BACKUP_ALLOWED_EMAIL.",
                "APK backup is restricted to Guest Mode or $APK_BACKUP_ALLOWED_EMAIL."
            )
            apkBackupState = ApkDriveBackupState.Error(deniedMsg)
            viewModel.showSnackbar(deniedMsg)
            return
        }
        val activity = ApkDriveBackupManager.findActivity(context)
        if (activity == null) {
            val msg = AppLanguageManager.tr(
                "Tidak dapat memulakan kebenaran Google Drive daripada konteks semasa.",
                "Unable to start Google Drive authorization from the current context."
            )
            apkBackupState = ApkDriveBackupState.Error(msg)
            viewModel.showSnackbar(msg)
            return
        }
        pendingDriveAction = PendingDriveAction.APK_BACKUP
        apkBackupState = ApkDriveBackupState.Authorizing
        ApkDriveBackupManager.requestDriveAuthorization(
            activity = activity,
            accountEmail = currentUser?.email,
            onAuthorized = { token -> startApkDriveUploadWithToken(token) },
            onResolutionRequired = { pendingIntent ->
                driveAuthLauncher.launch(
                    IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                )
            },
            onError = { msg ->
                apkBackupState = ApkDriveBackupState.Error(msg)
                viewModel.showSnackbar(msg)
            }
        )
    }

    fun triggerActiveUsersDriveSync(summary: ActiveUsersSummary) {
        if (activeUsersDriveSyncState is ActiveUsersDriveSyncState.Authorizing ||
            activeUsersDriveSyncState is ActiveUsersDriveSyncState.Uploading
        ) {
            return
        }
        if (!isAdmin || currentUser == null) {
            return
        }
        val activity = ApkDriveBackupManager.findActivity(context)
        if (activity == null) {
            val msg = AppLanguageManager.tr(
                "Tidak dapat memulakan kebenaran Google Drive daripada konteks semasa.",
                "Unable to start Google Drive authorization from the current context."
            )
            activeUsersDriveSyncState = ActiveUsersDriveSyncState.Error(msg)
            viewModel.showSnackbar(msg)
            return
        }
        pendingDriveAction = PendingDriveAction.ACTIVE_USERS_REPORT
        pendingDriveReportSummary = summary
        activeUsersDriveSyncState = ActiveUsersDriveSyncState.Authorizing
        ApkDriveBackupManager.requestDriveAuthorization(
            activity = activity,
            accountEmail = currentUser.email,
            onAuthorized = { token -> startActiveUsersDriveUploadWithToken(token, summary) },
            onResolutionRequired = { pendingIntent ->
                driveAuthLauncher.launch(
                    IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                )
            },
            onError = { msg ->
                activeUsersDriveSyncState = ActiveUsersDriveSyncState.Error(msg)
                viewModel.showSnackbar(msg)
            }
        )
    }

    fun triggerBibleDriveBackup() {
        if (bibleDriveBackupState is BibleDriveBackupState.Authorizing ||
            bibleDriveBackupState is BibleDriveBackupState.Uploading ||
            bibleDriveRestoreState is BibleDriveRestoreState.Authorizing ||
            bibleDriveRestoreState is BibleDriveRestoreState.Restoring
        ) {
            return
        }
        val signedInUser = currentUser ?: return
        val activity = ApkDriveBackupManager.findActivity(context)
        if (activity == null) {
            val msg = AppLanguageManager.tr(
                "Tidak dapat memulakan kebenaran Google Drive daripada konteks semasa.",
                "Unable to start Google Drive authorization from the current context."
            )
            bibleDriveBackupState = BibleDriveBackupState.Error(msg)
            viewModel.showSnackbar(msg)
            return
        }
        pendingDriveAction = PendingDriveAction.BIBLE_BACKUP
        bibleDriveBackupState = BibleDriveBackupState.Authorizing
        ApkDriveBackupManager.requestDriveAuthorization(
            activity = activity,
            accountEmail = signedInUser.email,
            onAuthorized = { token -> startBibleDriveBackupWithToken(token) },
            onResolutionRequired = { pendingIntent ->
                driveAuthLauncher.launch(
                    IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                )
            },
            onError = { msg ->
                bibleDriveBackupState = BibleDriveBackupState.Error(msg)
                viewModel.showSnackbar(msg)
            }
        )
    }

    fun triggerBibleDriveRestore() {
        if (bibleDriveBackupState is BibleDriveBackupState.Authorizing ||
            bibleDriveBackupState is BibleDriveBackupState.Uploading ||
            bibleDriveRestoreState is BibleDriveRestoreState.Authorizing ||
            bibleDriveRestoreState is BibleDriveRestoreState.Restoring
        ) {
            return
        }
        val signedInUser = currentUser ?: return
        val activity = ApkDriveBackupManager.findActivity(context)
        if (activity == null) {
            val msg = AppLanguageManager.tr(
                "Tidak dapat memulakan kebenaran Google Drive daripada konteks semasa.",
                "Unable to start Google Drive authorization from the current context."
            )
            bibleDriveRestoreState = BibleDriveRestoreState.Error(msg)
            viewModel.showSnackbar(msg)
            return
        }
        pendingDriveAction = PendingDriveAction.BIBLE_RESTORE
        bibleDriveRestoreState = BibleDriveRestoreState.Authorizing
        ApkDriveBackupManager.requestDriveAuthorization(
            activity = activity,
            accountEmail = signedInUser.email,
            onAuthorized = { token -> startBibleDriveRestoreWithToken(token) },
            onResolutionRequired = { pendingIntent ->
                driveAuthLauncher.launch(
                    IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                )
            },
            onError = { msg ->
                bibleDriveRestoreState = BibleDriveRestoreState.Error(msg)
                viewModel.showSnackbar(msg)
            }
        )
    }

    fun openDriveBackupLink(driveUrl: String) {
        if (driveUrl.startsWith("https://", ignoreCase = true)) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(driveUrl))
                )
            }.onFailure {
                viewModel.showSnackbar(
                    AppLanguageManager.tr(
                        "Tiada pelayar ditemui untuk membuka pautan Google Drive.",
                        "No browser found to open the Google Drive link."
                    )
                )
            }
        }
    }

    fun copyDriveBackupLink(driveUrl: String) {
        clipboard.setText(AnnotatedString(driveUrl))
        viewModel.showSnackbar(
            AppLanguageManager.tr(
                "Pautan APK Google Drive disalin ke papan klip.",
                "Google Drive APK link copied to clipboard."
            )
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val appLang = LocalAppLanguage.current
    val navItems = remember(visibleTabs, appLang) {
        visibleTabs.map { tab ->
            ExpressiveNavItem(
                id = tab,
                route = tab.route,
                label = tab.label(appLang),
                badgeCount = 0,
                icon = { selected, contentDesc ->
                    BulletinTabIcon(
                        tab = tab,
                        selected = selected,
                        contentDescription = contentDesc
                    )
                }
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp
        val isExpandedScreen = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = if (activeBibleFullscreen) {
                WindowInsets(0, 0, 0, 0)
            } else {
                WindowInsets.safeDrawing.exclude(WindowInsets.ime)
            },
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail && !activeBibleFullscreen) {
                    Box(contentAlignment = Alignment.Center) {
                        ExpressiveFloatingNavBar(
                            items = navItems,
                            selectedId = currentTab,
                            onSelect = { tab ->
                                currentTab = tab
                            }
                        )
                        AnimatedVisibility(
                            visible = bibleStudyBarState != null && currentTab == BulletinTab.BIBLE,
                            enter = fadeIn(ExpressiveMotion.effectsDefault()) +
                                slideInVertically(ExpressiveMotion.spatialFast()) { it / 2 },
                            exit = fadeOut(tween(durationMillis = 140)) +
                                slideOutVertically(tween(durationMillis = 140)) { it / 2 }
                        ) {
                            val displayState = bibleStudyBarState ?: lastBibleStudyBarState
                            if (displayState != null) {
                                BibleBottomStudyOverlayBar(state = displayState)
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                if (useNavRail && !activeBibleFullscreen) {
                    ExpressiveFloatingNavRail(
                        items = navItems,
                        selectedId = currentTab,
                        appName = stringResource(R.string.app_name),
                        onSelect = { tab ->
                            currentTab = tab
                        }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .imePadding()
                ) {
                    SelectionContainer(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = {
                            (fadeIn(ExpressiveMotion.effectsDefault()) +
                                slideInVertically(ExpressiveMotion.spatialFast()) { it / 28 }) togetherWith
                                fadeOut(tween(durationMillis = 120))
                        },
                        label = "main_tab_transition",
                        modifier = Modifier.fillMaxSize()
                    ) { activeTab ->
                    when (activeTab) {
                        BulletinTab.BIBLE -> {
                            BibleScreen(
                                verseAiState = bibleVerseAiState,
                                syncedSavedVerses = if (!isGuest && (isBibleCloudSynced || bibleBookmarks.isNotEmpty())) bibleBookmarks else null,
                                syncedHighlights = if (!isGuest && (isBibleCloudSynced || bibleHighlights.isNotEmpty())) bibleHighlights else null,
                                syncedNotes = if (!isGuest && (isBibleCloudSynced || bibleNotes.isNotEmpty())) bibleNotes else null,
                                onSyncBookmarksChange = viewModel::syncBibleBookmarksChange,
                                onSyncHighlightsChange = viewModel::syncBibleHighlightsChange,
                                onSyncNotesChange = viewModel::syncBibleNotesChange,
                                onExplainVerse = geminiViewModel::explainBibleVerse,
                                onClearVerseAi = geminiViewModel::clearBibleVerseAiState,
                                onShowMessage = viewModel::showSnackbar,
                                customTranslations = customBibleTranslations,
                                isAdmin = isAdmin,
                                onDownloadCustomTranslation = ::handleDownloadCustomTranslation,
                                onAdminUploadBibleTranslationClick = if (isAdmin) {
                                    { currentTab = BulletinTab.ACCOUNT }
                                } else null,
                                isFullscreen = activeBibleFullscreen,
                                onSetFullscreen = { isBibleFullscreen = it },
                                onStudyBarStateChange = { bibleStudyBarState = it }
                            )
                        }

                        BulletinTab.PEDOMAN -> {
                            PedomanHarianScreen(
                                pedomanAiState = pedomanAiState,
                                onSummarizePedoman = geminiViewModel::summarizePedoman,
                                onClearPedomanAi = geminiViewModel::clearPedomanAiState,
                                onShowMessage = viewModel::showSnackbar
                            )
                        }

                        BulletinTab.DISCUSSIONS -> {
                            DiscussionsScreen(
                                discussionsState = discussionsState,
                                searchQuery = discussionSearchQuery,
                                replyCounts = discussionReplyCounts,
                                repliesState = activeDiscussionReplies,
                                likedPostIds = likedDiscussionPostIds,
                                likedReplyKeys = likedDiscussionReplyKeys,
                                isBusy = isBusy,
                                isPostingReply = isPostingDiscussionReply,
                                currentUserId = currentUser?.uid,
                                isGuest = isGuest,
                                isAdmin = isAdmin,
                                adminIds = remember(adminMembers, isAdmin, currentUser?.uid) {
                                    buildSet {
                                        adminMembers.forEach { add(it.id) }
                                        if (isAdmin && currentUser != null) add(currentUser.uid)
                                    }
                                },
                                isExpandedScreen = isExpandedScreen,
                                onSearchQueryChange = viewModel::setDiscussionSearchQuery,
                                onRefreshReplyCounts = viewModel::refreshDiscussionReplyCounts,
                                onObserveReplies = viewModel::observeRepliesForDiscussion,
                                onTogglePostLike = viewModel::toggleDiscussionPostLike,
                                onToggleReplyLike = viewModel::toggleDiscussionReplyLike,
                                onSaveDiscussion = viewModel::saveDiscussionPost,
                                onDeleteDiscussion = viewModel::deleteDiscussionPost,
                                onPostReply = viewModel::postDiscussionReply,
                                onUpdateReply = viewModel::updateDiscussionReply,
                                onDeleteReply = viewModel::deleteDiscussionReply,
                                onLoadFileBase64 = viewModel::loadDiscussionFileBase64,
                                onShowMessage = viewModel::showSnackbar,
                                discussionAiState = discussionAiState,
                                onSummarizeDiscussion = geminiViewModel::summarizeDiscussion,
                                onClearDiscussionAi = geminiViewModel::clearDiscussionAiState,
                                documentAiState = documentAiState,
                                onSummarizeDocument = geminiViewModel::summarizeDocument,
                                onClearDocumentAi = geminiViewModel::clearDocumentAiState,
                                focusedDiscussionId = focusedDiscussionId,
                                onConsumeFocusedDiscussion = { focusedDiscussionId = null }
                            )
                        }

                        BulletinTab.ACCOUNT -> {
                            ProfileAdminScreen(
                                isGuest = currentUser == null,
                                uid = currentUser?.uid,
                                email = currentUser?.email,
                                googleDisplayName = currentUser?.displayName,
                                userProfile = userProfile,
                                bookmarks = bookmarks,
                                appVersionConfig = appVersionConfig,
                                isBusy = isBusy,
                                isAdmin = isAdmin,
                                onSaveProfile = viewModel::saveProfile,
                                onUpdateProfilePhoto = viewModel::updateProfilePhoto,
                                onProfilePhotoError = viewModel::showSnackbar,
                                onOpenBookmark = { bm ->
                                    if (bm.itemType == "DISCUSSION") {
                                        focusedDiscussionId = bm.itemId
                                        currentTab = BulletinTab.DISCUSSIONS
                                    } else {
                                        currentTab = BulletinTab.BIBLE
                                    }
                                },
                                onRemoveBookmark = { bm, onDone ->
                                    viewModel.toggleBookmark(bm.itemId, bm.itemType, bm.title, onDone)
                                },
                                onOpenUpdateNotice = { forceShowUpdateDialog = true },
                                onUidCopied = {
                                    viewModel.showSnackbar(
                                        AppLanguageManager.tr(
                                            "UID pengguna disalin ke papan klip.",
                                            "User UID copied to clipboard."
                                        )
                                    )
                                },
                                onGoogleSignInSuccess = onGoogleSignInSuccess,
                                onSignOutClick = {
                                    signOutUser(
                                        credentialManager = credentialManagerLazy.value,
                                        scope = scope,
                                        onSignOutComplete = onSignedOut
                                    )
                                },
                                activeUsersCheckState = activeUsersCheckState,
                                activeUsersDriveSyncState = activeUsersDriveSyncState,
                                onCheckActiveUsers = { viewModel.checkActiveUsers() },
                                onSaveActiveUsersReportToDrive = ::triggerActiveUsersDriveSync,
                                apkBackupState = apkBackupState,
                                onBackupApkToDrive = { triggerApkDriveBackup() },
                                bibleBookmarkCount = bibleBookmarks.size,
                                bibleHighlightCount = bibleHighlights.size,
                                bibleNoteCount = bibleNotes.size,
                                isBibleCloudSynced = isBibleCloudSynced,
                                bibleDriveBackupState = bibleDriveBackupState,
                                bibleDriveRestoreState = bibleDriveRestoreState,
                                onBackupBibleToDrive = { triggerBibleDriveBackup() },
                                onRestoreBibleFromDrive = { triggerBibleDriveRestore() },
                                onOpenDriveBackupLink = ::openDriveBackupLink,
                                onCopyDriveBackupLink = ::copyDriveBackupLink,
                                adminBibleUploadState = adminBibleUploadState,
                                customBibleTranslations = customBibleTranslations,
                                onPickBibleTranslationFile = ::handlePickBibleTranslationFile,
                                onConfirmUploadBibleTranslation = ::triggerBibleTranslationUpload,
                                onCancelBibleUpload = ::handleCancelBibleUpload,
                                onDeleteCloudBibleTranslation = { item ->
                                    viewModel.deleteCustomBibleTranslation(item.cleanCode) { res ->
                                        res.onSuccess {
                                            viewModel.showSnackbar(
                                                AppLanguageManager.tr(
                                                    "Terjemahan ${item.cleanCode} dipadam daripada katalog.",
                                                    "Translation ${item.cleanCode} removed from catalog."
                                                )
                                            )
                                        }.onFailure { err ->
                                            viewModel.showSnackbar(
                                                err.localizedMessage ?: AppLanguageManager.tr(
                                                    "Gagal memadam terjemahan.",
                                                    "Failed to delete translation."
                                                )
                                            )
                                        }
                                    }
                                },
                                webAppConfig = webAppConfig,
                                onSaveWebAppUrl = viewModel::saveWebAppConfig,
                                onWebAppFeedback = viewModel::showSnackbar
                            )
                        }
                    }
                    }
                    }
                    if (useNavRail || activeBibleFullscreen) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = bibleStudyBarState != null && currentTab == BulletinTab.BIBLE,
                            enter = fadeIn(ExpressiveMotion.effectsDefault()) +
                                slideInVertically(ExpressiveMotion.spatialFast()) { it / 2 },
                            exit = fadeOut(tween(durationMillis = 140)) +
                                slideOutVertically(tween(durationMillis = 140)) { it / 2 },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) {
                            val displayState = bibleStudyBarState ?: lastBibleStudyBarState
                            if (displayState != null) {
                                BibleBottomStudyOverlayBar(state = displayState)
                            }
                        }
                    }
                }
            }
        }
    }

    val versionNotice = appVersionConfig
    val shouldShowUpdatePrompt =
        versionNotice != null &&
        versionNotice.isUpdateAvailable(BuildConfig.VERSION_CODE) &&
        (versionNotice.forceUpdate || forceShowUpdateDialog || dismissedUpdateVersionCode < versionNotice.latestVersionCode)

    if (shouldShowUpdatePrompt) {
        AppUpdateAvailableDialog(
            config = versionNotice,
            onDismiss = {
                forceShowUpdateDialog = false
                dismissedUpdateVersionCode = versionNotice.latestVersionCode
            },
            onOpenUrlError = viewModel::showSnackbar
        )
    }
}
