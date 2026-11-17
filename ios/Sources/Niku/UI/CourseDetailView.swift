#if canImport(SwiftUI)
import SwiftUI

public struct CourseDetailView: View {
    public let store: NikuStore
    public let courseId: String

    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var selectedCategory: CourseCategoryTab

    public init(store: NikuStore, courseId: String, initialCategory: CourseCategoryTab = .overview) {
        self.store = store
        self.courseId = courseId
        _selectedCategory = State(initialValue: initialCategory)
    }

    public var body: some View {
        let course = store.course(id: courseId)
        let accentToken = store.courseColor(for: courseId)
        let isFavorite = store.isCourseFavorite(courseId)

        VStack(spacing: 0) {
            // Clean native header with course code, course name, and subtle course-color accent
            if let course {
                CourseSharedHeader(
                    course: course,
                    accentToken: accentToken,
                    onBackToCourses: { dismiss() },
                    isFavorite: isFavorite,
                    onToggleFavorite: {
                        withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                            store.toggleCourseFavorite(courseId: course.id)
                        }
                    }
                )
            }

            // Category Navigation: Apple Mail-inspired adaptive horizontal bar
            // Selected: icon + text label. Unselected: compact icons. ONE horizontal bar only.
            CourseCategoryBar(selectedCategory: $selectedCategory, accentToken: accentToken)

            Divider()

            // Active category content
            Group {
                if let course {
                    switch selectedCategory {
                    case .overview:
                        CourseOverviewView(
                            store: store,
                            course: course,
                            onOpenGrades: {
                                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                    selectedCategory = .grades
                                }
                            }
                        )
                    case .content:
                        CourseContentView(store: store, course: course)
                    case .activities:
                        CourseActivitiesView(store: store, course: course)
                    case .grades:
                        CourseGradesView(store: store, course: course)
                    case .more:
                        CourseMoreView(store: store, course: course)
                    }
                } else {
                    Spacer()
                    Text("Course not found.")
                        .foregroundStyle(.secondary)
                    Spacer()
                }
            }
        }
        .background(NikuTheme.groupedBackground)
        .navigationTitle(course?.code ?? "Course")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .toolbar {
            ToolbarItem(placement: .topBarLeading) {
                Button {
                    dismiss()
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: "chevron.left")
                        Text("Courses")
                    }
                }
            }

            if let course {
                ToolbarItem(placement: .primaryAction) {
                    HStack(spacing: 8) {
                        NavigationLink(value: AppRoute.courseInfo(courseId: course.id)) {
                            Image(systemName: "info.circle")
                                .font(.body)
                                .foregroundStyle(Color.secondary)
                                .frame(width: 32, height: 32)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("Course Information for \(course.code)")

                        Button {
                            withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                store.toggleCourseFavorite(courseId: course.id)
                            }
                        } label: {
                            Image(systemName: isFavorite ? "star.fill" : "star")
                                .font(.body)
                                .foregroundStyle(isFavorite ? CourseColorToken.amber.textColor : Color.secondary)
                                .frame(width: 32, height: 32)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(isFavorite ? "Remove \(course.code) from favorites" : "Add \(course.code) to favorites")
                    }
                }
            }
        }
    }
}

/// Shared native course header with back navigation, color accent bar, course metadata, title, and actions.
public struct CourseSharedHeader: View {
    public let course: Course
    public let accentToken: CourseColorToken
    public let onBackToCourses: () -> Void
    public var isFavorite: Bool
    public var onToggleFavorite: (() -> Void)?
    public var onOpenCourseInfo: (() -> Void)?

    public init(
        course: Course,
        accentToken: CourseColorToken,
        onBackToCourses: @escaping () -> Void,
        isFavorite: Bool = false,
        onToggleFavorite: (() -> Void)? = nil,
        onOpenCourseInfo: (() -> Void)? = nil
    ) {
        self.course = course
        self.accentToken = accentToken
        self.onBackToCourses = onBackToCourses
        self.isFavorite = isFavorite
        self.onToggleFavorite = onToggleFavorite
        self.onOpenCourseInfo = onOpenCourseInfo
    }

    public var body: some View {
        HStack(alignment: .center, spacing: 10) {
            Button {
                onBackToCourses()
            } label: {
                Image(systemName: "chevron.left")
                    .font(.body.weight(.semibold))
                    .foregroundStyle(Color.accentColor)
                    .frame(width: 32, height: 32)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Back to Courses list")

            RoundedRectangle(cornerRadius: 2, style: .continuous)
                .fill(accentToken.color)
                .frame(width: 4, height: 38)
                .accessibilityHidden(true)

            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Text(course.code)
                        .font(.caption.weight(.bold))
                        .foregroundStyle(accentToken.textColor)
                    Text("•")
                        .font(.caption)
                        .foregroundStyle(.tertiary)
                    Text("\(course.credits) Credits")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    Text("•")
                        .font(.caption)
                        .foregroundStyle(.tertiary)
                    Text(course.instructorName)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }

                Text(course.title)
                    .font(.headline.weight(.semibold))
                    .foregroundStyle(.primary)
                    .lineLimit(2)
            }

            Spacer()

            if let onToggleFavorite {
                Button {
                    onToggleFavorite()
                } label: {
                    Image(systemName: isFavorite ? "star.fill" : "star")
                        .font(.body)
                        .foregroundStyle(isFavorite ? CourseColorToken.amber.textColor : Color.secondary)
                        .frame(width: 32, height: 32)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(isFavorite ? "Remove \(course.code) from favorites" : "Add \(course.code) to favorites")
            }

            if let onOpenCourseInfo {
                Button {
                    onOpenCourseInfo()
                } label: {
                    Image(systemName: "info.circle")
                        .font(.body)
                        .foregroundStyle(Color.secondary)
                        .frame(width: 32, height: 32)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Course Information for \(course.code)")
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .background(NikuTheme.cardBackground)
    }
}

/// Category Navigation: Apple Mail-inspired adaptive horizontal bar
/// Selected category: icon + text label. Unselected categories: compact icons. ONE horizontal bar only.
public struct CourseCategoryBar: View {
    @Binding public var selectedCategory: CourseCategoryTab
    public let accentToken: CourseColorToken
    public var onSelect: ((CourseCategoryTab) -> Void)?
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    public init(
        selectedCategory: Binding<CourseCategoryTab>,
        accentToken: CourseColorToken,
        onSelect: ((CourseCategoryTab) -> Void)? = nil
    ) {
        self._selectedCategory = selectedCategory
        self.accentToken = accentToken
        self.onSelect = onSelect
    }

    public var body: some View {
        HStack(spacing: 8) {
            ForEach(CourseCategoryTab.allCases) { category in
                let isSelected = selectedCategory == category
                Button {
                    withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                        selectedCategory = category
                        onSelect?(category)
                    }
                } label: {
                    if isSelected {
                        HStack(spacing: 6) {
                            Image(systemName: category.systemImage)
                                .font(.caption.weight(.semibold))
                            Text(category.title)
                                .font(.subheadline.weight(.semibold))
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 7)
                        .background(accentToken.pillBackgroundColor)
                        .foregroundStyle(Color.white)
                        .clipShape(Capsule())
                    } else {
                        Image(systemName: category.systemImage)
                            .font(.subheadline.weight(.semibold))
                            .frame(width: 36, height: 32)
                            .background(NikuTheme.subtleFill)
                            .foregroundStyle(Color.secondary)
                            .clipShape(Capsule())
                    }
                }
                .buttonStyle(.plain)
                .accessibilityLabel("\(category.title) category")
                .accessibilityAddTraits(isSelected ? [.isSelected] : [])
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.horizontal, 14)
        .padding(.vertical, 8)
        .background(NikuTheme.cardBackground)
    }
}

/// Course Identity Header Option B: soft course-colored identity banner
/// Features: course name, code, instructor, accent, info button, favorite star.
/// Banner collapses on scrolling!
public struct CourseIdentityHeaderOptionB: View {
    public let course: Course
    public let accentToken: CourseColorToken
    public let isFavorite: Bool
    public let onToggleFavorite: () -> Void
    public var onCollapse: (() -> Void)? = nil

    public init(
        course: Course,
        accentToken: CourseColorToken,
        isFavorite: Bool,
        onToggleFavorite: @escaping () -> Void,
        onCollapse: (() -> Void)? = nil
    ) {
        self.course = course
        self.accentToken = accentToken
        self.isFavorite = isFavorite
        self.onToggleFavorite = onToggleFavorite
        self.onCollapse = onCollapse
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            // Top row: Course code pill, credits, info button, favorite star
            HStack(alignment: .center, spacing: 8) {
                Text(course.code)
                    .font(.caption.weight(.bold))
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(accentToken.softBackgroundColor)
                    .foregroundStyle(accentToken.textColor)
                    .clipShape(Capsule())

                Text("\(course.credits) Credits")
                    .font(.caption)
                    .foregroundStyle(.secondary)

                Spacer()

                // Info button accessing Course Info View
                NavigationLink(value: AppRoute.courseInfo(courseId: course.id)) {
                    Image(systemName: "info.circle")
                        .font(.system(size: 17, weight: .medium))
                        .foregroundStyle(Color.secondary)
                        .frame(width: 32, height: 32)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Course Information for \(course.code)")

                // Favorite star toggle
                Button(action: onToggleFavorite) {
                    Image(systemName: isFavorite ? "star.fill" : "star")
                        .font(.system(size: 17, weight: .medium))
                        .foregroundStyle(isFavorite ? CourseColorToken.amber.textColor : Color.secondary)
                        .frame(width: 32, height: 32)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(isFavorite ? "Remove favorite" : "Mark favorite")

                if let onCollapse {
                    Button(action: onCollapse) {
                        Image(systemName: "chevron.up")
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(Color.secondary.opacity(0.6))
                            .frame(width: 20, height: 32)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Collapse course header")
                }
            }

            // Course name / title
            Text(course.title)
                .font(.headline.weight(.bold))
                .foregroundStyle(.primary)
                .lineLimit(2)

            // Instructor & credits
            HStack(spacing: 6) {
                Text(course.instructorName)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                Text("•")
                    .font(.caption)
                    .foregroundStyle(.tertiary)
                Text("\(course.credits) Credits")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .background(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(accentToken.softBackgroundColor.opacity(0.7))
        )
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .strokeBorder(accentToken.subtleBorderColor, lineWidth: 0.5)
        )
        .padding(.horizontal, 14)
        .padding(.top, 8)
        .padding(.bottom, 6)
    }
}

public struct CourseOverviewView: View {
    public let store: NikuStore
    public let course: Course
    public var onOpenGrades: (() -> Void)? = nil

    public init(store: NikuStore, course: Course, onOpenGrades: (() -> Void)? = nil) {
        self.store = store
        self.course = course
        self.onOpenGrades = onOpenGrades
    }

    public var body: some View {
        let colorToken = store.courseColor(for: course.id)
        let latestAnnouncement = store.latestAnnouncement(forCourseId: course.id)
        let totalAnnouncements = store.announcements(forCourseId: course.id).count
        let nextActivities = store.nextUnfinishedActivities(forCourseId: course.id, limit: 3)

        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                // 1. Current Grade: small elegant published-grade indicator (tap opens Grades)
                currentGradeIndicator(colorToken: colorToken)

                // 2. Latest Announcement: one prominent card with readable typography, "See All" action
                latestAnnouncementSection(
                    announcement: latestAnnouncement,
                    totalCount: totalAnnouncements,
                    accent: colorToken.textColor
                )

                // 3. Next Up: 3 unfinished activities in compact list opening Task Detail
                nextActivitiesSection(activities: nextActivities)
            }
            .padding(16)
        }
    }

    /// Current Grade: small elegant published-grade indicator (tap opens Grades)
    private func currentGradeIndicator(colorToken: CourseColorToken) -> some View {
        Button {
            onOpenGrades?()
        } label: {
            HStack(spacing: 12) {
                Image(systemName: "chart.bar.fill")
                    .font(.headline)
                    .foregroundStyle(colorToken.textColor)

                VStack(alignment: .leading, spacing: 2) {
                    Text("Current Grade")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    HStack(spacing: 6) {
                        Text(String(format: "%.1f%%", course.currentPercentage))
                            .font(.title3.weight(.bold))
                            .foregroundStyle(colorToken.textColor)
                        Text("(\(course.letterGrade))")
                            .font(.headline.weight(.semibold))
                            .foregroundStyle(colorToken.textColor)
                    }
                }

                Spacer()

                Text("View Grades")
                    .font(.caption.weight(.medium))
                    .foregroundStyle(.secondary)

                Image(systemName: "chevron.right")
                    .font(.caption2.weight(.bold))
                    .foregroundStyle(.tertiary)
            }
            .padding(14)
            .nikuCard(padding: 14)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Current Grade: \(String(format: "%.1f%%", course.currentPercentage)), \(course.letterGrade). Tap to open Grades.")
    }

    /// Latest Announcement: one prominent card with readable typography, "See All" action
    private func latestAnnouncementSection(announcement: Announcement?, totalCount: Int, accent: Color) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Latest Announcement")
                    .font(.headline)
                Spacer()
                if totalCount > 0 {
                    NavigationLink(value: AppRoute.courseAnnouncements(courseId: course.id)) {
                        Text("See All (\(totalCount))")
                            .font(.subheadline.weight(.medium))
                    }
                    .buttonStyle(.plain)
                }
            }

            if let announcement {
                NavigationLink(value: AppRoute.announcementDetail(courseId: course.id, announcementId: announcement.id)) {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack(spacing: 6) {
                            if announcement.isPinned {
                                Image(systemName: "pin.fill")
                                    .font(.caption2)
                                    .foregroundStyle(accent)
                            }
                            Text(announcement.title)
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.primary)
                        }

                        Text("\(announcement.authorName) • \(NikuDateFormatter.shortDateTime(announcement.publishedAt))")
                            .font(.caption)
                            .foregroundStyle(.secondary)

                        Text(announcement.body)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .lineLimit(3)
                            .multilineTextAlignment(.leading)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .nikuCard(padding: 14)
                }
                .buttonStyle(.plain)
                .accessibilityHint("Opens announcement detail view directly")
            } else {
                Text("No announcements posted yet.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .nikuCard(padding: 14)
            }
        }
    }

    /// Next Up: 3 unfinished activities in compact list opening Task Detail
    private func nextActivitiesSection(activities: [PlannerTaskItem]) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Next Up")
                .font(.headline)

            if activities.isEmpty {
                HStack(spacing: 10) {
                    Image(systemName: "checkmark.circle.fill")
                        .foregroundStyle(CourseColorToken.emerald.textColor)
                    Text("No unfinished activities remaining in \(course.code).")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .nikuCard(padding: 14)
            } else {
                VStack(spacing: 8) {
                    ForEach(activities) { item in
                        let isOverdue = item.isOverdue(relativeTo: store.referenceDate)
                        NavigationLink(value: store.routeForActivity(taskId: item.id)) {
                            HStack(spacing: 12) {
                                ActivityTypeBadge(type: item.type)

                                VStack(alignment: .leading, spacing: 3) {
                                    Text(item.title)
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.primary)
                                        .lineLimit(2)
                                    Text(NikuDateFormatter.deadlineLabel(
                                        for: item.dueDate,
                                        relativeTo: store.referenceDate,
                                        isCompleted: item.isCompletedForPlanner,
                                        calendar: store.calendar
                                    ))
                                    .font(.caption)
                                    .foregroundStyle(isOverdue ? Color.red : Color.secondary)
                                }

                                Spacer()

                                Image(systemName: "chevron.right")
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(.tertiary)
                            }
                            .nikuCard(padding: 12)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }
}

public struct CourseAnnouncementsSheet: View {
    public let course: Course
    public let announcements: [Announcement]
    public let accent: Color

    @Environment(\.dismiss) private var dismiss

    public init(course: Course, announcements: [Announcement], accent: Color) {
        self.course = course
        self.announcements = announcements
        self.accent = accent
    }

    public var body: some View {
        NavigationStack {
            List(announcements) { item in
                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: 6) {
                        if item.isPinned {
                            Image(systemName: "pin.fill")
                                .font(.caption2)
                                .foregroundStyle(accent)
                        }
                        Text(item.title)
                            .font(.headline)
                    }
                    Text("\(item.authorName) • \(NikuDateFormatter.shortDateTime(item.publishedAt))")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    Text(item.body)
                        .font(.body)
                        .padding(.top, 2)
                }
                .padding(.vertical, 6)
            }
            .navigationTitle("\(course.code) Announcements")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}

public struct CourseInfoView: View {
    public let store: NikuStore
    public let courseId: String
    public var onOpenContentItem: ((ContentItem) -> Void)?

    @State private var previewSyllabusItem: ContentItem?

    public init(store: NikuStore, courseId: String, onOpenContentItem: ((ContentItem) -> Void)? = nil) {
        self.store = store
        self.courseId = courseId
        self.onOpenContentItem = onOpenContentItem
    }

    public var body: some View {
        let course = store.course(id: courseId)
        let term = store.terms.first { $0.id == course?.termId }
        let termName = term?.name ?? "Fall 2026"
        let termDates: String? = {
            guard let t = term else { return nil }
            return "\(NikuDateFormatter.mediumDate(t.startDate)) – \(NikuDateFormatter.mediumDate(t.endDate))"
        }()
        let syllabusItem = store.syllabusItem(forCourseId: courseId)

        List {
            if let course {
                Section("Course Details") {
                    LabeledContent("Course Code", value: "\(course.code) (Sec \(course.section))")
                    LabeledContent("Title", value: course.title)
                    LabeledContent("Semester", value: termName)
                    if let termDates {
                        LabeledContent("Semester Dates", value: termDates)
                    }
                    LabeledContent("Credits", value: "\(course.credits)")
                    LabeledContent("Brightspace ID", value: course.brightspaceCourseCode)
                }

                if !course.courseDescription.isEmpty {
                    Section("Description") {
                        Text(course.courseDescription)
                            .font(.subheadline)
                            .foregroundStyle(.primary)
                    }
                }

                Section("Instructor") {
                    LabeledContent("Name", value: course.instructorName)
                    LabeledContent("Email", value: course.instructorEmail)
                }

                if let syllabusItem {
                    Section("Syllabus") {
                        Button {
                            if let onOpenContentItem {
                                onOpenContentItem(syllabusItem)
                            } else {
                                previewSyllabusItem = syllabusItem
                            }
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: "doc.text.fill")
                                    .font(.title3)
                                    .foregroundStyle(CourseColorToken.emerald.textColor)

                                VStack(alignment: .leading, spacing: 2) {
                                    Text(syllabusItem.title)
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.primary)
                                    Text(syllabusItem.durationOrSizeLabel)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }

                                Spacer()

                                Label("Open in PDF Viewer", systemImage: "arrow.up.right.square")
                                    .font(.caption.weight(.medium))
                                    .foregroundStyle(CourseColorToken.cobalt.textColor)
                            }
                            .padding(.vertical, 2)
                        }
                        .buttonStyle(.plain)
                    }
                }
            } else {
                Text("Course information unavailable.")
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Course Information")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .sheet(item: $previewSyllabusItem) { item in
            NavigationStack {
                List {
                    Section("Document") {
                        Text(item.title)
                            .font(.headline)
                        LabeledContent("Format", value: item.kind.displayName)
                        LabeledContent("Size", value: item.durationOrSizeLabel)
                    }
                    Section("Summary") {
                        Text(item.summary)
                        if !item.bodyNotes.isEmpty {
                            Text(item.bodyNotes)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                }
                .navigationTitle(item.title)
                #if os(iOS)
                .navigationBarTitleDisplayMode(.inline)
                #endif
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Done") { previewSyllabusItem = nil }
                    }
                }
            }
        }
    }
}
#endif
