package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActiveUsersCheckState
import com.example.data.ActiveUsersSummary
import com.example.data.AdminMember
import com.example.data.AppVersionConfig
import com.example.data.WebAppConfig
import com.example.data.BibleVerseHighlight
import com.example.data.BibleVerseNote
import com.example.data.BibleVerseRepository
import com.example.data.BulletinRepository
import com.example.data.CustomBibleTranslation
import com.example.data.SavedBibleVerse
import com.example.data.mergeBibleBookmarks
import com.example.data.mergeBibleHighlights
import com.example.data.mergeBibleNotes
import com.example.data.summarizeActiveUsers
import com.example.data.DiscussionPost
import com.example.data.DiscussionReply
import com.example.data.FellowshipGroup
import com.example.data.UiState
import com.example.data.UserBookmark
import com.example.data.UserProfile
import com.example.ui.i18n.AppLanguageManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class BulletinViewModel(
    private val repository: BulletinRepository,
    val currentUserId: String?,
    val userEmail: String?,
    val userDisplayName: String?,
    val emailVerified: Boolean,
    private val appContext: Context? = null
) : ViewModel() {

    val isGuest: Boolean = currentUserId.isNullOrBlank()

    val isBootstrappedAdmin: Boolean =
        !isGuest && emailVerified && userEmail?.equals(BulletinRepository.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) == true

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    // Live admin privilege stream
    val isAdmin: StateFlow<Boolean> = repository
        .observeAdminAccess(currentUserId, userEmail, emailVerified)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = isBootstrappedAdmin
        )

    private var lastActivityTouchMillis: Long = 0L

    private val _bibleBookmarks = MutableStateFlow<List<SavedBibleVerse>>(emptyList())
    val bibleBookmarks: StateFlow<List<SavedBibleVerse>> = _bibleBookmarks.asStateFlow()

    private val _bibleHighlights = MutableStateFlow<List<BibleVerseHighlight>>(emptyList())
    val bibleHighlights: StateFlow<List<BibleVerseHighlight>> = _bibleHighlights.asStateFlow()

    private val _bibleNotes = MutableStateFlow<List<BibleVerseNote>>(emptyList())
    val bibleNotes: StateFlow<List<BibleVerseNote>> = _bibleNotes.asStateFlow()

    private val _isBibleCloudSynced = MutableStateFlow(false)
    val isBibleCloudSynced: StateFlow<Boolean> = _isBibleCloudSynced.asStateFlow()

    @Volatile
    private var initialBibleSyncComplete = false

    init {
        val ctx = appContext?.applicationContext ?: appContext
        val scopedUid = if (!isGuest && !currentUserId.isNullOrBlank()) currentUserId else null
        BibleVerseRepository.setActiveUserScope(ctx, scopedUid)
        if (ctx != null) {
            viewModelScope.launch(Dispatchers.IO) {
                val localBookmarks = BibleVerseRepository.getSavedVerses(ctx, scopedUid)
                val localHighlights = BibleVerseRepository.getHighlights(ctx, scopedUid)
                val localNotes = BibleVerseRepository.getNotes(ctx, scopedUid)
                _bibleBookmarks.value = localBookmarks
                _bibleHighlights.value = localHighlights
                _bibleNotes.value = localNotes
            }
        }
        if (!isGuest && !currentUserId.isNullOrBlank()) {
            lastActivityTouchMillis = System.currentTimeMillis()
            viewModelScope.launch {
                repository.recordSignedInUser(userDisplayName, userEmail)
                    .onFailure { err ->
                        Log.w(TAG, "Rekod log masuk pengguna Google gagal: ${err.message}")
                    }
            }
            startBibleAutoSync(currentUserId, ctx)
        }
    }

    private fun startBibleAutoSync(uid: String, ctx: Context?) {
        viewModelScope.launch {
            val localBookmarks = if (ctx != null) {
                withContext(Dispatchers.IO) { BibleVerseRepository.getSavedVerses(ctx, uid) }
            } else {
                emptyList()
            }
            val localHighlights = if (ctx != null) {
                withContext(Dispatchers.IO) { BibleVerseRepository.getHighlights(ctx, uid) }
            } else {
                emptyList()
            }
            val localNotes = if (ctx != null) {
                withContext(Dispatchers.IO) { BibleVerseRepository.getNotes(ctx, uid) }
            } else {
                emptyList()
            }

            val remoteBookmarks = repository.fetchBibleBookmarksOnce(uid).getOrNull()
            val remoteHighlights = repository.fetchBibleHighlightsOnce(uid).getOrNull()
            val remoteNotes = repository.fetchBibleNotesOnce(uid).getOrNull()

            if (remoteBookmarks != null) {
                val mergedBookmarks = mergeBibleBookmarks(remoteBookmarks, localBookmarks)
                val remoteById = remoteBookmarks.associateBy { it.id }
                val toPush = mergedBookmarks.filter { item ->
                    val remote = remoteById[item.id]
                    remote == null || item.savedAtMillis > remote.savedAtMillis
                }
                if (ctx != null) {
                    withContext(Dispatchers.IO) {
                        BibleVerseRepository.replaceSavedVerses(ctx, mergedBookmarks, uid)
                    }
                }
                _bibleBookmarks.value = mergedBookmarks
                if (toPush.isNotEmpty()) {
                    repository.upsertBibleBookmarks(toPush)
                }
            }

            if (remoteHighlights != null) {
                val mergedHighlights = mergeBibleHighlights(remoteHighlights, localHighlights)
                val remoteById = remoteHighlights.associateBy { it.id }
                val toPush = mergedHighlights.filter { item ->
                    val remote = remoteById[item.id]
                    remote == null || item.updatedAtMillis > remote.updatedAtMillis || item.colorCode != remote.colorCode
                }
                if (ctx != null) {
                    withContext(Dispatchers.IO) {
                        BibleVerseRepository.replaceHighlights(ctx, mergedHighlights, uid)
                    }
                }
                _bibleHighlights.value = mergedHighlights
                if (toPush.isNotEmpty()) {
                    repository.upsertBibleHighlights(toPush)
                }
            }

            if (remoteNotes != null) {
                val mergedNotes = mergeBibleNotes(remoteNotes, localNotes)
                val remoteById = remoteNotes.associateBy { it.id }
                val toPush = mergedNotes.filter { item ->
                    val remote = remoteById[item.id]
                    remote == null || item.updatedAtMillis > remote.updatedAtMillis || item.noteText != remote.noteText
                }
                if (ctx != null) {
                    withContext(Dispatchers.IO) {
                        BibleVerseRepository.replaceNotes(ctx, mergedNotes, uid)
                    }
                }
                _bibleNotes.value = mergedNotes
                if (toPush.isNotEmpty()) {
                    repository.upsertBibleNotes(toPush)
                }
            }

            initialBibleSyncComplete = true
            _isBibleCloudSynced.value = remoteBookmarks != null && remoteHighlights != null && remoteNotes != null

            launch {
                repository.observeBibleBookmarks(uid)
                    .catch { error -> unwrapOrRethrow("bible_bookmarks", error) }
                    .collect { cloudBookmarks ->
                        if (!initialBibleSyncComplete) return@collect
                        if (ctx != null) {
                            withContext(Dispatchers.IO) {
                                BibleVerseRepository.replaceSavedVerses(ctx, cloudBookmarks, uid)
                            }
                        }
                        _bibleBookmarks.value = cloudBookmarks
                        _isBibleCloudSynced.value = true
                    }
            }

            launch {
                repository.observeBibleHighlights(uid)
                    .catch { error -> unwrapOrRethrow("bible_highlights", error) }
                    .collect { cloudHighlights ->
                        if (!initialBibleSyncComplete) return@collect
                        if (ctx != null) {
                            withContext(Dispatchers.IO) {
                                BibleVerseRepository.replaceHighlights(ctx, cloudHighlights, uid)
                            }
                        }
                        _bibleHighlights.value = cloudHighlights
                        _isBibleCloudSynced.value = true
                    }
            }

            launch {
                repository.observeBibleNotes(uid)
                    .catch { error -> unwrapOrRethrow("bible_notes", error) }
                    .collect { cloudNotes ->
                        if (!initialBibleSyncComplete) return@collect
                        if (ctx != null) {
                            withContext(Dispatchers.IO) {
                                BibleVerseRepository.replaceNotes(ctx, cloudNotes, uid)
                            }
                        }
                        _bibleNotes.value = cloudNotes
                        _isBibleCloudSynced.value = true
                    }
            }
        }
    }

    fun syncBibleBookmarksChange(
        updatedList: List<SavedBibleVerse>,
        addedOrUpdated: List<SavedBibleVerse>,
        removedIds: List<String>
    ) {
        _bibleBookmarks.value = updatedList
        if (isGuest || currentUserId.isNullOrBlank()) return
        viewModelScope.launch {
            if (addedOrUpdated.isNotEmpty()) {
                repository.upsertBibleBookmarks(addedOrUpdated)
                    .onFailure { err ->
                        Log.w(TAG, "Auto-sync bookmark gagal: ${err.message}")
                    }
            }
            if (removedIds.isNotEmpty()) {
                repository.deleteBibleBookmarks(removedIds)
                    .onFailure { err ->
                        Log.w(TAG, "Padam bookmark cloud gagal: ${err.message}")
                    }
            }
        }
    }

    fun syncBibleHighlightsChange(
        updatedList: List<BibleVerseHighlight>,
        addedOrUpdated: List<BibleVerseHighlight>,
        removedIds: List<String>
    ) {
        _bibleHighlights.value = updatedList
        if (isGuest || currentUserId.isNullOrBlank()) return
        viewModelScope.launch {
            if (addedOrUpdated.isNotEmpty()) {
                repository.upsertBibleHighlights(addedOrUpdated)
                    .onFailure { err ->
                        Log.w(TAG, "Auto-sync sorotan gagal: ${err.message}")
                    }
            }
            if (removedIds.isNotEmpty()) {
                repository.deleteBibleHighlights(removedIds)
                    .onFailure { err ->
                        Log.w(TAG, "Padam sorotan cloud gagal: ${err.message}")
                    }
            }
        }
    }

    fun syncBibleNotesChange(
        updatedList: List<BibleVerseNote>,
        addedOrUpdated: List<BibleVerseNote>,
        removedIds: List<String>
    ) {
        _bibleNotes.value = updatedList
        if (isGuest || currentUserId.isNullOrBlank()) return
        viewModelScope.launch {
            if (addedOrUpdated.isNotEmpty()) {
                repository.upsertBibleNotes(addedOrUpdated)
                    .onFailure { err ->
                        Log.w(TAG, "Auto-sync nota gagal: ${err.message}")
                    }
            }
            if (removedIds.isNotEmpty()) {
                repository.deleteBibleNotes(removedIds)
                    .onFailure { err ->
                        Log.w(TAG, "Padam nota cloud gagal: ${err.message}")
                    }
            }
        }
    }

    suspend fun applyRestoredBibleData(
        restoredBookmarks: List<SavedBibleVerse>,
        restoredHighlights: List<BibleVerseHighlight>,
        restoredNotes: List<BibleVerseNote> = emptyList()
    ): Triple<Int, Int, Int> {
        val ctx = appContext?.applicationContext ?: appContext
        val scopedUid = if (!isGuest && !currentUserId.isNullOrBlank()) currentUserId else null
        val mergedBookmarks = mergeBibleBookmarks(_bibleBookmarks.value, restoredBookmarks)
        val mergedHighlights = mergeBibleHighlights(_bibleHighlights.value, restoredHighlights)
        val mergedNotes = mergeBibleNotes(_bibleNotes.value, restoredNotes)

        if (ctx != null) {
            withContext(Dispatchers.IO) {
                BibleVerseRepository.replaceSavedVerses(ctx, mergedBookmarks, scopedUid)
                BibleVerseRepository.replaceHighlights(ctx, mergedHighlights, scopedUid)
                BibleVerseRepository.replaceNotes(ctx, mergedNotes, scopedUid)
            }
        }
        _bibleBookmarks.value = mergedBookmarks
        _bibleHighlights.value = mergedHighlights
        _bibleNotes.value = mergedNotes

        if (!isGuest && !currentUserId.isNullOrBlank()) {
            if (mergedBookmarks.isNotEmpty()) {
                repository.upsertBibleBookmarks(mergedBookmarks)
            }
            if (mergedHighlights.isNotEmpty()) {
                repository.upsertBibleHighlights(mergedHighlights)
            }
            if (mergedNotes.isNotEmpty()) {
                repository.upsertBibleNotes(mergedNotes)
            }
        }
        return Triple(mergedBookmarks.size, mergedHighlights.size, mergedNotes.size)
    }

    fun touchActiveSession(minIntervalMillis: Long = 5L * 60L * 1000L) {
        if (isGuest || currentUserId.isNullOrBlank()) return
        val now = System.currentTimeMillis()
        if (now - lastActivityTouchMillis < minIntervalMillis) return
        lastActivityTouchMillis = now
        viewModelScope.launch {
            repository.recordSignedInUser(userDisplayName, userEmail)
                .onFailure { err ->
                    Log.w(TAG, "Kemas kini aktiviti pengguna Google gagal: ${err.message}")
                }
        }
    }

    // Search & filter UI states
    private val _discussionSearchQuery = MutableStateFlow("")
    val discussionSearchQuery: StateFlow<String> = _discussionSearchQuery.asStateFlow()

    private val _activeDiscussionId = MutableStateFlow<String?>(null)
    private val _isPostingDiscussionReply = MutableStateFlow(false)
    val isPostingDiscussionReply: StateFlow<Boolean> = _isPostingDiscussionReply.asStateFlow()

    private val _discussionReplyCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val discussionReplyCounts: StateFlow<Map<String, Int>> = _discussionReplyCounts.asStateFlow()

    // Real-time App Version Config (/app_config/version) for automatic in-app update notice

    // Real-time App Version Config (/app_config/version) for automatic in-app update notice
    val appVersionConfig: StateFlow<AppVersionConfig?> = repository.observeAppVersionConfig(currentUserId)
        .catch { error ->
            unwrapOrRethrow("appVersionConfig", error)
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    // Real-time Web App Config (/app_config/web) for installable PWA share link
    val webAppConfig: StateFlow<WebAppConfig?> = repository.observeWebAppConfig(currentUserId)
        .catch { error ->
            unwrapOrRethrow("webAppConfig", error)
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    fun saveWebAppConfig(url: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = repository.saveWebAppConfig(url)
            onResult(result)
        }
    }

    // Real-time Custom Uploaded Bible Translations (/bible_translations)
    val customBibleTranslations: StateFlow<List<CustomBibleTranslation>> =
        repository.observeCustomBibleTranslations(currentUserId)
            .catch { error ->
                unwrapOrRethrow("customBibleTranslations", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    fun saveCustomBibleTranslation(
        item: CustomBibleTranslation,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.saveCustomBibleTranslation(item)
            onResult(res)
        }
    }

    fun deleteCustomBibleTranslation(
        code: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.deleteCustomBibleTranslation(code)
            onResult(res)
        }
    }

    // Real-time Community Discussions stream (/discussions)
    val discussionsState: StateFlow<UiState<List<DiscussionPost>>> = isAdmin
        .flatMapLatest { admin ->
            repository.observeDiscussions(currentUserId, admin, isBootstrappedAdmin)
                .map<List<DiscussionPost>, UiState<List<DiscussionPost>>> { UiState.Success(it) }
                .catch { error ->
                    emit(
                        toErrorState(
                            AppLanguageManager.tr(
                                "Gagal memuat senarai perbincangan",
                                "Failed to load discussions"
                            ),
                            error
                        )
                    )
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    // Real-time Multi-layer Replies stream for the currently opened discussion thread
    val activeDiscussionReplies: StateFlow<UiState<List<DiscussionReply>>> = _activeDiscussionId
        .flatMapLatest { discussionId ->
            if (discussionId.isNullOrBlank()) {
                flowOf<UiState<List<DiscussionReply>>>(UiState.Success(emptyList()))
            } else {
                repository.observeDiscussionReplies(discussionId, currentUserId)
                    .map<List<DiscussionReply>, UiState<List<DiscussionReply>>> { replies ->
                        _discussionReplyCounts.value =
                            _discussionReplyCounts.value + (discussionId to replies.size)
                        UiState.Success(replies)
                    }
                    .catch { error ->
                        emit(
                            toErrorState(
                                AppLanguageManager.tr(
                                    "Gagal memuat balasan perbincangan",
                                    "Failed to load discussion replies"
                                ),
                                error
                            )
                        )
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Success(emptyList())
        )

    // User private profile stream
    val userProfile: StateFlow<UserProfile?> = repository
        .observeUserProfile(currentUserId)
        .catch { error ->
            unwrapOrRethrow("user_profile", error)
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    // User bookmarks stream
    val bookmarks: StateFlow<List<UserBookmark>> = repository
        .observeUserBookmarks(currentUserId)
        .catch { error ->
            unwrapOrRethrow("bookmarks", error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    // User liked discussion post IDs stream

    // User liked discussion post IDs stream
    val likedDiscussionPostIds: StateFlow<Set<String>> = repository
        .observeLikedDiscussionPostIds(currentUserId)
        .catch { error ->
            unwrapOrRethrow("liked_discussions", error)
            emit(emptySet())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptySet()
        )

    // User liked discussion reply composite keys ("${discussionId}__${replyId}") stream
    val likedDiscussionReplyKeys: StateFlow<Set<String>> = repository
        .observeLikedDiscussionReplyKeys(currentUserId)
        .catch { error ->
            unwrapOrRethrow("liked_discussion_replies", error)
            emit(emptySet())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptySet()
        )

    // Delegated admins stream (only queried when user is admin)
    val adminMembers: StateFlow<List<AdminMember>> = isAdmin
        .flatMapLatest { admin ->
            if (!admin) flowOf(emptyList())
            else repository.observeAdminMembers(currentUserId, isBootstrappedAdmin)
                .catch { error ->
                    unwrapOrRethrow("admins", error)
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    private val _activeUsersCheckState = MutableStateFlow<ActiveUsersCheckState>(ActiveUsersCheckState.Idle)
    val activeUsersCheckState: StateFlow<ActiveUsersCheckState> = _activeUsersCheckState.asStateFlow()

    fun checkActiveUsers(showLoading: Boolean = true) {
        if (!isAdmin.value || currentUserId.isNullOrBlank()) return
        viewModelScope.launch {
            if (showLoading) {
                _activeUsersCheckState.value = ActiveUsersCheckState.Loading
            }
            repository.fetchRegisteredUsersOnce()
                .onSuccess { users ->
                    val summary: ActiveUsersSummary = summarizeActiveUsers(users)
                    _activeUsersCheckState.value = ActiveUsersCheckState.Success(summary)
                }
                .onFailure { err ->
                    val message = err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal menyemak senarai pengguna Google aktif.",
                        "Failed to check active Google users."
                    )
                    _activeUsersCheckState.value = ActiveUsersCheckState.Error(message)
                }
        }
    }

    fun showSnackbar(message: String) {
        _snackbarMessage.tryEmit(message)
    }

    // --- MUTATIONS ---

    fun toggleBookmark(
        itemId: String,
        itemType: String,
        title: String,
        onComplete: () -> Unit = {}
    ) {
        if (isGuest) {
            _snackbarMessage.tryEmit(
                AppLanguageManager.tr(
                    "Log masuk dengan akaun Google di tab Akaun untuk menyimpan perbincangan & item pilihan.",
                    "Sign in with Google in the Account tab to bookmark discussions and saved items."
                )
            )
            return
        }
        val alreadyBookmarked = bookmarks.value.any { it.itemId == itemId && it.itemType == itemType }
        viewModelScope.launch {
            val result = repository.toggleBookmark(itemId, itemType, title, alreadyBookmarked)
            result.onSuccess {
                _snackbarMessage.tryEmit(
                    if (alreadyBookmarked) {
                        AppLanguageManager.tr(
                            "Dibuang daripada senarai tersimpan.",
                            "Removed from your saved list."
                        )
                    } else {
                        AppLanguageManager.tr(
                            "Disimpan ke senarai peribadi anda.",
                            "Saved to your personal bookmarks."
                        )
                    }
                )
                onComplete()
            }.onFailure { err ->
                _snackbarMessage.tryEmit(
                    err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal mengemas kini senarai simpanan.",
                        "Failed to update bookmarks."
                    )
                )
            }
        }
    }

    fun saveProfile(
        displayName: String,
        fellowshipGroup: FellowshipGroup,
        onComplete: () -> Unit = {}
    ) {
        runMutation(
            successMessage = AppLanguageManager.tr("Profil pengguna berjaya disimpan.", "User profile saved successfully."),
            onComplete = onComplete
        ) {
            repository.saveUserProfile(displayName, fellowshipGroup, userProfile.value, userEmail)
        }
    }

    fun updateProfilePhoto(
        photoBase64: String?,
        onComplete: () -> Unit = {}
    ) {
        val message = if (photoBase64.isNullOrBlank()) {
            AppLanguageManager.tr("Gambar profil telah dipadam.", "Profile photo removed.")
        } else {
            AppLanguageManager.tr("Gambar profil berjaya dikemas kini.", "Profile photo updated successfully.")
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = repository.updateUserProfilePhoto(
                    photoBase64 = photoBase64,
                    existingProfile = userProfile.value,
                    defaultDisplayName = userDisplayName,
                    userEmail = userEmail
                )
                result.onSuccess {
                    _snackbarMessage.tryEmit(message)
                }.onFailure { err ->
                    _snackbarMessage.tryEmit(
                        err.localizedMessage ?: AppLanguageManager.tr(
                            "Ralat berlaku semasa menyimpan gambar profil.",
                            "An error occurred while saving profile photo."
                        )
                    )
                }
            } finally {
                _isBusy.value = false
                onComplete()
            }
        }
    }

    // --- PERBINCANGAN (DISCUSSIONS) ACTIONS ---

    private fun resolveDiscussionAuthorName(): String =
        userProfile.value?.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: userDisplayName?.trim()?.takeIf { it.isNotBlank() }
            ?: userEmail?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "ALKITAB by raxx User"

    fun setDiscussionSearchQuery(query: String) {
        _discussionSearchQuery.value = query
    }

    fun observeRepliesForDiscussion(discussionId: String?) {
        _activeDiscussionId.value = discussionId
    }

    fun refreshDiscussionReplyCounts(discussionIds: List<String>) {
        if (discussionIds.isEmpty()) return
        viewModelScope.launch {
            val updates = mutableMapOf<String, Int>()
            discussionIds.take(40).forEach { id ->
                val count = repository.getDiscussionReplyCount(id)
                if (count != null) {
                    updates[id] = count
                }
            }
            if (updates.isNotEmpty()) {
                _discussionReplyCounts.value = _discussionReplyCounts.value + updates
            }
        }
    }

    suspend fun loadDiscussionFileBase64(
        discussionId: String,
        replyId: String? = null
    ): Result<String> = repository.loadDiscussionFileBase64(discussionId, replyId)

    fun saveDiscussionPost(
        existingId: String?,
        title: String,
        content: String,
        imageBase64: String?,
        fileName: String? = null,
        fileMimeType: String? = null,
        fileSizeBytes: Long? = null,
        fileBase64: String? = null,
        existingFileChunkCount: Int = 0,
        onComplete: (String?) -> Unit = {}
    ) {
        if (isGuest) {
            _snackbarMessage.tryEmit(
                AppLanguageManager.tr(
                    "Log masuk dengan akaun Google di tab Akaun untuk mencipta atau mengedit perbincangan.",
                    "Sign in with Google in the Account tab to create or edit discussions."
                )
            )
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                if (existingId.isNullOrBlank()) {
                    val result = repository.createDiscussionPost(
                        title = title,
                        content = content,
                        authorName = resolveDiscussionAuthorName(),
                        imageBase64 = imageBase64,
                        fileName = fileName,
                        fileMimeType = fileMimeType,
                        fileSizeBytes = fileSizeBytes,
                        fileBase64 = fileBase64
                    )
                    result.onSuccess { newId ->
                        _discussionReplyCounts.value = _discussionReplyCounts.value + (newId to 0)
                        _snackbarMessage.tryEmit(
                            AppLanguageManager.tr(
                                "Perbincangan baharu diterbitkan.",
                                "New discussion posted."
                            )
                        )
                        onComplete(newId)
                    }.onFailure { err ->
                        _snackbarMessage.tryEmit(
                            err.localizedMessage ?: AppLanguageManager.tr(
                                "Gagal menerbitkan perbincangan.",
                                "Failed to post discussion."
                            )
                        )
                    }
                } else {
                    val result = repository.updateDiscussionPost(
                        discussionId = existingId,
                        title = title,
                        content = content,
                        imageBase64 = imageBase64,
                        fileName = fileName,
                        fileMimeType = fileMimeType,
                        fileSizeBytes = fileSizeBytes,
                        fileBase64 = fileBase64,
                        existingFileChunkCount = existingFileChunkCount
                    )
                    result.onSuccess {
                        _snackbarMessage.tryEmit(
                            AppLanguageManager.tr(
                                "Perbincangan berjaya dikemas kini.",
                                "Discussion updated successfully."
                            )
                        )
                        onComplete(existingId)
                    }.onFailure { err ->
                        _snackbarMessage.tryEmit(
                            err.localizedMessage ?: AppLanguageManager.tr(
                                "Gagal mengemas kini perbincangan.",
                                "Failed to update discussion."
                            )
                        )
                    }
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteDiscussionPost(discussionId: String, onComplete: () -> Unit = {}) {
        if (isGuest) return
        runMutation(
            successMessage = AppLanguageManager.tr(
                "Perbincangan telah dipadam.",
                "Discussion deleted."
            ),
            onComplete = {
                _discussionReplyCounts.value = _discussionReplyCounts.value - discussionId
                if (_activeDiscussionId.value == discussionId) {
                    _activeDiscussionId.value = null
                }
                onComplete()
            }
        ) {
            repository.deleteDiscussionPost(discussionId)
        }
    }

    fun postDiscussionReply(
        discussionId: String,
        text: String,
        imageBase64: String? = null,
        fileName: String? = null,
        fileMimeType: String? = null,
        fileSizeBytes: Long? = null,
        fileBase64: String? = null,
        parentReplyId: String? = null,
        replyToAuthorName: String? = null,
        onComplete: () -> Unit = {}
    ) {
        if (isGuest) {
            _snackbarMessage.tryEmit(
                AppLanguageManager.tr(
                    "Log masuk dengan akaun Google di tab Akaun untuk membalas perbincangan.",
                    "Sign in with Google in the Account tab to reply to discussions."
                )
            )
            return
        }
        val cleanText = text.trim()
        val cleanImage = imageBase64?.takeIf { it.isNotBlank() }
        val cleanFile = fileBase64?.takeIf { it.isNotBlank() }
        if (cleanText.isEmpty() && cleanImage == null && cleanFile == null) return

        viewModelScope.launch {
            _isPostingDiscussionReply.value = true
            try {
                val result = repository.createDiscussionReply(
                    discussionId = discussionId,
                    authorName = resolveDiscussionAuthorName(),
                    text = cleanText,
                    imageBase64 = cleanImage,
                    fileName = fileName,
                    fileMimeType = fileMimeType,
                    fileSizeBytes = fileSizeBytes,
                    fileBase64 = cleanFile,
                    parentReplyId = parentReplyId,
                    replyToAuthorName = replyToAuthorName
                )
                result.onSuccess {
                    onComplete()
                }.onFailure { err ->
                    _snackbarMessage.tryEmit(
                        err.localizedMessage ?: AppLanguageManager.tr(
                            "Gagal menghantar balasan.",
                            "Failed to post reply."
                        )
                    )
                }
            } finally {
                _isPostingDiscussionReply.value = false
            }
        }
    }

    fun updateDiscussionReply(
        discussionId: String,
        replyId: String,
        text: String,
        imageBase64: String?,
        fileName: String? = null,
        fileMimeType: String? = null,
        fileSizeBytes: Long? = null,
        fileBase64: String? = null,
        existingFileChunkCount: Int = 0,
        onComplete: () -> Unit = {}
    ) {
        if (isGuest) return
        viewModelScope.launch {
            _isPostingDiscussionReply.value = true
            try {
                val result = repository.updateDiscussionReply(
                    discussionId = discussionId,
                    replyId = replyId,
                    text = text,
                    imageBase64 = imageBase64,
                    fileName = fileName,
                    fileMimeType = fileMimeType,
                    fileSizeBytes = fileSizeBytes,
                    fileBase64 = fileBase64,
                    existingFileChunkCount = existingFileChunkCount
                )
                result.onSuccess {
                    _snackbarMessage.tryEmit(
                        AppLanguageManager.tr(
                            "Balasan berjaya dikemas kini.",
                            "Reply updated successfully."
                        )
                    )
                    onComplete()
                }.onFailure { err ->
                    _snackbarMessage.tryEmit(
                        err.localizedMessage ?: AppLanguageManager.tr(
                            "Gagal mengemas kini balasan.",
                            "Failed to update reply."
                        )
                    )
                }
            } finally {
                _isPostingDiscussionReply.value = false
            }
        }
    }

    fun deleteDiscussionReply(discussionId: String, replyId: String, onComplete: () -> Unit = {}) {
        if (isGuest) return
        runMutation(
            successMessage = AppLanguageManager.tr("Balasan telah dipadam.", "Reply deleted."),
            onComplete = onComplete
        ) {
            repository.deleteDiscussionReply(discussionId, replyId)
        }
    }

    fun toggleDiscussionPostLike(discussionId: String) {
        if (isGuest) {
            _snackbarMessage.tryEmit(
                AppLanguageManager.tr(
                    "Log masuk dengan akaun Google di tab Akaun untuk memberi tanda suka pada perbincangan.",
                    "Sign in with Google in the Account tab to like discussions."
                )
            )
            return
        }
        val alreadyLiked = likedDiscussionPostIds.value.contains(discussionId)
        viewModelScope.launch {
            val result = repository.toggleDiscussionPostLike(discussionId, alreadyLiked)
            result.onFailure { err ->
                _snackbarMessage.tryEmit(
                    err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal mengemas kini tanda suka perbincangan.",
                        "Failed to update discussion like."
                    )
                )
            }
        }
    }

    fun toggleDiscussionReplyLike(discussionId: String, replyId: String) {
        if (isGuest) {
            _snackbarMessage.tryEmit(
                AppLanguageManager.tr(
                    "Log masuk dengan akaun Google di tab Akaun untuk memberi tanda suka pada balasan.",
                    "Sign in with Google in the Account tab to like replies."
                )
            )
            return
        }
        val compositeKey = "${discussionId}__${replyId}"
        val alreadyLiked = likedDiscussionReplyKeys.value.contains(compositeKey)
        viewModelScope.launch {
            val result = repository.toggleDiscussionReplyLike(discussionId, replyId, alreadyLiked)
            result.onFailure { err ->
                _snackbarMessage.tryEmit(
                    err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal mengemas kini tanda suka balasan.",
                        "Failed to update reply like."
                    )
                )
            }
        }
    }

    private fun runMutation(
        successMessage: String,
        onComplete: () -> Unit = {},
        block: suspend () -> Result<Unit>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = block()
                result.onSuccess {
                    _snackbarMessage.tryEmit(successMessage)
                    onComplete()
                }.onFailure { err ->
                    _snackbarMessage.tryEmit(
                        err.localizedMessage ?: AppLanguageManager.tr(
                            "Ralat berlaku semasa menyimpan data.",
                            "An error occurred while saving data."
                        )
                    )
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    private fun toErrorState(fallback: String, error: Throwable): UiState.Error {
        val rootError = unwrapOrRethrow(fallback, error)
        return UiState.Error(rootError.localizedMessage ?: fallback)
    }

    private fun unwrapOrRethrow(contextLabel: String, error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Stream error ($contextLabel): ${rootError.message}", rootError)
        return rootError
    }

    companion object {
        private const val TAG = "BulletinVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
