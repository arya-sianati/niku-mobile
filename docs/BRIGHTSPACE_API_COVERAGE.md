# Niku — D2L Brightspace API Coverage & Integration Matrix

**Technical Architecture & Compliance Specification for University of Central Missouri (UCM)**  
*Document Version: 1.0.0 — Target LMS: D2L Brightspace (Valence REST API v1.67+)*

---

## 1. Executive Summary & Classification Taxonomy

Niku is an offline-first academic mobile client for iOS (Swift 6 / SwiftUI) and Android (Kotlin / Jetpack Compose). All user-facing views, planner computations, and persistence operate against an abstract repository layer (`AcademicDataProvider`), isolating UI presentation from direct networking.

This document provides a comprehensive audit of all **23 feature domains** across Niku's academic feature footprint. It maps each domain to official D2L Brightspace / Valence REST API endpoints, specifies required OAuth 2.0 scopes, details student vs. instructor role permissions, evaluates external Student Information System (SIS / Ellucian Banner) dependencies, and outlines live fallback behaviors and demo mode assumptions.

### Classification Taxonomy

Each academic feature is classified into one of five rigorous operational categories:

1. **`Official API supported`**:  
   Fully supported by standard D2L Brightspace / Valence REST APIs via documented, stable endpoints (`/d2l/api/lp/...`, `/d2l/api/le/...`, `/d2l/api/bas/...`). Operates with standard student OAuth 2.0 scopes.
2. **`Permission dependent`**:  
   Official Valence endpoint exists, but data visibility or write access is governed by institutional role configurations, course-level toggles, or instructor-controlled flags (e.g., class grade statistics, classlist roster visibility, submission retraction).
3. **`Niku-local`**:  
   Maintained entirely within Niku's local hardware-backed storage (`ApplicationSupportPersistenceBackend` on iOS; `SharedPreferencesPersistenceStore` / encrypted Room on Android). These entities have no D2L server counterpart (e.g., personal to-dos, custom notification lead-time offsets, local study notes, unsent draft state).
4. **`No standardized Brightspace source`**:  
   Features that rely on campus SIS integrations (Ellucian Banner), campus scheduling databases, or physical facility feeds rather than native LMS tables (e.g., classroom physical coordinates, instructor office hours schedules, specialized tutoring center queues).
5. **`Requires live UCM verification`**:  
   Endpoints, scope strings, or data schemas whose availability or format varies based on UCM's specific D2L deployment version, enabled Valence tools, or campus Identity Provider (IdP) SSO configurations.

---

## 2. Master API Coverage Matrix

| # | Feature Domain | Real Endpoint & Method | Primary OAuth Scope | Classification | Live Fallback Behavior |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **1** | **User Profile** | `GET /d2l/api/lp/{ver}/users/whoami` | `users:userdata:read` | `Official API supported` | Cached profile snapshot; offline initials badge |
| **2** | **Academic Terms** | `GET /d2l/api/lp/{ver}/orgstructure/{ou}/ancestors` | `enrollment:orgunit:read` | `Official API supported` | Fallback to current calendar date heuristic |
| **3** | **Course Enrollment** | `GET /d2l/api/lp/{ver}/enrollments/myenrollments/` | `enrollment:orgunit:read` | `Official API supported` | Cached course list; alert on un-enrollment |
| **4** | **Course Metadata** | `GET /d2l/api/lp/{ver}/courses/{orgUnitId}` | `enrollment:orgunit:read` | `Official API supported` | Retain cached course name, code, department |
| **5** | **Announcements** | `GET /d2l/api/le/{ver}/{orgUnitId}/news/` | `news:news:read` | `Official API supported` | Cached announcement feed; offline card cache |
| **6** | **Content & Modules** | `GET /d2l/api/le/{ver}/{orgUnitId}/content/toc` | `content:topics:read` | `Official API supported` | Cached hierarchical TOC; offline downloaded files |
| **7** | **Completion Tracking**| `GET/PUT .../content/topics/{id}/completions/users/me` | `content:completions:write` | `Official API supported` | Optimistic local checkmark; background sync |
| **8** | **Assignments (Dropbox)**| `GET /d2l/api/le/{ver}/{orgUnitId}/dropbox/folders/` | `dropbox:folders:read` | `Official API supported` | Cached folder metadata, rubrics, due dates |
| **9** | **Submissions (Upload)**| `POST .../dropbox/folders/{id}/submissions/mysubmissions/` | `dropbox:submissions:write` | `Official API supported` | Retry queue; export file to system shares |
| **10**| **Quizzes** | `GET /d2l/api/le/{ver}/{orgUnitId}/quizzes/` | `quizzes:quizzes:read` | `Permission dependent` | Authenticated browser launch; LDB guardrail |
| **11**| **Discussions** | `GET .../discussions/forums/`, `POST .../threads/{id}/posts/`| `discussions:*:*` | `Official API supported` | Offline draft preservation; cached threads |
| **12**| **Grades** | `GET .../grades/values/myGradeValues/` | `grades:gradevalues:read` | `Official API supported` | Cached gradebook; offline weighted average |
| **13**| **Class Statistics** | `GET .../grades/{id}/statistics` | `grades:statistics:read` | `Permission dependent` | Strict collapse; show restriction message |
| **14**| **Calendar & Events** | `GET /d2l/api/le/{ver}/calendar/myEvents/` | `calendar:events:read` | `Official API supported` | Synthesize from assignments/quizzes/events |
| **15**| **Updates Feed** | Consolidated `/news/`, `/feed/`, `/notifications/` | `feed:notifications:read` | `Requires live UCM verification` | Client-side aggregation of LMS events |
| **16**| **Course Groups** | `GET /d2l/api/lp/{ver}/{orgUnitId}/groups/` | `groups:groups:read` | `Official API supported` | Hide Groups tab if course has no active groups |
| **17**| **Checklists** | `GET .../checklists/`, `PUT .../checklists/{id}/items/{id}`| `checklists:*:*` | `Official API supported` | Local checkmark state; background sync |
| **18**| **Awards & Badges** | `GET /d2l/api/bas/{ver}/orgunits/{orgUnitId}/awards/` | `awards:awards:read` | `Official API supported` | Hide Awards tab if unconfigured in course |
| **19**| **Surveys** | `GET /d2l/api/le/{ver}/{orgUnitId}/surveys/` | `surveys:surveys:read` | `Official API supported` | Web browser handoff for survey response |
| **20**| **Classlist / People** | `GET /d2l/api/le/{ver}/{orgUnitId}/classlist/` | `classlist:classlist:read`| `Permission dependent` | FERPA mask; instructor/TA contact only |
| **21**| **Syllabus** | Extract topic `TopicType == 1` or Syllabus module | `content:topics:read` | `Official API supported` | Native continuous PDF viewer; link fallback |
| **22**| **External Tools / LTI**| `GET /d2l/api/le/{ver}/{orgUnitId}/lti/links/` | `lti:links:read` | `Official API supported` | Authenticated system browser launch |
| **23**| **Document Viewers** | `GET .../content/topics/{topicId}/file` | `content:topics:read` | `Official API supported` | Secure sandboxed file cache; system quicklook |

---

## 3. Comprehensive Feature Domain Audit

```
   ┌─────────────────────────────────────────────────────────────┐
   │                  Niku Client Architecture                   │
   │   (SwiftUI / Jetpack Compose — MVI / Reactive Observer)     │
   └───────────────▲─────────────────────────────▲───────────────┘
                   │                             │
    [Local SQLite / JSON Cache]       [AcademicDataProvider]
    • Personal Tasks                  • Live Brightspace Connector
    • Drafts & Alert Preferences      • Token Storage (Keychain/Keystore)
    • Offline Media Caches            • Rate Limit & Backoff Engine
                   ▲                             ▲
                   │                             │
                   └──────────────┬──────────────┘
                                  │ HTTPS / REST (OAuth 2.0 PKCE)
                                  ▼
                   ┌─────────────────────────────┐
                   │    D2L Brightspace LMS      │
                   │  Valence API (LP / LE / BAS)│
                   └─────────────────────────────┘
```

---

### Domain 1: User Profile
* **Real Endpoint:** `GET /d2l/api/lp/{version}/users/whoami`
* **Valence Version:** Learning Platform (LP) 1.45+ (Target: LP 1.45+)
* **Required OAuth Scope:** `users:userdata:read`
* **Student vs. Instructor Permissions:**  
  Permitted for all authenticated users. Returns `Identifier`, `FirstName`, `LastName`, `UniqueName` (UCM 700-number or network username), `ProfileBadgeUrl`.
* **Guaranteed vs. Optional:** Guaranteed on all D2L Brightspace instances.
* **External SIS Dependency:** `UniqueName` is provisioned from Ellucian Banner via Brightspace SIS integration.
* **Implementation Status:**  
  Niku displays student identity in Settings, Home header, and discussion post attribution.
* **Live Fallback:** If offline or token expires, renders cached initials avatar and last known name from device keychain/preferences.
* **Demo Assumptions:** Static student profile (`"Jordan Patel"`, degree: `B.S. Computer Science & Mathematics`, synthetic identifier: `demo-jordan-patel` / `UCM-DEMO-4092`).
* **Classification:** `Official API supported`.

---

### Domain 2: Academic Terms & Semesters
* **Real Endpoint:** `GET /d2l/api/lp/{version}/orgstructure/{orgUnitId}/ancestors?ouTypeId=3` (or `GET /d2l/api/lp/{version}/semesters/`)
* **Valence Version:** LP 1.45+
* **Required OAuth Scope:** `enrollment:orgunit:read`
* **Student vs. Instructor Permissions:**  
  Students can query ancestor org units to determine the parent Semester / Term of any enrolled course.
* **Guaranteed vs. Optional:** Guaranteed. Term organization is standard in D2L org structure.
* **External SIS Dependency:** Terms (e.g., `Fall 2026`, `Spring 2026`) and start/end dates are populated directly from Banner academic calendars.
* **Implementation Status:**  
  `AcademicTerm` model in `AcademicModels.swift` and `AcademicModels.kt`. Drives the Courses view term filter picker and active semester filtering.
* **Live Fallback:** If ancestor API call fails, Niku groups courses by term string parsed from course code or current date window.
* **Demo Assumptions:** Two terms: `Fall 2026` (`term-fall-2026`, active) and `Spring 2026` (`term-spring-2026`, archived).
* **Classification:** `Official API supported`.

---

### Domain 3: Course Enrollment
* **Real Endpoint:** `GET /d2l/api/lp/{version}/enrollments/myenrollments/?canAccess=true&orgUnitTypeId=3`
* **Valence Version:** LP 1.45+
* **Required OAuth Scope:** `enrollment:orgunit:read`
* **Student vs. Instructor Permissions:**  
  Returns only courses where the authenticated user has active student enrollment. Supports filtering by date and pin status.
* **Guaranteed vs. Optional:** Guaranteed.
* **External SIS Dependency:** Enrollment records are synced continuously from Banner via automated SIS feeds (Banner Event Publisher or flat file integration).
* **Implementation Status:**  
  Drives course list, active term badges, and unread notification counts.
* **Live Fallback:** Display cached courses from persistent storage; show offline warning banner if network unreachable.
* **Demo Assumptions:** 4 active Fall 2026 courses (`CS 4120`, `CS 4300`, `MATH 3010`, `ENGL 2100`) and 2 archived Spring 2026 courses (`CS 3500`, `MATH 2410`).
* **Classification:** `Official API supported`.

---

### Domain 4: Course Metadata & Details
* **Real Endpoint:** `GET /d2l/api/lp/{version}/courses/{orgUnitId}`
* **Valence Version:** LP 1.45+
* **Required OAuth Scope:** `enrollment:orgunit:read` (or instance-specific course-offering read scope)
* **Student vs. Instructor Permissions:**  
  Returns course name, course code, department, start/end dates, and description.
* **Guaranteed vs. Optional:** Guaranteed.
* **External SIS Dependency:** Banner Course Reference Number (CRN), subject code, and section number define the D2L course code (`CS-4120-01-202610`).
* **Implementation Status:**  
  `Course` entity in Niku. Stripped of fictional meeting times, room numbers, and office hours to prevent confusion.
* **Live Fallback:** Use locally persisted course metadata.
* **Demo Assumptions:** Course codes reflect official UCM catalog formatting with active semester identifiers.
* **Classification:** `Official API supported`.

---

### Domain 5: Announcements (News)
* **Real Endpoint:** `GET /d2l/api/le/{version}/{orgUnitId}/news/?since={isoDate}`
* **Valence Version:** Learning Environment (LE) 1.67+
* **Required OAuth Scope:** `news:news:read`
* **Student vs. Instructor Permissions:**  
  Students have read-only access to published announcements. Instructors have create/edit/delete (`news:news:write`).
* **Guaranteed vs. Optional:** Guaranteed core LMS tool.
* **External SIS Dependency:** None. Native Brightspace tool.
* **Implementation Status:**  
  `Announcement` model rendered in Course Overview, Course Detail sheets, and Updates notifications feed.
* **Live Fallback:** Render cached announcement list; display offline badge.
* **Demo Assumptions:** Realistic faculty announcements (exam prep tips, office hour cancellations, guest lecture reminders) with relative timestamps.
* **Classification:** `Official API supported`.

---

### Domain 6: Content & Modules
* **Real Endpoint:**  
  * Table of Contents: `GET /d2l/api/le/{version}/{orgUnitId}/content/toc`
  * Module Structure: `GET /d2l/api/le/{version}/{orgUnitId}/content/modules/{moduleId}/structure/`
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `content:topics:read`, `content:modules:read`
* **Student vs. Instructor Permissions:**  
  Students see published modules and topics; hidden or conditional-release modules are filtered out by D2L.
* **Guaranteed vs. Optional:** Guaranteed core LMS feature.
* **External SIS Dependency:** None.
* **Implementation Status:**  
  `ContentModule` and `ContentItem` models. Multi-level hierarchy (modules -> submodules -> topics). Integrated with Niku's continuous PDF, Document, and Video viewers.
* **Live Fallback:** Full offline navigation of previously downloaded module structures and cached content files.
* **Demo Assumptions:** 4 structured modules per course with mixed topic kinds (PDF slide decks, video lectures, reading links, homework assignments).
* **Classification:** `Official API supported`.

---

### Domain 7: Content Completion Tracking
* **Real Endpoint:**  
  * Read status: `GET /d2l/api/le/{version}/{orgUnitId}/content/topics/{topicId}/completions/users/me`
  * Update status: `PUT /d2l/api/le/{version}/{orgUnitId}/content/topics/{topicId}/completions/users/me` (Payload: `{"Completed": true}`)
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `content:completions:write`
* **Student vs. Instructor Permissions:**  
  Only available if the instructor set the topic tracking type to "Manual" or "Automatic". Students can manually toggle completion only on manual topics.
* **Guaranteed vs. Optional:** Dependent on topic-level completion configuration by instructor.
* **External SIS Dependency:** None.
* **Implementation Status:**  
  Tracked in `persistedState.completedContentIds`. UI shows checkmarks in Course Content and advances course progress ring.
* **Live Fallback:** Optimistic local checkmark; background sync retries on network reconnect.
* **Demo Assumptions:** Default completion flags seeded in demo data; user toggles persist in local JSON.
* **Classification:** `Official API supported`.

---

### Domain 8: Assignments (Dropbox Folders)
* **Real Endpoint:** `GET /d2l/api/le/{version}/{orgUnitId}/dropbox/folders/`
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `dropbox:folders:read`
* **Student vs. Instructor Permissions:**  
  Students receive folder id, name, instructions (HTML), due date, availability dates, points, rubrics, and submission status.
* **Guaranteed vs. Optional:** Guaranteed.
* **External SIS Dependency:** None.
* **Implementation Status:**  
  `Activity` entity (`ActivityType.assignment`). Displays points, due date, instructions, attachments, rubrics, and submission history in Task Detail.
* **Live Fallback:** Cached assignment metadata rendered with offline status indicator.
* **Demo Assumptions:** Rich rubric criteria and instructions matching typical UCM Computer Science assignments.
* **Classification:** `Official API supported`.

---

### Domain 9: Assignment File & Text Submissions
* **Real Endpoint:** `POST /d2l/api/le/{version}/{orgUnitId}/dropbox/folders/{folderId}/submissions/mysubmissions/`
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `dropbox:submissions:write`
* **Student vs. Instructor Permissions:**  
  Permitted for students when folder is open and submission window is active. Instructors manage submissions via `/submissions/`.
* **Guaranteed vs. Optional:** Guaranteed core feature.
* **External SIS Dependency:** None.
* **Implementation Status:**  
  Native upload flow on iOS (`fileImporter`, `PhotosPicker`, Camera) and Android (Document picker, Photo picker, Camera intent). Supports multipart/mixed upload with metadata and binary attachments.
* **Live Fallback:** If upload fails (e.g., loss of connectivity), preserves selected files and comments locally, displays clear error feedback with retry action.
* **Demo Assumptions:** In Demo Mode, simulates submission cleanly (advancing status to `submitted` with synthetic timestamp) without making live network requests.
* **Classification:** `Official API supported`.

#### Valence Multipart Submission Specification
```http
POST /d2l/api/le/1.67/12345/dropbox/folders/67890/submissions/mysubmissions/ HTTP/1.1
Host: ucmo.brightspace.com
Authorization: Bearer <access_token>
Content-Type: multipart/mixed; boundary=NikuBoundaryString

--NikuBoundaryString
Content-Type: application/json

{
  "Comments": {
    "Content": "Please find attached my Milestone 2 submission.",
    "Type": "Text"
  }
}
--NikuBoundaryString
Content-Type: application/pdf
Content-Disposition: form-data; name="file"; filename="Milestone2_Architecture.pdf"

<binary octet stream>
--NikuBoundaryString--
```

---

### Domain 10: Quizzes & Exams
* **Real Endpoint:** `GET /d2l/api/le/{version}/{orgUnitId}/quizzes/`
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `quizzes:quizzes:read`
* **Student vs. Instructor Permissions:**  
  Returns quiz metadata: Title, Due Date, Time Limit, Attempts Allowed, and Grade Object association. **No public Valence API exists to take interactive quizzes.**
* **Guaranteed vs. Optional:** Guaranteed.
* **External SIS Dependency:** None.
* **Implementation Status:**  
  Niku renders quiz deadlines, time limits, and attempt limits natively. In offline **Demo Mode**, taking a quiz launches the dockable in-app web viewer (`NativeWebViewer` / `WebViewerContent`) with active-quiz close confirmation (`hasActiveQuizOrForm = true`) plus an external browser option (`CustomTabsIntent` on Android). In proposed **live UCM integration**, taking a quiz delegates to an authenticated system browser (`SFSafariViewController` / Chrome Custom Tabs) to share campus IdP SSO sessions safely.
* **Live Fallback:** In-app browser launch with session handoff.
* **Demo Assumptions:** Sample quizzes in CS 4120 and CS 4300 with time limits and attempt counters.
* **Classification:** `Permission dependent` (Assessment taking is web-only; LockDown Browser quizzes gated).

---

### Domain 11: Discussions (Forums, Topics, Threads, Posts)
* **Real Endpoints:**  
  * Forums: `GET /d2l/api/le/{version}/{orgUnitId}/discussions/forums/`
  * Topics: `GET /d2l/api/le/{version}/{orgUnitId}/discussions/forums/{forumId}/topics/`
  * Threads: `GET /d2l/api/le/{version}/{orgUnitId}/discussions/topics/{topicId}/threads/`
  * Posts: `GET /d2l/api/le/{version}/{orgUnitId}/discussions/topics/{topicId}/threads/{threadId}/posts/`
  * Post Reply: `POST /d2l/api/le/{version}/{orgUnitId}/discussions/topics/{topicId}/threads/{threadId}/posts/`
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `discussions:*:*`
* **Student vs. Instructor Permissions:**  
  Students read topics, create threads (if permitted by topic), and post replies. Respects `requiresPostFirst` (student must post before viewing peer responses).
* **Guaranteed vs. Optional:** Guaranteed core feature.
* **External SIS Dependency:** None.
* **Implementation Status:**  
  Native academic hierarchy: Forums -> Topics -> Threads -> Posts. Supports 3-level visual indentation, role badges (Instructor, TA, Student), collapsible branches, and replying directly to specific authors.
* **Live Fallback:** Offline cached threads; unsent drafts preserved in local storage.
* **Demo Assumptions:** Multi-participant threads with code snippets and instructor endorsements.
* **Classification:** `Official API supported`.

---

### Domain 12: Grades & Gradebook
* **Real Endpoint:** `GET /d2l/api/le/{version}/{orgUnitId}/grades/values/myGradeValues/`
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `grades:gradevalues:read`
* **Student vs. Instructor Permissions:**  
  Students can only read their own grade values, earned points, weighted percentage, and instructor feedback comments.
* **Guaranteed vs. Optional:** Guaranteed core feature.
* **External SIS Dependency:** Midterm and final letter grades are extracted by campus registrar into Banner.
* **Implementation Status:**  
  `GradeItem` and `GradeCategoryWeight` models. Supports weighted and unweighted grading scales, category progress meters, and instructor feedback display.
* **Live Fallback:** Cached gradebook displayed with last-updated timestamp.
* **Demo Assumptions:** Realistic grade items across assignments, quizzes, and exams matching syllabus weighting.
* **Classification:** `Official API supported`.

---

### Domain 13: Class Grade Statistics
* **Real Endpoint:** `GET /d2l/api/le/{version}/{orgUnitId}/grades/{gradeObjectId}/statistics`
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `grades:statistics:read`
* **Student vs. Instructor Permissions:**  
  **Strictly Permission-Dependent.** Brightspace returns HTTP 403 or omits statistics unless the instructor explicitly enabled "Allow students to view class statistics" in Grade Item Properties.
* **Guaranteed vs. Optional:** Optional; controlled per grade item by course instructor.
* **External SIS Dependency:** None.
* **Implementation Status:**  
  `classStatsPermitted` boolean flag. In Niku, if `classStatsPermitted == false` (e.g., `MATH 3010`), the Analyze section collapses by default and displays: *"Class statistics are not released by the instructor for this course."*
* **Live Fallback:** Graceful fallback to individual grade only; never fabricates statistical metrics.
* **Demo Assumptions:** `classStatsPermitted = false` on `MATH 3010` and `MATH 2410`; `true` on `CS 4120`, `CS 4300`, `ENGL 2100`, and `CS 3500`.
* **Classification:** `Permission dependent`.

---

### Domain 14: Calendar & Academic Events
* **Real Endpoint:** `GET /d2l/api/le/{version}/calendar/myEvents/?startDateTime={iso}&endDateTime={iso}`
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `calendar:events:read`
* **Student vs. Instructor Permissions:**  
  Aggregates calendar events across all enrolled courses, assignments, quizzes, and institution-level calendar items.
* **Guaranteed vs. Optional:** Guaranteed.
* **External SIS Dependency:** Academic term start/end dates and campus holidays populate from Banner.
* **Implementation Status:**  
  `PlannerCalendarLogic` combines LMS calendar events, activity due dates, and local personal tasks into daily/weekly views.
* **Live Fallback:** Compute upcoming agenda from locally cached activities and tasks.
* **Demo Assumptions:** Synchronized events centered around the current week with realistic start and end times.
* **Classification:** `Official API supported`.

---

### Domain 15: Updates & Notifications Feed
* **Real Endpoint:**  
  * Announcements feed: `GET /d2l/api/lp/{version}/feed/`
  * Instant Notifications: `GET /d2l/api/lp/{version}/notifications/`
* **Valence Version:** LP 1.45+
* **Required OAuth Scope:** `feed:notifications:read`
* **Student vs. Instructor Permissions:**  
  Returns user-specific alerts for new grades, announcements, content uploads, and upcoming deadlines.
* **Guaranteed vs. Optional:** Requires verification of UCM's notification feed module configuration.
* **External SIS Dependency:** None.
* **Implementation Status:**  
  `NotificationItem` model with deduplication key (`contentKey`), unread filter, and deep-linking to corresponding course tabs.
* **Live Fallback:** Local feed synthesizer creates notification items from newly detected activities and grades.
* **Demo Assumptions:** Seeded notification events with categories (`.grade`, `.announcement`, `.deadline`, `.content`).
* **Classification:** `Requires live UCM verification`.

---

### Domain 16: Course Groups
* **Real Endpoint:**  
  * Categories: `GET /d2l/api/lp/{version}/{orgUnitId}/groupcategories/`
  * Groups: `GET /d2l/api/lp/{version}/{orgUnitId}/groupcategories/{categoryId}/groups/`
* **Valence Version:** LP 1.45+
* **Required OAuth Scope:** `groups:groups:read`
* **Student vs. Instructor Permissions:**  
  Students see only group categories where they are a member, or open-enrollment groups.
* **Guaranteed vs. Optional:** Optional; only active if course utilizes group assignments or discussions.
* **External SIS Dependency:** None.
* **Implementation Status:**  
  Rendered in Course **More** tab under "Groups". Displays group name, project topic, and member names.
* **Live Fallback:** Group section omitted if API returns empty list or feature is disabled.
* **Demo Assumptions:** Demo group `"Mobile Pod 4 — Team Niku"` (iOS) / `"Team Niku Mobile (Studio Group B)"` (Android) in `CS 4120`, plus group fixtures in `CS 4300` and `ENGL 2100`.
* **Classification:** `Official API supported`.

---

### Domain 17: Checklists
* **Real Endpoint:** `GET /d2l/api/le/{version}/{orgUnitId}/checklists/`
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `checklists:*:*`
* **Student vs. Instructor Permissions:**  
  Students read checklist items and toggle student-checked status (`PUT .../checklists/{id}/items/{itemId}`).
* **Guaranteed vs. Optional:** Optional; dependent on course design.
* **External SIS Dependency:** None.
* **Implementation Status:**  
  `CourseChecklistItem` rendered in Course **More** tab. Interactive checkmarks persist to local state.
* **Live Fallback:** Local-only checkmark persistence if offline.
* **Demo Assumptions:** Project preparation checklists with item descriptions.
* **Classification:** `Official API supported`.

---

### Domain 18: Awards & Badges
* **Real Endpoint:** `GET /d2l/api/bas/{version}/orgunits/{orgUnitId}/awards/`
* **Valence Version:** Badging and Awards Service (BAS) 1.0+
* **Required OAuth Scope:** `awards:awards:read`
* **Student vs. Instructor Permissions:**  
  Students view badges and certificates they have earned in the course.
* **Guaranteed vs. Optional:** Optional; requires D2L Awards tool enabled at institution and course level.
* **External SIS Dependency:** None.
* **Implementation Status:**  
  `CourseAward` model in Course **More** tab. Displays badge title, issue date, and criteria.
* **Live Fallback:** Omitted cleanly if awards tool is not enabled.
* **Demo Assumptions:** Demo awards for early lab completion and peer code review excellence.
* **Classification:** `Official API supported`.

---

### Domain 19: Surveys
* **Real Endpoint:** `GET /d2l/api/le/{version}/{orgUnitId}/surveys/`
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `surveys:surveys:read`
* **Student vs. Instructor Permissions:**  
  Students see active, published surveys. Completing a survey requires D2L web session.
* **Guaranteed vs. Optional:** Optional tool.
* **External SIS Dependency:** None.
* **Implementation Status:**  
  Surveys listed in Course **More** tab. Tapping launches authenticated browser session.
* **Live Fallback:** Display survey prompt and closing date; web handoff for submission.
* **Demo Assumptions:** Course feedback and pacing surveys in `CS 4300`, `MATH 3010`, and `ENGL 2100` (`CS 4120` omits Surveys in Demo Mode).
* **Classification:** `Official API supported`.

---

### Domain 20: Classlist & Roster (People)
* **Real Endpoint:** `GET /d2l/api/le/{version}/{orgUnitId}/classlist/`
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `classlist:classlist:read`
* **Student vs. Instructor Permissions:**  
  **Permission Dependent & FERPA Governed.** Many institutions restrict students from seeing the full class roster to protect student privacy under FERPA.
* **Guaranteed vs. Optional:** Dependent on UCM campus privacy configuration.
* **External SIS Dependency:** Cross-referenced with Banner registration status.
* **Implementation Status:**  
  In Niku, the Classlist view displays Instructor and Teaching Assistant contact cards unconditionally. Student peer lists are only rendered if permitted by institutional policy.
* **Live Fallback:** Display verified instructor/TA contact cards; suppress peer student list.
* **Demo Assumptions:** Instructor, TA, and team member cards displayed with campus email links.
* **Classification:** `Permission dependent`.

---

### Domain 21: Course Syllabus
* **Real Endpoint:**  
  Extracted from Content TOC where `TopicType == 1` (File topic) and title contains "Syllabus", or via Course Outline quicklink.
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `content:topics:read`
* **Student vs. Instructor Permissions:**  
  Readable by all enrolled students.
* **Guaranteed vs. Optional:** Syllabus presence is universal, but format varies (PDF, Word doc, HTML page).
* **External SIS Dependency:** Master course descriptions align with Banner catalog.
* **Implementation Status:**  
  Niku identifies valid syllabus file resources and launches them directly in the native continuous PDF/document viewer. Fictional combined "Course Information & Syllabus" cards have been removed.
* **Live Fallback:** If syllabus file is unavailable, displays course overview metadata and web syllabus link.
* **Demo Assumptions:** Dedicated PDF syllabus items available across all 4 active Fall 2026 courses on iOS (`CS 4120`, `CS 4300`, `MATH 3010`, `ENGL 2100`) and for `CS 4120` & `CS 4300` on Android.
* **Classification:** `Official API supported`.

---

### Domain 22: External Tools & LTI Links
* **Real Endpoint:** `GET /d2l/api/le/{version}/{orgUnitId}/lti/links/`
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `lti:links:read`
* **Student vs. Instructor Permissions:**  
  Students can access links configured for student visibility.
* **Guaranteed vs. Optional:** Optional; varies per course (e.g., Pearson, McGraw-Hill, ZyBooks, Gradescope).
* **External SIS Dependency:** Often authenticates students using Banner ID via LTI 1.3 Advantage launch.
* **Implementation Status:**  
  External tools route through authenticated browser handoff (`SFSafariViewController` / Chrome Custom Tabs) with LTI launch tokens.
* **Live Fallback:** Open link in external system browser.
* **Demo Assumptions:** Math Help Center, Writing Center, and specialized lab links.
* **Classification:** `Official API supported`.

---

### Domain 23: Document Viewers & Media Streaming
* **Real Endpoint:** `GET /d2l/api/le/{version}/{orgUnitId}/content/topics/{topicId}/file`
* **Valence Version:** LE 1.67+
* **Required OAuth Scope:** `content:topics:read`
* **Student vs. Instructor Permissions:**  
  Enrolled students can download topic files.
* **Guaranteed vs. Optional:** Guaranteed core feature.
* **External SIS Dependency:** None.
* **Implementation Status:**  
  Native continuous PDF viewer (`PDFKit` on iOS, `PdfRenderer` on Android), document previewers, and streaming video player (`AVPlayer` / ExoPlayer). Downloaded files are encrypted in hardware-backed app sandboxes.
* **Live Fallback:** System QuickLook / Share sheet if file format cannot be rendered inline.
* **Demo Assumptions:** Fully functioning offline PDF generation and video streaming fixtures.
* **Classification:** `Official API supported`.

---

## 4. Academic Data Model Mapping

The following schema maps Niku's unified Swift/Kotlin data structures to the corresponding D2L Valence JSON payload fields:

```
  Niku Unified Model               D2L Brightspace / Valence Schema
┌─────────────────────────┐       ┌───────────────────────────────────────┐
│ Course                  │ <───> │ D2L CourseOffering / OrgUnit          │
│  .id                    │       │  .Identifier                          │
│  .code                  │       │  .Code (e.g. "CS-4120-01")            │
│  .title                 │       │  .Name                                │
│  .classStatsPermitted   │       │  (Course / Grade Settings Flag)       │
└─────────────────────────┘       └───────────────────────────────────────┘
┌─────────────────────────┐       ┌───────────────────────────────────────┐
│ Activity (Assignment)   │ <───> │ D2L DropboxFolder                     │
│  .id                    │       │  .Id                                  │
│  .title                 │       │  .Name                                │
│  .dueDate               │       │  .DueDate (ISO 8601 UTC)              │
│  .instructions          │       │  .CustomInstructions.Text             │
│  .pointsPossible        │       │  .TotalPoints                         │
│  .brightspaceStatus     │ <───> │ D2L DropboxSubmissionStatus           │
└─────────────────────────┘       └───────────────────────────────────────┘
┌─────────────────────────┐       ┌───────────────────────────────────────┐
│ ContentItem             │ <───> │ D2L ContentTopic                      │
│  .id                    │       │  .Id                                  │
│  .title                 │       │  .Title                               │
│  .kind (.pdf, .video)   │       │  .TypeIdentifier (File, Link, Media)  │
│  .urlString             │       │  .Url (/d2l/api/le/.../file)          │
│  .defaultCompleted      │ <───> │ D2L UserCompletionStatus              │
└─────────────────────────┘       └───────────────────────────────────────┘
┌─────────────────────────┐       ┌───────────────────────────────────────┐
│ GradeItem               │ <───> │ D2L GradeObject / UserGradeValue      │
│  .id                    │       │  .GradeObjectId                       │
│  .title                 │       │  .GradeObjectName                     │
│  .pointsEarned          │       │  .PointsNumerator                     │
│  .pointsPossible        │       │  .PointsDenominator                   │
│  .weightPercent         │       │  .Weight                              │
│  .classStatistics       │ <───> │ D2L GradeStatistics (Conditional)     │
└─────────────────────────┘       └───────────────────────────────────────┘
```

---

## 5. UCM Institutional Governance & Security Requirements

1. **Direct Device-to-Campus Communication:**  
   Niku maintains zero intermediary cloud proxies. All network requests travel directly from the student's mobile device to UCM Brightspace servers (`ucmo.brightspace.com`).
2. **Credential & Token Storage:**  
   OAuth 2.0 access tokens and refresh tokens are stored exclusively in OS-level hardware-backed secure enclaves:
   * **iOS:** Keychain Services with accessibility attribute `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`.
   * **Android:** Android Keystore with `EncryptedSharedPreferences` (AES-256 GCM).
3. **FERPA Compliance:**  
   Student educational records (grades, assignment comments, classlists) are cached exclusively in the app's sandboxed private storage directory. No telemetry, crash analytics, or academic data is transmitted to third-party endpoints.
4. **Offline Cache Wipe:**  
   Executing **Sign Out** or tapping **Settings -> Clear Cache** immediately evicts all cached JSON snapshots, rendered media, and secure credential keys from the physical device.
