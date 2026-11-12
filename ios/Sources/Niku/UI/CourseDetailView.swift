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
        let accent = store.courseColor(for: courseId).color

        VStack(spacing: 0) {
            // SINGLE Apple Mail-inspired horizontal category bar (NO second bar below!)
            categoryBar(accent: accent)

            Divider()

            if let course {
                switch selectedCategory {
                case .overview:
                    CourseOverviewView(store: store, course: course)
                case .content:
                    PhaseCCategoryStubView(
                        course: course,
                        accent: accent,
                        icon: "folder.fill",
                        title: "Course Content",
                        summary: "\(store.modules(forCourseId: course.id).count) modules and \(store.contentItems(forCourseId: course.id).count) content items indexed from Brightspace.",
                        phaseNote: "Full module tree and native PDF, document, video, and web viewers are coming in Phase C."
                    )
                case .activities:
                    PhaseCCategoryStubView(
                        course: course,
                        accent: accent,
                        icon: "checklist",
                        title: "Course Activities",
                        summary: "\(store.activities(forCourseId: course.id).count) assignments, discussions, quizzes, and exams loaded for \(course.code).",
                        phaseNote: "Full course-scoped activity filters, rubric drawers, and quiz runner arrive in Phase C. You can still view upcoming tasks from Overview or Planner."
                    )
                case .grades:
                    PhaseCCategoryStubView(
                        course: course,
                        accent: accent,
                        icon: "chart.bar.fill",
                        title: "Course Grades",
                        summary: "Current Standing: \(String(format: "%.1f%%", course.currentPercentage)) (\(course.letterGrade)) across \(store.gradeWeights(forCourseId: course.id).count) weighted categories.",
                        phaseNote: "Interactive category weights, grade item breakdowns, and class statistics charts arrive in Phase C."
                    )
                case .more:
                    PhaseCCategoryStubView(
                        course: course,
                        accent: accent,
                        icon: "ellipsis.circle.fill",
                        title: "More Course Tools",
                        summary: "Instructor contacts, syllabus outline, and course settings for \(course.code).",
                        phaseNote: "Extended syllabus documents, classlist directory, and course-level tools arrive in Phase C."
                    )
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

    private func categoryBar(accent: Color) -> some View {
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
                        .background(isSelected ? accent : NikuTheme.subtleFill)
                        .foregroundStyle(isSelected ? Color.white : Color.primary)
                        .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("\(category.title) category")
                    .accessibilityAddTraits(isSelected ? [.isSelected] : [])
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
        }
        .background(NikuTheme.cardBackground)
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
        let color = store.courseColor(for: course.id).color
        let isFav = store.isCourseFavorite(course.id)
        let latestAnnouncement = store.latestAnnouncement(forCourseId: course.id)
        let totalAnnouncements = store.announcements(forCourseId: course.id).count
        let nextActivities = store.nextUnfinishedActivities(forCourseId: course.id, limit: 3)

        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                // 1. Course Header + Separate Course Info Link
                courseHeaderCard(color: color, isFavorite: isFav)

                // 2. Latest Announcement + See All Sheet
                latestAnnouncementSection(
                    announcement: latestAnnouncement,
                    totalCount: totalAnnouncements,
                    accent: color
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
                accent: color
            )
        }
    }

    private func courseHeaderCard(color: Color, isFavorite: Bool) -> some View {
        let termName = store.terms.first { $0.id == course.termId }?.name ?? ""
        return VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Text(course.code)
                            .font(.caption.weight(.bold))
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(color.opacity(0.16))
                            .foregroundStyle(color)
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
                        .foregroundStyle(isFavorite ? CourseColorToken.amber.color : .secondary)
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
                        .foregroundStyle(color)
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
                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: 6) {
                        if announcement.isPinned {
                            Image(systemName: "pin.fill")
                                .font(.caption2)
                                .foregroundStyle(accent)
                        }
                        Text(announcement.title)
                            .font(.subheadline.weight(.semibold))
                    }

                    Text("\(announcement.authorName) • \(NikuDateFormatter.shortDateTime(announcement.publishedAt))")
                        .font(.caption)
                        .foregroundStyle(.secondary)

                    Text(announcement.body)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .lineLimit(3)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .nikuCard()
                .onTapGesture {
                    showingAnnouncementsSheet = true
                }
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
                        .foregroundStyle(CourseColorToken.emerald.color)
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

private struct PhaseCCategoryStubView: View {
    let course: Course
    let accent: Color
    let icon: String
    let title: String
    let summary: String
    let phaseNote: String

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 10) {
                        Image(systemName: icon)
                            .font(.title2)
                            .foregroundStyle(accent)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(title)
                                .font(.headline)
                            Text("\(course.code) • \(course.title)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }

                    Text(summary)
                        .font(.subheadline)

                    Text(phaseNote)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .nikuCard()
            }
            .padding(16)
        }
    }
}
#endif
