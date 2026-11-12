#if canImport(SwiftUI)
import SwiftUI

public struct CoursesView: View {
    public let store: NikuStore

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var selectedTermId: String

    public init(store: NikuStore) {
        self.store = store
        _selectedTermId = State(initialValue: store.currentTerm?.id ?? store.terms.first?.id ?? "")
    }

    public var body: some View {
        let courses = store.courses(forTermId: selectedTermId)

        ScrollView {
            VStack(spacing: 14) {
                Picker("Academic Term", selection: $selectedTermId) {
                    ForEach(store.terms) { term in
                        Text(term.isCurrent ? "\(term.name) (Current)" : term.name)
                            .tag(term.id)
                    }
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .accessibilityLabel("Academic term selector")

                LazyVStack(spacing: 12) {
                    ForEach(courses) { course in
                        CourseCardRow(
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
                .padding(.bottom, 16)
            }
        }
        .background(NikuTheme.groupedBackground)
        .navigationTitle("Courses")
    }
}

private struct CourseCardRow: View {
    let course: Course
    let colorToken: CourseColorToken
    let isFavorite: Bool
    let onToggleFavorite: () -> Void

    var body: some View {
        ZStack(alignment: .topTrailing) {
            NavigationLink(value: AppRoute.course(courseId: course.id, initialCategory: .overview)) {
                HStack(spacing: 14) {
                    RoundedRectangle(cornerRadius: 4, style: .continuous)
                        .fill(colorToken.color)
                        .frame(width: 6)
                        .padding(.vertical, 2)
                        .accessibilityHidden(true)

                    VStack(alignment: .leading, spacing: 6) {
                        HStack(spacing: 8) {
                            Text(course.code)
                                .font(.caption.weight(.bold))
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(colorToken.color.opacity(0.14))
                                .foregroundStyle(colorToken.textColor)
                                .clipShape(Capsule())

                            Text("\(course.credits) Credits")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        .padding(.trailing, 34)

                        Text(course.title)
                            .font(.headline)
                            .foregroundStyle(.primary)
                            .multilineTextAlignment(.leading)

                        Text(course.instructorName)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)

                        HStack {
                            Text(course.meetingSummary)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .lineLimit(1)

                            Spacer()

                            HStack(spacing: 4) {
                                Text(String(format: "%.1f%%", course.currentPercentage))
                                    .font(.caption.weight(.semibold))
                                Text(course.letterGrade)
                                    .font(.caption.weight(.bold))
                            }
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(colorToken.color.opacity(0.12))
                            .foregroundStyle(colorToken.textColor)
                            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .nikuCard(padding: 14)
            }
            .buttonStyle(.plain)

            Button(action: onToggleFavorite) {
                Image(systemName: isFavorite ? "star.fill" : "star")
                    .font(.body.weight(.semibold))
                    .foregroundStyle(isFavorite ? CourseColorToken.amber.textColor : Color.secondary)
                    .padding(12)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(isFavorite ? "Remove \(course.code) from favorites" : "Add \(course.code) to favorites")
        }
    }
}
#endif
