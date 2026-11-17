#if canImport(SwiftUI)
import SwiftUI

// MARK: - Course Discussions Topic List View

public struct CourseDiscussionsListView: View {
    public let store: NikuStore
    public let courseId: String

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    public init(store: NikuStore, courseId: String) {
        self.store = store
        self.courseId = courseId
    }

    public var body: some View {
        let topics = store.discussionTopics(forCourseId: courseId)
        let course = store.course(id: courseId)
        let colorToken = store.courseColor(for: courseId)

        List {
            Section {
                if topics.isEmpty {
                    Text("No discussion topics found for this course.")
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(topics) { topic in
                        NavigationLink(value: AppRoute.discussionTopic(courseId: courseId, topicId: topic.id)) {
                            DiscussionTopicRow(topic: topic, colorToken: colorToken, hasPosted: store.hasUserPosted(inTopic: topic.id))
                        }
                    }
                }
            } header: {
                Text("Discussion Topics (\(topics.count))")
            } footer: {
                if let course {
                    Text("Participate in class discussions for \(course.code). Posts are visible to all enrolled students and instructors.")
                }
            }
        }
        #if os(iOS)
        .listStyle(.insetGrouped)
        #endif
        .navigationTitle("Discussions")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
    }
}

private struct DiscussionTopicRow: View {
    let topic: DiscussionTopic
    let colorToken: CourseColorToken
    let hasPosted: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .center, spacing: 8) {
                Text(topic.title)
                    .font(.headline.weight(.semibold))
                    .foregroundStyle(.primary)
                    .lineLimit(2)

                Spacer()

                HStack(spacing: 4) {
                    Image(systemName: "bubble.left.and.bubble.right.fill")
                        .font(.caption2)
                    Text("\(topic.totalThreadCount)")
                        .font(.caption2.weight(.bold))
                }
                .padding(.horizontal, 7)
                .padding(.vertical, 3)
                .background(colorToken.color.opacity(0.12))
                .foregroundStyle(colorToken.textColor)
                .clipShape(Capsule())
            }

            Text(topic.prompt)
                .font(.caption)
                .foregroundStyle(.secondary)
                .lineLimit(2)

            HStack(spacing: 8) {
                if topic.requiresPostFirst {
                    Label(
                        hasPosted ? "Post-First Completed" : "Must Post First",
                        systemImage: hasPosted ? "checkmark.circle.fill" : "lock.fill"
                    )
                    .font(.caption2.weight(.medium))
                    .foregroundStyle(hasPosted ? CourseColorToken.emerald.textColor : CourseColorToken.amber.textColor)
                }

                if topic.isLocked || topic.isReadOnly {
                    Label("Locked", systemImage: "lock")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }

                if topic.isModerated {
                    Label("Moderated", systemImage: "shield.fill")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }

                if let dueDate = topic.dueDate {
                    Spacer()
                    Text("Due \(dueDate.formatted(.dateTime.month().day()))")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .padding(.vertical, 4)
    }
}

// MARK: - Topic Detail (Thread List & Post-First State)

public struct DiscussionTopicView: View {
    public let store: NikuStore
    public let courseId: String
    public let topicId: String

    @State private var showingNewThreadSheet = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    public init(store: NikuStore, courseId: String, topicId: String) {
        self.store = store
        self.courseId = courseId
        self.topicId = topicId
    }

    public var body: some View {
        let topic = store.discussionTopic(id: topicId)
        let colorToken = store.courseColor(for: courseId)
        let hasPosted = store.hasUserPosted(inTopic: topicId)
        let isPostFirstGated = (topic?.requiresPostFirst ?? false) && !hasPosted

        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                // Topic Prompt & Info Header Card
                if let topic {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack(alignment: .top) {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(topic.title)
                                    .font(.title3.weight(.bold))
                                    .foregroundStyle(.primary)

                                if let due = topic.dueDate {
                                    Text("Due \(due.formatted(.dateTime.month().day().hour().minute()))")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                            }
                            Spacer()
                            if topic.requiresPostFirst {
                                Text("Post-First")
                                    .font(.caption2.weight(.bold))
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 3)
                                    .background(hasPosted ? CourseColorToken.emerald.softBackgroundColor : CourseColorToken.amber.softBackgroundColor)
                                    .foregroundStyle(hasPosted ? CourseColorToken.emerald.textColor : CourseColorToken.amber.textColor)
                                    .clipShape(Capsule())
                            }
                        }

                        Text(topic.prompt)
                            .font(.subheadline)
                            .foregroundStyle(.primary.opacity(0.9))

                        if topic.isLocked {
                            HStack(spacing: 4) {
                                Image(systemName: "lock.fill")
                                Text("This topic is locked. No new threads or replies can be posted.")
                            }
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        }
                    }
                    .padding(14)
                    .nikuCard(padding: 0)
                    .padding(.horizontal, 16)
                    .padding(.top, 8)
                }

                // Brightspace Post-First Callout Banner
                if isPostFirstGated {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack(spacing: 8) {
                            Image(systemName: "eye.slash.fill")
                                .font(.title3)
                                .foregroundStyle(CourseColorToken.amber.textColor)
                            Text("Must Post First")
                                .font(.headline.weight(.semibold))
                                .foregroundStyle(.primary)
                        }

                        Text("You must start a thread before you can read and reply to other threads in this discussion topic.")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)

                        Button {
                            showingNewThreadSheet = true
                        } label: {
                            HStack {
                                Image(systemName: "square.and.pencil")
                                Text("Start Your Thread")
                            }
                            .font(.subheadline.weight(.semibold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(colorToken.color)
                            .foregroundStyle(.white)
                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(14)
                    .background(CourseColorToken.amber.softBackgroundColor)
                    .overlay(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .strokeBorder(CourseColorToken.amber.color.opacity(0.3), lineWidth: 1)
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .padding(.horizontal, 16)
                }

                // Threads Header & Action
                HStack {
                    Text("Threads (\(topic?.threads.count ?? 0))")
                        .font(.headline)
                        .foregroundStyle(.secondary)
                    Spacer()

                    if !(topic?.isLocked ?? false) {
                        Button {
                            showingNewThreadSheet = true
                        } label: {
                            Label("New Thread", systemImage: "plus")
                                .font(.caption.weight(.semibold))
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .background(colorToken.color.opacity(0.12))
                                .foregroundStyle(colorToken.textColor)
                                .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("Start a new discussion thread")
                    }
                }
                .padding(.horizontal, 16)

                // List of Threads
                if let topic {
                    let visibleThreads = isPostFirstGated
                        ? topic.threads.filter { $0.starterPost.authorName == store.config.studentProfile.fullName }
                        : topic.threads

                    if visibleThreads.isEmpty && !isPostFirstGated {
                        Text("No threads in this topic yet. Be the first to start a conversation!")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .nikuCard(padding: 14)
                            .padding(.horizontal, 16)
                    } else {
                        LazyVStack(spacing: 10) {
                            ForEach(visibleThreads) { thread in
                                NavigationLink(value: AppRoute.discussionThread(courseId: courseId, topicId: topic.id, threadId: thread.id)) {
                                    DiscussionThreadRow(thread: thread, colorToken: colorToken)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.horizontal, 16)
                    }
                }
            }
            .padding(.bottom, 24)
        }
        .background(NikuTheme.groupedBackground)
        .navigationTitle(topic?.title ?? "Discussion")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .sheet(isPresented: $showingNewThreadSheet) {
            if let topic {
                NewDiscussionThreadSheet(store: store, topic: topic)
            }
        }
    }
}

private struct DiscussionThreadRow: View {
    let thread: DiscussionThread
    let colorToken: CourseColorToken

    var body: some View {
        HStack(spacing: 12) {
            RoundedRectangle(cornerRadius: 3, style: .continuous)
                .fill(thread.isPinned ? colorToken.color : Color.secondary.opacity(0.4))
                .frame(width: 4, height: 44)
                .accessibilityHidden(true)

            VStack(alignment: .leading, spacing: 4) {
                HStack(alignment: .center, spacing: 6) {
                    if thread.isPinned {
                        Image(systemName: "pin.fill")
                            .font(.caption2)
                            .foregroundStyle(colorToken.textColor)
                    }

                    Text(thread.title)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)

                    Spacer(minLength: 4)

                    HStack(spacing: 3) {
                        Image(systemName: "bubble.right.fill")
                            .font(.caption2)
                        Text("\(thread.replyCount)")
                            .font(.caption2.weight(.bold))
                    }
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                }

                Text(thread.starterPost.body)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(2)

                HStack(spacing: 6) {
                    Text(thread.starterPost.authorName)
                        .font(.caption2.weight(.medium))
                        .foregroundStyle(colorToken.textColor)

                    Text("•")
                        .font(.caption2)
                        .foregroundStyle(.tertiary)

                    Text(thread.starterPost.authorRole)
                        .font(.caption2)
                        .foregroundStyle(.secondary)

                    Spacer()

                    Text(thread.starterPost.postedAt.formatted(.dateTime.month().day().hour().minute()))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .nikuCard(padding: 12)
        .contentShape(Rectangle())
    }
}

// MARK: - Individual Thread View (Nested Replies & Indentation)

public struct DiscussionThreadView: View {
    public let store: NikuStore
    public let courseId: String
    public let topicId: String
    public let threadId: String

    @State private var replyingToPost: DiscussionPost?
    @State private var replyText: String = ""
    @FocusState private var isFieldFocused: Bool

    public init(store: NikuStore, courseId: String, topicId: String, threadId: String) {
        self.store = store
        self.courseId = courseId
        self.topicId = topicId
        self.threadId = threadId
    }

    private var draftKey: String {
        "reply-\(threadId)"
    }

    public var body: some View {
        let topic = store.discussionTopic(id: topicId)
        let thread = store.discussionThread(topicId: topicId, threadId: threadId)
        let colorToken = store.courseColor(for: courseId)
        let isLocked = (topic?.isLocked ?? false) || (thread?.isLocked ?? false)

        VStack(spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    // Original Thread Starter Card
                    if let thread {
                        VStack(alignment: .leading, spacing: 8) {
                            HStack(alignment: .center, spacing: 8) {
                                if thread.isPinned {
                                    Label("Pinned", systemImage: "pin.fill")
                                        .font(.caption2.weight(.bold))
                                        .foregroundStyle(colorToken.textColor)
                                }

                                Text(thread.title)
                                    .font(.headline.weight(.bold))
                                    .foregroundStyle(.primary)

                                Spacer()

                                if thread.isLocked {
                                    Image(systemName: "lock.fill")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                            }

                            // Author info row
                            HStack(spacing: 6) {
                                Text(thread.starterPost.authorName)
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(colorToken.textColor)

                                Text(thread.starterPost.authorRole)
                                    .font(.caption2)
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(colorToken.softBackgroundColor)
                                    .foregroundStyle(colorToken.textColor)
                                    .clipShape(Capsule())

                                Spacer()

                                Text(thread.starterPost.postedAt.formatted(.dateTime.month().day().hour().minute()))
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }

                            Divider()

                            Text(thread.starterPost.body)
                                .font(.body)
                                .foregroundStyle(.primary)

                            // Reply to root post button
                            if !isLocked {
                                HStack {
                                    Spacer()
                                    Button {
                                        replyingToPost = thread.starterPost
                                        isFieldFocused = true
                                    } label: {
                                        Label("Reply to Thread", systemImage: "arrowshape.turn.up.left.fill")
                                            .font(.caption.weight(.semibold))
                                            .foregroundStyle(colorToken.textColor)
                                    }
                                    .buttonStyle(.plain)
                                }
                                .padding(.top, 4)
                            }
                        }
                        .padding(14)
                        .nikuCard(padding: 0)
                        .padding(.horizontal, 16)
                        .padding(.top, 8)
                    }

                    // Replies Section
                    if let thread {
                        HStack {
                            Text("Replies (\(thread.replies.count))")
                                .font(.headline)
                                .foregroundStyle(.secondary)
                            Spacer()
                        }
                        .padding(.horizontal, 16)
                        .padding(.top, 4)

                        if thread.replies.isEmpty {
                            Text("No replies yet. Be the first to reply!")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .nikuCard(padding: 14)
                                .padding(.horizontal, 16)
                        } else {
                            let orderedReplies = buildNestedReplyTree(from: thread.replies, rootId: thread.starterPost.id)
                            LazyVStack(spacing: 8) {
                                ForEach(orderedReplies, id: \.post.id) { node in
                                    DiscussionReplyRow(
                                        post: node.post,
                                        depth: node.depth,
                                        colorToken: colorToken,
                                        onReply: {
                                            replyingToPost = node.post
                                            isFieldFocused = true
                                        }
                                    )
                                }
                            }
                            .padding(.horizontal, 16)
                        }
                    }
                }
                .padding(.bottom, 20)
            }

            // Anchored Bottom Composing Bar
            if !isLocked {
                composingBottomBar(colorToken: colorToken)
            } else {
                HStack(spacing: 6) {
                    Image(systemName: "lock.fill")
                    Text("This thread is locked and cannot receive replies.")
                }
                .font(.caption)
                .foregroundStyle(.secondary)
                .padding(.vertical, 12)
                .frame(maxWidth: .infinity)
                .background(.bar)
            }
        }
        .background(NikuTheme.groupedBackground)
        .navigationTitle(thread?.title ?? "Thread")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .onAppear {
            if let saved = store.discussionDraft(forKey: draftKey) {
                replyText = saved
            }
        }
    }

    private func composingBottomBar(colorToken: CourseColorToken) -> some View {
        VStack(spacing: 6) {
            if let replyingTo = replyingToPost {
                HStack(spacing: 6) {
                    Image(systemName: "arrowshape.turn.up.left.fill")
                        .font(.caption2)
                        .foregroundStyle(colorToken.textColor)
                    Text("Replying to \(replyingTo.authorName)")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                    Spacer()
                    Button {
                        replyingToPost = nil
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 16)
                .padding(.top, 4)
            }

            HStack(spacing: 10) {
                TextField(
                    replyingToPost != nil ? "Write a reply to \(replyingToPost!.authorName)…" : "Write a reply to thread…",
                    text: $replyText,
                    axis: .vertical
                )
                .lineLimit(1...4)
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(Color(.secondarySystemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                .focused($isFieldFocused)
                .onChange(of: replyText) { _, newValue in
                    store.saveDiscussionDraft(forKey: draftKey, draft: newValue)
                }

                Button {
                    submitReply()
                } label: {
                    Image(systemName: "arrow.up.circle.fill")
                        .font(.system(size: 30))
                        .foregroundStyle(replyText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? Color.secondary.opacity(0.4) : colorToken.color)
                }
                .buttonStyle(.plain)
                .disabled(replyText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                .accessibilityLabel("Send reply")
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 6)
        }
        .background(.bar)
    }

    private func submitReply() {
        let trimmed = replyText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }

        _ = store.addThreadReply(
            topicId: topicId,
            threadId: threadId,
            parentPostId: replyingToPost?.id,
            replyingToAuthor: replyingToPost?.authorName,
            body: trimmed
        )

        replyText = ""
        replyingToPost = nil
        isFieldFocused = false
        store.clearDiscussionDraft(forKey: draftKey)
    }

    /// Tree structure representing nested replies with visual depth capped at sensible max depth (3)
    private struct ReplyNode {
        let post: DiscussionPost
        let depth: Int
    }

    private func buildNestedReplyTree(from replies: [DiscussionPost], rootId: String) -> [ReplyNode] {
        var result: [ReplyNode] = []
        let childrenByParent = Dictionary(grouping: replies) { $0.parentId ?? rootId }

        func traverse(parentId: String, depth: Int) {
            guard let children = childrenByParent[parentId] else { return }
            for child in children {
                // Max sensible visual depth capped at 3
                let clampedDepth = min(3, depth)
                result.append(ReplyNode(post: child, depth: clampedDepth))
                traverse(parentId: child.id, depth: depth + 1)
            }
        }

        // Traverse root direct replies first
        traverse(parentId: rootId, depth: 0)

        // Add any remaining replies that were not linked to known tree root
        let traversedIds = Set(result.map { $0.post.id })
        for orphan in replies where !traversedIds.contains(orphan.id) {
            result.append(ReplyNode(post: orphan, depth: 0))
        }

        return result
    }
}

private struct DiscussionReplyRow: View {
    let post: DiscussionPost
    let depth: Int
    let colorToken: CourseColorToken
    let onReply: () -> Void

    var body: some View {
        HStack(alignment: .top, spacing: 0) {
            // Visual indentation: 16pt per level, max depth 3
            if depth > 0 {
                HStack(spacing: 6) {
                    ForEach(0..<depth, id: \.self) { _ in
                        Rectangle()
                            .fill(Color.secondary.opacity(0.2))
                            .frame(width: 2)
                            .padding(.vertical, 4)
                    }
                }
                .frame(width: CGFloat(depth * 14))
                .padding(.trailing, 6)
            }

            VStack(alignment: .leading, spacing: 5) {
                HStack(spacing: 6) {
                    Text(post.authorName)
                        .font(.caption.weight(.bold))
                        .foregroundStyle(.primary)

                    Text(post.authorRole)
                        .font(.caption2)
                        .padding(.horizontal, 5)
                        .padding(.vertical, 1)
                        .background(colorToken.softBackgroundColor)
                        .foregroundStyle(colorToken.textColor)
                        .clipShape(Capsule())

                    if let replyingTo = post.replyingToAuthor {
                        Text("replied to \(replyingTo)")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }

                    Spacer()

                    Text(post.postedAt.formatted(.dateTime.month().day().hour().minute()))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }

                Text(post.body)
                    .font(.subheadline)
                    .foregroundStyle(.primary)

                HStack {
                    Spacer()
                    Button(action: onReply) {
                        Label("Reply", systemImage: "arrowshape.turn.up.left")
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(colorToken.textColor)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Reply to \(post.authorName)")
                }
            }
            .padding(10)
            .nikuCard(padding: 0)
        }
    }
}

// MARK: - New Thread Sheet

public struct NewDiscussionThreadSheet: View {
    public let store: NikuStore
    public let topic: DiscussionTopic

    @Environment(\.dismiss) private var dismiss
    @State private var title: String = ""
    @State private var bodyText: String = ""

    public init(store: NikuStore, topic: DiscussionTopic) {
        self.store = store
        self.topic = topic
    }

    private var draftKey: String {
        "new-thread-\(topic.id)"
    }

    public var body: some View {
        NavigationStack {
            Form {
                Section("Topic") {
                    Text(topic.title)
                        .font(.subheadline.weight(.semibold))
                    Text(topic.prompt)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }

                Section("Thread Details") {
                    TextField("Thread Subject / Title", text: $title)
                        .font(.body.weight(.medium))
                        .onChange(of: title) { _, _ in
                            saveDraft()
                        }

                    TextEditor(text: $bodyText)
                        .frame(minHeight: 140)
                        .onChange(of: bodyText) { _, _ in
                            saveDraft()
                        }
                }
            }
            .navigationTitle("New Thread")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        dismiss()
                    }
                }

                ToolbarItem(placement: .confirmationAction) {
                    Button("Post") {
                        _ = store.addDiscussionThread(
                            topicId: topic.id,
                            title: title,
                            body: bodyText
                        )
                        store.clearDiscussionDraft(forKey: draftKey)
                        dismiss()
                    }
                    .font(.body.weight(.semibold))
                    .disabled(title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || bodyText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
            .onAppear {
                if let saved = store.discussionDraft(forKey: draftKey) {
                    bodyText = saved
                }
            }
        }
    }

    private func saveDraft() {
        store.saveDiscussionDraft(forKey: draftKey, draft: bodyText)
    }
}
#endif
