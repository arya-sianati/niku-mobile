#if canImport(SwiftUI)
import SwiftUI

public struct CourseDetailView: View {
    public let store: NikuStore
    public let courseId: String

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

        VStack(spacing: 0) {
            // SINGLE Apple Mail-inspired horizontal category bar (NO second bar below!)
            categoryBar(accentToken: accentToken)

            Divider()

            if let course {
                switch selectedCategory {
                case .overview:
                    CourseOverviewView(store: store, course: course)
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
        .background(NikuTheme.groupedBackground)
        .navigationTitle(course?.code ?? "Course")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
    }

    private func categoryBar(accentToken: CourseColorToken) -> some View {
        ScrollViewReader { proxy in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(CourseCategoryTab.allCases) { category in
                        let isSelected = selectedCategory == category
                        Button {
                            withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                selectedCategory = category
                            }
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: category.systemImage)
                                    .font(.caption.weight(.semibold))
                                Text(category.title)
                                    .font(.subheadline.weight(.semibold))
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 8)
                            .background(isSelected ? accentToken.pillBackgroundColor : NikuTheme.subtleFill)
                            .foregroundStyle(isSelected ? Color.white : Color.primary)
                            .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                        .id(category)
                        .accessibilityLabel("\(category.title) category")
                        .accessibilityAddTraits(isSelected ? [.isSelected] : [])
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
            }
            .background(NikuTheme.cardBackground)
            .onAppear {
                proxy.scrollTo(selectedCategory, anchor: .center)
            }
            .onChange(of: selectedCategory) { _, newValue in
                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                    proxy.scrollTo(newValue, anchor: .center)
                }
            }
        }
    }
}

public struct CourseOverviewView: View {
    public let store: NikuStore
    public let course: Course

    @State private var showingAnnouncementsSheet = false

    public init(store: NikuStore, course: Course) {
        self.store = store
        self.course = course
    }

    public var body: some View {
        let colorToken = store.courseColor(for: course.id)
        let isFav = store.isCourseFavorite(course.id)
        let latestAnnouncement = store.latestAnnouncement(forCourseId: course.id)
        let totalAnnouncements = store.announcements(forCourseId: course.id).count
        let nextActivities = store.nextUnfinishedActivities(forCourseId: course.id, limit: 3)

        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                // 1. Course Header + Separate Course Info Link
                courseHeaderCard(colorToken: colorToken, isFavorite: isFav)

                // 2. Latest Announcement + See All Sheet
                latestAnnouncementSection(
                    announcement: latestAnnouncement,
                    totalCount: totalAnnouncements,
                    accent: colorToken.textColor
                )

                // 3. Next 3 Unfinished Activities
                nextActivitiesSection(activities: nextActivities)
            }
            .padding(16)
        }
        .sheet(isPresented: $showingAnnouncementsSheet) {
            CourseAnnouncementsSheet(
                course: course,
                announcements: store.announcements(forCourseId: course.id),
                accent: colorToken.textColor
            )
        }
    }

    private func courseHeaderCard(colorToken: CourseColorToken, isFavorite: Bool) -> some View {
        let termName = store.terms.first { $0.id == course.termId }?.name ?? ""
        return VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Text(course.code)
                            .font(.caption.weight(.bold))
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(colorToken.color.opacity(0.16))
                            .foregroundStyle(colorToken.textColor)
                            .clipShape(Capsule())
                        if !termName.isEmpty {
                            Text(termName)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }

                    Text(course.title)
                        .font(.title3.weight(.bold))

                    Text("\(course.instructorName) • \(course.credits) Credits")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }

                Spacer()

                Button {
                    store.toggleCourseFavorite(courseId: course.id)
                } label: {
                    Image(systemName: isFavorite ? "star.fill" : "star")
                        .font(.title3)
                        .foregroundStyle(isFavorite ? CourseColorToken.amber.textColor : .secondary)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(isFavorite ? "Remove favorite" : "Mark favorite")
            }

            Divider()

            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Current Grade")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    Text("\(String(format: "%.1f%%", course.currentPercentage)) (\(course.letterGrade))")
                        .font(.headline.weight(.bold))
                        .foregroundStyle(colorToken.textColor)
                }

                Spacer()

                NavigationLink(value: AppRoute.courseInfo(courseId: course.id)) {
                    Label("Course Information", systemImage: "info.circle")
                        .font(.subheadline.weight(.semibold))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 7)
                        .background(NikuTheme.subtleFill)
                        .clipShape(Capsule())
                }
                .buttonStyle(.plain)
            }
        }
        .nikuCard()
    }

    private func latestAnnouncementSection(announcement: Announcement?, totalCount: Int, accent: Color) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Latest Announcement")
                    .font(.headline)
                Spacer()
                if totalCount > 0 {
                    Button("See All (\(totalCount))") {
                        showingAnnouncementsSheet = true
                    }
                    .font(.subheadline.weight(.medium))
                }
            }

            if let announcement {
                Button {
                    showingAnnouncementsSheet = true
                } label: {
                    VStack(alignment: .leading, spacing: 6) {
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
                    .nikuCard()
                }
                .buttonStyle(.plain)
                .accessibilityHint("Opens all course announcements")
            } else {
                Text("No announcements posted yet.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .nikuCard()
            }
        }
    }

    private func nextActivitiesSection(activities: [PlannerTaskItem]) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Next Unfinished Activities")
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
                .nikuCard()
            } else {
                VStack(spacing: 8) {
                    ForEach(activities) { item in
                        let isOverdue = item.isOverdue(relativeTo: store.referenceDate)
                        NavigationLink(value: AppRoute.taskDetail(taskId: item.id)) {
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

    public init(store: NikuStore, courseId: String) {
        self.store = store
        self.courseId = courseId
    }

    public var body: some View {
        let course = store.course(id: courseId)
        let termName = store.terms.first { $0.id == course?.termId }?.name ?? "Fall 2026"

        List {
            if let course {
                Section("Course Details") {
                    LabeledContent("Course Code", value: "\(course.code) (Sec \(course.section))")
                    LabeledContent("Title", value: course.title)
                    LabeledContent("Term", value: termName)
                    LabeledContent("Credits", value: "\(course.credits)")
                    LabeledContent("Brightspace ID", value: course.brightspaceCourseCode)
                }

                Section("Schedule & Room") {
                    LabeledContent("Meeting Times", value: course.meetingSummary)
                    LabeledContent("Location", value: course.location)
                }

                Section("Instructor") {
                    LabeledContent("Name", value: course.instructorName)
                    LabeledContent("Email", value: course.instructorEmail)
                    LabeledContent("Office Hours", value: course.officeHours)
                }

                Section("Syllabus Summary") {
                    Text(course.syllabusSummary)
                        .font(.body)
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
    }
}
#endif
