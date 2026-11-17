#if canImport(SwiftUI)
import SwiftUI

// MARK: - Course Announcements List View
// Valence API Compliance: GET /d2l/api/le/{version}/{orgUnitId}/news/

public struct CourseAnnouncementsListView: View {
    public let store: NikuStore
    public let courseId: String
    #if os(iOS)
    public let viewerManager: ViewerManager?
    #endif

    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var isRefreshing: Bool = false
    @State private var selectedCategory: CourseCategoryTab = .more

    #if os(iOS)
    public init(store: NikuStore, courseId: String, viewerManager: ViewerManager? = nil) {
        self.store = store
        self.courseId = courseId
        self.viewerManager = viewerManager
    }
    #else
    public init(store: NikuStore, courseId: String) {
        self.store = store
        self.courseId = courseId
    }
    #endif

    public var body: some View {
        let course = store.course(id: courseId)
        let announcements = store.announcements(forCourseId: courseId)
        let colorToken = store.courseColor(for: courseId)
        let isFavorite = store.isCourseFavorite(courseId)

        VStack(spacing: 0) {
            // Shared course header remains visible above category tabs
            if let course {
                CourseSharedHeader(
                    course: course,
                    accentToken: colorToken,
                    onBackToCourses: {
                        dismiss()
                    },
                    isFavorite: isFavorite,
                    onToggleFavorite: {
                        withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                            store.toggleCourseFavorite(courseId: course.id)
                        }
                    }
                )

                CourseCategoryBar(
                    selectedCategory: $selectedCategory,
                    accentToken: colorToken,
                    onSelect: { cat in
                        if cat != .more {
                            dismiss()
                        }
                    }
                )

                Divider()

                // Announcements Local Subscreen Header (Back to More)
                HStack(alignment: .center, spacing: 8) {
                    Button {
                        dismiss()
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "chevron.left")
                            Text("More")
                        }
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(colorToken.textColor)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Back to Course More")

                    Spacer()

                    Text("Announcements")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.primary)

                    Spacer()

                    HStack(spacing: 4) {
                        Image(systemName: "chevron.left")
                        Text("More")
                    }
                    .font(.subheadline)
                    .opacity(0)
                    .accessibilityHidden(true)
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 8)
                .background(NikuTheme.cardBackground)

                Divider()
            }

            List {
                if announcements.isEmpty {
                    Section {
                        VStack(spacing: 12) {
                            Image(systemName: "megaphone")
                                .font(.system(size: 40))
                                .foregroundStyle(.secondary)
                            Text("No Announcements")
                                .font(.headline)
                            Text("No news or announcements have been posted for \(course?.code ?? "this course") yet.")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                                .multilineTextAlignment(.center)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 32)
                    }
                } else {
                    Section {
                        ForEach(announcements) { announcement in
                            NavigationLink(value: AppRoute.announcementDetail(courseId: courseId, announcementId: announcement.id)) {
                                AnnouncementRowView(announcement: announcement, colorToken: colorToken)
                            }
                        }
                    } header: {
                        Text("Announcements (\(announcements.count))")
                    } footer: {
                        Text("Announcements are synchronized from Brightspace News feed (GET /d2l/api/le/{version}/\(courseId)/news/).")
                    }
                }
            }
            #if os(iOS)
            .listStyle(.insetGrouped)
            #endif
            .refreshable {
                isRefreshing = true
                await store.synchronize(force: true)
                isRefreshing = false
            }
        }
        .background(NikuTheme.groupedBackground)
        .navigationTitle(course?.code ?? "Announcements")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        .navigationBarBackButtonHidden(true)
        #endif
    }
}

// MARK: - Announcement Row View

public struct AnnouncementRowView: View {
    public let announcement: Announcement
    public let colorToken: CourseColorToken

    public init(announcement: Announcement, colorToken: CourseColorToken) {
        self.announcement = announcement
        self.colorToken = colorToken
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            // Header Row: Pinned badge, Title, Unread dot
            HStack(alignment: .top, spacing: 8) {
                if !announcement.isRead {
                    Circle()
                        .fill(Color.accentColor)
                        .frame(width: 8, height: 8)
                        .padding(.top, 6)
                        .accessibilityLabel("Unread announcement")
                }

                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 6) {
                        if announcement.isPinned {
                            Label("Pinned", systemImage: "pin.fill")
                                .font(.caption2.weight(.bold))
                                .foregroundStyle(colorToken.textColor)
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(colorToken.softBackgroundColor)
                                .clipShape(Capsule())
                        }

                        Text(announcement.title)
                            .font(.headline.weight(.semibold))
                            .foregroundStyle(.primary)
                            .lineLimit(2)
                    }

                    HStack(spacing: 6) {
                        Text(announcement.authorName)
                            .font(.caption.weight(.medium))
                            .foregroundStyle(.primary)

                        if let role = announcement.authorRole {
                            Text("•")
                                .font(.caption2)
                                .foregroundStyle(.tertiary)
                            Text(role)
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }

                        Text("•")
                            .font(.caption2)
                            .foregroundStyle(.tertiary)

                        Text(announcement.publishedAt.formatted(.dateTime.month().day().hour().minute()))
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                }

                Spacer()
            }

            // Body preview snippet
            Text(announcement.body)
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .lineLimit(2)

            // Attachment indicator pill
            if !announcement.attachments.isEmpty {
                HStack(spacing: 5) {
                    Image(systemName: "paperclip")
                        .font(.caption2)
                    Text("\(announcement.attachments.count) \(announcement.attachments.count == 1 ? "attachment" : "attachments")")
                        .font(.caption2.weight(.medium))
                }
                .padding(.horizontal, 8)
                .padding(.vertical, 3)
                .background(Color.secondary.opacity(0.12))
                .foregroundStyle(Color.primary)
                .clipShape(Capsule())
                .padding(.top, 2)
            }
        }
        .padding(.vertical, 4)
    }
}

// MARK: - Announcement Detail View

public struct AnnouncementDetailView: View {
    public let store: NikuStore
    public let courseId: String
    public let announcementId: String
    #if os(iOS)
    public let viewerManager: ViewerManager?
    #endif

    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var selectedCategory: CourseCategoryTab = .more

    #if os(iOS)
    public init(store: NikuStore, courseId: String, announcementId: String, viewerManager: ViewerManager? = nil) {
        self.store = store
        self.courseId = courseId
        self.announcementId = announcementId
        self.viewerManager = viewerManager
    }
    #else
    public init(store: NikuStore, courseId: String, announcementId: String) {
        self.store = store
        self.courseId = courseId
        self.announcementId = announcementId
    }
    #endif

    public var body: some View {
        let announcement = store.announcement(id: announcementId)
        let course = store.course(id: courseId)
        let colorToken = store.courseColor(for: courseId)
        let isFavorite = store.isCourseFavorite(courseId)

        VStack(spacing: 0) {
            // Shared course header remains visible above category tabs
            if let course {
                CourseSharedHeader(
                    course: course,
                    accentToken: colorToken,
                    onBackToCourses: {
                        dismiss()
                    },
                    isFavorite: isFavorite,
                    onToggleFavorite: {
                        withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                            store.toggleCourseFavorite(courseId: course.id)
                        }
                    }
                )

                CourseCategoryBar(
                    selectedCategory: $selectedCategory,
                    accentToken: colorToken,
                    onSelect: { cat in
                        dismiss()
                    }
                )

                Divider()

                // Announcement Local Subscreen Header (Back to Announcements list)
                HStack(alignment: .center, spacing: 8) {
                    Button {
                        dismiss()
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "chevron.left")
                            Text("Announcements")
                        }
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(colorToken.textColor)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Back to Announcements list")

                    Spacer()

                    Text("Announcement")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.primary)

                    Spacer()

                    HStack(spacing: 4) {
                        Image(systemName: "chevron.left")
                        Text("Announcements")
                    }
                    .font(.subheadline)
                    .opacity(0)
                    .accessibilityHidden(true)
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 8)
                .background(NikuTheme.cardBackground)

                Divider()
            }

            ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                if let announcement {
                    // Header card
                    VStack(alignment: .leading, spacing: 10) {
                        if announcement.isPinned {
                            Label("Pinned Announcement", systemImage: "pin.fill")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(colorToken.textColor)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(colorToken.softBackgroundColor)
                                .clipShape(Capsule())
                        }

                        Text(announcement.title)
                            .font(.title3.weight(.bold))
                            .foregroundStyle(.primary)

                        HStack(spacing: 8) {
                            Circle()
                                .fill(colorToken.color.opacity(0.2))
                                .frame(width: 36, height: 36)
                                .overlay(
                                    Text(String(announcement.authorName.prefix(1)))
                                        .font(.subheadline.weight(.bold))
                                        .foregroundStyle(colorToken.textColor)
                                )

                            VStack(alignment: .leading, spacing: 2) {
                                HStack(spacing: 6) {
                                    Text(announcement.authorName)
                                        .font(.subheadline.weight(.semibold))
                                    if let role = announcement.authorRole {
                                        Text(role)
                                            .font(.caption2.weight(.medium))
                                            .padding(.horizontal, 6)
                                            .padding(.vertical, 2)
                                            .background(Color.secondary.opacity(0.12))
                                            .clipShape(Capsule())
                                    }
                                }

                                Text(announcement.publishedAt.formatted(.dateTime.weekday().month().day().year().hour().minute()))
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                    .padding(16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .nikuCard(padding: 0)

                    // Formatted Content card
                    VStack(alignment: .leading, spacing: 12) {
                        Text("Message")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(.secondary)
                            .textCase(.uppercase)

                        if let html = announcement.bodyHtml, !html.isEmpty {
                            FormattedHtmlContentText(html: html, fallbackPlain: announcement.body)
                                .font(.body)
                                .lineSpacing(4)
                        } else {
                            Text(announcement.body)
                                .font(.body)
                                .lineSpacing(4)
                        }
                    }
                    .padding(16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .nikuCard(padding: 0)

                    // Attachments card
                    if !announcement.attachments.isEmpty {
                        VStack(alignment: .leading, spacing: 12) {
                            Text("Attached Files (\(announcement.attachments.count))")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(.secondary)
                                .textCase(.uppercase)

                            ForEach(announcement.attachments) { attachment in
                                #if os(iOS)
                                Button {
                                    if let viewerManager {
                                        viewerManager.openAnnouncementAttachment(
                                            attachment,
                                            course: course,
                                            color: colorToken
                                        )
                                    } else if let url = URL(string: attachment.url),
                                              let scheme = url.scheme?.lowercased(),
                                              scheme == "http" || scheme == "https" {
                                        UIApplication.shared.open(url)
                                    }
                                } label: {
                                    AnnouncementAttachmentRow(attachment: attachment, colorToken: colorToken)
                                }
                                .buttonStyle(.plain)
                                #else
                                AnnouncementAttachmentRow(attachment: attachment, colorToken: colorToken)
                                #endif
                            }
                        }
                        .padding(16)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .nikuCard(padding: 0)
                    }

                    // Brightspace Valence API footer
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Brightspace Valence API Compliance")
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(.secondary)
                        Text("Endpoint: GET /d2l/api/le/{version}/\(courseId)/news/\(announcement.id)")
                            .font(.caption2)
                            .foregroundStyle(.tertiary)
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 4)
                } else {
                    Text("Announcement not found.")
                        .foregroundStyle(.secondary)
                        .padding()
                }
            }
            .padding(16)
        }
        }
        .background(NikuTheme.groupedBackground)
        .navigationTitle(course?.code ?? "Announcement")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        .navigationBarBackButtonHidden(true)
        #endif
        .onAppear {
            store.markAnnouncementAsRead(id: announcementId)
        }
    }
}

// MARK: - Announcement Attachment Row

private struct AnnouncementAttachmentRow: View {
    let attachment: AnnouncementAttachment
    let colorToken: CourseColorToken

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: iconName(for: attachment))
                .font(.title2)
                .foregroundStyle(colorToken.textColor)
                .frame(width: 40, height: 40)
                .background(colorToken.color.opacity(0.12))
                .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))

            VStack(alignment: .leading, spacing: 2) {
                Text(attachment.name)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.primary)
                    .lineLimit(1)

                HStack(spacing: 6) {
                    Text(attachment.formattedSize)
                        .font(.caption2)
                        .foregroundStyle(.secondary)

                    Text("•")
                        .font(.caption2)
                        .foregroundStyle(.tertiary)

                    Text(attachment.kind.displayName)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }

            Spacer()

            Image(systemName: "arrow.up.right.square")
                .font(.body)
                .foregroundStyle(.secondary)
        }
        .padding(10)
        .background(Color(.secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }

    private func iconName(for attachment: AnnouncementAttachment) -> String {
        switch attachment.kind {
        case .pdf: return "doc.richtext.fill"
        case .video: return "play.rectangle.fill"
        case .document, .reading: return "doc.text.fill"
        case .webLink, .quizLink: return "globe"
        }
    }
}

// MARK: - Formatted HTML Content Text

private struct FormattedHtmlContentText: View {
    let html: String
    let fallbackPlain: String

    var body: some View {
        if let attributed = parseHtml(html) {
            Text(attributed)
        } else {
            Text(fallbackPlain)
        }
    }

    private func parseHtml(_ html: String) -> AttributedString? {
        guard let data = html.data(using: .utf8) else { return nil }
        #if os(iOS)
        if let nsAttr = try? NSAttributedString(
            data: data,
            options: [
                .documentType: NSAttributedString.DocumentType.html,
                .characterEncoding: String.Encoding.utf8.rawValue
            ],
            documentAttributes: nil
        ) {
            return AttributedString(nsAttr)
        }
        #endif
        return AttributedString(fallbackPlain)
    }
}
#endif
