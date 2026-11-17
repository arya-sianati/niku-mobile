package com.niku.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niku.app.model.CourseColorToken
import com.niku.app.model.ExternalEvent
import com.niku.app.model.PlannerSegment
import com.niku.app.model.ResolvedClassSession
import com.niku.app.model.TodoGrouping
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.CompactTaskRow
import com.niku.app.ui.components.CourseColorDot
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.rememberIsDarkTheme
import com.niku.app.ui.theme.LocalReducedMotion
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.softTint
import com.niku.app.ui.theme.toColor
import com.niku.app.util.DateMath
import com.niku.app.util.DayKey
import kotlinx.coroutines.launch
import java.util.TimeZone

private const val WEEK_PAGER_RANGE = 26
private const val WEEK_PAGER_COUNT = WEEK_PAGER_RANGE * 2 + 1

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlannerScreen(
    state: NikuStateHolder,
    modifier: Modifier = Modifier
) {
    var showAddTaskSheet by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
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
                    text = "Planner",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() }
                )
                IconButton(onClick = { showAddTaskSheet = true }) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "New Personal Task"
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                PlannerSegment.entries.forEachIndexed { index, segment ->
                    SegmentedButton(
                        selected = state.plannerSegment == segment,
                        onClick = { state.selectPlannerSegment(segment) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = PlannerSegment.entries.size
                        )
                    ) {
                        Text(segment.label)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (state.plannerSegment) {
                PlannerSegment.TODO -> PlannerTodoBody(state = state)
                PlannerSegment.CALENDAR -> PlannerCalendarBody(state = state)
            }
        }
    }

    if (showAddTaskSheet) {
        QuickPersonalTaskSheet(
            state = state,
            onDismiss = { showAddTaskSheet = false }
        )
    }
}

@Composable
private fun PlannerTodoBody(state: NikuStateHolder) {
    val now = state.nowMillis()
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val groups = state.todoTasksGrouped()

    Column(modifier = Modifier.fillMaxSize()) {
        // Grouping + Show Completed toggle bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TodoGrouping.entries.forEach { grouping ->
                    val selected = state.persisted.todoGrouping == grouping
                    FilterChip(
                        selected = selected,
                        onClick = { state.setTodoGrouping(grouping) },
                        label = { Text(grouping.label) }
                    )
                }
            }
            FilterChip(
                selected = state.persisted.showCompletedInTodo,
                onClick = { state.setShowCompletedInTodo(!state.persisted.showCompletedInTodo) },
                leadingIcon = if (state.persisted.showCompletedInTodo) {
                    {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    null
                },
                label = { Text("Completed") }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (groups.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 64.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No unfinished tasks. Tap + to add a quick personal task.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                groups.forEach { group ->
                    item(key = "header-${group.title}") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.semantics { heading() }
                            ) {
                                if (group.accentColorToken != null) {
                                    CourseColorDot(group.accentColorToken, size = 10.dp)
                                }
                                Text(
                                    text = group.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (group.title == "Overdue") {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onBackground
                                    }
                                )
                                Text(
                                    text = "(${group.tasks.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            GroupedSectionCard {
                                group.tasks.forEachIndexed { idx, task ->
                                    val token = if (task.isPersonal) {
                                        CourseColorToken.INDIGO
                                    } else {
                                        state.courseColor(task.courseId)
                                    }
                                    val courseLabel = task.courseCode ?: "Personal"
                                    CompactTaskRow(
                                        task = task,
                                        courseColorToken = token,
                                        courseLabel = courseLabel,
                                        isDark = isDark,
                                        isManuallyCompleted = state.isManuallyCompleted(task.id),
                                        brightspaceStatus = state.effectiveBrightspaceStatus(task),
                                        nowMillis = now,
                                        greyOutIfFinished = true,
                                        onClick = { state.openTaskDetail(task.id) }
                                    )
                                    if (idx < group.tasks.lastIndex) {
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
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlannerCalendarBody(state: NikuStateHolder) {
    val today = state.currentToday()
    val selectedDate = state.calendarSelectedDate
    val isDark = rememberIsDarkTheme(state.persisted.appearanceMode)
    val now = state.nowMillis()
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()

    val initialOffset = state.weekOffsetForSelectedDate().coerceIn(-WEEK_PAGER_RANGE, WEEK_PAGER_RANGE)
    val pagerState = rememberPagerState(
        initialPage = WEEK_PAGER_RANGE + initialOffset,
        pageCount = { WEEK_PAGER_COUNT }
    )

    // Keep pager aligned if selected date changes via "Today" or another action
    LaunchedEffect(selectedDate) {
        val targetPage = (WEEK_PAGER_RANGE + state.weekOffsetForSelectedDate())
            .coerceIn(0, WEEK_PAGER_COUNT - 1)
        if (pagerState.currentPage != targetPage) {
            if (reducedMotion) {
                pagerState.scrollToPage(targetPage)
            } else {
                pagerState.animateScrollToPage(targetPage)
            }
        }
    }

    // Keep selected date inside the currently swiped week when user swipes horizontally
    LaunchedEffect(pagerState.settledPage) {
        val pageOffset = pagerState.settledPage - WEEK_PAGER_RANGE
        if (pageOffset != state.weekOffsetForSelectedDate()) {
            val targetDays = state.visibleWeekDaysForOffset(pageOffset)
                .ifEmpty { state.weekDaysForOffset(pageOffset) }
            val currentDow = DateMath.dayOfWeek(selectedDate, state.timeZone)
            val matchingDay = targetDays.firstOrNull {
                DateMath.dayOfWeek(it, state.timeZone) == currentDow
            } ?: targetDays.first()
            state.selectCalendarDate(matchingDay)
        }
    }

    var sheetClass by remember { mutableStateOf<ResolvedClassSession?>(null) }
    var sheetEvent by remember { mutableStateOf<ExternalEvent?>(null) }

    val classes = state.classesForCalendarDay(selectedDate)
    val academicTasks = state.academicTasksForCalendarDay(selectedDate)
    val personalTasks = state.personalTasksForCalendarDay(selectedDate)
    val events = state.eventsForCalendarDay(selectedDate)

    // Auto-collapse logic per selected date and section:
    // 1. Classes: start collapsed if empty, or if all items have passed; otherwise default expanded.
    val classesDefaultExpanded = classes.isNotEmpty() && !classes.all { it.isFinished }
    val classesExpanded = state.isCalendarSectionExpanded(selectedDate, "classes", classesDefaultExpanded)

    // 2. Academic Tasks: start collapsed if empty, if all items have passed, or if all tasks are completed; otherwise default expanded.
    val academicTasksAllPassed = academicTasks.isNotEmpty() && academicTasks.all { it.dueAtMillis < now }
    val academicTasksAllCompleted = academicTasks.isNotEmpty() && academicTasks.all { state.isTaskFinishedInPlanner(it) }
    val tasksDefaultExpanded = academicTasks.isNotEmpty() && !academicTasksAllPassed && !academicTasksAllCompleted
    val tasksExpanded = state.isCalendarSectionExpanded(selectedDate, "academic-tasks", tasksDefaultExpanded)

    // 3. External Events: contains external calendar events AND personal planner tasks. Collapsed by default.
    val eventsDefaultExpanded = false
    val eventsExpanded = state.isCalendarSectionExpanded(selectedDate, "external-events", eventsDefaultExpanded)
    val totalEventsCount = events.size + personalTasks.size

    Column(modifier = Modifier.fillMaxSize()) {
        // Week navigation bar (NO month grid view!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = DateMath.formatMonthYear(selectedDate, state.timeZone),
                style = MaterialTheme.typography.titleMedium
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (selectedDate != today) {
                    TextButton(onClick = { state.jumpCalendarToToday() }) {
                        Text("Today")
                    }
                }
                IconButton(
                    onClick = {
                        val prevPage = (pagerState.currentPage - 1).coerceAtLeast(0)
                        scope.launch {
                            if (reducedMotion) pagerState.scrollToPage(prevPage)
                            else pagerState.animateScrollToPage(prevPage)
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous week")
                }
                IconButton(
                    onClick = {
                        val nextPage = (pagerState.currentPage + 1).coerceAtMost(WEEK_PAGER_COUNT - 1)
                        scope.launch {
                            if (reducedMotion) pagerState.scrollToPage(nextPage)
                            else pagerState.animateScrollToPage(nextPage)
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next week")
                }
            }
        }

        // Horizontal weekly strip with swipe pager & numeric deadline counts
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val weekOffset = page - WEEK_PAGER_RANGE
            val days = state.visibleWeekDaysForOffset(weekOffset)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    days.forEach { day ->
                        val isSelected = day == selectedDate
                        val isToday = day == today
                        val deadlineCount = state.deadlineCountForDay(day)
                        WeekDayCell(
                            day = day,
                            weekdayLetter = DateMath.shortWeekdayLetter(day, state.timeZone),
                            isSelected = isSelected,
                            isToday = isToday,
                            deadlineCount = deadlineCount,
                            modifier = Modifier.weight(1f),
                            onClick = { state.selectCalendarDate(day) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = DateMath.formatFullHeaderDate(selectedDate, state.timeZone),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (selectedDate == today) {
                FilterChip(
                    selected = state.persisted.autoHideFinishedClassesToday,
                    onClick = {
                        state.setAutoHideFinishedClassesToday(!state.persisted.autoHideFinishedClassesToday)
                    },
                    label = { Text("Hide finished") }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Collapsible Classes Section
            item(key = "agenda-classes") {
                CollapsibleAgendaSection(
                    title = "Classes",
                    count = classes.size,
                    expanded = classesExpanded,
                    onToggleExpand = { state.toggleCalendarSection(selectedDate, "classes", classesDefaultExpanded) }
                ) {
                    if (classes.isEmpty()) {
                        Text(
                            text = if (selectedDate == today && state.persisted.autoHideFinishedClassesToday) {
                                "No remaining classes today."
                            } else {
                                "No classes scheduled on this day."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    } else {
                        classes.forEachIndexed { idx, resolved ->
                            val colorToken = state.courseColor(resolved.session.courseId)
                            val greyed = resolved.isFinished
                            CalendarClassRow(
                                resolved = resolved,
                                colorToken = colorToken,
                                isDark = isDark,
                                greyed = greyed,
                                onClick = { sheetClass = resolved }
                            )
                            if (idx < classes.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                    }
                }
            }

            // 2. Collapsible Academic Tasks Section (course-related tasks: courseId != null)
            item(key = "agenda-tasks") {
                CollapsibleAgendaSection(
                    title = "Academic Tasks",
                    count = academicTasks.size,
                    expanded = tasksExpanded,
                    onToggleExpand = { state.toggleCalendarSection(selectedDate, "academic-tasks", tasksDefaultExpanded) }
                ) {
                    if (academicTasks.isEmpty()) {
                        Text(
                            text = "No course tasks due on this day.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    } else {
                        academicTasks.forEachIndexed { idx, task ->
                            val token = state.courseColor(task.courseId)
                            CompactTaskRow(
                                task = task,
                                courseColorToken = token,
                                courseLabel = task.courseCode ?: "Course",
                                isDark = isDark,
                                isManuallyCompleted = state.isManuallyCompleted(task.id),
                                brightspaceStatus = state.effectiveBrightspaceStatus(task),
                                nowMillis = now,
                                greyOutIfFinished = true,
                                onClick = { state.openTaskDetail(task.id) }
                            )
                            if (idx < academicTasks.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                    }
                }
            }

            // 3. Collapsible External Events Section (contains external calendar events AND personal tasks)
            item(key = "agenda-events") {
                CollapsibleAgendaSection(
                    title = "External Events",
                    count = totalEventsCount,
                    expanded = eventsExpanded,
                    onToggleExpand = { state.toggleCalendarSection(selectedDate, "external-events", eventsDefaultExpanded) }
                ) {
                    if (totalEventsCount == 0) {
                        Text(
                            text = "No external events or personal tasks on this day.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    } else {
                        // Render personal tasks first
                        personalTasks.forEachIndexed { idx, task ->
                            CompactTaskRow(
                                task = task,
                                courseColorToken = CourseColorToken.INDIGO,
                                courseLabel = "Personal",
                                isDark = isDark,
                                isManuallyCompleted = state.isManuallyCompleted(task.id),
                                brightspaceStatus = state.effectiveBrightspaceStatus(task),
                                nowMillis = now,
                                greyOutIfFinished = true,
                                onClick = { state.openTaskDetail(task.id) }
                            )
                            if (idx < personalTasks.lastIndex || events.isNotEmpty()) {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                        // Render external events
                        events.forEachIndexed { idx, event ->
                            CalendarEventRow(
                                event = event,
                                isPast = event.endAtMillis <= now,
                                timeZone = state.timeZone,
                                onClick = { sheetEvent = event }
                            )
                            if (idx < events.lastIndex) {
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

    // Expandable ModalBottomSheet for tapped Class
    if (sheetClass != null) {
        val target = sheetClass!!
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
        val token = state.courseColor(target.session.courseId)
        ModalBottomSheet(
            onDismissRequest = { sheetClass = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${target.session.courseCode} • ${target.session.sessionType}",
                    style = MaterialTheme.typography.labelLarge,
                    color = token.accessibleInk(isDark)
                )
                Text(
                    text = target.session.courseTitle,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = DateMath.formatTimeRange(
                        target.session.startHour,
                        target.session.startMinute,
                        target.session.endHour,
                        target.session.endMinute
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Location: ${target.session.location}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Instructor: ${target.session.instructor}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        sheetClass = null
                        state.openCourse(target.session.courseId)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open Course Overview")
                }
            }
        }
    }

    // Expandable ModalBottomSheet for tapped External Event
    if (sheetEvent != null) {
        val event = sheetEvent!!
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
        ModalBottomSheet(
            onDismissRequest = { sheetEvent = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = event.category,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${DateMath.formatTimeMillis(event.startAtMillis, state.timeZone)} – ${
                        DateMath.formatTimeMillis(event.endAtMillis, state.timeZone)
                    }",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Location: ${event.location}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Organizer: ${event.organizer}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (event.description.isNotBlank()) {
                    HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = event.description,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekDayCell(
    day: DayKey,
    weekdayLetter: String,
    isSelected: Boolean,
    isToday: Boolean,
    deadlineCount: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .semantics {
                contentDescription = "${day.toStorageString()}, $deadlineCount deadlines"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = weekdayLetter,
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 34.dp, minHeight = 34.dp)
                .clip(CircleShape)
                .background(
                    when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surface
                    }
                )
                .then(
                    if (isToday && !isSelected) {
                        Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 6.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = day.day.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    isSelected -> MaterialTheme.colorScheme.onPrimary
                    isToday -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
        // Numeric deadline count indicator
        if (deadlineCount > 0) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                }
            ) {
                Text(
                    text = deadlineCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CollapsibleAgendaSection(
    title: String,
    count: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    content: @Composable () -> Unit
) {
    GroupedSectionCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .semantics { heading() },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                content()
            }
        }
    }
}

@Composable
private fun CalendarClassRow(
    resolved: ResolvedClassSession,
    colorToken: CourseColorToken,
    isDark: Boolean,
    greyed: Boolean,
    onClick: () -> Unit
) {
    val session = resolved.session
    val barColor = if (greyed) MaterialTheme.colorScheme.onSurfaceVariant else colorToken.toColor()
    val ink = if (greyed) MaterialTheme.colorScheme.onSurfaceVariant else colorToken.accessibleInk(isDark)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clickable(onClick = onClick)
            .alpha(if (greyed) 0.58f else 1f)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .padding(vertical = 2.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(barColor)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = session.courseCode,
                    style = MaterialTheme.typography.titleSmall,
                    color = ink
                )
                if (resolved.isInProgress) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colorToken.softTint(isDark)
                    ) {
                        Text(
                            text = "Now",
                            style = MaterialTheme.typography.labelSmall,
                            color = colorToken.accessibleInk(isDark),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                } else if (greyed) {
                    Text(
                        text = "Finished",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = session.courseTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${session.location} • ${session.sessionType}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = DateMath.formatTimeRange(
                session.startHour,
                session.startMinute,
                session.endHour,
                session.endMinute
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CalendarEventRow(
    event: ExternalEvent,
    isPast: Boolean,
    timeZone: TimeZone,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .alpha(if (isPast) 0.58f else 1f)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(36.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(
                    if (isPast) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.tertiary
                )
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${event.category} • ${event.location}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = DateMath.formatTimeMillis(event.startAtMillis, timeZone),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickPersonalTaskSheet(
    state: NikuStateHolder,
    onDismiss: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val defaultDue = remember { state.defaultNewPersonalTaskDueMillis() }
    var selectedDay by remember { mutableStateOf(DateMath.dayKeyFor(defaultDue, state.timeZone)) }
    var selectedTime by remember { mutableStateOf(DateMath.timeOfDayFor(defaultDue, state.timeZone)) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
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
                    text = "New Personal Task",
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Cancel")
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DateRange,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(DateMath.formatShortDayLabel(selectedDay, state.currentToday(), state.timeZone))
                }
                OutlinedButton(
                    onClick = { showTimePicker = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = NikuIcons.Clock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(selectedTime.format12Hour())
                }
            }

            Button(
                onClick = {
                    val dueMillis = DateMath.atTimeMillis(
                        selectedDay,
                        selectedTime.hour,
                        selectedTime.minute,
                        timeZone = state.timeZone
                    )
                    state.createPersonalTask(
                        title = title,
                        description = description,
                        dueAtMillis = dueMillis
                    )
                    focusManager.clearFocus()
                    onDismiss()
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Add Task")
            }
        }
    }

    if (showDatePicker) {
        val utcTz = remember { TimeZone.getTimeZone("UTC") }
        val initialUtc = remember(selectedDay) {
            DateMath.atTimeMillis(selectedDay, 0, 0, timeZone = utcTz)
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtc)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDay = DateMath.dayKeyFor(millis, utcTz)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Set Date")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = selectedTime.hour,
            initialMinute = selectedTime.minute
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Time") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        selectedTime = com.niku.app.util.TimeOfDay(
                            timePickerState.hour,
                            timePickerState.minute
                        )
                        showTimePicker = false
                    }
                ) {
                    Text("Set Time")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
