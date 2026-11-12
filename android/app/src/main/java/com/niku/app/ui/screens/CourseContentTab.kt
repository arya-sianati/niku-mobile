package com.niku.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niku.app.model.ContentItem
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.model.CourseModule
import com.niku.app.model.CourseSubmodule
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.ManualCheckButton
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.softTint
import com.niku.app.ui.theme.toColor

@Composable
fun CourseContentTab(
    course: Course,
    state: NikuStateHolder
) {
    val modules = state.modulesForCourse(course.id)
    val colorToken = state.courseColor(course.id)
    val accent = colorToken.toColor()
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)

    var activeModuleId by remember(course.id) { mutableStateOf<String?>(null) }
    var activeSubmoduleId by remember(course.id) { mutableStateOf<String?>(null) }

    // Deep-link auto drill-down when coming from Updates -> CourseContent
    val highlightedId = state.highlightedContentItemId
    LaunchedEffect(highlightedId, modules) {
        if (highlightedId != null) {
            for (mod in modules) {
                if (mod.directItems.any { it.id == highlightedId }) {
                    activeModuleId = mod.id
                    activeSubmoduleId = null
                    break
                }
                val matchingSub = mod.submodules.firstOrNull { sub ->
                    sub.items.any { it.id == highlightedId }
                }
                if (matchingSub != null) {
                    activeModuleId = mod.id
                    activeSubmoduleId = matchingSub.id
                    break
                }
            }
        }
    }

    val activeModule = modules.firstOrNull { it.id == activeModuleId }
    val activeSubmodule = activeModule?.submodules?.firstOrNull { it.id == activeSubmoduleId }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "local-sync-note") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = NikuIcons.Document,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Saved locally — syncs to Brightspace when authorized",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (activeModule == null) {
            if (modules.isEmpty()) {
                item(key = "empty-modules") {
                    GroupedSectionCard {
                        Text(
                            text = "No content modules published for this term.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(modules, key = { it.id }) { mod ->
                    ModuleFolderCard(
                        module = mod,
                        completedCount = mod.items.count { state.isContentCompleted(it.id) },
                        colorToken = colorToken,
                        isDark = isDark,
                        onClick = {
                            activeModuleId = mod.id
                            activeSubmoduleId = null
                        }
                    )
                }
            }
        } else if (activeSubmodule == null) {
            item(key = "back-to-modules") {
                FolderBreadcrumbBar(
                    backLabel = "All Modules",
                    currentTitle = activeModule.title,
                    accent = accent,
                    onBack = {
                        activeModuleId = null
                        activeSubmoduleId = null
                    }
                )
            }

            if (activeModule.submodules.isNotEmpty()) {
                items(activeModule.submodules, key = { it.id }) { sub ->
                    SubmoduleFolderCard(
                        submodule = sub,
                        completedCount = sub.items.count { state.isContentCompleted(it.id) },
                        colorToken = colorToken,
                        isDark = isDark,
                        onClick = { activeSubmoduleId = sub.id }
                    )
                }
            }

            if (activeModule.directItems.isNotEmpty()) {
                item(key = "direct-items-card") {
                    GroupedSectionCard {
                        activeModule.directItems.forEachIndexed { index, item ->
                            ContentTopicRow(
                                item = item,
                                isCompleted = state.isContentCompleted(item.id),
                                isHighlighted = item.id == highlightedId,
                                colorToken = colorToken,
                                isDark = isDark,
                                onToggleCompleted = { state.toggleContentCompleted(item.id) },
                                onOpen = {
                                    state.clearHighlightedContentItem()
                                    state.openContentInViewer(item)
                                }
                            )
                            if (index < activeModule.directItems.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "back-to-module") {
                FolderBreadcrumbBar(
                    backLabel = activeModule.title,
                    currentTitle = activeSubmodule.title,
                    accent = accent,
                    onBack = { activeSubmoduleId = null }
                )
            }

            item(key = "submodule-items-card") {
                GroupedSectionCard {
                    activeSubmodule.items.forEachIndexed { index, item ->
                        ContentTopicRow(
                            item = item,
                            isCompleted = state.isContentCompleted(item.id),
                            isHighlighted = item.id == highlightedId,
                            colorToken = colorToken,
                            isDark = isDark,
                            onToggleCompleted = { state.toggleContentCompleted(item.id) },
                            onOpen = {
                                state.clearHighlightedContentItem()
                                state.openContentInViewer(item)
                            }
                        )
                        if (index < activeSubmodule.items.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderBreadcrumbBar(
    backLabel: String,
    currentTitle: String,
    accent: androidx.compose.ui.graphics.Color,
    onBack: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onBack)
                .padding(vertical = 4.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Back to $backLabel",
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = backLabel,
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = currentTitle,
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
private fun ModuleFolderCard(
    module: CourseModule,
    completedCount: Int,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val totalCount = module.items.size
    val accent = colorToken.toColor()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(accent)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = module.title,
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = module.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colorToken.softTint(isDark)
                ) {
                    Text(
                        text = "$completedCount / $totalCount completed • ${
                            if (module.submodules.isNotEmpty()) "${module.submodules.size} folders" else "$totalCount items"
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open module",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SubmoduleFolderCard(
    submodule: CourseSubmodule,
    completedCount: Int,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val accent = colorToken.toColor()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = submodule.title,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = submodule.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colorToken.softTint(isDark)
                ) {
                    Text(
                        text = "$completedCount / ${submodule.items.size} completed",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open subfolder",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ContentTopicRow(
    item: ContentItem,
    isCompleted: Boolean,
    isHighlighted: Boolean,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onToggleCompleted: () -> Unit,
    onOpen: () -> Unit
) {
    val accent = colorToken.toColor()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isHighlighted) colorToken.softTint(isDark)
                else MaterialTheme.colorScheme.surface
            )
            .clickable(onClick = onOpen)
            .alpha(if (isCompleted) 0.72f else 1f)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ManualCheckButton(
            checked = isCompleted,
            accentColor = accent,
            contentDescriptionText = if (isCompleted) {
                "Mark ${item.title} unread"
            } else {
                "Mark ${item.title} completed locally"
            },
            onToggle = onToggleCompleted
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colorToken.softTint(isDark)
                ) {
                    Text(
                        text = item.type.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = item.durationOrPages,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None
            )
            Text(
                text = item.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Open ${item.title}",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
