package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.graphics.Bitmap
import com.example.data.DiscussionPost
import com.example.data.DiscussionReply
import com.example.data.ImageUtils
import com.example.data.ParsedDiscussionDocument
import com.example.data.UiState
import com.example.data.rememberBase64ImageBitmap
import com.example.ui.i18n.AppLanguageManager
import com.example.viewmodel.DocumentAiUiState
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import kotlinx.coroutines.launch
import java.net.URI

private const val DISCUSSION_POST_IMAGE_MAX_B64 = 800_000
private const val DISCUSSION_POST_IMAGE_MAX_DIM = 1920
private const val DISCUSSION_REPLY_IMAGE_MAX_B64 = 800_000
private const val DISCUSSION_REPLY_IMAGE_MAX_DIM = 1920
private const val MAX_VISIBLE_THREAD_DEPTH = 4
private const val MAX_COLLAPSED_NESTED_BRANCH_CHILDREN = 2
private val THREAD_INDENT_STEP = 20.dp
private val THREAD_RAIL_OFFSET = 11.dp

private val DISCUSSION_URL_REGEX = Regex(
    pattern = """((?:https?://|www\.)[^\s<>"{}|\\^`\[\]]+)""",
    option = RegexOption.IGNORE_CASE
)

data class DiscussionReplyTarget(
    val parentReplyId: String,
    val replyToAuthorName: String
)

sealed interface DiscussionThreadRow {
    val stableKey: String
    val depth: Int
    val ancestorContinues: List<Boolean>
    val hasNextSibling: Boolean

    data class ReplyRow(
        override val stableKey: String,
        val nodeId: String,
        val rootBranchId: String,
        val reply: DiscussionReply?,
        override val depth: Int,
        override val ancestorContinues: List<Boolean>,
        override val hasNextSibling: Boolean,
        val hasVisibleChildren: Boolean,
        val directChildrenCount: Int,
        val descendantCount: Int,
        val isCollapsed: Boolean
    ) : DiscussionThreadRow

    data class CollapsedBranchRow(
        override val stableKey: String,
        val parentNodeId: String,
        val hiddenReplyCount: Int,
        override val depth: Int,
        override val ancestorContinues: List<Boolean>,
        override val hasNextSibling: Boolean
    ) : DiscussionThreadRow

    data class LessRepliesRow(
        override val stableKey: String,
        val parentNodeId: String,
        override val depth: Int,
        override val ancestorContinues: List<Boolean>,
        override val hasNextSibling: Boolean
    ) : DiscussionThreadRow
}

private data class RawDiscussionTreeNode(
    val nodeId: String,
    val reply: DiscussionReply?,
    val children: MutableList<RawDiscussionTreeNode> = mutableListOf()
)

private sealed interface VisibleDiscussionTreeItem {
    val stableKey: String
    val children: List<VisibleDiscussionTreeItem>

    data class ReplyItem(
        override val stableKey: String,
        val nodeId: String,
        val rootBranchId: String,
        val reply: DiscussionReply?,
        val directChildrenCount: Int,
        val descendantCount: Int,
        val isCollapsed: Boolean,
        override val children: List<VisibleDiscussionTreeItem>
    ) : VisibleDiscussionTreeItem

    data class CollapsedBranchItem(
        override val stableKey: String,
        val parentNodeId: String,
        val hiddenReplyCount: Int
    ) : VisibleDiscussionTreeItem {
        override val children: List<VisibleDiscussionTreeItem> = emptyList()
    }

    data class LessRepliesItem(
        override val stableKey: String,
        val parentNodeId: String
    ) : VisibleDiscussionTreeItem {
        override val children: List<VisibleDiscussionTreeItem> = emptyList()
    }
}

fun extractUrlsFromText(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    return DISCUSSION_URL_REGEX.findAll(text)
        .mapNotNull { match ->
            var raw = match.value
            while (raw.isNotEmpty() && raw.last() in listOf('.', ',', '!', '?', ';', ':', ')', ']', '"', '\'')) {
                raw = raw.dropLast(1)
            }
            if (raw.isBlank()) null
            else if (raw.startsWith("www.", ignoreCase = true)) "https://$raw"
            else raw
        }
        .distinct()
        .toList()
}

private fun formatLinkChipLabel(url: String): String {
    return runCatching {
        val parsed = URI(url)
        val host = parsed.host?.removePrefix("www.") ?: url
        val path = parsed.path?.takeIf { it.isNotBlank() && it != "/" }.orEmpty()
        val combined = "$host$path"
        if (combined.length > 42) combined.take(39) + "…" else combined
    }.getOrElse {
        if (url.length > 42) url.take(39) + "…" else url
    }
}

@Composable
fun ClickableLinkPills(
    text: String,
    modifier: Modifier = Modifier
) {
    val urls = remember(text) { extractUrlsFromText(text).take(3) }
    if (urls.isEmpty()) return
    val uriHandler = LocalUriHandler.current

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        urls.forEach { url ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        runCatching { uriHandler.openUri(url) }
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Link,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = formatLinkChipLabel(url),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Filled.OpenInNew,
                        contentDescription = tr("Buka pautan", "Open link"),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DiscussionCompressedImagePreview(
    imageBase64: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    maxHeightDp: Int = 220
) {
    val bitmap = rememberBase64ImageBitmap(imageBase64) ?: return
    Surface(
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = tr("Gambar lampiran perbincangan", "Discussion attached image"),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = maxHeightDp.dp)
        )
    }
}

@Composable
fun DiscussionImageViewerDialog(
    imageBase64: String,
    onDismiss: () -> Unit
) {
    val bitmap = rememberBase64ImageBitmap(imageBase64)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(onClick = onDismiss)
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = tr("Pratonton gambar penuh", "Full image preview"),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(48.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = tr("Tutup pratonton", "Close preview"),
                        tint = Color.White,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

fun findAncestorIdsForReply(replies: List<DiscussionReply>, targetReplyId: String?): List<String> {
    if (targetReplyId.isNullOrBlank() || replies.isEmpty()) return emptyList()
    val byId = replies.associateBy { it.id }
    val ancestors = mutableListOf<String>()
    var currentId: String? = targetReplyId
    val visited = mutableSetOf<String>()
    while (!currentId.isNullOrBlank() && visited.add(currentId)) {
        ancestors += currentId
        val current = byId[currentId] ?: break
        currentId = current.parentReplyId?.takeIf { it.isNotBlank() }
    }
    return ancestors
}

fun buildDiscussionReplyTree(
    replies: List<DiscussionReply>,
    collapsedBranchIds: Set<String>,
    expandedBranchParentIds: Set<String> = emptySet()
): List<DiscussionThreadRow> {
    if (replies.isEmpty()) return emptyList()

    val byId = replies.associateBy { it.id }
    val nodeMap = linkedMapOf<String, RawDiscussionTreeNode>()
    val rootNodes = mutableListOf<RawDiscussionTreeNode>()

    val sortedReplies = replies.sortedWith(
        compareBy<DiscussionReply> { (it.createdAt ?: it.updatedAt)?.seconds ?: Long.MAX_VALUE }
            .thenBy { (it.createdAt ?: it.updatedAt)?.nanoseconds ?: Int.MAX_VALUE }
    )

    sortedReplies.forEach { reply ->
        nodeMap[reply.id] = RawDiscussionTreeNode(nodeId = reply.id, reply = reply)
    }

    sortedReplies.forEach { reply ->
        val node = nodeMap[reply.id] ?: return@forEach
        val parentId = reply.parentReplyId?.takeIf { it.isNotBlank() }
        if (parentId == null) {
            rootNodes += node
        } else if (byId.containsKey(parentId)) {
            nodeMap[parentId]?.children?.add(node)
        } else {
            val orphanRoot = nodeMap.getOrPut(parentId) {
                RawDiscussionTreeNode(nodeId = parentId, reply = null).also { rootNodes += it }
            }
            orphanRoot.children.add(node)
        }
    }

    val descendantCache = mutableMapOf<String, Int>()
    fun countDescendants(node: RawDiscussionTreeNode): Int {
        descendantCache[node.nodeId]?.let { return it }
        var total = node.children.size
        node.children.forEach { child ->
            total += countDescendants(child)
        }
        descendantCache[node.nodeId] = total
        return total
    }

    fun buildVisibleItem(
        node: RawDiscussionTreeNode,
        rootBranchId: String
    ): VisibleDiscussionTreeItem.ReplyItem {
        val totalNested = countDescendants(node)
        val isNodeCollapsed = node.nodeId in collapsedBranchIds
        val visibleChildren = if (isNodeCollapsed || node.children.isEmpty()) {
            emptyList()
        } else if (node.nodeId !in expandedBranchParentIds &&
            node.children.size > MAX_COLLAPSED_NESTED_BRANCH_CHILDREN
        ) {
            val shown = node.children.take(MAX_COLLAPSED_NESTED_BRANCH_CHILDREN)
            val hidden = node.children.drop(MAX_COLLAPSED_NESTED_BRANCH_CHILDREN)
            val hiddenCount = hidden.sumOf { 1 + countDescendants(it) }
            shown.map { child ->
                buildVisibleItem(child, rootBranchId)
            } + VisibleDiscussionTreeItem.CollapsedBranchItem(
                stableKey = "collapsed_branch_${node.nodeId}",
                parentNodeId = node.nodeId,
                hiddenReplyCount = hiddenCount
            )
        } else {
            val allChildren = node.children.map { child ->
                buildVisibleItem(child, rootBranchId)
            }
            if (node.children.size > MAX_COLLAPSED_NESTED_BRANCH_CHILDREN) {
                allChildren + VisibleDiscussionTreeItem.LessRepliesItem(
                    stableKey = "less_replies_${node.nodeId}",
                    parentNodeId = node.nodeId
                )
            } else {
                allChildren
            }
        }
        return VisibleDiscussionTreeItem.ReplyItem(
            stableKey = node.nodeId,
            nodeId = node.nodeId,
            rootBranchId = rootBranchId,
            reply = node.reply,
            directChildrenCount = node.children.size,
            descendantCount = totalNested,
            isCollapsed = isNodeCollapsed,
            children = visibleChildren
        )
    }

    val rows = mutableListOf<DiscussionThreadRow>()
    fun flatten(
        item: VisibleDiscussionTreeItem,
        depth: Int,
        ancestorContinues: List<Boolean>,
        hasNextSibling: Boolean
    ) {
        val visibleDepth = depth.coerceAtMost(MAX_VISIBLE_THREAD_DEPTH)
        val trimmedAncestors = ancestorContinues.take((visibleDepth - 1).coerceAtLeast(0))
        when (item) {
            is VisibleDiscussionTreeItem.ReplyItem -> {
                val childCount = item.children.size
                rows += DiscussionThreadRow.ReplyRow(
                    stableKey = item.stableKey,
                    nodeId = item.nodeId,
                    rootBranchId = item.rootBranchId,
                    reply = item.reply,
                    depth = depth,
                    ancestorContinues = trimmedAncestors,
                    hasNextSibling = hasNextSibling,
                    hasVisibleChildren = childCount > 0,
                    directChildrenCount = item.directChildrenCount,
                    descendantCount = item.descendantCount,
                    isCollapsed = item.isCollapsed
                )
                val nextAncestors = when {
                    depth == 0 -> emptyList()
                    depth < MAX_VISIBLE_THREAD_DEPTH -> trimmedAncestors + hasNextSibling
                    else -> trimmedAncestors
                }
                item.children.forEachIndexed { index, child ->
                    val childHasNext = index < childCount - 1
                    val effectiveHasNext = if (depth >= MAX_VISIBLE_THREAD_DEPTH) {
                        childHasNext || hasNextSibling
                    } else {
                        childHasNext
                    }
                    flatten(child, depth + 1, nextAncestors, effectiveHasNext)
                }
            }

            is VisibleDiscussionTreeItem.CollapsedBranchItem -> {
                rows += DiscussionThreadRow.CollapsedBranchRow(
                    stableKey = item.stableKey,
                    parentNodeId = item.parentNodeId,
                    hiddenReplyCount = item.hiddenReplyCount,
                    depth = depth,
                    ancestorContinues = trimmedAncestors,
                    hasNextSibling = hasNextSibling
                )
            }

            is VisibleDiscussionTreeItem.LessRepliesItem -> {
                rows += DiscussionThreadRow.LessRepliesRow(
                    stableKey = item.stableKey,
                    parentNodeId = item.parentNodeId,
                    depth = depth,
                    ancestorContinues = trimmedAncestors,
                    hasNextSibling = hasNextSibling
                )
            }
        }
    }

    rootNodes.forEach { root ->
        flatten(
            item = buildVisibleItem(root, root.nodeId),
            depth = 0,
            ancestorContinues = emptyList(),
            hasNextSibling = false
        )
    }
    return rows
}

@Composable
fun DiscussionRepliesTreeSection(
    discussionId: String,
    repliesState: UiState<List<DiscussionReply>>,
    currentUserId: String?,
    isGuest: Boolean,
    isAdmin: Boolean,
    adminIds: Set<String> = emptySet(),
    likedReplyKeys: Set<String> = emptySet(),
    autoExpandRequest: Pair<String, Int>? = null,
    onReplyClick: (DiscussionReplyTarget) -> Unit,
    onToggleReplyLike: (String) -> Unit,
    onEditReply: (DiscussionReply) -> Unit,
    onDeleteReply: (DiscussionReply) -> Unit,
    onPreviewImage: (String) -> Unit,
    onLoadFileBase64: (suspend (discussionId: String, replyId: String?) -> Result<String>)? = null,
    onShowMessage: (String) -> Unit,
    documentAiState: DocumentAiUiState = DocumentAiUiState(),
    onSummarizeDocument: ((documentKey: String, doc: ParsedDiscussionDocument, sampledPageBitmaps: List<Bitmap>) -> Unit)? = null,
    onClearDocumentAi: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val replies = (repliesState as? UiState.Success)?.data ?: emptyList()
    var collapsedBranchIds by remember(discussionId) { mutableStateOf(emptySet<String>()) }
    var expandedBranchParentIds by remember(discussionId) { mutableStateOf(emptySet<String>()) }
    var lastHandledExpandSeq by remember(discussionId) { mutableStateOf(0) }

    LaunchedEffect(autoExpandRequest, replies) {
        val req = autoExpandRequest
        if (req != null && req.second != lastHandledExpandSeq) {
            val targetId = req.first
            if (targetId.isBlank()) {
                lastHandledExpandSeq = req.second
            } else if (replies.isNotEmpty()) {
                val ancestorIds = findAncestorIdsForReply(replies, targetId).toSet()
                if (ancestorIds.isNotEmpty()) {
                    collapsedBranchIds = collapsedBranchIds - ancestorIds
                    expandedBranchParentIds = expandedBranchParentIds + ancestorIds
                    lastHandledExpandSeq = req.second
                }
            }
        }
    }

    val rows = remember(replies, collapsedBranchIds, expandedBranchParentIds) {
        buildDiscussionReplyTree(replies, collapsedBranchIds, expandedBranchParentIds)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("discussion_replies_section")
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Forum,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = tr(
                    "Balasan Perbincangan (${replies.size})",
                    "Discussion Replies (${replies.size})"
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (repliesState) {
            is UiState.Loading -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp)
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            is UiState.Error -> {
                Text(
                    text = repliesState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            is UiState.Success -> {
                if (rows.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tr(
                                "Belum ada balasan lagi. Jadilah yang pertama membalas atau berkongsi pautan dan gambar!",
                                "No replies yet. Be the first to reply or share a link and photo!"
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        rows.forEachIndexed { index, row ->
                            when (row) {
                                is DiscussionThreadRow.ReplyRow -> {
                                    val replyCompositeKey = row.reply?.let { "${it.discussionId.ifBlank { discussionId }}__${it.id}" }
                                    DiscussionTreeReplyRow(
                                        discussionId = discussionId,
                                        row = row,
                                        isFirstRoot = index == 0 && row.depth == 0,
                                        currentUserId = currentUserId,
                                        isGuest = isGuest,
                                        isAdmin = isAdmin,
                                        adminIds = adminIds,
                                        isReplyLiked = replyCompositeKey != null && replyCompositeKey in likedReplyKeys,
                                        onToggleCollapse = {
                                            collapsedBranchIds = if (row.nodeId in collapsedBranchIds) {
                                                collapsedBranchIds - row.nodeId
                                            } else {
                                                collapsedBranchIds + row.nodeId
                                            }
                                        },
                                        onReplyClick = onReplyClick,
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
                                }

                                is DiscussionThreadRow.CollapsedBranchRow -> {
                                    DiscussionCollapsedBranchRow(
                                        row = row,
                                        onExpand = {
                                            expandedBranchParentIds = expandedBranchParentIds + row.parentNodeId
                                        }
                                    )
                                }

                                is DiscussionThreadRow.LessRepliesRow -> {
                                    DiscussionLessRepliesRow(
                                        row = row,
                                        onCollapse = {
                                            expandedBranchParentIds = expandedBranchParentIds - row.parentNodeId
                                        }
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

@Composable
private fun rememberThreadRailColors(): List<Color> {
    val colorScheme = MaterialTheme.colorScheme
    return remember(colorScheme) {
        listOf(
            colorScheme.primary.copy(alpha = 0.80f),
            colorScheme.secondary.copy(alpha = 0.84f),
            colorScheme.tertiary.copy(alpha = 0.84f),
            lerp(colorScheme.primary, colorScheme.tertiary, 0.5f).copy(alpha = 0.78f)
        )
    }
}

@Composable
private fun CurvedThreadRailCanvas(
    visibleDepth: Int,
    ancestorContinues: List<Boolean>,
    hasNextSibling: Boolean,
    hasVisibleChildren: Boolean,
    elbowOffsetYDp: Float,
    childStemStartYDp: Float,
    railColors: List<Color>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 2.dp.toPx()
        val indentPx = THREAD_INDENT_STEP.toPx()
        val railOffsetPx = THREAD_RAIL_OFFSET.toPx()
        val elbowY = elbowOffsetYDp.dp.toPx().coerceAtMost(size.height * 0.7f)
        val radiusPx = 10.dp.toPx()
        fun colorForLevel(level: Int): Color = railColors[level.coerceAtLeast(0) % railColors.size]

        // 1. Draw vertical continuation rails for deeper ancestors
        for (level in 0 until (visibleDepth - 1).coerceAtLeast(0)) {
            if (ancestorContinues.getOrNull(level) == true) {
                val x = level * indentPx + railOffsetPx
                drawLine(
                    color = colorForLevel(level),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }
        }

        // 2. Draw curved elbow from direct parent rail into this row
        if (visibleDepth > 0) {
            val parentRailIndex = visibleDepth - 1
            val parentColor = colorForLevel(parentRailIndex)
            val railX = parentRailIndex * indentPx + railOffsetPx
            val targetX = (visibleDepth * indentPx - 4.dp.toPx()).coerceAtLeast(railX + radiusPx)
            val cornerR = radiusPx.coerceAtMost((targetX - railX) * 0.85f).coerceAtMost(elbowY)

            if (hasNextSibling) {
                drawLine(
                    color = parentColor,
                    start = Offset(railX, 0f),
                    end = Offset(railX, size.height),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            } else {
                drawLine(
                    color = parentColor,
                    start = Offset(railX, 0f),
                    end = Offset(railX, (elbowY - cornerR).coerceAtLeast(0f)),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }

            val elbowPath = Path().apply {
                moveTo(railX, (elbowY - cornerR).coerceAtLeast(0f))
                quadraticTo(railX, elbowY, railX + cornerR, elbowY)
                lineTo(targetX, elbowY)
            }
            drawPath(
                path = elbowPath,
                color = parentColor,
                style = Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        // 3. Draw vertical stem below this node's avatar down to its first visible child
        if (hasVisibleChildren && visibleDepth < MAX_VISIBLE_THREAD_DEPTH) {
            val childRailX = visibleDepth * indentPx + railOffsetPx
            val stemStartY = childStemStartYDp.dp.toPx().coerceAtMost(size.height)
            if (stemStartY < size.height) {
                drawLine(
                    color = colorForLevel(visibleDepth),
                    start = Offset(childRailX, stemStartY),
                    end = Offset(childRailX, size.height),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun DiscussionTreeReplyRow(
    discussionId: String,
    row: DiscussionThreadRow.ReplyRow,
    isFirstRoot: Boolean,
    currentUserId: String?,
    isGuest: Boolean,
    isAdmin: Boolean,
    adminIds: Set<String>,
    isReplyLiked: Boolean,
    onToggleCollapse: () -> Unit,
    onReplyClick: (DiscussionReplyTarget) -> Unit,
    onToggleReplyLike: (String) -> Unit,
    onEditReply: (DiscussionReply) -> Unit,
    onDeleteReply: (DiscussionReply) -> Unit,
    onPreviewImage: (String) -> Unit,
    onLoadFileBase64: (suspend (discussionId: String, replyId: String?) -> Result<String>)? = null,
    onShowMessage: (String) -> Unit,
    documentAiState: DocumentAiUiState = DocumentAiUiState(),
    onSummarizeDocument: ((documentKey: String, doc: ParsedDiscussionDocument, sampledPageBitmaps: List<Bitmap>) -> Unit)? = null,
    onClearDocumentAi: (() -> Unit)? = null
) {
    val lang = LocalAppLanguage.current
    val visibleDepth = row.depth.coerceAtMost(MAX_VISIBLE_THREAD_DEPTH)
    val railColors = rememberThreadRailColors()
    val topSpacing = if (row.depth == 0 && !isFirstRoot) 14.dp else 6.dp
    val elbowY = topSpacing + 18.dp
    val childStemStartY = topSpacing + 36.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        CurvedThreadRailCanvas(
            visibleDepth = visibleDepth,
            ancestorContinues = row.ancestorContinues,
            hasNextSibling = row.hasNextSibling,
            hasVisibleChildren = row.hasVisibleChildren,
            elbowOffsetYDp = elbowY.value,
            childStemStartYDp = childStemStartY.value,
            railColors = railColors,
            modifier = Modifier.fillMaxSize()
        )

        val reply = row.reply
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = THREAD_INDENT_STEP * visibleDepth,
                    top = topSpacing,
                    bottom = 6.dp
                )
        ) {
            if (reply == null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = tr("[Balasan telah dipadam]", "[Reply deleted]"),
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (row.descendantCount > 0) {
                            BranchCollapseChip(
                                isCollapsed = row.isCollapsed,
                                descendantCount = row.descendantCount,
                                onClick = onToggleCollapse
                            )
                        }
                    }
                }
            } else {
                val resolvedName = reply.authorName.trim().ifBlank { "ALKITAB by raxx User" }
                val isOwnReply = !isGuest && !currentUserId.isNullOrBlank() && reply.authorId == currentUserId
                val isReplyByAdmin = reply.authorId.isNotBlank() &&
                    (reply.authorId in adminIds || (isAdmin && isOwnReply))
                val canDelete = !isGuest && (isOwnReply || isAdmin)
                val initials = resolvedName
                    .split(" ")
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString("") { it.first().uppercaseChar().toString() }
                    .ifBlank { "ST" }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discussion_reply_item_${reply.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (row.depth == 0) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (row.depth == 0) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.width(9.dp))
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
                                if (isReplyByAdmin) {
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
                                if (isOwnReply && !isReplyByAdmin) {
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
                                if (reply.edited) {
                                    Text(
                                        text = tr("(Diedit)", "(Edited)"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (reply.createdAt != null) {
                                Text(
                                    text = formatIndonesianTimestamp(reply.createdAt, lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                                )
                            }
                        }

                        if (row.descendantCount > 0) {
                            BranchCollapseChip(
                                isCollapsed = row.isCollapsed,
                                descendantCount = row.descendantCount,
                                onClick = onToggleCollapse
                            )
                        }

                        if (!isGuest && (isOwnReply || canDelete)) {
                            var menuExpanded by remember(reply.id) { mutableStateOf(false) }
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("discussion_reply_menu_button_${reply.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MoreHoriz,
                                        contentDescription = tr("Pilihan balasan", "Reply options"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    if (isOwnReply) {
                                        DropdownMenuItem(
                                            text = { Text(tr("Edit", "Edit")) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.Edit,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                menuExpanded = false
                                                onEditReply(reply)
                                            },
                                            modifier = Modifier.testTag("edit_discussion_reply_${reply.id}")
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
                                                menuExpanded = false
                                                onDeleteReply(reply)
                                            },
                                            modifier = Modifier.testTag("delete_discussion_reply_${reply.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val contentStartPadding = if (row.hasVisibleChildren && visibleDepth < MAX_VISIBLE_THREAD_DEPTH) {
                        THREAD_INDENT_STEP + 2.dp
                    } else {
                        0.dp
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = contentStartPadding, top = 6.dp)
                    ) {
                        if (!row.isCollapsed) {
                            if (!reply.replyToAuthorName.isNullOrBlank() && row.depth > 0) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                    modifier = Modifier.padding(bottom = 5.dp)
                                ) {
                                    Text(
                                        text = "@${reply.replyToAuthorName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            if (reply.text.isNotBlank()) {
                                SelectionContainer {
                                    LinkifiedText(
                                        text = reply.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                val hasLinks = remember(reply.text) { extractUrlsFromText(reply.text).isNotEmpty() }
                                if (hasLinks) {
                                    Spacer(Modifier.height(6.dp))
                                    ClickableLinkPills(text = reply.text)
                                }
                            }

                            if (!reply.imageBase64.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                DiscussionCompressedImagePreview(
                                    imageBase64 = reply.imageBase64,
                                    maxHeightDp = 180,
                                    onClick = { onPreviewImage(reply.imageBase64) }
                                )
                            }

                            if ((!reply.fileBase64.isNullOrBlank() || reply.fileChunkCount > 0) && !reply.fileName.isNullOrBlank()) {
                                val targetDiscussionId = reply.discussionId.ifBlank { discussionId }
                                Spacer(Modifier.height(8.dp))
                                DiscussionFileAttachmentCard(
                                    fileName = reply.fileName,
                                    fileMimeType = reply.fileMimeType,
                                    fileSizeBytes = reply.fileSizeBytes,
                                    fileBase64 = reply.fileBase64,
                                    fileChunkCount = reply.fileChunkCount,
                                    onResolveFileBase64 = onLoadFileBase64?.let { loader ->
                                        { loader(targetDiscussionId, reply.id) }
                                    },
                                    onShowMessage = onShowMessage,
                                    compact = true,
                                    documentAiState = documentAiState,
                                    onSummarizeDocument = onSummarizeDocument,
                                    onClearDocumentAi = onClearDocumentAi
                                )
                            }

                            Spacer(Modifier.height(2.dp))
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
                                            onReplyClick(
                                                DiscussionReplyTarget(
                                                    parentReplyId = reply.id,
                                                    replyToAuthorName = resolvedName
                                                )
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("reply_discussion_reply_${reply.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Reply,
                                        contentDescription = tr("Balas balasan", "Reply to comment"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                val replyLoveContentDescription = if (isReplyLiked) {
                                    tr("Batal suka balasan", "Unlike reply")
                                } else {
                                    tr("Suka balasan", "Like reply")
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .clickable { onToggleReplyLike(reply.id) }
                                        .padding(horizontal = 10.dp)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = replyLoveContentDescription
                                        }
                                        .testTag("love_discussion_reply_${reply.id}")
                                ) {
                                    Icon(
                                        imageVector = if (isReplyLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        contentDescription = null,
                                        tint = if (isReplyLiked) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    if (reply.likesCount > 0L) {
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = "${reply.likesCount}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isReplyLiked) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = onToggleCollapse)
                                    .testTag("discussion_reply_collapsed_notice_${reply.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ExpandMore,
                                        contentDescription = tr("Tunjuk balasan", "Show replies"),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    val collapsedLabel = tr(
                                        "Tunjuk balasan (${row.descendantCount})",
                                        "Show replies (${row.descendantCount})"
                                    )
                                    Text(
                                        text = collapsedLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        fontStyle = FontStyle.Italic,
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

@Composable
private fun DiscussionCollapsedBranchRow(
    row: DiscussionThreadRow.CollapsedBranchRow,
    onExpand: () -> Unit
) {
    val visibleDepth = row.depth.coerceAtMost(MAX_VISIBLE_THREAD_DEPTH)
    val railColors = rememberThreadRailColors()
    val topSpacing = 4.dp
    val elbowY = topSpacing + 24.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        CurvedThreadRailCanvas(
            visibleDepth = visibleDepth,
            ancestorContinues = row.ancestorContinues,
            hasNextSibling = row.hasNextSibling,
            hasVisibleChildren = false,
            elbowOffsetYDp = elbowY.value,
            childStemStartYDp = elbowY.value,
            railColors = railColors,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = THREAD_INDENT_STEP * visibleDepth,
                    top = topSpacing,
                    bottom = 6.dp
                )
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onExpand)
                    .testTag("discussion_collapsed_branch_${row.parentNodeId}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ExpandMore,
                        contentDescription = tr("Tunjuk balasan", "Show replies"),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    val label = tr(
                        "Tunjuk balasan (${row.hiddenReplyCount})",
                        "Show replies (${row.hiddenReplyCount})"
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscussionLessRepliesRow(
    row: DiscussionThreadRow.LessRepliesRow,
    onCollapse: () -> Unit
) {
    val visibleDepth = row.depth.coerceAtMost(MAX_VISIBLE_THREAD_DEPTH)
    val railColors = rememberThreadRailColors()
    val topSpacing = 4.dp
    val elbowY = topSpacing + 24.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        CurvedThreadRailCanvas(
            visibleDepth = visibleDepth,
            ancestorContinues = row.ancestorContinues,
            hasNextSibling = row.hasNextSibling,
            hasVisibleChildren = false,
            elbowOffsetYDp = elbowY.value,
            childStemStartYDp = elbowY.value,
            railColors = railColors,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = THREAD_INDENT_STEP * visibleDepth,
                    top = topSpacing,
                    bottom = 6.dp
                )
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onCollapse)
                    .testTag("discussion_less_replies_${row.parentNodeId}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ExpandLess,
                        contentDescription = tr("Kurangkan balasan", "Less replies"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = tr("Kurangkan balasan", "Less replies"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun BranchCollapseChip(
    isCollapsed: Boolean,
    descendantCount: Int,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        ) {
            Icon(
                imageVector = if (isCollapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                contentDescription = if (isCollapsed) {
                    tr("Kembangkan balasan", "Expand replies")
                } else {
                    tr("Minimumkan balasan", "Collapse replies")
                },
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = if (isCollapsed) "+$descendantCount" else "$descendantCount",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun DiscussionReplyComposerBar(
    replyText: String,
    onReplyTextChange: (String) -> Unit,
    attachedImageBase64: String?,
    attachedImageSizeKb: Int?,
    onAttachedImageChange: (String?, Int?) -> Unit,
    attachedFile: EncodedDiscussionFile?,
    onAttachedFileChange: (EncodedDiscussionFile?) -> Unit,
    replyTarget: DiscussionReplyTarget?,
    onClearReplyTarget: () -> Unit,
    isGuest: Boolean,
    isPosting: Boolean,
    onSendClick: () -> Unit,
    onShowError: (String) -> Unit,
    inputFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isCompressing by remember { mutableStateOf(false) }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isCompressing = true
                val res = ImageUtils.encodeUriToBase64(
                    context = context,
                    uri = uri,
                    maxBase64Length = DISCUSSION_REPLY_IMAGE_MAX_B64,
                    initialMaxDimensionPx = DISCUSSION_REPLY_IMAGE_MAX_DIM
                )
                isCompressing = false
                res.onSuccess { encoded ->
                    onAttachedImageChange(encoded.base64, encoded.sizeKb)
                }.onFailure { err ->
                    onShowError(
                        err.localizedMessage ?: AppLanguageManager.tr(
                            "Gagal memampatkan gambar.",
                            "Failed to compress image."
                        )
                    )
                }
            }
        }
    }

    val pickDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isCompressing = true
                val res = DiscussionFileUtils.readAndEncodeDocumentUri(
                    context = context,
                    uri = uri
                )
                isCompressing = false
                res.onSuccess { encoded ->
                    onAttachedFileChange(encoded)
                }.onFailure { err ->
                    onShowError(
                        err.localizedMessage ?: AppLanguageManager.tr(
                            "Gagal melampirkan fail dokumen.",
                            "Failed to attach document file."
                        )
                    )
                }
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("discussion_reply_composer_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (isGuest) {
                Text(
                    text = tr(
                        "Log masuk dengan Google di tab Akaun untuk mencipta perbincangan, membalas, atau menghantar gambar.",
                        "Sign in with Google in the Account tab to create topics, reply, or send images."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                )
            } else {
                if (replyTarget != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .testTag("discussion_reply_target_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Reply,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tr(
                                    "Membalas ${replyTarget.replyToAuthorName}",
                                    "Replying to ${replyTarget.replyToAuthorName}"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onClearReplyTarget,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("discussion_cancel_reply_target")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = tr("Batal balasan", "Cancel reply"),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (!attachedImageBase64.isNullOrBlank()) {
                    val previewBitmap = rememberBase64ImageBitmap(attachedImageBase64)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap,
                                contentDescription = tr("Lampiran gambar", "Image attachment"),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                        Text(
                            text = if (attachedImageSizeKb != null) {
                                tr(
                                    "Gambar dimampatkan (~${attachedImageSizeKb} KB)",
                                    "Compressed image (~${attachedImageSizeKb} KB)"
                                )
                            } else {
                                tr("Gambar dilampirkan", "Image attached")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onAttachedImageChange(null, null) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = tr("Buang gambar", "Remove image"),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (attachedFile != null) {
                    val badgeLabel = DiscussionFileUtils.fileTypeBadgeLabel(
                        attachedFile.fileMimeType,
                        attachedFile.fileName
                    )
                    val readableSize = DiscussionFileUtils.formatReadableFileSize(attachedFile.originalSizeBytes)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Description,
                            contentDescription = badgeLabel,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = attachedFile.fileName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$badgeLabel • $readableSize",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { onAttachedFileChange(null) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = tr("Buang fail", "Remove file"),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    IconButton(
                        onClick = {
                            pickPhotoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isCompressing && !isPosting,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("discussion_reply_pick_photo")
                    ) {
                        if (isCompressing) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = tr("Lampirkan gambar", "Attach photo"),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            pickDocumentLauncher.launch(DISCUSSION_DOCUMENT_PICKER_MIMES)
                        },
                        enabled = !isCompressing && !isPosting,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("discussion_reply_pick_file")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AttachFile,
                            contentDescription = tr("Lampirkan PDF, DOCX, PPTX atau TXT", "Attach PDF, DOCX, PPTX or TXT"),
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    OutlinedTextField(
                        value = replyText,
                        onValueChange = onReplyTextChange,
                        placeholder = {
                            Text(
                                text = if (replyTarget != null) {
                                    tr("Tulis balasan atau tampal pautan…", "Write reply or paste a link…")
                                } else {
                                    tr("Balas perbincangan atau kongsi pautan…", "Reply to thread or share a link…")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        maxLines = 3,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (inputFocusRequester != null) Modifier.focusRequester(inputFocusRequester)
                                else Modifier
                            )
                            .testTag("discussion_reply_input")
                    )

                    val canSend = (replyText.trim().isNotEmpty() || !attachedImageBase64.isNullOrBlank() || attachedFile != null) &&
                        !isPosting && !isCompressing
                    Surface(
                        shape = CircleShape,
                        color = if (canSend) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        IconButton(
                            onClick = onSendClick,
                            enabled = canSend,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("discussion_reply_send_button")
                        ) {
                            if (isPosting) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = tr("Hantar balasan", "Send reply"),
                                    tint = if (canSend) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DiscussionEditorDialog(
    initialPost: DiscussionPost?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        content: String,
        imageBase64: String?,
        fileName: String?,
        fileMimeType: String?,
        fileSizeBytes: Long?,
        fileBase64: String?,
        existingFileChunkCount: Int
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember(initialPost?.id) { mutableStateOf(initialPost?.title.orEmpty()) }
    var content by remember(initialPost?.id) { mutableStateOf(initialPost?.content.orEmpty()) }
    var imageBase64 by remember(initialPost?.id) { mutableStateOf(initialPost?.imageBase64) }
    var compressedSizeKb by remember(initialPost?.id) {
        mutableStateOf(
            initialPost?.imageBase64?.let { b64 ->
                ((b64.length * 3) / 4 / 1024).coerceAtLeast(1)
            }
        )
    }
    var fileName by remember(initialPost?.id) { mutableStateOf(initialPost?.fileName) }
    var fileMimeType by remember(initialPost?.id) { mutableStateOf(initialPost?.fileMimeType) }
    var fileSizeBytes by remember(initialPost?.id) { mutableStateOf(initialPost?.fileSizeBytes) }
    var fileBase64 by remember(initialPost?.id) { mutableStateOf(initialPost?.fileBase64) }
    var existingFileChunkCount by remember(initialPost?.id) { mutableStateOf(initialPost?.fileChunkCount ?: 0) }
    var fileStoredSizeKb by remember(initialPost?.id) {
        mutableStateOf(
            initialPost?.fileBase64?.let { b64 ->
                ((b64.length * 3) / 4 / 1024).coerceAtLeast(1)
            }
        )
    }
    var isCompressing by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isCompressing = true
                localError = null
                val res = ImageUtils.encodeUriToBase64(
                    context = context,
                    uri = uri,
                    maxBase64Length = DISCUSSION_POST_IMAGE_MAX_B64,
                    initialMaxDimensionPx = DISCUSSION_POST_IMAGE_MAX_DIM
                )
                isCompressing = false
                res.onSuccess { encoded ->
                    imageBase64 = encoded.base64
                    compressedSizeKb = encoded.sizeKb
                }.onFailure { err ->
                    localError = err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal memampatkan gambar.",
                        "Failed to compress image."
                    )
                }
            }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isCompressing = true
                localError = null
                val res = DiscussionFileUtils.readAndEncodeDocumentUri(
                    context = context,
                    uri = uri
                )
                isCompressing = false
                res.onSuccess { encoded ->
                    fileName = encoded.fileName
                    fileMimeType = encoded.fileMimeType
                    fileSizeBytes = encoded.originalSizeBytes
                    fileBase64 = encoded.encodedBase64
                    existingFileChunkCount = 0
                    fileStoredSizeKb = encoded.storedSizeKb
                }.onFailure { err ->
                    localError = err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal melampirkan fail dokumen.",
                        "Failed to attach document."
                    )
                }
            }
        }
    }

    val hasAttachedFile = (!fileBase64.isNullOrBlank() || existingFileChunkCount > 0) && !fileName.isNullOrBlank()

    AlertDialog(
        onDismissRequest = { if (!isBusy && !isCompressing) onDismiss() },
        title = {
            Text(
                text = if (initialPost == null) {
                    tr("Mulakan Perbincangan Baharu", "Start New Discussion")
                } else {
                    tr("Edit Perbincangan", "Edit Discussion")
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        localError = null
                    },
                    label = { Text(tr("Tajuk Perbincangan *", "Discussion Title *")) },
                    placeholder = {
                        Text(tr("Contoh: Cadangan Aktiviti Belia Bulan Ini", "e.g., Youth Activity Ideas This Month"))
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discussion_editor_title")
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = {
                        content = it
                        localError = null
                    },
                    label = { Text(tr("Isi / Pautan (Link)", "Message / Links")) },
                    placeholder = {
                        Text(
                            tr(
                                "Tulis isi perbincangan atau tampal pautan (https://...) untuk diklik.",
                                "Write your thoughts or paste a clickable link (https://...)."
                            )
                        )
                    },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discussion_editor_content")
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isBusy && !isCompressing,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("discussion_editor_pick_photo")
                        ) {
                            if (isCompressing) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(tr("Memampat…", "Compressing…"), maxLines = 1)
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AddPhotoAlternate,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (imageBase64 == null) tr("Gambar", "Image")
                                    else tr("Tukar Gambar", "Change Image"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                documentPicker.launch(DISCUSSION_DOCUMENT_PICKER_MIMES)
                            },
                            enabled = !isBusy && !isCompressing,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("discussion_editor_pick_file")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AttachFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (!hasAttachedFile) tr("Fail PDF/DOCX/PPTX/TXT", "PDF/DOCX/PPTX/TXT")
                                else tr("Tukar Fail", "Change File"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!imageBase64.isNullOrBlank()) {
                        val bitmap = rememberBase64ImageBitmap(imageBase64)
                        if (bitmap != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = tr("Pratonton gambar", "Image preview"),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = tr(
                                            "Gambar (~${compressedSizeKb ?: 50} KB)",
                                            "Image (~${compressedSizeKb ?: 50} KB)"
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    TextButton(
                                        onClick = {
                                            imageBase64 = null
                                            compressedSizeKb = null
                                        }
                                    ) {
                                        Text(
                                            text = tr("Buang Gambar", "Remove Image"),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (hasAttachedFile) {
                        val badge = DiscussionFileUtils.fileTypeBadgeLabel(fileMimeType, fileName)
                        val origSize = DiscussionFileUtils.formatReadableFileSize(fileSizeBytes)
                        val sizeSuffix = fileStoredSizeKb?.let { " (~${it} KB)" }.orEmpty()
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Description,
                                    contentDescription = badge,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fileName.orEmpty(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$badge • $origSize$sizeSuffix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        fileName = null
                                        fileMimeType = null
                                        fileSizeBytes = null
                                        fileBase64 = null
                                        existingFileChunkCount = 0
                                        fileStoredSizeKb = null
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = tr("Buang fail", "Remove file"),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (localError != null) {
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cleanContent = content.trim()
                    when {
                        cleanTitle.length < 3 -> {
                            localError = AppLanguageManager.tr(
                                "Tajuk mestilah sekurang-kurangnya 3 aksara.",
                                "Title must be at least 3 characters."
                            )
                        }
                        cleanContent.isEmpty() && imageBase64.isNullOrBlank() && !hasAttachedFile -> {
                            localError = AppLanguageManager.tr(
                                "Sila tulis mesej/pautan, pilih gambar, atau lampirkan fail.",
                                "Please write a message/link, attach an image, or attach a file."
                            )
                        }
                        else -> onSave(
                            cleanTitle,
                            cleanContent,
                            imageBase64,
                            fileName,
                            fileMimeType,
                            fileSizeBytes,
                            fileBase64,
                            existingFileChunkCount
                        )
                    }
                },
                enabled = !isBusy && !isCompressing,
                modifier = Modifier.testTag("discussion_editor_save")
            ) {
                Text(
                    if (isBusy) tr("Menyimpan…", "Saving…")
                    else if (initialPost == null) tr("Terbitkan", "Post")
                    else tr("Simpan", "Save")
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy && !isCompressing
            ) {
                Text(tr("Batal", "Cancel"))
            }
        }
    )
}

@Composable
fun DiscussionReplyEditDialog(
    reply: DiscussionReply,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        text: String,
        imageBase64: String?,
        fileName: String?,
        fileMimeType: String?,
        fileSizeBytes: Long?,
        fileBase64: String?,
        existingFileChunkCount: Int
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var text by remember(reply.id) { mutableStateOf(reply.text) }
    var imageBase64 by remember(reply.id) { mutableStateOf(reply.imageBase64) }
    var compressedSizeKb by remember(reply.id) {
        mutableStateOf(
            reply.imageBase64?.let { b64 ->
                ((b64.length * 3) / 4 / 1024).coerceAtLeast(1)
            }
        )
    }
    var fileName by remember(reply.id) { mutableStateOf(reply.fileName) }
    var fileMimeType by remember(reply.id) { mutableStateOf(reply.fileMimeType) }
    var fileSizeBytes by remember(reply.id) { mutableStateOf(reply.fileSizeBytes) }
    var fileBase64 by remember(reply.id) { mutableStateOf(reply.fileBase64) }
    var existingFileChunkCount by remember(reply.id) { mutableStateOf(reply.fileChunkCount) }
    var fileStoredSizeKb by remember(reply.id) {
        mutableStateOf(
            reply.fileBase64?.let { b64 ->
                ((b64.length * 3) / 4 / 1024).coerceAtLeast(1)
            }
        )
    }
    var isCompressing by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isCompressing = true
                localError = null
                val res = ImageUtils.encodeUriToBase64(
                    context = context,
                    uri = uri,
                    maxBase64Length = DISCUSSION_REPLY_IMAGE_MAX_B64,
                    initialMaxDimensionPx = DISCUSSION_REPLY_IMAGE_MAX_DIM
                )
                isCompressing = false
                res.onSuccess { encoded ->
                    imageBase64 = encoded.base64
                    compressedSizeKb = encoded.sizeKb
                }.onFailure { err ->
                    localError = err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal memampatkan gambar.",
                        "Failed to compress image."
                    )
                }
            }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isCompressing = true
                localError = null
                val res = DiscussionFileUtils.readAndEncodeDocumentUri(
                    context = context,
                    uri = uri
                )
                isCompressing = false
                res.onSuccess { encoded ->
                    fileName = encoded.fileName
                    fileMimeType = encoded.fileMimeType
                    fileSizeBytes = encoded.originalSizeBytes
                    fileBase64 = encoded.encodedBase64
                    existingFileChunkCount = 0
                    fileStoredSizeKb = encoded.storedSizeKb
                }.onFailure { err ->
                    localError = err.localizedMessage ?: AppLanguageManager.tr(
                        "Gagal melampirkan fail dokumen.",
                        "Failed to attach document."
                    )
                }
            }
        }
    }

    val hasAttachedFile = (!fileBase64.isNullOrBlank() || existingFileChunkCount > 0) && !fileName.isNullOrBlank()

    AlertDialog(
        onDismissRequest = { if (!isBusy && !isCompressing) onDismiss() },
        title = {
            Text(
                text = tr("Edit Balasan", "Edit Reply"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        localError = null
                    },
                    label = { Text(tr("Teks Balasan / Pautan", "Reply Text / Links")) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discussion_reply_edit_input")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isBusy && !isCompressing,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isCompressing) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Memampat…", "Compressing…"), maxLines = 1)
                        } else {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (imageBase64 == null) tr("Gambar", "Image")
                                else tr("Tukar Gambar", "Change Image"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            documentPicker.launch(DISCUSSION_DOCUMENT_PICKER_MIMES)
                        },
                        enabled = !isBusy && !isCompressing,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AttachFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (!hasAttachedFile) tr("PDF/DOCX/PPTX/TXT", "PDF/DOCX/PPTX/TXT")
                            else tr("Tukar Fail", "Change File"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!imageBase64.isNullOrBlank()) {
                    val bitmap = rememberBase64ImageBitmap(imageBase64)
                    if (bitmap != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = tr("Pratonton gambar", "Image preview"),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(130.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = tr(
                                        "Gambar (~${compressedSizeKb ?: 40} KB)",
                                        "Image (~${compressedSizeKb ?: 40} KB)"
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                TextButton(
                                    onClick = {
                                        imageBase64 = null
                                        compressedSizeKb = null
                                    }
                                ) {
                                    Text(
                                        text = tr("Buang Gambar", "Remove Image"),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                if (hasAttachedFile) {
                    val badge = DiscussionFileUtils.fileTypeBadgeLabel(fileMimeType, fileName)
                    val origSize = DiscussionFileUtils.formatReadableFileSize(fileSizeBytes)
                    val sizeSuffix = fileStoredSizeKb?.let { " (~${it} KB)" }.orEmpty()
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = badge,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = fileName.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$badge • $origSize$sizeSuffix",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = {
                                    fileName = null
                                    fileMimeType = null
                                    fileSizeBytes = null
                                    fileBase64 = null
                                    existingFileChunkCount = 0
                                    fileStoredSizeKb = null
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = tr("Buang fail", "Remove file"),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                if (localError != null) {
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = text.trim()
                    if (clean.isEmpty() && imageBase64.isNullOrBlank() && !hasAttachedFile) {
                        localError = AppLanguageManager.tr(
                            "Balasan tidak boleh kosong tanpa gambar atau fail.",
                            "Reply cannot be empty without an image or file."
                        )
                    } else {
                        onSave(
                            clean,
                            imageBase64,
                            fileName,
                            fileMimeType,
                            fileSizeBytes,
                            fileBase64,
                            existingFileChunkCount
                        )
                    }
                },
                enabled = !isBusy && !isCompressing,
                modifier = Modifier.testTag("discussion_reply_edit_save")
            ) {
                Text(if (isBusy) tr("Menyimpan…", "Saving…") else tr("Simpan", "Save"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy && !isCompressing
            ) {
                Text(tr("Batal", "Cancel"))
            }
        }
    )
}
