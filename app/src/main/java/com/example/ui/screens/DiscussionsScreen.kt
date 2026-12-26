package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.graphics.Bitmap
import com.example.R
import com.example.data.DiscussionPost
import com.example.data.DiscussionReply
import com.example.data.ParsedDiscussionDocument
import com.example.data.UiState
import com.example.ui.components.ClickableLinkPills
import com.example.ui.components.DiscussionAiSummarySection
import com.example.ui.components.DiscussionCompressedImagePreview
import com.example.ui.components.DiscussionEditorDialog
import com.example.ui.components.DiscussionFileAttachmentCard
import com.example.ui.components.DiscussionImageViewerDialog
import com.example.ui.components.DiscussionRepliesTreeSection
import com.example.ui.components.DiscussionReplyComposerBar
import com.example.ui.components.DiscussionReplyEditDialog
import com.example.ui.components.DiscussionReplyTarget
import com.example.ui.components.EditorialSearchBar
import com.example.ui.components.EmptyBulletinState
import com.example.ui.components.EncodedDiscussionFile
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.ExpressivePageHeader
import com.example.ui.components.LinkifiedText
import com.example.ui.components.extractUrlsFromText
import com.example.ui.components.formatIndonesianTimestamp
import com.example.ui.i18n.AppLanguageManager
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.expressivePressScale
import com.example.viewmodel.DiscussionAiUiState
import com.example.viewmodel.DocumentAiUiState
import kotlinx.coroutines.launch

@Composable
fun DiscussionsScreen(
    discussionsState: UiState<List<DiscussionPost>>,
    searchQuery: String,
    replyCounts: Map<String, Int>,
    repliesState: UiState<List<DiscussionReply>>,
    likedPostIds: Set<String> = emptySet(),
    likedReplyKeys: Set<String> = emptySet(),
    isBusy: Boolean,
    isPostingReply: Boolean,
    currentUserId: String?,
    isGuest: Boolean,
    isAdmin: Boolean,
    adminIds: Set<String> = emptySet(),
    isExpandedScreen: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onRefreshReplyCounts: (List<String>) -> Unit,
    onObserveReplies: (String?) -> Unit,
    onTogglePostLike: (String) -> Unit,
    onToggleReplyLike: (discussionId: String, replyId: String) -> Unit,
    onSaveDiscussion: (
        existingId: String?,
        title: String,
        content: String,
        imageBase64: String?,
        fileName: String?,
        fileMimeType: String?,
        fileSizeBytes: Long?,
        fileBase64: String?,
        existingFileChunkCount: Int,
        onComplete: (String?) -> Unit
    ) -> Unit,
    onDeleteDiscussion: (discussionId: String, onComplete: () -> Unit) -> Unit,
    onPostReply: (
        discussionId: String,
        text: String,
        imageBase64: String?,
        fileName: String?,
        fileMimeType: String?,
        fileSizeBytes: Long?,
        fileBase64: String?,
        parentReplyId: String?,
        replyToAuthorName: String?,
        onComplete: () -> Unit
    ) -> Unit,
    onUpdateReply: (
        discussionId: String,
        replyId: String,
        text: String,
        imageBase64: String?,
        fileName: String?,
        fileMimeType: String?,
        fileSizeBytes: Long?,
        fileBase64: String?,
        existingFileChunkCount: Int,
        onComplete: () -> Unit
    ) -> Unit,
    onDeleteReply: (discussionId: String, replyId: String, onDone: () -> Unit) -> Unit,
    onLoadFileBase64: (suspend (discussionId: String, replyId: String?) -> Result<String>)? = null,
    onShowMessage: (String) -> Unit,
    discussionAiState: DiscussionAiUiState = DiscussionAiUiState(),
    onSummarizeDiscussion: (DiscussionPost, List<DiscussionReply>) -> Unit = { _, _ -> },
    onClearDiscussionAi: () -> Unit = {},
    documentAiState: DocumentAiUiState = DocumentAiUiState(),
    onSummarizeDocument: ((documentKey: String, doc: ParsedDiscussionDocument, sampledPageBitmaps: List<Bitmap>) -> Unit)? = null,
    onClearDocumentAi: (() -> Unit)? = null,
    focusedDiscussionId: String? = null,
    onConsumeFocusedDiscussion: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedDiscussionId by rememberSaveable { mutableStateOf<String?>(null) }
    var showDiscussionEditor by remember { mutableStateOf(false) }
    var editingDiscussion by remember { mutableStateOf<DiscussionPost?>(null) }
    var pendingDeleteDiscussion by remember { mutableStateOf<DiscussionPost?>(null) }
    var editingReply by remember { mutableStateOf<DiscussionReply?>(null) }
    var pendingDeleteReply by remember { mutableStateOf<DiscussionReply?>(null) }
    var fullScreenImageBase64 by remember { mutableStateOf<String?>(null) }

    val allDiscussions = (discussionsState as? UiState.Success)?.data ?: emptyList()

    LaunchedEffect(focusedDiscussionId, allDiscussions) {
        if (!focusedDiscussionId.isNullOrBlank() && allDiscussions.any { it.id == focusedDiscussionId }) {
            selectedDiscussionId = focusedDiscussionId
            onConsumeFocusedDiscussion()
        }
    }

    LaunchedEffect(allDiscussions) {
        val missingIds = allDiscussions.map { it.id }.filter { it.isNotBlank() && it !in replyCounts }
        if (missingIds.isNotEmpty()) {
            onRefreshReplyCounts(missingIds)
        }
    }

    val selectedDiscussion = remember(allDiscussions, selectedDiscussionId) {
        allDiscussions.firstOrNull { it.id == selectedDiscussionId }
    }

    LaunchedEffect(selectedDiscussion?.id) {
        onObserveReplies(selectedDiscussion?.id)
    }

    val filteredDiscussions = remember(allDiscussions, searchQuery) {
        val cleanQuery = searchQuery.trim()
        if (cleanQuery.isBlank()) {
            allDiscussions
        } else {
            allDiscussions.filter { post ->
                post.title.contains(cleanQuery, ignoreCase = true) ||
                    post.content.contains(cleanQuery, ignoreCase = true) ||
                    post.authorName.contains(cleanQuery, ignoreCase = true)
            }
        }
    }

    if (selectedDiscussion != null && !isExpandedScreen) {
        BackHandler { selectedDiscussionId = null }
        DiscussionDetailPane(
            post = selectedDiscussion,
            repliesState = repliesState,
            isPostLiked = selectedDiscussion.id in likedPostIds,
            likedReplyKeys = likedReplyKeys,
            isPostingReply = isPostingReply,
            currentUserId = currentUserId,
            isGuest = isGuest,
            isAdmin = isAdmin,
            adminIds = adminIds,
            showBackButton = true,
            onBack = { selectedDiscussionId = null },
            onTogglePostLike = { onTogglePostLike(selectedDiscussion.id) },
            onToggleReplyLike = { replyId -> onToggleReplyLike(selectedDiscussion.id, replyId) },
            onEditPost = {
                editingDiscussion = selectedDiscussion
                showDiscussionEditor = true
            },
            onDeletePost = { pendingDeleteDiscussion = selectedDiscussion },
            onPostReply = onPostReply,
            onEditReply = { editingReply = it },
            onDeleteReply = { pendingDeleteReply = it },
            onPreviewImage = { fullScreenImageBase64 = it },
            onLoadFileBase64 = onLoadFileBase64,
            onShowMessage = onShowMessage,
            discussionAiState = discussionAiState,
            onSummarizeDiscussion = onSummarizeDiscussion,
            onClearDiscussionAi = onClearDiscussionAi,
            documentAiState = documentAiState,
            onSummarizeDocument = onSummarizeDocument,
            onClearDocumentAi = onClearDocumentAi,
            modifier = modifier.fillMaxSize()
        )
    } else if (isExpandedScreen) {
        Row(modifier = modifier.fillMaxSize()) {
            DiscussionFeedPane(
                discussionsState = discussionsState,
                filteredDiscussions = filteredDiscussions,
                searchQuery = searchQuery,
                replyCounts = replyCounts,
                likedPostIds = likedPostIds,
                selectedId = selectedDiscussion?.id,
                currentUserId = currentUserId,
                isGuest = isGuest,
                isAdmin = isAdmin,
                adminIds = adminIds,
                onSearchQueryChange = onSearchQueryChange,
                onCreateNewClick = {
                    editingDiscussion = null
                    showDiscussionEditor = true
                },
                onSelectPost = { selectedDiscussionId = it.id },
                onTogglePostLike = { post -> onTogglePostLike(post.id) },
                onEditPost = { post ->
                    editingDiscussion = post
                    showDiscussionEditor = true
                },
                onDeletePost = { post -> pendingDeleteDiscussion = post },
                onPreviewImage = { fullScreenImageBase64 = it },
                onLoadFileBase64 = onLoadFileBase64,
                onShowMessage = onShowMessage,
                documentAiState = documentAiState,
                onSummarizeDocument = onSummarizeDocument,
                onClearDocumentAi = onClearDocumentAi,
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight()
            )
            HorizontalDivider(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
            )
            Box(
                modifier = Modifier
                    .weight(0.55f)
                    .fillMaxHeight()
            ) {
                val activePost = selectedDiscussion ?: filteredDiscussions.firstOrNull()
                if (activePost != null) {
                    DiscussionDetailPane(
                        post = activePost,
                        repliesState = repliesState,
                        isPostLiked = activePost.id in likedPostIds,
                        likedReplyKeys = likedReplyKeys,
                        isPostingReply = isPostingReply,
                        currentUserId = currentUserId,
                        isGuest = isGuest,
                        isAdmin = isAdmin,
                        adminIds = adminIds,
                        showBackButton = false,
                        onBack = { selectedDiscussionId = null },
                        onTogglePostLike = { onTogglePostLike(activePost.id) },
                        onToggleReplyLike = { replyId -> onToggleReplyLike(activePost.id, replyId) },
                        onEditPost = {
                            editingDiscussion = activePost
                            showDiscussionEditor = true
                        },
                        onDeletePost = { pendingDeleteDiscussion = activePost },
                        onPostReply = onPostReply,
                        onEditReply = { editingReply = it },
                        onDeleteReply = { pendingDeleteReply = it },
                        onPreviewImage = { fullScreenImageBase64 = it },
                        onLoadFileBase64 = onLoadFileBase64,
                        onShowMessage = onShowMessage,
                        discussionAiState = discussionAiState,
                        onSummarizeDiscussion = onSummarizeDiscussion,
                        onClearDiscussionAi = onClearDiscussionAi,
                        documentAiState = documentAiState,
                        onSummarizeDocument = onSummarizeDocument,
                        onClearDocumentAi = onClearDocumentAi,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    EmptyBulletinState(
                        icon = Icons.Filled.Forum,
                        title = tr("Pilih Perbincangan", "Select a Discussion"),
                        description = tr(
                            "Pilih satu tajuk perbincangan di sebelah kiri atau cipta topik baharu.",
                            "Select a discussion topic on the left or start a new topic."
                        ),
                        isAdmin = !isGuest,
                        primaryActionLabel = tr("Buat Perbincangan", "New Discussion"),
                        onPrimaryAction = {
                            editingDiscussion = null
                            showDiscussionEditor = true
                        }
                    )
                }
            }
        }
    } else {
        DiscussionFeedPane(
            discussionsState = discussionsState,
            filteredDiscussions = filteredDiscussions,
            searchQuery = searchQuery,
            replyCounts = replyCounts,
            likedPostIds = likedPostIds,
            selectedId = null,
            currentUserId = currentUserId,
            isGuest = isGuest,
            isAdmin = isAdmin,
            adminIds = adminIds,
            onSearchQueryChange = onSearchQueryChange,
            onCreateNewClick = {
                editingDiscussion = null
                showDiscussionEditor = true
            },
            onSelectPost = { selectedDiscussionId = it.id },
            onTogglePostLike = { post -> onTogglePostLike(post.id) },
            onEditPost = { post ->
                editingDiscussion = post
                showDiscussionEditor = true
            },
            onDeletePost = { post -> pendingDeleteDiscussion = post },
            onPreviewImage = { fullScreenImageBase64 = it },
            onLoadFileBase64 = onLoadFileBase64,
            onShowMessage = onShowMessage,
            documentAiState = documentAiState,
            onSummarizeDocument = onSummarizeDocument,
            onClearDocumentAi = onClearDocumentAi,
            modifier = modifier.fillMaxSize()
        )
    }

    if (showDiscussionEditor) {
        DiscussionEditorDialog(
            initialPost = editingDiscussion,
            isBusy = isBusy,
            onDismiss = {
                showDiscussionEditor = false
                editingDiscussion = null
            },
            onSave = { title, content, imageBase64, fileName, fileMimeType, fileSizeBytes, fileBase64, existingFileChunkCount ->
                onSaveDiscussion(
                    editingDiscussion?.id,
                    title,
                    content,
                    imageBase64,
                    fileName,
                    fileMimeType,
                    fileSizeBytes,
                    fileBase64,
                    existingFileChunkCount
                ) { savedId ->
                    showDiscussionEditor = false
                    editingDiscussion = null
                    if (!savedId.isNullOrBlank()) {
                        selectedDiscussionId = savedId
                    }
                }
            }
        )
    }

    editingReply?.let { replyToEdit ->
        DiscussionReplyEditDialog(
            reply = replyToEdit,
            isBusy = isPostingReply,
            onDismiss = { editingReply = null },
            onSave = { newText, newImageBase64, newFileName, newFileMimeType, newFileSizeBytes, newFileBase64, existingFileChunkCount ->
                onUpdateReply(
                    replyToEdit.discussionId.ifBlank { selectedDiscussion?.id ?: selectedDiscussionId.orEmpty() },
                    replyToEdit.id,
                    newText,
                    newImageBase64,
                    newFileName,
                    newFileMimeType,
                    newFileSizeBytes,
                    newFileBase64,
                    existingFileChunkCount
                ) {
                    editingReply = null
                }
            }
        )
    }

    pendingDeleteDiscussion?.let { postToDelete ->
        AlertDialog(
            onDismissRequest = { if (!isBusy) pendingDeleteDiscussion = null },
            title = { Text(tr("Padam Perbincangan?", "Delete Discussion?")) },
            text = {
                Text(
                    tr(
                        "Adakah anda pasti mahu memadam perbincangan \"${postToDelete.title}\" beserta semua balasannya?",
                        "Are you sure you want to delete \"${postToDelete.title}\" and all its replies?"
                    )
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    enabled = !isBusy,
                    onClick = {
                        val targetId = postToDelete.id
                        onDeleteDiscussion(targetId) {
                            pendingDeleteDiscussion = null
                            if (selectedDiscussionId == targetId) {
                                selectedDiscussionId = null
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_delete_discussion_button")
                ) {
                    Text(tr("Padam", "Delete"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteDiscussion = null },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("cancel_delete_discussion_button")
                ) {
                    Text(tr("Batal", "Cancel"))
                }
            }
        )
    }

    pendingDeleteReply?.let { replyToDelete ->
        AlertDialog(
            onDismissRequest = { if (!isBusy) pendingDeleteReply = null },
            title = { Text(tr("Padam Balasan?", "Delete Reply?")) },
            text = {
                Text(
                    tr(
                        "Balasan ini akan dipadamkan secara kekal.",
                        "This reply will be permanently deleted."
                    )
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    enabled = !isBusy,
                    onClick = {
                        onDeleteReply(
                            replyToDelete.discussionId.ifBlank { selectedDiscussion?.id ?: selectedDiscussionId.orEmpty() },
                            replyToDelete.id
                        ) {
                            pendingDeleteReply = null
                        }
                    },
                    modifier = Modifier.testTag("confirm_delete_reply_button")
                ) {
                    Text(tr("Padam", "Delete"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteReply = null },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("cancel_delete_reply_button")
                ) {
                    Text(tr("Batal", "Cancel"))
                }
            }
        )
    }

    fullScreenImageBase64?.let { b64 ->
        DiscussionImageViewerDialog(
            imageBase64 = b64,
            onDismiss = { fullScreenImageBase64 = null }
        )
    }
}

@Composable
private fun DiscussionFeedPane(
    discussionsState: UiState<List<DiscussionPost>>,
    filteredDiscussions: List<DiscussionPost>,
    searchQuery: String,
    replyCounts: Map<String, Int>,
    likedPostIds: Set<String>,
    selectedId: String?,
    currentUserId: String?,
    isGuest: Boolean,
    isAdmin: Boolean,
    adminIds: Set<String>,
    onSearchQueryChange: (String) -> Unit,
    onCreateNewClick: () -> Unit,
    onSelectPost: (DiscussionPost) -> Unit,
    onTogglePostLike: (DiscussionPost) -> Unit,
    onEditPost: (DiscussionPost) -> Unit,
    onDeletePost: (DiscussionPost) -> Unit,
    onPreviewImage: (String) -> Unit,
    onLoadFileBase64: (suspend (discussionId: String, replyId: String?) -> Result<String>)? = null,
    onShowMessage: (String) -> Unit,
    documentAiState: DocumentAiUiState = DocumentAiUiState(),
    onSummarizeDocument: ((documentKey: String, doc: ParsedDiscussionDocument, sampledPageBitmaps: List<Bitmap>) -> Unit)? = null,
    onClearDocumentAi: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    ExpressivePageHeader(
                        title = tr("Perbincangan Komuniti", "Community Discussions"),
                        subtitle = tr(
                            "Kongsi tajuk, idea, pautan, gambar & fail (PDF/DOCX/PPTX/TXT)",
                            "Share topics, links, photos & files (PDF/DOCX/PPTX/TXT)"
                        ),
                        trailing = if (!isGuest) {
                            {
                                Button(
                                    onClick = onCreateNewClick,
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .expressivePressScale()
                                        .testTag("discussions_new_topic_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = tr("Baharu", "New"),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        } else null
                    )

                    Spacer(Modifier.height(12.dp))

                    EditorialSearchBar(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        placeholder = tr(
                            "Cari tajuk, mesej atau penulis…",
                            "Search topic, message or author…"
                        ),
                        testTagName = "discussions_search_input",
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (isGuest) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = tr(
                                    "Log masuk dengan Google di tab Akaun untuk mencipta perbincangan, membalas, atau menghantar gambar.",
                                    "Sign in with Google in the Account tab to post topics, reply, or share photos."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            when (discussionsState) {
                is UiState.Loading -> Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    CircularProgressIndicator()
                }
                is UiState.Error -> Box(modifier = Modifier.weight(1f)) {
                    ErrorStateCard(message = discussionsState.message)
                }
                is UiState.Success -> {
                    if (filteredDiscussions.isEmpty()) {
                        EmptyBulletinState(
                            icon = Icons.Filled.Forum,
                            title = if (searchQuery.isNotBlank()) {
                                tr("Tiada Perbincangan Sepadan", "No Matching Discussions")
                            } else {
                                tr("Belum Ada Perbincangan Lagi", "No Discussions Yet")
                            },
                            description = if (searchQuery.isNotBlank()) {
                                tr(
                                    "Cuba kata kunci lain untuk mencari topik perbincangan.",
                                    "Try another keyword to search discussion topics."
                                )
                            } else {
                                tr(
                                    "Mulakan topik pertama untuk berbincang, berkongsi pautan, atau menghantar gambar bersama komuniti!",
                                    "Start the first topic to discuss, share links, or post images with the community!"
                                )
                            },
                            isAdmin = !isGuest && searchQuery.isBlank(),
                            primaryActionLabel = tr("Buat Perbincangan", "New Discussion"),
                            onPrimaryAction = onCreateNewClick,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = 92.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("discussions_feed_list")
                        ) {
                            items(filteredDiscussions, key = { it.id }) { post ->
                                DiscussionFeedCard(
                                    post = post,
                                    replyCount = replyCounts[post.id],
                                    isLiked = post.id in likedPostIds,
                                    isSelected = post.id == selectedId,
                                    currentUserId = currentUserId,
                                    isGuest = isGuest,
                                    isAdmin = isAdmin,
                                    adminIds = adminIds,
                                    onClick = { onSelectPost(post) },
                                    onToggleLike = { onTogglePostLike(post) },
                                    onEdit = { onEditPost(post) },
                                    onDelete = { onDeletePost(post) },
                                    onPreviewImage = onPreviewImage,
                                    onLoadFileBase64 = onLoadFileBase64,
                                    onShowMessage = onShowMessage,
                                    documentAiState = documentAiState,
                                    onSummarizeDocument = onSummarizeDocument,
                                    onClearDocumentAi = onClearDocumentAi
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!isGuest) {
            FloatingActionButton(
                onClick = onCreateNewClick,
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .expressivePressScale()
                    .testTag("discussions_fab_create")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = tr("Buat Perbincangan Baharu", "Create New Discussion")
                )
            }
        }
    }
}

@Composable
private fun DiscussionFeedCard(
    post: DiscussionPost,
    replyCount: Int?,
    isLiked: Boolean,
    isSelected: Boolean,
    currentUserId: String?,
    isGuest: Boolean,
    isAdmin: Boolean,
    adminIds: Set<String>,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPreviewImage: (String) -> Unit,
    onLoadFileBase64: (suspend (discussionId: String, replyId: String?) -> Result<String>)? = null,
    onShowMessage: (String) -> Unit,
    documentAiState: DocumentAiUiState = DocumentAiUiState(),
    onSummarizeDocument: ((documentKey: String, doc: ParsedDiscussionDocument, sampledPageBitmaps: List<Bitmap>) -> Unit)? = null,
    onClearDocumentAi: (() -> Unit)? = null
) {
    val lang = LocalAppLanguage.current
    val resolvedName = post.authorName.trim().ifBlank { "ALKITAB by raxx User" }
    val isOwnPost = !isGuest && !currentUserId.isNullOrBlank() && post.authorId == currentUserId
    val isPostByAdmin = post.authorId.isNotBlank() &&
        (post.authorId in adminIds || (isAdmin && isOwnPost))
    val canDelete = !isGuest && (isOwnPost || isAdmin)
    val initials = resolvedName
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "AR" }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            }
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .expressivePressScale(pressedScale = 0.985f)
            .testTag("discussion_card_${post.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = resolvedName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isPostByAdmin) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "Admin",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (isOwnPost && !isPostByAdmin) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = tr("Anda", "You"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (post.edited) {
                            Text(
                                text = tr("(Diedit)", "(Edited)"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (post.createdAt != null) {
                        Text(
                            text = formatIndonesianTimestamp(post.createdAt, lang),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                        )
                    }
                }

                if (isOwnPost || canDelete) {
                    var cardMenuExpanded by remember(post.id) { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { cardMenuExpanded = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("discussion_card_menu_button_${post.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreHoriz,
                                contentDescription = tr("Pilihan perbincangan", "Discussion options"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = cardMenuExpanded,
                            onDismissRequest = { cardMenuExpanded = false }
                        ) {
                            if (isOwnPost) {
                                DropdownMenuItem(
                                    text = { Text(tr("Edit", "Edit")) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        cardMenuExpanded = false
                                        onEdit()
                                    },
                                    modifier = Modifier.testTag("edit_discussion_card_${post.id}")
                                )
                            }
                            if (canDelete) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = tr("Padam", "Delete"),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        cardMenuExpanded = false
                                        onDelete()
                                    },
                                    modifier = Modifier.testTag("delete_discussion_card_${post.id}")
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Text(
                text = post.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (post.content.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                LinkifiedText(
                    text = post.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val hasLinks = remember(post.content) { extractUrlsFromText(post.content).isNotEmpty() }
                if (hasLinks) {
                    Spacer(Modifier.height(8.dp))
                    ClickableLinkPills(text = post.content)
                }
            }

            if (!post.imageBase64.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                DiscussionCompressedImagePreview(
                    imageBase64 = post.imageBase64,
                    maxHeightDp = 200,
                    onClick = { onPreviewImage(post.imageBase64) }
                )
            }

            if ((!post.fileBase64.isNullOrBlank() || post.fileChunkCount > 0) && !post.fileName.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                DiscussionFileAttachmentCard(
                    fileName = post.fileName,
                    fileMimeType = post.fileMimeType,
                    fileSizeBytes = post.fileSizeBytes,
                    fileBase64 = post.fileBase64,
                    fileChunkCount = post.fileChunkCount,
                    onResolveFileBase64 = onLoadFileBase64?.let { loader ->
                        { loader(post.id, null) }
                    },
                    onShowMessage = onShowMessage,
                    compact = true,
                    documentAiState = documentAiState,
                    onSummarizeDocument = onSummarizeDocument,
                    onClearDocumentAi = onClearDocumentAi
                )
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Spacer(Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ChatBubbleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (replyCount != null) {
                                    tr("$replyCount balasan", "$replyCount replies")
                                } else {
                                    tr("Buka topik", "Open topic")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    val cardLoveContentDescription = if (isLiked) {
                        tr("Batal suka perbincangan", "Unlike discussion")
                    } else {
                        tr("Suka perbincangan", "Like discussion")
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(onClick = onToggleLike)
                            .padding(horizontal = 8.dp)
                            .semantics(mergeDescendants = true) {
                                contentDescription = cardLoveContentDescription
                            }
                            .testTag("love_discussion_card_${post.id}")
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = null,
                            tint = if (isLiked) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(19.dp)
                        )
                        if (post.likesCount > 0L) {
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "${post.likesCount}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isLiked) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscussionDetailPane(
    post: DiscussionPost,
    repliesState: UiState<List<DiscussionReply>>,
    isPostLiked: Boolean,
    likedReplyKeys: Set<String>,
    isPostingReply: Boolean,
    currentUserId: String?,
    isGuest: Boolean,
    isAdmin: Boolean,
    adminIds: Set<String>,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onTogglePostLike: () -> Unit,
    onToggleReplyLike: (String) -> Unit,
    onEditPost: () -> Unit,
    onDeletePost: () -> Unit,
    onPostReply: (
        discussionId: String,
        text: String,
        imageBase64: String?,
        fileName: String?,
        fileMimeType: String?,
        fileSizeBytes: Long?,
        fileBase64: String?,
        parentReplyId: String?,
        replyToAuthorName: String?,
        onComplete: () -> Unit
    ) -> Unit,
    onEditReply: (DiscussionReply) -> Unit,
    onDeleteReply: (DiscussionReply) -> Unit,
    onPreviewImage: (String) -> Unit,
    onLoadFileBase64: (suspend (discussionId: String, replyId: String?) -> Result<String>)? = null,
    onShowMessage: (String) -> Unit,
    discussionAiState: DiscussionAiUiState,
    onSummarizeDiscussion: (DiscussionPost, List<DiscussionReply>) -> Unit,
    onClearDiscussionAi: () -> Unit,
    documentAiState: DocumentAiUiState = DocumentAiUiState(),
    onSummarizeDocument: ((documentKey: String, doc: ParsedDiscussionDocument, sampledPageBitmaps: List<Bitmap>) -> Unit)? = null,
    onClearDocumentAi: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val inputFocusRequester = remember { FocusRequester() }

    var replyText by rememberSaveable(post.id) { mutableStateOf("") }
    var replyImageBase64 by remember(post.id) { mutableStateOf<String?>(null) }
    var replyImageSizeKb by remember(post.id) { mutableStateOf<Int?>(null) }
    var replyAttachedFile by remember(post.id) { mutableStateOf<EncodedDiscussionFile?>(null) }
    var replyTarget by remember(post.id) { mutableStateOf<DiscussionReplyTarget?>(null) }
    var autoExpandRequest by remember(post.id) { mutableStateOf<Pair<String, Int>?>(null) }

    val resolvedName = post.authorName.trim().ifBlank { "ALKITAB by raxx User" }
    val isOwnPost = !isGuest && !currentUserId.isNullOrBlank() && post.authorId == currentUserId
    val isPostByAdmin = post.authorId.isNotBlank() &&
        (post.authorId in adminIds || (isAdmin && isOwnPost))
    val canDelete = !isGuest && (isOwnPost || isAdmin)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = {
                Text(
                    text = tr("Utas Perbincangan", "Discussion Thread"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                if (showBackButton) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("discussion_detail_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back)
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            )
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val initials = resolvedName
                            .split(" ")
                            .filter { it.isNotBlank() }
                            .take(2)
                            .joinToString("") { it.first().uppercaseChar().toString() }
                            .ifBlank { "AR" }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = resolvedName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (isPostByAdmin) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "Admin",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (isOwnPost && !isPostByAdmin) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = tr("Anda", "You"),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (post.edited) {
                                    Text(
                                        text = tr("(Diedit)", "(Edited)"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (post.createdAt != null) {
                                Text(
                                    text = formatIndonesianTimestamp(post.createdAt, lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                                )
                            }
                        }

                        if (isOwnPost || canDelete) {
                            var detailMenuExpanded by remember(post.id) { mutableStateOf(false) }
                            Box {
                                IconButton(
                                    onClick = { detailMenuExpanded = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("discussion_detail_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MoreHoriz,
                                        contentDescription = tr("Pilihan topik", "Topic options"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = detailMenuExpanded,
                                    onDismissRequest = { detailMenuExpanded = false }
                                ) {
                                    if (isOwnPost) {
                                        DropdownMenuItem(
                                            text = { Text(tr("Edit", "Edit")) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.Edit,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                detailMenuExpanded = false
                                                onEditPost()
                                            },
                                            modifier = Modifier.testTag("discussion_detail_edit")
                                        )
                                    }
                                    if (canDelete) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = tr("Padam", "Delete"),
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.Delete,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            onClick = {
                                                detailMenuExpanded = false
                                                onDeletePost()
                                            },
                                            modifier = Modifier.testTag("discussion_detail_delete")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    SelectionContainer {
                        Text(
                            text = post.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (post.content.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        SelectionContainer {
                            LinkifiedText(
                                text = post.content,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                            )
                        }
                        val hasLinks = remember(post.content) { extractUrlsFromText(post.content).isNotEmpty() }
                        if (hasLinks) {
                            Spacer(Modifier.height(10.dp))
                            ClickableLinkPills(text = post.content)
                        }
                    }

                    if (!post.imageBase64.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        DiscussionCompressedImagePreview(
                            imageBase64 = post.imageBase64,
                            maxHeightDp = 280,
                            onClick = { onPreviewImage(post.imageBase64) }
                        )
                    }

                    if ((!post.fileBase64.isNullOrBlank() || post.fileChunkCount > 0) && !post.fileName.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        DiscussionFileAttachmentCard(
                            fileName = post.fileName,
                            fileMimeType = post.fileMimeType,
                            fileSizeBytes = post.fileSizeBytes,
                            fileBase64 = post.fileBase64,
                            fileChunkCount = post.fileChunkCount,
                            onResolveFileBase64 = onLoadFileBase64?.let { loader ->
                                { loader(post.id, null) }
                            },
                            onShowMessage = onShowMessage,
                            compact = false,
                            documentAiState = documentAiState,
                            onSummarizeDocument = onSummarizeDocument,
                            onClearDocumentAi = onClearDocumentAi
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = {
                                if (isGuest) {
                                    onShowMessage(
                                        AppLanguageManager.tr(
                                            "Log masuk dengan akaun Google di tab Akaun untuk membalas perbincangan.",
                                            "Sign in with Google in the Account tab to reply to discussions."
                                        )
                                    )
                                } else {
                                    replyTarget = null
                                    runCatching { inputFocusRequester.requestFocus() }
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("discussion_detail_reply")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Reply,
                                contentDescription = tr("Balas topik", "Reply to topic"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        val detailLoveContentDescription = if (isPostLiked) {
                            tr("Batal suka perbincangan", "Unlike discussion")
                        } else {
                            tr("Suka perbincangan", "Like discussion")
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(onClick = onTogglePostLike)
                                .padding(horizontal = 10.dp)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = detailLoveContentDescription
                                }
                                .testTag("love_discussion_detail_${post.id}")
                        ) {
                            Icon(
                                imageVector = if (isPostLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = null,
                                tint = if (isPostLiked) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            if (post.likesCount > 0L) {
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "${post.likesCount}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isPostLiked) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            val currentReplies = (repliesState as? UiState.Success)?.data ?: emptyList()
            DiscussionAiSummarySection(
                discussionId = post.id,
                replyCount = currentReplies.size,
                isRepliesLoading = repliesState is UiState.Loading,
                aiState = discussionAiState,
                onSummarize = { onSummarizeDiscussion(post, currentReplies) },
                onClear = onClearDiscussionAi,
                onCopyResult = { summaryText ->
                    clipboard.setText(AnnotatedString(summaryText))
                    onShowMessage(
                        AppLanguageManager.tr(
                            "Ringkasan AI disalin.",
                            "AI summary copied."
                        )
                    )
                }
            )

            Spacer(Modifier.height(16.dp))

            DiscussionRepliesTreeSection(
                discussionId = post.id,
                repliesState = repliesState,
                currentUserId = currentUserId,
                isGuest = isGuest,
                isAdmin = isAdmin,
                adminIds = adminIds,
                likedReplyKeys = likedReplyKeys,
                autoExpandRequest = autoExpandRequest,
                onReplyClick = { target ->
                    replyTarget = target
                    runCatching { inputFocusRequester.requestFocus() }
                },
                onToggleReplyLike = onToggleReplyLike,
                onEditReply = onEditReply,
                onDeleteReply = onDeleteReply,
                onPreviewImage = onPreviewImage,
                onLoadFileBase64 = onLoadFileBase64,
                onShowMessage = onShowMessage,
                documentAiState = documentAiState,
                onSummarizeDocument = onSummarizeDocument,
                onClearDocumentAi = onClearDocumentAi
            )

            Spacer(Modifier.height(16.dp))
        }

        DiscussionReplyComposerBar(
            replyText = replyText,
            onReplyTextChange = { replyText = it },
            attachedImageBase64 = replyImageBase64,
            attachedImageSizeKb = replyImageSizeKb,
            onAttachedImageChange = { b64, kb ->
                replyImageBase64 = b64
                replyImageSizeKb = kb
            },
            attachedFile = replyAttachedFile,
            onAttachedFileChange = { replyAttachedFile = it },
            replyTarget = replyTarget,
            onClearReplyTarget = { replyTarget = null },
            isGuest = isGuest,
            isPosting = isPostingReply,
            onSendClick = {
                val target = replyTarget
                val file = replyAttachedFile
                onPostReply(
                    post.id,
                    replyText,
                    replyImageBase64,
                    file?.fileName,
                    file?.fileMimeType,
                    file?.originalSizeBytes,
                    file?.encodedBase64,
                    target?.parentReplyId,
                    target?.replyToAuthorName
                ) {
                    val expandTarget = target?.parentReplyId.orEmpty()
                    autoExpandRequest = expandTarget to ((autoExpandRequest?.second ?: 0) + 1)
                    replyText = ""
                    replyImageBase64 = null
                    replyImageSizeKb = null
                    replyAttachedFile = null
                    replyTarget = null
                    if (target?.parentReplyId == null) {
                        scope.launch {
                            scrollState.animateScrollTo(scrollState.maxValue)
                        }
                    }
                }
            },
            onShowError = onShowMessage,
            inputFocusRequester = inputFocusRequester
        )
    }
}
