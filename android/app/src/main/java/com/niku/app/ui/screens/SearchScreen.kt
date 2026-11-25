package com.niku.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niku.app.model.CourseColorToken
import com.niku.app.search.SearchCategory
import com.niku.app.search.SearchEntityKind
import com.niku.app.search.SearchResult
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.HighlightedSnippetText
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.LocalReducedMotion
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.softTint
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun SearchScreen(
    state: NikuStateHolder,
    modifier: Modifier = Modifier
) {
    val session = state.searchSession
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val reducedMotion = LocalReducedMotion.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = session.scrollIndex.coerceAtLeast(0),
        initialFirstVisibleItemScrollOffset = session.scrollOffsetPx.coerceAtLeast(0)
    )
    val categoryListState = rememberLazyListState()

    BackHandler(enabled = session.isOpen) {
        focusManager.clearFocus()
        state.closeSearch()
    }

    // Restore scroll position cleanly on Back from destination & auto-focus when opening fresh
    LaunchedEffect(session.isOpen) {
        if (session.isOpen) {
            if (session.query.isBlank() && session.selectedCategory == SearchCategory.ALL) {
                runCatching { focusRequester.requestFocus() }
            }
            if (session.scrollIndex > 0 || session.scrollOffsetPx > 0) {
                listState.scrollToItem(
                    session.scrollIndex.coerceAtLeast(0),
                    session.scrollOffsetPx.coerceAtLeast(0)
                )
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (idx, off) ->
                state.updateSearchScrollPosition(idx, off)
            }
    }

    // Keep selected category chip visible in the bottom strip
    LaunchedEffect(session.selectedCategory) {
        val index = SearchCategory.entries.indexOf(session.selectedCategory)
        if (index >= 0) {
            if (reducedMotion) {
                categoryListState.scrollToItem(index)
            } else {
                categoryListState.animateScrollToItem(index)
            }
        }
    }

    val recentSearches = state.persisted.recentSearchQueries
    val recentlyOpened = remember(
        state.persisted.recentlyOpenedItems,
        state.persisted.userCreatedThreads,
        state.persisted.userPostReplies,
        state.persisted.personalTasks
    ) {
        state.sanitizedRecentlyOpened()
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Familiar Material 3 Search Header
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            state.closeSearch()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (session.query.isEmpty()) {
                            Text(
                                text = "Search courses, deadlines, PDFs...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = session.query,
                            onValueChange = { state.updateSearchQuery(it) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    state.submitCurrentSearchToRecent()
                                    focusManager.clearFocus()
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }

                    if (session.query.isNotEmpty()) {
                        IconButton(onClick = { state.updateSearchQuery("") }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear search query",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (session.activeNlLabels.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Smart filters:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    session.activeNlLabels.forEach { label ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)

            // Main Search Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val showInitialEmptyState = session.query.isBlank() && session.selectedCategory == SearchCategory.ALL
                if (showInitialEmptyState) {
                    if (recentSearches.isEmpty() && recentlyOpened.isEmpty()) {
                        SearchEmptyState(
                            headline = "Search everything in Niku",
                            supportingText = "Find courses, deadlines, syllabi, cached PDFs, announcements, and settings. Try \"overdue\" or \"due tomorrow\".",
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            item(key = "history-header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Recent Activity",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(onClick = { state.clearSearchHistory() }) {
                                        Text("Clear History")
                                    }
                                }
                            }

                            if (recentSearches.isNotEmpty()) {
                                item(key = "recent-searches-list") {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "RECENT SEARCHES",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        GroupedSectionCard {
                                            recentSearches.forEachIndexed { idx, entry ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { state.updateSearchQuery(entry.query) }
                                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Search,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Text(
                                                        text = entry.query,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                                if (idx < recentSearches.lastIndex) {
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

                            if (recentlyOpened.isNotEmpty()) {
                                item(key = "recently-opened-list") {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "RECENTLY OPENED",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        GroupedSectionCard {
                                            recentlyOpened.forEachIndexed { idx, entry ->
                                                val colorToken = entry.courseId?.let { state.courseColor(it) } ?: CourseColorToken.INDIGO
                                                val ink = colorToken.accessibleInk(isDark)
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            focusManager.clearFocus()
                                                            state.openRecentlyOpenedEntry(entry)
                                                        }
                                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = colorToken.softTint(isDark)
                                                    ) {
                                                        Icon(
                                                            imageVector = iconForEntityKind(entry.entityKind),
                                                            contentDescription = null,
                                                            tint = ink,
                                                            modifier = Modifier
                                                                .padding(7.dp)
                                                                .size(18.dp)
                                                        )
                                                    }
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = entry.title,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = entry.subtitle,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    if (entry.badgeLabel != null) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = MaterialTheme.colorScheme.surfaceVariant
                                                        ) {
                                                            Text(
                                                                text = entry.badgeLabel,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                if (idx < recentlyOpened.lastIndex) {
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
                    }
                } else if (session.results.isEmpty()) {
                    SearchEmptyState(
                        headline = "No matching results",
                        supportingText = "Try a different keyword, switch categories, or check your spelling.",
                        actionLabel = if (session.selectedCategory != SearchCategory.ALL) "Show All Categories" else null,
                        onAction = if (session.selectedCategory != SearchCategory.ALL) {
                            { state.selectSearchCategory(SearchCategory.ALL) }
                        } else null,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    // Single flat relevance-ranked result list
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(session.results, key = { it.canonicalKey }) { result ->
                            SearchResultRow(
                                result = result,
                                colorToken = result.courseId?.let { state.courseColor(it) } ?: CourseColorToken.INDIGO,
                                isDark = isDark,
                                onClick = {
                                    focusManager.clearFocus()
                                    state.openSearchResult(result)
                                }
                            )
                        }
                    }
                }
            }

            // Bottom Keyboard-Aware Material 3 Category Strip (7 categories)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    LazyRow(
                        state = categoryListState,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(SearchCategory.entries, key = { it.id }) { category ->
                            val selected = session.selectedCategory == category
                            FilterChip(
                                selected = selected,
                                onClick = { state.selectSearchCategory(category) },
                                label = { Text(category.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchEmptyState(
    headline: String,
    supportingText: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Text(
                text = headline,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    result: SearchResult,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val ink = colorToken.accessibleInk(isDark)
    val accentBg = colorToken.softTint(isDark)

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
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accentBg
            ) {
                Icon(
                    imageVector = iconForEntityKind(result.entityKind),
                    contentDescription = result.entityKind.displayType,
                    tint = ink,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = result.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (result.badgeLabel != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = result.badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Text(
                    text = result.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = ink,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (result.snippet.text.isNotBlank()) {
                    HighlightedSnippetText(
                        text = result.snippet.text,
                        highlightRanges = result.snippet.highlightRanges,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        highlightBackground = MaterialTheme.colorScheme.primaryContainer,
                        highlightColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 2
                    )
                }
            }
        }
    }
}

private fun iconForEntityKind(kind: SearchEntityKind): ImageVector = when (kind) {
    SearchEntityKind.COURSE -> NikuIcons.Book
    SearchEntityKind.COURSE_INFO -> Icons.Filled.Info
    SearchEntityKind.ACTIVITY, SearchEntityKind.PERSONAL_TASK -> NikuIcons.Checklist
    SearchEntityKind.EXTERNAL_EVENT -> Icons.Filled.DateRange
    SearchEntityKind.CONTENT_MODULE,
    SearchEntityKind.CONTENT_ITEM,
    SearchEntityKind.PDF_DOCUMENT,
    SearchEntityKind.ATTACHMENT_RESOURCE -> NikuIcons.Document
    SearchEntityKind.ANNOUNCEMENT,
    SearchEntityKind.NOTIFICATION -> Icons.Filled.Notifications
    SearchEntityKind.DISCUSSION_TOPIC,
    SearchEntityKind.DISCUSSION_THREAD,
    SearchEntityKind.DISCUSSION_POST -> NikuIcons.Chat
    SearchEntityKind.GRADE_ITEM -> NikuIcons.Layers
    SearchEntityKind.COURSE_MORE_TOOL -> NikuIcons.FilterSliders
    SearchEntityKind.SETTINGS_DESTINATION -> Icons.Filled.Settings
}
