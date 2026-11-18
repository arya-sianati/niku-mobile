package com.niku.app.data

import com.niku.app.model.AcademicNotification
import com.niku.app.model.AcademicTask
import com.niku.app.model.Announcement
import com.niku.app.model.AnnouncementAttachment
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.ClassSession
import com.niku.app.model.ContentItem
import com.niku.app.model.ContentType
import com.niku.app.model.Course
import com.niku.app.model.CourseAward
import com.niku.app.model.CourseChecklistItem
import com.niku.app.model.CourseColorToken
import com.niku.app.model.CourseGroupInfo
import com.niku.app.model.CourseModule
import com.niku.app.model.CourseMoreToolKind
import com.niku.app.model.CourseMoreToolsBundle
import com.niku.app.model.CoursePerson
import com.niku.app.model.CourseSpecificTool
import com.niku.app.model.CourseSubmodule
import com.niku.app.model.CourseSurvey
import com.niku.app.model.DeepLinkTarget
import com.niku.app.model.DiscussionPostReply
import com.niku.app.model.DiscussionReply
import com.niku.app.model.DiscussionThread
import com.niku.app.model.SubmissionType
import com.niku.app.model.DiscussionTopic
import com.niku.app.model.ExternalEvent
import com.niku.app.model.GradeCategoryWeight
import com.niku.app.model.GradeClassStats
import com.niku.app.model.GradeItem
import com.niku.app.model.InstitutionConfig
import com.niku.app.model.NotificationCategory
import com.niku.app.model.RubricCriterion
import com.niku.app.model.TaskAttachment
import com.niku.app.model.TaskKind
import com.niku.app.model.Term
import com.niku.app.util.DateMath
import java.util.Calendar
import java.util.TimeZone

/**
 * Sample UCM academic repository anchored relative to the live [referenceNowMillis]
 * so overdue, today, and upcoming dates remain realistic on any day.
 */
class DemoAcademicRepository(
    private val institution: InstitutionConfig = InstitutionConfig.UCM,
    private val timeZone: TimeZone = DateMath.defaultTimeZone()
) : AcademicDataProvider {

    override fun loadSnapshot(referenceNowMillis: Long): AcademicSnapshot {
        val today = DateMath.dayKeyFor(referenceNowMillis, timeZone)

        fun dueAt(dayOffset: Int, hour: Int, minute: Int): Long {
            val day = DateMath.addDays(today, dayOffset, timeZone)
            return DateMath.atTimeMillis(day, hour, minute, 0, 0, timeZone)
        }

        fun hoursAgo(hours: Long): Long = referenceNowMillis - hours * 60L * 60L * 1000L

        val terms = listOf(
            Term(
                id = "term-fall-2026",
                name = "Fall 2026",
                isCurrent = true,
                isArchived = false
            ),
            Term(
                id = "term-spring-2026",
                name = "Spring 2026",
                isCurrent = false,
                isArchived = true
            )
        )

        val courses = listOf(
            Course(
                id = "cs-4120",
                termId = "term-fall-2026",
                code = "CS 4120",
                title = "Mobile Application Development",
                instructor = "Dr. Elena Vance",
                instructorEmail = "evance.demo@ucmo.edu",
                description = "Architecture, state management, and implementation of high-performance native Android and iOS mobile applications.",
                startDate = "Aug 24, 2026",
                endDate = "Dec 18, 2026",
                credits = 3,
                currentGradePercent = 94.2,
                letterGrade = "A",
                defaultColorToken = CourseColorToken.COBALT,
                defaultFavorite = true,
                syllabusContentItemId = "item-cs4120-syllabus",
                gradingPolicyNote = "Labs & Assignments 35%, Quizzes 15%, Midterm Exam 20%, Capstone Project 30%. Late work accepted within 48h with 10%/day deduction.",
                classStatsPermitted = true,
                classStats = GradeClassStats(
                    classAveragePercent = 86.5,
                    classMedianPercent = 88.0,
                    highPercent = 99.1,
                    lowPercent = 68.4
                )
            ),
            Course(
                id = "cs-4300",
                termId = "term-fall-2026",
                code = "CS 4300",
                title = "Database Systems",
                instructor = "Prof. Marcus Sterling",
                instructorEmail = "msterling.demo@ucmo.edu",
                description = "Relational query languages, index architectures, storage engines, and ACID transaction isolation.",
                startDate = "Aug 24, 2026",
                endDate = "Dec 18, 2026",
                credits = 3,
                currentGradePercent = 91.0,
                letterGrade = "A-",
                defaultColorToken = CourseColorToken.EMERALD,
                defaultFavorite = true,
                syllabusContentItemId = "item-cs4300-syllabus",
                gradingPolicyNote = "SQL Labs 30%, Quizzes 15%, Exams 35%, Term Project 20%.",
                classStatsPermitted = true,
                classStats = GradeClassStats(
                    classAveragePercent = 83.8,
                    classMedianPercent = 85.2,
                    highPercent = 97.5,
                    lowPercent = 64.0
                )
            ),
            Course(
                id = "math-3010",
                termId = "term-fall-2026",
                code = "MATH 3010",
                title = "Linear Algebra",
                instructor = "Dr. Mei Chen",
                instructorEmail = "mchen.demo@ucmo.edu",
                description = "Vector spaces, linear maps, matrices, determinants, eigenvalues, eigenvectors, and inner product spaces.",
                startDate = "Aug 24, 2026",
                endDate = "Dec 18, 2026",
                credits = 3,
                currentGradePercent = 88.4,
                letterGrade = "B+",
                defaultColorToken = CourseColorToken.VIOLET,
                defaultFavorite = false,
                syllabusContentItemId = null,
                gradingPolicyNote = "Problem Sets 25%, Quizzes 15%, Midterm Exams 35%, Final Exam 25%.",
                classStatsPermitted = false,
                classStats = null,
                statsRestrictionNote = "Class statistics are hidden by the instructor in Brightspace."
            ),
            Course(
                id = "engl-2100",
                termId = "term-fall-2026",
                code = "ENGL 2100",
                title = "Technical Communication",
                instructor = "Prof. Hannah Miller",
                instructorEmail = "hmiller.demo@ucmo.edu",
                description = "Technical writing, API documentation, developer personas, and user-centered communication.",
                startDate = "Aug 24, 2026",
                endDate = "Dec 18, 2026",
                credits = 3,
                currentGradePercent = 96.1,
                letterGrade = "A",
                defaultColorToken = CourseColorToken.AMBER,
                defaultFavorite = false,
                syllabusContentItemId = null,
                gradingPolicyNote = "Writing Workshops 25%, Discussions 15%, Technical Reports 40%, Oral Briefing 20%.",
                classStatsPermitted = true,
                classStats = GradeClassStats(
                    classAveragePercent = 89.1,
                    classMedianPercent = 90.0,
                    highPercent = 98.5,
                    lowPercent = 74.0
                )
            ),
            Course(
                id = "cs-3500",
                termId = "term-spring-2026",
                code = "CS 3500",
                title = "Software Engineering",
                instructor = "Dr. Priya Nair",
                instructorEmail = "pnair.faculty.demo@ucmo.edu",
                description = "Software development life cycle, team software development, design patterns, testing, and continuous integration.",
                startDate = "Jan 12, 2026",
                endDate = "May 08, 2026",
                credits = 3,
                currentGradePercent = 93.5,
                letterGrade = "A",
                defaultColorToken = CourseColorToken.TEAL,
                defaultFavorite = false,
                syllabusContentItemId = null,
                gradingPolicyNote = "Sprint Deliverables 50%, Exams 30%, Code Reviews 20%.",
                classStatsPermitted = true,
                classStats = GradeClassStats(
                    classAveragePercent = 85.2,
                    classMedianPercent = 86.5,
                    highPercent = 97.5,
                    lowPercent = 68.0
                )
            ),
            Course(
                id = "math-2410",
                termId = "term-spring-2026",
                code = "MATH 2410",
                title = "Discrete Structures",
                instructor = "Dr. Robert Hayes",
                instructorEmail = "rhayes.demo@ucmo.edu",
                description = "Mathematical reasoning, combinatorial analysis, sets, relations, propositional calculus, and tree/graph theory.",
                startDate = "Jan 12, 2026",
                endDate = "May 08, 2026",
                credits = 3,
                currentGradePercent = 90.0,
                letterGrade = "A-",
                defaultColorToken = CourseColorToken.ROSE,
                defaultFavorite = false,
                syllabusContentItemId = null,
                gradingPolicyNote = "Homework 30%, Quizzes 20%, Exams 50%.",
                classStatsPermitted = false,
                classStats = null,
                statsRestrictionNote = "Class statistics unavailable for archived term."
            )
        )

        val classSessions = emptyList<ClassSession>()

        val announcements = listOf(
            Announcement(
                id = "ann-cs4120-1",
                courseId = "cs-4120",
                title = "Week 9 Slides Updated + Proof of Concept Rubric",
                body = "I uploaded v2 of the Week 9 Compose State & Navigation slides with clarified rubric checkpoints for tonight's lab and the upcoming Niku Mobile Proof of Concept. Review Section 3 for unidirectional state flow patterns and continuous PDF rendering.",
                bodyHtml = "<p>I uploaded <strong>v2 of the Week 9 Compose State &amp; Navigation slides</strong> with clarified rubric checkpoints for tonight's lab and the upcoming Niku Mobile Proof of Concept.</p><p><strong>Key Verification Checkpoints:</strong></p><ul><li>Review Section 3 for unidirectional state flow patterns.</li><li>Verify continuous PDF rendering in the native document viewer.</li><li>Double-check assignment submissions using multipart upload specs.</li></ul><p><em>Fictional sample announcement for Brightspace news integration testing.</em></p>",
                author = "Dr. Elena Vance",
                authorRole = "Instructor",
                postedAtMillis = hoursAgo(2),
                isPinned = true,
                isImportant = true,
                isRead = false,
                attachments = listOf(
                    AnnouncementAttachment(
                        id = "att-cs4120-1-pdf",
                        name = "Week9_Compose_Navigation_v2.pdf",
                        sizeBytes = 2_450_000L,
                        type = "application/pdf",
                        url = "https://brightspace.ucmo.edu/content/cs4120/Week9_Compose_Navigation_v2.pdf"
                    ),
                    AnnouncementAttachment(
                        id = "att-cs4120-1-img",
                        name = "architecture_state_diagram.png",
                        sizeBytes = 840_000L,
                        type = "image/png",
                        url = "https://brightspace.ucmo.edu/content/cs4120/architecture_state_diagram.png"
                    )
                )
            ),
            Announcement(
                id = "ann-cs4120-2",
                courseId = "cs-4120",
                title = "Sprint 4 Video Walkthrough & Lecture Recording",
                body = "The complete lecture recording covering State Restoration, Compose Navigation, and Minimized Docks is now available for review. Stream the full lecture below.",
                bodyHtml = "<p>The complete lecture recording covering <strong>State Restoration, Compose Navigation, and Minimized Docks</strong> is now available.</p><p>Check the attached video link for the full YouTube recording or stream directly using our native player.</p><p><em>Fictional sample announcement for Brightspace video stream verification.</em></p>",
                author = "Dr. Elena Vance",
                authorRole = "Instructor",
                postedAtMillis = hoursAgo(18),
                isPinned = true,
                isImportant = false,
                isRead = true,
                attachments = listOf(
                    AnnouncementAttachment(
                        id = "att-cs4120-2-yt",
                        name = "Lecture 9 Recording (YouTube)",
                        sizeBytes = 0L,
                        type = "video/youtube",
                        url = "https://www.youtube.com/watch?v=kJQP7kiw5Fk"
                    ),
                    AnnouncementAttachment(
                        id = "att-cs4120-2-vid",
                        name = "Sprint4_Architecture_Walkthrough.mp4",
                        sizeBytes = 45_200_000L,
                        type = "video/mp4",
                        url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
                    )
                )
            ),
            Announcement(
                id = "ann-cs4120-3",
                courseId = "cs-4120",
                title = "Extra Studio Hours Before Project Demo",
                body = "W.C. Morris 218 will remain open until 9:30 PM on Wednesday for students testing local persistence and dark mode contrast on physical Android devices.",
                bodyHtml = "<p>W.C. Morris 218 will remain open until <strong>9:30 PM on Wednesday</strong> for students testing local persistence and dark mode contrast on physical Android devices.</p><p>TAs will be on duty to assist with ADB wireless and physical device provisioning.</p><p><em>Fictional sample announcement for demo testing.</em></p>",
                author = "Dr. Elena Vance",
                authorRole = "Instructor",
                postedAtMillis = hoursAgo(38),
                isRead = true,
                attachments = listOf(
                    AnnouncementAttachment(
                        id = "att-cs4120-3-web",
                        name = "Morris 218 Lab Schedule & Guidelines",
                        sizeBytes = 0L,
                        type = "text/html",
                        url = "https://ucmo.edu/technology/morris218"
                    )
                )
            ),
            Announcement(
                id = "ann-cs4120-4",
                courseId = "cs-4120",
                title = "API Integration Policy Reminder",
                body = "Remember that external campus LMS tokens require institutional approval; use the repository abstraction and sample dataset until OAuth credentials are issued.",
                bodyHtml = "<p>Remember that external campus LMS tokens require institutional approval; use the repository abstraction and sample dataset until OAuth credentials are issued.</p><p><em>Fictional sample announcement.</em></p>",
                author = "Dr. Elena Vance",
                authorRole = "Instructor",
                postedAtMillis = hoursAgo(110),
                isRead = true
            ),
            Announcement(
                id = "ann-cs4300-1",
                courseId = "cs-4300",
                title = "Indexing Benchmark Test Dataset Published",
                body = "Download the 500k-row sample table scripts from Module 4 before starting SQL Indexing & B-Tree Benchmark. Relational Algebra Quiz 3 closes tonight at 11:59 PM.",
                bodyHtml = "<p>Download the <strong>500k-row sample table scripts</strong> from Module 4 before starting SQL Indexing &amp; B-Tree Benchmark. Relational Algebra Quiz 3 closes tonight at 11:59 PM.</p><p><em>Fictional sample announcement for database course testing.</em></p>",
                author = "Prof. Marcus Sterling",
                authorRole = "Instructor",
                postedAtMillis = hoursAgo(4),
                isPinned = true,
                isImportant = true,
                isRead = false,
                attachments = listOf(
                    AnnouncementAttachment(
                        id = "att-cs4300-1-pdf",
                        name = "BTree_Indexing_Lab_Instructions.pdf",
                        sizeBytes = 1_120_000L,
                        type = "application/pdf",
                        url = "https://brightspace.ucmo.edu/content/cs4300/BTree_Indexing_Lab_Instructions.pdf"
                    ),
                    AnnouncementAttachment(
                        id = "att-cs4300-1-web",
                        name = "PostgreSQL 16 EXPLAIN Documentation",
                        sizeBytes = 0L,
                        type = "text/html",
                        url = "https://www.postgresql.org/docs/current/using-explain.html"
                    )
                )
            ),
            Announcement(
                id = "ann-cs4300-2",
                courseId = "cs-4300",
                title = "Lab 4 Solutions Walk-Through",
                body = "Query plan comparison notes from yesterday's lab have been posted under Content -> Module 4.",
                bodyHtml = "<p>Query plan comparison notes from yesterday's lab have been posted under Content -&gt; Module 4.</p><p><em>Fictional sample announcement.</em></p>",
                author = "Prof. Marcus Sterling",
                authorRole = "Instructor",
                postedAtMillis = hoursAgo(52),
                isRead = true
            ),
            Announcement(
                id = "ann-math3010-1",
                courseId = "math-3010",
                title = "Midterm Exam 2 Review Sheet & Formula Policy",
                body = "Midterm Exam 2 covers eigenvalues, eigenvectors, diagonalization, and orthogonal projections. One single-sided handwritten note card is permitted.",
                bodyHtml = "<p>Midterm Exam 2 covers <strong>eigenvalues, eigenvectors, diagonalization, and orthogonal projections</strong>. One single-sided handwritten note card is permitted.</p><p><em>Fictional sample announcement for Linear Algebra course testing.</em></p>",
                author = "Dr. Mei Chen",
                authorRole = "Instructor",
                postedAtMillis = hoursAgo(7),
                isPinned = true,
                isImportant = true,
                isRead = true,
                attachments = listOf(
                    AnnouncementAttachment(
                        id = "att-math3010-1-pdf",
                        name = "Midterm_2_Review_Sheet.pdf",
                        sizeBytes = 980_000L,
                        type = "application/pdf",
                        url = "https://brightspace.ucmo.edu/content/math3010/Midterm_2_Review_Sheet.pdf"
                    )
                )
            ),
            Announcement(
                id = "ann-math3010-2",
                courseId = "math-3010",
                title = "Evening Problem Session Room Confirmation",
                body = "Tonight's problem session meets in W.C. Morris 214 as scheduled.",
                bodyHtml = "<p>Tonight's problem session meets in W.C. Morris 214 as scheduled.</p><p><em>Fictional sample announcement.</em></p>",
                author = "Dr. Mei Chen",
                authorRole = "Instructor",
                postedAtMillis = hoursAgo(74),
                isRead = true
            ),
            Announcement(
                id = "ann-engl2100-1",
                courseId = "engl-2100",
                title = "API Documentation Draft Peer Pairs Assigned",
                body = "Check Content -> Module 3 for your peer-review partner and checklist ahead of tomorrow's 5:00 PM draft deadline.",
                bodyHtml = "<p>Check Content -&gt; Module 3 for your peer-review partner and checklist ahead of tomorrow's 5:00 PM draft deadline.</p><p><em>Fictional sample announcement.</em></p>",
                author = "Prof. Hannah Miller",
                authorRole = "Instructor",
                postedAtMillis = hoursAgo(9),
                isPinned = true,
                isRead = true,
                attachments = listOf(
                    AnnouncementAttachment(
                        id = "att-engl2100-1-web",
                        name = "IEEE Documentation Style Guide",
                        sizeBytes = 0L,
                        type = "text/html",
                        url = "https://ieeeauthorcenter.ieee.org"
                    )
                )
            ),
            Announcement(
                id = "ann-cs3500-1",
                courseId = "cs-3500",
                title = "Final Course Grades Posted",
                body = "Thank you for a great Spring 2026 semester! All final grades have been submitted to UCM Records.",
                bodyHtml = "<p>Thank you for a great Spring 2026 semester! All final grades have been submitted to UCM Records.</p><p><em>Fictional sample announcement.</em></p>",
                author = "Dr. Priya Nair",
                authorRole = "Instructor",
                postedAtMillis = hoursAgo(24L * 150L),
                isRead = true
            )
        )

        val modules = listOf(
            CourseModule(
                id = "mod-cs4120-1",
                courseId = "cs-4120",
                title = "Module 9: Navigation, State & Local Persistence",
                description = "Unidirectional state flow, Compose NavigationBar, and offline-first JSON stores.",
                orderIndex = 1,
                submodules = listOf(
                    CourseSubmodule(
                        id = "sub-cs4120-9-1",
                        title = "9.1 Lecture Slides & Code Notes",
                        description = "Architecture diagrams, state hoisting patterns, and persistence contracts.",
                        items = listOf(
                            ContentItem(
                                id = "item-cs4120-syllabus",
                                courseId = "cs-4120",
                                moduleId = "mod-cs4120-1",
                                submoduleTitle = "9.1 Lecture Slides & Code Notes",
                                title = "CS 4120 Course Syllabus & Grading Policy (Fall 2026)",
                                type = ContentType.PDF,
                                summary = "Official course syllabus, grading scales, milestone dates, and academic integrity policies.",
                                urlOrReference = "ucm-brightspace://cs4120/syllabus.pdf",
                                durationOrPages = "3 pages (Demo PDF)",
                                updatedAtMillis = hoursAgo(24 * 30),
                                estimatedCacheBytes = 1_200_000L,
                                pdfPages = listOf(
                                    "CS 4120: Mobile Application Development\nFall 2026 Syllabus\nInstructor: Dr. Elena Vance (evance.demo@ucmo.edu)\nUniversity of Central Missouri\n\nCourse Description:\nIn-depth design and implementation of modern native mobile applications for Android and iOS using Kotlin Jetpack Compose and Swift SwiftUI. Offline-first architectures, unidirectional data flow, background synchronization, and REST integration.",
                                    "Grading Breakdown:\n• Programming Assignments & Labs: 35%\n• Discussions & Peer Reviews: 15%\n• Quizzes & Midterm Exam: 20%\n• Capstone Term Project: 30%\n\nLetter Scale:\nA: 93-100%, A-: 90-92.9%, B+: 87-89.9%, B: 83-86.9%, B-: 80-82.9%\nC+: 77-79.9%, C: 70-76.9%, D: 60-69.9%, F: <60%",
                                    "Course Policies:\n• Late work: Accepted up to 48 hours late with 10% penalty per 24 hours.\n• Academic Integrity: All code submissions must be original or appropriately cited.\n• Accommodations: Accessibility and student support services available through UCM Student Affairs."
                                )
                            ),
                            ContentItem(
                                id = "item-cs4120-slides",
                                courseId = "cs-4120",
                                moduleId = "mod-cs4120-1",
                                submoduleTitle = "9.1 Lecture Slides & Code Notes",
                                title = "Week 9 Slides & Compose State PDF (v2)",
                                type = ContentType.PDF,
                                summary = "Lecture deck covering UDF, StateHolders, and Material 3 navigation patterns.",
                                urlOrReference = "ucm-brightspace://cs4120/week9-slides-v2.pdf",
                                durationOrPages = "4 pages (Demo PDF)",
                                updatedAtMillis = hoursAgo(2),
                                estimatedCacheBytes = 2_450_000L,
                                pdfPages = listOf(
                                    "CS 4120 — Week 9 (v2)\nUnidirectional Data Flow & Jetpack Compose State\n\nInstructor: Dr. Elena Vance • University of Central Missouri\n\nKey Goals:\n• Keep repository interfaces independent of Android Context\n• Separate Brightspace submission status from local Planner checks\n• Persist user state deterministically via JSON",
                                    "Slide 2: Single Source of Truth\n\n1. AcademicDataProvider abstracts Demo vs Live Brightspace REST\n2. NikuStateHolder manages UI state & invokes PersistenceStore\n3. Compose screens observe state cleanly without embedding business rules\n4. NavigationBar retains top-level tab context while BackHandler handles overlays",
                                    "Slide 3: Offline-First Persistence & Testing\n\n• Pure-Kotlin RFC 8259 JsonCodec avoids android.jar JVM stub errors\n• InMemoryPersistenceStore enables deterministic JUnit verification\n• SharedPreferencesPersistenceStore backs on-device persistence\n• Fresh-launch resets: Calendar date -> Today; Updates filter -> Unread",
                                    "Slide 4: Proof of Concept Rubric Checkpoints\n\n[35 pts] Clean Architecture & Unit Tests\n[30 pts] Compose Material 3 Navigation & Accessibility\n[20 pts] Light/Dark Theme & Dynamic sp Scaling\n[15 pts] Honest Demo Indicators & Error States"
                                )
                            ),
                            ContentItem(
                                id = "item-cs4120-notes",
                                courseId = "cs-4120",
                                moduleId = "mod-cs4120-1",
                                submoduleTitle = "9.1 Lecture Slides & Code Notes",
                                title = "PersistenceStore Design Notes",
                                type = ContentType.DOCUMENT,
                                summary = "Written architecture guide on JSON state encoding and fresh-launch rules.",
                                urlOrReference = "ucm-brightspace://cs4120/persistence-notes.md",
                                durationOrPages = "6 min read",
                                updatedAtMillis = hoursAgo(14),
                                estimatedCacheBytes = 380_000L,
                                bodyText = """
                                    # PersistenceStore & Fresh-Launch Rules

                                    In Niku, persistence is intentionally split between durable user preferences and session-scoped navigation state:

                                    ## Durable Across Launches
                                    • Selected Planner segment (To-Do vs Calendar)
                                    • To-Do grouping mode (Due Date vs Course) & Show Completed toggle
                                    • Course colors & favorite stars
                                    • Created personal tasks & manual planner completions
                                    • Brightspace draft/submission simulation records & discussion replies
                                    • Notification read IDs & quiet-hours reminder preferences

                                    ## Session-Only (Reset on Fresh Launch)
                                    • Calendar selected date resets to Today on cold launch while surviving tab switches within the same session.
                                    • Updates filter resets to Unread on cold launch while staying sticky during the active session.

                                    ## Why Separate Manual Completion from LMS Status?
                                    Students often mark an activity "done for today" on their personal planner checklist before final LMS grading, or keep tracking follow-ups after submission. Keeping manualCompletedTaskIds strictly separate prevents accidental submission misrepresentation.
                                """.trimIndent()
                            )
                        )
                    ),
                    CourseSubmodule(
                        id = "sub-cs4120-9-2",
                        title = "9.2 Studio Walkthrough & Web Docs",
                        description = "Video demonstration and official Jetpack Compose documentation.",
                        items = listOf(
                            ContentItem(
                                id = "item-cs4120-video",
                                courseId = "cs-4120",
                                moduleId = "mod-cs4120-1",
                                submoduleTitle = "9.2 Studio Walkthrough & Web Docs",
                                title = "Live Demo: Multi-Screen State Architecture",
                                type = ContentType.VIDEO,
                                summary = "Recorded studio walk-through of separating repository interfaces from Jetpack Compose UI.",
                                urlOrReference = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                                durationOrPages = "18:40",
                                updatedAtMillis = hoursAgo(26),
                                estimatedCacheBytes = 8_900_000L
                            ),
                            ContentItem(
                                id = "item-cs4120-link",
                                courseId = "cs-4120",
                                moduleId = "mod-cs4120-1",
                                submoduleTitle = "9.2 Studio Walkthrough & Web Docs",
                                title = "Android Developers: Material 3 Compose Components",
                                type = ContentType.WEB_LINK,
                                summary = "Official reference on NavigationBar, SegmentedButton, and Accessibility semantics.",
                                urlOrReference = "https://developer.android.com/develop/ui/compose/components",
                                durationOrPages = "External Guide",
                                updatedAtMillis = hoursAgo(48),
                                estimatedCacheBytes = 120_000L
                            )
                        )
                    )
                )
            ),
            CourseModule(
                id = "mod-cs4120-2",
                courseId = "cs-4120",
                title = "Module 10: Accessibility & Dynamic Typography",
                description = "TalkBack semantics, sp font scaling, and reduced motion compliance.",
                orderIndex = 2,
                directItems = listOf(
                    ContentItem(
                        id = "item-cs4120-a11y",
                        courseId = "cs-4120",
                        moduleId = "mod-cs4120-2",
                        submoduleTitle = null,
                        title = "Compose Accessibility Audit Checklist",
                        type = ContentType.DOCUMENT,
                        summary = "Touch target sizing, contentDescription standards, and high-contrast verification.",
                        urlOrReference = "ucm-brightspace://cs4120/a11y-checklist.md",
                        durationOrPages = "5 min read",
                        updatedAtMillis = hoursAgo(72),
                        estimatedCacheBytes = 420_000L,
                        bodyText = """
                            # Compose Accessibility Audit Checklist

                            1. Minimum Touch Target: Ensure interactive buttons and icon toggles meet or exceed 44–48 dp.
                            2. Semantic Headings: Tag section headers with semantics { heading() } so TalkBack users jump cleanly.
                            3. Meaningful Labels: Every status badge, favorite toggle, and color swatch provides a clear contentDescription.
                            4. Reduced Motion: Respect Settings.Global.ANIMATOR_DURATION_SCALE by disabling non-essential transitions.
                            5. Scalable Fonts: Define all typography in sp so Android Accessibility Font Size scaling remains readable without truncation.
                        """.trimIndent()
                    ),
                    ContentItem(
                        id = "item-cs4120-quiz-link",
                        courseId = "cs-4120",
                        moduleId = "mod-cs4120-2",
                        submoduleTitle = null,
                        title = "Quick Check: Compose Lifecycle & Accessibility",
                        type = ContentType.QUIZ_LINK,
                        summary = "Interactive demo Brightspace quiz check on Compose state and accessibility.",
                        urlOrReference = "ucm-brightspace://cs4120/quiz/lifecycle-a11y",
                        durationOrPages = "15 min quiz",
                        updatedAtMillis = hoursAgo(18),
                        estimatedCacheBytes = 90_000L
                    )
                )
            ),
            CourseModule(
                id = "mod-cs4300-1",
                courseId = "cs-4300",
                title = "Module 4: B+ Trees & Query Indexing",
                description = "Index selectivity, composite keys, and EXPLAIN ANALYZE diagnostics.",
                orderIndex = 1,
                submodules = listOf(
                    CourseSubmodule(
                        id = "sub-cs4300-4-1",
                        title = "4.1 Indexing Lecture & Notes",
                        description = "Core B+ tree invariants and page-split walkthroughs.",
                        items = listOf(
                            ContentItem(
                                id = "item-cs4300-syllabus",
                                courseId = "cs-4300",
                                moduleId = "mod-cs4300-1",
                                submoduleTitle = "4.1 Indexing Lecture & Notes",
                                title = "CS 4300 Database Systems Syllabus (Fall 2026)",
                                type = ContentType.PDF,
                                summary = "Official course syllabus, course objectives, and textbook information.",
                                urlOrReference = "ucm-brightspace://cs4300/syllabus.pdf",
                                durationOrPages = "2 pages (Demo PDF)",
                                updatedAtMillis = hoursAgo(24 * 30),
                                estimatedCacheBytes = 950_000L,
                                pdfPages = listOf(
                                    "CS 4300: Database Systems\nFall 2026 Syllabus\nInstructor: Prof. Marcus Sterling (msterling.demo@ucmo.edu)\n\nCourse Description:\nRelational algebra, SQL query optimization, B+ tree indexes, ACID transaction isolation, and distributed database storage.",
                                    "Course Policies:\n• Grading: SQL Labs 30%, Quizzes 15%, Exams 35%, Project 20%.\n• Homework must be submitted via Brightspace dropbox before 11:59 PM on the due date."
                                )
                            ),
                            ContentItem(
                                id = "item-cs4300-pdf",
                                courseId = "cs-4300",
                                moduleId = "mod-cs4300-1",
                                submoduleTitle = "4.1 Indexing Lecture & Notes",
                                title = "B+ Tree Splitting & Page Layout Notes",
                                type = ContentType.PDF,
                                summary = "Illustrated guide to fan-out, page splits, and clustered vs non-clustered indexes.",
                                urlOrReference = "ucm-brightspace://cs4300/btree-notes.pdf",
                                durationOrPages = "3 pages (Demo PDF)",
                                updatedAtMillis = hoursAgo(20),
                                estimatedCacheBytes = 1_850_000L,
                                pdfPages = listOf(
                                    "CS 4300 — Database Systems\nModule 4: B+ Tree Indexing\n\nProf. Marcus Sterling • UCM\n\n• Internal nodes store separator keys + child page pointers\n• Leaf nodes store sorted record pointers and form a doubly linked list\n• Typical 8 KB page supports fan-out > 200 keys",
                                    "Page 2: Clustered vs Secondary Indexes\n\n• Clustered Index dictates physical heap/page order of rows\n• Secondary Index points via primary key or tuple ID (TID)\n• Range scans follow leaf sibling pointers without re-traversing root",
                                    "Page 3: Composite Index Column Order\n\n• Index (term_id, due_at) accelerates WHERE term_id = ? ORDER BY due_at\n• Leftmost prefix rule: query filtering only on due_at cannot efficiently use (term_id, due_at)"
                                )
                            ),
                            ContentItem(
                                id = "item-cs4300-dataset",
                                courseId = "cs-4300",
                                moduleId = "mod-cs4300-1",
                                submoduleTitle = "4.1 Indexing Lecture & Notes",
                                title = "500k Row Benchmark SQL Schema & Seed",
                                type = ContentType.DOCUMENT,
                                summary = "Starter DDL and timing harness for SQL Indexing & B-Tree Benchmark.",
                                urlOrReference = "ucm-brightspace://cs4300/benchmark-seed.sql",
                                durationOrPages = "4 min read",
                                updatedAtMillis = hoursAgo(4),
                                estimatedCacheBytes = 640_000L,
                                bodyText = """
                                    -- CS 4300 Benchmark Starter DDL
                                    CREATE TABLE enrollment_events (
                                        event_id BIGSERIAL PRIMARY KEY,
                                        student_id INT NOT NULL,
                                        course_code VARCHAR(16) NOT NULL,
                                        recorded_at TIMESTAMP NOT NULL,
                                        payload_kb INT NOT NULL
                                    );

                                    -- Compare sequential scan vs composite index:
                                    CREATE INDEX idx_events_course_time
                                        ON enrollment_events (course_code, recorded_at DESC);

                                    EXPLAIN ANALYZE
                                    SELECT student_id, recorded_at
                                    FROM enrollment_events
                                    WHERE course_code = 'CS 4300'
                                    ORDER BY recorded_at DESC
                                    LIMIT 50;
                                """.trimIndent()
                            )
                        )
                    ),
                    CourseSubmodule(
                        id = "sub-cs4300-4-2",
                        title = "4.2 Quiz & Interactive Resources",
                        description = "Quiz link and relational algebra refresher.",
                        items = listOf(
                            ContentItem(
                                id = "item-cs4300-quiz3-link",
                                courseId = "cs-4300",
                                moduleId = "mod-cs4300-1",
                                submoduleTitle = "4.2 Quiz & Interactive Resources",
                                title = "Relational Algebra Quiz 3 (Brightspace Web)",
                                type = ContentType.QUIZ_LINK,
                                summary = "Open Relational Algebra Quiz 3 due tonight at 11:59 PM.",
                                urlOrReference = "ucm-brightspace://cs4300/quiz3",
                                durationOrPages = "30 min • Open notes",
                                updatedAtMillis = hoursAgo(11),
                                estimatedCacheBytes = 85_000L,
                                linkedTaskId = "task-cs4300-today"
                            )
                        )
                    )
                )
            ),
            CourseModule(
                id = "mod-math3010-1",
                courseId = "math-3010",
                title = "Unit 4: Eigenvalues & Diagonalization",
                description = "Characteristic polynomials, eigenspaces, and symmetric matrices.",
                orderIndex = 1,
                submodules = listOf(
                    CourseSubmodule(
                        id = "sub-math3010-4-1",
                        title = "Exam 2 Prep Materials",
                        description = "Worked problem packet and review video.",
                        items = listOf(
                            ContentItem(
                                id = "item-math3010-review",
                                courseId = "math-3010",
                                moduleId = "mod-math3010-1",
                                submoduleTitle = "Exam 2 Prep Materials",
                                title = "Midterm Exam 2 Practice Packet",
                                type = ContentType.PDF,
                                summary = "Worked problems on eigenvalues, algebraic vs geometric multiplicity, and SVD.",
                                urlOrReference = "ucm-brightspace://math3010/exam2-practice.pdf",
                                durationOrPages = "3 pages (Demo PDF)",
                                updatedAtMillis = hoursAgo(8),
                                estimatedCacheBytes = 1_240_000L,
                                pdfPages = listOf(
                                    "MATH 3010 — Linear Algebra\nMidterm Exam 2 Practice Packet\n\nDr. Mei Chen • UCM\n\nProblem 1: Find all eigenvalues and a basis for each eigenspace of A = [[4, 1], [2, 3]].\nHint: det(A - lambda I) = (4 - lambda)(3 - lambda) - 2 = lambda^2 - 7 lambda + 10 = (lambda - 5)(lambda - 2).",
                                    "Page 2: Diagonalization Criterion\n\nTheorem: An n x n matrix A is diagonalizable if and only if A has n linearly independent eigenvectors (i.e., geometric multiplicity equals algebraic multiplicity for every eigenvalue).\n\nReal Symmetric Theorem: Every real symmetric matrix A = A^T is orthogonally diagonalizable with real eigenvalues.",
                                    "Page 3: Formula Card Reminder\n\n• One single-sided 3x5 handwritten note card allowed\n• Proctored with Respondus LockDown Browser in testing lab / laptop session"
                                )
                            ),
                            ContentItem(
                                id = "item-math3010-video",
                                courseId = "math-3010",
                                moduleId = "mod-math3010-1",
                                submoduleTitle = "Exam 2 Prep Materials",
                                title = "Geometric Intuition of Eigenvectors",
                                type = ContentType.VIDEO,
                                summary = "12-minute visual walkthrough of invariant subspaces and shearing.",
                                urlOrReference = "ucm-media://math3010/eigenvectors-intuition",
                                durationOrPages = "12:15",
                                updatedAtMillis = hoursAgo(30),
                                estimatedCacheBytes = 5_100_000L
                            )
                        )
                    )
                )
            ),
            CourseModule(
                id = "mod-engl2100-1",
                courseId = "engl-2100",
                title = "Module 3: Developer & API Documentation",
                description = "Audience analysis, OpenAPI examples, and peer review rubrics.",
                orderIndex = 1,
                directItems = listOf(
                    ContentItem(
                        id = "item-engl2100-guide",
                        courseId = "engl-2100",
                        moduleId = "mod-engl2100-1",
                        submoduleTitle = null,
                        title = "API Documentation Style Guide & Rubric",
                        type = ContentType.READING,
                        summary = "Clarity, active voice, error code tables, and reproducible quickstart examples.",
                        urlOrReference = "ucm-brightspace://engl2100/api-style-guide.html",
                        durationOrPages = "8 min read",
                        updatedAtMillis = hoursAgo(12),
                        estimatedCacheBytes = 310_000L,
                        bodyText = """
                            # API Documentation Style Guide

                            ## Core Principles
                            • Lead with a 60-second Quickstart showing an end-to-end request and response.
                            • Use imperative, active-voice headings ("Create a Session", not "Session Creation").
                            • Document every HTTP error code alongside a concrete recovery step.
                            • Verify all curl and Kotlin examples against the actual schema.

                            ## Peer Review Checklist
                            1. Are authentication headers and token scopes unambiguous?
                            2. Can a first-time developer reproduce the first API call in under 3 minutes?
                            3. Are edge-case rate limits and pagination cursors clearly specified?
                        """.trimIndent()
                    ),
                    ContentItem(
                        id = "item-engl2100-openapi",
                        courseId = "engl-2100",
                        moduleId = "mod-engl2100-1",
                        submoduleTitle = null,
                        title = "OpenAPI Specification Reference",
                        type = ContentType.WEB_LINK,
                        summary = "Official Swagger / OpenAPI 3.1 interactive specification docs.",
                        urlOrReference = "https://swagger.io/specification/",
                        durationOrPages = "External Guide",
                        updatedAtMillis = hoursAgo(64),
                        estimatedCacheBytes = 95_000L
                    )
                )
            )
        )

        val tasks = listOf(
            AcademicTask(
                id = "task-engl2100-overdue",
                courseId = "engl-2100",
                courseCode = "ENGL 2100",
                title = "Audience Analysis Reflection",
                description = "Post a 250-word reflection analyzing primary vs secondary developer personas for your API documentation project, and respond to one classmate.",
                kind = TaskKind.DISCUSSION,
                dueAtMillis = dueAt(-1, 23, 59),
                pointsPossible = 20.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                submissionHint = "Original post + 1 peer reply",
                attachments = listOf(
                    TaskAttachment(
                        id = "att-engl2100-persona",
                        title = "Developer Persona Prompt Sheet",
                        type = ContentType.DOCUMENT,
                        reference = "ucm-brightspace://engl2100/persona-prompt.md",
                        pagesOrDuration = "2 min read",
                        summary = "Questions covering onboarding friction, SDK expectations, and error recovery.",
                        bodyText = "Consider:\n1. Who is the primary integrator (mobile engineer vs backend DevOps)?\n2. What prior authentication concepts can you safely assume?\n3. Which troubleshooting table saves the most support time?"
                    )
                ),
                seedDiscussionPosts = listOf(
                    DiscussionReply(
                        id = "seed-engl-1",
                        taskId = "task-engl2100-overdue",
                        authorName = "Maya Lin",
                        body = "I separated first-time evaluators (who just need a working curl call) from production integrators who care about idempotency keys and webhook signatures.",
                        postedAtMillis = hoursAgo(28),
                        isOwnReply = false
                    ),
                    DiscussionReply(
                        id = "seed-engl-2",
                        taskId = "task-engl2100-overdue",
                        authorName = "Devon Brooks",
                        body = "Putting exact JSON error codes right below the endpoint summary cut confusion dramatically in our peer test!",
                        postedAtMillis = hoursAgo(20),
                        isOwnReply = false
                    )
                )
            ),
            AcademicTask(
                id = "task-math3010-overdue",
                courseId = "math-3010",
                courseCode = "MATH 3010",
                title = "Vector Spaces Quick Check",
                description = "10-question diagnostic check on linear independence, basis dimension, and rank-nullity.",
                kind = TaskKind.QUIZ,
                dueAtMillis = dueAt(-2, 17, 0),
                pointsPossible = 15.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                submissionHint = "25 min time limit • 2 attempts",
                quizTimeLimitMinutes = 25,
                quizAttemptsAllowed = 2,
                classStatsPermitted = false,
                statsRestrictionNote = "Class statistics disabled by instructor."
            ),
            AcademicTask(
                id = "task-cs4120-today",
                courseId = "cs-4120",
                courseCode = "CS 4120",
                title = "Compose Navigation Lab",
                description = "Implement a 5-destination Material 3 NavigationBar with preserved tab state, BackHandler overlays, and accessible content descriptions.",
                kind = TaskKind.ASSIGNMENT,
                dueAtMillis = dueAt(0, 23, 59),
                pointsPossible = 50.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                submissionType = SubmissionType.FILE_OR_TEXT,
                dropboxFolderId = "drop-4120-nav",
                allowsResubmission = true,
                resubmissionPolicyNote = "Resubmissions permitted: Latest file replaces earlier submissions prior to deadline.",
                submissionHint = "Upload zipped Android module or Git commit summary",
                attachments = listOf(
                    TaskAttachment(
                        id = "att-cs4120-nav-spec",
                        title = "Navigation Lab Rubric & Acceptance Criteria",
                        type = ContentType.PDF,
                        reference = "ucm-brightspace://cs4120/nav-lab-rubric.pdf",
                        pagesOrDuration = "2 pages (Demo PDF)",
                        summary = "Detailed scoring breakdown for tab state preservation and accessibility.",
                        pdfPages = listOf(
                            "CS 4120 — Compose Navigation Lab Rubric\n\nTotal: 50 Points\n• 20 pts: 5-tab Material 3 NavigationBar with badge support\n• 15 pts: BackHandler restores Course / Task Detail stack\n• 15 pts: TalkBack labels & >= 44 dp tap targets",
                            "Submission Instructions:\nAttach your exported module zip or paste commit summary notes. Official Brightspace upload activates after UCM API authorization."
                        )
                    ),
                    TaskAttachment(
                        id = "att-cs4120-nav-starter-archive",
                        title = "ComposeNavLab_StarterProject.zip",
                        type = ContentType.DOCUMENT,
                        reference = "https://ucmo.brightspace.demo/files/cs4120/ComposeNavLab_StarterProject.zip",
                        pagesOrDuration = "1.4 MB • ZIP Archive",
                        summary = "Starter project archive — unsupported in offline preview; open externally if needed.",
                        simulateUnsupportedFormat = true
                    )
                ),
                rubric = listOf(
                    RubricCriterion("rc-1", "5-Tab NavigationBar & Badge", null, 20.0, "Live unread badge count updates without recomposition flicker."),
                    RubricCriterion("rc-2", "Back Stack & Deep Links", null, 15.0, "Task Detail and Course Info return cleanly to prior context."),
                    RubricCriterion("rc-3", "Accessibility & TalkBack", null, 15.0, "All icons and badges provide clear contentDescription.")
                ),
                sampleSubmissionFiles = listOf(
                    "CS4120_ComposeNavLab_Patel.zip",
                    "Navigation_Commit_Summary.md",
                    "TalkBack_Audit_Screenshots.pdf"
                )
            ),
            AcademicTask(
                id = "task-cs4300-today",
                courseId = "cs-4300",
                courseCode = "CS 4300",
                title = "Relational Algebra Quiz 3",
                description = "Covers natural joins, projection equivalence, and index selectivity estimation.",
                kind = TaskKind.QUIZ,
                dueAtMillis = dueAt(0, 23, 59),
                pointsPossible = 30.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                submissionHint = "30 min • Open notes in Brightspace Web",
                quizTimeLimitMinutes = 30,
                quizAttemptsAllowed = 1
            ),
            AcademicTask(
                id = "task-engl2100-tomorrow",
                courseId = "engl-2100",
                courseCode = "ENGL 2100",
                title = "API Documentation Draft",
                description = "Submit your first complete endpoint reference draft (authentication, error schema, and curl/Kotlin examples).",
                kind = TaskKind.ASSIGNMENT,
                dueAtMillis = dueAt(1, 17, 0),
                pointsPossible = 60.0,
                brightspaceStatus = BrightspaceSubmissionStatus.DRAFT_SAVED,
                submissionType = SubmissionType.FILE,
                dropboxFolderId = "drop-2100-draft",
                submissionHint = "PDF or Markdown export",
                attachments = listOf(
                    TaskAttachment(
                        id = "att-engl2100-template",
                        title = "Endpoint Reference Template",
                        type = ContentType.DOCUMENT,
                        reference = "ucm-brightspace://engl2100/endpoint-template.md",
                        pagesOrDuration = "3 min read",
                        summary = "Standardized endpoint overview, parameters table, and error table template.",
                        bodyText = "## Endpoint: POST /v1/sessions\n\n### Headers\n- Authorization: Bearer <token>\n- Content-Type: application/json\n\n### Response Codes\n- 201 Created\n- 400 Invalid Schema\n- 401 Expired Token"
                    )
                ),
                sampleSubmissionFiles = listOf(
                    "API_Docs_Draft_v1_Patel.pdf",
                    "OpenAPI_Endpoints.md"
                )
            ),
            AcademicTask(
                id = "task-cs4120-tomorrow",
                courseId = "cs-4120",
                courseCode = "CS 4120",
                title = "Offline-First Architecture Discussion",
                description = "Compare SharedPreferences JSON vs Room for small student state persistence and discuss testability.",
                kind = TaskKind.DISCUSSION,
                dueAtMillis = dueAt(1, 23, 59),
                pointsPossible = 25.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                submissionHint = "Reply in course thread",
                seedDiscussionPosts = listOf(
                    DiscussionReply(
                        id = "seed-cs4120-1",
                        taskId = "task-cs4120-tomorrow",
                        authorName = "Dr. Elena Vance",
                        body = "Prompt: When should an app pick a lightweight JSON PersistenceStore over SQLite/Room, and how do you guarantee JVM test parity?",
                        postedAtMillis = hoursAgo(36),
                        isOwnReply = false
                    ),
                    DiscussionReply(
                        id = "seed-cs4120-2",
                        taskId = "task-cs4120-tomorrow",
                        authorName = "Noah Alvarez",
                        body = "For settings, manual checklists, and small drafts (<100 KB), a single atomic JSON snapshot is super easy to round-trip test without Robolectric.",
                        postedAtMillis = hoursAgo(15),
                        isOwnReply = false
                    )
                )
            ),
            AcademicTask(
                id = "task-cs4120-poc",
                courseId = "cs-4120",
                courseCode = "CS 4120",
                title = "Niku Mobile Proof of Concept",
                description = "Deliver Home, Courses, Planner, Updates, and Settings flows backed by an injectable AcademicDataProvider and local JSON persistence.",
                kind = TaskKind.PROJECT,
                dueAtMillis = dueAt(3, 23, 59),
                pointsPossible = 150.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                submissionHint = "APK + Architecture notes",
                sampleSubmissionFiles = listOf(
                    "Niku_Android_PoC_v1.apk",
                    "Niku_Architecture_Writeup.pdf"
                )
            ),
            AcademicTask(
                id = "task-cs4300-bench",
                courseId = "cs-4300",
                courseCode = "CS 4300",
                title = "SQL Indexing & B-Tree Benchmark",
                description = "Measure sequential scan vs B-tree composite index query latency across 500k rows and submit your EXPLAIN ANALYZE report.",
                kind = TaskKind.ASSIGNMENT,
                dueAtMillis = dueAt(4, 17, 0),
                pointsPossible = 100.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                allowsResubmission = false,
                resubmissionPolicyNote = "Single submission policy: Resubmissions are restricted by course policy for this benchmark.",
                submissionHint = "SQL script + PDF benchmark report",
                attachments = listOf(
                    TaskAttachment(
                        id = "att-cs4300-bench-guide",
                        title = "EXPLAIN ANALYZE Interpretation Guide",
                        type = ContentType.PDF,
                        reference = "ucm-brightspace://cs4300/explain-guide.pdf",
                        pagesOrDuration = "2 pages (Demo PDF)",
                        summary = "How to compare actual execution ms, shared buffer hits, and index-only scans.",
                        pdfPages = listOf(
                            "CS 4300 — EXPLAIN ANALYZE Quick Reference\n\n• Focus on 'Execution Time' and 'Buffers: shared hit/read'\n• Warm cache vs cold cache runs (report median of 5 trials)\n• Verify Index Scan or Index Only Scan rather than Seq Scan",
                            "Required Report Sections:\n1. Table schema & index definitions\n2. 5-run timing table (ms)\n3. Memory/disk page reads comparison\n4. Reflection on selectivity threshold"
                        )
                    )
                ),
                sampleSubmissionFiles = listOf(
                    "btree_benchmark_report.pdf",
                    "indexes_and_queries.sql"
                )
            ),
            AcademicTask(
                id = "task-math3010-exam2",
                courseId = "math-3010",
                courseCode = "MATH 3010",
                title = "Midterm Exam 2 — Eigenvalues",
                description = "Proctored exam covering Sections 5.1–5.5: characteristic polynomials, diagonalization, and complex eigenvalues.",
                kind = TaskKind.EXAM,
                dueAtMillis = dueAt(5, 9, 0),
                pointsPossible = 100.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                submissionHint = "W.C. Morris 214 • Respondus LockDown Browser required",
                requiresLockDownBrowser = true,
                quizTimeLimitMinutes = 75,
                quizAttemptsAllowed = 1,
                classStatsPermitted = false,
                statsRestrictionNote = "Class statistics disabled by instructor."
            ),
            AcademicTask(
                id = "task-engl2100-usability",
                courseId = "engl-2100",
                courseCode = "ENGL 2100",
                title = "Usability Test Report",
                description = "Synthesize findings from 3 peer usability walkthroughs of your technical guide.",
                kind = TaskKind.PROJECT,
                dueAtMillis = dueAt(7, 23, 59),
                pointsPossible = 100.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                sampleSubmissionFiles = listOf("Usability_Report_Patel.pdf")
            ),
            AcademicTask(
                id = "task-math3010-ps6",
                courseId = "math-3010",
                courseCode = "MATH 3010",
                title = "Eigenvalues Problem Set 6",
                description = "Exercises 5.3 #4, 8, 12, 18 and 5.4 #2, 9, 15.",
                kind = TaskKind.ASSIGNMENT,
                dueAtMillis = dueAt(9, 23, 59),
                pointsPossible = 40.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                submissionType = SubmissionType.ON_PAPER,
                classStatsPermitted = false,
                statsRestrictionNote = "Class statistics disabled by instructor.",
                sampleSubmissionFiles = listOf("MATH3010_PS6_Patel.pdf")
            ),
            AcademicTask(
                id = "task-engl2100-reflection",
                courseId = "engl-2100",
                courseCode = "ENGL 2100",
                title = "Ethics in Technical Writing Reflection",
                description = "Type a 300-word response reflecting on transparency in API security documentation.",
                kind = TaskKind.ASSIGNMENT,
                dueAtMillis = dueAt(6, 23, 59),
                pointsPossible = 25.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                submissionHint = "Text submission only",
                submissionType = SubmissionType.TEXT_ONLY
            ),
            // Graded past activities with rich rubric & feedback
            AcademicTask(
                id = "task-cs4120-graded-1",
                courseId = "cs-4120",
                courseCode = "CS 4120",
                title = "Kotlin Coroutines & State Lab",
                description = "Build deterministic state holders and unit test asynchronous data transitions.",
                kind = TaskKind.ASSIGNMENT,
                dueAtMillis = dueAt(-5, 23, 59),
                pointsPossible = 100.0,
                brightspaceStatus = BrightspaceSubmissionStatus.GRADED,
                submittedAtMillis = dueAt(-5, 20, 15),
                rubric = listOf(
                    RubricCriterion("r1", "Unidirectional State Flow", 39.0, 40.0, "Clear separation of immutable state and mutations."),
                    RubricCriterion("r2", "Coroutine Cancellation & Error Handling", 29.0, 30.0, "Structured concurrency handled safely."),
                    RubricCriterion("r3", "Unit Test Coverage", 28.0, 30.0, "Thorough JVM assertions; consider testing timeout edge cases too.")
                ),
                classStatsPermitted = true,
                classStats = GradeClassStats(87.2, 89.0, 100.0, 65.0)
            ),
            AcademicTask(
                id = "task-cs4300-graded-1",
                courseId = "cs-4300",
                courseCode = "CS 4300",
                title = "ER Diagram Modeling Lab",
                description = "Normalize an academic registration schema to BCNF.",
                kind = TaskKind.ASSIGNMENT,
                dueAtMillis = dueAt(-6, 17, 0),
                pointsPossible = 50.0,
                brightspaceStatus = BrightspaceSubmissionStatus.GRADED,
                submittedAtMillis = dueAt(-6, 15, 42),
                rubric = listOf(
                    RubricCriterion("r-db1", "Entity & Cardinality Accuracy", 24.0, 25.0, "Clean weak-entity notation."),
                    RubricCriterion("r-db2", "BCNF Decomposition Proof", 22.0, 25.0, "Minor naming inconsistency on composite FK.")
                ),
                classStatsPermitted = true,
                classStats = GradeClassStats(84.2, 86.0, 98.0, 62.0)
            ),
            AcademicTask(
                id = "task-engl2100-graded-1",
                courseId = "engl-2100",
                courseCode = "ENGL 2100",
                title = "Technical Memo Draft",
                description = "Executive summary memo proposing a student mobile portal.",
                kind = TaskKind.ASSIGNMENT,
                dueAtMillis = dueAt(-4, 17, 0),
                pointsPossible = 50.0,
                brightspaceStatus = BrightspaceSubmissionStatus.GRADED,
                submittedAtMillis = dueAt(-4, 14, 10),
                classStatsPermitted = true,
                classStats = GradeClassStats(87.8, 89.0, 98.0, 72.0),
                statsRestrictionNote = null
            )
        )

        val gradeWeights = listOf(
            GradeCategoryWeight("gw-4120-1", "cs-4120", "Labs & Assignments", 35.0, 95.5),
            GradeCategoryWeight("gw-4120-2", "cs-4120", "Quizzes", 15.0, 92.0),
            GradeCategoryWeight("gw-4120-3", "cs-4120", "Midterm Exam", 20.0, 93.0),
            GradeCategoryWeight("gw-4120-4", "cs-4120", "Capstone Project", 30.0, null),

            GradeCategoryWeight("gw-4300-1", "cs-4300", "SQL Labs", 30.0, 92.0),
            GradeCategoryWeight("gw-4300-2", "cs-4300", "Quizzes", 15.0, 88.5),
            GradeCategoryWeight("gw-4300-3", "cs-4300", "Exams", 35.0, 91.2),
            GradeCategoryWeight("gw-4300-4", "cs-4300", "Term Project", 20.0, null),

            GradeCategoryWeight("gw-3010-1", "math-3010", "Problem Sets", 25.0, 90.0),
            GradeCategoryWeight("gw-3010-2", "math-3010", "Quizzes", 15.0, 86.7),
            GradeCategoryWeight("gw-3010-3", "math-3010", "Midterm Exams", 35.0, 88.0),
            GradeCategoryWeight("gw-3010-4", "math-3010", "Final Exam", 25.0, null),

            GradeCategoryWeight("gw-2100-1", "engl-2100", "Writing Workshops", 25.0, 96.0),
            GradeCategoryWeight("gw-2100-2", "engl-2100", "Discussions", 15.0, 95.0),
            GradeCategoryWeight("gw-2100-3", "engl-2100", "Technical Reports", 40.0, 96.8),
            GradeCategoryWeight("gw-2100-4", "engl-2100", "Oral Briefing", 20.0, null)
        )

        val gradeItems = listOf(
            GradeItem(
                id = "gi-4120-1",
                courseId = "cs-4120",
                taskId = "task-cs4120-graded-1",
                categoryName = "Labs & Assignments",
                title = "Kotlin Coroutines & State Lab",
                pointsEarned = 96.0,
                pointsPossible = 100.0,
                gradedAtMillis = dueAt(-3, 14, 0),
                feedback = "Clean unidirectional flow and solid edge-case test coverage.",
                classStatsPermitted = true,
                classStats = GradeClassStats(87.2, 89.0, 100.0, 65.0)
            ),
            GradeItem(
                id = "gi-4120-2",
                courseId = "cs-4120",
                taskId = null,
                categoryName = "Midterm Exam",
                title = "Midterm Exam 1",
                pointsEarned = 93.0,
                pointsPossible = 100.0,
                gradedAtMillis = dueAt(-10, 16, 30),
                feedback = "Strong lifecycle and Compose recomposition analysis.",
                classStatsPermitted = true,
                classStats = GradeClassStats(84.1, 85.5, 98.0, 58.0)
            ),
            GradeItem(
                id = "gi-4120-3",
                courseId = "cs-4120",
                taskId = null,
                categoryName = "Quizzes",
                title = "Compose Modifiers Quiz 2",
                pointsEarned = 23.0,
                pointsPossible = 25.0,
                gradedAtMillis = dueAt(-14, 11, 0),
                feedback = "Great grasp of measurement order and constraints.",
                classStatsPermitted = true,
                classStats = GradeClassStats(82.4, 84.0, 100.0, 60.0)
            ),
            GradeItem(
                id = "gi-4300-1",
                courseId = "cs-4300",
                taskId = "task-cs4300-graded-1",
                categoryName = "SQL Labs",
                title = "ER Diagram Modeling Lab",
                pointsEarned = 46.0,
                pointsPossible = 50.0,
                gradedAtMillis = dueAt(-4, 11, 20),
                feedback = "Good BCNF decomposition; check composite foreign key naming.",
                classStatsPermitted = true,
                classStats = GradeClassStats(84.2, 86.0, 98.0, 62.0)
            ),
            GradeItem(
                id = "gi-4300-2",
                courseId = "cs-4300",
                taskId = null,
                categoryName = "Exams",
                title = "Midterm Exam 1 — Relational Design",
                pointsEarned = 91.0,
                pointsPossible = 100.0,
                gradedAtMillis = dueAt(-12, 16, 0),
                feedback = "Thorough normalization proofs.",
                classStatsPermitted = true,
                classStats = GradeClassStats(79.5, 81.0, 96.0, 54.0)
            ),
            GradeItem(
                id = "gi-3010-1",
                courseId = "math-3010",
                taskId = null,
                categoryName = "Quizzes",
                title = "Matrix Decomposition Quiz 2",
                pointsEarned = 26.0,
                pointsPossible = 30.0,
                gradedAtMillis = dueAt(-5, 15, 0),
                feedback = "Careful with sign errors during row reduction.",
                classStatsPermitted = false,
                classStats = null,
                statsRestrictionNote = "Class statistics disabled by instructor."
            ),
            GradeItem(
                id = "gi-3010-2",
                courseId = "math-3010",
                taskId = null,
                categoryName = "Midterm Exams",
                title = "Midterm Exam 1 — Linear Systems",
                pointsEarned = 89.0,
                pointsPossible = 100.0,
                gradedAtMillis = dueAt(-16, 13, 0),
                feedback = "Clear Gaussian elimination steps.",
                classStatsPermitted = false,
                classStats = null,
                statsRestrictionNote = "Class statistics disabled by instructor."
            ),
            GradeItem(
                id = "gi-2100-1",
                courseId = "engl-2100",
                taskId = "task-engl2100-graded-1",
                categoryName = "Technical Reports",
                title = "Technical Memo Draft",
                pointsEarned = 48.0,
                pointsPossible = 50.0,
                gradedAtMillis = dueAt(-2, 10, 45),
                feedback = "Concise framing and scannable headings.",
                classStatsPermitted = true,
                classStats = GradeClassStats(87.8, 89.0, 98.0, 72.0),
                statsRestrictionNote = null
            )
        )

        val externalEvents = listOf(
            ExternalEvent(
                id = "ext-1",
                title = "UCM ACM Mobile Hackathon Prep",
                category = "Campus Organization",
                location = "Elliott Student Union 237",
                organizer = "UCM ACM Student Chapter",
                description = "Team pitch practice, Android/iOS environment verification, and pizza.",
                startAtMillis = dueAt(0, 18, 0),
                endAtMillis = dueAt(0, 19, 15)
            ),
            ExternalEvent(
                id = "ext-2",
                title = "Faculty Advising Check-in",
                category = "Advising",
                location = "W.C. Morris 218C",
                organizer = "Dr. Elena Vance",
                description = "Spring 2027 senior capstone registration and honors credit review.",
                startAtMillis = dueAt(1, 14, 30),
                endAtMillis = dueAt(1, 15, 0)
            ),
            ExternalEvent(
                id = "ext-3",
                title = "Tech Resume & Portfolio Clinic",
                category = "Career Services",
                location = "Elliott Student Union 236",
                organizer = "UCM Career & Life Design Center",
                description = "Bring your laptop or GitHub portfolio for 1-on-1 engineering feedback.",
                startAtMillis = dueAt(4, 12, 0),
                endAtMillis = dueAt(4, 13, 30)
            ),
            ExternalEvent(
                id = "ext-4",
                title = "Undergraduate Research Colloquium",
                category = "Academic Event",
                location = "James C. Kirkpatrick Library 1220",
                organizer = "Honors College",
                description = "Poster abstracts and lightning talks from CS & Math seniors.",
                startAtMillis = dueAt(-1, 15, 0),
                endAtMillis = dueAt(-1, 16, 15)
            )
        )

        val notifications = listOf(
            AcademicNotification(
                id = "notif-1",
                courseId = "cs-4120",
                courseCode = "CS 4120",
                title = "Updated Content: Week 9 Slides & Compose State PDF (v2)",
                message = "Dr. Elena Vance uploaded revision v2 with Proof of Concept rubric notes.",
                category = NotificationCategory.CONTENT,
                isImportant = true,
                createdAtMillis = hoursAgo(2),
                contentKey = "content:cs4120:week9-slides",
                deepLinkTarget = DeepLinkTarget.CourseContent("cs-4120", "item-cs4120-slides")
            ),
            AcademicNotification(
                id = "notif-2",
                courseId = "cs-4120",
                courseCode = "CS 4120",
                title = "New Content: Week 9 Slides & Compose State PDF",
                message = "Posted in Module 9: Navigation, State & Local Persistence.",
                category = NotificationCategory.CONTENT,
                isImportant = false,
                createdAtMillis = hoursAgo(6),
                contentKey = "content:cs4120:week9-slides",
                deepLinkTarget = DeepLinkTarget.CourseContent("cs-4120", "item-cs4120-slides")
            ),
            AcademicNotification(
                id = "notif-3",
                courseId = "cs-4300",
                courseCode = "CS 4300",
                title = "Benchmark Dataset Published for SQL Indexing Lab",
                message = "500k-row SQL seed script added to Module 4 for SQL Indexing & B-Tree Benchmark.",
                category = NotificationCategory.ASSIGNMENT,
                isImportant = true,
                createdAtMillis = hoursAgo(4),
                contentKey = "task:cs4300:bench",
                deepLinkTarget = DeepLinkTarget.TaskDetail("task-cs4300-bench")
            ),
            AcademicNotification(
                id = "notif-4",
                courseId = "cs-4300",
                courseCode = "CS 4300",
                title = "New Assignment: SQL Indexing & B-Tree Benchmark",
                message = "Submission folder opened in Brightspace.",
                category = NotificationCategory.ASSIGNMENT,
                isImportant = false,
                createdAtMillis = hoursAgo(30),
                contentKey = "task:cs4300:bench",
                deepLinkTarget = DeepLinkTarget.TaskDetail("task-cs4300-bench")
            ),
            AcademicNotification(
                id = "notif-5",
                courseId = "cs-4120",
                courseCode = "CS 4120",
                title = "Grade Released: Kotlin Coroutines & State Lab (96/100)",
                message = "Feedback: Clean unidirectional flow and solid edge-case test coverage.",
                category = NotificationCategory.GRADE,
                isImportant = true,
                createdAtMillis = hoursAgo(5),
                contentKey = "grade:cs4120:coroutines-lab",
                deepLinkTarget = DeepLinkTarget.CourseGrades("cs-4120")
            ),
            AcademicNotification(
                id = "notif-6",
                courseId = "math-3010",
                courseCode = "MATH 3010",
                title = "Announcement: Midterm Exam 2 Review Sheet",
                message = "Dr. Mei Chen posted the formula note-card policy and practice packet.",
                category = NotificationCategory.ANNOUNCEMENT,
                isImportant = true,
                createdAtMillis = hoursAgo(7),
                contentKey = "announcement:math3010:exam2",
                deepLinkTarget = DeepLinkTarget.CourseAnnouncements("math-3010", "ann-math3010-1")
            ),
            AcademicNotification(
                id = "notif-7",
                courseId = "engl-2100",
                courseCode = "ENGL 2100",
                title = "Peer Review Partners Assigned for API Draft",
                message = "Check your assigned review partner before tomorrow's 5:00 PM draft due date.",
                category = NotificationCategory.DISCUSSION,
                isImportant = false,
                createdAtMillis = hoursAgo(9),
                contentKey = "announcement:engl2100:peer-pairs",
                deepLinkTarget = DeepLinkTarget.CourseDiscussion("engl-2100", "top-2100-1", "thr-2100-1")
            ),
            AcademicNotification(
                id = "notif-8",
                courseId = "cs-4300",
                courseCode = "CS 4300",
                title = "Quiz Open: Relational Algebra Quiz 3",
                message = "Due tonight at 11:59 PM • 30 minutes.",
                category = NotificationCategory.QUIZ,
                isImportant = true,
                createdAtMillis = hoursAgo(11),
                contentKey = "quiz:cs4300:quiz3",
                deepLinkTarget = DeepLinkTarget.TaskDetail("task-cs4300-today")
            )
        )

        // Visibly varied enabled More tools across courses
        val moreTools = listOf(
            CourseMoreToolsBundle(
                courseId = "cs-4120",
                enabledTools = setOf(
                    CourseMoreToolKind.ANNOUNCEMENTS,
                    CourseMoreToolKind.DISCUSSIONS,
                    CourseMoreToolKind.GROUPS,
                    CourseMoreToolKind.CHECKLISTS,
                    CourseMoreToolKind.AWARDS,
                    CourseMoreToolKind.PEOPLE,
                    CourseMoreToolKind.COURSE_SPECIFIC
                ),
                groups = listOf(
                    CourseGroupInfo(
                        id = "grp-4120-1",
                        groupName = "Team Niku Mobile (Studio Group B)",
                        projectTopic = "UCM Academic Life Manager — Native Android & iOS",
                        members = listOf("Jordan Patel (Lead)", "Noah Alvarez (UI/UX)", "Priya Nair (QA & Persistence)")
                    )
                ),
                checklistItems = listOf(
                    CourseChecklistItem("chk-4120-1", "Verify minSdk 24 Calendar date math", "Ensure zero java.time crashes on API 24–25"),
                    CourseChecklistItem("chk-4120-2", "Run TalkBack & Large Font audit", "Confirm 44+ dp hit targets and sp scaling"),
                    CourseChecklistItem("chk-4120-3", "Export signed demo APK for showcase", "Test offline Demo Mode before studio demo")
                ),
                awards = listOf(
                    CourseAward("aw-4120-1", "Offline-First Architect", "Scored >= 95% on Kotlin Coroutines & State Lab", true, "Earned ${DateMath.formatShortDate(dueAt(-3, 14, 0), timeZone)}"),
                    CourseAward("aw-4120-2", "Accessibility Champion", "Complete Compose Accessibility Audit with zero warnings", false, "In Progress")
                ),
                people = listOf(
                    CoursePerson("p-4120-1", "Dr. Elena Vance", "Instructor", "evance.demo@ucmo.edu"),
                    CoursePerson("p-4120-2", "Samira Patel", "Graduate TA", "spatel.ta.demo@ucmo.edu"),
                    CoursePerson("p-4120-3", "Noah Alvarez", "Student (Studio Group B)", "nalvarez.demo@ucmo.edu"),
                    CoursePerson("p-4120-4", "Priya Nair", "Student (Studio Group B)", "pnair.demo@ucmo.edu")
                ),
                specificTool = CourseSpecificTool(
                    id = "spec-4120",
                    title = "Device Lab & APK Tools",
                    subtitle = "W.C. Morris 218 physical hardware & emulator specs",
                    entries = listOf(
                        "Test Device Pool" to "Moto G Play 2024 (API 34), Pixel 8 (API 34), Galaxy A15",
                        "Lab Checkout Hours" to "Mon–Fri 9:00 AM – 9:30 PM (Student ID required)",
                        "ADB Wireless Tip" to "Use USB passthrough on campus Wi-Fi due to AP isolation"
                    )
                )
            ),
            CourseMoreToolsBundle(
                courseId = "cs-4300",
                enabledTools = setOf(
                    CourseMoreToolKind.ANNOUNCEMENTS,
                    CourseMoreToolKind.DISCUSSIONS,
                    CourseMoreToolKind.GROUPS,
                    CourseMoreToolKind.SURVEYS,
                    CourseMoreToolKind.PEOPLE,
                    CourseMoreToolKind.COURSE_SPECIFIC
                ),
                groups = listOf(
                    CourseGroupInfo(
                        id = "grp-4300-1",
                        groupName = "Query Lab Pair #7",
                        projectTopic = "B+ Tree Benchmark & Cardinality Estimation",
                        members = listOf("Jordan Patel", "Ethan Kim")
                    )
                ),
                surveys = listOf(
                    CourseSurvey(
                        id = "surv-4300-1",
                        title = "Mid-Semester Lab Pacing Check",
                        prompt = "How is the pacing of PostgreSQL EXPLAIN ANALYZE labs?",
                        options = listOf("Just right", "Slightly fast — want more examples", "Too slow")
                    )
                ),
                people = listOf(
                    CoursePerson("p-4300-1", "Prof. Marcus Sterling", "Instructor", "msterling.demo@ucmo.edu"),
                    CoursePerson("p-4300-2", "Ethan Kim", "Lab Partner", "ekim.demo@ucmo.edu"),
                    CoursePerson("p-4300-3", "Liam O'Connor", "Student", "loconnor.demo@ucmo.edu")
                ),
                specificTool = CourseSpecificTool(
                    id = "spec-4300",
                    title = "Schema & Query Notes",
                    subtitle = "PostgreSQL 16 sandbox reference for SQL Labs",
                    entries = listOf(
                        "Sandbox Host" to "pg-demo.morris306.ucmo.edu (Read-only in Demo Mode)",
                        "Timing Command" to "\\timing on + EXPLAIN (ANALYZE, BUFFERS)",
                        "Normalization Reminder" to "Verify every non-trivial FD X -> Y has X as a superkey for BCNF"
                    )
                )
            ),
            CourseMoreToolsBundle(
                courseId = "math-3010",
                enabledTools = setOf(
                    CourseMoreToolKind.ANNOUNCEMENTS,
                    CourseMoreToolKind.DISCUSSIONS,
                    CourseMoreToolKind.CHECKLISTS,
                    CourseMoreToolKind.SURVEYS,
                    CourseMoreToolKind.AWARDS,
                    CourseMoreToolKind.COURSE_SPECIFIC
                ),
                checklistItems = listOf(
                    CourseChecklistItem("chk-3010-1", "Finish Exam 2 Practice Problems #1–10", "Focus on characteristic polynomials"),
                    CourseChecklistItem("chk-3010-2", "Prepare 3x5 handwritten note card", "Single-sided card permitted for Midterm 2"),
                    CourseChecklistItem("chk-3010-3", "Verify Respondus LockDown Browser on laptop", "Required prior to Exam 2")
                ),
                surveys = listOf(
                    CourseSurvey(
                        id = "surv-3010-1",
                        title = "Exam 2 Review Session Topic Vote",
                        prompt = "Which topic needs the most review time on Thursday evening?",
                        options = listOf("Complex Eigenvalues", "Orthogonal Diagonalization", "Singular Value Decomposition")
                    )
                ),
                awards = listOf(
                    CourseAward("aw-3010-1", "Eigenvalue Mastery Streak", "Submit 5 consecutive problem sets on time", true, "Earned ${DateMath.formatShortDate(dueAt(-13, 14, 0), timeZone)}")
                ),
                specificTool = CourseSpecificTool(
                    id = "spec-3010",
                    title = "Math Tutoring & Formula Sheet",
                    subtitle = "UCM Learning Commons drop-in hours & quick theorems",
                    entries = listOf(
                        "Learning Commons" to "Kirkpatrick Library 1250 • Mon–Thu 10:00 AM – 6:00 PM",
                        "Trace & Determinant" to "tr(A) = sum of eigenvalues; det(A) = product of eigenvalues",
                        "Orthogonal Basis" to "Q^T Q = I implies columns of Q are orthonormal"
                    )
                )
            ),
            CourseMoreToolsBundle(
                courseId = "engl-2100",
                enabledTools = setOf(
                    CourseMoreToolKind.ANNOUNCEMENTS,
                    CourseMoreToolKind.DISCUSSIONS,
                    CourseMoreToolKind.GROUPS,
                    CourseMoreToolKind.CHECKLISTS,
                    CourseMoreToolKind.SURVEYS,
                    CourseMoreToolKind.PEOPLE,
                    CourseMoreToolKind.COURSE_SPECIFIC
                ),
                groups = listOf(
                    CourseGroupInfo(
                        id = "grp-2100-1",
                        groupName = "Peer Review Trio #4",
                        projectTopic = "REST API Quickstart & Usability Evaluation",
                        members = listOf("Jordan Patel", "Maya Lin", "Devon Brooks")
                    )
                ),
                checklistItems = listOf(
                    CourseChecklistItem("chk-2100-1", "Verify all curl examples execute cleanly", "Check auth header placeholders"),
                    CourseChecklistItem("chk-2100-2", "Collect 3 peer usability feedback logs", "Needed for next week's Usability Test Report")
                ),
                surveys = listOf(
                    CourseSurvey(
                        id = "surv-2100-1",
                        title = "Peer Workshop Format Preference",
                        prompt = "Prefer live small-group walkthroughs or asynchronous line edits?",
                        options = listOf("Live 15-min walkthroughs", "Asynchronous line edits", "Hybrid mix")
                    )
                ),
                people = listOf(
                    CoursePerson("p-2100-1", "Prof. Hannah Miller", "Instructor", "hmiller.demo@ucmo.edu"),
                    CoursePerson("p-2100-2", "Maya Lin", "Peer Review Partner", "mlin.demo@ucmo.edu"),
                    CoursePerson("p-2100-3", "Devon Brooks", "Peer Review Partner", "dbrooks.demo@ucmo.edu")
                ),
                specificTool = CourseSpecificTool(
                    id = "spec-2100",
                    title = "Peer Review & Style Desk",
                    subtitle = "UCM Writing Center appointments & IEEE/API checklist",
                    entries = listOf(
                        "UCM Writing Center" to "Humphreys 116 • Online & in-person 30-min consultations",
                        "Active Voice Rule" to "Prefer subject-verb-object in step-by-step instructions",
                        "Error Table Standard" to "Include HTTP Code, Symbolic Name, Cause, and Fix"
                    )
                )
            ),
            CourseMoreToolsBundle(
                courseId = "cs-3500",
                enabledTools = setOf(CourseMoreToolKind.ANNOUNCEMENTS, CourseMoreToolKind.AWARDS, CourseMoreToolKind.PEOPLE),
                awards = listOf(
                    CourseAward("aw-3500-1", "Agile Architecture Honor", "Completed all sprint deliverables with >= 90%", true, "Earned Spring 2026")
                ),
                people = listOf(
                    CoursePerson("p-3500-1", "Dr. Priya Nair", "Instructor", "pnair.faculty.demo@ucmo.edu")
                )
            ),
            CourseMoreToolsBundle(
                courseId = "math-2410",
                enabledTools = setOf(CourseMoreToolKind.ANNOUNCEMENTS, CourseMoreToolKind.AWARDS),
                awards = listOf(
                    CourseAward("aw-2410-1", "Discrete Proof Distinction", "Top 10% on Graph Theory & Induction", true, "Earned Spring 2026")
                )
            )
        )

        val discussionTopics = listOf(
            DiscussionTopic(
                id = "top-4120-1",
                courseId = "cs-4120",
                title = "Offline-First Architecture & State Management",
                description = "Analyze Room SQLite vs lightweight atomic JSON persistence stores for disconnected student workflows. You must post a thread before viewing classmate posts.",
                mustPostFirst = true,
                isLocked = false,
                isModerated = false,
                linkedTaskId = "task-cs4120-tomorrow"
            ),
            DiscussionTopic(
                id = "top-4120-2",
                courseId = "cs-4120",
                title = "Compose Navigation & Adaptive Layouts",
                description = "Best practices for adaptive multi-pane layouts, back stack management, and deep link handling in Android Compose.",
                mustPostFirst = false,
                isLocked = false,
                isModerated = false
            ),
            DiscussionTopic(
                id = "top-4300-1",
                courseId = "cs-4300",
                title = "B+ Tree Indexing vs Hash Indexing Tradeoffs",
                description = "Discuss query execution plan tradeoffs with composite indexes and range scans in PostgreSQL 16.",
                mustPostFirst = false,
                isLocked = false,
                isModerated = false
            ),
            DiscussionTopic(
                id = "top-3010-1",
                courseId = "math-3010",
                title = "Eigenvalue Proof Techniques & SVD",
                description = "Share approaches to proving the Spectral Theorem for symmetric real matrices and applications to singular value decomposition.",
                mustPostFirst = false,
                isLocked = false,
                isModerated = false
            ),
            DiscussionTopic(
                id = "top-2100-1",
                courseId = "engl-2100",
                title = "Audience Analysis & Developer Personas",
                description = "Closed for grading. Instructor has locked further threads and replies.",
                mustPostFirst = false,
                isLocked = true,
                isModerated = true,
                linkedTaskId = "task-engl2100-overdue"
            )
        )

        val discussionThreads = listOf(
            DiscussionThread(
                id = "thr-4120-1",
                topicId = "top-4120-1",
                courseId = "cs-4120",
                title = "Atomic JSON vs Room for Small State Snapshots",
                authorName = "Noah Alvarez",
                authorRole = "Student",
                body = "For settings, manual checklists, and small drafts (<100 KB), a single atomic JSON snapshot is super easy to round-trip test without Robolectric. What do you all think?",
                postedAtMillis = hoursAgo(36),
                attachments = listOf("LocalPersistenceBenchmark.pdf")
            ),
            DiscussionThread(
                id = "thr-4120-2",
                topicId = "top-4120-1",
                courseId = "cs-4120",
                title = "WorkManager Sync Frequency & Backoff Policy",
                authorName = "Maya Lin",
                authorRole = "Student",
                body = "How should we schedule periodic background sync when Brightspace rate-limits requests? Exponential backoff seems necessary.",
                postedAtMillis = hoursAgo(24)
            ),
            DiscussionThread(
                id = "thr-4120-3",
                topicId = "top-4120-2",
                courseId = "cs-4120",
                title = "Adaptive NavigationRail vs BottomBar",
                authorName = "Samira Patel",
                authorRole = "Graduate TA",
                body = "Remember to check WindowWidthSizeClass to transition smoothly between compact and medium screens.",
                postedAtMillis = hoursAgo(48)
            ),
            DiscussionThread(
                id = "thr-4300-1",
                topicId = "top-4300-1",
                courseId = "cs-4300",
                title = "Composite Index Column Order",
                authorName = "Ethan Kim",
                authorRole = "Student",
                body = "Always place equality columns first, then range columns, for optimal B-Tree index scan.",
                postedAtMillis = hoursAgo(30)
            ),
            DiscussionThread(
                id = "thr-2100-1",
                topicId = "top-2100-1",
                courseId = "engl-2100",
                title = "Primary vs Secondary Personas for API Docs",
                authorName = "Devon Brooks",
                authorRole = "Student",
                body = "Primary persona is junior backend dev; secondary persona is technical product manager.",
                postedAtMillis = hoursAgo(60)
            )
        )

        val discussionPostReplies = listOf(
            DiscussionPostReply(
                id = "rep-4120-1",
                threadId = "thr-4120-1",
                parentReplyId = null,
                authorName = "Jordan Patel",
                authorRole = "Student",
                body = "Great point! We can run 100+ state tests in <500ms on pure JVM.",
                postedAtMillis = hoursAgo(30)
            ),
            DiscussionPostReply(
                id = "rep-4120-2",
                threadId = "thr-4120-1",
                parentReplyId = "rep-4120-1",
                authorName = "Dr. Elena Vance",
                authorRole = "Instructor",
                body = "Spot on Jordan. Test execution speed is crucial for TDD cycles in studio.",
                postedAtMillis = hoursAgo(20)
            ),
            DiscussionPostReply(
                id = "rep-4120-3",
                threadId = "thr-4120-1",
                parentReplyId = null,
                authorName = "Priya Nair",
                authorRole = "Student",
                body = "And JSON serialization is straightforward to inspect in logcat or device file explorer.",
                postedAtMillis = hoursAgo(12)
            ),
            DiscussionPostReply(
                id = "rep-4120-4",
                threadId = "thr-4120-2",
                parentReplyId = null,
                authorName = "Dr. Elena Vance",
                authorRole = "Instructor",
                body = "Minimum interval on WorkManager is 15 minutes. Use constraints like NetworkType.CONNECTED.",
                postedAtMillis = hoursAgo(18)
            )
        )

        return AcademicSnapshot(
            institution = institution,
            terms = terms,
            courses = courses,
            classSessions = classSessions,
            announcements = announcements,
            modules = modules,
            tasks = tasks,
            gradeWeights = gradeWeights,
            gradeItems = gradeItems,
            externalEvents = externalEvents,
            notifications = notifications,
            moreTools = moreTools,
            discussionTopics = discussionTopics,
            discussionThreads = discussionThreads,
            discussionPostReplies = discussionPostReplies
        )
    }
}
