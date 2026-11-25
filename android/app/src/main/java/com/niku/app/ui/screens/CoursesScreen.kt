package com.niku.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.search.SearchOrigin
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.InlineSearchBarTrigger
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.LocalReducedMotion
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.softTint
import com.niku.app.ui.theme.toColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoursesScreen(
    state: NikuStateHolder,
    modifier: Modifier = Modifier
) {
    val terms = state.terms()
    val selectedTerm = state.selectedTerm()
    val courses = state.coursesForTerm(selectedTerm.id)
    val accessibleTerms = remember(terms, courses) {
        terms.filter { term -> state.coursesForTerm(term.id).isNotEmpty() || term.isCurrent }
    }
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)

    var termMenuExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val reducedMotion = LocalReducedMotion.current
    val showCollapsedSearch by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 72
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Courses",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedVisibility(
                    visible = showCollapsedSearch,
                    enter = if (reducedMotion) EnterTransition.None else fadeIn(),
                    exit = if (reducedMotion) ExitTransition.None else fadeOut()
                ) {
                    IconButton(onClick = { state.openSearch(SearchOrigin.COURSES) }) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search Courses"
                        )
                    }
                }

                Box {
                    IconButton(onClick = { termMenuExpanded = true }) {
                        Icon(
                            imageVector = NikuIcons.MoreVert,
                            contentDescription = "Select Term"
                        )
                    }

                    DropdownMenu(
                        expanded = termMenuExpanded,
                        onDismissRequest = { termMenuExpanded = false }
                    ) {
                        accessibleTerms.forEach { term ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = term.name,
                                        fontWeight = if (term.id == selectedTerm.id) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                trailingIcon = if (term.id == selectedTerm.id) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    state.selectTerm(term.id)
                                    termMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "courses-search-bar") {
                val triggerAlpha by animateFloatAsState(
                    targetValue = if (showCollapsedSearch) 0f else 1f,
                    label = "coursesSearchTriggerAlpha"
                )
                InlineSearchBarTrigger(
                    onClick = { state.openSearch(SearchOrigin.COURSES) },
                    modifier = Modifier.alpha(if (reducedMotion) (if (showCollapsedSearch) 0f else 1f) else triggerAlpha)
                )
            }

            items(courses, key = { it.id }) { course ->
                CourseFullWidthCard(
                    course = course,
                    colorToken = state.courseColor(course.id),
                    isDark = isDark,
                    onClick = { state.openCourse(course.id) }
                )
            }
        }
    }
}

@Composable
private fun CourseFullWidthCard(
    course: Course,
    colorToken: CourseColorToken,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val accent = colorToken.toColor()
    val ink = colorToken.accessibleInk(isDark)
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
                .height(IntrinsicSize.Min)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Subtle accent indicator (10% restrained course-color accent)
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = course.code,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ink
                    )
                    Text(
                        text = "${course.credits} cr",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = course.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = course.instructor,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colorToken.softTint(isDark)
            ) {
                Text(
                    text = "${String.format(java.util.Locale.US, "%.1f", course.currentGradePercent)}% ${course.letterGrade}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
