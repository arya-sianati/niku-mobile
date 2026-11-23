import Foundation

public struct PlannerTaskItem: Identifiable, Equatable, Hashable, Sendable {
    public let id: String
    public let isPersonal: Bool
    public let courseId: String?
    public let courseCode: String
    public let courseName: String
    public let courseColor: CourseColorToken?
    public let title: String
    public let details: String
    public let type: ActivityType
    public let dueDate: Date
    public let isManuallyCompleted: Bool
    public let brightspaceStatus: BrightspaceSubmissionStatus

    public init(
        id: String,
        isPersonal: Bool,
        courseId: String?,
        courseCode: String,
        courseName: String,
        courseColor: CourseColorToken?,
        title: String,
        details: String,
        type: ActivityType,
        dueDate: Date,
        isManuallyCompleted: Bool,
        brightspaceStatus: BrightspaceSubmissionStatus
    ) {
        self.id = id
        self.isPersonal = isPersonal
        self.courseId = courseId
        self.courseCode = courseCode
        self.courseName = courseName
        self.courseColor = courseColor
        self.title = title
        self.details = details
        self.type = type
        self.dueDate = dueDate
        self.isManuallyCompleted = isManuallyCompleted
        self.brightspaceStatus = brightspaceStatus
    }

    /// True if either checked off manually in Planner OR submitted/graded on Brightspace.
    public var isCompletedForPlanner: Bool {
        isManuallyCompleted || brightspaceStatus.isSubmitted
    }

    public func isOverdue(relativeTo referenceDate: Date) -> Bool {
        !isCompletedForPlanner && dueDate < referenceDate
    }
}

public struct PlannerTaskSection: Identifiable, Equatable, Sendable {
    public let id: String
    public let title: String
    public let courseColor: CourseColorToken?
    public let items: [PlannerTaskItem]

    public init(id: String, title: String, courseColor: CourseColorToken? = nil, items: [PlannerTaskItem]) {
        self.id = id
        self.title = title
        self.courseColor = courseColor
        self.items = items
    }
}

public struct CalendarDayInfo: Identifiable, Equatable, Hashable, Sendable {
    public var id: Date { date }
    public let date: Date
    public let isToday: Bool
    public let isPastDate: Bool
    public let isSelected: Bool
    public let unfinishedDeadlineCount: Int
    public let totalDeadlineCount: Int

    public init(
        date: Date,
        isToday: Bool,
        isPastDate: Bool,
        isSelected: Bool,
        unfinishedDeadlineCount: Int,
        totalDeadlineCount: Int
    ) {
        self.date = date
        self.isToday = isToday
        self.isPastDate = isPastDate
        self.isSelected = isSelected
        self.unfinishedDeadlineCount = unfinishedDeadlineCount
        self.totalDeadlineCount = totalDeadlineCount
    }
}

public struct CalendarClassAgendaItem: Identifiable, Equatable, Hashable, Sendable {
    public var id: String { session.id }
    public let session: ClassSession
    public let courseColor: CourseColorToken
    public let isFinished: Bool
    public let isGreyed: Bool

    public init(session: ClassSession, courseColor: CourseColorToken, isFinished: Bool, isGreyed: Bool) {
        self.session = session
        self.courseColor = courseColor
        self.isFinished = isFinished
        self.isGreyed = isGreyed
    }
}

public struct CalendarEventAgendaItem: Identifiable, Equatable, Hashable, Sendable {
    public var id: String { event.id }
    public let event: ExternalEvent
    public let isPastOrFinished: Bool
    public let isGreyed: Bool

    public init(event: ExternalEvent, isPastOrFinished: Bool, isGreyed: Bool) {
        self.event = event
        self.isPastOrFinished = isPastOrFinished
        self.isGreyed = isGreyed
    }
}

public enum PlannerLogic {
    /// Default due date for `+` Personal Task sheet: Tomorrow at 5:00 PM.
    public static func defaultPersonalTaskDate(from referenceDate: Date, calendar: Calendar = .current) -> Date {
        let startOfToday = calendar.startOfDay(for: referenceDate)
        let tomorrow = calendar.date(byAdding: .day, value: 1, to: startOfToday) ?? referenceDate
        return calendar.date(bySettingHour: 17, minute: 0, second: 0, of: tomorrow) ?? tomorrow
    }

    /// Merges academic activities and personal tasks into unified `PlannerTaskItem` models
    /// while keeping manual completion strictly distinct from Brightspace submission status.
    public static func buildTaskItems(
        snapshot: AcademicSnapshot,
        coursePreferences: [String: CoursePreference],
        personalTasks: [PersonalTask],
        manualCompletionItemIds: Set<String>,
        taskSubmissions: [String: TaskSubmissionRecord],
        includeArchivedTerms: Bool = false
    ) -> [PlannerTaskItem] {
        let currentTermIds = Set(snapshot.terms.filter(\.isCurrent).map(\.id))
        let coursesById = Dictionary(uniqueKeysWithValues: snapshot.courses.map { ($0.id, $0) })

        var items: [PlannerTaskItem] = []

        for activity in snapshot.activities {
            guard let course = coursesById[activity.courseId] else { continue }
            if !includeArchivedTerms && !currentTermIds.contains(course.termId) {
                continue
            }
            let pref = coursePreferences[course.id]
            let color = pref?.colorToken ?? course.defaultColor
            let effectiveBrightspaceStatus: BrightspaceSubmissionStatus
            if let localSubmission = taskSubmissions[activity.id], !activity.brightspaceStatus.isSubmitted {
                effectiveBrightspaceStatus = .submitted(
                    submittedAt: localSubmission.submittedAt,
                    attachmentName: localSubmission.attachmentLabel
                )
            } else {
                effectiveBrightspaceStatus = activity.brightspaceStatus
            }

            items.append(PlannerTaskItem(
                id: activity.id,
                isPersonal: false,
                courseId: course.id,
                courseCode: course.code,
                courseName: course.title,
                courseColor: color,
                title: activity.title,
                details: activity.instructions,
                type: activity.type,
                dueDate: activity.dueDate,
                isManuallyCompleted: manualCompletionItemIds.contains(activity.id),
                brightspaceStatus: effectiveBrightspaceStatus
            ))
        }

        for personal in personalTasks {
            items.append(PlannerTaskItem(
                id: personal.id,
                isPersonal: true,
                courseId: nil,
                courseCode: "Personal",
                courseName: "Personal Task",
                courseColor: nil,
                title: personal.title,
                details: personal.description ?? "",
                type: .personal,
                dueDate: personal.dueDate,
                isManuallyCompleted: manualCompletionItemIds.contains(personal.id),
                brightspaceStatus: .notSubmitted
            ))
        }

        return items
    }

    /// Returns unfinished tasks sorted with overdue items first, then earliest upcoming deadlines.
    public static func prioritizedUnfinishedTasks(
        from items: [PlannerTaskItem],
        referenceDate: Date
    ) -> [PlannerTaskItem] {
        items
            .filter { !$0.isCompletedForPlanner }
            .sorted { lhs, rhs in
                let lhsOverdue = lhs.isOverdue(relativeTo: referenceDate)
                let rhsOverdue = rhs.isOverdue(relativeTo: referenceDate)
                if lhsOverdue != rhsOverdue {
                    return lhsOverdue
                }
                if lhs.dueDate != rhs.dueDate {
                    return lhs.dueDate < rhs.dueDate
                }
                return lhs.title < rhs.title
            }
    }

    /// Groups To-Do items by either Due Date (default) or Course, respecting `showCompleted`.
    public static func groupedToDoSections(
        items: [PlannerTaskItem],
        grouping: ToDoGrouping,
        showCompleted: Bool,
        courses: [Course],
        coursePreferences: [String: CoursePreference],
        referenceDate: Date,
        calendar: Calendar = .current
    ) -> [PlannerTaskSection] {
        let filtered = showCompleted ? items : items.filter { !$0.isCompletedForPlanner }

        switch grouping {
        case .dueDate:
            return groupByDueDate(items: filtered, referenceDate: referenceDate, calendar: calendar)
        case .course:
            return groupByCourse(items: filtered, courses: courses, coursePreferences: coursePreferences)
        }
    }

    private static func groupByDueDate(
        items: [PlannerTaskItem],
        referenceDate: Date,
        calendar: Calendar
    ) -> [PlannerTaskSection] {
        let startOfToday = calendar.startOfDay(for: referenceDate)
        let startOfTomorrow = calendar.date(byAdding: .day, value: 1, to: startOfToday) ?? startOfToday
        let startOfDayAfterTomorrow = calendar.date(byAdding: .day, value: 2, to: startOfToday) ?? startOfTomorrow
        let endOfWeekWindow = calendar.date(byAdding: .day, value: 8, to: startOfToday) ?? startOfDayAfterTomorrow

        var overdue: [PlannerTaskItem] = []
        var today: [PlannerTaskItem] = []
        var tomorrow: [PlannerTaskItem] = []
        var thisWeek: [PlannerTaskItem] = []
        var later: [PlannerTaskItem] = []
        var earlierCompleted: [PlannerTaskItem] = []

        for item in items {
            if item.isOverdue(relativeTo: referenceDate) {
                overdue.append(item)
            } else if calendar.isDate(item.dueDate, inSameDayAs: startOfToday) {
                today.append(item)
            } else if item.dueDate < startOfToday {
                // Completed task from before today should not appear under Overdue.
                earlierCompleted.append(item)
            } else if calendar.isDate(item.dueDate, inSameDayAs: startOfTomorrow) {
                tomorrow.append(item)
            } else if item.dueDate < endOfWeekWindow {
                thisWeek.append(item)
            } else {
                later.append(item)
            }
        }

        let sortRule: (PlannerTaskItem, PlannerTaskItem) -> Bool = { lhs, rhs in
            if lhs.isCompletedForPlanner != rhs.isCompletedForPlanner {
                return !lhs.isCompletedForPlanner
            }
            if lhs.dueDate != rhs.dueDate {
                return lhs.dueDate < rhs.dueDate
            }
            return lhs.title < rhs.title
        }

        var sections: [PlannerTaskSection] = []
        if !overdue.isEmpty {
            sections.append(PlannerTaskSection(id: "due-overdue", title: "Overdue", items: overdue.sorted(by: sortRule)))
        }
        if !today.isEmpty {
            sections.append(PlannerTaskSection(id: "due-today", title: "Today", items: today.sorted(by: sortRule)))
        }
        if !tomorrow.isEmpty {
            sections.append(PlannerTaskSection(id: "due-tomorrow", title: "Tomorrow", items: tomorrow.sorted(by: sortRule)))
        }
        if !thisWeek.isEmpty {
            sections.append(PlannerTaskSection(id: "due-week", title: "This Week", items: thisWeek.sorted(by: sortRule)))
        }
        if !later.isEmpty {
            sections.append(PlannerTaskSection(id: "due-later", title: "Later", items: later.sorted(by: sortRule)))
        }
        if !earlierCompleted.isEmpty {
            sections.append(PlannerTaskSection(id: "due-earlier", title: "Earlier Completed", items: earlierCompleted.sorted(by: sortRule)))
        }
        return sections
    }

    private static func groupByCourse(
        items: [PlannerTaskItem],
        courses: [Course],
        coursePreferences: [String: CoursePreference]
    ) -> [PlannerTaskSection] {
        let grouped = Dictionary(grouping: items) { $0.courseId ?? "__personal__" }

        let sortedCourses = courses.sorted { lhs, rhs in
            let lhsFav = coursePreferences[lhs.id]?.isFavorite ?? lhs.defaultFavorite
            let rhsFav = coursePreferences[rhs.id]?.isFavorite ?? rhs.defaultFavorite
            if lhsFav != rhsFav { return lhsFav }
            return lhs.code < rhs.code
        }

        let sortRule: (PlannerTaskItem, PlannerTaskItem) -> Bool = { lhs, rhs in
            if lhs.isCompletedForPlanner != rhs.isCompletedForPlanner {
                return !lhs.isCompletedForPlanner
            }
            if lhs.dueDate != rhs.dueDate {
                return lhs.dueDate < rhs.dueDate
            }
            return lhs.title < rhs.title
        }

        var sections: [PlannerTaskSection] = []
        for course in sortedCourses {
            if let courseItems = grouped[course.id], !courseItems.isEmpty {
                let color = coursePreferences[course.id]?.colorToken ?? course.defaultColor
                sections.append(PlannerTaskSection(
                    id: "course-\(course.id)",
                    title: "\(course.code) • \(course.title)",
                    courseColor: color,
                    items: courseItems.sorted(by: sortRule)
                ))
            }
        }

        if let personalItems = grouped["__personal__"], !personalItems.isEmpty {
            sections.append(PlannerTaskSection(
                id: "course-personal",
                title: "Personal Tasks",
                courseColor: nil,
                items: personalItems.sorted(by: sortRule)
            ))
        }

        return sections
    }
}

public enum CalendarLogic {
    /// Computes the Sunday-starting (or calendar.firstWeekday) 7-day strip for `weekOffset` relative to `anchorDate`.
    public static func weekDays(
        anchorDate: Date,
        weekOffset: Int,
        selectedDate: Date,
        referenceDate: Date,
        tasks: [PlannerTaskItem],
        calendar: Calendar = .current
    ) -> [CalendarDayInfo] {
        let startOfToday = calendar.startOfDay(for: referenceDate)
        let startOfAnchor = calendar.startOfDay(for: anchorDate)
        let shiftedAnchor = calendar.date(byAdding: .day, value: weekOffset * 7, to: startOfAnchor) ?? startOfAnchor

        let weekday = calendar.component(.weekday, from: shiftedAnchor)
        let offsetFromWeekStart = (weekday - calendar.firstWeekday + 7) % 7
        let weekStart = calendar.date(byAdding: .day, value: -offsetFromWeekStart, to: shiftedAnchor) ?? shiftedAnchor

        // Precompute date-to-count index in a single O(N) pass across all tasks
        var countsByDay: [Date: (unfinished: Int, total: Int)] = [:]
        countsByDay.reserveCapacity(tasks.count)
        for task in tasks {
            let taskStartOfDay = calendar.startOfDay(for: task.dueDate)
            let existing = countsByDay[taskStartOfDay] ?? (unfinished: 0, total: 0)
            let unfinishedDelta = task.isCompletedForPlanner ? 0 : 1
            countsByDay[taskStartOfDay] = (unfinished: existing.unfinished + unfinishedDelta, total: existing.total + 1)
        }

        return (0..<7).compactMap { index in
            guard let dayDate = calendar.date(byAdding: .day, value: index, to: weekStart) else { return nil }
            let dayStart = calendar.startOfDay(for: dayDate)
            let counts = countsByDay[dayStart] ?? (unfinished: 0, total: 0)
            return CalendarDayInfo(
                date: dayDate,
                isToday: calendar.isDate(dayDate, inSameDayAs: startOfToday),
                isPastDate: dayDate < startOfToday,
                isSelected: calendar.isDate(dayDate, inSameDayAs: selectedDate),
                unfinishedDeadlineCount: counts.unfinished,
                totalDeadlineCount: counts.total
            )
        }
    }

    public static func classesForDay(
        selectedDate: Date,
        referenceDate: Date,
        sessions: [ClassSession],
        courses: [Course],
        coursePreferences: [String: CoursePreference],
        autoHideFinishedToday: Bool,
        calendar: Calendar = .current
    ) -> [CalendarClassAgendaItem] {
        let startOfToday = calendar.startOfDay(for: referenceDate)
        let startOfSelected = calendar.startOfDay(for: selectedDate)
        let isToday = calendar.isDate(startOfSelected, inSameDayAs: startOfToday)
        let isPastDate = startOfSelected < startOfToday
        let coursesById = Dictionary(uniqueKeysWithValues: courses.map { ($0.id, $0) })

        let daySessions = sessions
            .filter { calendar.isDate($0.startTime, inSameDayAs: startOfSelected) }
            .sorted { $0.startTime < $1.startTime }

        return daySessions.compactMap { session in
            let isFinished = isPastDate || (isToday && session.endTime <= referenceDate)
            if isToday && autoHideFinishedToday && isFinished {
                return nil
            }
            let defaultColor = coursesById[session.courseId]?.defaultColor ?? .cobalt
            let color = coursePreferences[session.courseId]?.colorToken ?? defaultColor
            let isGreyed = isPastDate || (isToday && isFinished)
            return CalendarClassAgendaItem(
                session: session,
                courseColor: color,
                isFinished: isFinished,
                isGreyed: isGreyed
            )
        }
    }

    /// Used by Home's "Remaining Classes Today" section (always hides finished classes and returns empty when 0 remain).
    public static func remainingClassesToday(
        referenceDate: Date,
        sessions: [ClassSession],
        courses: [Course],
        coursePreferences: [String: CoursePreference],
        calendar: Calendar = .current
    ) -> [CalendarClassAgendaItem] {
        classesForDay(
            selectedDate: referenceDate,
            referenceDate: referenceDate,
            sessions: sessions,
            courses: courses,
            coursePreferences: coursePreferences,
            autoHideFinishedToday: true,
            calendar: calendar
        )
    }

    public static func tasksForDay(
        selectedDate: Date,
        tasks: [PlannerTaskItem],
        calendar: Calendar = .current
    ) -> [PlannerTaskItem] {
        tasks
            .filter { calendar.isDate($0.dueDate, inSameDayAs: selectedDate) }
            .sorted { lhs, rhs in
                if lhs.isCompletedForPlanner != rhs.isCompletedForPlanner {
                    return !lhs.isCompletedForPlanner
                }
                if lhs.dueDate != rhs.dueDate {
                    return lhs.dueDate < rhs.dueDate
                }
                return lhs.title < rhs.title
            }
    }

    public static func externalEventsForDay(
        selectedDate: Date,
        referenceDate: Date,
        events: [ExternalEvent],
        calendar: Calendar = .current
    ) -> [CalendarEventAgendaItem] {
        let startOfToday = calendar.startOfDay(for: referenceDate)
        let startOfSelected = calendar.startOfDay(for: selectedDate)
        let isToday = calendar.isDate(startOfSelected, inSameDayAs: startOfToday)
        let isPastDate = startOfSelected < startOfToday

        return events
            .filter { calendar.isDate($0.startTime, inSameDayAs: startOfSelected) }
            .sorted { $0.startTime < $1.startTime }
            .map { event in
                let isPastOrFinished = isPastDate || (isToday && event.endTime <= referenceDate)
                return CalendarEventAgendaItem(
                    event: event,
                    isPastOrFinished: isPastOrFinished,
                    isGreyed: isPastOrFinished
                )
            }
    }
}
