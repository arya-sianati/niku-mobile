# Niku Demo Verification Checklist

Concise presenter and QA walkthrough for verifying the **Niku** academic companion across **iOS** (`ios/Sources/Niku/`) and **Android** (`android/app/src/main/java/com/niku/app/`) in offline **Demo Mode** (`v0.2.5` Intelligent Downloads & Storage on `feature/v0.2.5-intelligent-storage`, building on `v0.2.4-demo`, `v0.2.3-demo`, `v0.2.2-demo`, `v0.2.1-demo`, and `v0.1.0-demo` on `main`).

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

## 8. Universal Search & Spotlight (`v0.2.1`)

- [ ] **Scroll-Aligned Entry (`Home` & `Courses` Only):** Verify the full-width search bar appears below the `Home` and `Courses` headers at the top of scroll, smoothly transitions into a compact top-bar magnifying-glass icon when scrolled down (on `Courses`, left of the 3-dot term menu) without header overlap or layout shift, and restores when scrolled back to top. Verify **Planner**, **Updates**, and **Settings** have no search bar/icon.
- [ ] **Full-Screen Overlay, Empty State & History:** Tap the search bar or compact icon to open the full-screen search overlay with keyboard focus. Before typing, verify **Recent Searches** (`<=10`), **Recently Opened** (`<=10`), and **Clear History** work and persist across relaunch (with zero suggested courses or upcoming-deadline panels, and no long-press actions).
- [ ] **Keyboard-Anchored Category Strip & Native Empty State:** Verify only the **7** category chips (`All`, `Courses`, `Activities`, `Content`, `Discussions`, `Updates`, `More`) appear in a horizontally scrollable bottom strip anchored above the keyboard (Liquid Glass capsule on iOS 26+ / material fallback on iOS 17–25; Material 3 `FilterChip` bar on Android) and settle smoothly into the bottom safe area on dismiss without overlapping a minimized viewer bar. Confirm multi-course, Term, and Completion filter UI controls are removed and zero-results renders a clean centered native empty state without mascots. Verify category selection persists across `Close -> Reopen` in-session and resets to `All` on cold launch.
- [ ] **Offline Ranking, Typo Tolerance, NL Queries & Discussions:**
  - Verify bidirectional course codes (`cs4120` matches `CS 4120`), NFD diacritic folding, and bounded typo tolerance (`<=3` chars require exact/prefix match, `4..6` allow 1 edit, `>=7` allow 2 edits).
  - Verify deterministic local-timezone NL queries (`overdue`, `today`, `tomorrow`, `this week`, `next week`, `upcoming`, `unfinished`, `completed`, `unread`).
  - Verify flat single-list ranking (no category sections/carousels), discussion threads/posts de-prioritized under `All` and ranked normally under `Discussions`, and tapping a discussion result opens the thread with ancestor branches auto-expanded and the matching reply highlighted.
- [ ] **Offline PDF Text Search, Viewer Highlighting & Cache Invalidation:**
  - Search a term inside a cached demo PDF (e.g., `eigenvalues`): verify a single result row appears with total multi-page occurrence count (e.g., `Page 1 · 3 matches`) and context snippet.
  - Tap the result: verify the PDF viewer jumps directly to the matching page, displays word-level highlights (`PDFKit` on iOS; `pdfbox-android` `Canvas` boxes on Android), and shows the Prev/Next match bar (`1 / 3` parity) + `Clear` button.
  - Clear viewer cache in **Settings -> Clear Cache**: verify PDF full-text index entries are purged while authorized title metadata remains searchable. Verify encrypted or image-only PDFs fall back gracefully to filename metadata search.
- [ ] **Back Restoration & Light/Dark Parity:** Open any Search result (Task Detail, Course Detail, Discussion, PDF Viewer, External Event, Settings subpage), press Back, and confirm exact restoration of query, active category, ranked results, and scroll position; tap `Close` to return to the originating tab (`Home` or `Courses`). Re-check Search overlay, bottom category strip, and content-first viewer toolbars/highlights in both **Light** and **Dark** themes.
- [ ] **Privacy Gates & Device Search Indexing (`Settings -> Device Search Indexing`):**
  - Confirm `mustPostFirst` hidden replies, `requiresLockDownBrowser` exam instructions/bodies (and LockDown items from Spotlight/AppSearch allowlist), and restricted `classStatsPermitted = false` stats (`MATH 3010`, `MATH 2410`) are excluded.
  - Toggle **Settings -> Device Search Indexing** off and on: verify it defaults to enabled (`true`), disabling purges `CoreSpotlight` (iOS) / `AppSearch` + `ShortcutManagerCompat` dynamic shortcuts (Android), and re-enabling rebuilds only the conservative non-sensitive title allowlist. *(Note: On Android, dynamic shortcuts surface on compatible API 25+ launchers while launcher-wide AppSearch surfacing depends on OEM launcher support; on iOS, on-device CoreSpotlight/PDFKit verification requires physical iOS hardware.)*

---

## 9. Advanced Reminders & Native Haptics (`v0.2.2`)

- [ ] **Morning Academic Summary:** Open **Settings -> Notifications & Reminders** (`NotificationsSettingsView` / `NotificationsSettingsScreen`), verify default **8:00 AM** customizable Morning Summary, confirm it summarizes overdue, due-today, and next-7-day unfinished items, and verify automatic suppression when 0 unfinished items remain.
- [ ] **Deadline Offsets & Optional Class Reminders:** Verify per-activity-type offset customization (`assignment` 2h, `discussion` 2h, `quiz` 24h/2h, `exam` & `project` 7d/24h/2h + `isImportant` / time-sensitive), personal task offsets, optional class reminders **off** by default (`15m`), and skipping of already-past offsets (no retroactive notification floods).
- [ ] **Completion Suppression & Reconciliation:** Mark an upcoming task manually complete in **Task Detail** (or submit in Demo Mode); verify its scheduled reminders cancel immediately without mutating official Brightspace submission status. Reversing completion, shifting a personal task's due date, or changing timezone (`significantTimeChangeNotification` / `TIMEZONE_CHANGED`) reconciles schedules cleanly.
- [ ] **Quiet Hours & DST:** Verify default **10:00 PM – 7:00 AM** (`22:00–07:00`) quiet hours shift affected reminders earlier (`quietStart - 5m`) while preserving `fireAt > now` and `fireAt < dueAt` across overnight ranges and DST transitions.
- [ ] **Simultaneous Deadline Grouping:** Verify reminders sharing `(dueAt, fireAt)` coalesce into a single grouped notification displaying item count and concise activity/course summary, routing to matching task(s).
- [ ] **Snooze Validation (`15m` / `30m` / `1h`):** Trigger or preview snooze options (`15m`, `30m`, `1h`); confirm snooze is accepted only when strictly `< dueAt` and outside quiet hours.
- [ ] **Lock Screen Privacy:** Verify **Hide Sensitive Lock Screen Details** defaults to `true`, redacting grades, private details, and sensitive activity titles on the Lock Screen.
- [ ] **Per-Course Mute & Per-Task Override:** Mute or customize notifications for a course in **Settings -> Notifications & Reminders**, and open **Task Detail -> Reminder Override** to customize or snooze an individual activity.
- [ ] **OS Permission, Settings Subpage & Actions:** Confirm disabling the master **Notifications** toggle disables dependent controls, OS permission status & system settings link work cleanly, **Reminder Preview** reflects active rules, notification actions expose only `View activity`, `Snooze 15m/30m/1h`, and `Dismiss` (no direct completion or submission), and the app icon badge reflects unread academic updates.
- [ ] **Native Haptics Foundation:** Toggle **Settings -> Haptic Feedback** (default `true`) and verify `Selection`, `Light interaction`, `Success`, `Warning`, and `Error` semantic haptics respect the toggle without modifying unrelated existing screens.
- [ ] **Automated Verification (`v0.2.2`):**
  - [x] **iOS Tests & Build:** `source env.sh && cd ios && swift test` (**130 tests in 17 suites passed**, including `25` deterministic fake-clock tests in `AdvancedRemindersTests.swift` covering `ReconciliationCoordinator` actor+generation serialization, 14-day morning summary horizon, snooze revalidation, and synthetic update delivery without historical replay) and `source env.sh && cd ios && xtool dev build` (**Build complete! 23.17 secs**, `ios/xtool/Niku.app` **17M**).
  - [x] **Android Tests & Build:** `source env.sh && cd android && ./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug --console=plain` (**147 tests in 13 suites passed** in Debug & Release, `0` failures/skipped, including `26` tests in `AdvancedRemindersV022Test.kt` covering `ReminderBroadcastReceiver` delivery-time state validation, rolling daily summary, snooze revalidation, and synthetic update delivery; `app-debug.apk` **33M**).
- [ ] **Platform Limitations (`v0.2.2`):** No unsupported background execution; iOS 60-request chronological cap & 14-day bounded morning summary horizon; Android `AlarmManager` Doze/reboot limits (`BOOT_COMPLETED`/`TIMEZONE_CHANGED` re-reconciliation); iOS `UNUserNotificationCenter` numeric badge vs launcher-dependent Android notification dots.

---

## 10. Home & Lock Screen Widgets (`v0.2.3`)

- [ ] **All 5 Widget Types & Sizes:** Verify all 5 read-only widgets (`DailySummary`, `NextDeadline`, `UpcomingDeadlines`, `IndividualCourse`, `Updates`):
  - **Daily Summary:** Small & Medium (Overdue, Due Today, Due This Week, Completed Today counts).
  - **Next Deadline:** Small & Medium (nearest unfinished activity + `exactSameDueCount` `+N more` indicator, course, urgency countdown/date).
  - **Upcoming Deadlines:** Small, Medium & Large (ordered upcoming activities, course, due date/time; scrollable `ListView` via `RemoteViewsService` on Android).
  - **Individual Course:** Small, Medium & Large (selected course, published overall grade if permitted/available, upcoming course deadlines).
  - **Updates:** Small, Medium & Large (unread count + recent academic updates).
  - **iOS Lock Screen Families:** `.accessoryCircular`, `.accessoryRectangular`, and `.accessoryInline` definitions in `ios/Sources/NikuWidget/NikuWidgets.swift`.
- [ ] **Native Configuration:**
  - **Android (`WidgetConfigureActivity`):** Add/reconfigure any widget (`ACTION_APPWIDGET_CONFIGURE`, `reconfigurable`) to verify course selection (required for `IndividualCourse`, optional scope on other types), `includeCompleted` toggle, and `unreadOnly` toggle persist per `appWidgetId` and clean up on `onDeleted`.
  - **iOS (`WidgetIntents.swift`):** `DailySummaryWidgetIntent`, `NextDeadlineWidgetIntent`, `UpcomingDeadlinesWidgetIntent`, `IndividualCourseWidgetIntent`, and `UpdatesWidgetIntent` `AppIntent` parameter definitions.
- [ ] **Privacy Redaction (`hideGradesOnWidgets`, `hideSensitiveOnLockScreen`, `isGradeRestricted`):**
  - Verify `IndividualCourse` hides published grade when `hideGradesOnWidgets = true` or `classStatsPermitted` / grade access is restricted (`isGradeRestricted`).
  - Verify Lock Screen projections redact sensitive activity titles and grade values when `hideSensitiveOnLockScreen = true`.
- [ ] **All 7 Empty / Unavailable / Stale States:** Verify `WidgetEmptyState` handling across `allCaughtUp`, `noCourses`, `noSelectedCourse`, `selectedCourseUnavailable`, `noPublishedGrade`, `gradeRestricted`, and `noUpdates` / `snapshotStale` without crashing or showing fabricated data.
- [ ] **Read-Only Behavior, Reliability & Deep-Link Routing:** Confirm widgets expose zero completion/submission/mark-read actions; `Completed Today` reflects local-day `manualCompletedAt`/`submittedAt` timestamps (with no invented legacy dates); `Next Deadline` `+N more` matches across Small and Medium; boundary/midnight/timezone transitions refresh widgets; and tapping a widget or collection row (via Android mutable `PendingIntent` template) routes via `niku://planner`, `niku://updates`, `niku://courses`, `niku://course/<id>`, `niku://task/<id>`, or `niku://personal/<id>` into `MainActivity` / `MainTabView` (with `CFBundleURLTypes` declared in `ios/Info.plist`).
- [ ] **Android AppWidget Registration, Resizing & Placement:** Place and resize widgets across Small/Medium/Large bounds on an Android launcher (`Niku_Pixel8_API34`), verifying `onAppWidgetOptionsChanged` layout adaptation and `widgetCategory="home_screen"` (standard AOSP/Pixel Launcher on API 24–34 does not support third-party phone Lock Screen widgets).
- [ ] **iOS WidgetKit Extension 6-Stage Build-Readiness (`xtool.widget-enabled.yml` + `NikuWidget-Info.plist` + `Entitlements/`):**
  - Source implementation (**Complete**), native extension compilation (**Verified** `arm64-apple-ios` `38.25s`), and extension embedding (**Verified** in `PlugIns/NikuWidget.appex`, `xtool 1.24.0` `stub.c` / no `Metadata.appintents`).
  - Signing/provisioning (**Blocked** by `xtool 1.24.0` `LoadCommands` entitlement error + `23M99R2PN2` Free Provisioning lacking App Groups), plus physical installation & Gallery availability (**Blocked** for `.appex`; `ios/xtool.yml` preserves `com.niku.app` free-provisioning workflow).
- [ ] **Automated Verification (`v0.2.3`):**
  - [x] **iOS Tests & Build:** `source env.sh && cd ios && swift test` (**148 tests in 18 suites passed**, including `18` deterministic tests in `WidgetTests.swift`) and `source env.sh && cd ios && xtool dev build` (**Build complete! 9.45 secs**, `ios/xtool/Niku.app` **17M**).
  - [x] **Android Tests & Build:** `source env.sh && cd android && ./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug --console=plain` (**168 tests in 14 suites** in Debug & Release, `0` failures, `0` skipped, including `21` tests in `WidgetsV023Test.kt`; `app-debug.apk` **33M**, `16s`).

---

## 11. Siri & System Shortcuts (`v0.2.4`)

- [ ] **All 8 Academic Actions (`SystemActionEngine`):** Verify deterministic behavior using local academic data and completion rules:
  1. **Due today** (`DUE_TODAY`)
  2. **Due tomorrow** (`DUE_TOMORROW`)
  3. **Next deadline** (`NEXT_DEADLINE`)
  4. **Overdue assignments** (`OVERDUE_ASSIGNMENTS`)
  5. **Open course** (`OPEN_COURSE` by name/code, routing to `niku://course/<id>`)
  6. **Search Niku** (`SEARCH_NIKU`, routing to `niku://search` or `niku://search?q=...`)
  7. **Add personal task** (`ADD_PERSONAL_TASK`, routing to `niku://new-task` or executing with confirmation)
  8. **Unread academic updates count** (`UNREAD_UPDATES_COUNT`)
- [ ] **4 App Icon Quick Actions (`Search`, `Planner`, `Updates`, `New Task`):** Long-press the Niku app icon on iOS (`UIApplicationShortcutItems` in `Info.plist` + `SystemShortcutsAdapter.swift`) and Android (`res/xml/shortcuts.xml` static shortcuts) to verify all 4 quick actions launch cleanly in both cold and warm states, call `flushPendingDrafts()`, and are blocked during an active `requiresLockDownBrowser` / quiz session.
- [ ] **Personal Task Confirmation & Idempotency:** Trigger **Add personal task** via shortcut/intent; verify default due date is **Tomorrow at 5:00 PM**, explicit confirmation is required (`requestConfirmation` on iOS / `CREATE_THING` confirmation on Android), cancelling creates no task, and repeating the same idempotency token within the bounded 64-token cache does not create duplicate tasks.
- [ ] **Course Disambiguation:** Query **Open course** with an ambiguous partial name/code (e.g., `CS` matching `CS 4120`, `CS 4300`, `CS 3500`); verify disambiguation options are returned (`requestDisambiguation` on iOS) rather than guessing or hallucinating a course.
- [ ] **Settings `System Shortcuts` Toggle:** Open **Settings -> Siri & System Shortcuts** (iOS) / **Settings -> Privacy & Security -> System Shortcuts** (Android), confirm it defaults to `true` (with backward-compatible persistence migration), and verify disabling it blocks all shortcut/deep-link/intent handlers cleanly and clears dynamic shortcut entries while clearly distinguishing OS-managed controls.
- [ ] **Privacy & Hard-Blocked Forbidden Actions:**
  - Verify lock-screen privacy redaction (`hideSensitiveLockScreenDetails && isDeviceLocked`) redacts sensitive titles/details.
  - Confirm hard-blocked forbidden actions (`GRADE_QUERY`/`gradeQuery`, `FEEDBACK_QUERY`/`feedbackQuery`, `COMPLETE_TASK`/`completeTask`, `SUBMIT_ASSIGNMENT`/`submitAssignment`, `PROTECTED_QUIZ_ACTION`/`quizAction`, `LIVE_ACTIVITY`, `TIMER`) are rejected and never executed.
- [ ] **Toolchain & Assistant Limitations (`v0.2.4`):**
  - **iOS:** `UIApplicationShortcutItem` quick actions work independently under free provisioning (`23M99R2PN2`); `NikuAppIntents.swift` and `NikuControlWidgets.swift` compile cleanly (`#if canImport(AppIntents)` / `#if canImport(WidgetKit)`), while Siri/Shortcuts `Metadata.appintents` extraction and Control Center `.appex` embedding require Xcode / paid Apple Developer provisioning.
  - **Android:** Static `res/xml/shortcuts.xml` + `<capability>` BII bindings (`OPEN_APP_FEATURE`, `CREATE_THING`, `GET_THING`) compile cleanly under `compileSdk 34`, while live Google Assistant BII routing requires Play Console App Actions verification.
- [ ] **Automated Verification (`v0.2.4`):**
  - [x] **iOS Tests & Build:** `source env.sh && cd ios && swift test` (**163 tests in 19 suites passed**, including `15` deterministic tests in `SystemShortcutsTests.swift`) and `source env.sh && cd ios && xtool dev build` (**Build complete! 1.88s**, `ios/xtool/Niku.app`, no `Metadata.appintents`).
  - [x] **Android Tests & Build:** `source env.sh && cd android && ./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug --console=plain` (**183 tests passed** in Debug & Release, `0` failures/skipped, including `15` tests in `SystemShortcutsV024Test.kt`; `BUILD SUCCESSFUL in 27s`).

---

## 12. Intelligent Downloads & Storage (`v0.2.5`)

- [ ] **No Manual Download UI:** Confirm NO download buttons, download-all / bulk download actions, Downloads tab, or routine download progress notifications appear anywhere in the app.
- [ ] **`Data & Storage` Settings Subpage:** Open **Settings -> Data & Storage** (`DataStorageSettingsView` on iOS / `DataStorageSettingsScreen` on Android); verify total cache size, compact stacked category breakdown bar (**Documents**, **Videos**, **Images**, **Other**), Wi-Fi & Mobile Data auto-download toggles (Wi-Fi on, Mobile off by default) with per-type limits (`0` = Off; defaults: Wi-Fi `20/100/10/10 MB`, Mobile `5/20/5/5 MB`), **Maximum Cache Size** picker (`1/2/5/10 GB` or `Unlimited`, default `5 GB`), per-course usage & **Clear**, and **Clear All Cache** with confirmation.
- [ ] **Protected Viewers & Safety:** Open/minimize a PDF or video in a viewer, then trigger **Clear All Cache** (or **Clear** on its course); confirm the active/minimized viewer resource is protected (`protectedBytes` / `protectedCount` reported) while student drafts, personal tasks, settings, and academic metadata remain untouched.
- [ ] **PDF Index Invalidation & Metadata Preservation:** Clear cache for a course or all cache and verify cached PDF full-text search entries are removed while authorized document title/filename metadata remains searchable.
- [ ] **Subtle Native Haptics:** Verify toggling switches, changing limits, and clearing cache trigger subtle native haptics (when **Haptic Feedback** is enabled).
- [ ] **Automated & QA Verification (`v0.2.5`):**
  - [x] **iOS Tests & Build:** `source env.sh && cd ios && swift test` (**187 tests in 20 suites passed**, including `24` deterministic tests in `IntelligentStorageTests.swift`) and `source env.sh && cd ios && xtool dev build` (**Build complete! 24.42 secs**, `ios/xtool/Niku.app`).
  - [x] **Android Tests, Build & Emulator QA:** `source env.sh && cd android && ./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug --console=plain` (**207 tests in 16 suites** in Debug & Release, `0` failures, `0` skipped, including `24` tests in `IntelligentResourceCacheTest.kt`; `app-debug.apk` **33M**, `BUILD SUCCESSFUL in 19s`), plus `Niku_Pixel8_API34` runtime QA (`Data & Storage` protected clear, 5-cycle viewer stress, widgets, and 4-slot launcher shortcuts; `docs/QA_V0.2.5_REPORT.md`).
- [ ] **Scope Limitation (`v0.2.5`):** Uses local sample fixtures and injectable mock transports only; no live Brightspace downloads. Physical iPhone runtime testing deferred pending owner availability.

---

## 13. Verification Status (`v0.2.5`, `v0.2.4-demo`, `v0.2.3-demo`, `v0.2.2-demo`, `v0.2.1-demo` & `v0.1.0-demo` Baselines)

- [x] **v0.2.5 (`feature/v0.2.5-intelligent-storage`, QA Verified / Pending Owner Review):** **187** Linux Swift tests (`20` suites, `0` failures), `xtool dev build` (`Niku.app`, `24.42s`), **207** Debug + **207** Release Android tests (`16` suites, `0` failures/skipped), `assembleDebug` (`app-debug.apk`, **33M**, `19s`), and `Niku_Pixel8_API34` emulator runtime QA (`docs/QA_V0.2.5_REPORT.md`). Uses local fixtures & injectable mock transports; physical iPhone runtime testing deferred.

- [x] **v0.2.4-demo (`main`, PR #9, Owner-Approved):** **163** Linux Swift tests (`19` suites, `0` failures), `xtool dev build` (`Niku.app`, `12.90s`, AppIntents auth/device-lock hardened), **183** Debug + **183** Release Android tests (`0` failures/skipped), `assembleDebug` (`15s`, 4-slot static quick actions prioritized), and physical iPhone / `Niku_Pixel8_API34` verification. Deferred: Siri, Apple Shortcuts, Control Center, WidgetKit `.appex`, and Google Assistant BII runtime verification.

- [x] **Android Test Suite & Runtime Verification (`v0.2.3-demo`):** Verified `cd android && ./gradlew testDebugUnitTest testReleaseUnitTest --console=plain` passes **168** Debug + **168** Release unit tests across **14** suites (`0` failures, `0` skipped), including `WidgetsV023Test` (`21` tests), `AdvancedRemindersV022Test` (`26` tests), and `UniversalSearchTest` (`15` tests). Runtime-verified on `Niku_Pixel8_API34` (`DailySummaryWidgetProvider` + `UpdatesWidgetProvider` placed on Home Screen, `WidgetConfigureActivity` reconfiguration via `⚙`, individual collection row navigation into `CS 4120 Overview`, and owner-approved).
- [x] **Android Native Build (`v0.2.3-demo`):** Verified `cd android && ./gradlew assembleDebug --console=plain` succeeds cleanly producing `android/app/build/outputs/apk/debug/app-debug.apk` (**33M**, `16s`).
- [x] **iOS Test Suite (`v0.2.3-demo`, Linux):** Verified `cd ios && swift test` runs **148** unit tests across **18** suites (`91` baseline + `14` in `UniversalSearchTests.swift` + `25` in `AdvancedRemindersTests.swift` + `18` in `WidgetTests.swift`) with `0` failures on Linux host.
- [x] **iOS Native Build (`v0.2.3-demo`):** Verified `cd ios && xtool dev build` compiles and packages `ios/xtool/Niku.app` (**17M** bundle, `9.45s`) targeting `iPhoneOS27.2.sdk` with `0` errors. Deferred: iOS WidgetKit `.appex` signing, App Group provisioning (`23M99R2PN2` Free Provisioning + `xtool 1.24.0` `LoadCommands`), App Intents metadata (`Metadata.appintents`), and physical iPhone `.appex` deployment/gallery availability.
- [x] **Prior Milestone Preservation:** `v0.2.2-demo` (`166a604`, PR #7, `147` Android / `130` Linux Swift tests), `v0.2.1-demo` (`8f28c2f`, PR #6, `121` Android / `105` Linux Swift tests), and `v0.1.0-demo` (`1cb22b7` / `ec5b5ae`, `106` Android / `91` Linux Swift tests) remain intact.
- [ ] **Known Limitations & Deferred Technical Debt:**
  - [ ] Pending UCM IT / Brightspace OAuth 2.0 & Valence API authorization and sandbox tenant access (live push notifications and remote completion sync await authorization).
  - [ ] OS notification delivery limitations: iOS 60-request pending cap & 14-day morning summary horizon; Android `AlarmManager.setAndAllowWhileIdle` Doze/OEM battery optimization constraints; launcher-dependent Android notification badge dots.
  - [ ] Future app-wide Native Haptics integration beyond the `v0.2.2` foundation (task completion toggles, pull-to-refresh thresholds, search filter selection, calendar day selection, viewer gesture snap).
  - [ ] Deferred iOS `Planner` and `Updates` collapsible/frosted header refinements (currently using stable `.inline` + `.ultraThinMaterial`).
  - [ ] The **6** `#if os(iOS)` `ViewerManager` lifecycle runtime tests in `NikuTests.swift` remain unexecuted on Linux without an iOS Simulator/device.
  - [ ] Android launcher-wide `AppSearch` surfacing varies by OEM launcher (dynamic shortcuts surface on compatible API 25+ launchers).
  - [ ] Formal quantitative hardware profiling (`dumpsys gfxinfo` / Perfetto frame distributions and Xcode Instruments / Jetsam measurements) remains deferred.

---

## 13. UCM Institutional Demonstration & Authorization Verification Gate

- [ ] **Zero Live LMS Calls:** Verify zero outbound network requests to `ucmo.brightspace.com` are initiated during demo presentation.
- [ ] **Synthetic Persona Integrity:** Verify student profile renders as **Jordan Patel** (`demo-jordan-patel` / `UCM-DEMO-4092`, B.S. Computer Science & Mathematics) across Settings, Home header, and discussion replies.
- [ ] **Demonstration Action Badges:** Verify simulated actions are prominently labeled (`Demo / Sample Data`, `Submit (Demo)` / `Submit Assignment` + Demo confirmation, `Post Reply (Demo)` / `Post`).
- [ ] **Proctoring Lockout Integrity:** Verify `MATH 3010` Midterm Exam 2 displays the Respondus LockDown Browser institutional advisory and inhibits mobile taking.
- [ ] **Instructor-Restricted Grades:** Verify `MATH 3010` displays locked class statistics without fabricating fake student data.
- [ ] **Executive Presentation Walkthrough:** Complete dry-run rehearsal using `docs/UCM_DEMO_SCRIPT.md` (target duration: 5–7 minutes).
