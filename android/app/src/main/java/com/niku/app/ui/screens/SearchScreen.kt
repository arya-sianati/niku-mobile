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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.search.SearchCategory
import com.niku.app.search.SearchCompletionFilter
import com.niku.app.search.SearchEntityKind
import com.niku.app.search.SearchResult
import com.niku.app.search.SearchTermFilter
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.HighlightedSnippetText
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.softTint
import com.niku.app.ui.theme.toColor
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    state: NikuStateHolder,
    modifier: Modifier = Modifier
) {
    val session = state.searchSession
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    var showCoursePicker by remember { mutableStateOf(false) }
    var showTermMenu by remember { mutableStateOf(false) }
    var showCompletionMenu by remember { mutableStateOf(false) }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = session.scrollIndex.coerceAtLeast(0),
        initialFirstVisibleItemScrollOffset = session.scrollOffsetPx.coerceAtLeast(0)
    )

    // Restore scroll position cleanly on Back from destination & keep state in sync
    LaunchedEffect(session.isOpen) {
        if (session.isOpen) {
            if (session.query.isBlank() && !session.hasActiveFilters) {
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

    val allCoursesCount = state.snapshot.courses.size
    val selectedCourseCount = if (session.coursesInitialized) session.selectedCourseIds.size else allCoursesCount
    val recentSearches = state.persisted.recentSearchQueries
    val recentlyOpened = remember(state.persisted.recentlyOpenedItems, state.persisted.userCreatedThreads, state.persisted.userPostReplies, state.persisted.personalTasks) {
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
            // Top Search Bar Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = session.query,
                    onValueChange = { state.updateSearchQuery(it) },
                    placeholder = {
                        Text(
                            text = "Search courses, deadlines, PDFs...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (session.query.isNotEmpty()) {
                            IconButton(onClick = { state.updateSearchQuery("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear search query"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(26.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            state.submitCurrentSearchToRecent()
                            focusManager.clearFocus()
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                )

                TextButton(
                    onClick = {
                        focusManager.clearFocus()
                        state.closeSearch()
                    }
                ) {
                    Text("Close")
                }
            }

            // Exact 7 Category Chips
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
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

            // Secondary Filter Bar: Courses Multi-Select + Term + Completion + NL Active Tags
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "filter-courses") {
                    val coursesLabel = when {
                        session.zeroCoursesSelected -> "0 Courses"
                        selectedCourseCount == allCoursesCount -> "All Courses"
                        else -> "$selectedCourseCount Courses"
                    }
                    FilterChip(
                        selected = selectedCourseCount != allCoursesCount,
                        onClick = { showCoursePicker = true },
                        label = { Text(coursesLabel) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Filled.ArrowDropDown,
                                contentDescription = "Filter courses",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                }

                item(key = "filter-term") {
                    Box {
                        FilterChip(
                            selected = session.termFilter != SearchTermFilter.ALL,
                            onClick = { showTermMenu = true },
                            label = { Text(session.termFilter.label) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = "Filter term",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        )
                        DropdownMenu(
                            expanded = showTermMenu,
                            onDismissRequest = { showTermMenu = false }
                        ) {
                            SearchTermFilter.entries.forEach { tf ->
                                DropdownMenuItem(
                                    text = { Text(tf.label) },
                                    trailingIcon = if (tf == session.termFilter) {
                                        { Icon(Icons.Filled.Check, contentDescription = "Selected", modifier = Modifier.size(18.dp)) }
                                    } else null,
                                    onClick = {
                                        state.selectSearchTermFilter(tf)
                                        showTermMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                item(key = "filter-completion") {
                    Box {
                        val compLabel = if (session.completionFilter == SearchCompletionFilter.ALL) {
                            "Status: All"
                        } else {
                            session.completionFilter.label
                        }
                        FilterChip(
                            selected = session.completionFilter != SearchCompletionFilter.ALL,
                            onClick = { showCompletionMenu = true },
                            label = { Text(compLabel) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = "Filter completion status",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        )
                        DropdownMenu(
                            expanded = showCompletionMenu,
                            onDismissRequest = { showCompletionMenu = false }
                        ) {
                            SearchCompletionFilter.entries.forEach { cf ->
                                DropdownMenuItem(
                                    text = { Text(cf.label) },
                                    trailingIcon = if (cf == session.completionFilter) {
                                        { Icon(Icons.Filled.Check, contentDescription = "Selected", modifier = Modifier.size(18.dp)) }
                                    } else null,
                                    onClick = {
                                        state.selectSearchCompletionFilter(cf)
                                        showCompletionMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (session.hasActiveFilters) {
                    item(key = "filter-reset") {
                        FilterChip(
                            selected = false,
                            onClick = { state.resetSearchFilters() },
                            label = { Text("Reset Filters") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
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

            // Explicit 0-Courses Selected Indicator + Select All CTA (never falls back to all!)
            if (session.zeroCoursesSelected) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "0 courses selected",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "Course-scoped results are hidden until at least one course is selected.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        TextButton(onClick = { state.selectAllSearchCourses() }) {
                            Text("Select All")
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)

            val showInitialEmptyState = session.query.isBlank() && !session.hasActiveFilters
            if (showInitialEmptyState) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (recentSearches.isNotEmpty() || recentlyOpened.isNotEmpty()) {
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

                    if (recentSearches.isEmpty() && recentlyOpened.isEmpty()) {
                        item(key = "search-empty-guide") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Search everything in Niku",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Search courses, deadlines, syllabi, cached PDF text, announcements, unlocked discussions, grades, and settings.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Try natural queries like \"overdue\", \"due tomorrow\", or \"unfinished cs 4120\".",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (session.results.isEmpty()) {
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
                        Text(
                            text = if (session.zeroCoursesSelected) {
                                "No results because 0 courses are selected"
                            } else {
                                "No matching results"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (session.zeroCoursesSelected) {
                                "Select one or more courses to search course content, tasks, and updates."
                            } else {
                                "Try a different keyword, clear a filter, or check spelling."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (session.zeroCoursesSelected) {
                            Button(onClick = { state.selectAllSearchCourses() }) {
                                Text("Select All Courses")
                            }
                        } else if (session.hasActiveFilters) {
                            OutlinedButton(onClick = { state.resetSearchFilters() }) {
                                Text("Reset Filters")
                            }
                        }
                    }
                }
            } else {
                // Single flat relevance-ranked result list: NO section headers, NO carousel, NO long-press menus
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
    }

    if (showCoursePicker) {
        SearchCoursesMultiSelectSheet(
            state = state,
            onDismiss = { showCoursePicker = false }
        )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchCoursesMultiSelectSheet(
    state: NikuStateHolder,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val session = state.searchSession
    val selectedIds = if (session.coursesInitialized) {
        session.selectedCourseIds
    } else {
        state.snapshot.courses.map { it.id }.toSet()
    }
    val terms = state.terms()
    val currentTermIds = terms.filter { it.isCurrent }.map { it.id }.toSet()
    val currentCourses = state.snapshot.courses.filter { it.termId in currentTermIds }
    val archivedCourses = state.snapshot.courses.filter { it.termId !in currentTermIds }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter by Courses",
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close courses filter")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { state.selectAllSearchCourses() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Select All")
                }
                OutlinedButton(
                    onClick = { state.clearAllSearchCourses() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Clear All")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (currentCourses.isNotEmpty()) {
                    item(key = "grp-current") {
                        Text(
                            text = "CURRENT TERM",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(currentCourses, key = { "csel-${it.id}" }) { course ->
                        CourseSelectionRow(
                            course = course,
                            colorToken = state.courseColor(course.id),
                            checked = course.id in selectedIds,
                            onToggle = { state.toggleSearchCourseSelection(course.id) }
                        )
                    }
                }

                if (archivedCourses.isNotEmpty()) {
                    item(key = "grp-archived") {
                        Text(
                            text = "ARCHIVED TERMS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                    }
                    items(archivedCourses, key = { "csel-${it.id}" }) { course ->
                        CourseSelectionRow(
                            course = course,
                            colorToken = state.courseColor(course.id),
                            checked = course.id in selectedIds,
                            onToggle = { state.toggleSearchCourseSelection(course.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseSelectionRow(
    course: Course,
    colorToken: CourseColorToken,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = { onToggle() }
            )
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(colorToken.toColor())
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = course.code,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = course.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
