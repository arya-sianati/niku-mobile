#if canImport(SwiftUI)
import SwiftUI

public struct TaskDetailView: View {
    public let store: NikuStore
    public let taskId: String
    public var onOpenAttachment: ((ReferenceAttachment, Course?) -> Void)?
    public var onOpenQuizWeb: ((Activity, Course?) -> Void)?

    @Environment(\.dismiss) private var dismiss
    @FocusState private var focusedField: FocusField?
    @State private var draftText: String = ""
    @State private var attachmentLabel: String = ""
    @State private var replyText: String = ""
    @State private var showingEditPersonalSheet = false
    @State private var showingSubmitConfirm = false
    @State private var confirmationBanner: String?
    @State private var previewAttachment: ReferenceAttachment?
    @State private var showingPhaseCQuizNotice = false

    private enum FocusField: Hashable {
        case draft
        case reply
    }

    private static let sampleAttachmentChoices = [
        "patel_navigation_prototype.zip",
        "sql_benchmark_report.pdf",
        "lab_trace_screenshots.png",
        "proposal_final_draft.docx",
    ]

    public init(
        store: NikuStore,
        taskId: String,
        onOpenAttachment: ((ReferenceAttachment, Course?) -> Void)? = nil,
        onOpenQuizWeb: ((Activity, Course?) -> Void)? = nil
    ) {
        self.store = store
        self.taskId = taskId
        self.onOpenAttachment = onOpenAttachment
        self.onOpenQuizWeb = onOpenQuizWeb
    }

    public var body: some View {
        let task = store.plannerTaskItem(id: taskId)
        let activity = store.activity(id: taskId)
        let personal = store.personalTask(id: taskId)
        let course = task?.courseId.flatMap { store.course(id: $0) }

        List {
            if let task {
                headerSection(task: task, activity: activity)
                plannerChecklistSection(task: task)

                if let activity {
                    brightspaceStatusSection(activity: activity, course: course)
                    instructionsAndRubricSection(activity: activity)

                    if !activity.referenceAttachments.isEmpty {
                        referenceAttachmentsSection(attachments: activity.referenceAttachments, course: course)
                    }

                    if activity.type == .discussion {
                        discussionSection(activity: activity)
                    } else if activity.type == .quiz || activity.type == .exam {
                        quizExamSection(activity: activity, course: course)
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
        .scrollDismissesKeyboard(.interactively)
        .toolbar {
            ToolbarItemGroup(placement: .keyboard) {
                Spacer()
                Button("Done") {
                    focusedField = nil
                }
            }
        }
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
        .sheet(item: $previewAttachment) { attachment in
            NavigationStack {
                List {
                    Section("Attachment") {
                        Text(attachment.title)
                            .font(.headline)
                        LabeledContent("Format", value: attachment.kind.displayName)
                        LabeledContent("Size", value: attachment.durationOrSizeLabel)
                    }
                    Section("Summary") {
                        Text(attachment.summary)
                        if !attachment.bodyNotes.isEmpty {
                            Text(attachment.bodyNotes)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                }
                .navigationTitle("Reference Attachment")
                #if os(iOS)
                .navigationBarTitleDisplayMode(.inline)
                #endif
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Done") { previewAttachment = nil }
                    }
                }
            }
        }
        .alert("Submit (Simulated Demo)?", isPresented: $showingSubmitConfirm) {
            Button("Cancel", role: .cancel) {}
            Button("Confirm Demo Submission") {
                guard let activity else { return }
                let cleanText = draftText.trimmingCharacters(in: .whitespacesAndNewlines)
                store.submitDemoActivity(
                    activityId: activity.id,
                    text: cleanText.isEmpty ? "Simulated demo submission recorded" : cleanText,
                    attachmentLabel: attachmentLabel.isEmpty ? nil : attachmentLabel
                )
                confirmationBanner = "Simulated Demo submission recorded locally (NOT sent to Brightspace)."
            }
        } message: {
            Text("This records a simulated demo submission locally in Niku only. It does NOT submit work to Brightspace.")
        }
        .alert("Brightspace Web Demo", isPresented: $showingPhaseCQuizNotice) {
            Button("OK", role: .cancel) {}
        } message: {
            Text("In-app WKWebView quiz runner requires an active ViewerManager context.")
        }
    }

    // MARK: - Sections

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
                        .foregroundStyle(isManual ? CourseColorToken.emerald.textColor : .secondary)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(isManual ? "Marked Done in Planner" : "Mark Done in Planner")
                            .font(.body.weight(.medium))
                            .foregroundStyle(.primary)
                        Text(task.isPersonal
                             ? "Personal task completion stored locally."
                             : "Personal Planner checklist only — does NOT submit work to Brightspace.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }
            .accessibilityLabel(isManual ? "Marked done in Planner" : "Mark done in Planner")
        } header: {
            Text("Planner Checklist")
        }
    }

    @ViewBuilder
    private func brightspaceStatusSection(activity: Activity, course: Course?) -> some View {
        let status = store.brightspaceSubmissionStatus(for: activity.id)
        let linkedGrade = store.gradeItem(forActivity: activity)
        let classStatsPermitted = (course?.classStatsPermitted ?? false) && (linkedGrade?.classStatsPermitted ?? false)

        Section("Brightspace Submission & Grade") {
            switch status {
            case .notSubmitted:
                Label("Not Submitted on Brightspace", systemImage: "tray")
                    .foregroundStyle(.secondary)
            case .submitted(let submittedAt, let fileLabel):
                VStack(alignment: .leading, spacing: 4) {
                    Label("Submitted (Simulated Demo)", systemImage: "checkmark.seal.fill")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(CourseColorToken.emerald.textColor)
                    Text("Recorded \(NikuDateFormatter.shortDateTime(submittedAt))")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    if let fileLabel, !fileLabel.isEmpty {
                        Text("Attachment: \(fileLabel)")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    Text("Simulated Demo — stored locally only; not transmitted to Brightspace.")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            case .graded(let submittedAt, _, _, let feedback):
                VStack(alignment: .leading, spacing: 6) {
                    Label(status.statusLabel, systemImage: "graduationcap.fill")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(CourseColorToken.emerald.textColor)
                    Text("Submitted \(NikuDateFormatter.shortDateTime(submittedAt))")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    if let feedback {
                        Text("Feedback: \(feedback)")
                            .font(.subheadline)
                            .padding(.top, 2)
                    }
                }
            }

            if let linkedGrade, linkedGrade.pointsEarned != nil {
                if classStatsPermitted, let stats = linkedGrade.classStatistics {
                    Text(String(format: "Class Stats — Avg: %.1f%% • Median: %.1f%% • High: %.0f%% • Low: %.0f%%", stats.meanPercent, stats.medianPercent, stats.highPercent, stats.lowPercent))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                } else {
                    Text("Class comparison statistics are restricted or unavailable for this item.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
    }

    @ViewBuilder
    private func instructionsAndRubricSection(activity: Activity) -> some View {
        Section("Instructions & Rubric") {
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
    private func referenceAttachmentsSection(attachments: [ReferenceAttachment], course: Course?) -> some View {
        Section("Reference Attachments") {
            ForEach(attachments) { attachment in
                Button {
                    if let onOpenAttachment {
                        onOpenAttachment(attachment, course)
                    } else {
                        previewAttachment = attachment
                    }
                } label: {
                    HStack(spacing: 12) {
                        Image(systemName: attachmentIcon(for: attachment.kind))
                            .font(.body.weight(.semibold))
                            .foregroundStyle(NikuTheme.accentBlue)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(attachment.title)
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.primary)
                            Text(attachment.durationOrSizeLabel)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Image(systemName: "arrow.up.right.square")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                .buttonStyle(.plain)
            }
        }
    }

    @ViewBuilder
    private func submissionDraftSection(activity: Activity) -> some View {
        let status = store.brightspaceSubmissionStatus(for: activity.id)
        if !status.isSubmitted {
            Section {
                TextField("Submission notes or response...", text: $draftText, axis: .vertical)
                    .focused($focusedField, equals: .draft)
                    .lineLimit(3...6)

                HStack {
                    Menu {
                        ForEach(Self.sampleAttachmentChoices, id: \.self) { sample in
                            Button(sample) {
                                attachmentLabel = sample
                            }
                        }
                        if !attachmentLabel.isEmpty {
                            Divider()
                            Button("Clear Attachment", role: .destructive) {
                                attachmentLabel = ""
                            }
                        }
                    } label: {
                        Label(
                            attachmentLabel.isEmpty ? "Attach Sample File" : attachmentLabel,
                            systemImage: "paperclip"
                        )
                        .font(.subheadline.weight(.medium))
                    }
                    Spacer()
                }

                if let confirmationBanner {
                    Text(confirmationBanner)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(CourseColorToken.emerald.textColor)
                }

                ViewThatFits(in: .horizontal) {
                    HStack {
                        saveDraftButton(for: activity)
                        Spacer()
                        submitDemoButton
                    }

                    VStack(alignment: .leading, spacing: 10) {
                        saveDraftButton(for: activity, expand: true)
                        submitDemoButton(expand: true)
                    }
                }
            } header: {
                Text("Assignment Submission (Simulated Demo)")
            } footer: {
                Text("Demo submission updates local Niku state only. Official Brightspace submissions require institution API authorization.")
            }
        }
    }

    private func saveDraftButton(for activity: Activity, expand: Bool = false) -> some View {
        Button {
            focusedField = nil
            store.saveTaskDraft(
                activityId: activity.id,
                text: draftText,
                attachmentLabel: attachmentLabel.isEmpty ? nil : attachmentLabel
            )
            confirmationBanner = "Draft saved locally."
        } label: {
            Text("Save Draft")
                .frame(maxWidth: expand ? .infinity : nil)
        }
        .buttonStyle(.bordered)
    }

    private var submitDemoButton: some View {
        submitDemoButton(expand: false)
    }

    private func submitDemoButton(expand: Bool) -> some View {
        Button {
            focusedField = nil
            showingSubmitConfirm = true
        } label: {
            Text("Submit (Simulated Demo)")
                .frame(maxWidth: expand ? .infinity : nil)
        }
        .buttonStyle(.borderedProminent)
    }

    @ViewBuilder
    private func quizExamSection(activity: Activity, course: Course?) -> some View {
        Section("Assessment Access") {
            if let limit = activity.quizTimeLimitMinutes {
                LabeledContent("Time Limit", value: "\(limit) minutes")
            }
            if let attempts = activity.quizAttemptsAllowed {
                LabeledContent("Attempts Allowed", value: "\(attempts)")
            }

            if activity.requiresLockDownBrowser {
                VStack(alignment: .leading, spacing: 8) {
                    Label("Respondus LockDown Browser Required", systemImage: "lock.shield.fill")
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(Color.red)
                    Text("This proctored assessment cannot be completed in a standard mobile browser or inside Niku. Attempting to open it triggers the institutional proctoring restriction notice.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    Button("Check Brightspace Assessment Portal") {
                        if let onOpenQuizWeb {
                            onOpenQuizWeb(activity, course)
                        } else {
                            showingPhaseCQuizNotice = true
                        }
                    }
                    .buttonStyle(.bordered)
                    .tint(.red)
                }
                .padding(.vertical, 4)
            } else {
                Button {
                    if let onOpenQuizWeb {
                        onOpenQuizWeb(activity, course)
                    } else {
                        showingPhaseCQuizNotice = true
                    }
                } label: {
                    Label("Open Quiz in Brightspace Web (Demo)", systemImage: "safari")
                        .font(.subheadline.weight(.semibold))
                }
            }
        }
    }

    @ViewBuilder
    private func discussionSection(activity: Activity) -> some View {
        let posts = store.allDiscussionPosts(for: activity.id)
        Section("Discussion Thread (\(posts.count))") {
            NavigationLink(value: AppRoute.discussionTopic(courseId: activity.courseId, topicId: activity.id)) {
                Label("Open Full Discussion Experience", systemImage: "bubble.left.and.bubble.right.fill")
                    .font(.subheadline.weight(.semibold))
            }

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

            HStack(alignment: .bottom, spacing: 10) {
                TextField("Write a local demo reply...", text: $replyText, axis: .vertical)
                    .focused($focusedField, equals: .reply)
                    .lineLimit(1...4)
                Button("Post") {
                    focusedField = nil
                    store.addDiscussionReply(activityId: activity.id, body: replyText)
                    replyText = ""
                }
                .buttonStyle(.borderedProminent)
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

    private func attachmentIcon(for kind: ContentItemKind) -> String {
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

private struct EditPersonalTaskSheet: View {
    let store: NikuStore
    let task: PersonalTask

    @Environment(\.dismiss) private var dismiss
    @FocusState private var focusedField: Bool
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
                    .focused($focusedField)
                TextField("Optional description", text: $descriptionText, axis: .vertical)
                    .focused($focusedField)
                    .lineLimit(2...4)
                DatePicker("Due", selection: $dueDate)
            }
            .navigationTitle("Edit Personal Task")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            .scrollDismissesKeyboard(.interactively)
            #endif
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        focusedField = false
                        dismiss()
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        focusedField = false
                        store.updatePersonalTask(id: task.id, title: title, description: descriptionText, dueDate: dueDate)
                        dismiss()
                    }
                    .disabled(title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
                #if os(iOS)
                ToolbarItemGroup(placement: .keyboard) {
                    Spacer()
                    Button("Done") { focusedField = false }
                }
                #endif
            }
        }
    }
}
#endif
