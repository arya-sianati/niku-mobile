package com.niku.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.text.Html
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.TextView
import com.niku.app.model.Announcement
import com.niku.app.model.AnnouncementAttachment
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.SectionHeader
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.onSolidColor
import com.niku.app.ui.theme.softTint
import com.niku.app.ui.theme.toColor
import com.niku.app.util.DateMath
import kotlinx.coroutines.launch

const val VALENCE_NEWS_ENDPOINT = "/d2l/api/le/{version}/{orgUnitId}/news/"
const val VALENCE_NEWS_ATTACHMENT_ENDPOINT = "/d2l/api/le/{version}/{orgUnitId}/news/{newsItemId}/attachments/{fileId}"

/**
 * Brightspace Valence News / Announcements API Integration:
 * - GET /d2l/api/le/{version}/{orgUnitId}/news/
 * - GET /d2l/api/le/{version}/{orgUnitId}/news/{newsItemId}
 * - GET /d2l/api/le/{version}/{orgUnitId}/news/{newsItemId}/attachments/{fileId}
 */
@Composable
fun CourseAnnouncementsScreen(
    course: Course,
    state: NikuStateHolder,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onBackToMore: () -> Unit
) {
    val activeAnnouncementId = state.activeAnnouncementId
    val announcements = state.announcementsForCourse(course.id)
    val activeAnnouncement = announcements.firstOrNull { it.id == activeAnnouncementId }

    if (activeAnnouncement != null) {
        CourseAnnouncementDetailView(
            course = course,
            announcement = activeAnnouncement,
            state = state,
            colorToken = colorToken,
            isDark = isDark,
            onBack = { state.closeAnnouncementDetail() }
        )
    } else {
        CourseAnnouncementsListView(
            course = course,
            announcements = announcements,
            state = state,
            colorToken = colorToken,
            isDark = isDark,
            onBack = onBackToMore,
            onSelectAnnouncement = { ann ->
                state.openCourseAnnouncementDetail(course.id, ann.id)
            }
        )
    }
}

@Composable
private fun CourseAnnouncementsListView(
    course: Course,
    announcements: List<Announcement>,
    state: NikuStateHolder,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onBack: () -> Unit,
    onSelectAnnouncement: (Announcement) -> Unit
) {
    val accent = colorToken.accessibleInk(isDark)
    val coroutineScope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }

    val sortedAnnouncements = remember(announcements) {
        announcements.sortedWith(
            compareByDescending<Announcement> { it.isPinned }
                .thenByDescending { it.postedAtMillis }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Local navigation toolbar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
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
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Announcements",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (isRefreshing || state.isRevalidating) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp,
                        color = accent
                    )
                } else {
                    IconButton(
                        onClick = {
                            coroutineScope.launch {
                                isRefreshing = true
                                state.triggerSyncIfStale("MANUAL_PULL_TO_REFRESH", force = true)
                                isRefreshing = false
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh Announcements",
                            tint = accent
                        )
                    }
                }
            }
        }

        if (sortedAnnouncements.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = NikuIcons.Bell,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Text(
                        text = "No Announcements Yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Official announcements posted by instructors in Brightspace will appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(sortedAnnouncements, key = { it.id }) { ann ->
                    val isRead = state.isAnnouncementRead(ann)
                    AnnouncementListItemCard(
                        announcement = ann,
                        isRead = isRead,
                        nowMillis = state.nowMillis(),
                        timeZone = state.timeZone,
                        colorToken = colorToken,
                        isDark = isDark,
                        onClick = { onSelectAnnouncement(ann) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnnouncementListItemCard(
    announcement: Announcement,
    isRead: Boolean,
    nowMillis: Long,
    timeZone: java.util.TimeZone,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val ink = colorToken.accessibleInk(isDark)
    val tint = colorToken.softTint(isDark)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (!isRead) 1.25.dp else 0.5.dp,
            color = if (!isRead) ink.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (!isRead) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(ink)
                        )
                    }
                    if (announcement.isPinned) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = tint
                        ) {
                            Text(
                                text = "PINNED",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ink,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (announcement.isImportant) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = "IMPORTANT",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = if (announcement.authorRole != null) {
                            "${announcement.author} • ${announcement.authorRole}"
                        } else {
                            announcement.author
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = DateMath.formatRelativeTimestamp(
                        announcement.postedAtMillis,
                        nowMillis,
                        timeZone
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = announcement.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (!isRead) FontWeight.Bold else FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            val previewText = remember(announcement) {
                if (!announcement.bodyHtml.isNullOrBlank()) {
                    Html.fromHtml(announcement.bodyHtml, Html.FROM_HTML_MODE_LEGACY).toString().trim()
                } else {
                    announcement.body
                }
            }

            Text(
                text = previewText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            if (announcement.attachments.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    announcement.attachments.forEach { att ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = attachmentIcon(att.type),
                                    contentDescription = null,
                                    tint = ink,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = att.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
private fun CourseAnnouncementDetailView(
    course: Course,
    announcement: Announcement,
    state: NikuStateHolder,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val accent = colorToken.accessibleInk(isDark)
    val solidAccent = colorToken.toColor()
    val onSolid = colorToken.onSolidColor()
    val isRead = state.isAnnouncementRead(announcement)

    LaunchedEffect(announcement.id) {
        state.markAnnouncementAsRead(announcement.id)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Detail top bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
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
                        contentDescription = "Back to Announcements",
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
                        text = "${course.code} • Announcements",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Announcement Detail",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Badges row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (announcement.isPinned) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colorToken.softTint(isDark)
                    ) {
                        Text(
                            text = "PINNED",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (announcement.isImportant) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = "IMPORTANT",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Title
            Text(
                text = announcement.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Author & Date metadata card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = solidAccent,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = announcement.author.split(" ")
                                    .mapNotNull { it.firstOrNull()?.toString() }
                                    .take(2)
                                    .joinToString(""),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = onSolid
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = announcement.author,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (announcement.authorRole != null) {
                                "${announcement.authorRole} • ${DateMath.formatShortDate(announcement.postedAtMillis, state.timeZone)}"
                            } else {
                                DateMath.formatShortDate(announcement.postedAtMillis, state.timeZone)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            // Content body: Render rich HTML or plain text
            if (!announcement.bodyHtml.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AndroidView(
                        factory = { ctx ->
                            TextView(ctx).apply {
                                setTextColor(if (isDark) 0xFFE2E8F0.toInt() else 0xFF1E293B.toInt())
                                textSize = 15f
                                setLineSpacing(6f, 1.2f)
                                text = Html.fromHtml(announcement.bodyHtml, Html.FROM_HTML_MODE_LEGACY)
                                movementMethod = android.text.method.LinkMovementMethod.getInstance()
                            }
                        },
                        update = { tv ->
                            tv.text = Html.fromHtml(announcement.bodyHtml, Html.FROM_HTML_MODE_LEGACY)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = announcement.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            // Attachments section
            if (announcement.attachments.isNotEmpty()) {
                SectionHeader(title = "Attached Files (${announcement.attachments.size})")

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    announcement.attachments.forEach { att ->
                        AnnouncementAttachmentCard(
                            attachment = att,
                            course = course,
                            state = state,
                            colorToken = colorToken,
                            isDark = isDark
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AnnouncementAttachmentCard(
    attachment: AnnouncementAttachment,
    course: Course,
    state: NikuStateHolder,
    colorToken: CourseColorToken,
    isDark: Boolean
) {
    val context = LocalContext.current
    val accent = colorToken.accessibleInk(isDark)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                openAttachmentInViewer(
                    attachment = attachment,
                    course = course,
                    state = state,
                    context = context
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colorToken.softTint(isDark)
            ) {
                Icon(
                    imageVector = attachmentIcon(attachment.type),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (attachment.formattedSize.isNotBlank()) {
                            append(attachment.formattedSize)
                            append(" • ")
                        }
                        append(attachmentTypeLabel(attachment.type))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open ${attachment.name}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun openAttachmentInViewer(
    attachment: AnnouncementAttachment,
    course: Course,
    state: NikuStateHolder,
    context: android.content.Context
) {
    val lowerType = attachment.type.lowercase()
    val lowerUrl = attachment.url.lowercase()

    when {
        // PDF Attachment -> open in continuous PDF viewer
        lowerType.contains("pdf") || lowerUrl.endsWith(".pdf") -> {
            state.viewerManager.open(
                ViewerItem(
                    id = "att-pdf-${attachment.id}",
                    title = attachment.name,
                    subtitle = "${course.code} • Announcement Attachment (${attachment.formattedSize})",
                    kind = ViewerKind.PDF,
                    courseColorToken = course.defaultColorToken,
                    sourceReference = attachment.url,
                    summary = "Official PDF attachment from course announcement.",
                    courseId = course.id,
                    pdfPages = listOf(
                        "Document: ${attachment.name}\nCourse: ${course.code} - ${course.title}\nAttachment Source: ${attachment.url}\n\nContinuous PDF Viewer active."
                    )
                )
            )
        }

        // Video Attachment (YouTube or stream) -> open in video viewer
        lowerType.contains("video") || lowerUrl.contains("youtube.com") || lowerUrl.contains("youtu.be") || lowerUrl.endsWith(".mp4") -> {
            state.viewerManager.open(
                ViewerItem(
                    id = "att-vid-${attachment.id}",
                    title = attachment.name,
                    subtitle = "${course.code} • Video Recording",
                    kind = ViewerKind.VIDEO,
                    courseColorToken = course.defaultColorToken,
                    sourceReference = attachment.url,
                    summary = "Official lecture recording / video resource."
                )
            )
        }

        // Web Link / HTML resource -> open in Web Viewer
        lowerType.contains("html") || lowerType.contains("web") || lowerUrl.startsWith("http://") || lowerUrl.startsWith("https://") -> {
            state.viewerManager.open(
                ViewerItem(
                    id = "att-web-${attachment.id}",
                    title = attachment.name,
                    subtitle = "${course.code} • Web Resource",
                    kind = ViewerKind.WEB,
                    courseColorToken = course.defaultColorToken,
                    sourceReference = attachment.url,
                    summary = "External campus learning resource link."
                )
            )
        }

        // Generic external launch fallback
        else -> {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(attachment.url))
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
        }
    }
}

private fun attachmentIcon(type: String): androidx.compose.ui.graphics.vector.ImageVector {
    val t = type.lowercase()
    return when {
        t.contains("pdf") -> NikuIcons.Document
        t.contains("image") -> NikuIcons.Layers
        t.contains("video") || t.contains("youtube") -> Icons.Filled.PlayArrow
        t.contains("html") || t.contains("web") -> NikuIcons.Globe
        else -> NikuIcons.Document
    }
}

private fun attachmentTypeLabel(type: String): String {
    val t = type.lowercase()
    return when {
        t.contains("pdf") -> "PDF Document"
        t.contains("image") -> "Image Preview"
        t.contains("youtube") -> "YouTube Video"
        t.contains("video") -> "Video Recording"
        t.contains("html") || t.contains("web") -> "Web Resource"
        else -> "Attachment"
    }
}
