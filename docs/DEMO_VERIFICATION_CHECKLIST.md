# Niku Demo Verification Checklist

Concise presenter and QA walkthrough for verifying the **Niku** academic companion across **iOS** (`ios/Sources/Niku/`) and **Android** (`android/app/src/main/java/com/niku/app/`) in offline **Demo Mode**.

---

## Pre-Check: Demo Entry & Global Chrome

- [ ] **Direct Demo Launch (Zero Login Wall):** App opens directly onto the **Home** tab with fictional UCM sample profile **Jordan Patel** (`InstitutionConfig.ucmDefault` on iOS / `InstitutionConfig.UCM` on Android).
- [ ] **Demo Indicator:** Subtle **`Demo / Sample Data`** badge renders in the Home header and Settings reflects *Demo Mode — Official Brightspace API Authorization Pending*.
- [ ] **Zero Live Brightspace Calls:** No network authentication prompt appears on launch (`DemoAcademicRepository` serves local sample fixtures; internet access is only used if the user opens an external web URL inside the in-app web viewer).
- [ ] **5-Tab Bottom Bar Order & Badges:** Tabs appear in exact order:
  1. **Home**
  2. **Courses**
  3. **Planner**
  4. **Updates** (displays live unread badge count)
  5. **Settings**

---

## 1. Home Tab (Today-First Overview)

- [ ] **Sections & Clean Feed:** Home renders greeting + date + `UCM` + `Demo / Sample Data` chip -> **Today Summary** (4 interactive stat cards routing to Planner / Updates) -> **Upcoming Deadlines** -> **Remaining Classes Today** (conditional) -> **Courses** shortcut cards. Verify **no Recent Updates feed** clutters Home.
- [ ] **0-Remaining-Classes Hiding:** When all classes for today have concluded (for example, late evening when `remainingClasses.isEmpty` / empty list), verify the entire **Remaining Classes Today** section hides cleanly with no empty placeholder card (`HomeView.swift` / `HomeScreen.kt`).
- [ ] **Home Task Rows (No Check Circles):** Upcoming Deadlines display clean task rows with course tag, due date/time, activity badge, and accent pill without completion check circles (preserving row size, spacing, density, and 5-task limit). Tapping any task row opens the full-screen Task Detail. (Completion circles remain accessible in Planner To-Do and Task Detail).

---

## 2. Courses Tab & Course Detail

- [ ] **Term Switcher & Favorites:** Toggle between **Fall 2026** (`CS 4120`, `CS 4300`, `MATH 3010`, `ENGL 2100`) and **Spring 2026 (Archived)** (`CS 3500` Software Engineering, `MATH 2410` Discrete Structures). Star/unstar a course and verify favorited courses sort first on Home and Courses.
- [ ] **Single Horizontal Category Bar:** Open any course (e.g., `CS 4120`). Confirm a **single** horizontal Apple Mail-inspired pill bar (**Overview**, **Content**, **Activities**, **Grades**, **More**) with no stacked secondary tab bar below it.
- [ ] **Overview:** Verify course header, grade badge, **Course Info** (`CourseInfoView` / `CourseInfoScreen`), clickable latest **Announcements** preview opening the full announcements sheet, and the **Next Up** (up to 3 unfinished) activities opening shared Task Detail.
- [ ] **Content Drill-Down & Sync Note:**
  - Verify the local-sync notice banner (*Saved locally — syncs to Brightspace when authorized* on Android / local sync note on iOS).
  - Drill down `Module` -> `Submodule` -> content topic and back via breadcrumb/back control (including Android system Back stepping up one folder level inside the course).
  - Toggle topic completion checkmarks and confirm parent module/submodule completion counts update.
- [ ] **Activities Filter:** Open **Activities** and switch the compact menu/dropdown filter (**All Activities**, **Incomplete Only**, **Assignments**, **Discussions**, **Quizzes**, **Exams**, **Projects**); verify tasks filter cleanly without adding extra horizontal bars.
- [ ] **Grades Section Order & Analyze (`classStatsPermitted`):**
  - Verify exact 4-part vertical section order: **1. OVERALL GRADE**, **2. GRADABLE ACTIVITIES**, **3. CLASS STATISTICS**, **4. ANALYSIS (collapsed by default)**.
  - Open **CS 4120 -> Grades** (or **ENGL 2100 -> Grades**, where `classStatsPermitted = true`):
    - **Overall Grade:** Shows prominent published course grade (`94.2% A`).
    - **Gradable Activities:** Shows all activities, scores, status; tapping any row opens Task Detail.
    - **Class Statistics:** Shows permitted class stats (mean, median, high, low).
    - **Analysis:** Collapsed by default (`> Analysis & Weights`); tap to expand category weights, breakdowns, and trend charts (without duplicate Class Statistics card).
  - Open **MATH 3010 -> Grades** across **both** iOS and Android (or archived **MATH 2410**) where `classStatsPermitted` is `false`: confirm Class Statistics displays Brightspace's instructor-restricted notice with lock icon without fabricating statistics, and Analysis starts collapsed by default.
- [ ] **Adaptive More Tools:** Compare **More** across courses to confirm tools adapt per course (`CourseMoreData` / `CourseMoreToolsBundle`) instead of showing identical blank stubs:
  - `CS 4120`: Groups, Checklists, Awards, People, and Device Lab specialty tool
  - `CS 4300`: Groups, Surveys, People, and SQL/Schema reference tool (no Awards)
  - `MATH 3010`: Checklists, Surveys, and Tutoring / exam prep tool (no Groups/People)
  - `ENGL 2100`: Groups, Checklists, Surveys, People, and Writing Center / Peer Review tool

---

## 3. Shared Task Detail Flows

Test launching Task Detail from **Home**, **Course Overview / Activities**, **Planner**, and **Updates** to confirm the same unified sheet/screen (`TaskDetailView` / `TaskDetailScreen`) handles every context:

- [ ] **Save Draft & Sample File:** Open an open assignment (e.g., `CS 4120` lab/project or `ENGL 2100` `API Documentation Draft`), enter draft text, tap **Save Draft**, attach a sample file (**Attach Sample File** on iOS / **Sample Deliverable File (Demo Picker)** on Android), close and reopen Task Detail to confirm the draft and attachment persist.
- [ ] **Simulated Submit:** Tap **Submit (Simulated Demo)** (iOS) / **Submit (Demo)** (Android); confirm status transitions locally to submitted with timestamp, clearly marked as simulated demo state.
- [ ] **Discussion Reply:** Open a discussion task (e.g., `CS 4120` discussion / `ENGL 2100` peer review), inspect seeded posts, write a reply, and tap **Post** (iOS) / **Post Reply (Demo)** (Android). Verify the reply appears immediately and persists across app restarts.
- [ ] **Interactive Quiz Web Fallback:** Open **CS 4300 Quiz 3**; confirm no broken native quiz form is shown and **Open Quiz in Brightspace Web (Demo)** (iOS) / **Open in Brightspace Web Viewer** (Android) launches the in-app web viewer (`hasActiveQuizOrForm = true`).
- [ ] **Respondus LockDown Browser Notice:** Open **MATH 3010 Midterm Exam 2** (`requiresLockDownBrowser = true`); verify an explicit LockDown Browser proctoring notice appears and mobile interactive quiz/minimization bypass is blocked.

---

## 4. Planner Tab (To-Do, Weekly Calendar & Launch Rules)

- [ ] **To-Do Grouping & Completion Separation:** Toggle **By Due Date** vs **By Course** and toggle **Show Completed**. Check/uncheck a Brightspace assignment; confirm its Planner status updates while its Brightspace submission badge stays distinct.
- [ ] **New Personal Task (`Tomorrow` Default):** Tap **`+`** (`NewPersonalTaskSheet` / `QuickPersonalTaskSheet`), confirm the default due date starts at **Tomorrow at 5:00 PM**, save a task, and verify it appears in both **To-Do** and **Calendar** on Tomorrow's date.
- [ ] **Swipeable Weekly Calendar:** Switch to **Calendar**. Swipe left/right across weeks (`TabView(.page)` on iOS / `HorizontalPager` on Android); verify numeric deadline count badges on days with due tasks, plus collapsible **Classes**, **Events**, and **Tasks Due** agenda sections for the selected day.
- [ ] **In-Session vs Fresh-Launch Reset Rules:**
  1. Select **Calendar**, move to **Tomorrow**, switch to another tab and back to **Planner**: Tomorrow stays selected in-session.
  2. Force-quit and relaunch the app: **Planner segment** (`To-Do` or `Calendar`) **persists**, while **`calendarSelectedDate` resets to Today** on fresh launch. Created personal tasks, drafts, replies, and manual checkmarks persist.

---

## 5. Updates Tab (Launch Default, Grouping, Reminders)

- [ ] **Unread Launch Default:** On every fresh launch, **Updates** opens on **`Unread`** (`updatesFilter` resets to Unread on launch, while toggling to **`All`** holds only during the active session).
- [ ] **Duplicate Grouping & Expand vs Mark Read:** Find a grouped entry sharing a `contentKey` (e.g., `CS 4120` Lecture 9 Slides or `CS 4300` SQL Indexing Benchmark). Expand the group to inspect stacked updates; confirm expanding **does not** prematurely mark items read. Tap the group or child update to navigate to its deep-link target and confirm unread count decrements immediately (`mark-read-on-open`).
- [ ] **Mark All Read:** Tap **Mark All Read** (iOS) / **Mark All as Read** (Android); confirm the Updates tab badge clears and **Unread** displays an empty state with a button to view **All**.
- [ ] **8:00 AM & Quiet Hours Reminder Rules:** Open **Reminders** preview (`ReminderPreviewView` / `ReminderScheduleSheet`). Verify default preferred time **`8:00 AM`** and quiet hours **`10:00 PM – 7:00 AM`**, confirm scheduled reminders never fire at or after a task deadline and shift outside quiet hours, and trigger a simulated local reminder preview.

---

## 6. Settings Tab (Appearance, Course Colors, Cache Clearing)

- [ ] **Appearance (`System` / `Light` / `Dark`):** Switch across all three modes and confirm contrast and readability across Home cards, Course pill bars, Grades charts, Updates badges, and PDF viewer pages (dark ink on white page canvas).
- [ ] **Course Colors & Favorites:** Open **Course Colors & Favorites** (`CourseCustomizationView` / `CourseColorsAndFavoritesSheet`), pick a different color token (from the 8 tokens) and favorite star for a course, and verify immediate propagation across Home, Courses, Course Detail, Planner, and Updates (and persistence across relaunch).
- [ ] **Cache Clearing:** Open a PDF and Video in Content so viewer disk cache is populated (`Caches/NikuViewerCache/` on iOS; `cacheDir` on Android), note the cache size in Settings, tap **Clear Cache**, and confirm reported cache drops to zero (`Zero KB` / `0 B`) while user drafts, tasks, appearance, and read state remain intact.

---

## 7. Telegram-Style Minimized Viewers & Safety Guards

- [ ] **Multi-Format Viewing:** Open a **PDF** (`Lecture 9 Slides`), **Video** (`Walkthrough`), **Document** (`Lab 6 Spec`), and **Web** reference (`Apple HIG` or external link) from Course Content or Task Detail attachments.
- [ ] **Minimize & Persistent Bar:** Tap minimize inside a viewer; confirm the compact **`MinimizedViewerBar`** remains docked above the bottom bar while navigating across all 5 tabs.
- [ ] **Multi-Session Switcher:** Minimize 2+ resources (for example, a PDF and Video), tap the minimized bar/switcher (**`MinimizedViewersSwitcherSheet`**), switch back to any minimized item with state preserved, or close individual sessions. Supports unlimited logical sessions with bounded underlying background rendering resource pools.
- [ ] **Active Quiz Close Warning:** Open **CS 4300 Quiz 3 -> Brightspace Web** (`hasActiveQuizOrForm = true`) and attempt to close (`X` or Android Back) before submitting; confirm the warning dialog prompts before discarding the active quiz/form session (`ActiveQuizCloseAlertModifier` on iOS / `CloseActiveQuizConfirmDialog` on Android).

---

## 8. Architectural & Performance Verification Status (Phase 2B Baseline)

- [ ] **Android Test Suite:** Verify `./gradlew testDebugUnitTest` runs 105 unit tests with 0 failures across persistence, models, discussion tree builder, viewer pool, and cache invalidation.
- [ ] **Android Native Build:** Verify `./gradlew assembleDebug` succeeds cleanly producing `app-debug.apk`.
- [ ] **iOS Test Suite:** Verify `swift test` runs 90 unit tests across 15 test suites with 0 failures on Linux host.
- [ ] **iOS Native Build:** Verify `xtool dev build` compiles and packages `Niku.app` targeting `iPhoneOS27.2.sdk` with 0 warnings or errors.
- [ ] **Strict UI Freeze:** Confirm zero modifications to visual styling, layouts, typography, padding, color tokens, animations, or navigation gestures.
- [ ] **Defensive List Snapshotting:** Confirm `DiscussionTreeBuilder` caches employ defensive copies (`ArrayList(replies)` on Android / value-typed arrays on iOS) preventing in-place mutations from bypassing cache invalidation.
- [ ] **Technical Debt Transparency:**
  - [ ] 6 iOS-specific lifecycle runtime tests (`#if os(iOS)`) documented as awaiting execution on physical hardware or iOS Simulator.
  - [ ] Android device-level `dumpsys gfxinfo` / Perfetto frame distributions documented as awaiting execution on connected hardware/emulator.

---

## 9. UCM Institutional Demonstration & Authorization Verification Gate

- [ ] **Zero Live LMS Calls:** Verify zero outbound network requests to `ucmo.brightspace.com` are initiated during demo presentation.
- [ ] **Synthetic Persona Integrity:** Verify student profile renders as **Jordan Patel** (`demo-jordan-patel` / `UCM-DEMO-4092`, B.S. Computer Science & Mathematics) across Settings, Home header, and discussion replies.
- [ ] **Demonstration Action Badges:** Verify simulated actions are prominently labeled (`Demo / Sample Data`, `Submit (Simulated Demo)`, `Post (Demo)`).
- [ ] **Proctoring Lockout Integrity:** Verify `MATH 3010 Midterm Exam 2` displays the Respondus LockDown Browser institutional advisory and inhibits mobile taking.
- [ ] **Instructor-Restricted Grades:** Verify `MATH 3010` displays locked class statistics without fabricating fake student data.
- [ ] **Executive Presentation Walkthrough:** Complete dry-run rehearsal using `docs/UCM_DEMO_SCRIPT.md` (target duration: 5–7 minutes).

