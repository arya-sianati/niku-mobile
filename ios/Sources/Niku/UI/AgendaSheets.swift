#if canImport(SwiftUI)
import SwiftUI

public struct ClassSessionDetailSheet: View {
    public let item: CalendarClassAgendaItem
    public let course: Course?
    public let onOpenCourse: ((String) -> Void)?

    @Environment(\.dismiss) private var dismiss

    public init(
        item: CalendarClassAgendaItem,
        course: Course? = nil,
        onOpenCourse: ((String) -> Void)? = nil
    ) {
        self.item = item
        self.course = course
        self.onOpenCourse = onOpenCourse
    }

    public var body: some View {
        NavigationStack {
            List {
                Section {
                    HStack(spacing: 12) {
                        RoundedRectangle(cornerRadius: 4, style: .continuous)
                            .fill(item.courseColor.color)
                            .frame(width: 6, height: 48)
                            .accessibilityHidden(true)

                        VStack(alignment: .leading, spacing: 4) {
                            HStack(spacing: 6) {
                                Text(item.session.courseCode)
                                    .font(.caption.weight(.bold))
                                    .foregroundStyle(item.courseColor.textColor)
                                Text("• \(item.session.sessionType)")
                                    .font(.caption.weight(.medium))
                                    .foregroundStyle(.secondary)
                            }
                            Text(item.session.courseTitle)
                                .font(.headline)
                        }
                    }
                    .padding(.vertical, 4)
                }

                Section("Schedule & Location") {
                    LabeledContent("Time", value: NikuDateFormatter.timeRange(start: item.session.startTime, end: item.session.endTime))
                    LabeledContent("Date", value: NikuDateFormatter.mediumDate(item.session.startTime))
                    LabeledContent("Location", value: item.session.location)
                    LabeledContent("Instructor", value: item.session.instructorName)
                    if item.isFinished {
                        LabeledContent("Status", value: "Completed")
                    }
                }

                if !item.session.notes.isEmpty {
                    Section("Session Notes") {
                        Text(item.session.notes)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                }

                if let onOpenCourse {
                    Section {
                        Button {
                            dismiss()
                            onOpenCourse(item.session.courseId)
                        } label: {
                            Label("Open Course Overview", systemImage: "arrow.right.circle.fill")
                                .font(.subheadline.weight(.semibold))
                        }
                    }
                }
            }
            .navigationTitle("Class Details")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}

public struct ExternalEventDetailSheet: View {
    public let item: CalendarEventAgendaItem

    @Environment(\.dismiss) private var dismiss

    public init(item: CalendarEventAgendaItem) {
        self.item = item
    }

    public var body: some View {
        NavigationStack {
            List {
                Section {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(item.event.category.uppercased())
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(CourseColorToken.teal.textColor)
                        Text(item.event.title)
                            .font(.headline)
                    }
                    .padding(.vertical, 4)
                }

                Section("Event Information") {
                    LabeledContent("Time", value: NikuDateFormatter.timeRange(start: item.event.startTime, end: item.event.endTime))
                    LabeledContent("Date", value: NikuDateFormatter.mediumDate(item.event.startTime))
                    LabeledContent("Location", value: item.event.location)
                    LabeledContent("Organizer", value: item.event.organizer)
                }

                Section("Details") {
                    Text(item.event.description)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
            }
            .navigationTitle("Event Details")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}

public struct ContentItemPreviewView: View {
    public let store: NikuStore
    public let courseId: String
    public let contentId: String
    public var onOpenInViewer: ((ContentItem) -> Void)?

    public init(
        store: NikuStore,
        courseId: String,
        contentId: String,
        onOpenInViewer: ((ContentItem) -> Void)? = nil
    ) {
        self.store = store
        self.courseId = courseId
        self.contentId = contentId
        self.onOpenInViewer = onOpenInViewer
    }

    public var body: some View {
        let course = store.course(id: courseId)
        let item = store.contentItem(id: contentId)
        let colorToken = store.courseColor(for: courseId)

        List {
            if let item {
                Section {
                    VStack(alignment: .leading, spacing: 8) {
                        if let course {
                            HStack(spacing: 6) {
                                CourseColorDot(color: colorToken.color)
                                Text("\(course.code) • \(course.title)")
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(.secondary)
                            }
                        }
                        Text(item.title)
                            .font(.title3.weight(.semibold))
                        HStack(spacing: 8) {
                            Label(item.kind.displayName, systemImage: iconName(for: item.kind))
                                .font(.caption.weight(.medium))
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(colorToken.color.opacity(0.14))
                                .foregroundStyle(colorToken.textColor)
                                .clipShape(Capsule())
                            Text(item.durationOrSizeLabel)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical, 4)
                }

                Section("Summary") {
                    Text(item.summary)
                        .font(.body)
                    LabeledContent("Last Updated", value: NikuDateFormatter.shortDateTime(item.updatedAt))
                    LabeledContent("Demo Resource URL", value: item.urlString)
                }

                Section("Progress") {
                    let completed = store.isContentCompleted(item.id)
                    Button {
                        store.toggleContentCompletion(contentId: item.id)
                    } label: {
                        HStack {
                            Image(systemName: completed ? "checkmark.circle.fill" : "circle")
                                .foregroundStyle(completed ? CourseColorToken.emerald.textColor : .secondary)
                            Text(completed ? "Marked as Reviewed" : "Mark as Reviewed")
                                .foregroundStyle(.primary)
                        }
                    }
                }

                if let onOpenInViewer {
                    Section {
                        Button {
                            onOpenInViewer(item)
                        } label: {
                            Label("Open in Native Viewer", systemImage: viewerIcon(for: item.kind))
                                .font(.headline)
                        }
                    }
                }
            } else {
                Text("Content item not found.")
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Content Preview")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
    }

    private func viewerIcon(for kind: ContentItemKind) -> String {
        switch kind {
        case .pdf: return "doc.richtext.fill"
        case .document, .reading: return "doc.text.fill"
        case .video: return "play.rectangle.fill"
        case .webLink, .quizLink: return "safari.fill"
        }
    }

    private func iconName(for kind: ContentItemKind) -> String {
        switch kind {
        case .pdf: return "doc.richtext"
        case .document: return "doc.text"
        case .video: return "play.rectangle"
        case .webLink: return "link"
        case .reading: return "book"
        case .quizLink: return "checklist"
        }
    }
}
#endif
