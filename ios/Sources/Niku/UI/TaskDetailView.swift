#if canImport(SwiftUI)
import SwiftUI

#if canImport(PhotosUI)
import PhotosUI
#endif

#if canImport(AVFoundation)
import AVFoundation
#endif

#if canImport(SafariServices) && os(iOS)
import SafariServices
#endif

#if canImport(UIKit) && os(iOS)
import UIKit
#endif

public struct IdentifiableQuizURL: Identifiable, Sendable {
    public let id: String
    public let url: URL

    public init(_ url: URL) {
        self.id = url.absoluteString
        self.url = url
    }
}

public struct TaskDetailView: View {
    public let store: NikuStore
    public let taskId: String
    public var onOpenAttachment: ((ReferenceAttachment, Course?) -> Void)?
    public var onOpenQuizWeb: ((Activity, Course?) -> Void)?

    @Environment(\.dismiss) private var dismiss
    @FocusState private var focusedField: FocusField?
    @State private var draftText: String = ""
    @State private var submissionComments: String = ""
    @State private var replyText: String = ""
    @State private var showingEditPersonalSheet = false
    @State private var showingSubmitConfirm = false
    @State private var confirmationBanner: String?
    @State private var previewAttachment: ReferenceAttachment?
    @State private var previewSubmissionFile: SelectedSubmissionFile?

    // Native Submission File Upload State
    @State private var showingFileImporter = false
    @State private var showingCameraPicker = false
    @State private var showingCameraDeniedAlert = false
    #if canImport(PhotosUI)
    @State private var selectedPhotoPickerItems: [PhotosPickerItem] = []
    #endif
    @State private var isSubmitting = false
    @State private var submissionErrorMessage: String?

    // Assessment / Quiz State
    @State private var showingLockDownGuardAlert = false

    // v0.2.2 Reminder Override State
    @State private var showingReminderOverrideSheet = false
    @State private var snoozeFeedbackMessage: String? = nil

    private enum FocusField: Hashable {
        case draft
        case comments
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
                taskReminderSection(task: task)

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
                submissionComments = existingDraft.text
            }
        }
        .refreshable {
            await store.synchronize(force: true)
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
        .sheet(isPresented: $showingReminderOverrideSheet) {
            if let task = store.plannerTaskItem(id: taskId) {
                TaskReminderOverrideSheet(store: store, task: task)
            }
        }
        .sheet(item: $previewSubmissionFile) { file in
            #if os(iOS)
            SubmissionFilePreviewSheet(file: file)
            #else
            NavigationStack {
                List {
                    Section("File Details") {
                        LabeledContent("Filename", value: file.name)
                        LabeledContent("Size", value: file.formattedSize)
                        LabeledContent("Type", value: file.mimeType)
                    }
                }
                .navigationTitle(file.name)
            }
            #endif
        }
        .fileImporter(
            isPresented: $showingFileImporter,
            allowedContentTypes: [.item],
            allowsMultipleSelection: true
        ) { result in
            switch result {
            case .success(let urls):
                for url in urls {
                    let hasAccess = url.startAccessingSecurityScopedResource()
                    defer {
                        if hasAccess {
                            url.stopAccessingSecurityScopedResource()
                        }
                    }
                    let name = url.lastPathComponent
                    let size = (try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize).map { Int64($0) } ?? 0
                    let data = try? Data(contentsOf: url)
                    let file = SelectedSubmissionFile(
                        name: name,
                        sizeInBytes: size > 0 ? size : Int64(data?.count ?? 1024),
                        mimeType: "application/octet-stream",
                        localFileURL: url,
                        data: data
                    )
                    store.addPendingFile(file, for: taskId)
                }
            case .failure(let error):
                submissionErrorMessage = error.localizedDescription
            }
        }
        #if canImport(PhotosUI)
        .onChange(of: selectedPhotoPickerItems) { _, newItems in
            Task {
                for item in newItems {
                    if let data = try? await item.loadTransferable(type: Data.self) {
                        let timestamp = Int(Date().timeIntervalSince1970)
                        let suffix = String(UUID().uuidString.prefix(4))
                        let name = "Photo_\(timestamp)_\(suffix).jpg"
                        let file = SelectedSubmissionFile(
                            name: name,
                            sizeInBytes: Int64(data.count),
                            mimeType: "image/jpeg",
                            data: data
                        )
                        store.addPendingFile(file, for: taskId)
                    }
                }
                selectedPhotoPickerItems.removeAll()
            }
        }
        #endif
        #if canImport(UIKit) && os(iOS)
        .sheet(isPresented: $showingCameraPicker) {
            CameraCaptureView(isPresented: $showingCameraPicker) { image in
                if let data = image.jpegData(compressionQuality: 0.8) {
                    let name = "Photo_\(Int(Date().timeIntervalSince1970)).jpg"
                    let file = SelectedSubmissionFile(
                        name: name,
                        sizeInBytes: Int64(data.count),
                        mimeType: "image/jpeg",
                        data: data
                    )
                    store.addPendingFile(file, for: taskId)
                }
            }
        }
        #endif
        .alert("Submit Assignment?", isPresented: $showingSubmitConfirm) {
            Button("Cancel", role: .cancel) {}
            Button("Confirm Submission") {
                guard let activity else { return }
                executeSubmission(activity: activity)
            }
        } message: {
            Text("This will submit your work to Brightspace. In Demo Mode, the submission is simulated cleanly and recorded locally.")
        }
        .alert("Respondus LockDown Browser Required", isPresented: $showingLockDownGuardAlert) {
            Button("OK", role: .cancel) {}
        } message: {
            Text("This proctored assessment cannot be opened in a standard mobile browser or inside Niku. It requires Respondus LockDown Browser on an authorized computer or testing workstation.")
        }
        .alert("Camera Permission Required", isPresented: $showingCameraDeniedAlert) {
            Button("Settings") {
                #if os(iOS)
                if let settingsURL = URL(string: UIApplication.openSettingsURLString) {
                    UIApplication.shared.open(settingsURL)
                }
                #endif
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Please allow camera access in Settings to take photos for assignment submissions.")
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

        switch activity.submissionType {
        case .onPaper:
            Section("Submission Mode") {
                HStack(spacing: 12) {
                    Image(systemName: "doc.text")
                        .font(.title2)
                        .foregroundStyle(.secondary)
                    VStack(alignment: .leading, spacing: 3) {
                        Text("In-Person Paper Submission")
                            .font(.subheadline.weight(.semibold))
                        Text("This assignment is submitted on paper in class. No digital file upload is required.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                .padding(.vertical, 4)
            }

        case .textOnly, .fileOnly, .fileOrText:
            if status.isSubmitted && !activity.allowsResubmission {
                Section("Assignment Submission") {
                    HStack(spacing: 12) {
                        Image(systemName: "lock.shield.fill")
                            .font(.title2)
                            .foregroundStyle(.secondary)
                        VStack(alignment: .leading, spacing: 3) {
                            Text("Resubmission Restricted")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.primary)
                            Text(activity.resubmissionPolicyNote ?? "This assessment permits a single submission only. Further revisions cannot be submitted.")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical, 4)
                }
            } else {
                let pendingFiles = store.pendingFiles(for: activity.id)
                let isResubmission = status.isSubmitted

                Section {
                    VStack(alignment: .leading, spacing: 8) {
                        if isResubmission {
                            HStack(spacing: 6) {
                                Image(systemName: "arrow.triangle.2.circlepath")
                                    .font(.caption)
                                    .foregroundStyle(CourseColorToken.cobalt.textColor)
                                Text("Resubmission Permitted")
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(CourseColorToken.cobalt.textColor)
                            }
                            Text(activity.resubmissionPolicyNote ?? "Uploading revised files replaces your earlier submission prior to the deadline.")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        } else {
                            Text("Add files from your device to submit this assignment:")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }

                        // Upload action buttons
                        ViewThatFits(in: .horizontal) {
                            HStack(spacing: 8) {
                                uploadActionButtons(for: activity)
                            }

                            VStack(spacing: 8) {
                                uploadActionButtons(for: activity)
                            }
                        }
                    }
                    .padding(.vertical, 4)

                    // Selected files list
                    if !pendingFiles.isEmpty {
                        VStack(spacing: 8) {
                            ForEach(pendingFiles) { file in
                                HStack(spacing: 10) {
                                    Image(systemName: fileIcon(for: file.name))
                                        .font(.body.weight(.semibold))
                                        .foregroundStyle(CourseColorToken.cobalt.textColor)

                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(file.name)
                                            .font(.subheadline.weight(.medium))
                                            .lineLimit(1)
                                        Text(file.formattedSize)
                                            .font(.caption2)
                                            .foregroundStyle(.secondary)
                                    }

                                    Spacer()

                                    Button {
                                        previewSubmissionFile = file
                                    } label: {
                                        Image(systemName: "eye")
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                            .padding(6)
                                    }
                                    .buttonStyle(.plain)
                                    .accessibilityLabel("Preview \(file.name)")

                                    Button {
                                        store.removePendingFile(id: file.id, for: activity.id)
                                    } label: {
                                        Image(systemName: "trash")
                                            .font(.caption)
                                            .foregroundStyle(Color.red.opacity(0.8))
                                            .padding(6)
                                    }
                                    .buttonStyle(.plain)
                                    .accessibilityLabel("Remove \(file.name)")
                                }
                                .padding(8)
                                .background(NikuTheme.subtleFill)
                                .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                            }
                        }
                    }

                    // Optional submission comments
                    TextField("Comments (optional)...", text: $submissionComments, axis: .vertical)
                        .focused($focusedField, equals: .comments)
                        .lineLimit(2...4)

                    if let confirmationBanner {
                        Text(confirmationBanner)
                            .font(.caption.weight(.medium))
                            .foregroundStyle(CourseColorToken.emerald.textColor)
                    }

                    if let submissionErrorMessage {
                        HStack {
                            Text(submissionErrorMessage)
                                .font(.caption)
                                .foregroundStyle(Color.red)
                            Spacer()
                            Button("Retry") {
                                executeSubmission(activity: activity)
                            }
                            .font(.caption.weight(.bold))
                        }
                    }

                    // Submit button
                    if isSubmitting {
                        HStack {
                            Spacer()
                            ProgressView(isResubmission ? "Uploading revision to Brightspace…" : "Uploading to Brightspace…")
                            Spacer()
                        }
                        .padding(.vertical, 4)
                    } else {
                        HStack {
                            Button("Save Draft") {
                                focusedField = nil
                                let label = pendingFiles.first?.name
                                store.saveTaskDraft(activityId: activity.id, text: submissionComments, attachmentLabel: label)
                                confirmationBanner = "Draft saved locally."
                            }
                            .buttonStyle(.bordered)

                            Spacer()

                            Button(isResubmission ? "Upload Revised Work" : "Submit Assignment") {
                                focusedField = nil
                                showingSubmitConfirm = true
                            }
                            .buttonStyle(.borderedProminent)
                            .disabled(
                                (activity.submissionType == .fileOnly && pendingFiles.isEmpty) ||
                                (activity.submissionType == .fileOrText && pendingFiles.isEmpty && submissionComments.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                            )
                        }
                    }
                } header: {
                    Text(isResubmission ? "Resubmit Assignment" : "Assignment Submission")
                } footer: {
                    Text("Demo submissions are simulated cleanly and recorded locally in Niku.")
                }
            }
        }
    }

    @ViewBuilder
    private func uploadActionButtons(for activity: Activity) -> some View {
        Button {
            focusedField = nil
            showingFileImporter = true
        } label: {
            Label("Browse Files", systemImage: "folder")
                .font(.caption.weight(.medium))
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.bordered)

        #if canImport(PhotosUI)
        PhotosPicker(
            selection: $selectedPhotoPickerItems,
            matching: .images,
            photoLibrary: .shared()
        ) {
            Label("Photos", systemImage: "photo.on.rectangle")
                .font(.caption.weight(.medium))
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.bordered)
        #else
        Button {
            simulateDemoPhotoPicked(activityId: activity.id)
        } label: {
            Label("Photos", systemImage: "photo.on.rectangle")
                .font(.caption.weight(.medium))
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.bordered)
        #endif

        Button {
            focusedField = nil
            requestCameraAndPresent()
        } label: {
            Label("Take Photo", systemImage: "camera")
                .font(.caption.weight(.medium))
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.bordered)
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
                    HStack(spacing: 8) {
                        Image(systemName: "lock.shield.fill")
                            .font(.headline)
                            .foregroundStyle(Color.red)
                        Text("Respondus LockDown Browser Required")
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(Color.red)
                    }
                    Text("This proctored assessment cannot be completed in a standard mobile browser or inside Niku. Attempting to open it triggers institutional proctoring guard requirements.")
                        .font(.caption)
                        .foregroundStyle(.secondary)

                    Button {
                        showingLockDownGuardAlert = true
                    } label: {
                        Label("Check Assessment Portal Guard", systemImage: "shield.slash")
                            .frame(maxWidth: .infinity)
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
                        let targetURLString = activity.quizWebURL ?? "https://brightspace.ucm.demo/quiz/\(activity.id)"
                        confirmationBanner = "Opening assessment in authenticated browser: \(targetURLString)"
                    }
                } label: {
                    Label("Launch Quiz in Authenticated Browser", systemImage: "safari")
                        .font(.subheadline.weight(.semibold))
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
            }
        }
    }

    private func executeSubmission(activity: Activity) {
        let pending = store.pendingFiles(for: activity.id)
        isSubmitting = true
        submissionErrorMessage = nil
        Task {
            do {
                let comments = submissionComments.isEmpty ? draftText : submissionComments
                let result = try await store.submitTaskToBrightspace(
                    taskId: activity.id,
                    comments: comments.isEmpty ? nil : comments,
                    files: pending
                )
                await MainActor.run {
                    isSubmitting = false
                    confirmationBanner = result.message
                }
            } catch {
                await MainActor.run {
                    isSubmitting = false
                    submissionErrorMessage = error.localizedDescription
                }
            }
        }
    }

    private func requestCameraAndPresent() {
        #if canImport(AVFoundation) && os(iOS)
        let status = AVCaptureDevice.authorizationStatus(for: .video)
        switch status {
        case .authorized:
            showingCameraPicker = true
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { granted in
                DispatchQueue.main.async {
                    if granted {
                        showingCameraPicker = true
                    } else {
                        showingCameraDeniedAlert = true
                    }
                }
            }
        case .denied, .restricted:
            showingCameraDeniedAlert = true
        @unknown default:
            showingCameraPicker = true
        }
        #else
        let dummy = "Camera capture sample data".data(using: .utf8)!
        let file = SelectedSubmissionFile(
            name: "Camera_Photo_\(Int(Date().timeIntervalSince1970)).jpg",
            sizeInBytes: Int64(dummy.count),
            mimeType: "image/jpeg",
            data: dummy
        )
        store.addPendingFile(file, for: taskId)
        #endif
    }

    private func simulateDemoPhotoPicked(activityId: String) {
        let dummy = "Simulated Photo Data".data(using: .utf8)!
        let file = SelectedSubmissionFile(
            name: "Photo_\(Int(Date().timeIntervalSince1970)).jpg",
            sizeInBytes: Int64(dummy.count),
            mimeType: "image/jpeg",
            data: dummy
        )
        store.addPendingFile(file, for: activityId)
    }

    private func fileIcon(for filename: String) -> String {
        let lower = filename.lowercased()
        if lower.hasSuffix(".pdf") {
            return "doc.richtext"
        } else if lower.hasSuffix(".jpg") || lower.hasSuffix(".jpeg") || lower.hasSuffix(".png") {
            return "photo"
        } else if lower.hasSuffix(".zip") {
            return "doc.zipper"
        } else {
            return "doc"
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

    @ViewBuilder
    private func taskReminderSection(task: PlannerTaskItem) -> some View {
        let override = store.taskReminderOverride(for: task.id)
        let summaryText: String = {
            if override.isMuted {
                return "Muted for this activity"
            }
            if let exact = override.exactReminderAt {
                return "Exact: \(NikuDateFormatter.shortDateTime(exact))"
            }
            if let custom = override.customOffsetsMinutes {
                return custom.isEmpty
                    ? "No reminders"
                    : "Custom: \(custom.map { ReminderEngine.formatOffsetLabel($0) }.joined(separator: ", "))"
            }
            let defaults = store.persistedState.notificationSettings.offsets(for: task.type)
            return defaults.isEmpty
                ? "Default: None"
                : "Default: \(defaults.map { ReminderEngine.formatOffsetLabel($0) }.joined(separator: ", "))"
        }()

        Section("Reminders") {
            Button {
                store.triggerHaptic(.lightInteraction)
                showingReminderOverrideSheet = true
            } label: {
                HStack {
                    Label("Reminder Override", systemImage: override.isMuted ? "bell.slash" : "bell.badge")
                        .foregroundStyle(.primary)
                    Spacer()
                    Text(summaryText)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    Image(systemName: "chevron.right")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.tertiary)
                }
            }

            if !task.isCompletedForPlanner && task.dueDate > store.referenceDate && !override.isMuted {
                HStack(spacing: 8) {
                    Text("Snooze")
                        .font(.caption.weight(.medium))
                        .foregroundStyle(.secondary)
                    Spacer()
                    ForEach([15, 30, 60], id: \.self) { mins in
                        Button(ReminderEngine.formatOffsetLabel(mins)) {
                            let result = store.snoozeTaskReminder(taskId: task.id, durationMinutes: mins)
                            switch result {
                            case .scheduled(let record):
                                snoozeFeedbackMessage = "Snoozed until \(NikuDateFormatter.timeOnly(record.fireAt))."
                                store.triggerHaptic(.success)
                            case .rejected(let reason):
                                snoozeFeedbackMessage = reason
                                store.triggerHaptic(.warning)
                            }
                        }
                        .buttonStyle(.bordered)
                        .controlSize(.small)
                    }
                }
            }

            if let snoozeFeedbackMessage {
                Text(snoozeFeedbackMessage)
                    .font(.caption)
                    .foregroundStyle(.secondary)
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

private struct TaskReminderOverrideSheet: View {
    let store: NikuStore
    let task: PlannerTaskItem
    @Environment(\.dismiss) private var dismiss

    @State private var isMuted: Bool
    @State private var useExactTime: Bool
    @State private var exactDate: Date
    @State private var customOffsets: [Int]

    private static let presetMinutes = [15, 30, 60, 120, 360, 1440, 2880, 10080]

    init(store: NikuStore, task: PlannerTaskItem) {
        self.store = store
        self.task = task
        let current = store.taskReminderOverride(for: task.id)
        _isMuted = State(initialValue: current.isMuted)
        _useExactTime = State(initialValue: current.exactReminderAt != nil)
        _exactDate = State(initialValue: current.exactReminderAt ?? task.dueDate.addingTimeInterval(-3600))
        _customOffsets = State(initialValue: current.customOffsetsMinutes ?? store.persistedState.notificationSettings.offsets(for: task.type))
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Toggle("Mute Reminders for This Activity", isOn: $isMuted)
                        .onChange(of: isMuted) { _, _ in
                            store.triggerHaptic(.selection)
                        }
                }

                if !isMuted {
                    Section {
                        Picker("Schedule Mode", selection: $useExactTime) {
                            Text("Lead-Time Offsets").tag(false)
                            Text("Exact Time").tag(true)
                        }
                        .pickerStyle(.segmented)
                        .onChange(of: useExactTime) { _, _ in
                            store.triggerHaptic(.selection)
                        }
                    }

                    if useExactTime {
                        Section("Exact Reminder Time") {
                            DatePicker("Remind At", selection: $exactDate, in: store.referenceDate...task.dueDate)
                        }
                    } else {
                        Section("Custom Lead-Time Offsets") {
                            ForEach(Self.presetMinutes, id: \.self) { mins in
                                let selected = customOffsets.contains(mins)
                                Button {
                                    if selected {
                                        customOffsets.removeAll { $0 == mins }
                                    } else {
                                        customOffsets.append(mins)
                                        customOffsets = Array(Set(customOffsets)).sorted(by: >)
                                    }
                                    store.triggerHaptic(.selection)
                                } label: {
                                    HStack {
                                        Text("\(ReminderEngine.formatOffsetLabel(mins)) before due")
                                            .foregroundStyle(.primary)
                                        Spacer()
                                        if selected {
                                            Image(systemName: "checkmark")
                                                .foregroundStyle(CourseColorToken.cobalt.textColor)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Section {
                        Button("Reset to Activity Type Default", role: .destructive) {
                            store.clearTaskReminderOverride(taskId: task.id)
                            store.triggerHaptic(.selection)
                            dismiss()
                        }
                    }
                }
            }
            .navigationTitle("Reminder Override")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        store.updateTaskReminderOverride(taskId: task.id) { override in
                            override.isMuted = isMuted
                            if isMuted {
                                override.customOffsetsMinutes = nil
                                override.exactReminderAt = nil
                            } else if useExactTime {
                                override.exactReminderAt = exactDate
                                override.customOffsetsMinutes = nil
                            } else {
                                override.exactReminderAt = nil
                                override.customOffsetsMinutes = Array(Set(customOffsets)).sorted(by: >)
                            }
                        }
                        store.triggerHaptic(.success)
                        dismiss()
                    }
                }
            }
        }
    }
}
#endif
