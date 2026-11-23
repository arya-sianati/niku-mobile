#if canImport(SwiftUI)
import SwiftUI

public struct UpdatesView: View {
    public let store: NikuStore
    @Binding public var path: NavigationPath

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var expandedGroupKeys: Set<String> = []

    public init(store: NikuStore, path: Binding<NavigationPath>) {
        self.store = store
        self._path = path
    }

    public var body: some View {
        let filterBinding = Binding<UpdatesFilter>(
            get: { store.updatesFilter },
            set: { newValue in
                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                    store.setUpdatesFilter(newValue)
                }
            }
        )
        let groups = store.notificationGroups

        Group {
            if groups.isEmpty {
                ScrollView {
                    VStack(spacing: 12) {
                        Image(systemName: "bell.slash")
                            .font(.largeTitle)
                            .foregroundStyle(.secondary)
                        Text(store.updatesFilter == .unread ? "No Unread Updates" : "No Updates")
                            .font(.headline)
                        Text(store.updatesFilter == .unread
                             ? "Switch to All to review previously opened notifications."
                             : "Course announcements, grades, and content changes will appear here.")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                        if store.updatesFilter == .unread {
                            Button("View All Updates") {
                                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                    store.setUpdatesFilter(.all)
                                }
                            }
                            .buttonStyle(.borderedProminent)
                            .padding(.top, 4)
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding(24)
                    .padding(.top, 36)
                }
                .refreshable {
                    await store.synchronize(force: true)
                }
            } else {
                List {
                    ForEach(groups) { group in
                        NotificationGroupRow(
                            group: group,
                            course: store.course(id: group.courseId),
                            courseColor: store.courseColor(for: group.courseId).color,
                            readNotificationIds: store.persistedState.readNotificationIds,
                            isExpanded: expandedGroupKeys.contains(group.contentKey),
                            onToggleExpand: {
                                withAnimation(NikuMotion.standard(reduceMotion: reduceMotion)) {
                                    if expandedGroupKeys.contains(group.contentKey) {
                                        expandedGroupKeys.remove(group.contentKey)
                                    } else {
                                        // Expand in-place for inspection; only mark read when user actually opens an update.
                                        expandedGroupKeys.insert(group.contentKey)
                                    }
                                }
                            },
                            onOpenGroup: {
                                // Mark read ONLY when opened, then deep link to destination
                                store.markNotificationGroupRead(group)
                                navigate(to: group.latestItem.target)
                            },
                            onOpenItem: { item in
                                store.markNotificationRead(id: item.id)
                                navigate(to: item.target)
                            }
                        )
                    }
                }
                #if os(iOS)
                .listStyle(.insetGrouped)
                #endif
                .refreshable {
                    await store.synchronize(force: true)
                }
            }
        }
        .safeAreaInset(edge: .top, spacing: 0) {
            VStack(spacing: 0) {
                Picker("Filter Updates", selection: filterBinding) {
                    ForEach(UpdatesFilter.allCases) { filter in
                        Text(filter.displayName).tag(filter)
                    }
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 16)
                .padding(.top, 4)
                .padding(.bottom, 8)
            }
            .background(.ultraThinMaterial)
        }
        .background(NikuTheme.groupedBackground)
        .navigationTitle("Updates")
    }

    private func navigate(to target: NotificationTarget) {
        switch target {
        case .announcement(let courseId, let announcementId):
            path.append(AppRoute.course(courseId: courseId, initialCategory: .more))
            path.append(AppRoute.courseAnnouncements(courseId: courseId))
            path.append(AppRoute.announcementDetail(courseId: courseId, announcementId: announcementId))
        case .discussion(let courseId, let topicId, let threadId):
            path.append(AppRoute.course(courseId: courseId, initialCategory: .more))
            path.append(AppRoute.courseDiscussions(courseId: courseId))
            path.append(AppRoute.discussionTopic(courseId: courseId, topicId: topicId))
            if let threadId {
                path.append(AppRoute.discussionThread(courseId: courseId, topicId: topicId, threadId: threadId))
            }
        case .courseOverview(let courseId):
            path.append(AppRoute.course(courseId: courseId, initialCategory: .overview))
        case .courseGrades(let courseId, _):
            path.append(AppRoute.course(courseId: courseId, initialCategory: .grades))
        case .activity(_, let activityId):
            path.append(store.routeForActivity(taskId: activityId))
        case .contentItem(let courseId, let contentItemId):
            path.append(AppRoute.course(courseId: courseId, initialCategory: .content))
            let chain = store.moduleChain(forContentItemId: contentItemId)
            for (index, module) in chain.enumerated() {
                let highlightId = (index == chain.count - 1) ? contentItemId : nil
                path.append(AppRoute.courseModule(
                    courseId: courseId,
                    moduleId: module.id,
                    highlightedContentId: highlightId
                ))
            }
        }
    }
}

private struct NotificationGroupRow: View {
    let group: NotificationGroup
    let course: Course?
    let courseColor: Color
    let readNotificationIds: Set<String>
    let isExpanded: Bool
    let onToggleExpand: () -> Void
    let onOpenGroup: () -> Void
    let onOpenItem: (NotificationItem) -> Void

    var body: some View {
        let latest = group.latestItem
        VStack(alignment: .leading, spacing: 8) {
            Button(action: onOpenGroup) {
                HStack(alignment: .top, spacing: 12) {
                    ZStack(alignment: .topTrailing) {
                        Image(systemName: latest.category.systemImageName)
                            .font(.body.weight(.semibold))
                            .foregroundStyle(latest.category.tintColor)
                            .frame(width: 32, height: 32)
                            .background(latest.category.tintColor.opacity(0.14))
                            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))

                        if group.isUnread {
                            Circle()
                                .fill(NikuTheme.accentBlue)
                                .frame(width: 9, height: 9)
                                .offset(x: 3, y: -3)
                                .accessibilityLabel("Unread")
                        }
                    }

                    VStack(alignment: .leading, spacing: 4) {
                        HStack(spacing: 6) {
                            CourseColorDot(color: courseColor, size: 8)
                            Text(course?.code ?? "Course")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(courseColor)
                            if group.totalCount > 1 {
                                Text("• \(group.totalCount) updates")
                                    .font(.caption2.weight(.semibold))
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(NikuTheme.subtleFill)
                                    .clipShape(Capsule())
                            }
                            Spacer()
                            Text(latest.timestamp.formatted(.dateTime.month(.abbreviated).day().hour().minute()))
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }

                        Text(latest.title)
                            .font(.subheadline.weight(group.isUnread ? .bold : .semibold))
                            .foregroundStyle(.primary)
                            .multilineTextAlignment(.leading)

                        Text(latest.message)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                            .multilineTextAlignment(.leading)
                    }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            if group.totalCount > 1 {
                Button(action: onToggleExpand) {
                    HStack(spacing: 4) {
                        Text(isExpanded ? "Hide earlier updates" : "View all \(group.totalCount) grouped updates")
                            .font(.caption.weight(.medium))
                        Image(systemName: isExpanded ? "chevron.up" : "chevron.down")
                            .font(.caption2)
                    }
                    .foregroundStyle(NikuTheme.accentBlue)
                    .padding(.leading, 44)
                }
                .buttonStyle(.plain)

                if isExpanded {
                    VStack(alignment: .leading, spacing: 6) {
                        ForEach(group.items) { item in
                            let isItemUnread = !readNotificationIds.contains(item.id)
                            Button {
                                onOpenItem(item)
                            } label: {
                                HStack(alignment: .top, spacing: 8) {
                                    Circle()
                                        .fill(isItemUnread ? courseColor : Color.secondary.opacity(0.4))
                                        .frame(width: 6, height: 6)
                                        .padding(.top, 5)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(item.title)
                                            .font(.caption.weight(isItemUnread ? .bold : .semibold))
                                            .foregroundStyle(.primary)
                                            .multilineTextAlignment(.leading)
                                        Text(item.timestamp.formatted(.dateTime.month(.abbreviated).day().hour().minute()))
                                            .font(.caption2)
                                            .foregroundStyle(.secondary)
                                    }
                                    Spacer(minLength: 0)
                                    Image(systemName: "chevron.right")
                                        .font(.caption2)
                                        .foregroundStyle(.tertiary)
                                        .padding(.top, 4)
                                }
                                .padding(.vertical, 4)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.leading, 44)
                    .padding(.top, 2)
                }
            }
        }
        .padding(.vertical, 4)
    }
}
#endif
