#if canImport(SwiftUI)
import SwiftUI

public struct CoursesListView: View {
    public let store: NikuStore

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var selectedTermId: String
    @State private var isCompactSearchVisible: Bool = false
    @State private var initialTopOffset: CGFloat?

    public init(store: NikuStore) {
        self.store = store
        _selectedTermId = State(initialValue: store.currentTerm?.id ?? store.terms.first?.id ?? "")
    }

    private var selectedTerm: AcademicTerm? {
        accessibleTerms.first { $0.id == selectedTermId } ?? store.currentTerm ?? accessibleTerms.first
    }

    private var accessibleTerms: [AcademicTerm] {
        let termsWithCourses = store.terms.filter { term in
            !store.courses(forTermId: term.id).isEmpty
        }
        return termsWithCourses.isEmpty ? store.terms : termsWithCourses
    }

    @ViewBuilder
    private var coursesEllipsisMenu: some View {
        let terms = accessibleTerms
        if terms.count > 1 {
            Menu {
                let currentTerms = terms.filter { $0.isCurrent }
                let archivedTerms = terms.filter { !$0.isCurrent }

                if !currentTerms.isEmpty {
                    Section("Current Term") {
                        ForEach(currentTerms) { term in
                            Button {
                                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                    selectedTermId = term.id
                                }
                            } label: {
                                HStack {
                                    Text(term.name)
                                    if term.id == selectedTermId {
                                        Image(systemName: "checkmark")
                                    }
                                }
                            }
                        }
                    }
                }

                if !archivedTerms.isEmpty {
                    Section("Archived Terms") {
                        ForEach(archivedTerms) { term in
                            Button {
                                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                    selectedTermId = term.id
                                }
                            } label: {
                                HStack {
                                    Text(term.name)
                                    if term.id == selectedTermId {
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
            .accessibilityLabel("Courses options")
        }
    }

    public var body: some View {
        let courses = store.courses(forTermId: selectedTermId)

        ScrollView {
            VStack(spacing: 14) {
                SearchScrollProbe(coordinateSpaceName: "coursesSearchScroll")

                SearchEntryBar(placeholder: "Search courses, modules, PDFs…") {
                    store.openSearch(from: .courses)
                }
                .padding(.horizontal, 16)
                .padding(.top, 12)
                .opacity(isCompactSearchVisible ? 0 : 1)
                .allowsHitTesting(!isCompactSearchVisible)
                .accessibilityHidden(isCompactSearchVisible)

                // One full-width card per course (90% minimal Apple, 10% soft course-color accent)
                LazyVStack(spacing: 12) {
                    ForEach(courses) { course in
                        CourseListCard(
                            course: course,
                            colorToken: store.courseColor(for: course.id),
                            isFavorite: store.isCourseFavorite(course.id)
                        )
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 20)
            }
        }
        .coordinateSpace(name: "coursesSearchScroll")
        .onPreferenceChange(SearchScrollOffsetPreferenceKey.self) { offset in
            if initialTopOffset == nil {
                initialTopOffset = offset
            }
            let baseline = initialTopOffset ?? offset
            let scrolledDistance = baseline - offset
            let shouldShowCompact = isCompactSearchVisible ? (scrolledDistance > 24) : (scrolledDistance > 40)
            if shouldShowCompact != isCompactSearchVisible {
                withAnimation(NikuMotion.gentle(reduceMotion: reduceMotion)) {
                    isCompactSearchVisible = shouldShowCompact
                }
            }
        }
        .background(NikuTheme.groupedBackground)
        .navigationTitle("Courses")
        .toolbar {
            #if os(iOS)
            if isCompactSearchVisible {
                ToolbarItem(placement: .topBarTrailing) {
                    CompactSearchToolbarButton {
                        store.openSearch(from: .courses)
                    }
                    .transition(.scale(scale: 0.85).combined(with: .opacity))
                }
            }
            ToolbarItem(placement: .topBarTrailing) {
                coursesEllipsisMenu
            }
            #else
            ToolbarItem(placement: .primaryAction) {
                HStack(spacing: 8) {
                    if isCompactSearchVisible {
                        CompactSearchToolbarButton {
                            store.openSearch(from: .courses)
                        }
                    }
                    coursesEllipsisMenu
                }
            }
            #endif
        }
    }
}

public struct CourseListCard: View {
    public let course: Course
    public let colorToken: CourseColorToken
    public let isFavorite: Bool

    public init(
        course: Course,
        colorToken: CourseColorToken,
        isFavorite: Bool
    ) {
        self.course = course
        self.colorToken = colorToken
        self.isFavorite = isFavorite
    }

    public var body: some View {
        NavigationLink(value: AppRoute.course(courseId: course.id, initialCategory: .overview)) {
            HStack(spacing: 14) {
                // 10% soft course-color accent strip
                RoundedRectangle(cornerRadius: 3, style: .continuous)
                    .fill(colorToken.color)
                    .frame(width: 4)
                    .accessibilityHidden(true)

                VStack(alignment: .leading, spacing: 6) {
                    // Top header row: Course code pill
                    HStack(alignment: .center) {
                        Text(course.code)
                            .font(.caption.weight(.bold))
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(colorToken.softBackgroundColor)
                            .foregroundStyle(colorToken.textColor)
                            .clipShape(Capsule())

                        Spacer()

                        if isFavorite {
                            Image(systemName: "star.fill")
                                .font(.caption2)
                                .foregroundStyle(CourseColorToken.amber.textColor)
                        }
                    }

                    // Course name / title (90% minimal Apple typography)
                    Text(course.title)
                        .font(.headline.weight(.semibold))
                        .foregroundStyle(.primary)
                        .multilineTextAlignment(.leading)
                        .lineLimit(2)

                    // Instructor name
                    Text(course.instructorName)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)

                    // Bottom info: Published Grade Pill
                    HStack(alignment: .center) {
                        Spacer(minLength: 8)

                        HStack(spacing: 4) {
                            Text(String(format: "%.1f%%", course.currentPercentage))
                                .font(.caption.weight(.medium))
                            Text(course.letterGrade)
                                .font(.caption.weight(.bold))
                        }
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(colorToken.softBackgroundColor)
                        .foregroundStyle(colorToken.textColor)
                        .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .nikuCard(padding: 14)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(course.code) \(course.title), \(course.instructorName), grade \(course.letterGrade)")
    }
}
#endif
