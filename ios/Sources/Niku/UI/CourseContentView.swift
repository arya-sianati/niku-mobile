#if canImport(SwiftUI)
import SwiftUI

public struct CourseContentView: View {
    public let store: NikuStore
    public let course: Course

    public init(store: NikuStore, course: Course) {
        self.store = store
        self.course = course
    }

    public var body: some View {
        let rootModules = store.rootModules(forCourseId: course.id)
        let accent = store.courseColor(for: course.id).textColor

        List {
            if rootModules.isEmpty {
                Section {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("No Modules Available")
                            .font(.headline)
                        Text("Content modules have not been published for \(course.code).")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    .padding(.vertical, 6)
                }
            } else {
                Section {
                    ForEach(rootModules) { module in
                        let progress = store.moduleCompletionProgress(moduleId: module.id, courseId: course.id)
                        NavigationLink(value: AppRoute.courseModule(courseId: course.id, moduleId: module.id)) {
                            ModuleFolderRow(module: module, progress: progress, accent: accent)
                        }
                    }
                } header: {
                    Text("Modules")
                } footer: {
                    Text("Saved locally — syncs with Brightspace when authorized.")
                }
            }
        }
        #if os(iOS)
        .listStyle(.insetGrouped)
        #endif
    }
}

public struct CourseModuleDetailView: View {
    public let store: NikuStore
    public let courseId: String
    public let moduleId: String
    public let highlightedContentId: String?
    public var onOpenContentItem: ((ContentItem) -> Void)?

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    public init(
        store: NikuStore,
        courseId: String,
        moduleId: String,
        highlightedContentId: String? = nil,
        onOpenContentItem: ((ContentItem) -> Void)? = nil
    ) {
        self.store = store
        self.courseId = courseId
        self.moduleId = moduleId
        self.highlightedContentId = highlightedContentId
        self.onOpenContentItem = onOpenContentItem
    }

    public var body: some View {
        let module = store.module(id: moduleId)
        let submodules = store.submodules(forParentModuleId: moduleId, courseId: courseId)
        let items = store.contentItems(forModuleId: moduleId)
        let accentToken = store.courseColor(for: courseId)
        let accentText = accentToken.textColor

        ScrollViewReader { proxy in
            List {
                if let module {
                    Section {
                        VStack(alignment: .leading, spacing: 6) {
                            Text(module.title)
                                .font(.headline)
                            Text(module.summary)
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                        }
                        .padding(.vertical, 4)
                    }
                }

                if !submodules.isEmpty {
                    Section("Submodules") {
                        ForEach(submodules) { sub in
                            let progress = store.moduleCompletionProgress(moduleId: sub.id, courseId: courseId)
                            NavigationLink(value: AppRoute.courseModule(courseId: courseId, moduleId: sub.id)) {
                                ModuleFolderRow(module: sub, progress: progress, accent: accentText)
                            }
                        }
                    }
                }

                Section {
                    if items.isEmpty {
                        Text("No direct items in this module.")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(items) { item in
                            let highlightColor: Color? = item.id == highlightedContentId ? accentToken.color.opacity(0.14) : nil
                            ContentItemRow(
                                item: item,
                                isCompleted: store.isContentCompleted(item.id),
                                accent: accentText,
                                onToggleCompleted: {
                                    withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                        store.toggleContentCompletion(contentId: item.id)
                                    }
                                },
                                onOpenItem: onOpenContentItem
                            )
                            .id(item.id)
                            .listRowBackground(highlightColor)
                        }
                    }
                } header: {
                    Text("Items")
                } footer: {
                    Text("Saved locally — syncs with Brightspace when authorized.")
                }
            }
            #if os(iOS)
            .listStyle(.insetGrouped)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .navigationTitle(module?.title ?? "Module")
            .onAppear {
                if let highlightedContentId {
                    proxy.scrollTo(highlightedContentId, anchor: .center)
                }
            }
        }
    }
}

private struct ModuleFolderRow: View {
    let module: ContentModule
    let progress: (completed: Int, total: Int)
    let accent: Color

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: "folder.fill")
                .font(.title3)
                .foregroundStyle(accent)
                .frame(width: 28)

            VStack(alignment: .leading, spacing: 3) {
                Text(module.title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.primary)
                Text(module.summary)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(2)
            }

            Spacer()

            if progress.total > 0 {
                Text("\(progress.completed)/\(progress.total)")
                    .font(.caption2.weight(.bold))
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(progress.completed == progress.total ? CourseColorToken.emerald.color.opacity(0.15) : NikuTheme.subtleFill)
                    .foregroundStyle(progress.completed == progress.total ? CourseColorToken.emerald.textColor : .secondary)
                    .clipShape(Capsule())
            }
        }
        .padding(.vertical, 3)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(module.title), \(progress.completed) of \(progress.total) items completed")
    }
}

private struct ContentItemRow: View {
    let item: ContentItem
    let isCompleted: Bool
    let accent: Color
    let onToggleCompleted: () -> Void
    let onOpenItem: ((ContentItem) -> Void)?

    var body: some View {
        HStack(spacing: 12) {
            Button(action: onToggleCompleted) {
                Image(systemName: isCompleted ? "checkmark.circle.fill" : "circle")
                    .font(.title3)
                    .foregroundStyle(isCompleted ? CourseColorToken.emerald.textColor : Color.secondary)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(isCompleted ? "Mark \(item.title) incomplete" : "Mark \(item.title) complete")

            if item.kind == .quizLink, let activityId = item.linkedActivityId {
                NavigationLink(value: AppRoute.taskDetail(taskId: activityId)) {
                    itemContentLabels
                }
            } else if let onOpenItem {
                Button {
                    onOpenItem(item)
                } label: {
                    HStack {
                        itemContentLabels
                        Spacer()
                        Image(systemName: "chevron.right")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.tertiary)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            } else {
                NavigationLink(value: AppRoute.contentPreview(courseId: item.courseId, contentId: item.id)) {
                    itemContentLabels
                }
            }
        }
        .padding(.vertical, 2)
    }

    private var itemContentLabels: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(item.title)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(isCompleted ? .secondary : .primary)
                .multilineTextAlignment(.leading)

            HStack(spacing: 6) {
                Label(item.kind.displayName, systemImage: iconName(for: item.kind))
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(accent)
                Text("• \(item.durationOrSizeLabel)")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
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
