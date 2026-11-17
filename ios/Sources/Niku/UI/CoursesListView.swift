#if canImport(SwiftUI)
import SwiftUI

public struct CoursesListView: View {
    public let store: NikuStore

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var selectedTermId: String

    public init(store: NikuStore) {
        self.store = store
        _selectedTermId = State(initialValue: store.currentTerm?.id ?? store.terms.first?.id ?? "")
    }

    private var selectedTerm: AcademicTerm? {
        store.terms.first { $0.id == selectedTermId } ?? store.currentTerm ?? store.terms.first
    }

    private var termSelectorMenu: some View {
        Menu {
            let currentTerms = store.terms.filter { $0.isCurrent }
            let archivedTerms = store.terms.filter { !$0.isCurrent }

            if !currentTerms.isEmpty {
                Section("Current") {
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
                Section("Archived") {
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
            HStack(spacing: 5) {
                Text(selectedTerm?.name ?? "Select Term")
                    .font(.subheadline.weight(.semibold))
                Image(systemName: "chevron.down")
                    .font(.caption2.weight(.bold))
            }
            .foregroundStyle(Color.primary)
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background(Color.secondary.opacity(0.12))
            .clipShape(Capsule())
        }
        .accessibilityLabel("Select academic term, currently \(selectedTerm?.name ?? "")")
    }

    public var body: some View {
        let courses = store.courses(forTermId: selectedTermId)

        ScrollView {
            VStack(spacing: 14) {
                // Compact header with native SwiftUI Menu dropdown
                HStack(alignment: .center) {
                    Text("Courses")
                        .font(.title2.weight(.bold))
                        .foregroundStyle(.primary)

                    Spacer()

                    termSelectorMenu
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)

                // One full-width card per course (90% minimal Apple, 10% soft course-color accent)
                LazyVStack(spacing: 12) {
                    ForEach(courses) { course in
                        CourseListCard(
                            course: course,
                            colorToken: store.courseColor(for: course.id),
                            isFavorite: store.isCourseFavorite(course.id),
                            onToggleFavorite: {
                                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                    store.toggleCourseFavorite(courseId: course.id)
                                }
                            }
                        )
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 20)
            }
        }
        .background(NikuTheme.groupedBackground)
        .navigationTitle("Courses")
        .toolbar {
            #if os(iOS)
            ToolbarItem(placement: .topBarTrailing) {
                termSelectorMenu
            }
            #else
            ToolbarItem(placement: .primaryAction) {
                termSelectorMenu
            }
            #endif
        }
    }
}

public struct CourseListCard: View {
    public let course: Course
    public let colorToken: CourseColorToken
    public let isFavorite: Bool
    public let onToggleFavorite: () -> Void

    public init(
        course: Course,
        colorToken: CourseColorToken,
        isFavorite: Bool,
        onToggleFavorite: @escaping () -> Void
    ) {
        self.course = course
        self.colorToken = colorToken
        self.isFavorite = isFavorite
        self.onToggleFavorite = onToggleFavorite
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
                    // Top header row: Course code pill + star favorite button
                    HStack(alignment: .center) {
                        Text(course.code)
                            .font(.caption.weight(.bold))
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(colorToken.softBackgroundColor)
                            .foregroundStyle(colorToken.textColor)
                            .clipShape(Capsule())

                        Text("\(course.credits) Credits")
                            .font(.caption)
                            .foregroundStyle(.secondary)

                        Spacer()

                        Button(action: onToggleFavorite) {
                            Image(systemName: isFavorite ? "star.fill" : "star")
                                .font(.body.weight(.medium))
                                .foregroundStyle(isFavorite ? CourseColorToken.amber.textColor : Color.secondary.opacity(0.6))
                                .frame(width: 32, height: 32)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(isFavorite ? "Remove \(course.code) from favorites" : "Add \(course.code) to favorites")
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

                    // Bottom info: Meeting summary & Published Grade Pill
                    HStack(alignment: .center) {
                        Text(course.meetingSummary)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)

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
