package com.niku.app.data

import com.niku.app.model.AcademicNotification
import com.niku.app.model.AcademicTask
import com.niku.app.model.Announcement
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.ClassSession
import com.niku.app.model.ContentItem
import com.niku.app.model.ContentType
import com.niku.app.model.Course
import com.niku.app.model.CourseColorToken
import com.niku.app.model.CourseModule
import com.niku.app.model.DeepLinkTarget
import com.niku.app.model.ExternalEvent
import com.niku.app.model.GradeCategoryWeight
import com.niku.app.model.GradeClassStats
import com.niku.app.model.GradeItem
import com.niku.app.model.InstitutionConfig
import com.niku.app.model.NotificationCategory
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
                officeLocation = "W.C. Morris 218C",
                officeHours = "Mon/Wed 3:30 PM – 5:00 PM",
                meetingSummary = "Tue/Thu 9:30 AM • Studio MWF 8:00 PM",
                room = "W.C. Morris 218",
                credits = 3,
                currentGradePercent = 94.2,
                letterGrade = "A",
                defaultColorToken = CourseColorToken.COBALT,
                defaultFavorite = true,
                syllabusSummary = "Native Android (Kotlin/Jetpack Compose) and iOS (SwiftUI) architecture, offline-first persistence, accessibility, and REST API integration.",
                gradingPolicyNote = "Labs & Assignments 35%, Quizzes 15%, Midterm Exam 20%, Capstone Project 30%. Late work accepted within 48h with 10%/day deduction.",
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
                officeLocation = "W.C. Morris 304",
                officeHours = "Tue/Thu 1:00 PM – 2:30 PM",
                meetingSummary = "Mon/Wed 2:00 PM • Tue/Thu Lab 3:30 PM",
                room = "W.C. Morris 306",
                credits = 3,
                currentGradePercent = 91.0,
                letterGrade = "A-",
                defaultColorToken = CourseColorToken.EMERALD,
                defaultFavorite = true,
                syllabusSummary = "Relational algebra, B+ tree indexing, query optimization, ACID transactions, and distributed storage engines.",
                gradingPolicyNote = "SQL Labs 30%, Quizzes 15%, Exams 35%, Term Project 20%.",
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
                officeLocation = "W.C. Morris 116",
                officeHours = "Mon/Fri 10:00 AM – 11:30 AM",
                meetingSummary = "MWF 9:00 AM • Tue/Thu Problem Session 8:00 PM",
                room = "W.C. Morris 214",
                credits = 3,
                currentGradePercent = 88.4,
                letterGrade = "B+",
                defaultColorToken = CourseColorToken.VIOLET,
                defaultFavorite = false,
                syllabusSummary = "Vector spaces, linear transformations, eigenvalues and eigenvectors, orthogonality, and singular value decomposition.",
                gradingPolicyNote = "Problem Sets 25%, Quizzes 15%, Midterm Exams 35%, Final Exam 25%.",
                // Intentionally omitted so UI demonstrates honest omission when stats are restricted.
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
                officeLocation = "Martin Hall 209",
                officeHours = "Wed 1:00 PM – 3:00 PM",
                meetingSummary = "MWF 11:00 AM • Tue/Thu 1:00 PM",
                room = "Martin Hall 108",
                credits = 3,
                currentGradePercent = 96.1,
                letterGrade = "A",
                defaultColorToken = CourseColorToken.AMBER,
                defaultFavorite = false,
                syllabusSummary = "Engineering specifications, API documentation, usability testing reports, and concise executive presentations.",
                gradingPolicyNote = "Writing Workshops 25%, Discussions 15%, Technical Reports 40%, Oral Briefing 20%.",
                classStats = GradeClassStats(
                    classAveragePercent = 89.1,
                    classMedianPercent = 90.0,
                    highPercent = 98.5,
                    lowPercent = 74.0
                )
            ),
            // Archived Spring 2026 courses
            Course(
                id = "cs-3500",
                termId = "term-spring-2026",
                code = "CS 3500",
                title = "Operating Systems",
                instructor = "Dr. Arun Kapoor",
                instructorEmail = "akapoor.demo@ucmo.edu",
                officeLocation = "W.C. Morris 222",
                officeHours = "Archived Term",
                meetingSummary = "Completed Spring 2026",
                room = "W.C. Morris 210",
                credits = 3,
                currentGradePercent = 92.5,
                letterGrade = "A-",
                defaultColorToken = CourseColorToken.TEAL,
                defaultFavorite = false,
                syllabusSummary = "Process scheduling, virtual memory, POSIX concurrency, and file system internals.",
                gradingPolicyNote = "Kernel Labs 45%, Exams 40%, Quizzes 15%.",
                classStats = GradeClassStats(
                    classAveragePercent = 81.4,
                    classMedianPercent = 83.0,
                    highPercent = 96.8,
                    lowPercent = 61.5
                )
            ),
            Course(
                id = "math-2410",
                termId = "term-spring-2026",
                code = "MATH 2410",
                title = "Discrete Mathematics",
                instructor = "Dr. Mei Chen",
                instructorEmail = "mchen.demo@ucmo.edu",
                officeLocation = "W.C. Morris 116",
                officeHours = "Archived Term",
                meetingSummary = "Completed Spring 2026",
                room = "W.C. Morris 112",
                credits = 3,
                currentGradePercent = 95.0,
                letterGrade = "A",
                defaultColorToken = CourseColorToken.ROSE,
                defaultFavorite = false,
                syllabusSummary = "Logic, induction, combinatorics, graph theory, and discrete probability.",
                gradingPolicyNote = "Homework 30%, Quizzes 20%, Exams 50%.",
                classStats = null,
                statsRestrictionNote = "Class statistics unavailable for archived term."
            )
        )

        val classSessions = buildList {
            // Monday, Wednesday, Friday regular blocks + evening mobile studio
            val mwfDays = listOf(Calendar.MONDAY, Calendar.WEDNESDAY, Calendar.FRIDAY)
            for (dow in mwfDays) {
                add(
                    ClassSession(
                        id = "cls-math3010-$dow",
                        courseId = "math-3010",
                        courseCode = "MATH 3010",
                        courseTitle = "Linear Algebra",
                        dayOfWeek = dow,
                        startHour = 9,
                        startMinute = 0,
                        endHour = 9,
                        endMinute = 50,
                        location = "W.C. Morris 214",
                        instructor = "Dr. Mei Chen",
                        sessionType = "Lecture"
                    )
                )
                add(
                    ClassSession(
                        id = "cls-engl2100-$dow",
                        courseId = "engl-2100",
                        courseCode = "ENGL 2100",
                        courseTitle = "Technical Communication",
                        dayOfWeek = dow,
                        startHour = 11,
                        startMinute = 0,
                        endHour = 11,
                        endMinute = 50,
                        location = "Martin Hall 108",
                        instructor = "Prof. Hannah Miller",
                        sessionType = "Seminar"
                    )
                )
                add(
                    ClassSession(
                        id = "cls-cs4300-$dow",
                        courseId = "cs-4300",
                        courseCode = "CS 4300",
                        courseTitle = "Database Systems",
                        dayOfWeek = dow,
                        startHour = 14,
                        startMinute = 0,
                        endHour = 15,
                        endMinute = 15,
                        location = "W.C. Morris 306",
                        instructor = "Prof. Marcus Sterling",
                        sessionType = if (dow == Calendar.FRIDAY) "SQL Lab" else "Lecture"
                    )
                )
                add(
                    ClassSession(
                        id = "cls-cs4120-eve-$dow",
                        courseId = "cs-4120",
                        courseCode = "CS 4120",
                        courseTitle = "Mobile Application Development",
                        dayOfWeek = dow,
                        startHour = 20,
                        startMinute = 0,
                        endHour = 21,
                        endMinute = 15,
                        location = "W.C. Morris 218",
                        instructor = "Dr. Elena Vance",
                        sessionType = "Mobile Studio"
                    )
                )
            }

            // Tuesday & Thursday blocks + evening problem session
            val tthDays = listOf(Calendar.TUESDAY, Calendar.THURSDAY)
            for (dow in tthDays) {
                add(
                    ClassSession(
                        id = "cls-cs4120-$dow",
                        courseId = "cs-4120",
                        courseCode = "CS 4120",
                        courseTitle = "Mobile Application Development",
                        dayOfWeek = dow,
                        startHour = 9,
                        startMinute = 30,
                        endHour = 10,
                        endMinute = 45,
                        location = "W.C. Morris 218",
                        instructor = "Dr. Elena Vance",
                        sessionType = "Lecture"
                    )
                )
                add(
                    ClassSession(
                        id = "cls-engl2100-tth-$dow",
                        courseId = "engl-2100",
                        courseCode = "ENGL 2100",
                        courseTitle = "Technical Communication",
                        dayOfWeek = dow,
                        startHour = 13,
                        startMinute = 0,
                        endHour = 14,
                        endMinute = 15,
                        location = "Martin Hall 108",
                        instructor = "Prof. Hannah Miller",
                        sessionType = "Workshop"
                    )
                )
                add(
                    ClassSession(
                        id = "cls-cs4300-lab-$dow",
                        courseId = "cs-4300",
                        courseCode = "CS 4300",
                        courseTitle = "Database Systems",
                        dayOfWeek = dow,
                        startHour = 15,
                        startMinute = 30,
                        endHour = 16,
                        endMinute = 45,
                        location = "W.C. Morris 306",
                        instructor = "Prof. Marcus Sterling",
                        sessionType = "Lab"
                    )
                )
                add(
                    ClassSession(
                        id = "cls-math3010-eve-$dow",
                        courseId = "math-3010",
                        courseCode = "MATH 3010",
                        courseTitle = "Linear Algebra",
                        dayOfWeek = dow,
                        startHour = 20,
                        startMinute = 0,
                        endHour = 21,
                        endMinute = 0,
                        location = "W.C. Morris 214",
                        instructor = "Dr. Mei Chen",
                        sessionType = "Problem Session"
                    )
                )
            }
        }

        val announcements = listOf(
            Announcement(
                id = "ann-cs4120-1",
                courseId = "cs-4120",
                title = "Week 9 Slides Updated + Proof of Concept Rubric",
                body = "I uploaded v2 of the Week 9 Compose State & Navigation slides with clarified rubric checkpoints for tonight's lab and the upcoming Niku Mobile Proof of Concept.",
                author = "Dr. Elena Vance",
                postedAtMillis = hoursAgo(2),
                isPinned = true,
                isImportant = true
            ),
            Announcement(
                id = "ann-cs4120-2",
                courseId = "cs-4120",
                title = "Extra Studio Hours Before Project Demo",
                body = "W.C. Morris 218 will remain open until 9:30 PM on Wednesday for students testing local persistence and dark mode contrast on physical Android devices.",
                author = "Dr. Elena Vance",
                postedAtMillis = hoursAgo(38)
            ),
            Announcement(
                id = "ann-cs4120-3",
                courseId = "cs-4120",
                title = "API Integration Policy Reminder",
                body = "Remember that external campus LMS tokens require institutional approval; use the repository abstraction and sample dataset until OAuth credentials are issued.",
                author = "Dr. Elena Vance",
                postedAtMillis = hoursAgo(110)
            ),
            Announcement(
                id = "ann-cs4300-1",
                courseId = "cs-4300",
                title = "Indexing Benchmark Test Dataset Published",
                body = "Download the 500k-row sample table scripts from Module 4 before starting SQL Indexing & B-Tree Benchmark. Relational Algebra Quiz 3 closes tonight at 11:59 PM.",
                author = "Prof. Marcus Sterling",
                postedAtMillis = hoursAgo(4),
                isPinned = true,
                isImportant = true
            ),
            Announcement(
                id = "ann-cs4300-2",
                courseId = "cs-4300",
                title = "Lab 4 Solutions Walk-Through",
                body = "Query plan comparison notes from yesterday's lab have been posted under Content -> Module 4.",
                author = "Prof. Marcus Sterling",
                postedAtMillis = hoursAgo(52)
            ),
            Announcement(
                id = "ann-math3010-1",
                courseId = "math-3010",
                title = "Midterm Exam 2 Review Sheet & Formula Policy",
                body = "Midterm Exam 2 covers eigenvalues, eigenvectors, diagonalization, and orthogonal projections. One single-sided handwritten note card is permitted.",
                author = "Dr. Mei Chen",
                postedAtMillis = hoursAgo(7),
                isPinned = true,
                isImportant = true
            ),
            Announcement(
                id = "ann-math3010-2",
                courseId = "math-3010",
                title = "Evening Problem Session Room Confirmation",
                body = "Tonight's problem session meets in W.C. Morris 214 as scheduled.",
                author = "Dr. Mei Chen",
                postedAtMillis = hoursAgo(74)
            ),
            Announcement(
                id = "ann-engl2100-1",
                courseId = "engl-2100",
                title = "API Documentation Draft Peer Pairs Assigned",
                body = "Check Content -> Module 3 for your peer-review partner and checklist ahead of tomorrow's 5:00 PM draft deadline.",
                author = "Prof. Hannah Miller",
                postedAtMillis = hoursAgo(9),
                isPinned = true
            ),
            Announcement(
                id = "ann-cs3500-1",
                courseId = "cs-3500",
                title = "Final Course Grades Posted",
                body = "Thank you for a great Spring 2026 semester! All final grades have been submitted to UCM Records.",
                author = "Dr. Arun Kapoor",
                postedAtMillis = hoursAgo(24L * 150L)
            )
        )

        val modules = listOf(
            CourseModule(
                id = "mod-cs4120-1",
                courseId = "cs-4120",
                title = "Module 9: Navigation, State & Local Persistence",
                description = "Unidirectional state flow, Compose NavigationBar, and offline-first JSON stores.",
                orderIndex = 1,
                items = listOf(
                    ContentItem(
                        id = "item-cs4120-slides",
                        courseId = "cs-4120",
                        moduleId = "mod-cs4120-1",
                        submoduleTitle = "9.1 Lecture Materials",
                        title = "Week 9 Slides & Compose State PDF (v2)",
                        type = ContentType.PDF,
                        summary = "32-slide lecture deck covering UDF, StateFlow, and Material 3 navigation patterns.",
                        urlOrReference = "ucm-brightspace://cs4120/week9-slides-v2.pdf",
                        durationOrPages = "32 pages",
                        updatedAtMillis = hoursAgo(2),
                        estimatedCacheBytes = 2_450_000L
                    ),
                    ContentItem(
                        id = "item-cs4120-video",
                        courseId = "cs-4120",
                        moduleId = "mod-cs4120-1",
                        submoduleTitle = "9.2 Studio Walkthrough",
                        title = "Live Demo: Multi-Screen State Architecture",
                        type = ContentType.VIDEO,
                        summary = "Recorded walk-through of separating repository interfaces from Jetpack Compose UI.",
                        urlOrReference = "ucm-media://cs4120/state-architecture-walkthrough",
                        durationOrPages = "18:40",
                        updatedAtMillis = hoursAgo(26),
                        estimatedCacheBytes = 8_900_000L
                    ),
                    ContentItem(
                        id = "item-cs4120-link",
                        courseId = "cs-4120",
                        moduleId = "mod-cs4120-1",
                        submoduleTitle = "9.3 External Docs",
                        title = "Android Developers: Material 3 Adaptive Navigation",
                        type = ContentType.WEB_LINK,
                        summary = "Official reference on NavigationBar, SegmentedButton, and Accessibility semantics.",
                        urlOrReference = "https://developer.android.com/develop/ui/compose/components",
                        durationOrPages = "External Guide",
                        updatedAtMillis = hoursAgo(48),
                        estimatedCacheBytes = 120_000L
                    )
                )
            ),
            CourseModule(
                id = "mod-cs4120-2",
                courseId = "cs-4120",
                title = "Module 10: Accessibility & Dynamic Typography",
                description = "TalkBack semantics, sp font scaling, and reduced motion compliance.",
                orderIndex = 2,
                items = listOf(
                    ContentItem(
                        id = "item-cs4120-a11y",
                        courseId = "cs-4120",
                        moduleId = "mod-cs4120-2",
                        submoduleTitle = "10.1 Checklist",
                        title = "Compose Accessibility Audit Checklist",
                        type = ContentType.DOCUMENT,
                        summary = "Touch target sizing, contentDescription standards, and high-contrast verification.",
                        urlOrReference = "ucm-brightspace://cs4120/a11y-checklist.md",
                        durationOrPages = "6 pages",
                        updatedAtMillis = hoursAgo(72),
                        estimatedCacheBytes = 420_000L
                    )
                )
            ),
            CourseModule(
                id = "mod-cs4300-1",
                courseId = "cs-4300",
                title = "Module 4: B+ Trees & Query Indexing",
                description = "Index selectivity, composite keys, and EXPLAIN ANALYZE diagnostics.",
                orderIndex = 1,
                items = listOf(
                    ContentItem(
                        id = "item-cs4300-pdf",
                        courseId = "cs-4300",
                        moduleId = "mod-cs4300-1",
                        submoduleTitle = "4.1 Lecture Notes",
                        title = "B+ Tree Splitting & Page Layout Notes",
                        type = ContentType.PDF,
                        summary = "Illustrated guide to fan-out, page splits, and clustered vs non-clustered indexes.",
                        urlOrReference = "ucm-brightspace://cs4300/btree-notes.pdf",
                        durationOrPages = "24 pages",
                        updatedAtMillis = hoursAgo(20),
                        estimatedCacheBytes = 1_850_000L
                    ),
                    ContentItem(
                        id = "item-cs4300-dataset",
                        courseId = "cs-4300",
                        moduleId = "mod-cs4300-1",
                        submoduleTitle = "4.2 Lab Starter",
                        title = "500k Row Benchmark SQL Schema & Seed",
                        type = ContentType.DOCUMENT,
                        summary = "Starter DDL and timing harness for SQL Indexing & B-Tree Benchmark.",
                        urlOrReference = "ucm-brightspace://cs4300/benchmark-seed.sql",
                        durationOrPages = "4 pages",
                        updatedAtMillis = hoursAgo(4),
                        estimatedCacheBytes = 640_000L
                    )
                )
            ),
            CourseModule(
                id = "mod-math3010-1",
                courseId = "math-3010",
                title = "Unit 4: Eigenvalues & Diagonalization",
                description = "Characteristic polynomials, eigenspaces, and symmetric matrices.",
                orderIndex = 1,
                items = listOf(
                    ContentItem(
                        id = "item-math3010-review",
                        courseId = "math-3010",
                        moduleId = "mod-math3010-1",
                        submoduleTitle = "Exam 2 Prep",
                        title = "Midterm Exam 2 Practice Packet",
                        type = ContentType.PDF,
                        summary = "18 worked problems on eigenvalues, algebraic vs geometric multiplicity, and SVD.",
                        urlOrReference = "ucm-brightspace://math3010/exam2-practice.pdf",
                        durationOrPages = "14 pages",
                        updatedAtMillis = hoursAgo(8),
                        estimatedCacheBytes = 1_240_000L
                    )
                )
            ),
            CourseModule(
                id = "mod-engl2100-1",
                courseId = "engl-2100",
                title = "Module 3: Developer & API Documentation",
                description = "Audience analysis, OpenAPI examples, and peer review rubrics.",
                orderIndex = 1,
                items = listOf(
                    ContentItem(
                        id = "item-engl2100-guide",
                        courseId = "engl-2100",
                        moduleId = "mod-engl2100-1",
                        submoduleTitle = "3.1 Peer Review",
                        title = "API Documentation Style Guide & Rubric",
                        type = ContentType.READING,
                        summary = "Clarity, active voice, error code tables, and reproducible quickstart examples.",
                        urlOrReference = "ucm-brightspace://engl2100/api-style-guide.html",
                        durationOrPages = "8 min read",
                        updatedAtMillis = hoursAgo(12),
                        estimatedCacheBytes = 310_000L
                    )
                )
            )
        )

        val tasks = listOf(
            // Overdue tasks (prioritized first on Home and To-Do)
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
                submissionHint = "Original post + 1 peer reply"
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
                submissionHint = "25 min time limit • 2 attempts"
            ),
            // Due Today
            AcademicTask(
                id = "task-cs4120-today",
                courseId = "cs-4120",
                courseCode = "CS 4120",
                title = "Compose Navigation Lab",
                description = "Implement a 5-destination Material 3 NavigationBar with preserved tab state and accessible content descriptions.",
                kind = TaskKind.ASSIGNMENT,
                dueAtMillis = dueAt(0, 23, 59),
                pointsPossible = 50.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                submissionHint = "Upload zipped Android module or Git commit summary"
            ),
            AcademicTask(
                id = "task-cs4300-today",
                courseId = "cs-4300",
                courseCode = "CS 4300",
                title = "Relational Algebra Quiz 3",
                description = "Covers joins, projection equivalence, and index selectivity estimation.",
                kind = TaskKind.QUIZ,
                dueAtMillis = dueAt(0, 23, 59),
                pointsPossible = 30.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                submissionHint = "30 min • Open notes"
            ),
            // Due Tomorrow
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
                submissionHint = "PDF or Markdown export"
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
                submissionHint = "Reply in course thread"
            ),
            // Upcoming (+3 to +10 days)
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
                submissionHint = "APK + Architecture notes"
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
                submissionHint = "SQL script + PDF benchmark report"
            ),
            AcademicTask(
                id = "task-math3010-exam2",
                courseId = "math-3010",
                courseCode = "MATH 3010",
                title = "Midterm Exam 2 — Eigenvalues",
                description = "In-person exam covering Sections 5.1–5.5: characteristic polynomials, diagonalization, and complex eigenvalues.",
                kind = TaskKind.EXAM,
                dueAtMillis = dueAt(5, 9, 0),
                pointsPossible = 100.0,
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED,
                submissionHint = "W.C. Morris 214 • One 3x5 note card allowed"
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
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED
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
                brightspaceStatus = BrightspaceSubmissionStatus.NOT_SUBMITTED
            ),
            // Earlier Graded / Submitted items (visible when Show Completed is toggled ON, and on Calendar day)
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
                submittedAtMillis = dueAt(-5, 20, 15)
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
                submittedAtMillis = dueAt(-6, 15, 42)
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
                submittedAtMillis = dueAt(-4, 14, 10)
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
                categoryName = "Labs & Assignments",
                title = "Kotlin Coroutines & State Lab",
                pointsEarned = 96.0,
                pointsPossible = 100.0,
                gradedAtMillis = dueAt(-3, 14, 0),
                feedback = "Clean unidirectional flow and solid edge-case test coverage.",
                classStats = GradeClassStats(
                    classAveragePercent = 87.2,
                    classMedianPercent = 89.0,
                    highPercent = 100.0,
                    lowPercent = 65.0
                )
            ),
            GradeItem(
                id = "gi-4120-2",
                courseId = "cs-4120",
                categoryName = "Midterm Exam",
                title = "Midterm Exam 1",
                pointsEarned = 93.0,
                pointsPossible = 100.0,
                gradedAtMillis = dueAt(-10, 16, 30),
                feedback = "Strong lifecycle and Compose recomposition analysis.",
                classStats = GradeClassStats(
                    classAveragePercent = 84.1,
                    classMedianPercent = 85.5,
                    highPercent = 98.0,
                    lowPercent = 58.0
                )
            ),
            GradeItem(
                id = "gi-4300-1",
                courseId = "cs-4300",
                categoryName = "SQL Labs",
                title = "ER Diagram Modeling Lab",
                pointsEarned = 46.0,
                pointsPossible = 50.0,
                gradedAtMillis = dueAt(-4, 11, 20),
                feedback = "Good BCNF decomposition; check composite foreign key naming.",
                classStats = GradeClassStats(
                    classAveragePercent = 84.2,
                    classMedianPercent = 86.0,
                    highPercent = 98.0,
                    lowPercent = 62.0
                )
            ),
            GradeItem(
                id = "gi-3010-1",
                courseId = "math-3010",
                categoryName = "Quizzes",
                title = "Matrix Decomposition Quiz 2",
                pointsEarned = 26.0,
                pointsPossible = 30.0,
                gradedAtMillis = dueAt(-5, 15, 0),
                feedback = "Careful with sign errors during row reduction.",
                // Restricted class stats — never fabricated!
                classStats = null,
                statsRestrictionNote = "Class statistics disabled by instructor."
            ),
            GradeItem(
                id = "gi-2100-1",
                courseId = "engl-2100",
                categoryName = "Technical Reports",
                title = "Technical Memo Draft",
                pointsEarned = 48.0,
                pointsPossible = 50.0,
                gradedAtMillis = dueAt(-2, 10, 45),
                feedback = "Concise framing and scannable headings.",
                // Restricted class stats on this specific item
                classStats = null,
                statsRestrictionNote = "Class statistics omitted for workshop drafts."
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
            // Duplicate updates sharing the same contentKey ("content:cs4120:week9-slides")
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
            // Duplicate updates sharing contentKey ("task:cs4300:bench")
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
            // Grade update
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
            // Announcement update
            AcademicNotification(
                id = "notif-6",
                courseId = "math-3010",
                courseCode = "MATH 3010",
                title = "Announcement: Midterm Exam 2 Review Sheet",
                message = "Dr. Mei Chen posted the formula note-card policy and 18 practice problems.",
                category = NotificationCategory.ANNOUNCEMENT,
                isImportant = true,
                createdAtMillis = hoursAgo(7),
                contentKey = "announcement:math3010:exam2",
                deepLinkTarget = DeepLinkTarget.CourseAnnouncements("math-3010")
            ),
            // Peer review / draft reminder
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
                deepLinkTarget = DeepLinkTarget.TaskDetail("task-engl2100-tomorrow")
            ),
            // Quiz reminder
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
            notifications = notifications
        )
    }
}
