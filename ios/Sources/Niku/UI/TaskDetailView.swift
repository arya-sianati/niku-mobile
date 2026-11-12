#if canImport(SwiftUI)
import SwiftUI

public struct TaskDetailView: View {
    public let store: NikuStore
    public let taskId: String

    @Environment(\.dismiss) private var dismiss
    @State private var draftText: String = ""
    @State private var attachmentLabel: String = ""
    @State private var replyText: String = ""
    @State private var showingEditPersonalSheet = false
    @State private var confirmationBanner: String?

    public init(store: NikuStore, taskId: String) {
        self.store = store
        self.taskId = taskId
    }

    public var body: some View {
        let task = store.plannerTaskItem(id: taskId)
        let activity = store.activity(id: taskId)
        let personal = store.personalTask(id: taskId)

        List {
            if let task {
                headerSection(task: task, activity: activity)
                plannerChecklistSection(task: task)

                if let activity {
                    brightspaceStatusSection(activity: activity)
                    instructionsSection(activity: activity)

                    if activity.type == .discussion {
                        discussionSection(activity: activity)
                    } else if activity.type == .assignment || activity.type == .project {
                        submissionDraftSection(activity: activity)
                    }
                } else if let personal {
                    personalActionsSection(personal: personal)
                }
            } else {
                Text("This task is no longer available.")
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Task Details")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .onAppear {
            if let existingDraft = store.draft(for: taskId) {
                draftText = existingDraft.text
                attachmentLabel = existingDraft.attachmentLabel ?? ""
            }
        }
        .sheet(isPresented: $showingEditPersonalSheet) {
            if let personal {
                EditPersonalTaskSheet(store: store, task: personal)
            }
        }
    }

    @ViewBuilder
    private func headerSection(task: PlannerTaskItem, activity: Activity?) -> some View {
        let accentColor = task.courseColor?.color ?? CourseColorToken.amber.color
        let isOverdue = task.isOverdue(relativeTo: store.referenceDate)

        Section {
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 8) {
                    CourseColorDot(color: accentColor)
                    Text(task.isPersonal ? "Personal Task" : "\(task.courseCode) • \(task.courseName)")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                    Spacer()
                    ActivityTypeBadge(type: task.type)
                }

                Text(task.title)
                    .font(.title3.weight(.bold))

                HStack(spacing: 10) {
                    Label(
                        NikuDateFormatter.deadlineLabel(
                            for: task.dueDate,
                            relativeTo: store.referenceDate,
                            isCompleted: task.isCompletedForPlanner,
                            calendar: store.calendar
                        ),
                        systemImage: isOverdue ? "exclamationmark.circle.fill" : "calendar.badge.clock"
                    )
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(isOverdue ? Color.red : Color.secondary)

                    if let activity {
                        Spacer()
                        Text("\(Int(activity.pointsPossible)) pts")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.secondary)
                    }
                }

                if let activity {
                    Text(activity.locationOrMode)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            .padding(.vertical, 4)
        }
    }

    @ViewBuilder
    private func plannerChecklistSection(task: PlannerTaskItem) -> some View {
        let isManual = store.isManuallyCompleted(task.id)
        Section {
            Button {
                store.toggleManualCompletion(itemId: task.id)
            } label: {
                HStack(spacing: 12) {
                    Image(systemName: isManual ? "checkmark.circle.fill" : "circle")
                        .font(.title3)
                        .foregroundStyle(isManual ? CourseColorToken.emerald.color : .secondary)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(isManual ? "Marked Done in Planner" : "Mark Done in Planner")
                            .font(.body.weight(.medium))
                            .foregroundStyle(.primary)
                        Text(task.isPersonal
                             ? "Personal task completion stored locally."
                             : "Personal Planner checklist only — does not submit to Brightspace.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }
            .accessibilityLabel(isManual ? "Marked done in Planner" : "Mark done in Planner")
            .accessibilityHint("Toggles local Planner completion without submitting to Brightspace")
        } header: {
            Text("Planner Checklist")
        }
    }

    @ViewBuilder
    private func brightspaceStatusSection(activity: Activity) -> some View {
        let status = store.brightspaceSubmissionStatus(for: activity.id)
        Section("Brightspace Submission Status") {
            switch status {
            case .notSubmitted:
                Label("Not Submitted on Brightspace", systemImage: "tray")
                    .foregroundStyle(.secondary)
            case .submitted(let submittedAt, let fileLabel):
                VStack(alignment: .leading, spacing: 4) {
                    Label("Submitted (Demo)", systemImage: "checkmark.seal.fill")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(CourseColorToken.emerald.color)
                    Text("Submitted \(NikuDateFormatter.shortDateTime(submittedAt))")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    if let fileLabel, !fileLabel.isEmpty {
                        Text("Attachment: \(fileLabel)")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            case .graded(let submittedAt, let score, let maxScore, let feedback):
                VStack(alignment: .leading, spacing: 6) {
                    Label(status.statusLabel, systemImage: "graduationcap.fill")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(CourseColorToken.emerald.color)
                    Text("Submitted \(NikuDateFormatter.shortDateTime(submittedAt))")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    if let feedback {
                        Text("Feedback: \(feedback)")
                            .font(.subheadline)
                            .padding(.top, 2)
                    }
                    let _ = score
                    let _ = maxScore
                }
            }

            if let limit = activity.quizTimeLimitMinutes {
                LabeledContent("Time Limit", value: "\(limit) minutes")
            }
            if let attempts = activity.quizAttemptsAllowed {
                LabeledContent("Attempts Allowed", value: "\(attempts)")
            }
        }
    }

    @ViewBuilder
    private func instructionsSection(activity: Activity) -> some View {
        Section("Instructions") {
            Text(activity.instructions)
                .font(.body)
            if !activity.rubricHighlights.isEmpty {
                ForEach(activity.rubricHighlights, id: \.self) { criterion in
                    Label(criterion, systemImage: "checkmark.square")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
            }
        }
    }

    @ViewBuilder
    private func submissionDraftSection(activity: Activity) -> some View {
        let status = store.brightspaceSubmissionStatus(for: activity.id)
        if !status.isSubmitted {
            Section("Demo Draft & Submission") {
                TextField("Submission notes or response...", text: $draftText, axis: .vertical)
                    .lineLimit(3...6)
                TextField("Optional attachment filename (e.g. report.pdf)", text: $attachmentLabel)

                if let confirmationBanner {
                    Text(confirmationBanner)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(CourseColorToken.emerald.color)
                }

                HStack {
                    Button("Save Draft") {
                        store.saveTaskDraft(
                            activityId: activity.id,
                            text: draftText,
                            attachmentLabel: attachmentLabel.isEmpty ? nil : attachmentLabel
                        )
                        confirmationBanner = "Draft saved locally."
                    }
                    .buttonStyle(.bordered)

                    Spacer()

                    Button("Submit (Demo)") {
                        let cleanText = draftText.trimmingCharacters(in: .whitespacesAndNewlines)
                        store.submitDemoActivity(
                            activityId: activity.id,
                            text: cleanText.isEmpty ? "Demo submission recorded" : cleanText,
                            attachmentLabel: attachmentLabel.isEmpty ? nil : attachmentLabel
                        )
                        confirmationBanner = "Demo submission recorded to Brightspace status."
                    }
                    .buttonStyle(.borderedProminent)
                }
            }
        }
    }

    @ViewBuilder
    private func discussionSection(activity: Activity) -> some View {
        let posts = store.allDiscussionPosts(for: activity.id)
        Section("Discussion Thread (\(posts.count))") {
            ForEach(posts) { post in
                VStack(alignment: .leading, spacing: 4) {
                    HStack {
                        Text(post.authorName)
                            .font(.subheadline.weight(.semibold))
                        Text("• \(post.authorRole)")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        Spacer()
                        Text(post.postedAt.formatted(.dateTime.month(.abbreviated).day()))
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                    Text(post.body)
                        .font(.subheadline)
                }
                .padding(.vertical, 4)
            }

            HStack {
                TextField("Write a reply...", text: $replyText, axis: .vertical)
                Button("Post") {
                    store.addDiscussionReply(activityId: activity.id, body: replyText)
                    replyText = ""
                }
                .disabled(replyText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }
        }
    }

    @ViewBuilder
    private func personalActionsSection(personal: PersonalTask) -> some View {
        if let desc = personal.description, !desc.isEmpty {
            Section("Description") {
                Text(desc)
                    .font(.body)
            }
        }

        Section {
            Button("Edit Personal Task") {
                showingEditPersonalSheet = true
            }
            Button("Delete Personal Task", role: .destructive) {
                store.deletePersonalTask(id: personal.id)
                dismiss()
            }
        }
    }
}

private struct EditPersonalTaskSheet: View {
    let store: NikuStore
    let task: PersonalTask

    @Environment(\.dismiss) private var dismiss
    @State private var title: String
    @State private var descriptionText: String
    @State private var dueDate: Date

    init(store: NikuStore, task: PersonalTask) {
        self.store = store
        self.task = task
        _title = State(initialValue: task.title)
        _descriptionText = State(initialValue: task.description ?? "")
        _dueDate = State(initialValue: task.dueDate)
    }

    var body: some View {
        NavigationStack {
            Form {
                TextField("Title", text: $title)
                TextField("Optional description", text: $descriptionText, axis: .vertical)
                    .lineLimit(2...4)
                DatePicker("Due", selection: $dueDate)
            }
            .navigationTitle("Edit Personal Task")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        store.updatePersonalTask(id: task.id, title: title, description: descriptionText, dueDate: dueDate)
                        dismiss()
                    }
                    .disabled(title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
        }
    }
}
#endif
