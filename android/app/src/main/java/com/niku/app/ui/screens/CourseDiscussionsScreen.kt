package com.niku.app.ui.screens

import android.text.Html
import android.widget.TextView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.model.DiscussionDraft
import kotlinx.coroutines.launch
import com.niku.app.model.DiscussionPostReply
import com.niku.app.model.DiscussionThread
import com.niku.app.model.DiscussionTopic
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.softTint
import com.niku.app.ui.theme.toColor
import com.niku.app.util.DateMath

@Composable
fun CourseDiscussionsTool(
    course: Course,
    state: NikuStateHolder,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onBackToMore: () -> Unit
) {
    val activeThread = state.discussionThreadById(state.activeDiscussionThreadId)
    val activeTopic = state.discussionTopicById(state.activeDiscussionTopicId)

    when {
        activeThread != null && activeTopic != null -> {
            DiscussionThreadDetailView(
                course = course,
                topic = activeTopic,
                thread = activeThread,
                state = state,
                colorToken = colorToken,
                isDark = isDark,
                onBack = { state.closeDiscussionThread() }
            )
        }
        activeTopic != null -> {
            DiscussionTopicThreadsView(
                course = course,
                topic = activeTopic,
                state = state,
                colorToken = colorToken,
                isDark = isDark,
                onBack = { state.closeDiscussionTopic() }
            )
        }
        else -> {
            DiscussionTopicListView(
                course = course,
                state = state,
                colorToken = colorToken,
                isDark = isDark,
                onBack = onBackToMore
            )
        }
    }
}

/**
 * Screen 1: Topic List
 */
@Composable
private fun DiscussionTopicListView(
    course: Course,
    state: NikuStateHolder,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onBack: () -> Unit
) {
    val topics = state.discussionTopicsForCourse(course.id)
    val accent = colorToken.accessibleInk(isDark)

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = null,
                        tint = accent
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("More Tools", color = accent)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Discussions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "disc-topics-header") {
                Text(
                    text = "Discussion Topics",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            items(topics, key = { it.id }) { topic ->
                val threads = state.allThreadsForTopic(topic.id)
                val hasPosted = state.hasUserPostedInTopic(topic.id)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { state.selectDiscussionTopic(topic.id) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = topic.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            // Badges: Participated, Post-First, Locked, Moderated
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (hasPosted) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "Participated",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (topic.mustPostFirst) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = "Post-First",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (topic.isLocked) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Lock,
                                                contentDescription = null,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = "Locked",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                                if (topic.isModerated) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer
                                    ) {
                                        Text(
                                            text = "Moderated",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = topic.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = "${threads.size} thread(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open ${topic.title}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * Screen 2: Thread List for Topic
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscussionTopicThreadsView(
    course: Course,
    topic: DiscussionTopic,
    state: NikuStateHolder,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onBack: () -> Unit
) {
    val accent = colorToken.accessibleInk(isDark)
    val hasPosted = state.hasUserPostedInTopic(topic.id)
    val visibleThreads = state.visibleThreadsForTopic(topic)
    var showNewThreadSheet by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = accent,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = "${course.code} • Discussions",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = topic.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    var showMenu by remember { mutableStateOf(false) }
                    val isDone = state.isDiscussionTaskFinished(topic.id)
                    IconButton(onClick = { showMenu = true }) {
                        Icon(
                            imageVector = NikuIcons.MoreVert,
                            contentDescription = "Options"
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (isDone) "Marked as Done" else "Mark as Done") },
                            leadingIcon = {
                                if (isDone) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.size(18.dp))
                                }
                            },
                            onClick = {
                                state.toggleDiscussionTaskFinished(topic.id)
                                showMenu = false
                            }
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Topic Prompt Card
            item(key = "topic-prompt") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colorToken.softTint(isDark),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = topic.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                            if (hasPosted) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "Participated",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (topic.isLocked) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = "Locked (Read-Only)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = topic.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Brightspace Post-First requirement banner
            if (topic.mustPostFirst && !hasPosted) {
                item(key = "post-first-banner") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                                Text(
                                    text = "Must Post First",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            Text(
                                text = "Brightspace requires you to start a thread before you can view and reply to other students' posts in this topic.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            if (!topic.isLocked) {
                                Button(
                                    onClick = { showNewThreadSheet = true },
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Start Your Thread")
                                }
                            }
                        }
                    }
                }
            }

            // Thread list
            if (visibleThreads.isEmpty() && (!topic.mustPostFirst || hasPosted)) {
                item(key = "no-threads") {
                    Text(
                        text = "No threads yet in this topic.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            } else {
                items(visibleThreads, key = { it.id }) { thread ->
                    val replies = state.repliesForThread(thread.id)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { state.selectDiscussionThread(thread.id) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = thread.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (thread.isOwnThread) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "You",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = thread.authorName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                if (thread.authorRole.isNotBlank()) {
                                    Text(
                                        text = "• ${thread.authorRole}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "• ${DateMath.formatRelativeTimestamp(thread.postedAtMillis, state.nowMillis())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Text(
                                text = thread.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = "${replies.size} repl${if (replies.size == 1) "y" else "ies"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Bottom Bar / "Start New Thread" action
        if (!topic.isLocked) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (topic.mustPostFirst && !hasPosted) "Post required" else "${visibleThreads.size} threads",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = { showNewThreadSheet = true }) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Thread")
                    }
                }
            }
        }
    }

    if (showNewThreadSheet) {
        NewDiscussionThreadSheet(
            topic = topic,
            course = course,
            state = state,
            onDismiss = { showNewThreadSheet = false }
        )
    }
}

/**
 * Screen 3: Individual Thread View with Nested Replies
 */
@Composable
private fun DiscussionThreadDetailView(
    course: Course,
    topic: DiscussionTopic,
    thread: DiscussionThread,
    state: NikuStateHolder,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onBack: () -> Unit
) {
    val accent = colorToken.accessibleInk(isDark)
    val replies = state.repliesForThread(thread.id)
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var collapsedReplyIds by remember { mutableStateOf(setOf<String>()) }
    val highlightedPostId = state.highlightedDiscussionPostId

    // Replying to specific post target
    var replyingToTarget by remember { mutableStateOf<ReplyTarget?>(null) }

    LaunchedEffect(state.activeDiscussionReplyTargetId, replies) {
        val targetId = state.activeDiscussionReplyTargetId
        if (targetId != null) {
            val reply = replies.firstOrNull { it.id == targetId }
            if (reply != null) {
                replyingToTarget = ReplyTarget(reply.id, reply.authorName)
            }
        }
    }

    LaunchedEffect(highlightedPostId, replies) {
        if (highlightedPostId != null) {
            // Ensure collapsed ancestors of highlighted reply are expanded before scrolling
            val byId = replies.associateBy { it.id }
            val ancestors = mutableSetOf<String>()
            var cur = byId[highlightedPostId]?.parentReplyId
            while (cur != null && ancestors.add(cur)) {
                cur = byId[cur]?.parentReplyId
            }
            if (ancestors.isNotEmpty()) {
                collapsedReplyIds = collapsedReplyIds - ancestors
            }
            val tree = DiscussionTreeBuilder.buildReplyTree(replies, collapsedReplyIds - ancestors, thread.id)
            val idx = tree.indexOfFirst { it.reply.id == highlightedPostId }
            if (idx >= 0) {
                listState.animateScrollToItem((idx + 3).coerceAtLeast(0))
            }
        }
    }

    val parentId = replyingToTarget?.parentReplyId
    val stableKey = remember(course.id, topic.id, thread.id, parentId) {
        DiscussionDraft.buildKey(
            accountId = state.institution.id,
            courseId = course.id,
            topicId = topic.id,
            threadId = thread.id,
            replyTargetId = parentId
        )
    }
    val legacyKey = if (parentId != null) "reply:${thread.id}:$parentId" else "thread:${thread.id}"

    var replyInput by remember(stableKey) {
        val draftVal = state.discussionDraft(stableKey).ifBlank { state.discussionDraft(legacyKey) }
        mutableStateOf(draftVal)
    }
    var showDiscardDraftDialog by remember { mutableStateOf(false) }

    DisposableEffect(stableKey) {
        state.viewerManager.activeDiscussionDraftId = stableKey
        onDispose {
            if (state.viewerManager.activeDiscussionDraftId == stableKey) {
                state.viewerManager.activeDiscussionDraftId = null
            }
            state.flushPendingDrafts()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // ONE compact thread navigation toolbar with subtle course/topic breadcrumb context
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = accent,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = "${course.code} • ${topic.title}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Discussion Thread",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }

                Box {
                    var showMenu by remember { mutableStateOf(false) }
                    val isDone = state.isDiscussionTaskFinished(topic.id)
                    IconButton(onClick = { showMenu = true }) {
                        Icon(
                            imageVector = NikuIcons.MoreVert,
                            contentDescription = "Options"
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (isDone) "Marked as Done" else "Mark as Done") },
                            leadingIcon = {
                                if (isDone) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.size(18.dp))
                                }
                            },
                            onClick = {
                                state.toggleDiscussionTaskFinished(topic.id)
                                showMenu = false
                            }
                        )
                    }
                }
            }
        }

        val replyTree = remember(replies, collapsedReplyIds) {
            buildReplyTree(replies, collapsedReplyIds)
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Scrollable header: full wrapping thread title
            item(key = "thread-header-title") {
                Text(
                    text = thread.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 4.dp)
                )
            }

            // Original Post (Academic Discussion Layout)
            item(key = "original-post") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Author Info Row: Avatar + Name + Role Badge + Timestamp
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                AuthorAvatar(
                                    name = thread.authorName,
                                    role = thread.authorRole,
                                    accent = accent,
                                    size = 36.dp
                                )
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = thread.authorName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        AuthorRoleBadge(role = thread.authorRole)
                                    }
                                    Text(
                                        text = DateMath.formatRelativeTimestamp(thread.postedAtMillis, state.nowMillis()),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )

                        // Post Body
                        AdaptiveDiscussionBody(
                            body = thread.body,
                            bodyHtml = thread.bodyHtml,
                            isDark = isDark,
                            style = MaterialTheme.typography.bodyLarge
                        )

                        // Attachments chip if present
                        if (thread.attachments.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                thread.attachments.forEach { attName ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = NikuIcons.Document,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = accent
                                            )
                                            Text(
                                                text = attName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Reply to thread action
                        if (!topic.isLocked) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = {
                                        replyingToTarget = null
                                        state.activeDiscussionReplyTargetId = null
                                        coroutineScope.launch {
                                            listState.animateScrollToItem((replyTree.size + 2).coerceAtLeast(0))
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = NikuIcons.Reply,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = accent
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reply to thread", style = MaterialTheme.typography.labelMedium, color = accent)
                                }
                            }
                        }
                    }
                }
            }

            // Replies Header
            item(key = "replies-header") {
                Text(
                    text = "Replies (${replies.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (replies.isEmpty()) {
                item(key = "no-replies") {
                    Text(
                        text = "No replies yet. Be the first to join the conversation!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(replyTree, key = { it.reply.id }) { node ->
                    NestedReplyCard(
                        node = node,
                        nowMillis = state.nowMillis(),
                        accent = accent,
                        isDark = isDark,
                        isLocked = topic.isLocked,
                        isHighlighted = node.reply.id == highlightedPostId,
                        isCollapsed = node.reply.id in collapsedReplyIds,
                        onToggleCollapse = {
                            collapsedReplyIds = if (node.reply.id in collapsedReplyIds) {
                                collapsedReplyIds - node.reply.id
                            } else {
                                collapsedReplyIds + node.reply.id
                            }
                        },
                        onReplyToThis = { targetReply ->
                            replyingToTarget = ReplyTarget(targetReply.id, targetReply.authorName)
                            state.activeDiscussionReplyTargetId = targetReply.id
                            collapsedReplyIds = collapsedReplyIds - targetReply.id
                            coroutineScope.launch {
                                val replyIdx = replyTree.indexOfFirst { it.reply.id == targetReply.id }
                                if (replyIdx >= 0) {
                                    listState.animateScrollToItem((replyIdx + 3).coerceAtLeast(0))
                                }
                            }
                        }
                    )
                }
            }
        }

        // Anchored Bottom Bar Composer
        if (!topic.isLocked) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                shadowElevation = 8.dp,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.ime.union(
                            WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
                        )
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (replyingToTarget != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = NikuIcons.Reply,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Replying to ${replyingToTarget!!.authorName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        replyingToTarget = null
                                        state.activeDiscussionReplyTargetId = null
                                    },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Cancel reply target",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = replyInput,
                            onValueChange = {
                                replyInput = it
                                state.saveDiscussionDraftRecord(
                                    DiscussionDraft(
                                        accountId = state.institution.id,
                                        courseId = course.id,
                                        topicId = topic.id,
                                        threadId = thread.id,
                                        replyTargetId = parentId,
                                        replyTargetAuthor = replyingToTarget?.authorName,
                                        text = it,
                                        updatedAtMillis = state.nowMillis()
                                    )
                                )
                            },
                            placeholder = {
                                Text(
                                    text = if (replyingToTarget != null) {
                                        "Write reply to ${replyingToTarget!!.authorName}..."
                                    } else {
                                        "Write a reply to this thread..."
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused) {
                                        coroutineScope.launch {
                                            val targetIndex = if (replyingToTarget != null) {
                                                val rIdx = replyTree.indexOfFirst { it.reply.id == replyingToTarget!!.parentReplyId }
                                                if (rIdx >= 0) rIdx + 3 else (replyTree.size + 2)
                                            } else {
                                                (replyTree.size + 2)
                                            }
                                            listState.animateScrollToItem(targetIndex.coerceAtLeast(0))
                                        }
                                    }
                                },
                            minLines = 1,
                            maxLines = 5,
                            shape = RoundedCornerShape(20.dp)
                        )
                        if (replyInput.isNotBlank()) {
                            IconButton(
                                onClick = { showDiscardDraftDialog = true },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Discard Draft",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                if (replyInput.isNotBlank()) {
                                    val trimmed = replyInput.trim()
                                    val pId = replyingToTarget?.parentReplyId
                                    state.discardDiscussionDraft(stableKey)
                                    replyInput = ""
                                    replyingToTarget = null
                                    state.activeDiscussionReplyTargetId = null
                                    if (pId != null) {
                                        collapsedReplyIds = collapsedReplyIds - pId
                                    }
                                    state.addDiscussionPostReply(
                                        threadId = thread.id,
                                        parentReplyId = pId,
                                        body = trimmed
                                    )
                                    coroutineScope.launch {
                                        val updatedReplies = state.repliesForThread(thread.id)
                                        listState.animateScrollToItem((updatedReplies.size + 3).coerceAtLeast(0))
                                    }
                                }
                            },
                            enabled = replyInput.isNotBlank(),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send Reply",
                                tint = if (replyInput.isNotBlank()) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                            )
                        }
                    }
                }
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.ime.union(
                            WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
                        )
                    )
                    .padding(14.dp)
            ) {
                Text(
                    text = "This topic is locked. New replies are disabled.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showDiscardDraftDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDiscardDraftDialog = false },
            title = { Text("Discard Draft?") },
            text = { Text("Are you sure you want to discard your unsent reply? Your draft text will be lost.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.discardDiscussionDraft(stableKey)
                        replyInput = ""
                        replyingToTarget = null
                        state.activeDiscussionReplyTargetId = null
                        showDiscardDraftDialog = false
                    }
                ) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDraftDialog = false }) {
                    Text("Keep Editing")
                }
            }
        )
    }
}

@Composable
private fun AuthorAvatar(
    name: String,
    role: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 32.dp
) {
    val initials = name.trim().split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifEmpty { "U" }

    val isInstructor = role.contains("Instructor", ignoreCase = true)
    val isTa = role.contains("TA", ignoreCase = true) || role.contains("Assistant", ignoreCase = true)

    val bgColor = when {
        isInstructor -> MaterialTheme.colorScheme.primaryContainer
        isTa -> MaterialTheme.colorScheme.secondaryContainer
        else -> accent.copy(alpha = 0.15f)
    }
    val textColor = when {
        isInstructor -> MaterialTheme.colorScheme.onPrimaryContainer
        isTa -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> accent
    }

    Surface(
        shape = CircleShape,
        color = bgColor,
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = initials,
                style = if (size <= 28.dp) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
    }
}

@Composable
private fun AuthorRoleBadge(
    role: String,
    modifier: Modifier = Modifier
) {
    if (role.isBlank()) return
    val isInstructor = role.contains("Instructor", ignoreCase = true)
    val isTa = role.contains("TA", ignoreCase = true) || role.contains("Assistant", ignoreCase = true)

    val (bgColor, textColor) = when {
        isInstructor ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        isTa ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        else ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(4.dp),
        color = bgColor,
        modifier = modifier
    ) {
        Text(
            text = role,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/**
 * Nested reply node for indentation hierarchy (Phase 2B.2.3 Algorithmic Optimization)
 */
data class ReplyNode(
    val reply: DiscussionPostReply,
    val depth: Int,
    val childCount: Int = 0,
    val totalDescendants: Int = 0
)

private data class ReplyTarget(
    val parentReplyId: String,
    val authorName: String
)

object DiscussionTreeBuilder {
    private data class CacheEntry(
        val threadKey: String,
        val collapsedIds: Set<String>,
        val replies: List<DiscussionPostReply>,
        val tree: List<ReplyNode>
    )

    private val cache = HashMap<String, CacheEntry>()
    private val lock = Any()
    private const val MAX_ENTRIES = 16

    fun clearCache() {
        synchronized(lock) {
            cache.clear()
        }
    }

    fun cacheEntryCount(): Int {
        synchronized(lock) {
            return cache.size
        }
    }

    /**
     * Builds an ordered, flattened hierarchy of discussion reply nodes in O(N) time.
     * Preserves reply order, caps visual depth at 3, handles orphaned nodes safely at depth 0,
     * and breaks malformed parent-child cycles without recursion using explicit heap-allocated stacks.
     */
    fun buildReplyTree(
        replies: List<DiscussionPostReply>,
        collapsedIds: Set<String> = emptySet(),
        threadId: String? = null
    ): List<ReplyNode> {
        if (replies.isEmpty()) return emptyList()

        val threadKey = threadId
            ?: replies.firstOrNull()?.threadId
            ?: replies.firstOrNull { it.parentReplyId == null }?.id
            ?: replies.first().id

        synchronized(lock) {
            val entry = cache[threadKey]
            if (entry != null && entry.collapsedIds == collapsedIds && entry.replies.size == replies.size) {
                // Exact content equality: in Kotlin, data class List equality verifies all properties
                // (id, author, body, timestamp, parentId) against an immutable snapshot, guaranteeing that
                // in-place mutations on mutable lists cannot bypass cache invalidation.
                if (entry.replies == replies) {
                    return entry.tree
                }
            }
        }

        val allIds = HashSet<String>(replies.size)
        val replyById = HashMap<String, DiscussionPostReply>(replies.size)
        for (reply in replies) {
            allIds.add(reply.id)
            replyById[reply.id] = reply
        }

        val childrenMap = HashMap<String, MutableList<DiscussionPostReply>>()
        val rootCandidates = ArrayList<DiscussionPostReply>()

        for (reply in replies) {
            val parentId = reply.parentReplyId
            if (parentId == null) {
                rootCandidates.add(reply)
            } else if (allIds.contains(parentId)) {
                childrenMap.getOrPut(parentId) { ArrayList() }.add(reply)
            } else {
                // Orphan: parentId does not exist in replies -> treat as root candidate
                rootCandidates.add(reply)
            }
        }

        // Iterative descendant counting using an explicit post-order stack
        val descendantCounts = HashMap<String, Int>(replies.size)

        class DescendantFrame(
            val id: String,
            var nextChildIndex: Int = 0,
            var accumulatedDescendants: Int = 0
        )

        val stack = ArrayList<DescendantFrame>()
        val inStack = HashSet<String>()

        for (reply in replies) {
            if (descendantCounts.containsKey(reply.id)) continue

            stack.add(DescendantFrame(reply.id))
            inStack.add(reply.id)

            while (stack.isNotEmpty()) {
                val lastIndex = stack.size - 1
                val frame = stack[lastIndex]
                val children = childrenMap[frame.id]

                if (children != null && frame.nextChildIndex < children.size) {
                    val child = children[frame.nextChildIndex]
                    frame.nextChildIndex++
                    val childId = child.id

                    if (childId in inStack) {
                        frame.accumulatedDescendants += 1
                    } else {
                        val cached = descendantCounts[childId]
                        if (cached != null) {
                            frame.accumulatedDescendants += 1 + cached
                        } else {
                            inStack.add(childId)
                            stack.add(DescendantFrame(childId))
                        }
                    }
                } else {
                    val finished = stack.removeAt(stack.size - 1)
                    inStack.remove(finished.id)
                    descendantCounts[finished.id] = finished.accumulatedDescendants

                    if (stack.isNotEmpty()) {
                        stack[stack.size - 1].accumulatedDescendants += 1 + finished.accumulatedDescendants
                    }
                }
            }
        }

        // Iterative reachability pass from root candidates
        val reachableFromRoots = HashSet<String>(replies.size)
        val reachableStack = ArrayList<String>()

        for (root in rootCandidates) {
            if (reachableFromRoots.add(root.id)) {
                reachableStack.add(root.id)
            }
        }

        while (reachableStack.isNotEmpty()) {
            val currentId = reachableStack.removeAt(reachableStack.size - 1)
            val children = childrenMap[currentId]
            if (children != null) {
                for (child in children) {
                    if (reachableFromRoots.add(child.id)) {
                        reachableStack.add(child.id)
                    }
                }
            }
        }

        // Iterative preorder flattening with depth capping at 3 and cycle guard
        val result = ArrayList<ReplyNode>(replies.size)
        val visited = HashSet<String>(replies.size)

        class TraversalItem(
            val reply: DiscussionPostReply,
            val depth: Int
        )

        val traversalStack = ArrayList<TraversalItem>()

        fun processTraversalStack() {
            while (traversalStack.isNotEmpty()) {
                val current = traversalStack.removeAt(traversalStack.size - 1)
                if (current.reply.id in visited) continue
                visited.add(current.reply.id)

                val clampedDepth = current.depth.coerceAtMost(3)
                val directChildren = childrenMap[current.reply.id] ?: emptyList()
                val totalDescendants = descendantCounts[current.reply.id] ?: 0

                result.add(ReplyNode(
                    reply = current.reply,
                    depth = clampedDepth,
                    childCount = directChildren.size,
                    totalDescendants = totalDescendants
                ))

                if (current.reply.id !in collapsedIds) {
                    for (i in directChildren.indices.reversed()) {
                        val child = directChildren[i]
                        if (child.id !in visited) {
                            traversalStack.add(TraversalItem(child, current.depth + 1))
                        }
                    }
                }
            }
        }

        for (root in rootCandidates) {
            if (root.id !in visited) {
                traversalStack.add(TraversalItem(root, 0))
                processTraversalStack()
            }
        }

        // Cycle fallback: only replies in detached, rootless cycles
        for (reply in replies) {
            if (reply.id !in reachableFromRoots && reply.id !in visited) {
                traversalStack.add(TraversalItem(reply, 0))
                processTraversalStack()
            }
        }

        synchronized(lock) {
            if (cache.size >= MAX_ENTRIES) cache.clear()
            cache[threadKey] = CacheEntry(
                threadKey = threadKey,
                collapsedIds = collapsedIds,
                replies = ArrayList(replies), // Defensive snapshot copy prevents in-place list mutations from corrupting cache
                tree = result
            )
        }

        return result
    }
}

private fun buildReplyTree(
    replies: List<DiscussionPostReply>,
    collapsedIds: Set<String>
): List<ReplyNode> {
    return DiscussionTreeBuilder.buildReplyTree(replies, collapsedIds)
}

@Composable
private fun NestedReplyCard(
    node: ReplyNode,
    nowMillis: Long,
    accent: androidx.compose.ui.graphics.Color,
    isDark: Boolean,
    isLocked: Boolean,
    isHighlighted: Boolean = false,
    isCollapsed: Boolean,
    onToggleCollapse: () -> Unit,
    onReplyToThis: (DiscussionPostReply) -> Unit
) {
    // Sensible max visual depth (max depth 3 = 48dp max indent)
    val visualDepth = node.depth.coerceAtMost(3)
    val indentDp = (visualDepth * 16).dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentDp)
    ) {
        if (visualDepth > 0) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            )
            Spacer(modifier = Modifier.width(8.dp))
        }

        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            color = if (isHighlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = if (isHighlighted) 1.5.dp else 0.5.dp,
                color = if (isHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header: Avatar + Author Info + Timestamp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        AuthorAvatar(
                            name = node.reply.authorName,
                            role = node.reply.authorRole,
                            accent = accent,
                            size = 28.dp
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = node.reply.authorName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (node.reply.isOwnReply) accent else MaterialTheme.colorScheme.onSurface
                            )
                            AuthorRoleBadge(role = node.reply.authorRole)
                        }
                    }
                    Text(
                        text = DateMath.formatRelativeTimestamp(node.reply.postedAtMillis, nowMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Body: adaptive contrast and rich text support
                AdaptiveDiscussionBody(
                    body = node.reply.body,
                    bodyHtml = node.reply.bodyHtml,
                    isDark = isDark,
                    style = MaterialTheme.typography.bodyMedium
                )

                // Actions: Collapsible reply branch toggle & Reply button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (node.childCount > 0) {
                        TextButton(
                            onClick = onToggleCollapse,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(
                                imageVector = if (isCollapsed) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isCollapsed) "Show ${node.childCount} ${if (node.childCount == 1) "reply" else "replies"}"
                                       else "Hide ${node.childCount} ${if (node.childCount == 1) "reply" else "replies"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!isLocked) {
                        TextButton(
                            onClick = { onReplyToThis(node.reply) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(
                                imageVector = NikuIcons.Reply,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = accent
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reply", style = MaterialTheme.typography.labelSmall, color = accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdaptiveDiscussionBody(
    body: String,
    bodyHtml: String? = null,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium
) {
    val rawHtml = bodyHtml?.takeIf { it.isNotBlank() }
        ?: if (body.contains("<p>", ignoreCase = true) ||
            body.contains("<br", ignoreCase = true) ||
            body.contains("<b>", ignoreCase = true) ||
            body.contains("<strong>", ignoreCase = true) ||
            body.contains("<blockquote>", ignoreCase = true)
        ) body else null

    val isLarge = (style == MaterialTheme.typography.bodyLarge)
    val textSizeSp = if (isLarge) 16f else 14.5f

    if (rawHtml != null) {
        val textColorArgb = if (isDark) 0xFFE2E8F0.toInt() else 0xFF1E293B.toInt()
        AndroidView(
            factory = { ctx ->
                TextView(ctx).apply {
                    setTextColor(textColorArgb)
                    textSize = textSizeSp
                    setLineSpacing(4f, 1.2f)
                    text = Html.fromHtml(rawHtml, Html.FROM_HTML_MODE_LEGACY)
                    movementMethod = android.text.method.LinkMovementMethod.getInstance()
                }
            },
            update = { tv ->
                tv.setTextColor(textColorArgb)
                tv.text = Html.fromHtml(rawHtml, Html.FROM_HTML_MODE_LEGACY)
            },
            modifier = modifier.fillMaxWidth()
        )
    } else {
        if (body.contains("\n> ") || body.startsWith("> ")) {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val lines = body.split("\n")
                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.startsWith(">")) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(20.dp)
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = trimmed.removePrefix(">").trim(),
                                style = style.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (trimmed.isNotBlank()) {
                        Text(
                            text = line,
                            style = style,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        } else {
            Text(
                text = body,
                style = style,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = modifier
            )
        }
    }
}

/**
 * Bottom Sheet for composing a new thread
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewDiscussionThreadSheet(
    topic: DiscussionTopic,
    course: Course,
    state: NikuStateHolder,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val draftKey = "topic:${topic.id}"
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf(state.discussionDraft(draftKey)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "New Discussion Thread",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }

            Text(
                text = "Posting in: ${topic.title}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Thread Title") },
                placeholder = { Text("e.g. Question on Room migrations") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = body,
                onValueChange = {
                    body = it
                    state.saveDiscussionDraft(draftKey, it)
                },
                label = { Text("Thread Content / Thoughts") },
                placeholder = { Text("Write your thoughts or initial response here...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                maxLines = 6
            )

            Button(
                onClick = {
                    if (title.isNotBlank() && body.isNotBlank()) {
                        state.createDiscussionThread(topic.id, course.id, title, body)
                        onDismiss()
                    }
                },
                enabled = title.isNotBlank() && body.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Publish Thread")
            }
        }
    }
}
