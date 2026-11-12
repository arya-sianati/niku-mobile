#if canImport(SwiftUI)
import SwiftUI

public struct PlannerView: View {
    public let store: NikuStore
    @Binding public var path: NavigationPath

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @ScaledMetric(relativeTo: .body) private var weeklyStripHeight: CGFloat = 92
    @State private var showingNewPersonalTaskSheet = false
    @State private var selectedClassItem: CalendarClassAgendaItem?
    @State private var selectedEventItem: CalendarEventAgendaItem?

    @State private var classesExpanded = true
    @State private var tasksExpanded = true
    @State private var eventsExpanded = true

    public init(store: NikuStore, path: Binding<NavigationPath>) {
        self.store = store
        self._path = path
    }

    public var body: some View {
        let segmentBinding = Binding<PlannerSegment>(
            get: { store.persistedState.plannerSelectedSegment },
            set: { newValue in
                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                    store.setPlannerSelectedSegment(newValue)
                }
            }
        )

        VStack(spacing: 0) {
            Picker("Planner Mode", selection: segmentBinding) {
                ForEach(PlannerSegment.allCases) { segment in
                    Text(segment.displayName).tag(segment)
                }
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
            .background(NikuTheme.cardBackground)

            Divider()

            if store.persistedState.plannerSelectedSegment == .toDo {
                toDoContent
            } else {
                calendarContent
            }
        }
        .background(NikuTheme.groupedBackground)
        .navigationTitle("Planner")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Button {
                    showingNewPersonalTaskSheet = true
                } label: {
                    Image(systemName: "plus")
                }
                .accessibilityLabel("Add Personal Task")
            }
        }
        .sheet(isPresented: $showingNewPersonalTaskSheet) {
            NewPersonalTaskSheet(store: store)
        }
        .sheet(item: $selectedClassItem) { classItem in
            ClassSessionDetailSheet(
                item: classItem,
                course: store.course(id: classItem.session.courseId),
                onOpenCourse: { courseId in
                    path.append(AppRoute.course(courseId: courseId, initialCategory: .overview))
                }
            )
        }
        .sheet(item: $selectedEventItem) { eventItem in
            ExternalEventDetailSheet(item: eventItem)
        }
    }

    // MARK: - To-Do Segment

    private var toDoContent: some View {
        let groupingBinding = Binding<ToDoGrouping>(
            get: { store.persistedState.toDoGrouping },
            set: { store.setToDoGrouping($0) }
        )
        let showCompletedBinding = Binding<Bool>(
            get: { store.persistedState.showCompletedInPlanner },
            set: { store.setShowCompletedInPlanner($0) }
        )
        let sections = store.toDoSections

        return VStack(spacing: 0) {
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 12) {
                    groupByMenu(groupingBinding: groupingBinding)
                    Spacer(minLength: 8)
                    Toggle(isOn: showCompletedBinding) {
                        Text("Show Completed")
                            .font(.caption.weight(.medium))
                    }
                    .toggleStyle(.switch)
                    .controlSize(.mini)
                }

                VStack(alignment: .leading, spacing: 8) {
                    groupByMenu(groupingBinding: groupingBinding)
                    Toggle("Show Completed", isOn: showCompletedBinding)
                        .font(.subheadline)
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
            .background(NikuTheme.cardBackground.opacity(0.6))

            if sections.isEmpty {
                Spacer()
                VStack(spacing: 10) {
                    Image(systemName: "checkmark.circle.fill")
                        .font(.largeTitle)
                        .foregroundStyle(CourseColorToken.emerald.color)
                    Text("No To-Do items to show")
                        .font(.headline)
                    Text("Tap + to add a personal task or enable Show Completed.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                }
                .padding(24)
                Spacer()
            } else {
                List {
                    ForEach(sections) { section in
                        Section {
                            ForEach(section.items) { item in
                                ToDoTaskRow(
                                    item: item,
                                    referenceDate: store.referenceDate,
                                    calendar: store.calendar,
                                    onToggleManualCompletion: {
                                        withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                            store.toggleManualCompletion(itemId: item.id)
                                        }
                                    },
                                    onOpenDetail: {
                                        path.append(AppRoute.taskDetail(taskId: item.id))
                                    }
                                )
                            }
                        } header: {
                            HStack(spacing: 6) {
                                if let sectionColor = section.courseColor {
                                    CourseColorDot(color: sectionColor.color, size: 8)
                                }
                                Text(section.title)
                            }
                        }
                    }
                }
                #if os(iOS)
                .listStyle(.insetGrouped)
                #endif
            }
        }
    }

    // MARK: - Calendar Segment (7-Day Weekly Strip, NO Month View)

    private var calendarContent: some View {
        let weekOffsetBinding = Binding<Int>(
            get: { store.calendarWeekOffset },
            set: { newOffset in
                store.setCalendarWeekOffset(newOffset)
            }
        )
        let isViewingToday = store.calendar.isDate(store.calendarSelectedDate, inSameDayAs: store.referenceDate)
        let classes = store.calendarClassesForSelectedDay
        let tasks = store.calendarTasksForSelectedDay
        let events = store.calendarEventsForSelectedDay

        return VStack(spacing: 0) {
            // Selected Month Header + Quick Today + Auto-hide Finished Today Toggle
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 10) {
                    calendarMonthAndTodayControls(isViewingToday: isViewingToday)
                    Spacer(minLength: 8)
                    if isViewingToday {
                        autoHideFinishedButton
                    }
                }

                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: 10) {
                        calendarMonthAndTodayControls(isViewingToday: isViewingToday)
                        Spacer()
                    }
                    if isViewingToday {
                        autoHideFinishedButton
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 10)
            .padding(.bottom, 6)
            .background(NikuTheme.cardBackground)

            // Horizontal 7-Day Weekly Strip with swipe pagination & deadline counts
            TabView(selection: weekOffsetBinding) {
                ForEach(-12...12, id: \.self) { offset in
                    let days = store.calendarWeekDays(weekOffset: offset)
                    HStack(spacing: 4) {
                        ForEach(days) { day in
                            if store.persistedState.calendarShowWeekends || !store.calendar.isDateInWeekend(day.date) {
                                WeeklyStripDayCell(day: day) {
                                    withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                        store.selectCalendarDate(day.date)
                                    }
                                }
                            }
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.bottom, 10)
                    .tag(offset)
                }
            }
            #if os(iOS)
            .tabViewStyle(.page(indexDisplayMode: .never))
            #endif
            .frame(height: weeklyStripHeight)
            .background(NikuTheme.cardBackground)

            Divider()

            // Collapsible Agenda Sections for Selected Day
            ScrollView {
                VStack(spacing: 14) {
                    HStack {
                        Text(NikuDateFormatter.mediumDate(store.calendarSelectedDate))
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.secondary)
                        Spacer()
                    }
                    .padding(.top, 4)

                    // 1. Classes Section
                    CollapsibleAgendaSection(
                        title: "Classes",
                        count: classes.count,
                        systemImage: "building.columns",
                        isExpanded: $classesExpanded,
                        reduceMotion: reduceMotion
                    ) {
                        if classes.isEmpty {
                            emptyAgendaRow(
                                isViewingToday && store.persistedState.autoHideFinishedClassesToday
                                ? "No remaining classes today."
                                : "No classes scheduled."
                            )
                        } else {
                            ForEach(classes) { item in
                                Button {
                                    selectedClassItem = item
                                } label: {
                                    HStack(spacing: 12) {
                                        RoundedRectangle(cornerRadius: 3, style: .continuous)
                                            .fill(item.isGreyed ? Color.secondary.opacity(0.45) : item.courseColor.color)
                                            .frame(width: 5, height: 38)
                                            .accessibilityHidden(true)

                                        VStack(alignment: .leading, spacing: 3) {
                                            Text("\(item.session.courseCode) • \(item.session.sessionType)")
                                                .font(.subheadline.weight(.semibold))
                                                .foregroundStyle(item.isGreyed ? .secondary : .primary)
                                            Text(item.session.location)
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                        }

                                        Spacer()

                                        VStack(alignment: .trailing, spacing: 2) {
                                            Text(NikuDateFormatter.timeRange(start: item.session.startTime, end: item.session.endTime))
                                                .font(.caption.weight(.medium))
                                                .foregroundStyle(.secondary)
                                            if item.isFinished {
                                                Text("Finished")
                                                    .font(.caption2)
                                                    .foregroundStyle(.secondary)
                                            }
                                        }
                                    }
                                    .opacity(item.isGreyed ? 0.65 : 1.0)
                                    .nikuCard(padding: 12)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    // 2. Academic Tasks Section (incomplete retain course color; completed visible greyed)
                    CollapsibleAgendaSection(
                        title: "Academic Tasks",
                        count: tasks.count,
                        systemImage: "checklist",
                        isExpanded: $tasksExpanded,
                        reduceMotion: reduceMotion
                    ) {
                        if tasks.isEmpty {
                            emptyAgendaRow("No tasks due on this date.")
                        } else {
                            ForEach(tasks) { task in
                                let completed = task.isCompletedForPlanner
                                let accent = completed
                                    ? Color.secondary.opacity(0.5)
                                    : (task.courseColor?.color ?? CourseColorToken.amber.color)

                                Button {
                                    path.append(AppRoute.taskDetail(taskId: task.id))
                                } label: {
                                    HStack(spacing: 12) {
                                        RoundedRectangle(cornerRadius: 3, style: .continuous)
                                            .fill(accent)
                                            .frame(width: 5, height: 40)
                                            .accessibilityHidden(true)

                                        VStack(alignment: .leading, spacing: 4) {
                                            Text(task.title)
                                                .font(.subheadline.weight(.semibold))
                                                .strikethrough(completed)
                                                .foregroundStyle(completed ? .secondary : .primary)
                                                .multilineTextAlignment(.leading)

                                            HStack(spacing: 6) {
                                                Text(task.courseCode)
                                                    .font(.caption.weight(.medium))
                                                    .foregroundStyle(completed ? .secondary : accent)
                                                Text("• \(task.dueDate.formatted(.dateTime.hour().minute()))")
                                                    .font(.caption)
                                                    .foregroundStyle(.secondary)
                                            }
                                        }

                                        Spacer()

                                        if completed {
                                            Image(systemName: task.brightspaceStatus.isSubmitted ? "checkmark.seal.fill" : "checkmark.circle.fill")
                                                .foregroundStyle(.secondary)
                                        } else {
                                            ActivityTypeBadge(type: task.type)
                                        }
                                    }
                                    .opacity(completed ? 0.65 : 1.0)
                                    .nikuCard(padding: 12)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    // 3. External Events Section
                    CollapsibleAgendaSection(
                        title: "External Events",
                        count: events.count,
                        systemImage: "calendar.badge.plus",
                        isExpanded: $eventsExpanded,
                        reduceMotion: reduceMotion
                    ) {
                        if events.isEmpty {
                            emptyAgendaRow("No external events scheduled.")
                        } else {
                            ForEach(events) { item in
                                Button {
                                    selectedEventItem = item
                                } label: {
                                    HStack(spacing: 12) {
                                        RoundedRectangle(cornerRadius: 3, style: .continuous)
                                            .fill(item.isGreyed ? Color.secondary.opacity(0.45) : CourseColorToken.teal.color)
                                            .frame(width: 5, height: 38)
                                            .accessibilityHidden(true)

                                        VStack(alignment: .leading, spacing: 3) {
                                            Text(item.event.title)
                                                .font(.subheadline.weight(.semibold))
                                                .foregroundStyle(item.isGreyed ? .secondary : .primary)
                                            Text("\(item.event.category) • \(item.event.location)")
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                        }

                                        Spacer()

                                        Text(NikuDateFormatter.timeRange(start: item.event.startTime, end: item.event.endTime))
                                            .font(.caption.weight(.medium))
                                            .foregroundStyle(.secondary)
                                    }
                                    .opacity(item.isGreyed ? 0.65 : 1.0)
                                    .nikuCard(padding: 12)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
            }
        }
    }

    private func emptyAgendaRow(_ message: String) -> some View {
        Text(message)
            .font(.subheadline)
            .foregroundStyle(.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .nikuCard(padding: 12)
    }
}

// MARK: - Subviews

private struct ToDoTaskRow: View {
    let item: PlannerTaskItem
    let referenceDate: Date
    let calendar: Calendar
    let onToggleManualCompletion: () -> Void
    let onOpenDetail: () -> Void

    var body: some View {
        let token = item.courseColor ?? .amber
        let accent = token.color
        let accentText = token.textColor
        let overdue = item.isOverdue(relativeTo: referenceDate)
        let isSubmitted = item.brightspaceStatus.isSubmitted
        let isDone = item.isCompletedForPlanner

        HStack(spacing: 12) {
            if isSubmitted {
                Image(systemName: "checkmark.seal.fill")
                    .font(.title3)
                    .foregroundStyle(CourseColorToken.emerald.textColor)
                    .accessibilityLabel(item.brightspaceStatus.statusLabel)
            } else {
                Button(action: onToggleManualCompletion) {
                    Image(systemName: item.isManuallyCompleted ? "checkmark.circle.fill" : "circle")
                        .font(.title3)
                        .foregroundStyle(item.isManuallyCompleted ? CourseColorToken.emerald.textColor : Color.secondary)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(item.isManuallyCompleted ? "Unmark \(item.title) done" : "Mark \(item.title) done in Planner")
            }

            Button(action: onOpenDetail) {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Text(item.title)
                            .font(.subheadline.weight(.semibold))
                            .strikethrough(isDone)
                            .foregroundStyle(isDone ? .secondary : .primary)
                            .lineLimit(2)
                        Spacer(minLength: 4)
                        ActivityTypeBadge(type: item.type)
                    }

                    HStack(spacing: 6) {
                        if !item.isPersonal {
                            CourseColorDot(color: accent, size: 8)
                            Text(item.courseCode)
                                .font(.caption.weight(.medium))
                                .foregroundStyle(isDone ? .secondary : accentText)
                            Text("•")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Text(NikuDateFormatter.deadlineLabel(
                            for: item.dueDate,
                            relativeTo: referenceDate,
                            isCompleted: isDone,
                            calendar: calendar
                        ))
                        .font(.caption)
                        .foregroundStyle(overdue ? Color.red : Color.secondary)
                    }

                    if !item.isPersonal && item.isManuallyCompleted && !isSubmitted {
                        Text("Done in Planner • Not submitted on Brightspace")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    } else if isSubmitted {
                        Text(item.brightspaceStatus.statusLabel)
                            .font(.caption2)
                            .foregroundStyle(CourseColorToken.emerald.textColor)
                    }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
        .padding(.vertical, 2)
    }
}

private struct WeeklyStripDayCell: View {
    let day: CalendarDayInfo
    let onSelect: () -> Void

    @ScaledMetric(relativeTo: .subheadline) private var dayCircleSize: CGFloat = 32

    var body: some View {
        Button(action: onSelect) {
            VStack(spacing: 4) {
                Text(day.date.formatted(.dateTime.weekday(.abbreviated)).uppercased())
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(day.isSelected ? CourseColorToken.cobalt.textColor : .secondary)

                ZStack {
                    if day.isSelected {
                        Circle()
                            .fill(NikuTheme.accentBlue)
                            .frame(width: dayCircleSize, height: dayCircleSize)
                    } else if day.isToday {
                        Circle()
                            .strokeBorder(NikuTheme.accentBlue, lineWidth: 1.5)
                            .frame(width: dayCircleSize, height: dayCircleSize)
                    }

                    Text(day.date.formatted(.dateTime.day()))
                        .font(.subheadline.weight(day.isSelected || day.isToday ? .bold : .medium))
                        .foregroundStyle(
                            day.isSelected ? Color.white : (day.isPastDate ? Color.secondary : Color.primary)
                        )
                }

                // Numeric deadline count per day
                if day.unfinishedDeadlineCount > 0 {
                    Text("\(day.unfinishedDeadlineCount)")
                        .font(.caption2.weight(.bold))
                        .padding(.horizontal, 6)
                        .padding(.vertical, 1)
                        .background(day.isSelected ? NikuTheme.accentBlue.opacity(0.18) : CourseColorToken.amber.color.opacity(0.18))
                        .foregroundStyle(day.isSelected ? CourseColorToken.cobalt.textColor : CourseColorToken.amber.textColor)
                        .clipShape(Capsule())
                } else {
                    Text("0")
                        .font(.caption2)
                        .opacity(0)
                        .padding(.vertical, 1)
                }
            }
            .frame(maxWidth: .infinity)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("\(day.date.formatted(.dateTime.weekday(.wide).month().day())), \(day.unfinishedDeadlineCount) deadlines")
        .accessibilityAddTraits(day.isSelected ? [.isSelected] : [])
    }
}

private extension PlannerView {
    func groupByMenu(groupingBinding: Binding<ToDoGrouping>) -> some View {
        Menu {
            Picker("Group By", selection: groupingBinding) {
                ForEach(ToDoGrouping.allCases) { mode in
                    Text(mode.displayName).tag(mode)
                }
            }
        } label: {
            Label("Group: \(store.persistedState.toDoGrouping.displayName)", systemImage: "line.3.horizontal.decrease.circle")
                .font(.caption.weight(.semibold))
                .padding(.horizontal, 10)
                .padding(.vertical, 6)
                .background(NikuTheme.subtleFill)
                .clipShape(Capsule())
        }
    }

    @ViewBuilder
    func calendarMonthAndTodayControls(isViewingToday: Bool) -> some View {
        Text(store.calendarSelectedDate.formatted(.dateTime.month(.wide).year()))
            .font(.headline)

        if !isViewingToday {
            Button("Today") {
                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                    store.jumpCalendarToToday()
                }
            }
            .font(.caption.weight(.semibold))
            .padding(.horizontal, 8)
            .padding(.vertical, 4)
            .background(NikuTheme.accentBlue.opacity(0.14))
            .foregroundStyle(CourseColorToken.cobalt.textColor)
            .clipShape(Capsule())
        }
    }

    var autoHideFinishedButton: some View {
        Button {
            withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                store.setAutoHideFinishedClassesToday(!store.persistedState.autoHideFinishedClassesToday)
            }
        } label: {
            Label(
                store.persistedState.autoHideFinishedClassesToday ? "Finished Hidden" : "Showing All",
                systemImage: store.persistedState.autoHideFinishedClassesToday ? "eye.slash" : "eye"
            )
            .font(.caption.weight(.medium))
            .foregroundStyle(.secondary)
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Toggle auto-hide finished classes today")
    }
}

private struct CollapsibleAgendaSection<Content: View>: View {
    let title: String
    let count: Int
    let systemImage: String
    @Binding var isExpanded: Bool
    let reduceMotion: Bool
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button {
                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                    isExpanded.toggle()
                }
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: systemImage)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(NikuTheme.accentBlue)
                    Text(title)
                        .font(.headline)
                        .foregroundStyle(.primary)
                    Text("\(count)")
                        .font(.caption.weight(.bold))
                        .padding(.horizontal, 7)
                        .padding(.vertical, 2)
                        .background(NikuTheme.subtleFill)
                        .foregroundStyle(.secondary)
                        .clipShape(Capsule())
                    Spacer()
                    Image(systemName: isExpanded ? "chevron.down" : "chevron.right")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("\(title), \(count) items, \(isExpanded ? "expanded" : "collapsed")")

            if isExpanded {
                VStack(spacing: 8) {
                    content()
                }
            }
        }
    }
}

/// Ultra-fast `+` Personal Task sheet: Title, Optional Description, native DatePicker prefilled to Tomorrow.
public struct NewPersonalTaskSheet: View {
    public let store: NikuStore

    @Environment(\.dismiss) private var dismiss
    @FocusState private var activeField: SheetField?
    @State private var title: String = ""
    @State private var descriptionText: String = ""
    @State private var dueDate: Date

    private enum SheetField: Hashable {
        case title
        case description
    }

    public init(store: NikuStore) {
        self.store = store
        _dueDate = State(initialValue: PlannerLogic.defaultPersonalTaskDate(from: store.referenceDate, calendar: store.calendar))
    }

    public var body: some View {
        NavigationStack {
            Form {
                TextField("Title", text: $title)
                    .focused($activeField, equals: .title)
                TextField("Description (Optional)", text: $descriptionText, axis: .vertical)
                    .focused($activeField, equals: .description)
                    .lineLimit(2...4)
                DatePicker("Due Date", selection: $dueDate)
            }
            .navigationTitle("New Personal Task")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            .scrollDismissesKeyboard(.interactively)
            #endif
            .onAppear {
                activeField = .title
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        activeField = nil
                        dismiss()
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Add") {
                        activeField = nil
                        store.addPersonalTask(title: title, description: descriptionText, dueDate: dueDate)
                        dismiss()
                    }
                    .disabled(title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
                #if os(iOS)
                ToolbarItemGroup(placement: .keyboard) {
                    Spacer()
                    Button("Done") { activeField = nil }
                }
                #endif
            }
        }
    }
}
#endif
