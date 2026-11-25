# Niku Demo Verification Checklist

Concise presenter and QA walkthrough for verifying the **Niku** academic companion across **iOS** (`ios/Sources/Niku/`) and **Android** (`android/app/src/main/java/com/niku/app/`) in offline **Demo Mode** (`main` @ `ec5b5ae`, `v0.1.0-demo`).

---

## Pre-Check: Demo Entry & Global Chrome

- [ ] **Direct Demo Launch (Zero Login Wall):** App opens directly onto the **Home** tab with fictional UCM sample profile **Jordan Patel** (`InstitutionConfig.ucmDefault` on iOS / `InstitutionConfig.UCM` on Android).
- [ ] **Demo Indicator:** Subtle **`Demo / Sample Data`** badge renders in the Home hero card (`DemoModePill` on iOS / `DemoBadgeChip` on Android), and Settings displays *Demo Mode — Official Brightspace API Authorization Pending* under **Brightspace Connection**.
- [ ] **Zero Live Brightspace Calls:** No network authentication prompt appears on launch (`DemoAcademicRepository` serves local sample fixtures; internet access is only used if the user opens an external web URL inside the in-app web viewer).
- [ ] **5-Tab Bottom Bar Order & Badges:** Tabs appear in exact order:
  1. **Home**
  2. **Courses**
  3. **Planner**
  4. **Updates** (displays live unread badge count)
  5. **Settings**

---

## 1. Home Tab (Today-First Overview)

- [ ] **PR #5 Header & Clean Feed:** On iOS, Home uses a collapsible `.large` navigation title (`Home`); on Android, Home renders a bold `Home` heading at the top of the scrolling list. Below the greeting + date + `Demo / Sample Data` hero card, verify **Today Summary** (**3** interactive stat cards: **Overdue**, **Due Today**, **Completed Today**, all routing to **Planner -> To-Do**) -> **Upcoming Deadlines** -> **Courses** shortcut cards. Verify **no Recent Updates feed** and **no Remaining Classes Today section** appear (class schedules were removed in Phase 1.7).
- [ ] **Home Task Rows (No Check Circles):** Upcoming Deadlines display clean task rows with course tag, due date/time, activity badge, and accent pill without completion check circles (preserving row size, spacing, density, and 5-task limit). Tapping any task row opens the full-screen Task Detail (`TaskDetailView` / `TaskDetailScreen`). (Manual completion toggles live inside Task Detail.)

---

## 2. Courses Tab & Course Detail

- [ ] **Term Switcher & Favorites:** Open the top-right **3-dot (`...` / `MoreVert`) options menu** on **Courses** to switch between **Fall 2026** (`CS 4120`, `CS 4300`, `MATH 3010`, `ENGL 2100`) and **Spring 2026 (Archived)** (`CS 3500` Software Engineering, `MATH 2410` Discrete Structures). Star/unstar a course via Course Detail's 3-dot menu or **Settings -> Course Appearance** and verify favorited courses sort first on Home and Courses.
- [ ] **Single Horizontal Category Bar:** Open any course (e.g., `CS 4120`). Confirm a **single** horizontal Apple Mail-inspired pill bar (**Overview**, **Content**, **Activities**, **Grades**, **More**) with no stacked secondary tab bar below it.
- [ ] **Overview:** Verify compact toolbar header (`course.code` + `course.title` + 3-dot course options menu for **Add to Favorites / Favorited** and **Course Info**), grade indicator card, clickable **Latest Announcement** card with **See All** link, and **Next Up** (up to 3 unfinished activities) opening shared Task Detail.
- [ ] **Content Drill-Down & Sync Note:**
  - Verify the local-sync notice (*Saved locally — syncs with Brightspace when authorized.* footer on iOS / *Saved locally — syncs to Brightspace when authorized* banner on Android).
  - Drill down `Module` -> `Submodule` -> content topic and back via breadcrumb/back control (including Android system Back stepping up one folder level inside the course).
  - Toggle topic completion checkmarks and confirm parent module/submodule completion counts update.
- [ ] **Activities Filter (PR #5 3-Dot Menu):** Switch to **Activities**, tap the top-right **3-dot (`...` / `MoreVert`) course options menu**, and verify the **Filter Activities** section exposes all **7** filters (**All Activities**, **Incomplete Only**, **Assignments**, **Discussions**, **Quizzes**, **Exams**, **Projects**). Confirm switching back to Overview/Content/Grades/More hides the filter section from the 3-dot menu and zero extra filter bars/chips appear in the Activities body.
- [ ] **Grades Section Order & Analyze (`classStatsPermitted`):**
  - Verify exact 4-part vertical section order: **1. OVERALL GRADE / Overall Standing**, **2. GRADABLE ACTIVITIES**, **3. CLASS STATISTICS**, **4. ANALYSIS (collapsed by default)**.
  - Open **CS 4120 -> Grades** (or **ENGL 2100 -> Grades**, where `classStatsPermitted = true`):
    - **Overall Grade:** Shows prominent published course grade (`94.2% A`).
    - **Gradable Activities:** Shows all activities, scores, status; tapping any row opens Task Detail.
    - **Class Statistics:** Shows permitted class stats (mean, median, high, low).
    - **Analysis:** Collapsed by default; tap to expand category weights, breakdowns, and trend charts (without duplicate Class Statistics card).
  - Open **MATH 3010 -> Grades** across **both** iOS and Android (or archived **MATH 2410**) where `classStatsPermitted` is `false`: confirm Class Statistics displays Brightspace's instructor-restricted notice with lock icon without fabricating statistics, and Analysis starts collapsed by default.
- [ ] **Adaptive More Tools:** Compare **More** across courses to confirm tools adapt per course (`CourseMoreData` / `CourseMoreToolsBundle`) instead of showing identical blank stubs:
  - `CS 4120`: Announcements, Discussions, Groups, Checklists, Awards & Certificates, People, and specialty tool (**`Device Testing Lab`** on iOS / **`Device Lab & APK Tools`** on Android)
  - `CS 4300`: Announcements, Discussions, Groups, Surveys, People, and SQL reference tool (**`SQL Schema Reference`** on iOS / **`Schema & Query Notes`** on Android; no Awards)
  - `MATH 3010`: Announcements, Discussions, Checklists, Surveys, (`Awards & Certificates` on Android; omitted on iOS), and Math specialty tool (**`Math Help Center`** on iOS / **`Math Tutoring & Formula Sheet`** on Android; no Groups or People)
  - `ENGL 2100`: Announcements, Discussions, Groups, Checklists, Surveys, (`Awards & Certificates` on iOS; omitted on Android), People, and Writing specialty tool (**`Peer Writing Center`** on iOS / **`Peer Review & Style Desk`** on Android)

---

## 3. Shared Task Detail Flows

Test launching Task Detail from **Home**, **Course Overview / Activities**, **Planner**, and **Updates** to confirm the same unified sheet/screen (`TaskDetailView` / `TaskDetailScreen`) handles every context:

- [ ] **Save Draft & Attachments:** Open an open assignment (e.g., `CS 4120` `Mobile Navigation & Persistence Prototype` on iOS / `Compose Navigation Lab` on Android, or `ENGL 2100` `API Documentation Draft`), enter draft text, tap **Save Draft**, attach a file via **Browse Files**, **Photos**, or **Take Photo / Camera** (plus **Sample Deliverables** tap-to-stage chips on Android), close and reopen Task Detail to confirm the draft and attachment persist.
- [ ] **Simulated Submit:** Tap **Submit Assignment** -> **Confirm Submission** (iOS) / **Submit (Demo)** -> **Confirm & Submit (Demo)** (Android); confirm status transitions locally to submitted with timestamp, clearly marked as simulated demo state (and verify `allowsResubmission = false` assignments lock after submission).
- [ ] **Discussion Reply:** Open a discussion task (e.g., `ENGL 2100` `Peer Review: API Migration Proposal` on iOS / `Offline-First Architecture Discussion` on Android) or **Course -> More -> Discussions**, inspect seeded posts, write a reply, and tap **Post** (iOS) / **Post Reply (Demo)** (Android). Verify the reply appears immediately and persists across app restarts.
- [ ] **Interactive Quiz Web Fallback:** Open `CS 4300` Quiz 3 (`Quiz 3: Transaction Isolation & MVCC` on iOS / `Relational Algebra Quiz 3` on Android); confirm no broken native quiz form is shown and **Launch Quiz in Authenticated Browser** (iOS) / **Launch In-App Assessment** (Android, plus secondary **Open External Browser** option) opens the in-app web viewer (`hasActiveQuizOrForm = true`).
- [ ] **Respondus LockDown Browser Notice:** Open `MATH 3010` Midterm Exam 2 (`Midterm Exam 2: Vector Spaces & Eigenvalues` on iOS / `Midterm Exam 2 — Eigenvalues` on Android, `requiresLockDownBrowser = true`); verify an explicit LockDown Browser proctoring notice appears and mobile interactive quiz/minimization bypass is blocked.

---

## 4. Planner Tab (To-Do, Weekly Calendar & Launch Rules)

- [ ] **Headers & Menu Controls:** Confirm Android renders a transparent `Column` header with bold `Planner` title, segmented `To-Do` / `Calendar` row, and top-right 3-dot options menu; confirm iOS renders a temporarily accepted `.inline` header with `.ultraThinMaterial` segmented picker (`To-Do` / `Calendar`) and top-right `...` options menu (collapsible/frosted iOS header refinement deferred).
- [ ] **To-Do Grouping & Completion Separation:** Open the Planner **3-dot options menu** to toggle **Group by Date** vs **Group by Course** and **Show Completed**. Confirm **To-Do** rows (`ToDoTaskRow` / `CompactTaskRow`) display cleanly **without list check circles**; tap any row to open Task Detail, toggle the **Personal Planner Checklist** switch, and confirm Planner status updates while its Brightspace submission badge stays distinct.
- [ ] **New Personal Task (`Tomorrow` Default):** Open **Add Personal Task** from the Planner 3-dot options menu (`NewPersonalTaskSheet` / `QuickPersonalTaskSheet`), confirm the default due date starts at **Tomorrow at 5:00 PM**, save (`Add` / `Add Task`), and verify the task appears in **To-Do** and under **External Events** in **Calendar** on Tomorrow's date.
- [ ] **Swipeable Weekly Calendar:** Switch to **Calendar**. Swipe left/right across weeks (`-12...12` weeks via `TabView(.page)` on iOS / `-26..26` 53-week `HorizontalPager` on Android); verify deadline dot indicators on days with unfinished due tasks, plus **2** collapsible sections (**Academic Tasks** for `courseId != null`, and **External Events** combining external calendar events + personal tasks `courseId == null`, collapsed by default — **no `Classes` section**).
- [ ] **In-Session vs Fresh-Launch Reset Rules:**
  1. Select **Calendar**, move to **Tomorrow**, switch to another tab and back to **Planner**: Tomorrow stays selected in-session.
  2. Force-quit and relaunch the app: **Planner segment** (`To-Do` or `Calendar`) **persists**, while **`calendarSelectedDate` resets to Today** on fresh launch. Created personal tasks, drafts, replies, and manual checklist states persist.

---

## 5. Updates Tab (Launch Default, Grouping, Reminders)

- [ ] **Headers & Unread Launch Default:** Confirm Android renders a transparent `Column` header with bold `Updates` title and segmented `All` / `Unread (N)` bar, while iOS temporarily renders `.inline` + `.ultraThinMaterial` segmented bar (`All` / `Unread`). On every fresh launch, **Updates** opens on **`Unread`** (`updatesFilter` resets to Unread on launch, while toggling to **`All`** holds only during the active session).
- [ ] **Duplicate Grouping & Expand vs Mark Read:** Find a grouped entry sharing a `contentKey` (e.g., `CS 4120` Lecture 9 / Week 9 Slides or `CS 4300` SQL Indexing Benchmark). Expand the group to inspect stacked updates; confirm expanding **does not** prematurely mark items read. Tap the group or child update to navigate to its deep-link target and confirm unread count decrements immediately (`mark-read-on-open`).
- [ ] **Empty Unread State & View All:** After opening all unread groups/items, confirm **Unread** displays an empty state with a **View All Updates** button to switch to **All**.
- [ ] **8:00 AM & Quiet Hours Reminder Rules:** Open **Settings -> Reminder Scheduler Preview** (iOS) / **Settings -> Preview Reminder Schedule** (Android). Verify default preferred time **`8:00 AM`** and quiet hours **`10:00 PM – 7:00 AM`**, confirm scheduled reminders never fire at or after a task deadline and shift outside quiet hours, and trigger a simulated local reminder preview.

---

## 6. Settings Tab (Appearance, Course Colors, Cache Clearing)

- [ ] **Appearance (`System` / `Light` / `Dark`):** Switch across all three modes and confirm contrast and readability across Home cards, Course pill bars, Grades charts, Updates badges, and PDF viewer pages (dark ink on white page canvas).
- [ ] **Course Colors & Favorites:** Open **Course Appearance** (`CourseCustomizationView` / `CourseColorsAndFavoritesSheet`), pick a different color token (from the 8 tokens) and favorite star for a course, and verify immediate propagation across Home, Courses, Course Detail, Planner, and Updates (and persistence across relaunch).
- [ ] **Cache Clearing:** Open a PDF and Video in Content so viewer disk cache is populated (`Caches/NikuViewerCache/` on iOS; `cacheDir` on Android), note the cache size in Settings, tap **Clear Cache**, and confirm reported cache drops to zero (`Zero KB` / `0 B`) while user drafts, tasks, appearance, and read state remain intact.

---

## 7. Telegram-Style Minimized Viewers & Safety Guards

- [ ] **Multi-Format Viewing:** Open a **PDF** (`Lecture 9 Slides` / `Week 9 Slides`), **Video** (`Walkthrough` / `Live Demo`), **Document** (`Lab 6 Spec` / `PersistenceStore Design Notes`), and **Web** reference (`Apple HIG` / `Material 3 Compose Components`) from Course Content or Task Detail attachments.
- [ ] **Minimize & Persistent Bar:** Tap minimize inside a viewer; confirm the compact **`MinimizedViewerBar`** / **`TelegramMinimizedViewerDock`** remains docked above the bottom bar while navigating across all 5 tabs.
- [ ] **Multi-Session Switcher:** Minimize 2+ resources (for example, a PDF and Video), tap the minimized bar/switcher (**`MinimizedViewersSwitcherSheet`**), switch back to any minimized item with state preserved, or close individual sessions. Supports unlimited logical sessions with bounded underlying background rendering resource pools (max 2 retained WebViews, eager AVPlayer/ExoPlayer teardown on minimize, 4-page Android PDF cache).
- [ ] **Active Quiz Close Warning:** Open `CS 4300` Quiz 3 -> in-app web viewer (`hasActiveQuizOrForm = true`) and attempt to close (`X` or Android Back) before submitting; confirm the warning dialog prompts before discarding the active quiz/form session (`ActiveQuizCloseAlertModifier` on iOS / `CloseActiveQuizConfirmDialog` on Android).

---

## 8. Stage Closure Verification Status (`v0.1.0-demo` — `main` @ `ec5b5ae`)

- [ ] **Android Test Suite:** Verify `./gradlew test` passes **106** unit tests across **11** test suites with `0` failures (`testDebugUnitTest` and `testReleaseUnitTest`) across persistence, models, discussion tree builder, viewer pool, cache invalidation, and PR #5 activity filters.
- [ ] **Android Native Build:** Verify `./gradlew assembleDebug` succeeds cleanly producing `android/app/build/outputs/apk/debug/app-debug.apk` (**15,272,268 bytes**).
- [ ] **iOS Test Suite (Linux):** Verify `swift test` runs **91** unit tests across **15** test suites with `0` failures on Linux host.
- [ ] **iOS Native Build:** Verify `xtool dev build` compiles and packages `ios/xtool/Niku.app` (**13,524,775 bytes** total; arm64 binary **13,206,184 bytes**) targeting `iPhoneOS27.2.sdk` with `0` errors.
- [ ] **Defensive List Snapshotting:** Confirm `DiscussionTreeBuilder` caches employ defensive copies (`ArrayList(replies)` on Android / value-typed arrays on iOS) preventing in-place mutations from bypassing cache invalidation.
- [ ] **Project Owner Manual Physical-Device Testing (Recorded Separately):** Project owner manually verified current builds on physical iPhone and Android devices (backed by PR #5 physical device screenshots in `docs/screenshots/`), observing smooth functionality and performance without significant issues; recorded distinctly from formal automated profiling.
- [ ] **Known Limitations & Outstanding Items:**
  - [ ] Pending UCM IT / Brightspace OAuth 2.0 & Valence API authorization and sandbox tenant access.
  - [ ] Deferred iOS `Planner` and `Updates` collapsible/frosted header refinements (currently using stable `.inline` + `.ultraThinMaterial`).
  - [ ] **6** `#if os(iOS)` `ViewerManager` lifecycle runtime tests in `NikuTests.swift` compile under `xtool dev build` but remain unexecuted on Linux without an iOS Simulator/device.
  - [ ] Formal quantitative hardware profiling (`dumpsys gfxinfo` / Perfetto frame distributions and Xcode Instruments / Jetsam measurements on current `ec5b5ae` code) remains outstanding.

---

## 9. UCM Institutional Demonstration & Authorization Verification Gate

- [ ] **Zero Live LMS Calls:** Verify zero outbound network requests to `ucmo.brightspace.com` are initiated during demo presentation.
- [ ] **Synthetic Persona Integrity:** Verify student profile renders as **Jordan Patel** (`demo-jordan-patel` / `UCM-DEMO-4092`, B.S. Computer Science & Mathematics) across Settings, Home header, and discussion replies.
- [ ] **Demonstration Action Badges:** Verify simulated actions are prominently labeled (`Demo / Sample Data`, `Submit (Demo)` / `Submit Assignment` + Demo confirmation, `Post Reply (Demo)` / `Post`).
- [ ] **Proctoring Lockout Integrity:** Verify `MATH 3010` Midterm Exam 2 displays the Respondus LockDown Browser institutional advisory and inhibits mobile taking.
- [ ] **Instructor-Restricted Grades:** Verify `MATH 3010` displays locked class statistics without fabricating fake student data.
- [ ] **Executive Presentation Walkthrough:** Complete dry-run rehearsal using `docs/UCM_DEMO_SCRIPT.md` (target duration: 5–7 minutes).
