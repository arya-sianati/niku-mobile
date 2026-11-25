#if canImport(SwiftUI)
import SwiftUI

// MARK: - Course Discussions Topic List View

public struct CourseDiscussionsListView: View {
    public let store: NikuStore
    public let courseId: String

    @Environment(\.dismiss) private var dismiss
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
        .toolbar {
            ToolbarItem(placement: .principal) {
                VStack(spacing: 1) {
                    Text("Discussions")
                        .font(.headline)
                        .foregroundStyle(.primary)
                    if let course {
                        Text(course.code)
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                }
            }
        }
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

    @Environment(\.dismiss) private var dismiss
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
                            if store.hasUserParticipated(inTopic: topicId) {
                                Text("Participated")
                                    .font(.caption2.weight(.bold))
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 3)
                                    .background(CourseColorToken.emerald.softBackgroundColor)
                                    .foregroundStyle(CourseColorToken.emerald.textColor)
                                    .clipShape(Capsule())
                            } else if topic.requiresPostFirst {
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
        .toolbar {
            ToolbarItem(placement: .principal) {
                VStack(spacing: 1) {
                    Text(topic?.title ?? "Discussion")
                        .font(.headline)
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                    if let course = store.course(id: courseId) {
                        Text(course.code)
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                }
            }

            ToolbarItem(placement: .primaryAction) {
                Menu {
                    let isCompleted = store.isDiscussionTaskCompleted(topicId: topicId)
                    Button {
                        withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                            store.toggleDiscussionTaskCompleted(topicId: topicId)
                        }
                    } label: {
                        Label(
                            isCompleted ? "Marked as Done" : "Mark as Done",
                            systemImage: isCompleted ? "checkmark.circle.fill" : "circle"
                        )
                    }
                } label: {
                    Image(systemName: "ellipsis")
                        .font(.body.weight(.medium))
                        .foregroundStyle(.primary)
                        .frame(width: 32, height: 32)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel("Discussion options")
            }
        }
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

public struct DiscussionAvatarView: View {
    public let name: String
    public let role: String
    public let colorToken: CourseColorToken
    public var size: CGFloat

    public init(name: String, role: String, colorToken: CourseColorToken, size: CGFloat = 32) {
        self.name = name
        self.role = role
        self.colorToken = colorToken
        self.size = size
    }

    private var initials: String {
        let cleanName = name
            .replacingOccurrences(of: "Prof. ", with: "")
            .replacingOccurrences(of: "Dr. ", with: "")
            .replacingOccurrences(of: "Mr. ", with: "")
            .replacingOccurrences(of: "Ms. ", with: "")
        let parts = cleanName.components(separatedBy: .whitespacesAndNewlines).filter { !$0.isEmpty }
        if parts.count >= 2 {
            let first = parts.first!.prefix(1)
            let last = parts.last!.prefix(1)
            return "\(first)\(last)".uppercased()
        } else if let first = parts.first, !first.isEmpty {
            return String(first.prefix(2)).uppercased()
        }
        return "U"
    }

    private var avatarFill: Color {
        let lower = role.lowercased()
        if lower.contains("instructor") {
            return CourseColorToken.indigo.softBackgroundColor
        } else if lower.contains("assistant") || lower.contains("ta") {
            return CourseColorToken.teal.softBackgroundColor
        } else {
            return colorToken.softBackgroundColor
        }
    }

    private var avatarText: Color {
        let lower = role.lowercased()
        if lower.contains("instructor") {
            return CourseColorToken.indigo.textColor
        } else if lower.contains("assistant") || lower.contains("ta") {
            return CourseColorToken.teal.textColor
        } else {
            return colorToken.textColor
        }
    }

    public var body: some View {
        ZStack {
            Circle()
                .fill(avatarFill)
            Text(initials)
                .font(.system(size: size * 0.42, weight: .bold))
                .foregroundStyle(avatarText)
        }
        .frame(width: size, height: size)
        .overlay(
            Circle()
                .strokeBorder(avatarText.opacity(0.25), lineWidth: 1)
        )
    }
}

public struct AdaptiveDiscussionBodyView: View {
    public let text: String
    public let font: Font
    @Environment(\.colorScheme) private var colorScheme

    public init(_ text: String, font: Font = .body) {
        self.text = text
        self.font = font
    }

    public var body: some View {
        if containsHtml(text), let attributed = parseHtml(text, isDark: colorScheme == .dark) {
            Text(attributed)
                .font(font)
                .foregroundStyle(.primary)
                .fixedSize(horizontal: false, vertical: true)
        } else {
            VStack(alignment: .leading, spacing: 4) {
                ForEach(Array(text.components(separatedBy: "\n").enumerated()), id: \.offset) { _, line in
                    let trimmed = line.trimmingCharacters(in: .whitespaces)
                    if trimmed.hasPrefix(">") {
                        HStack(spacing: 8) {
                            Rectangle()
                                .fill(Color.secondary.opacity(0.4))
                                .frame(width: 3)
                            Text(String(trimmed.dropFirst()).trimmingCharacters(in: .whitespaces))
                                .font(.callout.italic())
                                .foregroundStyle(.secondary)
                        }
                        .padding(.vertical, 2)
                    } else if !trimmed.isEmpty {
                        Text(line)
                            .font(font)
                            .foregroundStyle(.primary)
                            .fixedSize(horizontal: false, vertical: true)
                    } else {
                        Spacer().frame(height: 4)
                    }
                }
            }
        }
    }

    private func containsHtml(_ str: String) -> Bool {
        str.contains("<p>") || str.contains("<br") || str.contains("<div>") || str.contains("<b>") || str.contains("<i>") || str.contains("<span") || str.contains("</a>")
    }

    private func parseHtml(_ html: String, isDark: Bool) -> AttributedString? {
        let textColorHex = isDark ? "#E5E5EA" : "#1C1C1E"
        let linkColorHex = isDark ? "#60A5FA" : "#2563EB"
        let styled = """
        <style>
        body { font-family: -apple-system, system-ui; font-size: 15px; color: \(textColorHex); margin: 0; padding: 0; line-height: 1.4; }
        a { color: \(linkColorHex); text-decoration: underline; }
        p { margin: 0 0 8px 0; }
        </style>
        \(html)
        """
        guard let data = styled.data(using: .utf8) else { return nil }
        #if os(iOS)
        if let nsAttr = try? NSAttributedString(
            data: data,
            options: [
                .documentType: NSAttributedString.DocumentType.html,
                .characterEncoding: String.Encoding.utf8.rawValue
            ],
            documentAttributes: nil
        ) {
            let mutable = NSMutableAttributedString(attributedString: nsAttr)
            let fullRange = NSRange(location: 0, length: mutable.length)
            mutable.enumerateAttribute(.foregroundColor, in: fullRange) { value, range, _ in
                if let color = value as? UIColor {
                    var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
                    if color.getRed(&r, green: &g, blue: &b, alpha: &a) {
                        if (isDark && r < 0.25 && g < 0.25 && b < 0.25) || (!isDark && r > 0.85 && g > 0.85 && b > 0.85) {
                            mutable.addAttribute(.foregroundColor, value: isDark ? UIColor.white : UIColor.label, range: range)
                        }
                    }
                }
            }
            return AttributedString(mutable)
        }
        #endif
        return nil
    }
}

public struct DiscussionRoleBadge: View {
    public let role: String
    public let colorToken: CourseColorToken

    public init(role: String, colorToken: CourseColorToken) {
        self.role = role
        self.colorToken = colorToken
    }

    public var body: some View {
        let lower = role.lowercased()
        let isInstructor = lower.contains("instructor")
        let isTA = lower.contains("assistant") || lower.contains("ta")

        HStack(spacing: 3) {
            if isInstructor {
                Image(systemName: "graduationcap.fill")
                    .font(.system(size: 9))
            } else if isTA {
                Image(systemName: "person.badge.shield.checkmark.fill")
                    .font(.system(size: 9))
            }
            Text(role)
                .font(.system(size: 10, weight: .semibold))
        }
        .padding(.horizontal, 6)
        .padding(.vertical, 2)
        .background(
            isInstructor ? CourseColorToken.indigo.softBackgroundColor :
            isTA ? CourseColorToken.teal.softBackgroundColor :
            NikuTheme.subtleFill
        )
        .foregroundStyle(
            isInstructor ? CourseColorToken.indigo.textColor :
            isTA ? CourseColorToken.teal.textColor :
            Color.secondary
        )
        .clipShape(Capsule())
    }
}

private struct DiscussionAttachmentPills: View {
    let attachments: [String]
    let colorToken: CourseColorToken

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ForEach(attachments, id: \.self) { item in
                    HStack(spacing: 4) {
                        Image(systemName: "paperclip")
                            .font(.system(size: 10))
                            .foregroundStyle(colorToken.textColor)
                        Text(item)
                            .font(.caption2.weight(.medium))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                    }
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(NikuTheme.subtleFill)
                    .clipShape(Capsule())
                }
            }
        }
    }
}

public struct DiscussionThreadView: View {
    public let store: NikuStore
    public let courseId: String
    public let topicId: String
    public let threadId: String
    public let highlightedPostId: String?

    @Environment(\.dismiss) private var dismiss
    @State private var replyingToPost: DiscussionPost?
    @State private var replyText: String = ""
    @State private var collapsedPostIds: Set<String> = []
    @State private var showingDiscardConfirmation: Bool = false
    @FocusState private var isFieldFocused: Bool
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    public init(
        store: NikuStore,
        courseId: String,
        topicId: String,
        threadId: String,
        highlightedPostId: String? = nil
    ) {
        self.store = store
        self.courseId = courseId
        self.topicId = topicId
        self.threadId = threadId
        self.highlightedPostId = highlightedPostId
    }

    private var currentDraftKey: String {
        NikuStore.discussionDraftKey(
            courseId: courseId,
            topicId: topicId,
            threadId: threadId,
            replyTargetId: replyingToPost?.id
        )
    }

    public var body: some View {
        let topic = store.discussionTopic(id: topicId)
        let thread = store.discussionThread(topicId: topicId, threadId: threadId)
        let colorToken = store.courseColor(for: courseId)
        let isLocked = (topic?.isLocked ?? false) || (thread?.isLocked ?? false)

        ScrollViewReader { proxy in
            VStack(spacing: 0) {
                ScrollView {
                    VStack(alignment: .leading, spacing: 14) {
                        // Original Thread Starter Card
                        if let thread {
                            starterPostCard(thread: thread, colorToken: colorToken, isLocked: isLocked)
                                .id("starter-card")
                        }

                        // Replies Section
                        if let thread {
                            DiscussionRepliesSection(
                                threadId: thread.id,
                                starterPostId: thread.starterPost.id,
                                replies: thread.replies,
                                colorToken: colorToken,
                                isLocked: isLocked,
                                collapsedPostIds: collapsedPostIds,
                                onToggleCollapse: { postId in
                                    withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                        if collapsedPostIds.contains(postId) {
                                            collapsedPostIds.remove(postId)
                                        } else {
                                            collapsedPostIds.insert(postId)
                                        }
                                    }
                                },
                                onExpandAll: {
                                    withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                        collapsedPostIds.removeAll()
                                    }
                                },
                                onReply: { target in
                                    setReplyTarget(target)
                                }
                            )
                            .equatable()
                        }
                    }
                    .padding(.bottom, 20)
                }
                #if os(iOS)
                .scrollDismissesKeyboard(.interactively)
                #endif

                // Anchored Bottom Composing Bar
                if !isLocked {
                    composingBottomBar(colorToken: colorToken, proxy: proxy)
                } else {
                    HStack(spacing: 6) {
                        Image(systemName: "lock.fill")
                        Text("This thread is locked and cannot receive replies.")
                    }
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .padding(.vertical, 12)
                    .frame(maxWidth: .infinity)
                    .background(NikuTheme.cardBackground)
                }
            }
            .onAppear {
                if let highlightedPostId, let thread {
                    // Expand any collapsed ancestor chain containing the target post, then scroll to it
                    let replyById = Dictionary(uniqueKeysWithValues: thread.replies.map { ($0.id, $0) })
                    var cursorId: String? = highlightedPostId
                    var visited = Set<String>()
                    while let cid = cursorId, !visited.contains(cid) {
                        visited.insert(cid)
                        collapsedPostIds.remove(cid)
                        cursorId = replyById[cid]?.parentId
                    }
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.12) {
                        withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                            proxy.scrollTo(highlightedPostId, anchor: .center)
                        }
                    }
                }
            }
            .onChange(of: isFieldFocused) { _, focused in
                if focused {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) {
                        withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                            if let replyingTo = replyingToPost {
                                proxy.scrollTo(replyingTo.id, anchor: .bottom)
                            } else if let last = thread?.replies.last {
                                proxy.scrollTo(last.id, anchor: .bottom)
                            } else {
                                proxy.scrollTo("starter-card", anchor: .bottom)
                            }
                        }
                    }
                }
            }
        }
        .background(NikuTheme.groupedBackground)
        .navigationTitle("Thread")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
        .toolbar {
            ToolbarItem(placement: .principal) {
                VStack(spacing: 1) {
                    Text("Thread")
                        .font(.headline)
                        .foregroundStyle(.primary)
                    if let course = store.course(id: courseId) {
                        Text(course.code)
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                }
            }

            ToolbarItem(placement: .primaryAction) {
                Menu {
                    let isCompleted = store.isDiscussionTaskCompleted(topicId: topicId)
                    Button {
                        withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                            store.toggleDiscussionTaskCompleted(topicId: topicId)
                        }
                    } label: {
                        Label(
                            isCompleted ? "Marked as Done" : "Mark as Done",
                            systemImage: isCompleted ? "checkmark.circle.fill" : "circle"
                        )
                    }
                } label: {
                    Image(systemName: "ellipsis")
                        .font(.body.weight(.medium))
                        .foregroundStyle(.primary)
                        .frame(width: 32, height: 32)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel("Thread options")
            }
        }
        .onAppear {
            store.activeDiscussionThreadId = threadId
            if let saved = store.discussionDraft(forKey: currentDraftKey), !saved.isEmpty {
                replyText = saved
            } else if let draft = store.activeDiscussionDrafts.first(where: { $0.courseId == courseId && $0.topicId == topicId && $0.threadId == threadId }) {
                replyText = draft.text
                if let targetId = draft.replyTargetId {
                    if let targetPost = thread?.replies.first(where: { $0.id == targetId }) {
                        replyingToPost = targetPost
                    } else if thread?.starterPost.id == targetId {
                        replyingToPost = thread?.starterPost
                    }
                }
            } else if let legacy = store.discussionDraft(forKey: replyingToPost != nil ? "reply-\(threadId)-\(replyingToPost!.id)" : "reply-\(threadId)"), !legacy.isEmpty {
                replyText = legacy
            }
        }
        .onDisappear {
            if store.activeDiscussionThreadId == threadId {
                store.activeDiscussionThreadId = nil
            }
            store.flushPendingDrafts()
        }
        .alert("Discard Draft?", isPresented: $showingDiscardConfirmation) {
            Button("Discard Draft", role: .destructive) {
                store.clearDiscussionDraft(forKey: currentDraftKey)
                store.clearDiscussionDraft(forKey: "reply-\(threadId)")
                if let replyingTo = replyingToPost {
                    store.clearDiscussionDraft(forKey: "reply-\(threadId)-\(replyingTo.id)")
                }
                replyText = ""
                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                    setReplyTarget(nil)
                }
            }
            Button("Keep Draft", role: .cancel) {}
        } message: {
            Text("You have unsaved reply text. Discarding will clear your draft permanently.")
        }
    }

    private func starterPostCard(thread: DiscussionThread, colorToken: CourseColorToken, isLocked: Bool) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            // Header: Avatar, Name, Role badge, Timestamp, Status Icons
            HStack(alignment: .center, spacing: 10) {
                DiscussionAvatarView(
                    name: thread.starterPost.authorName,
                    role: thread.starterPost.authorRole,
                    colorToken: colorToken,
                    size: 34
                )

                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text(thread.starterPost.authorName)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.primary)

                        DiscussionRoleBadge(
                            role: thread.starterPost.authorRole,
                            colorToken: colorToken
                        )
                    }

                    Text(thread.starterPost.postedAt.formatted(.dateTime.month().day().hour().minute()))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }

                Spacer()

                if thread.isPinned {
                    Label("Pinned", systemImage: "pin.fill")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(colorToken.textColor)
                }

                if thread.isLocked {
                    Image(systemName: "lock.fill")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }

            // Complete thread title wrapped inside page content (multiline wrapping)
            Text(thread.title)
                .font(.headline.weight(.bold))
                .foregroundStyle(.primary)
                .fixedSize(horizontal: false, vertical: true)

            Divider()

            // Post body with adaptive dark/light mode rich formatting
            AdaptiveDiscussionBodyView(thread.starterPost.body, font: .body)

            // Attachments
            if !thread.starterPost.attachments.isEmpty {
                DiscussionAttachmentPills(attachments: thread.starterPost.attachments, colorToken: colorToken)
            }

            // Action
            if !isLocked {
                HStack {
                    Spacer()
                    Button {
                        setReplyTarget(nil)
                    } label: {
                        Label("Reply to Thread", systemImage: "arrowshape.turn.up.left.fill")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(colorToken.textColor)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Reply to Thread")
                }
                .padding(.top, 2)
            }
        }
        .padding(14)
        .nikuCard(padding: 0, cornerRadius: 12)
        .padding(.horizontal, 16)
        .padding(.top, 8)
    }

    private func setReplyTarget(_ target: DiscussionPost?) {
        store.saveDiscussionDraft(forKey: currentDraftKey, draft: replyText)
        store.flushPendingDrafts()

        replyingToPost = target

        let newKey = currentDraftKey
        if let saved = store.discussionDraft(forKey: newKey), !saved.isEmpty {
            replyText = saved
        } else if let target, let legacy = store.discussionDraft(forKey: "reply-\(threadId)-\(target.id)"), !legacy.isEmpty {
            replyText = legacy
        } else if target == nil, let legacy = store.discussionDraft(forKey: "reply-\(threadId)"), !legacy.isEmpty {
            replyText = legacy
        } else {
            // Keep typing if no previous draft for this target
        }

        DispatchQueue.main.async {
            isFieldFocused = true
        }
    }

    private func composingBottomBar(colorToken: CourseColorToken, proxy: ScrollViewProxy) -> some View {
        VStack(spacing: 0) {
            if let replyingTo = replyingToPost {
                HStack(spacing: 8) {
                    Image(systemName: "arrowshape.turn.up.left.fill")
                        .font(.caption2)
                        .foregroundStyle(colorToken.textColor)

                    VStack(alignment: .leading, spacing: 1) {
                        Text("Replying to \(replyingTo.authorName)")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.primary)
                        Text(replyingTo.body)
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }

                    Spacer()

                    Button {
                        if replyText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                            withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                setReplyTarget(nil)
                            }
                        } else {
                            showingDiscardConfirmation = true
                        }
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.body)
                            .foregroundStyle(.secondary)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Cancel reply to \(replyingTo.authorName)")
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .background(colorToken.softBackgroundColor)
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }

            Divider()

            HStack(alignment: .bottom, spacing: 10) {
                TextField(
                    replyingToPost != nil ? "Write a reply to \(replyingToPost!.authorName)…" : "Write a reply to thread…",
                    text: $replyText,
                    axis: .vertical
                )
                .foregroundStyle(.primary)
                .lineLimit(1...5)
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(Color(.secondarySystemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                .focused($isFieldFocused)
                .onChange(of: replyText) { _, newValue in
                    store.saveDiscussionDraft(forKey: currentDraftKey, draft: newValue)
                }

                if !replyText.isEmpty {
                    Button {
                        showingDiscardConfirmation = true
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.system(size: 20))
                            .foregroundStyle(.secondary)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Discard draft")
                    .padding(.bottom, 6)
                }

                Button {
                    submitReply(proxy: proxy)
                } label: {
                    Image(systemName: "arrow.up.circle.fill")
                        .font(.system(size: 32))
                        .foregroundStyle(replyText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? Color.secondary.opacity(0.4) : colorToken.color)
                }
                .buttonStyle(.plain)
                .disabled(replyText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                .accessibilityLabel("Send reply")
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .background(NikuTheme.cardBackground)
        }
        .background(NikuTheme.cardBackground)
        .overlay(
            Rectangle()
                .frame(height: 0.5)
                .foregroundStyle(Color.primary.opacity(0.12)),
            alignment: .top
        )
    }

    private func submitReply(proxy: ScrollViewProxy) {
        let trimmed = replyText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }

        let targetId = replyingToPost?.id
        let targetAuthor = replyingToPost?.authorName

        #if DEBUG
        print("[NikuDiscussion] submitReply: topic=\(topicId) thread=\(threadId) parentPostId=\(targetId ?? "root") author=\(targetAuthor ?? "nil") len=\(trimmed.count)")
        #endif

        let newPost = store.addThreadReply(
            topicId: topicId,
            threadId: threadId,
            parentPostId: targetId,
            replyingToAuthor: targetAuthor,
            body: trimmed
        )

        // Clear all drafts for this target and thread
        store.clearDiscussionDraft(forKey: currentDraftKey)
        store.clearDiscussionDraft(forKey: NikuStore.discussionDraftKey(courseId: courseId, topicId: topicId, threadId: threadId, replyTargetId: nil))
        if let targetId {
            store.clearDiscussionDraft(forKey: NikuStore.discussionDraftKey(courseId: courseId, topicId: topicId, threadId: threadId, replyTargetId: targetId))
            store.clearDiscussionDraft(forKey: "reply-\(threadId)-\(targetId)")
            collapsedPostIds.remove(targetId)
        }
        store.clearDiscussionDraft(forKey: "reply-\(threadId)")

        replyText = ""
        replyingToPost = nil
        isFieldFocused = false

        DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
            withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                proxy.scrollTo(newPost.id, anchor: .bottom)
            }
        }
    }

    private func buildNestedReplyTree(
        from replies: [DiscussionPost],
        rootId: String,
        collapsedIds: Set<String>
    ) -> [DiscussionReplyNode] {
        DiscussionTreeBuilder.buildReplyTree(from: replies, rootId: rootId, collapsedIds: collapsedIds)
    }
}

private struct DiscussionReplyRow: View {
    let post: DiscussionPost
    let depth: Int
    let colorToken: CourseColorToken
    let hasChildren: Bool
    let totalDescendants: Int
    let isCollapsed: Bool
    let isLocked: Bool
    let onToggleCollapse: () -> Void
    let onReply: () -> Void

    var body: some View {
        HStack(alignment: .top, spacing: 0) {
            // Visual indentation: 14pt per level, max depth 3 with subtle guide line
            if depth > 0 {
                HStack(spacing: 0) {
                    ForEach(0..<depth, id: \.self) { _ in
                        Rectangle()
                            .fill(Color.secondary.opacity(0.25))
                            .frame(width: 1.5)
                            .padding(.vertical, 4)
                            .frame(width: 14, alignment: .leading)
                    }
                }
                .frame(width: CGFloat(depth * 14))
                .padding(.trailing, 4)
            }

            VStack(alignment: .leading, spacing: 8) {
                // Header: Avatar, Name & Role, Timestamp
                HStack(alignment: .center, spacing: 8) {
                    DiscussionAvatarView(
                        name: post.authorName,
                        role: post.authorRole,
                        colorToken: colorToken,
                        size: 26
                    )

                    VStack(alignment: .leading, spacing: 1) {
                        HStack(spacing: 5) {
                            Text(post.authorName)
                                .font(.caption.weight(.bold))
                                .foregroundStyle(.primary)

                            DiscussionRoleBadge(
                                role: post.authorRole,
                                colorToken: colorToken
                            )
                        }

                        if let replyingTo = post.replyingToAuthor {
                            Text("replied to \(replyingTo)")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                    }

                    Spacer()

                    Text(post.postedAt.formatted(.dateTime.month().day().hour().minute()))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }

                // Body with adaptive rich styling
                AdaptiveDiscussionBodyView(post.body, font: .subheadline)

                // Attachments
                if !post.attachments.isEmpty {
                    DiscussionAttachmentPills(attachments: post.attachments, colorToken: colorToken)
                }

                // Footer controls: Collapsible toggle + Reply button
                HStack(alignment: .center) {
                    if hasChildren {
                        Button(action: onToggleCollapse) {
                            HStack(spacing: 4) {
                                Image(systemName: isCollapsed ? "chevron.right" : "chevron.down")
                                    .font(.system(size: 8, weight: .bold))
                                Text(isCollapsed ? "\(totalDescendants) \(totalDescendants == 1 ? "reply" : "replies") hidden" : "Collapse branch")
                                    .font(.caption2.weight(.medium))
                            }
                            .foregroundStyle(.secondary)
                            .padding(.horizontal, 7)
                            .padding(.vertical, 3)
                            .background(NikuTheme.subtleFill)
                            .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(isCollapsed ? "Expand \(totalDescendants) replies" : "Collapse replies branch")
                    }

                    Spacer()

                    if !isLocked {
                        Button(action: onReply) {
                            Label("Reply", systemImage: "arrowshape.turn.up.left")
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(colorToken.textColor)
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("Reply to \(post.authorName)")
                    }
                }
                .padding(.top, 2)
            }
            .padding(10)
            .nikuCard(padding: 0, cornerRadius: 10)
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
                        store.flushPendingDrafts()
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
            .onDisappear {
                store.flushPendingDrafts()
            }
        }
    }

    private func saveDraft() {
        store.saveDiscussionDraft(forKey: draftKey, draft: bodyText)
    }
}

// MARK: - Memoized Discussion Replies Section

private struct DiscussionRepliesSection: View, Equatable {
    let threadId: String
    let starterPostId: String
    let replies: [DiscussionPost]
    let colorToken: CourseColorToken
    let isLocked: Bool
    let collapsedPostIds: Set<String>
    let onToggleCollapse: (String) -> Void
    let onExpandAll: () -> Void
    let onReply: (DiscussionPost) -> Void

    nonisolated static func == (lhs: DiscussionRepliesSection, rhs: DiscussionRepliesSection) -> Bool {
        lhs.threadId == rhs.threadId &&
        lhs.starterPostId == rhs.starterPostId &&
        lhs.isLocked == rhs.isLocked &&
        lhs.colorToken == rhs.colorToken &&
        lhs.collapsedPostIds == rhs.collapsedPostIds &&
        lhs.replies == rhs.replies
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Replies (\(replies.count))")
                    .font(.headline)
                    .foregroundStyle(.secondary)
                Spacer()

                if !collapsedPostIds.isEmpty {
                    Button {
                        onExpandAll()
                    } label: {
                        Text("Expand All")
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(colorToken.textColor)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 4)

            if replies.isEmpty {
                Text("No replies yet. Be the first to reply!")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .nikuCard(padding: 14, cornerRadius: 12)
                    .padding(.horizontal, 16)
            } else {
                let orderedReplies = DiscussionTreeBuilder.buildReplyTree(
                    from: replies,
                    rootId: starterPostId,
                    threadId: threadId,
                    collapsedIds: collapsedPostIds
                )
                LazyVStack(spacing: 8) {
                    ForEach(orderedReplies) { node in
                        let isCollapsed = collapsedPostIds.contains(node.post.id)

                        DiscussionReplyRow(
                            post: node.post,
                            depth: node.depth,
                            colorToken: colorToken,
                            hasChildren: node.childCount > 0,
                            totalDescendants: node.totalDescendants,
                            isCollapsed: isCollapsed,
                            isLocked: isLocked,
                            onToggleCollapse: {
                                onToggleCollapse(node.post.id)
                            },
                            onReply: {
                                onReply(node.post)
                            }
                        )
                        .id(node.post.id)
                    }
                }
                .padding(.horizontal, 16)
            }
        }
    }
}
#endif
