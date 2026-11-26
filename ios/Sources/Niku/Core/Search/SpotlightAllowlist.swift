import Foundation

/// Conservative non-sensitive allowlist mapping for CoreSpotlight + strict deep-link validation.
/// Exports ONLY:
/// - Course (code + title)
/// - Activity (title + course code; excludes locked/proctored exam bodies and due-date pressure copy)
/// - ContentItem (title + course code; excludes bodyNotes)
/// - DiscussionTopic (title + course code; excludes thread/reply bodies)
/// - CourseMoreTool (title + course code)
/// NEVER exports grades/scores, due-date pressure copy, personal task notes, announcement bodies,
/// discussion reply bodies, or restricted stats.
public enum SpotlightAllowlist {

    public struct SpotlightItem: Equatable, Sendable {
        public let uniqueId: String
        public let title: String
        public let contentDescription: String
        public let domainId: String
        public let deepLinkPath: String

        public init(
            uniqueId: String,
            title: String,
            contentDescription: String,
            domainId: String,
            deepLinkPath: String
        ) {
            self.uniqueId = uniqueId
            self.title = title
            self.contentDescription = contentDescription
            self.domainId = domainId
            self.deepLinkPath = deepLinkPath
        }
    }

    public static func buildAllowlist(snapshot: AcademicSnapshot) -> [SpotlightItem] {
        var items: [SpotlightItem] = []
        let courseById = Dictionary(uniqueKeysWithValues: snapshot.courses.map { ($0.id, $0) })

        // 1. Courses (code + title)
        for course in snapshot.courses {
            items.append(SpotlightItem(
                uniqueId: "course:\(course.id)",
                title: "\(course.code) — \(course.title)",
                contentDescription: course.code,
                domainId: "niku.course",
                deepLinkPath: "niku://course/\(course.id)"
            ))
        }

        // 2. Activities (title + course code only; skip requiresLockDownBrowser items)
        for activity in snapshot.activities {
            guard !activity.requiresLockDownBrowser,
                  let course = courseById[activity.courseId] else { continue }
            items.append(SpotlightItem(
                uniqueId: "activity:\(activity.id)",
                title: activity.title,
                contentDescription: course.code,
                domainId: "niku.activity",
                deepLinkPath: "niku://task/\(activity.id)"
            ))
        }

        // 3. Content items (title + course code only; skip requiresLockDownBrowser items)
        for item in snapshot.contentItems {
            guard !item.requiresLockDownBrowser,
                  let course = courseById[item.courseId] else { continue }
            items.append(SpotlightItem(
                uniqueId: "content:\(item.id)",
                title: item.title,
                contentDescription: course.code,
                domainId: "niku.content",
                deepLinkPath: "niku://content/\(item.courseId)/\(item.id)"
            ))
        }

        // 4. Discussion topics (title + course code only; never reply bodies)
        for activity in snapshot.activities where activity.type == .discussion {
            guard let course = courseById[activity.courseId] else { continue }
            items.append(SpotlightItem(
                uniqueId: "discussion:\(activity.id)",
                title: activity.title,
                contentDescription: course.code,
                domainId: "niku.discussion",
                deepLinkPath: "niku://discussion/\(activity.courseId)/\(activity.id)"
            ))
        }

        // 5. CourseMoreTools (title + course code only)
        for course in snapshot.courses {
            for tool in course.enabledMoreTools {
                items.append(SpotlightItem(
                    uniqueId: "tool:\(course.id):\(tool.rawValue)",
                    title: tool.title,
                    contentDescription: course.code,
                    domainId: "niku.tool",
                    deepLinkPath: "niku://tool/\(course.id)/\(tool.rawValue)"
                ))
            }
        }

        return items
    }

    public static func isValidDeepLink(_ path: String) -> Bool {
        let prefixes = [
            "niku://planner",
            "niku://updates",
            "niku://courses",
            "niku://search",
            "niku://new-task",
            "niku://course/",
            "niku://task/",
            "niku://personal/",
            "niku://content/",
            "niku://discussion/",
            "niku://tool/",
        ]
        return prefixes.contains { path.hasPrefix($0) }
    }
}

/// Validates Spotlight unique identifiers & `niku://` deep links against live store state.
public enum DeepLinkValidator {

    public enum Resolution: Equatable, Sendable {
        case tab(AppTab)
        case route(tab: AppTab, route: AppRoute)
        case search(query: String?)
        case newTask
        case gatedPostFirst(courseId: String, topicId: String)
        case unavailable(title: String, message: String)
    }

    /// Resolves either a Spotlight `uniqueId` (`course:cs4120`) or a `niku://...` URL string.
    public static func resolve(
        identifierOrURL: String,
        snapshot: AcademicSnapshot,
        personalTasks: [PersonalTask] = [],
        topicsByCourseId: [String: [DiscussionTopic]],
        hasUserPostedInTopic: (String) -> Bool
    ) -> Resolution {
        if identifierOrURL.hasPrefix("niku://search") {
            if let comps = URLComponents(string: identifierOrURL) {
                let rawQuery = comps.queryItems?.first(where: { $0.name == "q" })?.value
                let trimmed = rawQuery?.trimmingCharacters(in: .whitespacesAndNewlines)
                return .search(query: (trimmed?.isEmpty == false) ? trimmed : nil)
            }
            return .search(query: nil)
        }
        if identifierOrURL == "niku://new-task" || identifierOrURL.hasPrefix("niku://new-task?") {
            return .newTask
        }

        let normalized = normalizeToUniqueId(identifierOrURL)
        guard let normalized else {
            return .unavailable(
                title: "Link Unavailable",
                message: "This item link is malformed or no longer supported."
            )
        }

        let parts = normalized.split(separator: ":", maxSplits: 2).map(String.init)
        guard let kind = parts.first else {
            return .unavailable(title: "Item Unavailable", message: "The requested item could not be found.")
        }

        switch kind {
        case "planner":
            return .tab(.planner)

        case "updates":
            return .tab(.updates)

        case "courses":
            return .tab(.courses)

        case "personal":
            guard parts.count >= 2,
                  personalTasks.contains(where: { $0.id == parts[1] }) else {
                return .unavailable(title: "Activity Unavailable", message: "This activity is no longer available.")
            }
            return .route(tab: .planner, route: .taskDetail(taskId: parts[1]))

        case "course":
            guard parts.count >= 2, snapshot.courses.contains(where: { $0.id == parts[1] }) else {
                return .unavailable(title: "Course Unavailable", message: "This course is no longer in your academic catalog.")
            }
            return .route(tab: .courses, route: .course(courseId: parts[1], initialCategory: .overview))

        case "activity", "task":
            guard parts.count >= 2 else {
                return .unavailable(title: "Activity Unavailable", message: "This activity is no longer available.")
            }
            if let act = snapshot.activities.first(where: { $0.id == parts[1] }) {
                if act.type == .discussion {
                    let topics = topicsByCourseId[act.courseId] ?? []
                    if let topic = topics.first(where: { $0.id == act.id || $0.activityId == act.id }) {
                        if topic.requiresPostFirst && !hasUserPostedInTopic(topic.id) {
                            return .gatedPostFirst(courseId: act.courseId, topicId: topic.id)
                        }
                        return .route(tab: .courses, route: .discussionTopic(courseId: act.courseId, topicId: topic.id))
                    }
                }
                return .route(tab: .planner, route: .taskDetail(taskId: act.id))
            }
            if personalTasks.contains(where: { $0.id == parts[1] }) {
                return .route(tab: .planner, route: .taskDetail(taskId: parts[1]))
            }
            return .unavailable(title: "Activity Unavailable", message: "This activity is no longer available.")

        case "content":
            let contentId: String?
            if parts.count == 3 {
                contentId = parts[2]
            } else if parts.count == 2 {
                contentId = parts[1]
            } else {
                contentId = nil
            }
            guard let contentId,
                  let item = snapshot.contentItems.first(where: { $0.id == contentId }) else {
                return .unavailable(title: "Content Unavailable", message: "This content item could not be found.")
            }
            return .route(tab: .courses, route: .contentPreview(courseId: item.courseId, contentId: item.id))

        case "discussion":
            guard parts.count >= 2 else {
                return .unavailable(title: "Discussion Unavailable", message: "Discussion topic could not be found.")
            }
            let topicId = parts.count >= 3 ? parts[2] : parts[1]
            let allTopics = topicsByCourseId.values.flatMap { $0 }
            guard let topic = allTopics.first(where: { $0.id == topicId || $0.activityId == topicId }) else {
                return .unavailable(title: "Discussion Unavailable", message: "This discussion topic is no longer available.")
            }
            if topic.requiresPostFirst && !hasUserPostedInTopic(topic.id) {
                return .gatedPostFirst(courseId: topic.courseId, topicId: topic.id)
            }
            return .route(tab: .courses, route: .discussionTopic(courseId: topic.courseId, topicId: topic.id))

        case "tool":
            guard parts.count == 3,
                  let course = snapshot.courses.first(where: { $0.id == parts[1] }),
                  let tool = CourseMoreToolKind(rawValue: parts[2]),
                  course.enabledMoreTools.contains(tool) else {
                return .unavailable(title: "Tool Unavailable", message: "This course tool is not enabled or no longer exists.")
            }
            return .route(tab: .courses, route: .courseMoreTool(courseId: course.id, tool: tool))

        default:
            return .unavailable(title: "Link Unavailable", message: "This item is no longer available.")
        }
    }

    private static func normalizeToUniqueId(_ input: String) -> String? {
        if input.hasPrefix("niku://") {
            let stripped = String(input.dropFirst("niku://".count))
            let comps = stripped.split(separator: "/").map(String.init)
            guard let head = comps.first else { return nil }
            switch head {
            case "planner":
                return "planner:todo"
            case "updates":
                return "updates:all"
            case "courses":
                return "courses:all"
            case "personal" where comps.count >= 2:
                return "personal:\(comps[1])"
            case "course" where comps.count >= 2:
                return "course:\(comps[1])"
            case "task" where comps.count >= 2:
                return "activity:\(comps[1])"
            case "content" where comps.count >= 3:
                return "content:\(comps[1]):\(comps[2])"
            case "content" where comps.count == 2:
                return "content:\(comps[1])"
            case "discussion" where comps.count >= 3:
                return "discussion:\(comps[1]):\(comps[2])"
            case "discussion" where comps.count == 2:
                return "discussion:\(comps[1])"
            case "tool" where comps.count >= 3:
                return "tool:\(comps[1]):\(comps[2])"
            default:
                return nil
            }
        }
        return input.contains(":") ? input : nil
    }
}
