#if canImport(SwiftUI)
import SwiftUI

public struct CourseDetailView: View {
    public let store: NikuStore
    public let courseId: String

    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var selectedCategory: CourseCategoryTab
    @State private var activitiesFilter: CourseActivityFilter = .all

    public init(store: NikuStore, courseId: String, initialCategory: CourseCategoryTab = .overview) {
        self.store = store
        self.courseId = courseId
        _selectedCategory = State(initialValue: initialCategory)
    }

    public var body: some View {
        let course = store.course(id: courseId)
        let accentToken = store.courseColor(for: courseId)
        let isFavorite = store.isCourseFavorite(courseId)

        ZStack(alignment: .top) {
            NikuTheme.groupedBackground
                .ignoresSafeArea()

            LinearGradient(
                stops: [
                    .init(color: accentToken.color.opacity(0.24), location: 0.0),
                    .init(color: accentToken.color.opacity(0.10), location: 0.5),
                    .init(color: Color.clear, location: 1.0)
                ],
                startPoint: .top,
                endPoint: .bottom
            )
            .frame(height: 180)
            .ignoresSafeArea(edges: .top)

            VStack(spacing: 0) {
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
                            CourseActivitiesView(store: store, course: course, filter: activitiesFilter)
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
        }
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .toolbar {
            if let course {
                ToolbarItem(placement: .principal) {
                    VStack(alignment: .center, spacing: 1) {
                        Text(course.code)
                            .font(.system(.subheadline, design: .rounded, weight: .bold))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                        Text(course.title)
                            .font(.system(.caption2, design: .rounded))
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                            .truncationMode(.tail)
                    }
                    .padding(.horizontal, 8)
                    .padding(.vertical, 2)
                }

                ToolbarItem(placement: .primaryAction) {
                    Menu {
                        Button {
                            withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                store.toggleCourseFavorite(courseId: course.id)
                            }
                        } label: {
                            HStack {
                                Text(isFavorite ? "Favorited" : "Add to Favorites")
                                if isFavorite {
                                    Image(systemName: "checkmark")
                                }
                            }
                        }

                        NavigationLink(value: AppRoute.courseInfo(courseId: course.id)) {
                            Label("Course Info", systemImage: "info.circle")
                        }

                        if selectedCategory == .activities {
                            Divider()

                            Section("Filter Activities") {
                                ForEach(CourseActivityFilter.allCases) { filter in
                                    Button {
                                        activitiesFilter = filter
                                    } label: {
                                        HStack {
                                            Text(filter.displayName)
                                            if filter == activitiesFilter {
                                                Image(systemName: "checkmark")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } label: {
                        Image(systemName: "ellipsis")
                            .font(.body.weight(.medium))
                            .foregroundStyle(.primary)
                            .frame(width: 32, height: 32)
                            .contentShape(Rectangle())
                    }
                    .accessibilityLabel("Course options for \(course.code)")
                }
            }
        }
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
                                .font(.system(size: 16, weight: .semibold))
                            Text(category.title)
                                .font(.system(.subheadline, design: .rounded, weight: .semibold))
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(accentToken.pillBackgroundColor)
                        .foregroundStyle(Color.white)
                        .clipShape(Capsule())
                    } else {
                        Image(systemName: category.systemImage)
                            .font(.system(size: 17, weight: .medium))
                            .frame(width: 44, height: 38)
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
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(Color.clear)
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
