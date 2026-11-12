import Foundation

public protocol AcademicDataProvider: Sendable {
    var institutionConfig: InstitutionConfig { get }
    func fetchSnapshot(referenceDate: Date) async throws -> AcademicSnapshot
}

public final class DemoAcademicRepository: AcademicDataProvider, Sendable {
    public let institutionConfig: InstitutionConfig
    private let calendar: Calendar

    public init(
        institutionConfig: InstitutionConfig = .ucmDefault,
        calendar: Calendar = .current
    ) {
        self.institutionConfig = institutionConfig
        self.calendar = calendar
    }

    public func fetchSnapshot(referenceDate: Date = Date()) async throws -> AcademicSnapshot {
        buildSnapshot(referenceDate: referenceDate)
    }

    public func buildSnapshot(referenceDate: Date = Date()) -> AcademicSnapshot {
        let startOfToday = calendar.startOfDay(for: referenceDate)

        let terms = buildTerms(from: startOfToday)
        let courses = buildCourses()
        let announcements = buildAnnouncements(from: startOfToday, now: referenceDate)
        let (modules, contentItems) = buildContent(from: startOfToday)
        let activities = buildActivities(from: startOfToday, now: referenceDate)
        let (weights, gradeItems) = buildGrades(from: startOfToday)
        let classSessions = buildClassSessions(from: startOfToday, now: referenceDate)
        let externalEvents = buildExternalEvents(from: startOfToday)
        let notifications = buildNotifications(from: startOfToday, now: referenceDate)

        return AcademicSnapshot(
            config: institutionConfig,
            terms: terms,
            courses: courses,
            announcements: announcements,
            modules: modules,
            contentItems: contentItems,
            activities: activities,
            gradeCategoryWeights: weights,
            gradeItems: gradeItems,
            classSessions: classSessions,
            externalEvents: externalEvents,
            notifications: notifications
        )
    }

    // MARK: - Date Helpers

    private func date(dayOffset: Int, hour: Int, minute: Int, from startOfToday: Date) -> Date {
        let shiftedDay = calendar.date(byAdding: .day, value: dayOffset, to: startOfToday) ?? startOfToday
        return calendar.date(bySettingHour: hour, minute: minute, second: 0, of: shiftedDay) ?? shiftedDay
    }

    // MARK: - Terms & Courses

    private func buildTerms(from startOfToday: Date) -> [AcademicTerm] {
        let fallStart = calendar.date(byAdding: .day, value: -75, to: startOfToday) ?? startOfToday
        let fallEnd = calendar.date(byAdding: .day, value: 40, to: startOfToday) ?? startOfToday
        let springStart = calendar.date(byAdding: .day, value: -290, to: startOfToday) ?? startOfToday
        let springEnd = calendar.date(byAdding: .day, value: -175, to: startOfToday) ?? startOfToday

        return [
            AcademicTerm(
                id: "term-fall-2026",
                name: "Fall 2026",
                isCurrent: true,
                startDate: fallStart,
                endDate: fallEnd
            ),
            AcademicTerm(
                id: "term-spring-2026",
                name: "Spring 2026",
                isCurrent: false,
                startDate: springStart,
                endDate: springEnd
            ),
        ]
    }

    private func buildCourses() -> [Course] {
        [
            Course(
                id: "cs4120",
                termId: "term-fall-2026",
                code: "CS 4120",
                title: "Mobile Application Development",
                section: "01",
                instructorName: "Dr. Elena Vance",
                instructorEmail: "evance.sample@ucm.demo",
                officeHours: "Tue/Thu 2:00 PM – 3:30 PM (WCM 204)",
                credits: 3,
                meetingSummary: "Mon/Wed/Fri 3:30 PM – 4:45 PM",
                location: "WCM Engineering Lab 118",
                syllabusSummary: "Native iOS (SwiftUI) and Android (Jetpack Compose) architecture, offline-first persistence, accessibility, concurrency, and responsive UI engineering.",
                currentPercentage: 94.2,
                letterGrade: "A",
                defaultColor: .cobalt,
                defaultFavorite: true,
                brightspaceCourseCode: "UCM-FA26-CS4120-01"
            ),
            Course(
                id: "cs4300",
                termId: "term-fall-2026",
                code: "CS 4300",
                title: "Database Systems",
                section: "02",
                instructorName: "Prof. Marcus Sterling",
                instructorEmail: "msterling.sample@ucm.demo",
                officeHours: "Mon/Wed 10:30 AM – 12:00 PM (WCM 219)",
                credits: 3,
                meetingSummary: "Mon/Wed/Fri 8:30 AM – 9:45 AM",
                location: "WCM Hall 214",
                syllabusSummary: "Relational algebra, B+ tree indexing, query optimization, transaction isolation, MVCC concurrency control, and distributed storage engines.",
                currentPercentage: 91.0,
                letterGrade: "A-",
                defaultColor: .emerald,
                defaultFavorite: true,
                brightspaceCourseCode: "UCM-FA26-CS4300-02"
            ),
            Course(
                id: "math3010",
                termId: "term-fall-2026",
                code: "MATH 3010",
                title: "Linear Algebra",
                section: "01",
                instructorName: "Dr. Mei Chen",
                instructorEmail: "mchen.sample@ucm.demo",
                officeHours: "Tue/Thu 1:00 PM – 2:30 PM (Morris 212)",
                credits: 3,
                meetingSummary: "Mon/Wed/Fri 10:30 AM – 11:45 AM",
                location: "Morris Science 108",
                syllabusSummary: "Vector spaces, linear transformations, eigenvalues and eigenvectors, orthogonality, singular value decomposition, and numerical applications.",
                currentPercentage: 88.4,
                letterGrade: "B+",
                defaultColor: .violet,
                defaultFavorite: false,
                brightspaceCourseCode: "UCM-FA26-MATH3010-01"
            ),
            Course(
                id: "engl2100",
                termId: "term-fall-2026",
                code: "ENGL 2100",
                title: "Technical Communication",
                section: "03",
                instructorName: "Prof. Hannah Miller",
                instructorEmail: "hmiller.sample@ucm.demo",
                officeHours: "Wed 1:00 PM – 3:00 PM (Wood 311)",
                credits: 3,
                meetingSummary: "Tue/Thu 1:30 PM – 2:45 PM",
                location: "Wood Hall 302",
                syllabusSummary: "API documentation, engineering proposals, usability reporting, executive summaries, and structured technical presentations.",
                currentPercentage: 96.1,
                letterGrade: "A",
                defaultColor: .amber,
                defaultFavorite: false,
                brightspaceCourseCode: "UCM-FA26-ENGL2100-03"
            ),
            // Spring 2026 Archived Courses
            Course(
                id: "cs3500",
                termId: "term-spring-2026",
                code: "CS 3500",
                title: "Data Structures & Algorithms",
                section: "01",
                instructorName: "Dr. Aris Thorne",
                instructorEmail: "athorne.sample@ucm.demo",
                officeHours: "Archived Term",
                credits: 3,
                meetingSummary: "Completed Spring 2026",
                location: "WCM Hall 110",
                syllabusSummary: "Asymptotic complexity, balanced search trees, graph algorithms, dynamic programming, and amortized analysis.",
                currentPercentage: 92.5,
                letterGrade: "A",
                defaultColor: .teal,
                defaultFavorite: false,
                brightspaceCourseCode: "UCM-SP26-CS3500-01"
            ),
            Course(
                id: "math2410",
                termId: "term-spring-2026",
                code: "MATH 2410",
                title: "Discrete Mathematics",
                section: "02",
                instructorName: "Dr. Samuel Brooks",
                instructorEmail: "sbrooks.sample@ucm.demo",
                officeHours: "Archived Term",
                credits: 3,
                meetingSummary: "Completed Spring 2026",
                location: "Morris Science 201",
                syllabusSummary: "Propositional logic, mathematical induction, combinatorics, recurrence relations, and graph theory.",
                currentPercentage: 89.7,
                letterGrade: "B+",
                defaultColor: .rose,
                defaultFavorite: false,
                brightspaceCourseCode: "UCM-SP26-MATH2410-02"
            ),
        ]
    }

    // MARK: - Announcements

    private func buildAnnouncements(from startOfToday: Date, now: Date) -> [Announcement] {
        [
            Announcement(
                id: "ann-cs4120-1",
                courseId: "cs4120",
                title: "Architecture Checkpoint & Device Testing Guidelines",
                body: "Please verify that your SwiftUI navigation stack supports Dynamic Type up to Accessibility Large and keeps offline sample persistence decoupled from view code. Open lab support is available tonight.",
                authorName: "Dr. Elena Vance",
                publishedAt: calendar.date(byAdding: .hour, value: -3, to: now) ?? startOfToday,
                isPinned: true
            ),
            Announcement(
                id: "ann-cs4120-2",
                courseId: "cs4120",
                title: "Updated Lecture 9 Slides Uploaded",
                body: "I added two extra slides covering presentationDetents and state restoration across tab switches in Week 9 Modules.",
                authorName: "Dr. Elena Vance",
                publishedAt: date(dayOffset: -2, hour: 15, minute: 30, from: startOfToday),
                isPinned: false
            ),
            Announcement(
                id: "ann-cs4120-3",
                courseId: "cs4120",
                title: "Midterm Project Demo Sign-ups Open",
                body: "Reserve a 10-minute presentation slot with your team before Friday at 5:00 PM.",
                authorName: "Dr. Elena Vance",
                publishedAt: date(dayOffset: -6, hour: 9, minute: 15, from: startOfToday),
                isPinned: false
            ),
            Announcement(
                id: "ann-cs4300-1",
                courseId: "cs4300",
                title: "SQL Indexing Benchmark Rubric Clarification",
                body: "Remember to include EXPLAIN ANALYZE screenshots for both sequential scan and composite B+ tree index queries in your benchmark PDF.",
                authorName: "Prof. Marcus Sterling",
                publishedAt: date(dayOffset: 0, hour: 8, minute: 15, from: startOfToday),
                isPinned: true
            ),
            Announcement(
                id: "ann-cs4300-2",
                courseId: "cs4300",
                title: "Quiz 3 Window Reminder",
                body: "The Transaction Isolation quiz closes tomorrow night. You have 30 minutes once started.",
                authorName: "Prof. Marcus Sterling",
                publishedAt: date(dayOffset: -3, hour: 11, minute: 0, from: startOfToday),
                isPinned: false
            ),
            Announcement(
                id: "ann-math3010-1",
                courseId: "math3010",
                title: "Eigenvalues Review Session & Practice Solutions",
                body: "Worked solutions for Characteristic Polynomials #1–6 are posted under Week 8 Content. Bring questions on diagonalization to class.",
                authorName: "Dr. Mei Chen",
                publishedAt: date(dayOffset: -1, hour: 16, minute: 45, from: startOfToday),
                isPinned: false
            ),
            Announcement(
                id: "ann-math3010-2",
                courseId: "math3010",
                title: "Exam 2 Topics Sheet Posted",
                body: "Exam 2 covers Chapters 4 and 5 (vector spaces, basis, rank-nullity, and eigenvalues). Formula sheet is not permitted, but small integer matrices will be used.",
                authorName: "Dr. Mei Chen",
                publishedAt: date(dayOffset: -5, hour: 13, minute: 0, from: startOfToday),
                isPinned: true
            ),
            Announcement(
                id: "ann-engl2100-1",
                courseId: "engl2100",
                title: "Peer Review Pairs for Technical Proposal",
                body: "Your assigned peer review partner is listed in the Discussion prompt. Please leave constructive feedback using the clarity checklist.",
                authorName: "Prof. Hannah Miller",
                publishedAt: date(dayOffset: -1, hour: 10, minute: 20, from: startOfToday),
                isPinned: false
            ),
            Announcement(
                id: "ann-cs3500-1",
                courseId: "cs3500",
                title: "Final Course Grades Posted (Spring 2026)",
                body: "Thank you for a strong semester in CS 3500. Final letter grades have been recorded.",
                authorName: "Dr. Aris Thorne",
                publishedAt: date(dayOffset: -180, hour: 14, minute: 0, from: startOfToday),
                isPinned: false
            ),
        ]
    }

    // MARK: - Modules & Content Items

    private func buildContent(from startOfToday: Date) -> ([ContentModule], [ContentItem]) {
        let modules: [ContentModule] = [
            ContentModule(id: "mod-cs4120-w8", courseId: "cs4120", parentModuleId: nil, title: "Week 8: Navigation & Adaptive Sheets", summary: "Multi-tab navigation patterns and bottom sheet presentation", sortOrder: 1),
            ContentModule(id: "mod-cs4120-w8-sub", courseId: "cs4120", parentModuleId: "mod-cs4120-w8", title: "Lab Reference Clips & Apple HIG", summary: "Supplementary video walkthrough and HIG guidelines", sortOrder: 2),
            ContentModule(id: "mod-cs4120-w9", courseId: "cs4120", parentModuleId: nil, title: "Week 9: Local Persistence & Testing", summary: "Codable JSON repositories and Swift Testing", sortOrder: 3),

            ContentModule(id: "mod-cs4300-m4", courseId: "cs4300", parentModuleId: nil, title: "Module 4: Indexing & Query Plans", summary: "B+ trees, hash indexes, and query optimizer cost models", sortOrder: 1),
            ContentModule(id: "mod-cs4300-m5", courseId: "cs4300", parentModuleId: nil, title: "Module 5: Transactions & Isolation", summary: "ACID guarantees, serializability, and MVCC", sortOrder: 2),

            ContentModule(id: "mod-math3010-c5", courseId: "math3010", parentModuleId: nil, title: "Chapter 5: Eigenvalues & Diagonalization", summary: "Characteristic equations, eigenspaces, and similarity", sortOrder: 1),
            ContentModule(id: "mod-engl2100-u3", courseId: "engl2100", parentModuleId: nil, title: "Unit 3: Engineering Proposals & Specs", summary: "Audience analysis, executive summaries, and API docs", sortOrder: 1),
        ]

        let items: [ContentItem] = [
            ContentItem(
                id: "cnt-cs4120-slides9",
                courseId: "cs4120",
                moduleId: "mod-cs4120-w8",
                title: "Lecture 9 Slides: Navigation & Sheets",
                kind: .pdf,
                summary: "Annotated slide deck covering NavigationStack, TabView badges, and presentationDetents.",
                urlString: "https://example.edu/demo/cs4120/lecture-9-navigation.pdf",
                durationOrSizeLabel: "4.2 MB • PDF",
                updatedAt: date(dayOffset: 0, hour: 9, minute: 30, from: startOfToday),
                defaultCompleted: false
            ),
            ContentItem(
                id: "cnt-cs4120-video",
                courseId: "cs4120",
                moduleId: "mod-cs4120-w8-sub",
                title: "Walkthrough: Decoupling Store State from Views",
                kind: .video,
                summary: "14-minute recorded coding walkthrough demonstrating pure Swift domain engines.",
                urlString: "https://example.edu/demo/cs4120/store-walkthrough.mp4",
                durationOrSizeLabel: "14:20 • Video",
                updatedAt: date(dayOffset: -2, hour: 11, minute: 0, from: startOfToday),
                defaultCompleted: true
            ),
            ContentItem(
                id: "cnt-cs4120-hig",
                courseId: "cs4120",
                moduleId: "mod-cs4120-w8-sub",
                title: "Apple Human Interface Guidelines — Modality & Sheets",
                kind: .webLink,
                summary: "Reference reading on sheet detents, segmented controls, and accessibility labels.",
                urlString: "https://developer.apple.com/design/human-interface-guidelines/sheets",
                durationOrSizeLabel: "Web Reference",
                updatedAt: date(dayOffset: -3, hour: 14, minute: 0, from: startOfToday),
                defaultCompleted: true
            ),
            ContentItem(
                id: "cnt-cs4120-persistence",
                courseId: "cs4120",
                moduleId: "mod-cs4120-w9",
                title: "Lab 6 Spec: Offline JSON Persistence",
                kind: .document,
                summary: "Specification document detailing Application Support JSON storage and deterministic unit testing.",
                urlString: "https://example.edu/demo/cs4120/lab6-spec.docx",
                durationOrSizeLabel: "640 KB • Document",
                updatedAt: date(dayOffset: -1, hour: 16, minute: 0, from: startOfToday),
                defaultCompleted: false
            ),
            ContentItem(
                id: "cnt-cs4300-btree",
                courseId: "cs4300",
                moduleId: "mod-cs4300-m4",
                title: "B+ Tree Split & Merge Notes",
                kind: .pdf,
                summary: "Step-by-step trace diagrams for order-4 B+ tree insertions and composite index selectivity.",
                urlString: "https://example.edu/demo/cs4300/btree-notes.pdf",
                durationOrSizeLabel: "2.8 MB • PDF",
                updatedAt: date(dayOffset: -2, hour: 10, minute: 0, from: startOfToday),
                defaultCompleted: true
            ),
            ContentItem(
                id: "cnt-cs4300-mvcc",
                courseId: "cs4300",
                moduleId: "mod-cs4300-m5",
                title: "Snapshot Isolation & Write Skew Reading",
                kind: .reading,
                summary: "Short article contrasting Read Committed, Repeatable Read, and Serializable isolation.",
                urlString: "https://example.edu/demo/cs4300/mvcc-reading",
                durationOrSizeLabel: "10 min read",
                updatedAt: date(dayOffset: -1, hour: 8, minute: 0, from: startOfToday),
                defaultCompleted: false
            ),
            ContentItem(
                id: "cnt-math3010-eigen",
                courseId: "math3010",
                moduleId: "mod-math3010-c5",
                title: "Worked Examples: Diagonalizing 3x3 Matrices",
                kind: .pdf,
                summary: "Solutions to practice problems #1–6 with geometric interpretations.",
                urlString: "https://example.edu/demo/math3010/eigen-worked.pdf",
                durationOrSizeLabel: "1.9 MB • PDF",
                updatedAt: date(dayOffset: -1, hour: 16, minute: 45, from: startOfToday),
                defaultCompleted: false
            ),
            ContentItem(
                id: "cnt-engl2100-guide",
                courseId: "engl2100",
                moduleId: "mod-engl2100-u3",
                title: "Executive Summary Structure Checklist",
                kind: .document,
                summary: "One-page rubric checklist for technical proposals and stakeholder briefs.",
                urlString: "https://example.edu/demo/engl2100/exec-summary-checklist.docx",
                durationOrSizeLabel: "310 KB • Document",
                updatedAt: date(dayOffset: -4, hour: 12, minute: 0, from: startOfToday),
                defaultCompleted: true
            ),
        ]

        return (modules, items)
    }

    // MARK: - Activities (Assignments, Discussions, Quizzes, Exams, Projects)

    private func buildActivities(from startOfToday: Date, now: Date) -> [Activity] {
        [
            // OVERDUE unfinished item (1 day ago)
            Activity(
                id: "act-engl2100-peer",
                courseId: "engl2100",
                title: "Peer Review: API Migration Proposal",
                type: .discussion,
                dueDate: date(dayOffset: -1, hour: 23, minute: 59, from: startOfToday),
                instructions: "Read your partner's API Migration Proposal draft and post a structured critique covering problem framing, clarity of constraints, and measurable success metrics.",
                pointsPossible: 25,
                locationOrMode: "Brightspace Discussion Board",
                rubricHighlights: [
                    "Specific feedback on executive summary (10 pts)",
                    "Actionable revision suggestions (10 pts)",
                    "Professional tone & clarity (5 pts)",
                ],
                brightspaceStatus: .notSubmitted,
                starterDiscussionPosts: [
                    DiscussionPost(
                        id: "post-1",
                        authorName: "Prof. Hannah Miller",
                        authorRole: "Instructor",
                        body: "Focus on whether a non-specialist engineering manager could approve the budget after reading the first page.",
                        postedAt: date(dayOffset: -3, hour: 11, minute: 15, from: startOfToday)
                    ),
                    DiscussionPost(
                        id: "post-2",
                        authorName: "Maya Lin",
                        authorRole: "Student",
                        body: "Uploaded my draft focusing on GraphQL gateway consolidation—curious if my risk matrix feels too dense.",
                        postedAt: date(dayOffset: -2, hour: 17, minute: 40, from: startOfToday)
                    ),
                ]
            ),

            // OVERDUE 2 days ago (unsubmitted)
            Activity(
                id: "act-math3010-hw6",
                courseId: "math3010",
                title: "Worksheet 6: Orthogonal Projections",
                type: .assignment,
                dueDate: date(dayOffset: -2, hour: 17, minute: 0, from: startOfToday),
                instructions: "Complete problems 1–8 applying Gram-Schmidt orthogonalization and least-squares projection to overdetermined systems.",
                pointsPossible: 40,
                locationOrMode: "Brightspace PDF Upload",
                rubricHighlights: [
                    "Gram-Schmidt basis computation (20 pts)",
                    "Least-squares residual verification (20 pts)",
                ],
                brightspaceStatus: .notSubmitted
            ),

            // DUE TODAY (unfinished, end of day)
            Activity(
                id: "act-cs4120-poc",
                courseId: "cs4120",
                title: "Mobile Navigation & Persistence Prototype",
                type: .project,
                dueDate: date(dayOffset: 0, hour: 23, minute: 59, from: startOfToday),
                instructions: "Submit a short architecture note and demo screenshot verifying 5-tab navigation, offline JSON persistence, and clean separation of pure domain logic from SwiftUI views.",
                pointsPossible: 100,
                locationOrMode: "Brightspace Project Dropbox",
                rubricHighlights: [
                    "Clean architecture & pure Foundation tests (40 pts)",
                    "Responsive native UI & accessibility (35 pts)",
                    "Persistence state restoration rules (25 pts)",
                ],
                brightspaceStatus: .notSubmitted
            ),

            // DUE TODAY (already submitted on Brightspace so completed vs unfinished and Brightspace-submitted state are visible!)
            Activity(
                id: "act-cs4300-lab4",
                courseId: "cs4300",
                title: "Lab 4: Query Plan Trace Check-in",
                type: .assignment,
                dueDate: date(dayOffset: 0, hour: 17, minute: 0, from: startOfToday),
                instructions: "Upload your annotated PostgreSQL EXPLAIN trace comparing nested loop vs hash join.",
                pointsPossible: 20,
                locationOrMode: "Brightspace Dropbox",
                brightspaceStatus: .submitted(
                    submittedAt: calendar.date(byAdding: .hour, value: -5, to: now) ?? date(dayOffset: 0, hour: 11, minute: 30, from: startOfToday),
                    attachmentName: "patel_lab4_query_trace.pdf"
                )
            ),

            // DUE TOMORROW
            Activity(
                id: "act-cs4300-quiz3",
                courseId: "cs4300",
                title: "Quiz 3: Transaction Isolation & MVCC",
                type: .quiz,
                dueDate: date(dayOffset: 1, hour: 23, minute: 59, from: startOfToday),
                instructions: "Timed 15-question quiz covering dirty reads, phantom reads, snapshot isolation, and two-phase locking.",
                pointsPossible: 30,
                locationOrMode: "Brightspace Online Quiz",
                brightspaceStatus: .notSubmitted,
                quizTimeLimitMinutes: 30,
                quizAttemptsAllowed: 1
            ),

            // DUE IN +2 DAYS
            Activity(
                id: "act-cs4120-disc4",
                courseId: "cs4120",
                title: "Design Critique: Calendar Strip vs Month Grid",
                type: .discussion,
                dueDate: date(dayOffset: 2, hour: 23, minute: 59, from: startOfToday),
                instructions: "Explain why a 7-day horizontal strip with deadline counts reduces cognitive load compared to a dense monthly grid on mobile screens.",
                pointsPossible: 20,
                locationOrMode: "Brightspace Discussion",
                brightspaceStatus: .notSubmitted,
                starterDiscussionPosts: [
                    DiscussionPost(
                        id: "post-cs4120-1",
                        authorName: "Dr. Elena Vance",
                        authorRole: "Instructor",
                        body: "Consider thumb reachability, glanceable workload density, and visual grouping of unfinished deadlines.",
                        postedAt: date(dayOffset: -1, hour: 14, minute: 0, from: startOfToday)
                    ),
                ]
            ),

            // DUE IN +3 DAYS
            Activity(
                id: "act-cs4300-a2",
                courseId: "cs4300",
                title: "SQL Indexing Benchmark Report",
                type: .assignment,
                dueDate: date(dayOffset: 3, hour: 17, minute: 0, from: startOfToday),
                instructions: "Benchmark single-column vs composite B+ tree indexes over 1M synthetic enrollment rows and submit your PDF report with latency charts.",
                pointsPossible: 100,
                locationOrMode: "Brightspace Assignment Dropbox",
                rubricHighlights: [
                    "Benchmark methodology & dataset scripts (30 pts)",
                    "EXPLAIN ANALYZE evidence (40 pts)",
                    "Index selectivity trade-off analysis (30 pts)",
                ],
                brightspaceStatus: .notSubmitted
            ),

            // DUE IN +5 DAYS
            Activity(
                id: "act-math3010-ps7",
                courseId: "math3010",
                title: "Eigenvalues & Diagonalization Problem Set",
                type: .assignment,
                dueDate: date(dayOffset: 5, hour: 23, minute: 59, from: startOfToday),
                instructions: "Solve Section 5.1 #3, 7, 12 and Section 5.2 #4, 9, 15. Show all characteristic polynomial factorizations.",
                pointsPossible: 50,
                locationOrMode: "Brightspace PDF Submission",
                brightspaceStatus: .notSubmitted
            ),

            // DUE IN +8 DAYS (Next Week for horizontal week swipe testing!)
            Activity(
                id: "act-math3010-exam2",
                courseId: "math3010",
                title: "Midterm Exam 2: Vector Spaces & Eigenvalues",
                type: .exam,
                dueDate: date(dayOffset: 8, hour: 10, minute: 30, from: startOfToday),
                instructions: "In-person closed-book exam during regular lecture in Morris Science 108. Bring student ID and pencil.",
                pointsPossible: 150,
                locationOrMode: "Morris Science 108 (In-Person)",
                brightspaceStatus: .notSubmitted,
                quizTimeLimitMinutes: 75,
                quizAttemptsAllowed: 1
            ),

            // DUE IN +10 DAYS
            Activity(
                id: "act-engl2100-prop",
                courseId: "engl2100",
                title: "Final Engineering Proposal",
                type: .project,
                dueDate: date(dayOffset: 10, hour: 23, minute: 59, from: startOfToday),
                instructions: "Submit your revised 6-page technical proposal incorporating peer review edits and an executive budget summary.",
                pointsPossible: 120,
                locationOrMode: "Brightspace Assignment",
                brightspaceStatus: .notSubmitted
            ),

            // PREVIOUSLY GRADED ITEMS (Earlier in Fall 2026)
            Activity(
                id: "act-cs4120-lab3",
                courseId: "cs4120",
                title: "Lab 3: Adaptive SwiftUI Layouts",
                type: .assignment,
                dueDate: date(dayOffset: -8, hour: 23, minute: 59, from: startOfToday),
                instructions: "Implement responsive split and card views supporting Dynamic Type.",
                pointsPossible: 50,
                locationOrMode: "Brightspace Dropbox",
                brightspaceStatus: .graded(
                    submittedAt: date(dayOffset: -8, hour: 20, minute: 10, from: startOfToday),
                    score: 48,
                    maxScore: 50,
                    feedback: "Excellent hierarchy and clean accessibility labels."
                )
            ),

            // ARCHIVED SPRING 2026 ITEM
            Activity(
                id: "act-cs3500-final",
                courseId: "cs3500",
                title: "Graph Shortest Paths Capstone",
                type: .project,
                dueDate: date(dayOffset: -185, hour: 23, minute: 59, from: startOfToday),
                instructions: "Implement Dijkstra and A* route planners with benchmark analysis.",
                pointsPossible: 100,
                locationOrMode: "Brightspace Archive",
                brightspaceStatus: .graded(
                    submittedAt: date(dayOffset: -185, hour: 21, minute: 5, from: startOfToday),
                    score: 95,
                    maxScore: 100,
                    feedback: "Clean priority queue implementation and thorough test suite."
                )
            ),
        ]
    }

    // MARK: - Grades, Weights, and Class Stats (Omitted where restricted!)

    private func buildGrades(from startOfToday: Date) -> ([GradeCategoryWeight], [GradeItem]) {
        let weights: [GradeCategoryWeight] = [
            // CS 4120
            GradeCategoryWeight(id: "wt-cs4120-labs", courseId: "cs4120", name: "Labs & Assignments", weightPercent: 35, earnedPercent: 95.5),
            GradeCategoryWeight(id: "wt-cs4120-proj", courseId: "cs4120", name: "Projects", weightPercent: 40, earnedPercent: 94.0),
            GradeCategoryWeight(id: "wt-cs4120-disc", courseId: "cs4120", name: "Discussions & Participation", weightPercent: 10, earnedPercent: 96.0),
            GradeCategoryWeight(id: "wt-cs4120-exam", courseId: "cs4120", name: "Exams", weightPercent: 15, earnedPercent: 90.0),

            // CS 4300
            GradeCategoryWeight(id: "wt-cs4300-labs", courseId: "cs4300", name: "SQL Labs & Benchmarks", weightPercent: 40, earnedPercent: 92.5),
            GradeCategoryWeight(id: "wt-cs4300-quiz", courseId: "cs4300", name: "Quizzes", weightPercent: 25, earnedPercent: 89.0),
            GradeCategoryWeight(id: "wt-cs4300-exam", courseId: "cs4300", name: "Midterm & Final", weightPercent: 35, earnedPercent: 90.5),

            // MATH 3010
            GradeCategoryWeight(id: "wt-math3010-ps", courseId: "math3010", name: "Problem Sets", weightPercent: 30, earnedPercent: 91.0),
            GradeCategoryWeight(id: "wt-math3010-exam", courseId: "math3010", name: "Exams", weightPercent: 70, earnedPercent: 87.3),

            // ENGL 2100
            GradeCategoryWeight(id: "wt-engl2100-drafts", courseId: "engl2100", name: "Drafts & Peer Reviews", weightPercent: 35, earnedPercent: 97.0),
            GradeCategoryWeight(id: "wt-engl2100-docs", courseId: "engl2100", name: "Major Technical Documents", weightPercent: 65, earnedPercent: 95.6),

            // CS 3500 (Archived Spring 2026)
            GradeCategoryWeight(id: "wt-cs3500-final", courseId: "cs3500", name: "Capstone & Projects", weightPercent: 100, earnedPercent: 92.5),
        ]

        let items: [GradeItem] = [
            GradeItem(
                id: "grd-cs4120-1",
                courseId: "cs4120",
                categoryId: "wt-cs4120-labs",
                title: "Lab 3: Adaptive SwiftUI Layouts",
                pointsEarned: 48,
                pointsPossible: 50,
                weightPercent: 10,
                gradedAt: date(dayOffset: -5, hour: 15, minute: 0, from: startOfToday),
                instructorFeedback: "Excellent hierarchy and clean accessibility labels.",
                classStatistics: ClassStatistics(meanPercent: 86.4, medianPercent: 88.0, highPercent: 100.0, lowPercent: 64.0)
            ),
            GradeItem(
                id: "grd-cs4120-2",
                courseId: "cs4120",
                categoryId: "wt-cs4120-exam",
                title: "Midterm Exam 1: Platform Architecture",
                pointsEarned: 90,
                pointsPossible: 100,
                weightPercent: 15,
                gradedAt: date(dayOffset: -14, hour: 11, minute: 20, from: startOfToday),
                instructorFeedback: "Strong lifecycle analysis; review background task scheduling details.",
                classStatistics: ClassStatistics(meanPercent: 81.5, medianPercent: 83.0, highPercent: 98.0, lowPercent: 55.0)
            ),
            GradeItem(
                id: "grd-cs4120-3",
                courseId: "cs4120",
                categoryId: "wt-cs4120-proj",
                title: "Mobile Navigation & Persistence Prototype",
                pointsEarned: nil,
                pointsPossible: 100,
                weightPercent: 15,
                gradedAt: nil,
                instructorFeedback: nil,
                classStatistics: nil // Not yet graded/available
            ),
            GradeItem(
                id: "grd-cs4300-1",
                courseId: "cs4300",
                categoryId: "wt-cs4300-labs",
                title: "Assignment 1: ER Modeling & Normal Forms",
                pointsEarned: 93,
                pointsPossible: 100,
                weightPercent: 15,
                gradedAt: date(dayOffset: -10, hour: 14, minute: 0, from: startOfToday),
                instructorFeedback: "Clean BCNF decomposition and foreign key constraints.",
                classStatistics: ClassStatistics(meanPercent: 84.2, medianPercent: 86.0, highPercent: 99.0, lowPercent: 61.0)
            ),
            GradeItem(
                id: "grd-math3010-1",
                courseId: "math3010",
                categoryId: "wt-math3010-exam",
                title: "Exam 1: Linear Systems & Determinants",
                pointsEarned: 87.3,
                pointsPossible: 100,
                weightPercent: 30,
                gradedAt: date(dayOffset: -12, hour: 16, minute: 30, from: startOfToday),
                instructorFeedback: "Solid row-reduction accuracy; double-check determinant sign flips.",
                classStatistics: ClassStatistics(meanPercent: 78.9, medianPercent: 80.5, highPercent: 97.0, lowPercent: 48.0)
            ),
            // Intentionally omitted/restricted classStatistics for ENGL 2100 so UI & tests never fabricate unavailable stats!
            GradeItem(
                id: "grd-engl2100-1",
                courseId: "engl2100",
                categoryId: "wt-engl2100-docs",
                title: "API Reference Documentation Brief",
                pointsEarned: 96,
                pointsPossible: 100,
                weightPercent: 25,
                gradedAt: date(dayOffset: -7, hour: 10, minute: 15, from: startOfToday),
                instructorFeedback: "Clear endpoint examples and error schema table.",
                classStatistics: nil
            ),
            GradeItem(
                id: "grd-cs3500-1",
                courseId: "cs3500",
                categoryId: "wt-cs3500-final",
                title: "Graph Shortest Paths Capstone",
                pointsEarned: 95,
                pointsPossible: 100,
                weightPercent: 30,
                gradedAt: date(dayOffset: -180, hour: 14, minute: 0, from: startOfToday),
                instructorFeedback: "Clean priority queue implementation and thorough test suite.",
                classStatistics: nil
            ),
        ]

        return (weights, items)
    }

    // MARK: - Class Sessions (Anchored around Today)

    private func buildClassSessions(from startOfToday: Date, now: Date) -> [ClassSession] {
        var sessions: [ClassSession] = []

        for dayOffset in -7...14 {
            let dayStart = calendar.date(byAdding: .day, value: dayOffset, to: startOfToday) ?? startOfToday
            let weekday = calendar.component(.weekday, from: dayStart) // 1 = Sun, 2 = Mon ... 7 = Sat

            if dayOffset == 0 {
                // Today always includes realistic finished-earlier-today classes AND remaining-later-today classes
                // during daytime/evening (while naturally yielding 0 remaining late at night after 21:15).
                sessions.append(ClassSession(
                    id: "cls-today-cs4300",
                    courseId: "cs4300",
                    courseCode: "CS 4300",
                    courseTitle: "Database Systems",
                    sessionType: "Lecture",
                    instructorName: "Prof. Marcus Sterling",
                    location: "WCM Hall 214",
                    startTime: date(dayOffset: 0, hour: 8, minute: 30, from: startOfToday),
                    endTime: date(dayOffset: 0, hour: 9, minute: 45, from: startOfToday),
                    notes: "Query plan cost estimation and composite index selectivity."
                ))
                sessions.append(ClassSession(
                    id: "cls-today-math3010",
                    courseId: "math3010",
                    courseCode: "MATH 3010",
                    courseTitle: "Linear Algebra",
                    sessionType: "Lecture",
                    instructorName: "Dr. Mei Chen",
                    location: "Morris Science 108",
                    startTime: date(dayOffset: 0, hour: 10, minute: 30, from: startOfToday),
                    endTime: date(dayOffset: 0, hour: 11, minute: 45, from: startOfToday),
                    notes: "Eigenspaces and matrix diagonalization examples."
                ))
                sessions.append(ClassSession(
                    id: "cls-today-engl2100",
                    courseId: "engl2100",
                    courseCode: "ENGL 2100",
                    courseTitle: "Technical Communication",
                    sessionType: "Workshop",
                    instructorName: "Prof. Hannah Miller",
                    location: "Wood Hall 302",
                    startTime: date(dayOffset: 0, hour: 13, minute: 30, from: startOfToday),
                    endTime: date(dayOffset: 0, hour: 14, minute: 45, from: startOfToday),
                    notes: "Proposal peer review workshop and executive summary clinic."
                ))
                sessions.append(ClassSession(
                    id: "cls-today-cs4120",
                    courseId: "cs4120",
                    courseCode: "CS 4120",
                    courseTitle: "Mobile Application Development",
                    sessionType: "Studio",
                    instructorName: "Dr. Elena Vance",
                    location: "WCM Engineering Lab 118",
                    startTime: date(dayOffset: 0, hour: 15, minute: 30, from: startOfToday),
                    endTime: date(dayOffset: 0, hour: 16, minute: 45, from: startOfToday),
                    notes: "Adaptive layouts, accessibility audits, and local state persistence."
                ))

                // If opened during early evening (16:30–20:59), schedule an evening Mobile Studio Lab
                // so remaining classes today and auto-hide of finished classes are both active.
                let nowHour = calendar.component(.hour, from: now)
                let nowMinute = calendar.component(.minute, from: now)
                let nowTotalMinutes = nowHour * 60 + nowMinute
                if nowTotalMinutes >= 16 * 60 + 30 && nowTotalMinutes < 21 * 60 {
                    let roundedStartMinutes = ((nowTotalMinutes + 44) / 15) * 15
                    let startHour = roundedStartMinutes / 60
                    let startMinute = roundedStartMinutes % 60
                    let endTotalMinutes = min(roundedStartMinutes + 75, 22 * 60 + 15)
                    let endHour = endTotalMinutes / 60
                    let endMinute = endTotalMinutes % 60
                    sessions.append(ClassSession(
                        id: "cls-today-cs4120-lab",
                        courseId: "cs4120",
                        courseCode: "CS 4120",
                        courseTitle: "Mobile Application Development",
                        sessionType: "Evening Device Lab",
                        instructorName: "Dr. Elena Vance",
                        location: "WCM Engineering Lab 118",
                        startTime: date(dayOffset: 0, hour: startHour, minute: startMinute, from: startOfToday),
                        endTime: date(dayOffset: 0, hour: endHour, minute: endMinute, from: startOfToday),
                        notes: "Hands-on iPhone & Android build testing and UI polish session."
                    ))
                }
                continue
            }

            // Regular MWF / TuTh schedule for surrounding days
            if weekday == 2 || weekday == 4 || weekday == 6 {
                sessions.append(ClassSession(
                    id: "cls-d\(dayOffset)-cs4300",
                    courseId: "cs4300",
                    courseCode: "CS 4300",
                    courseTitle: "Database Systems",
                    sessionType: "Lecture",
                    instructorName: "Prof. Marcus Sterling",
                    location: "WCM Hall 214",
                    startTime: date(dayOffset: dayOffset, hour: 8, minute: 30, from: startOfToday),
                    endTime: date(dayOffset: dayOffset, hour: 9, minute: 45, from: startOfToday),
                    notes: "Indexing, transactions, and query optimization."
                ))
                sessions.append(ClassSession(
                    id: "cls-d\(dayOffset)-math3010",
                    courseId: "math3010",
                    courseCode: "MATH 3010",
                    courseTitle: "Linear Algebra",
                    sessionType: "Lecture",
                    instructorName: "Dr. Mei Chen",
                    location: "Morris Science 108",
                    startTime: date(dayOffset: dayOffset, hour: 10, minute: 30, from: startOfToday),
                    endTime: date(dayOffset: dayOffset, hour: 11, minute: 45, from: startOfToday),
                    notes: "Vector spaces and spectral decomposition."
                ))
                sessions.append(ClassSession(
                    id: "cls-d\(dayOffset)-cs4120",
                    courseId: "cs4120",
                    courseCode: "CS 4120",
                    courseTitle: "Mobile Application Development",
                    sessionType: "Studio",
                    instructorName: "Dr. Elena Vance",
                    location: "WCM Engineering Lab 118",
                    startTime: date(dayOffset: dayOffset, hour: 15, minute: 30, from: startOfToday),
                    endTime: date(dayOffset: dayOffset, hour: 16, minute: 45, from: startOfToday),
                    notes: "SwiftUI and Jetpack Compose studio session."
                ))
            } else if weekday == 3 || weekday == 5 {
                sessions.append(ClassSession(
                    id: "cls-d\(dayOffset)-cs4120-lab",
                    courseId: "cs4120",
                    courseCode: "CS 4120",
                    courseTitle: "Mobile Application Development",
                    sessionType: "Lab",
                    instructorName: "Dr. Elena Vance",
                    location: "WCM Engineering Lab 118",
                    startTime: date(dayOffset: dayOffset, hour: 11, minute: 0, from: startOfToday),
                    endTime: date(dayOffset: dayOffset, hour: 12, minute: 15, from: startOfToday),
                    notes: "Weekly testing & architecture check-in lab."
                ))
                sessions.append(ClassSession(
                    id: "cls-d\(dayOffset)-engl2100",
                    courseId: "engl2100",
                    courseCode: "ENGL 2100",
                    courseTitle: "Technical Communication",
                    sessionType: "Seminar",
                    instructorName: "Prof. Hannah Miller",
                    location: "Wood Hall 302",
                    startTime: date(dayOffset: dayOffset, hour: 13, minute: 30, from: startOfToday),
                    endTime: date(dayOffset: dayOffset, hour: 14, minute: 45, from: startOfToday),
                    notes: "Technical proposal workshop and documentation clarity review."
                ))
            }
        }

        return sessions.sorted { $0.startTime < $1.startTime }
    }

    // MARK: - External Events

    private func buildExternalEvents(from startOfToday: Date) -> [ExternalEvent] {
        [
            ExternalEvent(
                id: "evt-today-acm",
                title: "UCM ACM Mobile Dev Meetup",
                category: "Student Organization",
                organizer: "UCM ACM Chapter",
                location: "Elliott Student Union 236",
                startTime: date(dayOffset: 0, hour: 18, minute: 0, from: startOfToday),
                endTime: date(dayOffset: 0, hour: 19, minute: 15, from: startOfToday),
                description: "Lightning demos of student iOS and Android projects plus pizza and Q&A with local alumni engineers."
            ),
            ExternalEvent(
                id: "evt-tom-db-sync",
                title: "CS 4300 Team Benchmark Sync",
                category: "Study Group",
                organizer: "Jordan Patel & Lab Team",
                location: "Kirkpatrick Library Room 214",
                startTime: date(dayOffset: 1, hour: 16, minute: 0, from: startOfToday),
                endTime: date(dayOffset: 1, hour: 17, minute: 0, from: startOfToday),
                description: "Compare composite B+ tree latency measurements and finalize report figures."
            ),
            ExternalEvent(
                id: "evt-plus3-career",
                title: "Engineering & CS Resume Clinic",
                category: "Career Services",
                organizer: "UCM Career & Life Design Center",
                location: "WCM Atrium",
                startTime: date(dayOffset: 3, hour: 12, minute: 30, from: startOfToday),
                endTime: date(dayOffset: 3, hour: 14, minute: 0, from: startOfToday),
                description: "15-minute drop-in technical resume reviews ahead of spring internship recruiting."
            ),
            ExternalEvent(
                id: "evt-past-study",
                title: "Linear Algebra Study Hour",
                category: "Study Session",
                organizer: "Math Tutoring Center",
                location: "Morris Science Commons",
                startTime: date(dayOffset: -1, hour: 15, minute: 0, from: startOfToday),
                endTime: date(dayOffset: -1, hour: 16, minute: 0, from: startOfToday),
                description: "Completed group review of Gram-Schmidt orthogonalization problems."
            ),
        ]
    }

    // MARK: - Notifications (Including duplicate updates for the same content for grouping!)

    private func buildNotifications(from startOfToday: Date, now: Date) -> [NotificationItem] {
        [
            // Duplicate pair 1: Same contentKey "content:cnt-cs4120-slides9"
            NotificationItem(
                id: "notif-cs4120-slides-2",
                courseId: "cs4120",
                contentKey: "content:cnt-cs4120-slides9",
                title: "Lecture 9 Slides Updated (v2)",
                message: "Dr. Elena Vance added presentationDetents and tab restoration slides to Lecture 9.",
                category: .content,
                timestamp: calendar.date(byAdding: .minute, value: -35, to: now) ?? date(dayOffset: 0, hour: 18, minute: 0, from: startOfToday),
                isImportant: false,
                defaultRead: false,
                target: .contentItem(courseId: "cs4120", contentItemId: "cnt-cs4120-slides9")
            ),
            NotificationItem(
                id: "notif-cs4120-slides-1",
                courseId: "cs4120",
                contentKey: "content:cnt-cs4120-slides9",
                title: "New Content Posted: Lecture 9 Slides",
                message: "Lecture 9 Slides: Navigation & Sheets is now available in Week 8 Content.",
                category: .content,
                timestamp: calendar.date(byAdding: .hour, value: -4, to: now) ?? date(dayOffset: 0, hour: 14, minute: 0, from: startOfToday),
                isImportant: false,
                defaultRead: false,
                target: .contentItem(courseId: "cs4120", contentItemId: "cnt-cs4120-slides9")
            ),

            // Duplicate pair 2: Same contentKey "activity:act-cs4300-a2"
            NotificationItem(
                id: "notif-cs4300-a2-2",
                courseId: "cs4300",
                contentKey: "activity:act-cs4300-a2",
                title: "Rubric Clarified: SQL Indexing Benchmark Report",
                message: "Prof. Marcus Sterling posted a rubric update requiring EXPLAIN ANALYZE evidence.",
                category: .announcement,
                timestamp: calendar.date(byAdding: .hour, value: -2, to: now) ?? date(dayOffset: 0, hour: 16, minute: 0, from: startOfToday),
                isImportant: true,
                defaultRead: false,
                target: .activity(courseId: "cs4300", activityId: "act-cs4300-a2")
            ),
            NotificationItem(
                id: "notif-cs4300-a2-1",
                courseId: "cs4300",
                contentKey: "activity:act-cs4300-a2",
                title: "Upcoming Deadline: SQL Indexing Benchmark Report",
                message: "Due in 3 days at 5:00 PM in Brightspace Assignment Dropbox.",
                category: .deadline,
                timestamp: date(dayOffset: -1, hour: 9, minute: 0, from: startOfToday),
                isImportant: true,
                defaultRead: false,
                target: .activity(courseId: "cs4300", activityId: "act-cs4300-a2")
            ),

            // Important Announcement
            NotificationItem(
                id: "notif-cs4120-ann",
                courseId: "cs4120",
                contentKey: "announcement:ann-cs4120-1",
                title: "Announcement: Architecture Checkpoint & Testing",
                message: "Verify Dynamic Type support and local JSON persistence before tonight's submission.",
                category: .announcement,
                timestamp: calendar.date(byAdding: .hour, value: -3, to: now) ?? date(dayOffset: 0, hour: 15, minute: 0, from: startOfToday),
                isImportant: true,
                defaultRead: false,
                target: .courseOverview(courseId: "cs4120")
            ),

            // Quiz Alert
            NotificationItem(
                id: "notif-cs4300-quiz3",
                courseId: "cs4300",
                contentKey: "activity:act-cs4300-quiz3",
                title: "Quiz 3 Closes Tomorrow",
                message: "Quiz 3: Transaction Isolation & MVCC is due tomorrow at 11:59 PM (30 min limit).",
                category: .quiz,
                timestamp: date(dayOffset: 0, hour: 8, minute: 0, from: startOfToday),
                isImportant: true,
                defaultRead: false,
                target: .activity(courseId: "cs4300", activityId: "act-cs4300-quiz3")
            ),

            // Pre-read Grade Notification
            NotificationItem(
                id: "notif-cs4120-grade-lab3",
                courseId: "cs4120",
                contentKey: "grade:grd-cs4120-1",
                title: "Grade Released: Lab 3 (48 / 50)",
                message: "Feedback from Dr. Elena Vance: Excellent hierarchy and clean accessibility labels.",
                category: .grade,
                timestamp: date(dayOffset: -5, hour: 15, minute: 5, from: startOfToday),
                isImportant: true,
                defaultRead: true,
                target: .courseGrades(courseId: "cs4120")
            ),

            // Pre-read Discussion Reply Notification
            NotificationItem(
                id: "notif-engl2100-disc",
                courseId: "engl2100",
                contentKey: "activity:act-engl2100-peer",
                title: "New Reply in Peer Review Discussion",
                message: "Maya Lin posted an API Migration Proposal draft awaiting your feedback.",
                category: .discussion,
                timestamp: date(dayOffset: -2, hour: 17, minute: 45, from: startOfToday),
                isImportant: false,
                defaultRead: true,
                target: .activity(courseId: "engl2100", activityId: "act-engl2100-peer")
            ),
        ]
    }
}
