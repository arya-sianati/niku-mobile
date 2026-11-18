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
        let moreDataByCourseId = buildMoreData()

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
            notifications: notifications,
            moreDataByCourseId: moreDataByCourseId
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
                instructorEmail: "evance.demo@ucmo.edu",
                credits: 3,
                currentPercentage: 94.2,
                letterGrade: "A",
                defaultColor: .cobalt,
                defaultFavorite: true,
                brightspaceCourseCode: "UCM-FA26-CS4120-01",
                classStatsPermitted: true,
                enabledMoreTools: [.groups, .checklists, .awards, .people, .deviceLabQueue],
                courseDescription: "Native iOS (SwiftUI) and Android (Jetpack Compose) architecture, offline-first persistence, accessibility, concurrency, and responsive UI engineering.",
                syllabusContentId: "cnt-cs4120-syllabus"
            ),
            Course(
                id: "cs4300",
                termId: "term-fall-2026",
                code: "CS 4300",
                title: "Database Systems",
                section: "02",
                instructorName: "Prof. Marcus Sterling",
                instructorEmail: "msterling.demo@ucmo.edu",
                credits: 3,
                currentPercentage: 91.0,
                letterGrade: "A-",
                defaultColor: .emerald,
                defaultFavorite: true,
                brightspaceCourseCode: "UCM-FA26-CS4300-02",
                classStatsPermitted: true,
                enabledMoreTools: [.groups, .surveys, .people, .sqlSandbox],
                courseDescription: "Relational algebra, B+ tree indexing, query optimization, transaction isolation, MVCC concurrency control, and distributed storage engines.",
                syllabusContentId: "cnt-cs4300-syllabus"
            ),
            Course(
                id: "math3010",
                termId: "term-fall-2026",
                code: "MATH 3010",
                title: "Linear Algebra",
                section: "01",
                instructorName: "Dr. Mei Chen",
                instructorEmail: "mchen.demo@ucmo.edu",
                credits: 3,
                currentPercentage: 88.4,
                letterGrade: "B+",
                defaultColor: .violet,
                defaultFavorite: false,
                brightspaceCourseCode: "UCM-FA26-MATH3010-01",
                classStatsPermitted: false,
                enabledMoreTools: [.checklists, .surveys, .tutoringLab],
                courseDescription: "Vector spaces, linear transformations, eigenvalues and eigenvectors, orthogonality, singular value decomposition, and numerical applications.",
                syllabusContentId: "cnt-math3010-syllabus"
            ),
            Course(
                id: "engl2100",
                termId: "term-fall-2026",
                code: "ENGL 2100",
                title: "Technical Communication",
                section: "03",
                instructorName: "Prof. Hannah Miller",
                instructorEmail: "hmiller.demo@ucmo.edu",
                credits: 3,
                currentPercentage: 96.1,
                letterGrade: "A",
                defaultColor: .amber,
                defaultFavorite: false,
                brightspaceCourseCode: "UCM-FA26-ENGL2100-03",
                classStatsPermitted: true,
                enabledMoreTools: [.groups, .checklists, .surveys, .awards, .people, .writingCenter],
                courseDescription: "API documentation, engineering proposals, usability reporting, executive summaries, and structured technical presentations.",
                syllabusContentId: "cnt-engl2100-syllabus"
            ),
            // Spring 2026 Archived Courses
            Course(
                id: "cs3500",
                termId: "term-spring-2026",
                code: "CS 3500",
                title: "Software Engineering",
                section: "01",
                instructorName: "Dr. Priya Nair",
                instructorEmail: "pnair.demo@ucmo.edu",
                credits: 3,
                currentPercentage: 93.5,
                letterGrade: "A",
                defaultColor: .teal,
                defaultFavorite: false,
                brightspaceCourseCode: "UCM-SP26-CS3500-01",
                classStatsPermitted: true,
                enabledMoreTools: [.awards, .people],
                courseDescription: "Software architecture, agile delivery, automated testing, continuous integration, and modular service design."
            ),
            Course(
                id: "math2410",
                termId: "term-spring-2026",
                code: "MATH 2410",
                title: "Discrete Structures",
                section: "02",
                instructorName: "Dr. Robert Hayes",
                instructorEmail: "rhayes.demo@ucmo.edu",
                credits: 3,
                currentPercentage: 90.0,
                letterGrade: "A-",
                defaultColor: .rose,
                defaultFavorite: false,
                brightspaceCourseCode: "UCM-SP26-MATH2410-02",
                classStatsPermitted: false,
                enabledMoreTools: [.awards, .people],
                courseDescription: "Propositional logic, mathematical induction, combinatorics, recurrence relations, and graph theory."
            ),
        ]
    }

    // MARK: - Announcements
    // Valence API Compliance:
    // News / Announcements are fetched via GET /d2l/api/le/{version}/{orgUnitId}/news/
    // Each announcement item contains news details and attachments:
    // GET /d2l/api/le/{version}/{orgUnitId}/news/{newsItemId}/attachments/
    // Demo examples below are explicitly simulated and labeled as fictional for offline testing.

    private func buildAnnouncements(from startOfToday: Date, now: Date) -> [Announcement] {
        [
            // 1. Plain text announcement
            Announcement(
                id: "ann-cs4120-1",
                courseId: "cs4120",
                title: "[Fictional Demo] Architecture Checkpoint & Device Testing Guidelines",
                body: "Please verify that your SwiftUI navigation stack supports Dynamic Type up to Accessibility Large and keeps offline sample persistence decoupled from view code. Open lab support is available tonight in Room 412.",
                bodyHtml: nil,
                authorName: "Dr. Elena Vance",
                authorRole: "Instructor",
                publishedAt: calendar.date(byAdding: .hour, value: -2, to: now) ?? startOfToday,
                isPinned: true,
                attachments: [],
                isRead: true
            ),

            // 2. Formatted HTML announcement with inline links
            Announcement(
                id: "ann-cs4120-2",
                courseId: "cs4120",
                title: "[Fictional Demo] Midterm Project Demo Sign-ups & Guidelines",
                body: "Reserve a 10-minute presentation slot with your team before Friday at 5:00 PM. Review the evaluation rubric and submission checklist.",
                bodyHtml: """
                <p><b>Welcome to the Midterm Architecture Checkpoint!</b></p>
                <p>Please verify that your SwiftUI navigation stack conforms to the following guidelines:</p>
                <ul>
                    <li><b>Dynamic Type:</b> Scales seamlessly up to Accessibility Large.</li>
                    <li><b>Offline Persistence:</b> Keeps disk cache decoupled from views.</li>
                    <li><b>Error States:</b> Handles network drops gracefully without crashing.</li>
                </ul>
                <p>For more details, visit the <a href="https://brightspace.ucm.demo/cs4120/guidelines">UCM Mobile Lab Portal</a>.</p>
                <p><i>(Fictional demo data for Brightspace Valence news formatting)</i></p>
                """,
                authorName: "Dr. Elena Vance",
                authorRole: "Instructor",
                publishedAt: date(dayOffset: -1, hour: 11, minute: 30, from: startOfToday),
                isPinned: false,
                attachments: [],
                isRead: false
            ),

            // 3. PDF attachment announcement
            Announcement(
                id: "ann-cs4120-3",
                courseId: "cs4120",
                title: "[Fictional Demo] Final Milestone Rubric & Reference PDF",
                body: "The complete rubric for the final milestone is attached below as a PDF. Please review grading weights before starting sprint 4.",
                bodyHtml: "<p>The complete rubric for the final milestone is attached below. Review all grading weights before starting sprint 4.</p>",
                authorName: "Dr. Elena Vance",
                authorRole: "Instructor",
                publishedAt: date(dayOffset: -3, hour: 14, minute: 0, from: startOfToday),
                isPinned: false,
                attachments: [
                    AnnouncementAttachment(
                        id: "att-cs4120-rubric",
                        name: "CS4120_Final_Milestone_Rubric.pdf",
                        sizeBytes: 1048576,
                        type: "application/pdf",
                        url: "https://brightspace.ucm.demo/d2l/api/le/1.74/cs4120/news/attachments/CS4120_Final_Milestone_Rubric.pdf"
                    )
                ],
                isRead: true
            ),

            // 4. Image attachment announcement
            Announcement(
                id: "ann-cs4300-1",
                courseId: "cs4300",
                title: "[Fictional Demo] SQL Indexing Benchmark & Cluster Topology Diagram",
                body: "Attached is the distributed storage architecture diagram and query benchmark plan discussed in lecture today. Pay close attention to write quorum.",
                bodyHtml: "<p>Attached is the <b>distributed storage architecture diagram</b> and benchmark plan from lecture. Review the consensus leader election sequence.</p>",
                authorName: "Prof. Marcus Sterling",
                authorRole: "Instructor",
                publishedAt: date(dayOffset: 0, hour: 8, minute: 15, from: startOfToday),
                isPinned: true,
                attachments: [
                    AnnouncementAttachment(
                        id: "att-cs4300-topology",
                        name: "Cluster_Replication_Topology.png",
                        sizeBytes: 614400,
                        type: "image/png",
                        url: "https://brightspace.ucm.demo/d2l/api/le/1.74/cs4300/news/attachments/Cluster_Replication_Topology.png"
                    )
                ],
                isRead: true
            ),

            // Plain text reminder
            Announcement(
                id: "ann-cs4300-2",
                courseId: "cs4300",
                title: "[Fictional Demo] Quiz 3 Window Reminder",
                body: "The Transaction Isolation quiz closes tomorrow night. You have 30 minutes once started. Ensure a stable network connection.",
                bodyHtml: nil,
                authorName: "Prof. Marcus Sterling",
                authorRole: "Instructor",
                publishedAt: date(dayOffset: -2, hour: 11, minute: 0, from: startOfToday),
                isPinned: false,
                attachments: [],
                isRead: true
            ),

            // 5. Web resource announcement
            Announcement(
                id: "ann-math3010-1",
                courseId: "math3010",
                title: "[Fictional Demo] Eigenvalues Review & Interactive Visualizer",
                body: "Worked solutions for Characteristic Polynomials are posted under Week 8 Content. Use the attached web resource for interactive 2D/3D transformations.",
                bodyHtml: "<p>Worked solutions are available in Week 8 Content. Explore interactive eigenvector transformations via the <a href=\"https://brightspace.ucm.demo/math/visualizer\">Matrix Visualizer Tool</a>.</p>",
                authorName: "Dr. Mei Chen",
                authorRole: "Instructor",
                publishedAt: date(dayOffset: -1, hour: 16, minute: 45, from: startOfToday),
                isPinned: false,
                attachments: [
                    AnnouncementAttachment(
                        id: "att-math3010-web",
                        name: "Interactive Eigenvector Visualizer",
                        sizeBytes: 0,
                        type: "text/html",
                        url: "https://brightspace.ucm.demo/math/visualizer"
                    )
                ],
                isRead: true
            ),

            // Plain text exam topic
            Announcement(
                id: "ann-math3010-2",
                courseId: "math3010",
                title: "[Fictional Demo] Exam 2 Topics Sheet Posted",
                body: "Exam 2 covers Chapters 4 and 5 (vector spaces, basis, rank-nullity, and eigenvalues). Formula sheet is not permitted, but small integer matrices will be used.",
                bodyHtml: nil,
                authorName: "Dr. Mei Chen",
                authorRole: "Instructor",
                publishedAt: date(dayOffset: -4, hour: 13, minute: 0, from: startOfToday),
                isPinned: true,
                attachments: [],
                isRead: true
            ),

            // 6. Video link announcement (YouTube and video stream)
            Announcement(
                id: "ann-engl2100-1",
                courseId: "engl2100",
                title: "[Fictional Demo] Technical Presentation Delivery Walkthrough Video",
                body: "Watch the video guide on slide pacing, vocal delivery, and proposal structure before submitting your recorded team presentation.",
                bodyHtml: "<p>Watch this video walkthrough on effective technical proposal pitches before your team presentation: <a href=\"https://www.youtube.com/watch?v=kJQP7kiw5Fk\">Presentation Video</a>.</p>",
                authorName: "Prof. Hannah Miller",
                authorRole: "Instructor",
                publishedAt: date(dayOffset: -1, hour: 10, minute: 20, from: startOfToday),
                isPinned: false,
                attachments: [
                    AnnouncementAttachment(
                        id: "att-engl2100-video",
                        name: "Technical_Presentation_Delivery.mp4",
                        sizeBytes: 15728640,
                        type: "video/mp4",
                        url: "https://www.youtube.com/watch?v=kJQP7kiw5Fk"
                    )
                ],
                isRead: false
            ),

            Announcement(
                id: "ann-cs3500-1",
                courseId: "cs3500",
                title: "[Fictional Demo] Final Course Grades Posted (Spring 2026)",
                body: "Thank you for a strong semester in CS 3500. Final letter grades have been recorded in the registrar database.",
                bodyHtml: nil,
                authorName: "Dr. Priya Nair",
                authorRole: "Instructor",
                publishedAt: date(dayOffset: -180, hour: 14, minute: 0, from: startOfToday),
                isPinned: false,
                attachments: [],
                isRead: true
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
            ContentModule(id: "mod-cs4300-m5-sub", courseId: "cs4300", parentModuleId: "mod-cs4300-m5", title: "Isolation Assessments & Practice", summary: "Quick check quiz link and MVCC trace notes", sortOrder: 3),

            ContentModule(id: "mod-math3010-c5", courseId: "math3010", parentModuleId: nil, title: "Chapter 5: Eigenvalues & Diagonalization", summary: "Characteristic equations, eigenspaces, and similarity", sortOrder: 1),
            ContentModule(id: "mod-math3010-c5-sub", courseId: "math3010", parentModuleId: "mod-math3010-c5", title: "Exam 2 Proctored Prep", summary: "LockDown Browser check and worked eigenvalue proofs", sortOrder: 2),
            ContentModule(id: "mod-engl2100-u3", courseId: "engl2100", parentModuleId: nil, title: "Unit 3: Engineering Proposals & Specs", summary: "Audience analysis, executive summaries, and API docs", sortOrder: 1),
        ]

        let items: [ContentItem] = [
            ContentItem(
                id: "cnt-cs4120-syllabus",
                courseId: "cs4120",
                moduleId: "mod-cs4120-syllabus",
                title: "CS 4120 Course Syllabus & Policy Guide",
                kind: .pdf,
                summary: "Official course syllabus covering project milestones, grading policies, and technology requirements.",
                urlString: "https://example.edu/demo/cs4120/syllabus.pdf",
                durationOrSizeLabel: "1.4 MB • PDF",
                updatedAt: date(dayOffset: -30, hour: 9, minute: 0, from: startOfToday),
                defaultCompleted: true,
                bodyNotes: "Complete syllabus and academic honesty policy for Mobile Application Development."
            ),
            ContentItem(
                id: "cnt-cs4300-syllabus",
                courseId: "cs4300",
                moduleId: "mod-cs4300-syllabus",
                title: "CS 4300 Syllabus & Grading Policies",
                kind: .pdf,
                summary: "Official syllabus for Database Systems including lab schedules and grading breakdown.",
                urlString: "https://example.edu/demo/cs4300/syllabus.pdf",
                durationOrSizeLabel: "1.2 MB • PDF",
                updatedAt: date(dayOffset: -30, hour: 9, minute: 0, from: startOfToday),
                defaultCompleted: true,
                bodyNotes: "Course policies, textbook readings, and database project requirements."
            ),
            ContentItem(
                id: "cnt-math3010-syllabus",
                courseId: "math3010",
                moduleId: "mod-math3010-syllabus",
                title: "MATH 3010 Course Syllabus & Schedule",
                kind: .pdf,
                summary: "Linear Algebra syllabus, exam schedule, homework rules, and proctoring guidelines.",
                urlString: "https://example.edu/demo/math3010/syllabus.pdf",
                durationOrSizeLabel: "1.0 MB • PDF",
                updatedAt: date(dayOffset: -30, hour: 9, minute: 0, from: startOfToday),
                defaultCompleted: true,
                bodyNotes: "Vector spaces, exam weighting, and homework submission procedures."
            ),
            ContentItem(
                id: "cnt-engl2100-syllabus",
                courseId: "engl2100",
                moduleId: "mod-engl2100-syllabus",
                title: "ENGL 2100 Course Syllabus",
                kind: .pdf,
                summary: "Technical Communication syllabus covering peer reviews, proposals, and presentation rubrics.",
                urlString: "https://example.edu/demo/engl2100/syllabus.pdf",
                durationOrSizeLabel: "850 KB • PDF",
                updatedAt: date(dayOffset: -30, hour: 9, minute: 0, from: startOfToday),
                defaultCompleted: true,
                bodyNotes: "Course guidelines and peer review standards."
            ),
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
                defaultCompleted: false,
                bodyNotes: "Multi-page slide deck covering NavigationStack value routing, TabView badges, presentationDetents, and safe-area insets."
            ),
            ContentItem(
                id: "cnt-cs4120-video",
                courseId: "cs4120",
                moduleId: "mod-cs4120-w8-sub",
                title: "Walkthrough: Decoupling Store State from Views",
                kind: .video,
                summary: "Recorded coding walkthrough demonstrating pure Swift domain engines and cross-platform Swift Testing.",
                urlString: "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                durationOrSizeLabel: "9:56 • MP4 Video",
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
                defaultCompleted: false,
                bodyNotes: """
                # Lab 6 Specification: Offline JSON Persistence

                ## 1. Architecture Goals
                - Keep domain models and business logic in pure Foundation files so `swift test` validates rules deterministically on Linux.
                - Separate local Planner completion checkboxes from Brightspace submission state so students never confuse a personal checkmark with an LMS submission.

                ## 2. Fresh-Launch vs In-Session Rules
                - **Calendar Selected Date**: Persists while switching tabs in-session, resets to Today on fresh app launch.
                - **Updates Filter**: Starts on `Unread` on fresh launch, persists in-session.
                - **Planner Segment**: Persists across launches (`To-Do` or `Calendar`).

                ## 3. Caching & Storage Locations
                - Store persisted user state in `Application Support/Niku/niku_persisted_state_v1.json`.
                - Store generated demo PDFs and video assets inside `Caches/NikuViewerCache/` so Settings -> Clear Cache cleanly reclaims storage.

                ## 4. Verification Checklist
                - Encode and decode full `NikuPersistedState` round-trip without timestamp drift.
                - Verify `ReminderScheduler` never schedules a notification at or after a task's deadline and shifts around quiet hours (10:00 PM – 7:00 AM).
                """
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
                defaultCompleted: true,
                bodyNotes: "B+ tree insertion splits, leaf sibling pointers, and composite index column ordering."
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
                defaultCompleted: false,
                bodyNotes: """
                # Snapshot Isolation & Write Skew

                ## Overview
                Multi-Version Concurrency Control (MVCC) lets readers observe a consistent snapshot of the database without blocking writers.

                ## Key Anomalies to Watch
                1. **Dirty Reads**: Prevented under Read Committed and higher levels.
                2. **Non-Repeatable Reads**: Prevented under Snapshot Isolation because each transaction reads from a fixed commit timestamp.
                3. **Write Skew**: Can occur under Snapshot Isolation when two concurrent transactions read an overlapping precondition and update disjoint rows.

                ## When Serializable Is Needed
                Use `SERIALIZABLE` (SSI in PostgreSQL) whenever business invariants span multiple rows checked before mutation.
                """
            ),
            ContentItem(
                id: "cnt-cs4300-quizlink",
                courseId: "cs4300",
                moduleId: "mod-cs4300-m5-sub",
                title: "Quiz 3 Launch Link: Transaction Isolation & MVCC",
                kind: .quizLink,
                summary: "Direct link to Quiz 3 activity details and interactive Brightspace Web demo quiz.",
                urlString: "https://brightspace.ucm.demo/cs4300/quiz3",
                durationOrSizeLabel: "30 min • Quiz",
                updatedAt: date(dayOffset: 0, hour: 8, minute: 0, from: startOfToday),
                defaultCompleted: false,
                linkedActivityId: "act-cs4300-quiz3"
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
                defaultCompleted: false,
                bodyNotes: "Step-by-step characteristic polynomial factorizations and eigenbasis verification."
            ),
            ContentItem(
                id: "cnt-math3010-exam-link",
                courseId: "math3010",
                moduleId: "mod-math3010-c5-sub",
                title: "Exam 2 Portal (Respondus LockDown Browser Required)",
                kind: .quizLink,
                summary: "Proctored assessment notice and Exam 2 details.",
                urlString: "https://brightspace.ucm.demo/math3010/exam2",
                durationOrSizeLabel: "75 min • Proctored",
                updatedAt: date(dayOffset: -2, hour: 13, minute: 0, from: startOfToday),
                defaultCompleted: false,
                linkedActivityId: "act-math3010-exam2",
                requiresLockDownBrowser: true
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
                defaultCompleted: true,
                bodyNotes: """
                # Executive Summary Structure Checklist

                - **Problem Statement**: State the operational bottleneck in 2 crisp sentences.
                - **Proposed Solution**: Summarize architecture impact without burying readers in low-level implementation details.
                - **Resource & Timeline Estimate**: Include engineering weeks, risks, and rollback plan.
                - **Measurable Outcomes**: Cite concrete latency, reliability, or cost targets.
                """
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
                brightspaceStatus: .notSubmitted,
                referenceAttachments: [
                    ReferenceAttachment(
                        id: "att-math3010-hw6",
                        title: "Worksheet 6 Reference Formula Sheet",
                        kind: .pdf,
                        urlString: "https://example.edu/demo/math3010/ws6-formulas.pdf",
                        durationOrSizeLabel: "1.1 MB • PDF",
                        summary: "Projection formulas and orthogonality checklist.",
                        bodyNotes: "Gram-Schmidt projection identities and normal equations."
                    ),
                ],
                gradeItemId: "grd-math3010-2"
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
                brightspaceStatus: .notSubmitted,
                referenceAttachments: [
                    ReferenceAttachment(
                        id: "att-cs4120-poc-rubric",
                        title: "Prototype Architecture Grading Rubric",
                        kind: .pdf,
                        urlString: "https://example.edu/demo/cs4120/poc-rubric.pdf",
                        durationOrSizeLabel: "820 KB • PDF",
                        summary: "Detailed scoring breakdown for navigation, persistence, and unit tests.",
                        bodyNotes: "Rubric expectations for pure domain architecture and SwiftUI views."
                    ),
                    ReferenceAttachment(
                        id: "att-cs4120-poc-spec",
                        title: "Persistence & State Rules Spec",
                        kind: .document,
                        urlString: "https://example.edu/demo/cs4120/persistence-spec.md",
                        durationOrSizeLabel: "42 KB • Notes",
                        summary: "Summary of fresh-launch vs in-session persistence guarantees.",
                        bodyNotes: """
                        # Prototype Persistence Checklist
                        - Store Planner segment, To-Do grouping, course colors/favorites, and drafts in Application Support JSON.
                        - Reset Calendar selected date to Today and Updates filter to Unread on fresh launch.
                        - Keep manual Planner completions strictly separate from Brightspace submission records.
                        """
                    ),
                ],
                gradeItemId: "grd-cs4120-3"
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
                ),
                gradeItemId: "grd-cs4300-2",
                allowsResubmission: true,
                resubmissionPolicyNote: "Resubmission permitted: Uploading a revised query trace will replace your earlier submission prior to the deadline."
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
                quizAttemptsAllowed: 1,
                quizWebURL: "https://brightspace.ucm.demo/cs4300/quiz3",
                gradeItemId: "grd-cs4300-3"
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
                brightspaceStatus: .notSubmitted,
                allowsResubmission: false,
                resubmissionPolicyNote: "Single submission policy: Only one submission attempt is permitted for this benchmark assessment."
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

            Activity(
                id: "act-engl2100-memo",
                courseId: "engl2100",
                title: "Weekly Engineering Reflection Memo",
                type: .assignment,
                dueDate: date(dayOffset: 4, hour: 17, minute: 0, from: startOfToday),
                instructions: "Type a short 250-word text reflection summarizing this week's progress on your API proposal.",
                pointsPossible: 15,
                locationOrMode: "Brightspace Text Box Only",
                brightspaceStatus: .notSubmitted,
                submissionType: .textOnly
            ),

            Activity(
                id: "act-math3010-quiz-paper",
                courseId: "math3010",
                title: "In-Class Linear Algebra Paper Quiz",
                type: .assignment,
                dueDate: date(dayOffset: 6, hour: 11, minute: 30, from: startOfToday),
                instructions: "Paper quiz distributed and collected in person. No online upload required.",
                pointsPossible: 20,
                locationOrMode: "In Person / On Paper",
                brightspaceStatus: .notSubmitted,
                submissionType: .onPaper
            ),

            // DUE IN +8 DAYS (Next Week for horizontal week swipe testing!)
            Activity(
                id: "act-math3010-exam2",
                courseId: "math3010",
                title: "Midterm Exam 2: Vector Spaces & Eigenvalues",
                type: .exam,
                dueDate: date(dayOffset: 8, hour: 10, minute: 30, from: startOfToday),
                instructions: "Proctored exam requiring Respondus LockDown Browser (or in-person seating in Morris Science 108). Standard mobile browsers are blocked by UCM exam proctoring settings.",
                pointsPossible: 150,
                locationOrMode: "Morris Science 108 / Respondus LockDown Browser",
                brightspaceStatus: .notSubmitted,
                quizTimeLimitMinutes: 75,
                quizAttemptsAllowed: 1,
                requiresLockDownBrowser: true,
                quizWebURL: "https://brightspace.ucm.demo/math3010/exam2"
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
                brightspaceStatus: .notSubmitted,
                referenceAttachments: [
                    ReferenceAttachment(
                        id: "att-engl2100-prop-guide",
                        title: "Executive Summary Structure Checklist",
                        kind: .document,
                        urlString: "https://example.edu/demo/engl2100/exec-summary-checklist.docx",
                        durationOrSizeLabel: "310 KB • Document",
                        summary: "Rubric checklist for engineering proposals.",
                        bodyNotes: "Verify problem framing, budget table, risk matrix, and measurable milestones."
                    ),
                ]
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
                ),
                gradeItemId: "grd-cs4120-1"
            ),

            // ARCHIVED SPRING 2026 ITEM
            Activity(
                id: "act-cs3500-final",
                courseId: "cs3500",
                title: "Software Architecture & Testing Capstone",
                type: .project,
                dueDate: date(dayOffset: -185, hour: 23, minute: 59, from: startOfToday),
                instructions: "Design modular service boundaries, CI workflows, and automated integration test suites.",
                pointsPossible: 100,
                locationOrMode: "Brightspace Archive",
                brightspaceStatus: .graded(
                    submittedAt: date(dayOffset: -185, hour: 21, minute: 5, from: startOfToday),
                    score: 95,
                    maxScore: 100,
                    feedback: "Clean modular interfaces and thorough integration test suite."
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
            GradeCategoryWeight(id: "wt-cs3500-final", courseId: "cs3500", name: "Capstone & Projects", weightPercent: 100, earnedPercent: 93.5),
        ]

        let items: [GradeItem] = [
            GradeItem(
                id: "grd-cs4120-0",
                courseId: "cs4120",
                categoryId: "wt-cs4120-labs",
                title: "Lab 2: State & Navigation Flows",
                pointsEarned: 47,
                pointsPossible: 50,
                weightPercent: 10,
                gradedAt: date(dayOffset: -21, hour: 14, minute: 0, from: startOfToday),
                instructorFeedback: "Well-structured view hierarchy.",
                classStatistics: ClassStatistics(meanPercent: 85.0, medianPercent: 86.0, highPercent: 100.0, lowPercent: 60.0),
                classStatsPermitted: true
            ),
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
                classStatistics: ClassStatistics(meanPercent: 86.4, medianPercent: 88.0, highPercent: 100.0, lowPercent: 64.0),
                classStatsPermitted: true,
                linkedActivityId: "act-cs4120-lab3"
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
                classStatistics: ClassStatistics(meanPercent: 81.5, medianPercent: 83.0, highPercent: 98.0, lowPercent: 55.0),
                classStatsPermitted: true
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
                classStatistics: nil,
                classStatsPermitted: false,
                linkedActivityId: "act-cs4120-poc"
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
                classStatistics: ClassStatistics(meanPercent: 84.2, medianPercent: 86.0, highPercent: 99.0, lowPercent: 61.0),
                classStatsPermitted: true
            ),
            GradeItem(
                id: "grd-cs4300-2",
                courseId: "cs4300",
                categoryId: "wt-cs4300-labs",
                title: "Lab 4: Query Plan Trace Check-in",
                pointsEarned: nil,
                pointsPossible: 20,
                weightPercent: 5,
                gradedAt: nil,
                instructorFeedback: nil,
                classStatistics: nil,
                classStatsPermitted: false,
                linkedActivityId: "act-cs4300-lab4"
            ),
            GradeItem(
                id: "grd-cs4300-3",
                courseId: "cs4300",
                categoryId: "wt-cs4300-quiz",
                title: "Quiz 3: Transaction Isolation & MVCC",
                pointsEarned: nil,
                pointsPossible: 30,
                weightPercent: 10,
                gradedAt: nil,
                instructorFeedback: nil,
                classStatistics: nil,
                classStatsPermitted: false,
                linkedActivityId: "act-cs4300-quiz3"
            ),
            // Intentionally omitted/restricted classStatistics for MATH 3010 so UI & tests verify instructor restriction!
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
                classStatistics: nil,
                classStatsPermitted: false
            ),
            GradeItem(
                id: "grd-math3010-2",
                courseId: "math3010",
                categoryId: "wt-math3010-ps",
                title: "Worksheet 6: Orthogonal Projections",
                pointsEarned: nil,
                pointsPossible: 40,
                weightPercent: 10,
                gradedAt: nil,
                instructorFeedback: nil,
                classStatistics: nil,
                classStatsPermitted: false,
                linkedActivityId: "act-math3010-hw6"
            ),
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
                classStatistics: ClassStatistics(meanPercent: 89.1, medianPercent: 90.0, highPercent: 98.5, lowPercent: 74.0),
                classStatsPermitted: true
            ),
            GradeItem(
                id: "grd-engl2100-2",
                courseId: "engl2100",
                categoryId: "wt-engl2100-drafts",
                title: "Usability Critique Memo",
                pointsEarned: 97,
                pointsPossible: 100,
                weightPercent: 15,
                gradedAt: date(dayOffset: -16, hour: 9, minute: 45, from: startOfToday),
                instructorFeedback: "Concise executive takeaway.",
                classStatistics: ClassStatistics(meanPercent: 88.4, medianPercent: 89.5, highPercent: 98.0, lowPercent: 71.0),
                classStatsPermitted: true
            ),
            GradeItem(
                id: "grd-cs3500-1",
                courseId: "cs3500",
                categoryId: "wt-cs3500-final",
                title: "Software Architecture & Testing Capstone",
                pointsEarned: 95,
                pointsPossible: 100,
                weightPercent: 30,
                gradedAt: date(dayOffset: -180, hour: 14, minute: 0, from: startOfToday),
                instructorFeedback: "Clean modular interfaces and thorough integration test suite.",
                classStatistics: ClassStatistics(meanPercent: 85.4, medianPercent: 87.0, highPercent: 98.0, lowPercent: 64.0),
                classStatsPermitted: true,
                linkedActivityId: "act-cs3500-final"
            ),
        ]

        return (weights, items)
    }

    // MARK: - Class Sessions (Anchored around Today)

    private func buildClassSessions(from startOfToday: Date, now: Date) -> [ClassSession] {
        var sessions: [ClassSession] = []

        for dayOffset in -84...84 {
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
                target: .announcement(courseId: "cs4120", announcementId: "ann-cs4120-1")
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
                target: .courseGrades(courseId: "cs4120", activityId: "act-cs4120-lab3")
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
                target: .discussion(courseId: "engl2100", topicId: "act-engl2100-peer", threadId: "thread-engl-1")
            ),
        ]
    }

    // MARK: - Course-Specific Adaptive More Data

    private func buildMoreData() -> [String: CourseMoreData] {
        [
            "cs4120": CourseMoreData(
                groups: [
                    CourseGroupInfo(
                        id: "grp-cs4120-1",
                        groupName: "Mobile Pod 4 — Team Niku",
                        topic: "Offline-First Academic Planner Architecture",
                        members: ["Jordan Patel (You)", "Maya Lin", "Devon Brooks"]
                    ),
                ],
                checklistItems: [
                    CourseChecklistItem(id: "chk-cs4120-1", title: "Verify Linux Swift Testing coverage", detail: "Ensure all pure domain helpers run cleanly via `swift test`.", defaultChecked: true),
                    CourseChecklistItem(id: "chk-cs4120-2", title: "Audit Dynamic Type scaling", detail: "Check Course Overview and Task Detail at Accessibility Large.", defaultChecked: false),
                    CourseChecklistItem(id: "chk-cs4120-3", title: "Confirm physical iPhone USB sideload", detail: "Test Demo Mode launch and tab persistence.", defaultChecked: false),
                ],
                awards: [
                    CourseAward(id: "awd-cs4120-1", title: "Clean Architecture Architect", criteria: "Score 90%+ on Lab 3 & Midterm Exam 1", earned: true, earnedDateLabel: "Earned earlier this term"),
                    CourseAward(id: "awd-cs4120-2", title: "Zero-Regression Tester", criteria: "Pass full prototype milestone suite", earned: false, earnedDateLabel: "In Progress"),
                ],
                people: [
                    CoursePerson(id: "ppl-cs4120-1", name: "Dr. Elena Vance", role: "Instructor", email: "evance.demo@ucmo.edu"),
                    CoursePerson(id: "ppl-cs4120-2", name: "Samir Kulkarni", role: "Graduate TA", email: "skulkarni.demo@ucmo.edu"),
                    CoursePerson(id: "ppl-cs4120-3", name: "Jordan Patel", role: "Student (You)", email: "jordan.patel@ucmo.edu"),
                    CoursePerson(id: "ppl-cs4120-4", name: "Maya Lin", role: "Student", email: "mlin.demo@ucmo.edu"),
                    CoursePerson(id: "ppl-cs4120-5", name: "Devon Brooks", role: "Student", email: "dbrooks.demo@ucmo.edu"),
                ],
                specialtyTools: [
                    CourseToolSpecialtyInfo(
                        id: "spc-cs4120-lab",
                        tool: .deviceLabQueue,
                        headline: "WCM 118 Physical Device Bench",
                        details: "Check out physical iOS and Android test handsets during open lab hours.",
                        highlights: [
                            "iPhone 16 Pro (iOS 18+) — Station A",
                            "Pixel 8 / Moto G Play (Android 14) — Station B",
                            "Open Lab Hours: Mon–Thu 4:00 PM – 8:00 PM",
                        ]
                    ),
                ]
            ),
            "cs4300": CourseMoreData(
                groups: [
                    CourseGroupInfo(
                        id: "grp-cs4300-1",
                        groupName: "DB Benchmark Group B",
                        topic: "Composite B+ Tree Selectivity Study",
                        members: ["Jordan Patel (You)", "Alex Rivera", "Rohan Mehta"]
                    ),
                ],
                surveys: [
                    CourseSurvey(
                        id: "srv-cs4300-mid",
                        title: "Mid-Semester Query Lab Pace Survey",
                        prompt: "How is the pacing of PostgreSQL indexing and concurrency labs?",
                        options: ["Just right", "Slightly fast — want more trace examples", "Could move faster"],
                        closesLabel: "Open this week"
                    ),
                ],
                people: [
                    CoursePerson(id: "ppl-cs4300-1", name: "Prof. Marcus Sterling", role: "Instructor", email: "msterling.demo@ucmo.edu"),
                    CoursePerson(id: "ppl-cs4300-2", name: "Jordan Patel", role: "Student (You)", email: "jordan.patel@ucmo.edu"),
                    CoursePerson(id: "ppl-cs4300-3", name: "Alex Rivera", role: "Student", email: "arivera.demo@ucmo.edu"),
                    CoursePerson(id: "ppl-cs4300-4", name: "Rohan Mehta", role: "Student", email: "rmehta.demo@ucmo.edu"),
                ],
                specialtyTools: [
                    CourseToolSpecialtyInfo(
                        id: "spc-cs4300-sql",
                        tool: .sqlSandbox,
                        headline: "Enrollment Benchmark Schema Reference",
                        details: "Quick reference for tables used in Lab 4 and the SQL Indexing Benchmark.",
                        highlights: [
                            "enrollments(id PK, student_id, course_id, term_code, enrolled_at)",
                            "Suggested index: CREATE INDEX idx_enr_term_course ON enrollments(term_code, course_id)",
                            "Use EXPLAIN (ANALYZE, BUFFERS) to capture heap hit counts",
                        ]
                    ),
                ]
            ),
            "math3010": CourseMoreData(
                checklistItems: [
                    CourseChecklistItem(id: "chk-math3010-1", title: "Review Gram-Schmidt worksheet corrections", detail: "Verify unit-length normalization step.", defaultChecked: false),
                    CourseChecklistItem(id: "chk-math3010-2", title: "Install Respondus LockDown Browser on laptop", detail: "Required before Exam 2 proctoring window.", defaultChecked: true),
                ],
                surveys: [
                    CourseSurvey(
                        id: "srv-math3010-review",
                        title: "Exam 2 Review Session Topic Poll",
                        prompt: "Which Chapter 5 topic would you like prioritized during Friday's review?",
                        options: ["Characteristic polynomials & multiplicity", "Diagonalization & eigenspace bases", "Orthogonal diagonalization"],
                        closesLabel: "Closes Friday 9:00 AM"
                    ),
                ],
                specialtyTools: [
                    CourseToolSpecialtyInfo(
                        id: "spc-math3010-tutor",
                        tool: .tutoringLab,
                        headline: "Morris Science Math Help Center",
                        details: "Drop-in peer & faculty assistance for Linear Algebra problem sets.",
                        highlights: [
                            "Location: Morris Science Room 114",
                            "Drop-in Hours: Mon–Thu 1:00 PM – 5:00 PM",
                            "Bring step-by-step row-reduction work for fastest feedback",
                        ]
                    ),
                ]
            ),
            "engl2100": CourseMoreData(
                groups: [
                    CourseGroupInfo(
                        id: "grp-engl2100-1",
                        groupName: "Peer Review Pair 7",
                        topic: "API Migration Proposal Critique",
                        members: ["Jordan Patel (You)", "Maya Lin"]
                    ),
                ],
                checklistItems: [
                    CourseChecklistItem(id: "chk-engl2100-1", title: "Complete peer review checklist for Maya Lin", detail: "Post constructive feedback in Discussion Board.", defaultChecked: false),
                    CourseChecklistItem(id: "chk-engl2100-2", title: "Finalize executive budget summary table", detail: "Keep page 1 scannable in under 60 seconds.", defaultChecked: false),
                ],
                surveys: [
                    CourseSurvey(
                        id: "srv-engl2100-style",
                        title: "Preferred Style Guide Check-in",
                        prompt: "Which technical documentation style guide are you targeting for your final proposal?",
                        options: ["IEEE Engineering Style", "Google Developer Documentation Style", "Microsoft Writing Style Guide"],
                        closesLabel: "Open until project deadline"
                    ),
                ],
                awards: [
                    CourseAward(id: "awd-engl2100-1", title: "Crystal Clear Brief", criteria: "95%+ on API Reference Documentation Brief", earned: true, earnedDateLabel: "Earned last week"),
                ],
                people: [
                    CoursePerson(id: "ppl-engl2100-1", name: "Prof. Hannah Miller", role: "Instructor", email: "hmiller.demo@ucmo.edu"),
                    CoursePerson(id: "ppl-engl2100-2", name: "Jordan Patel", role: "Student (You)", email: "jordan.patel@ucmo.edu"),
                    CoursePerson(id: "ppl-engl2100-3", name: "Maya Lin", role: "Peer Partner", email: "mlin.demo@ucmo.edu"),
                ],
                specialtyTools: [
                    CourseToolSpecialtyInfo(
                        id: "spc-engl2100-writing",
                        tool: .writingCenter,
                        headline: "UCM Technical Writing & Peer Center",
                        details: "Book 25-minute proposal clarity and executive-summary consultations.",
                        highlights: [
                            "Location: Wood Hall 210 & Virtual Demo",
                            "Focus: Conciseness, risk matrices, and executive framing",
                        ]
                    ),
                ]
            ),
            "cs3500": CourseMoreData(
                awards: [
                    CourseAward(id: "awd-cs3500-1", title: "Software Engineering Honors", criteria: "95/100 on Software Architecture & Testing Capstone", earned: true, earnedDateLabel: "Spring 2026"),
                ],
                people: [
                    CoursePerson(id: "ppl-cs3500-1", name: "Dr. Priya Nair", role: "Instructor", email: "pnair.demo@ucmo.edu"),
                    CoursePerson(id: "ppl-cs3500-2", name: "Jordan Patel", role: "Student (You)", email: "jordan.patel@ucmo.edu"),
                ]
            ),
            "math2410": CourseMoreData(
                awards: [
                    CourseAward(id: "awd-math2410-1", title: "Proof Foundations Completion", criteria: "Completed Discrete Structures", earned: true, earnedDateLabel: "Spring 2026"),
                ],
                people: [
                    CoursePerson(id: "ppl-math2410-1", name: "Dr. Robert Hayes", role: "Instructor", email: "rhayes.demo@ucmo.edu"),
                    CoursePerson(id: "ppl-math2410-2", name: "Jordan Patel", role: "Student (You)", email: "jordan.patel@ucmo.edu"),
                ]
            ),
        ]
    }
}
