#if canImport(SwiftUI)
import SwiftUI

public struct CourseMoreView: View {
    public let store: NikuStore
    public let course: Course

    public init(store: NikuStore, course: Course) {
        self.store = store
        self.course = course
    }

    public var body: some View {
        let tools = store.enabledMoreTools(forCourseId: course.id)
        let accentToken = store.courseColor(for: course.id)

        List {
            // Communication: Announcements & Discussions
            Section {
                NavigationLink(value: AppRoute.courseAnnouncements(courseId: course.id)) {
                    HStack(spacing: 12) {
                        Image(systemName: "megaphone.fill")
                            .font(.body.weight(.semibold))
                            .foregroundStyle(accentToken.textColor)
                            .frame(width: 28, height: 28)
                            .background(accentToken.color.opacity(0.14))
                            .clipShape(RoundedRectangle(cornerRadius: 7, style: .continuous))

                        VStack(alignment: .leading, spacing: 2) {
                            Text("Announcements")
                                .font(.subheadline.weight(.semibold))
                            Text("Course news, updates, and attachments")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical, 2)
                }

                NavigationLink(value: AppRoute.courseDiscussions(courseId: course.id)) {
                    HStack(spacing: 12) {
                        Image(systemName: "bubble.left.and.bubble.right.fill")
                            .font(.body.weight(.semibold))
                            .foregroundStyle(accentToken.textColor)
                            .frame(width: 28, height: 28)
                            .background(accentToken.color.opacity(0.14))
                            .clipShape(RoundedRectangle(cornerRadius: 7, style: .continuous))

                        VStack(alignment: .leading, spacing: 2) {
                            Text("Discussions")
                                .font(.subheadline.weight(.semibold))
                            Text("Topic forums, threads, and peer replies")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical, 2)
                }
            } header: {
                Text("Communication")
            }

            Section {
                ForEach(tools) { tool in
                    NavigationLink(value: AppRoute.courseMoreTool(courseId: course.id, tool: tool)) {
                        HStack(spacing: 12) {
                            Image(systemName: iconName(for: tool))
                                .font(.body.weight(.semibold))
                                .foregroundStyle(accentToken.textColor)
                                .frame(width: 28, height: 28)
                                .background(accentToken.color.opacity(0.14))
                                .clipShape(RoundedRectangle(cornerRadius: 7, style: .continuous))

                            VStack(alignment: .leading, spacing: 2) {
                                Text(tool.title)
                                    .font(.subheadline.weight(.semibold))
                                Text(tool.subtitle)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .padding(.vertical, 2)
                    }
                }
            } header: {
                Text("Enabled Tools for \(course.code)")
            } footer: {
                Text("Only tools configured by the instructor for \(course.code) are shown here.")
            }
        }
        #if os(iOS)
        .listStyle(.insetGrouped)
        #endif
    }

    private func iconName(for tool: CourseMoreToolKind) -> String {
        switch tool {
        case .announcements: return "megaphone.fill"
        case .groups: return "person.3.fill"
        case .checklists: return "checklist.checked"
        case .surveys: return "chart.bar.doc.horizontal"
        case .awards: return "rosette"
        case .people: return "person.crop.rectangle.stack"
        case .deviceLabQueue: return "iphone.and.arrow.forward"
        case .sqlSandbox: return "cylinder.split.1x2"
        case .tutoringLab: return "function"
        case .writingCenter: return "pencil.and.outline"
        }
    }
}

public struct CourseMoreToolDetailView: View {
    public let store: NikuStore
    public let courseId: String
    public let tool: CourseMoreToolKind

    @State private var selectedSurveyChoice: [String: String] = [:]

    public init(store: NikuStore, courseId: String, tool: CourseMoreToolKind) {
        self.store = store
        self.courseId = courseId
        self.tool = tool
    }

    public var body: some View {
        let moreData = store.moreData(forCourseId: courseId)
        let accent = store.courseColor(for: courseId).textColor

        Group {
            if tool == .announcements {
                CourseAnnouncementsListView(store: store, courseId: courseId)
            } else {
                List {
                    switch tool {
                    case .announcements:
                        EmptyView()
                    case .groups:
                if moreData.groups.isEmpty {
                    Text("No groups assigned in this course.")
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(moreData.groups) { group in
                        Section(group.groupName) {
                            LabeledContent("Topic", value: group.topic)
                            ForEach(group.members, id: \.self) { member in
                                Label(member, systemImage: "person.fill")
                            }
                        }
                    }
                }

            case .checklists:
                let items = moreData.checklistItems
                let completedCount = items.filter { store.isChecklistItemCompleted($0.id) }.count
                Section("Progress (\(completedCount)/\(items.count))") {
                    ForEach(items) { item in
                        let checked = store.isChecklistItemCompleted(item.id)
                        Button {
                            store.toggleChecklistItem(item.id)
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: checked ? "checkmark.circle.fill" : "circle")
                                    .foregroundStyle(checked ? CourseColorToken.emerald.textColor : .secondary)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(item.title)
                                        .font(.subheadline.weight(.semibold))
                                        .strikethrough(checked)
                                        .foregroundStyle(checked ? .secondary : .primary)
                                    Text(item.detail)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                            }
                        }
                        .buttonStyle(.plain)
                    }
                }

            case .surveys:
                ForEach(moreData.surveys) { survey in
                    let submitted = store.submittedSurveyOption(for: survey.id)
                    let currentChoice = selectedSurveyChoice[survey.id] ?? submitted ?? survey.options.first ?? ""
                    Section {
                        Text(survey.prompt)
                            .font(.subheadline.weight(.medium))

                        ForEach(survey.options, id: \.self) { option in
                            Button {
                                if submitted == nil {
                                    selectedSurveyChoice[survey.id] = option
                                }
                            } label: {
                                HStack {
                                    Image(systemName: currentChoice == option ? "largecircle.fill.circle" : "circle")
                                        .foregroundStyle(currentChoice == option ? accent : .secondary)
                                    Text(option)
                                        .foregroundStyle(.primary)
                                }
                            }
                            .buttonStyle(.plain)
                            .disabled(submitted != nil)
                        }

                        if let submitted {
                            Label("Response Recorded (Demo): \(submitted)", systemImage: "checkmark.seal.fill")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(CourseColorToken.emerald.textColor)
                        } else {
                            Button("Submit Survey (Demo)") {
                                store.submitSurvey(surveyId: survey.id, option: currentChoice)
                            }
                            .buttonStyle(.borderedProminent)
                        }
                    } header: {
                        Text(survey.title)
                    } footer: {
                        Text(survey.closesLabel)
                    }
                }

            case .awards:
                ForEach(moreData.awards) { award in
                    HStack(spacing: 12) {
                        Image(systemName: award.earned ? "rosette" : "lock.circle")
                            .font(.title2)
                            .foregroundStyle(award.earned ? accent : .secondary)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(award.title)
                                .font(.subheadline.weight(.semibold))
                            Text(award.criteria)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            if let label = award.earnedDateLabel {
                                Text(label)
                                    .font(.caption2.weight(.semibold))
                                    .foregroundStyle(award.earned ? CourseColorToken.emerald.textColor : .secondary)
                            }
                        }
                    }
                    .padding(.vertical, 3)
                }

            case .people:
                ForEach(moreData.people) { person in
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(person.name)
                                .font(.subheadline.weight(.semibold))
                            Text(person.email)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Text(person.role)
                            .font(.caption.weight(.medium))
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(NikuTheme.subtleFill)
                            .clipShape(Capsule())
                    }
                }

            case .deviceLabQueue, .sqlSandbox, .tutoringLab, .writingCenter:
                if let specialty = moreData.specialtyTools.first(where: { $0.tool == tool }) {
                    Section(specialty.headline) {
                        Text(specialty.details)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    Section("Details") {
                        ForEach(specialty.highlights, id: \.self) { line in
                            Label(line, systemImage: "checkmark.circle")
                                .font(.subheadline)
                        }
                    }
                } else {
                    Text("Tool details unavailable.")
                        .foregroundStyle(.secondary)
                }
                }
            }
        }
        }
        .navigationTitle(tool.title)
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
    }
}
#endif
