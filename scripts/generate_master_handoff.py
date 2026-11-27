#!/usr/bin/env python3
"""
Generator for NIKU_MASTER_HANDOFF.md
Assembles the master technical, product, and milestone handoff document
for NIKU v0.2.5 (Intelligent Downloads & Storage) building on
v0.2.4-demo, v0.2.3-demo, v0.2.2-demo (166a604), v0.2.1-demo (8f28c2f), and v0.1.0-demo (ec5b5ae).
"""

import os

OUTPUT_FILE = "/home/arya/projects/niku-mobile/NIKU_MASTER_HANDOFF.md"


def build_section_1():
    return """# NIKU MOBILE — MASTER TECHNICAL & PRODUCT HANDOFF SPECIFICATION

> **Target Audience:** Incoming Lead AI Engineer / Systems Architect & Technical Stakeholders  
> **Workspace:** `/home/arya/projects/niku-mobile`  
> **Active Branch:** `feature/v0.2.5-intelligent-storage` (branched from `main` @ `v0.2.4-demo`)  
> **Milestone Tags:** `v0.2.4-demo` (PR #9) · `v0.2.3-demo` (PR #8) · `v0.2.2-demo` (preserved at `166a604`, PR #7) · `v0.2.1-demo` (preserved at `8f28c2f`, PR #6) · `v0.1.0-demo` (preserved at `1cb22b7` / `ec5b5ae`)  
> **Current Date:** November 26, 2026  
> **Status:** **v0.2.5 Intelligent Downloads & Storage Implemented on `feature/v0.2.5-intelligent-storage` (Pending Owner Review)** (offline **UCM Demo Mode** using local sample fixtures and injectable mock transports; no live Brightspace downloads; Siri, Apple Shortcuts, Control Center, WidgetKit `.appex`, and Google Assistant BII runtime verification deferred pending Xcode / paid Apple Developer provisioning and Play Console App Actions verification). Approved post-PR #5 UI baseline preserved (with iOS `Planner` & `Updates` collapsible/frosted header refinements deferred).

---

## 1. Project Identity, Vision & Governance

### 1.1 What Niku Is and What Problem It Solves
**Niku** is a high-performance, native academic life companion and modern learning management interface designed specifically for university students.

#### The Core Problem:
Higher education learning management systems—predominantly **D2L Brightspace**—suffer from severely degraded mobile user experiences:
1. **Clunky Web Wrappers:** Existing client applications (such as *Brightspace Pulse*) rely heavily on embedded web wrappers, leading to slow page loads, poor touch responsiveness, jarring frame drops, and awkward authentication renegotiations.
2. **Cluttered and Unfiltered Communication:** Traditional LMS mobile feeds present monolithic streams of outdated system notices, discussion pings, and campus-wide bulletins without clear academic prioritization.
3. **Hidden Academic Standing:** Grade calculations, category weight breakdowns, and class statistics are buried behind multi-step drill-down menus or concealed entirely.
4. **Fragile Draft Persistence & Lack of Multitasking:** Students drafting discussion replies, reviewing slide decks, or switching between assignments frequently lose their unsubmitted text when navigating away or switching apps.
5. **No Native Document Multitasking:** Traditional mobile LMS clients force students to open PDFs or lecture videos in modal views that completely block navigation through course workflows or assignment instructions.

#### The Niku Solution:
Niku replaces this experience with a **100% native dual-platform client** (**Swift 6 / SwiftUI** on iOS and **Kotlin / Jetpack Compose Material 3** on Android) engineered around:
- **Today-First Academic Prioritization:** Immediate visibility of overdue obligations, deadlines due today, completed items today, and upcoming prioritized tasks.
- **Telegram-Style Minimized Viewer Dock:** A floating, native multi-session viewer dock allowing students to minimize PDFs, lecture videos, web pages, and discussion drafts into a persistent bottom capsule while freely browsing course modules and planner tasks.
- **Strict 4-Part Grade Architecture:** Published standing cards, gradable activity breakdowns, instructor-restricted class statistics (`classStatsPermitted`), and an expandable deep-analysis section.
- **Offline-First & Zero-Latency Draft Safety:** Debounced (300 ms) background persistence with monotonic write ordering, ensuring that keystrokes never stutter the UI and drafts are never lost or resurrected across lifecycles.
- **Single-Bar Native Course Navigation:** Replacing nested hamburger menus with a unified, horizontal 5-category pill bar (**Overview**, **Content**, **Activities**, **Grades**, **More**).

---

### 1.2 Target Users, Initial University & Expansion Strategy
- **Target Audience:** Undergraduate and graduate university students managing fast-paced course loads across technical, clinical, and humanities disciplines.
- **Initial University:** **University of Central Missouri (UCM)**.
  - Institutional Tenant: `https://ucmo.brightspace.com` (Android `InstitutionConfig.kt` also includes the `ucm.brightspace.com` demo placeholder host)
  - LMS Brand: **D2L Brightspace**
  - Fictional Pilot Persona: **Jordan Patel**, **B.S. Computer Science & Mathematics** (`jordan.patel@ucmo.edu`).
- **Future Expansion Strategy:**
  - Niku's core architecture decouples domain models and UI presentations from specific LMS networking protocols via the `AcademicDataProvider` boundary.
  - Future milestones support pluggable institutional profiles:
    - Multi-tenant Brightspace institutions via dynamic Valence endpoint resolution.
    - Subsequent LMS adapters (**Canvas LMS**, **Blackboard Learn**, **Moodle**) implementing the same `AcademicDataProvider` contract without altering SwiftUI or Jetpack Compose screens.

---

### 1.3 Technical Architecture Overview: 100% Native Dual-Platform
Niku intentionally rejects hybrid cross-platform runtimes (React Native, Flutter, Cordova, Capacitor, WebViews-as-apps) in favor of deep native platform alignment:

| Platform | Primary Language | UI Framework | Toolchain & Target | Linker & SDK |
| :--- | :--- | :--- | :--- | :--- |
| **iOS** | Swift 6.4.2 (`swift-6.4.2-RELEASE`) | SwiftUI | Linux WSL2 host + `xtool 1.24.0` (`swift-tools-version: 6.0`) | **iPhoneOS 27.2 SDK** via custom `ld64.lld` wrapper; minimum iOS `17.0` |
| **Android** | Kotlin `2.0.21` | Jetpack Compose (BOM `2024.09.03`) | OpenJDK Corretto `21.0.13` + **Gradle `8.9`** / **AGP `8.5.2`** | Android 14 (API 34, `compileSdk 34`, `minSdk 24`, `targetSdk 34`, `jvmTarget = "17"`) |

---

### 1.4 Product Philosophy & User Experience Direction
- **80% Apple-Native / Android Material 3 Minimalism, 20% Premium Niku Brand Identity:**
  - *iOS:* Genuine system materials, SF Symbols, native `TabView`, standard navigation toolbars, and real system **Liquid Glass** shaders enabled by SDK 27.2 Mach-O linking. No artificial CSS blurs or simulated glass frames.
  - *Android:* Google Material 3 design system, edge-to-edge system insets, soft rounded typography, Material 3 navigation bars, and Skia OpenGL rendering pipeline.
  - *Shared Niku Brand Accent:* 8 curated, accessible course color tokens (Cobalt, Emerald, Violet, Amber, Rose, Teal, Indigo, Cyan), subtle category pills, and clean status chips.
- **High Information Density Without Visual Clutter:**
  - Eliminates redundant cards, duplicate helper text, and nested headers.
  - Avoids completion check circles on list/dashboard deadline rows (Home Upcoming Deadlines and Planner To-Do), keeping manual completion deliberate inside Task Detail.

---

### 1.5 Demo-First Strategy & D2L Brightspace Authorization Boundary
To achieve strong UI polish and robust local persistence before live campus rollout, Niku was built strictly **Demo-First**:
1. **Abstract Repository Interface:** Presentation layers consume `AcademicDataProvider` (returning an immutable, strongly-typed `AcademicSnapshot`).
2. **Zero Unauthenticated Network Calls:** The `v0.1.0-demo` build executes zero live Brightspace calls, zero background polling, and zero web credential scraping. `isDemoMode = true` is explicitly surfaced in the UI as *"Demo / Sample Data"* and `"Demo Mode — Official Brightspace API Authorization Pending"`.
3. **Target Production Integration Requirements (UCM IT Governance):**
   - **OAuth 2.0 Authorization Code Flow with PKCE:** Public mobile client (`com.niku.app`), zero embedded client secrets.
   - **Student-Scoped Valence API Permissions:** Scopes strictly limited to read-only course data, content, grades, announcements, and student-initiated assignment submissions / discussion replies.
   - **Zero Intermediary Server Architecture:** Student academic records travel directly between UCM Brightspace and the authenticated student's personal device—aligned with **FERPA**. No third-party proxy, analytics server, or cloud scraper is permitted.
   - **Hardware-Backed Credential Storage:** Tokens reside exclusively in **iOS Keychain** and **Android Keystore-backed encrypted storage**.

---

### 1.6 What Was Explicitly Decided NOT to Build (Out of Scope & Deferred)
To safeguard application reliability, user security, and academic integrity, the following features are strictly **prohibited or deferred**:
1. **NO Native Quiz / Exam Engine:** Interactive quizzes are high-liability workflows involving server-side timers and dynamic question types. Demo Mode simulates quiz launching via the in-app web viewer (`WKWebView` / `WebViewerContent`) with active-quiz warning guards and an external browser option, while live SSO production rollout targets `ASWebAuthenticationSession` / Chrome Custom Tabs / Brightspace web.
2. **NO Respondus LockDown Browser Bypass:** Niku cannot and will never attempt to emulate or bypass Respondus LockDown Browser. When `requiresLockDownBrowser = true`, Niku renders an explicit restriction advisory directing the student to an authorized campus desktop.
3. **NO Automated Background LMS Polling:** To prevent battery drain and avoid triggering D2L HTTP 429 rate limits, Niku executes sync checks upon foreground launch, explicit pull-to-refresh, or OS-scheduled reminders within a `90`-second stale-while-revalidate freshness window (`freshnessWindow = 90` / `freshnessWindowMillis = 90_000L`).
4. **NO Intermediary Backend / Cloud Proxy:** No intermediary servers are permitted to store student grades, tokens, or submissions.
5. **NO Social Networking or Direct Messaging:** Niku is an academic life manager, not a social network. Student communication is strictly scoped to Brightspace course discussion forums.
6. **NO Course Registration or Tuition Payment Portals:** Administrative enterprise flows remain on the university's institutional portal.
"""


def build_section_2():
    return """
## 2. Complete Product Specification

### 2.1 Feature Specification Matrix

| Feature Domain | Approved Specification | Implemented Status | Verification Level | Notes & Edge Cases |
| :--- | :--- | :--- | :--- | :--- |
| **Onboarding & Demo Identity** | Direct entry to Home; Jordan Patel profile; `"Demo / Sample Data"` badge. | **Fully Implemented** | Device & Automated | No login wall in Demo Mode; `InstitutionConfig` configures UCM defaults (no separate `UCM` chip on Home). |
| **Home: Hero & Metrics** | Greeting, date, `"Demo / Sample Data"` badge; **3 metric cards (`Overdue`, `Due Today`, `Completed Today`)**. | **Fully Implemented** | Device & Automated | All 3 metric cards route to Planner To-Do. **Class schedule / `Remaining Classes` removed in Phase 1.7.** |
| **Home: Upcoming Deadlines** | Up to 5 prioritized deadlines; overdue-first ordering; NO completion check circles. | **Fully Implemented** | Device & Automated | Tapping task row opens unified Task Detail. Check circles strictly omitted. |
| **Home: Course Shortcuts** | Current-term courses (favorites first) with color accent, code, title, and `"See All"` button. | **Fully Implemented** | Device & Automated | Navigates directly to selected Course Detail or Courses tab. |
| **Courses: Term Selector** | Menu allowing switching between Current (`Fall 2026`) and Archived (`Spring 2026`) terms. | **Fully Implemented** | Device & Automated | Archived courses show read-only status. |
| **Courses: Course List Cards** | Course card with color pill, course code, title, instructor, current grade, and favorite star. | **Fully Implemented** | Device & Automated | Tapping star toggles favorite state immediately. |
| **Course Detail: Navigation** | Inline toolbar header (`course.code` + `course.title`), gradient header, top-right 3-dot options menu, 5-category bar. | **Fully Implemented** | Device & Automated | Single back button; 3-dot menu holds Favorites toggle, Course Info, and contextual Activities filters. |
| **Course: Overview** | Current letter/percent grade, Latest Announcement with `"See All"`, Next 3 unfinished activities. | **Fully Implemented** | Device & Automated | Announcement opens Announcement Detail; grade card jumps to Grades tab. |
| **Course: Content Tab** | Multi-level module/submodule hierarchy; completion indicators; file size; topic items. | **Fully Implemented** | Device & Automated | Tapping file opens native PDF/Video/Web/Document viewer. (iOS links syllabi on 4 Fall courses; Android on CS 4120 & CS 4300.) |
| **Course: Activities Tab** | All **7** filters (`All Activities`, `Incomplete Only`, `Assignments`, `Discussions`, `Quizzes`, `Exams`, `Projects`) in top-right **3-dot course options menu**. | **Fully Implemented** | Device & Automated | PR #5 removed inline filter bars; filter section appears in 3-dot menu only when Activities tab is active. |
| **Course: Grades Tab** | Strict 4-part layout: 1. Overall Grade, 2. Gradable Activities, 3. Class Stats, 4. Analysis. | **Fully Implemented** | Device & Automated | Class stats hidden when `classStatsPermitted = false` (`MATH 3010`, `MATH 2410`). Analysis collapsed by default. |
| **Course: More Tab** | Dynamic course tools (`Announcements`, `Discussions`, `Groups`, `Checklists`, `Surveys`, `Awards`, `People`, course-specific tools). | **Fully Implemented** | Device & Automated | Adaptive to `enabledMoreTools` / course bundle in snapshot. |
| **Announcements** | Full announcements list, unread indicators, HTML body rendering, attachment previews/links. | **Fully Implemented** | Device & Automated | Clean single back button; opening marks announcement read. |
| **Discussions: Structure** | Forums -> Topics -> Threads -> Nested Replies (depth capped at 3). Must-post-before-viewing gate. | **Fully Implemented** | Device & Automated | Post-first gate blocks reading replies until student posts; iterative $O(N)$ `DiscussionTreeBuilder`. |
| **Discussions: Composer** | Fixed bottom composer; replying-to author chip; persistent draft synced to dock. | **Fully Implemented** | Device & Automated | 300 ms debounced background persistence; zero typing UI lag; discard/submit cancels pending writes. |
| **Task Detail: Unified** | Full task metadata, instructions, rubric, attachment staging/upload, manual completion & Brightspace submission. | **Fully Implemented** | Device & Automated | Supports `allowsResubmission`; keeps `manualCompletedTaskIds` distinct from Brightspace submission status. |
| **Quizzes: Web Fallback** | In-app browser launch (`WKWebView`/`WebView`) in Demo Mode + external browser option; active quiz close warning. | **Fully Implemented** | Device & Automated | Protects active quiz/form DOM state against accidental dismissal or LRU eviction. |
| **LockDown Browser Guard** | Explicit advisory card for Respondus LockDown Browser exams; blocks mobile launch and dock minimize. | **Fully Implemented** | Device & Automated | Instructs student to use an authorized desktop workstation. |
| **Planner: To-Do View** | Grouped by Date or Course via top-right 3-dot menu; `ToDoTaskRow`/`CompactTaskRow` **without** list check circles. | **Fully Implemented** | Device & Automated | Tapping a row opens `TaskDetailView`/`TaskDetailScreen` to mark complete/incomplete; `Show Completed` in 3-dot menu. |
| **Planner: Calendar View** | Weekly 7-day swipe strip (`-12...12` weeks iOS / `-26..26` weeks Android); 2 collapsible sections (`Academic Tasks`, `External Events`). | **Fully Implemented** | Device & Automated | **No `Classes` section.** `External Events` combines external events + personal tasks (`courseId == nil`), collapsed by default. Resets to Today on fresh launch. |
| **Planner: Personal Tasks** | Top-right Planner 3-dot menu opens New Task sheet (`Add Personal Task`; iOS also lists `Add External Event`); defaults Tomorrow 5:00 PM. | **Fully Implemented** | Device & Automated | Segregated from LMS tasks (`courseId == nil`); full deletion supported. |
| **Updates Feed** | Segmented `All` vs `Unread` (defaults to `Unread` on fresh launch); grouped by `contentKey`. | **Fully Implemented** | Device & Automated | Expanding in-place does not mark read; opening group or item marks read and updates tab badge. |
| **Settings: Customization** | Theme (`System`, `Light`, `Dark`), 8 course accent colors, Favorites, Notification/Reminder Preview, Clear Cache, **Device Search Indexing** toggle (`true` by default). | **Fully Implemented** | Device & Automated | Course color changes propagate instantly. Disabling **Device Search Indexing** purges `CoreSpotlight` / `AppSearch` + dynamic shortcuts; re-enabling rebuilds allowlist. Retains legacy `autoHideFinishedClassesToday` toggle. |
| **Universal Search (`v0.2.1`)** | Scroll-aligned bar -> header icon on Home & Courses; native full-screen overlay (iOS 26+ Liquid Glass / M3 on Android); 7 keyboard-anchored category chips; offline ranking/typo/NL; PDF full-text search & viewer match highlights; Back restoration. | **Fully Implemented** | Physical iPhone + Visible `Niku_Pixel8_API34` + Automated Suites | Pure-Foundation (`Core/Search/`) & Pure-Kotlin (`search/`) engines across 17 authorized types. Enforces `mustPostFirst`, `classStatsPermitted`, and `requiresLockDownBrowser` exclusions. `PDFKit` (iOS) / `pdfbox-android:2.0.27.0` (Android) page jump + Prev/Next (`1 / N`) + `Clear`. |
| **Device Search (`v0.2.1`)** | iOS private on-device `CoreSpotlight` (`CSSearchableIndex`); Android `androidx.appsearch` (`LocalStorage` + API 31+ `PlatformStorage`) + `ShortcutManagerCompat` dynamic shortcuts; conservative title allowlist & deep-link validation. | **Implemented (Platform Limits Noted)** | Unit Tests & Build (iOS hardware pending) | Never exposes grades, notes, discussion bodies, PDF excerpts, or LockDown exams to OS search. iOS `CoreSpotlight`/`PDFKit` runtime pending physical iPhone; Android launcher-wide AppSearch surfacing depends on OEM launcher support (shortcuts surface on API 25+). |
| **Advanced Reminders (`v0.2.2`)** | Morning summary (`8:00 AM`, 14-day iOS horizon / Android rolling daily summary), per-type offsets (`2h`/`24h`/`7d`), optional class reminders (off), `22:00–07:00` quiet hours & DST, `(dueAt, fireAt)` grouping, completion suppression, snooze (`15m`/`30m`/`1h` `< dueAt` + revalidation), Lock Screen privacy (`true`), per-course mute & task overrides, `View activity`/`Snooze`/`Dismiss` actions, synthetic update delivery without historical replay, dedicated Settings subpage. | **Fully Implemented (Merged PR #7)** | Physical iPhone + `Niku_Pixel8_API34` + Automated Suites | `ReminderEngine.swift` (`ReconciliationCoordinator` actor+generation serialization & `UNUserNotificationCenter` via `NotificationCenterAdapter.swift`) & `ReminderScheduler.kt` (`AlarmManager`/`NotificationManagerCompat` + `ReminderBroadcastReceiver.kt` delivery-time state validation); 25 iOS / 26 Android deterministic fake-clock tests. |
| **Native Haptics Foundation (`v0.2.2`)** | Semantic `Selection`, `Light interaction`, `Success`, `Warning`, `Error` events gated by persistent `Haptic Feedback` toggle (`true` default). | **Fully Implemented (Merged PR #7)** | Physical iPhone + `Niku_Pixel8_API34` + Automated Suites | `HapticManager.swift` (`UIKitHapticDriver` / `NoOpHapticDriver`) & `HapticManager.kt`. Future screen integration candidates (completion toggle, pull-to-refresh, search filter, calendar day, viewer snap) deferred without modifying unrelated screens. |
| **Home & Lock Screen Widgets (`v0.2.3`)** | 5 read-only widgets (`DailySummary`, `NextDeadline` with `+N more` Small/Medium parity, `UpcomingDeadlines`, `IndividualCourse`, `Updates`), Small/Medium/Large + iOS Lock Screen families, native configuration (`AppIntent` / `WidgetConfigureActivity` + Android mutable `PendingIntent` template for collection rows), local-day `Completed Today` accuracy (`manualCompletedAt`/`submittedAt` with no invented legacy dates), boundary/midnight/timezone refresh, privacy redaction (`hideGradesOnWidgets`, `hideSensitiveOnLockScreen`, `isGradeRestricted`), 7 `WidgetEmptyState` states, `niku://` deep links. | **Fully Implemented (Merged PR #8)** | Android Emulator + Automated Suites | `ios/Sources/Niku/Core/Widgets/`, `ios/Sources/NikuWidget/` (`#if canImport(WidgetKit)`), `xtool.widget-enabled.yml` + `NikuWidget-Info.plist` + `Entitlements/` (source complete, `arm64-apple-ios` `38.25s`, embedded `PlugIns/NikuWidget.appex`; signing/provisioning, physical install & Gallery blocked by `xtool 1.24.0` `LoadCommands` + `23M99R2PN2` lacking App Groups), Android `widgets/` (`widgetCategory="home_screen"`, `RemoteViewsService`). Android API 24–34 has no third-party phone Lock Screen widgets on AOSP/Pixel Launcher. |
| **Siri & System Shortcuts (`v0.2.4`)** | 8 deterministic actions (`Due today`, `Due tomorrow`, `Next deadline`, `Overdue assignments`, `Open course` with disambiguation, `Search Niku`, `Add personal task` with Tomorrow 5 PM default + confirmation + bounded 64-token idempotency, `Unread updates count`), 4 app-icon quick actions (`Search`, `Planner`, `Updates`, `New Task`), `niku://` cold/warm routing (`flushPendingDrafts()` + active lockdown/quiz guard), Settings `System Shortcuts` toggle, lock-screen privacy redaction, and hard-blocked forbidden actions. | **Fully Implemented (Merged PR #9)** | Physical Devices & Automated Suites | iOS `Core/SystemShortcuts/`, `Platform/SystemShortcutsAdapter.swift` (`UIApplicationShortcutItem` works under free provisioning), `Platform/NikuAppIntents.swift`, `Sources/NikuWidget/NikuControlWidgets.swift` (`Metadata.appintents` & `.appex` embedding require Xcode / paid Apple Developer provisioning); Android `shortcuts/`, `res/xml/shortcuts.xml` + `<capability>` BII bindings (live Assistant BII routing requires Play Console App Actions verification). |
| **Intelligent Downloads & Storage (`v0.2.5`)** | Telegram-style seamless resource cache (zero manual download buttons, bulk downloads, Downloads tab, or routine download notifications), `Account/Institution/Course` isolation, atomic `.tmp` -> final rename, SHA-256 & byte-size integrity checks, concurrent deduplication, bounded transient retries, unknown-size byte cap, live network-transition cancellation, true LRU eviction by `lastAccessedAt` protecting active/minimized viewers & in-flight transfers, archived-course prefetch skip, offline revocation cleanup, PDF index invalidation, `Settings -> Data & Storage` subpage, and subtle native haptics. | **Implemented (Pending Owner Review)** | Automated Tests & Native Builds | iOS `Core/Storage/` (`ResourceCacheManager`), `Platform/AppleStorageProviders.swift` (`NWPathMonitor`, `URLSessionResourceTransport`), `UI/DataStorageSettingsView.swift`; Android `data/storage/` (`IntelligentResourceCacheManager`, `AndroidStorageProviders.kt`), `ui/screens/DataStorageSettingsScreen.kt`. Uses local fixtures & injectable mock transports only; no live Brightspace downloads. |
| **Telegram Minimized Dock** | Floating capsule above tab bar; **unlimited logical sessions** (`ViewerStackState` / `ViewerSessionManager`) with bounded rendering engines. | **Fully Implemented** | Device & Automated | Max 2 retained WebViews, eager iOS `AVPlayer` teardown, Android 4-page PDF bitmap reference cap. |
| **Live LMS Sync (Valence)** | OAuth 2.0 PKCE authentication; multi-tier SWR sync; delta tokens; HTTP 429 backoff. | **Planned (Spec Complete)** | Architectural Docs | Full specification ready in `docs/BRIGHTSPACE_*.md`; blocked pending UCM IT authorization. |

---

### 2.2 Deep Feature Behavior & Edge Cases

#### 1. Fresh Launch Initialization Rules & Schedule Removal
- **Calendar Selected Date:** On every cold or fresh launch, `calendarSelectedDate` unconditionally resets to **Today**. The last selected Planner segment (`To-Do` vs `Calendar`) persists across launches.
- **Updates Tab Filter:** On every cold launch, the active filter in Updates unconditionally resets to **Unread**.
- **Class Schedule Removal (Phase 1.7):** Class timetables and `Remaining Classes Today` cards were intentionally removed from both Home and Planner Calendar (`DemoAcademicRepository.kt` sets `classSessions = emptyList()`; `NikuStore` returns `[]` for `remainingClassesToday` and `calendarClassesForSelectedDay`). Settings retains the persisted `Auto-Hide Finished Classes Today` toggle (`autoHideFinishedClassesToday`) for schema compatibility.

#### 2. Task Completion & Checkbox Rules
- **Home Upcoming Deadlines:** Completion check circles are **omitted** on Home. Tapping anywhere on a task row navigates directly to `TaskDetailView` / `TaskDetailScreen`.
- **Planner To-Do View:** Task rows (`ToDoTaskRow` on iOS, `CompactTaskRow` on Android) also render **without** inline check circles (removed in Phase 1.5 to prevent accidental completions). Tapping a row opens `TaskDetailView` / `TaskDetailScreen` to toggle local completion (`manualCompletedTaskIds`).
- **Academic Tasks vs Personal Tasks:** Marking an academic task complete locally in `manualCompletedTaskIds` remains strictly distinct from an official Brightspace submission (`TaskSubmissionRecord`).

#### 3. Course Grades & Class Statistics Governance
- **Strict 4-Part Structure:**
  1. `OVERALL GRADE`: Published standing card (e.g. `94.2% A`), points earned vs possible, and policy note.
  2. `GRADABLE ACTIVITIES`: Complete list of gradable items with earned/max points, status chips, and feedback indicators; tapping opens Task Detail.
  3. `CLASS STATISTICS`: Placed third. Gated strictly by `classStatsPermitted`. When `false` (e.g. `MATH 3010`, `MATH 2410`), statistics are suppressed and an instructor-restricted card with a lock icon is rendered. Never estimate or fabricate statistics.
  4. `ANALYSIS`: Placed fourth. **Collapsed by default** (`isAnalyzeExpanded = false`). When expanded, displays category weights breakdown and score progression trend chart.

#### 4. Discussion Hierarchy & Draft Persistence
- **Navigation:** `CourseMoreTab` -> `CourseDiscussionsView` -> `DiscussionTopicDetailView` -> `DiscussionThreadDetailView` (plus direct routing from Course Activities / Updates / Search with `highlightedPostId` ancestor auto-expand and scroll).
- **Reply Targeting:** Tapping "Reply" on a nested post displays a dismissible chip (`Replying to [Author]`). The parent branch uncollapses automatically. Tapping "Reply to thread" targets the thread root.
- **Draft Safety:** Keystrokes update in-memory state synchronously (0 ms UI lag). JSON serialization and disk writes are debounced by 300 ms on background threads. Tab switches, thread navigation, composer dismissal, dock minimization, and app backgrounding flush pending drafts immediately. Discarding or submitting cancels pending writes and increments monotonic write tokens so stale writes never resurrect deleted drafts.

#### 5. Universal Search, PDF Full-Text & Device Indexing (`v0.2.1`)
- **Entry & Overlay Lifecycle:** Only **Home** and **Courses** expose the scroll-aligned search bar (`SearchEntryBar` / `InlineSearchBarTrigger`), collapsing smoothly to a compact top-bar magnifying-glass icon when scrolled (`Courses` places it left of the 3-dot term menu; iOS uses `.opacity`/`.allowsHitTesting`/`.accessibilityHidden` to prevent scroll layout shift). Opening Search launches a native full-screen overlay (`SearchOverlayView` / `SearchScreen`) above tabs and below pushed destinations. Tapping a result and pressing Back restores exact query, filters, ranked results, and scroll position; tapping `Close` returns to the originating tab.
- **Session vs Persistent State:** `recentSearches` / `recentSearchQueries` (`<=10`), `recentlyOpenedItems` (`<=10`), and `spotlightIndexingEnabled` (default `true`) persist locally; active category selection stays in memory across `Close -> Reopen` and resets to `All` on cold launch (simplified Search UI exposes only the 7 category chips anchored above the keyboard, removing multi-course, Term, Completion, and Advanced filter UI controls while preserving internal engine capabilities).
- **Offline Normalization, Typo Tolerance, NL & Ranking:** NFD diacritic folding, separator normalization, and bidirectional course-code tokenization (`cs4120` <-> `cs 4120`, `cs-4120`). Bounded OSA/Damerau-Levenshtein typo matching (`<=3`: 0 edits & `>=2`-char prefix only, `4..6`: max 1 edit, `>=7`: max 2 edits with opening char/transposition guard). Deterministic local-timezone NL parsing (`overdue`, `today`, `tomorrow`, `this week`, `next week`, `upcoming`, `unfinished`, `completed`, `unread`). 6-tier scoring de-prioritizes `DiscussionThread`/`DiscussionPost` by `-35` under `All` (removed under `Discussions` or explicit discussion keywords) and returns a single flat ranked list.
- **PDF Full-Text Index, Viewer Parity & Invalidation:** Off-main-thread extraction via `PDFKit` (`PdfTextExtractor.swift`) on iOS and `com.tom-roush:pdfbox-android:2.0.27.0` (`PdfBoxTextExtractor.kt`, `CoordinateTextStripper`, `INDEX_SCHEMA_VERSION = 2`) on Android, persisted outside viewer cache directories (`Application Support/Niku/Search/niku_pdf_text_index_v1.json` on iOS; disk-keyed `(documentId, fileSize, modifiedAtMillis)` store outside `cacheDir/niku_pdfs` on Android). Returns 1 row per PDF with exact multi-page `totalOccurrences` matching viewer highlight counts (`1 / N` Prev/Next bar + `Clear`), word-level highlight boxes, and encrypted / no-extractable-text detection (filename-only fallback). Clearing cache (`Clear Cache`) or evicting/replacing a file invalidates/purges its full-text index while preserving authorized title metadata.
- **Privacy Gates & Native Device Search:** Search enforces `mustPostFirst` (hides replies until student posts), `classStatsPermitted`, and `requiresLockDownBrowser` exam exclusions. OS device indexing (`CoreSpotlight` `CSSearchableIndex` on iOS; `androidx.appsearch:1.1.0-alpha03` `LocalStorage` + guarded API 31+ `PlatformStorage` and `ShortcutManagerCompat` dynamic shortcuts on Android) uses a conservative non-sensitive title allowlist excluding grades, personal notes, announcement/reply bodies, PDF excerpts, restricted stats, and `requiresLockDownBrowser` items (including linked `ContentItem`s). Deep-link launches (`onOpenURL` / `CSSearchableItemActionType` on iOS; `singleTop` + `onNewIntent` `ACTION_OPEN_SEARCH_URI` on Android) validate targets against live state and `mustPostFirst` before navigating.
"""


def build_section_3():
    return """
## 3. Approved UI/UX Design Baseline & Refinements (Post-PR #5)

### 3.1 Design Philosophy: 80% Native Apple / Android, 20% Niku Brand
Niku bridges genuine platform minimalism with a recognizable, refined academic identity:
- **iOS:** Conforms to Apple Human Interface Guidelines (HIG). Uses SF Pro, native SF Symbols (`house`, `books.vertical`, `calendar`, `bell`, `gearshape`), SwiftUI `NavigationStack` / `TabView`, system sheets, and real **Liquid Glass** materials linked against iOS `27.2` SDK.
- **Android:** Conforms to Google Material 3 guidelines. Uses Material 3 `NavigationBar`, `TopAppBar`, `SingleChoiceSegmentedButtonRow`, softly rounded typography, standard Material icons, and edge-to-edge theming.
- **Niku Identity:** Expressed through clean, uncrowded layouts, subtle 8-token course color accents, and the floating Telegram-style minimized viewer dock capsule.

---

### 3.2 Approved Current UI Baseline (`v0.2.1` on `v0.1.0-demo` Post-PR #5)

> [!IMPORTANT]
> **APPROVED UI BASELINE — PR #5 (`ec5b5ae`) + `v0.2.1` UNIVERSAL SEARCH**  
> Performance phases `2B.2.1`–`2B.2.4` strictly preserved the Phase 2A UI freeze. **PR #5** (`679b742`, `8b15386`, `fb8a794`) delivered the modern header and Course Activities filter baseline. **v0.2.1** (`feature/v0.2.1-universal-search`) adds scroll-aligned Search entry on **Home** and **Courses** only, the full-screen Search overlay, PDF viewer match bar/highlights, and **Settings -> Device Search Indexing**, while keeping **Planner** (`PlannerView.swift` / `PlannerScreen.kt`), **Updates** (`UpdatesView.swift` / `UpdatesScreen.kt`), and the 5-tab navigation shell untouched.

#### Current Platform UI Baseline Details:
1. **Home Headers & Dashboard:**
   - *iOS (`HomeView.swift`):* Uses default `.large` collapsible `.navigationTitle("Home")` inside `NavigationStack`, followed by the greeting hero card with `"Demo / Sample Data"` pill, 3 metric cards (`Overdue`, `Due Today`, `Completed Today`), `Upcoming Deadlines` (up to 5), and `Courses` shortcuts grid.
   - *Android (`HomeScreen.kt`):* Adds bold `headlineMedium` `"Home"` heading at the top of `LazyColumn`, followed by the greeting hero card with `DemoBadgeChip("Demo / Sample Data")`, 3 metric cards, `Upcoming Deadlines`, and `Courses`.
2. **Planner & Updates Headers:**
   - *Android (`PlannerScreen.kt`, `UpdatesScreen.kt`):* Replaced `Surface` top header wrappers with transparent `Column` headers featuring bold `headlineMedium` `"Planner"` / `"Updates"` titles, top-right `MoreVert` menu on Planner, and `SingleChoiceSegmentedButtonRow` (`To-Do`/`Calendar`, `All`/`Unread`).
   - *iOS (`PlannerView.swift`, `UpdatesView.swift`):* **Temporarily accepted** with `.navigationBarTitleDisplayMode(.inline)` and `VStack(spacing: 0)` segmented `Picker` wrapped in `.background(.ultraThinMaterial)` (commit `8b15386`). A collapsible large-title / frosted-header refinement for iOS Planner and Updates is **explicitly deferred** to a future UI pass.
3. **Course Activities 3-Dot Filter Menu:**
   - *Both Platforms (`CourseDetailView.swift`, `CourseDetailScreen.kt`, `CourseActivitiesView.swift`, `CourseActivitiesTab.kt`):* Removed inline filter bars from the Activities tab body and moved all **7** filter options (`All Activities`, `Incomplete Only`, `Assignments`, `Discussions`, `Quizzes`, `Exams`, `Projects`) into the top-right 3-dot course options menu (`ellipsis` / `MoreVert`), visible **only when the `Activities` tab is active**.
4. **Protected Visual Elements (Do Not Regress):**
   - Preserve 16dp/pt gutters, 12dp/pt card paddings, semantic light/dark contrast tokens, native SF Symbols / Material icons, `TabView` / `NavigationBar` shells, floating dock capsule placement (`.padding(.bottom, 54)` above iOS tab bar), and discussion composer appearance.

---

### 3.3 Design Tokens & Course Color Palette

Both platforms define the exact same 8 `CourseColorToken` values (`AcademicModels.kt` and `DesignSystem.swift`), with adaptive WCAG AA contrast variants (`accessibleInk` / `textColor` and `softTint` / `softBackgroundColor`):

| Token Name | Hex Code | ARGB (Android) | Display Name | Default Demo Course Assignment (`Fall 2026` / `Spring 2026`) |
| :--- | :--- | :--- | :--- | :--- |
| **Cobalt** | `#2563EB` | `0xFF2563EB` | Cobalt | `CS 4120`: Mobile Application Development (Fall 2026) |
| **Emerald** | `#059669` | `0xFF059669` | Emerald | `CS 4300`: Database Systems (Fall 2026) |
| **Violet** | `#7C3AED` | `0xFF7C3AED` | Violet | `MATH 3010`: Linear Algebra (Fall 2026) |
| **Amber** | `#D97706` | `0xFFD97706` | Amber | `ENGL 2100`: Technical Communication (Fall 2026) |
| **Teal** | `#0D9488` | `0xFF0D9488` | Teal | `CS 3500`: Software Engineering (Spring 2026, Archived) |
| **Rose** | `#E11D48` | `0xFFE11D48` | Rose | `MATH 2410`: Discrete Structures (Spring 2026, Archived) |
| **Indigo** | `#4F46E5` | `0xFF4F46E5` | Indigo | Personal tasks accent (Android `NikuStateHolder`) / Custom selection |
| **Cyan** | `#0891B2` | `0xFF0891B2` | Cyan | Available for custom selection |

---

### 3.4 Rejected UI Approaches & Root Causes

During development, several UI implementations were evaluated and explicitly **rejected**:

1. **Rejected: Fake Custom Tab Bar on iOS (`NikuNativeTabBar`):**
   - *Approach:* Hiding the system `TabView` via `.toolbar(.hidden, for: .tabBar)` and rendering a custom `HStack` bar.
   - *Why Rejected:* Broke Apple's native floating Liquid Glass tab bar on iOS 26+/27.2 and collided with home indicator insets. Replaced with native `TabView`.
2. **Rejected: Oversized Course Identity Banners:**
   - *Approach:* Full-bleed oversized identity headers inside `CourseDetailView`.
   - *Why Rejected:* Consumed excessive vertical viewport height on iPhone. Replaced with a compact inline navigation toolbar header + subtle gradient.
3. **Rejected: Duplicate Course Headers & Back Buttons:**
   - *Approach:* Child views (Announcements, Discussions) rendered custom back buttons alongside the navigation toolbar back button.
   - *Why Rejected:* Caused double back buttons side-by-side. Resolved by standardizing on one native toolbar back button per hierarchy level.
4. **Rejected: Completion Check Circles on Dashboard/List Rows:**
   - *Approach:* Interactive checkboxes on Home Upcoming Deadlines and Planner To-Do list rows.
   - *Why Rejected:* Cluttered lists and invited accidental taps while scrolling. Check circles were removed from Home and Planner To-Do; completion is toggled deliberately inside `TaskDetailView` / `TaskDetailScreen`.
5. **Rejected: Inline Filter Bar Above Course Activities List:**
   - *Approach:* Persistent horizontal filter controls inside `CourseActivitiesView` / `CourseActivitiesTab`.
   - *Why Rejected:* Added vertical chrome and duplicated top-bar actions. Replaced in PR #5 with the contextual `"Filter Activities"` section inside the top-right 3-dot course options menu.
"""


def build_section_4():
    return """
## 4. Technical Architecture & Codebase Map

### 4.1 Repository Structure & Key File Map

```
/home/arya/projects/niku-mobile/
├── .git/                                # Git repository (feature/v0.2.5-intelligent-storage; main @ v0.2.4-demo; v0.2.3-demo; v0.2.2-demo @ 166a604; v0.2.1-demo @ 8f28c2f; v0.1.0-demo @ ec5b5ae)
├── env.sh                               # Unified environment activation script
├── README.md                            # Project overview, UI baseline & quickstart
├── NIKU_MASTER_HANDOFF.md               # Generated master specification & handoff document
├── android/                             # Android Studio Project (Kotlin / Compose)
│   ├── build.gradle.kts                 # Root Gradle build script
│   ├── gradle/wrapper/gradle-wrapper.properties # Gradle 8.9 wrapper
│   ├── gradle/libs.versions.toml        # Version Catalog (AGP 8.5.2, Kotlin 2.0.21, Compose BOM 2024.09.03,
│   │                                    # pdfbox-android 2.0.27.0, androidx.appsearch 1.1.0-alpha03)
│   └── app/
│       ├── build.gradle.kts             # App build config (compileSdk 34, minSdk 24, targetSdk 34, jvmTarget 17)
│       └── src/
│           ├── main/
│           │   ├── AndroidManifest.xml  # App manifest (singleTop + search deep-link intent handling)
│           │   └── java/com/niku/app/
│           │       ├── MainActivity.kt                      # Single activity host, onNewIntent URI validation & flush hooks
│           │       ├── model/
│           │       │   ├── AcademicModels.kt                # Domain models, ViewerItem search fields & 8 CourseColorTokens
│           │       │   ├── InstitutionConfig.kt             # UCM config & Demo Mode constants
│           │       │   └── UserPreferences.kt               # Appearance, custom colors, search/Spotlight prefs & reminders
│           │       ├── data/
│           │       │   ├── AcademicDataProvider.kt          # Abstract provider interface & AcademicSnapshot
│           │       │   ├── BrightspaceDropboxApi.kt         # Simulated Brightspace submission payload structures
│           │       │   ├── DemoAcademicRepository.kt        # Synthetic UCM student dataset (4 Fall + 2 Spring)
│           │       │   ├── PersistenceStore.kt              # SharedPreferences store ("niku_app_state")
│           │       │   ├── PersistedStateCodec.kt           # JSON codec wrapper for PersistedAppState (v0.2.1 migration)
│           │       │   └── ReminderScheduler.kt             # v0.2.2 pure-Kotlin reminder scheduling, quiet hours, grouping & snooze
│           │       ├── platform/                            # v0.2.2 Android Notification & Haptic Platform Adapters
│           │       │   ├── HapticManager.kt                 # Semantic haptics gated by PersistedAppState.hapticsEnabled
│           │       │   ├── ReminderNotificationManager.kt   # Channels, Lock Screen redaction, actions & AlarmManager scheduling
│           │       │   └── ReminderBroadcastReceiver.kt     # Alarm delivery, View/Snooze/Dismiss actions & timezone/boot reconcile
│           │       ├── search/                              # v0.2.1 Universal Search, PDFBox & AppSearch/Shortcuts
│           │       │   ├── SearchModels.kt                  # SearchCategory (7), SearchEntityKind (17), PdfWordBox, Allowlist
│           │       │   ├── SearchNormalizer.kt              # NFD diacritic folding & bidirectional course-code tokenization
│           │       │   ├── TypoTolerance.kt                 # Bounded OSA/Damerau-Levenshtein matching
│           │       │   ├── NaturalLanguageParser.kt         # Local-timezone temporal & status modifier parser
│           │       │   ├── SearchRanker.kt                  # 6-tier scoring, -35 discussion penalty & context snippets
│           │       │   ├── PdfSearchIndexCoordinator.kt     # Disk-keyed PDF text/box index, match parity & invalidation
│           │       │   ├── NikuSearchEngine.kt              # 17-type search, privacy gates, 0-courses & Spotlight allowlist
│           │       │   ├── SearchDeepLinkValidator.kt       # Validates niku://search/<kind>/<id> & history targets
│           │       │   ├── PdfBoxTextExtractor.kt           # Off-main-thread PDFBox text & word-box extraction
│           │       │   └── NikuAppSearchManager.kt          # AppSearch (Local/API 31+ Platform) & ShortcutManagerCompat
│           │       ├── state/
│           │       │   ├── NikuStateHolder.kt               # Central state engine, Search session state & 300ms draft debounce
│           │       │   └── ViewerSessionManager.kt          # Unlimited logical viewer stack + Search PDF jump updates
│           │       ├── shortcuts/                           # v0.2.4 SystemActionEngine & SystemShortcutDeepLink
│           │       ├── widgets/                             # v0.2.3 Home Screen AppWidgets, RemoteViews & Config
│           │       │   ├── WidgetModels.kt                  # Versioned WidgetSnapshot (v1), WidgetKind & 7 WidgetEmptyState
│           │       │   ├── WidgetSnapshotCodec.kt           # Pure-Kotlin JSON codec (niku_widget_snapshot_v1)
│           │       │   ├── WidgetSnapshotBuilder.kt         # Snapshot builder reusing completion, DateMath & privacy
│           │       │   ├── WidgetViewStateProjector.kt      # 5-widget projection, redaction & empty states
│           │       │   ├── WidgetFormatting.kt              # Urgency countdown & date/time formatting
│           │       │   ├── WidgetDeepLinkRouter.kt          # niku:// deep-link builder & validator
│           │       │   ├── WidgetPrefsStore.kt              # Per-appWidgetId config & snapshot store
│           │       │   ├── WidgetSyncCoordinator.kt         # Atomic sync & AppWidgetManager updates
│           │       │   ├── NikuWidgetProviders.kt           # 5 AppWidgetProviders + onAppWidgetOptionsChanged resize
│           │       │   ├── NikuWidgetRemoteViewsService.kt  # RemoteViewsService/Factory for scrollable lists
│           │       │   └── WidgetConfigureActivity.kt       # Compose ACTION_APPWIDGET_CONFIGURE (reconfigurable)
│           │       ├── util/
│           │       │   ├── DateMath.kt                      # Calendar day-key & deadline formatting helpers
│           │       │   ├── JsonCodec.kt                     # Pure-Kotlin RFC 8259 JSON parser/serializer
│           │       │   └── QuizBrowserAdapter.kt            # Quiz link & LockDown detection adapter
│           │       └── ui/
│           │           ├── NikuApp.kt                       # Root composable, SearchScreen overlay & NavigationBar host
│           │           ├── theme/                           # Theme.kt & NikuIcons.kt
│           │           ├── components/                      # CommonComponents.kt, ReminderPreviewSheet.kt, SearchUiComponents.kt
│           │           ├── screens/                         # Home, Courses, SearchScreen, CourseDetail (+5 tabs),
│           │           │                                    # Announcements, Discussions (iterative DiscussionTreeBuilder),
│           │           │                                    # Planner, Updates, Settings, NotificationsSettingsScreen, TaskDetail
│           │           └── viewers/                         # ViewerOverlay.kt, PdfViewerContent.kt (match bar + Canvas boxes,
│           │                                                # BoundedPdfPageCache=4), PdfDemoGenerator.kt, VideoViewerContent.kt,
│           │                                                # WebViewerContent.kt, WebViewPool.kt (MAX_WEB_SESSIONS=2),
│           │                                                # DocumentViewerContent.kt
│           │   │   ├── data/storage/                      # v0.2.5 IntelligentResourceCacheManager & AndroidStorageProviders
│           │   │   └── ui/screens/DataStorageSettingsScreen.kt # v0.2.5 Data & Storage Settings subpage
│           │   ├── res/xml/shortcuts.xml              # v0.2.4 4 static quick actions + BII <capability> bindings
│           └── test/java/com/niku/app/                      # 207 JUnit tests across 16 test files:
│               ├── AcademicDataTest.kt (5)
│               ├── AdvancedRemindersV022Test.kt (26)        # v0.2.2 deterministic fake-clock, delivery validation, migration & haptics tests
│               ├── CourseDetailsAndMoreTest.kt (14)
│               ├── Phase110Test.kt (3)
│               ├── Phase17AndroidTest.kt (9)
│               ├── Phase18AndroidTest.kt (15)
│               ├── Phase2b23AlgorithmicOptimizationTest.kt (20)
│               ├── Phase2b2PersistenceTest.kt (8)
│               ├── Phase2b2ViewerLifecycleTest.kt (15)
│               ├── PlannerAndCalendarTest.kt (9)
│               ├── UniversalSearchTest.kt (15)
│               ├── UpdatesAndReminderTest.kt (2)
│               ├── ViewerSessionAndCacheTest.kt (6)
│               ├── WidgetsV023Test.kt (21)                  # v0.2.3 snapshot, projection, privacy, empty states & deep-link tests
│               ├── SystemShortcutsV024Test.kt (15)          # v0.2.4 8 actions, confirmation/idempotency, disambiguation, privacy & forbidden guards
│               └── IntelligentResourceCacheTest.kt (24)     # v0.2.5 24 contract tests (LRU, protection, network cancel, revocation, PDF index, safety)
├── ios/                                 # Native iOS Project (SwiftPM / SwiftUI / xtool)
│   ├── Package.swift                    # SwiftPM manifest (swift-tools-version: 6.0, iOS 17+, macOS 14+)
│   ├── xtool.yml                        # xtool build manifest (bundleID: com.niku.app)
│   ├── xtool.widget-enabled.yml         # xtool WidgetKit extension manifest (PlugIns/NikuWidget.appex)
│   ├── Info.plist                       # Bundle metadata, niku:// URL scheme & usage descriptions
│   ├── NikuWidget-Info.plist            # WidgetKit extension Info.plist
│   ├── Entitlements/                    # Niku.entitlements & NikuWidget.entitlements (App Groups)
│   ├── Sources/Niku/
│   │   ├── NikuApp.swift                # App entry point & scenePhase background flush observers
│   │   ├── ContentView.swift            # Root layout wrapper
│   │   ├── Core/
│   │   │   ├── AcademicModels.swift     # Sendable domain models & iterative O(N) DiscussionTreeBuilder
│   │   │   ├── AcademicDataProvider.swift # AcademicDataProvider protocol, AcademicSnapshot & DemoAcademicRepository
│   │   │   ├── BrightspaceSubmissionService.swift # Simulated Brightspace submission payload builder
│   │   │   ├── InstitutionConfig.swift  # UCM tenant & Jordan Patel sample profile
│   │   │   ├── NikuStore.swift          # @MainActor @Observable store, searchSession & 300ms draft debounce
│   │   │   ├── Persistence.swift        # Application Support atomic JSON backend & PersistenceCoordinator actor
│   │   │   ├── ViewerManager.swift      # Unlimited ViewerStackState, DiskCacheManager & Search PDF payload
│   │   │   ├── PlannerCalendarLogic.swift # Single-pass O(N) week day index & To-Do bucketing
│   │   │   ├── CourseGradesLogic.swift  # Weighted grade math, 7 CourseActivityFilter cases & stats
│   │   │   ├── UpdatesReminderLogic.swift # Quiet hours & notification grouping
│   │   │   ├── ReminderEngine.swift       # v0.2.2 pure-Foundation scheduling, quiet hours, grouping & snooze
│   │   │   ├── HapticManager.swift        # v0.2.2 semantic haptics (UIKitHapticDriver / Linux NoOpHapticDriver)
│   │   │   ├── SystemShortcuts/           # v0.2.4 Pure-Foundation SystemActionEngine
│   │   │   ├── Storage/                   # v0.2.5 Pure-Foundation ResourceCacheModels & actor ResourceCacheManager
│   │   │   ├── Widgets/                   # v0.2.3 Pure-Foundation Widget Core
│   │   │   │   ├── WidgetSnapshot.swift   # Versioned WidgetSnapshot (v1), Codec & Builder
│   │   │   │   ├── WidgetProjection.swift # 5-widget projections, 7 WidgetEmptyState & timeline schedule
│   │   │   │   └── WidgetSnapshotStore.swift # App Group / Application Support fallback store & WidgetCenter reloader
│   │   │   └── Search/                  # v0.2.1 Pure-Foundation Search Engine
│   │   │       ├── SearchModels.swift   # SearchCategory (7), SearchResult, SearchSessionState
│   │   │       ├── TextNormalizer.swift # NFD folding & bidirectional course-code tokenization
│   │   │       ├── TypoTolerance.swift  # Bounded OSA/Damerau-Levenshtein matching
│   │   │       ├── NaturalLanguageParser.swift # Local-timezone NL temporal & status modifier parser
│   │   │       ├── SnippetBuilder.swift # ~14-word context snippets with HighlightRange offsets
│   │   │       ├── SearchRanking.swift  # 6-tier scoring, -35 discussion penalty & deduplication
│   │   │       ├── PdfTextIndex.swift   # Disk-validated PDF text index outside Caches
│   │   │       ├── SpotlightAllowlist.swift # Conservative Spotlight allowlist & DeepLinkValidator
│   │   │       └── SearchEngine.swift   # 17-type search, security gates & 0-courses filtering
│   │   ├── Platform/                    # v0.2.1–v0.2.4 iOS Platform Adapters (#if canImport(...) && os(iOS))
│   │   │   ├── PdfTextExtractor.swift   # PDFKit text extraction & encrypted/no-text detection
│   │   │   ├── SpotlightIndexer.swift   # CoreSpotlight (CSSearchableIndex) rebuild & purgeAll
│   │   │   ├── NotificationCenterAdapter.swift # v0.2.2 UNUserNotificationCenter, categories, privacy & delegate
│   │   │   ├── NikuAppIntents.swift     # v0.2.4 CourseAppEntity, 8 AppIntents & NikuAppShortcutsProvider
│   │   │   ├── SystemShortcutsAdapter.swift # v0.2.4 UIApplicationShortcutItem sync & QuickActionCoordinator
│   │   │   └── AppleStorageProviders.swift  # v0.2.5 NWPathMonitor & URLSessionResourceTransport (#if os(iOS))
│   │   └── UI/
│   │       ├── MainTabView.swift        # Native TabView host, ZStack Search overlay & deep-link handlers
│   │       ├── NavigationRouter.swift   # Tab routing & navigation state
│   │       ├── DesignSystem.swift       # Course color tokens, typography, semantic styles
│   │       ├── HomeView.swift           # Large-title Home dashboard & scroll-aligned SearchEntryBar
│   │       ├── CoursesView.swift        # Term picker & course cards
│   │       ├── CoursesListView.swift    # Course row, shortcut list & scroll-aligned SearchEntryBar
│   │       ├── CourseDetailView.swift   # Inline toolbar header, 3-dot course menu & category bar
│   │       ├── CourseOverviewView.swift # Grade standing, latest announcement, next 3 activities
│   │       ├── CourseContentView.swift  # Module tree & file viewer links
│   │       ├── CourseActivitiesView.swift # Filterable activities list
│   │       ├── CourseGradesView.swift   # 4-part grade layout
│   │       ├── CourseMoreView.swift     # Dynamic course tools & checklists/surveys
│   │       ├── CourseAnnouncementsView.swift # Announcements list & detail
│   │       ├── CourseDiscussionsView.swift   # Forums, topics, threads, Equatable replies & highlightedPostId
│   │       ├── PlannerView.swift        # To-Do, -12...12 week strip & 2-section Calendar
│   │       ├── AgendaSheets.swift       # New personal task & external event sheets
│   │       ├── UpdatesView.swift        # Grouped notification center
│   │       ├── SettingsView.swift       # Preferences, course colors, Device Search Indexing, Haptic Feedback & Data & Storage link
│   │       ├── DataStorageSettingsView.swift # v0.2.5 Data & Storage subpage (stacked bar, Wi-Fi/Mobile limits, course/all clear)
│   │       ├── NotificationsSettingsView.swift # v0.2.2 dedicated Notifications & Reminders subpage
│   │       ├── ReminderPreviewView.swift # Reminder schedule inspection sheet
│   │       ├── TaskDetailView.swift     # Task details, submission, manual completion & Reminder Override/Snooze
│   │       ├── TaskSubmissionComponents.swift # Attachment preview & submission controls
│   │       ├── Search/                  # v0.2.1 Search SwiftUI Views
│   │       │   ├── SearchEntryBar.swift # SearchScrollProbe, SearchEntryBar & CompactSearchToolbarButton
│   │       │   ├── SearchResultRow.swift # Flat ranked result row with snippets & occurrence counts
│   │       │   ├── SearchOverlayView.swift # Native Liquid Glass / material overlay, keyboard-anchored 7 chips & history
│   │       │   └── SearchDestinationViews.swift # Settings & External Event Search destinations
│   │       └── Viewers/
│   │           ├── UnifiedViewerPresenter.swift # ViewerManager (@MainActor @Observable, #if os(iOS)), dock & modal
│   │           ├── NativeViewerContentViews.swift # PDFKit (+ match bar/highlights), AVPlayer & WKWebView views
│   │           └── DemoMediaCacheService.swift   # Slide & video disk cache
│   ├── Sources/NikuWidget/                # v0.2.3/v0.2.4 WidgetKit & Control Center (#if canImport(WidgetKit) && canImport(SwiftUI) && os(iOS))
│   │   ├── NikuWidgets.swift              # NikuWidgetBundle, 5 Widgets (Home Small/Medium/Large + Lock Screen)
│   │   ├── NikuControlWidgets.swift       # v0.2.4 @available(iOS 18.0, *) SearchNikuControlWidget & NewTaskControlWidget
│   │   └── WidgetIntents.swift            # AppIntent per-instance configuration (course, includeCompleted, unreadOnly)
│   └── Tests/NikuTests/
│       ├── NikuTests.swift              # 15 @Suites, 97 @Tests (91 run on Linux; 6 #if os(iOS) runtime tests)
│       ├── UniversalSearchTests.swift   # 1 @Suite, 14 @Tests (v0.2.1 Universal Search & Spotlight)
│       ├── AdvancedRemindersTests.swift # 1 @Suite, 25 @Tests (v0.2.2 deterministic fake-clock, serialization & haptics tests)
│       ├── WidgetTests.swift            # 1 @Suite, 18 @Tests (v0.2.3 snapshot, projection, privacy, empty states & deep links)
│       ├── SystemShortcutsTests.swift   # 1 @Suite, 15 @Tests (v0.2.4 deterministic fake-clock shortcut, intent & privacy tests)
│       └── IntelligentStorageTests.swift # 1 @Suite, 24 @Tests (v0.2.5 24 contract tests: LRU, protection, network cancel, revocation, PDF index)
├── docs/                                # 16 technical specifications, audits, demo docs & screenshots/
│   ├── NIKU_V0.2_MASTER_PRODUCT_SPEC.md # Approved v0.2.1–v0.2.6 product specification & evidence standard
│   ├── BUILD_RESULTS.md                 # Cross-platform build/test verification & historical runs
│   ├── PERFORMANCE_BASELINE.md          # Phase 2B.1 diagnostics & 2B.2.1–2B.2.4 optimization records
│   ├── DEMO_VERIFICATION_CHECKLIST.md   # Feature-by-feature QA verification checklist
│   ├── DEMO_DATA_CONSISTENCY_REPORT.md  # Cross-platform fixture reconciliation report
│   ├── UCM_DEMO_SCRIPT.md               # 5–7 minute stakeholder demo script
│   ├── UCM_INSTITUTIONAL_AUTHORIZATION_PACKAGE.md # Institutional approval & security package
│   ├── BRIGHTSPACE_API_COVERAGE.md      # 23-domain Valence API audit
│   ├── BRIGHTSPACE_API_REQUIREMENTS.md  # UCM IT security & OAuth 2.0 PKCE brief
│   ├── BRIGHTSPACE_QUIZ_AUTH_RESEARCH.md# Web session bridge & LockDown Browser specs
│   ├── BRIGHTSPACE_SYNC_STRATEGY.md     # Multi-tier SWR caching & conflict resolution
│   ├── ANDROID_SETUP.md                 # Corretto 21 & Android SDK setup
│   ├── IOS_SETUP.md                     # Swift 6, xtool, and physical deployment
│   ├── ANDROID_DEVICE_TEST.md           # Historical Milestone 1B physical hardware validation
│   ├── IOS_DEPLOYMENT_DIAGNOSTICS.md    # Historical Milestone 1C/1C.2 USB/IP ZLP & xtool diagnostics
│   ├── IOS_NATIVE_UI_AUDIT.md           # Historical Phase 1.9/1.10 Liquid Glass & header audit
│   └── screenshots/                     # Emulator & physical-device screenshots (PR #4 & PR #5)
└── scripts/                             # Build, preview, benchmark, USB/IP & handoff utilities
    ├── android-preview-emulator.sh      # Windows WHPX emulator launcher & deployer
    ├── ios-preview.sh                   # Loopback (127.0.0.1) WebCodecs H.265 preview server
    ├── ios-preview-check.sh             # Preview dependency & device preflight check
    ├── ios-preview-screenshot-viewer.py # iOS preview screenshot viewer server
    ├── build-usbmuxd-wsl-zlp.sh         # Isolated ZLP-free usbmuxd build script
    ├── start-usbmuxd-wsl-zlp.sh         # ZLP-free usbmuxd startup helper
    ├── benchmark_android.py             # Android benchmark helper
    ├── measure_scrolling_all.py         # Android gfxinfo scrolling harness
    ├── run_scrolling_measurements.py    # Scrolling measurement runner
    ├── generate-icons.py                # App icon generator
    ├── generate_master_handoff.py       # Generator for this master handoff document
    └── patches/                         # usbmuxd-1.1.1-wsl-zlp.patch
```

---

### 4.2 State Management & Persistence Architecture

#### Android: `NikuStateHolder.kt` & Coroutines
- **State Pattern:** Holds `persisted` (`PersistedAppState`), `snapshot` (`AcademicSnapshot`), and `taskDataVersion: AtomicLong` with thread-safe memoized query caches (`deadlinesCache`, `todaySummaryCache`, `todoGroupingCache`, `homeUpcomingCache`).
- **Immediate In-Memory Updates:** Keystrokes in `saveDiscussionDraftRecord` update in-memory state synchronously, delivering **0 ms UI typing latency**.
- **Debounced Persistence (300 ms):** `draftDebounceJob` coalesces burst typing. JSON serialization (`PersistedStateCodec.encode` via pure-Kotlin `JsonCodec`) runs off the main thread (`Dispatchers.Default` / background job).
- **Monotonic Write Ordering:** `AtomicLong` generation token (`writeGeneration`) ensures older out-of-order writes are discarded before persisting to `SharedPreferencesPersistenceStore("niku_app_state")`.
- **Immediate Flush Checkpoints:** `flushPendingPersist()` / draft flush runs synchronously on tab switching, thread navigation, composer dismissal, dock minimize/restore, and `MainActivity` lifecycle hooks (`onPause`, `onStop`).

#### iOS: `NikuStore.swift` & Swift Structured Concurrency
- **State Pattern:** `@MainActor @Observable` `NikuStore` combining `snapshot`, `persistedState`, and `taskDataVersion: UInt64` with `@ObservationIgnored` memoized query caches (`allPlannerTasks`, `prioritizedUpcomingTasks`, `homeSummaryCounts`, `toDoSections`, `calendarWeekDays`).
- **PersistenceCoordinator Actor:** Dedicated Swift `actor PersistenceCoordinator` executes `StateSerializer.encode` and atomic file writes (`ApplicationSupportPersistenceBackend` writing `Application Support/Niku/niku_persisted_state_v1.json`) off `@MainActor`.
- **Debounced Persistence (300 ms):** Cancels `debouncedDraftTask` and schedules background persistence after 300 ms idle delay.
- **Sequence Watermarks:** `writeSequenceNumber: UInt64` is checked by `PersistenceCoordinator` (`lastPersistedSequence`); stale out-of-order tasks are dropped.
- **Dual-Write Elimination:** Removed unconditional `UserDefaults.standard` duplication on every save (falling back to `UserDefaults` migration only on `loadData` if the Application Support file is missing or on write error).

---

### 4.3 Telegram-Style Minimized Viewer Dock & Bounded Resource Architecture

Niku strictly decouples **Unlimited Logical Session Metadata** from **Bounded Heavy Rendering Instances** (completed in Phase 2B.2.2 / PR #1):

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                    LOGICAL SESSION STATE (UNLIMITED)                        │
│                                                                             │
│  • Android: ViewerSessionManager (maxSessions = Int.MAX_VALUE)              │
│  • iOS: ViewerStackState (isUnlimited = true, maxSessions = nil)            │
│  • Tracks ID, Course ID, Title, Kind (PDF, Document, Video, Web, Draft),    │
│    saved scroll offset, reading page index, video playback seconds, draft   │
│                                                                             │
│  * Capacity: Unlimited logical sessions without silent eviction             │
└─────────────────────────────────────────────────────────────────────────────┘
                                       │
                                       ▼  Mapped Dynamically
┌─────────────────────────────────────────────────────────────────────────────┐
│                   HEAVY RENDERING INSTANCES (BOUNDED)                       │
│                                                                             │
│  • iOS WKWebView / Android WebView: Bounded pool (MAX 2 instances)          │
│    - Protects active forms/quizzes (hasActiveQuizOrForm / candidate)        │
│    - Android WebViewSessionTracker tracks submittedQuizIds post-submit      │
│  • iOS AVPlayer / Android ExoPlayer: Eager teardown on dock minimize        │
│    - iOS ViewerManager cancels periodic time observers & sets player = nil  │
│  • Android PDF Bitmaps: BoundedPdfPageCache (MAX 4 page references)         │
│    - Evicts references safely without calling Bitmap.recycle()              │
└─────────────────────────────────────────────────────────────────────────────┘
```

#### Implementation Notes Across Platforms:
- **Placement & Materials:** Floats as a capsule above the bottom navigation bar (`ZStack(alignment: .bottom)` at `.padding(.bottom, 54)` with `.ultraThinMaterial` on iOS; `MinimizedViewerBar` above `NavigationBar` on Android).
- **iOS Separation of Concerns:** Logical stack types (`ViewerStackState`, `ViewerSession`, `DiskCacheManager`) reside in `ios/Sources/Niku/Core/ViewerManager.swift`, while `class ViewerManager` (`@MainActor @Observable`, `#if os(iOS)`) owning `WKWebView` (`maximumRetainedWebViews = 2`) and `AVPlayer` teardown lives in `ios/Sources/Niku/UI/Viewers/UnifiedViewerPresenter.swift`.
- **Active Quiz Safeguard:** Closing a session with `hasActiveQuizOrForm = true` triggers an explicit confirmation warning dialog (`"Assessment in Progress"`). Minimizing a `requiresLockDownBrowser = true` exam is blocked.
"""


def build_section_5():
    return """
## 5. Development Environment, Toolchains & Workarounds

### 5.1 Host System & Toolchain Architecture
The primary development workstation operates under a hybrid **Windows 11 Host + WSL2 Ubuntu 24.04 LTS Linux** architecture:

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                        WINDOWS 11 HOST (DEVELOPER PC)                       │
│                                                                             │
│  • Android Emulator: Windows SDK WHPX-accelerated (Niku_Pixel8_API34)       │
│  • Hardware USB Bus: Apple iPhone (05ac:12a8), Android Handset (22b8)       │
│  • USB Passthrough Controller: usbipd-win (v4.3.0+)                         │
│  • Visual Desktop Preview: Google Chrome via WebCodecs (http://127.0.0.1)  │
└─────────────────────────────────────────────────────────────────────────────┘
                                       │  Shared Loopback & USB/IP
                                       ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│                          WSL2 UBUNTU 24.04 LTS (BUILD HOST)                 │
│                                                                             │
│  • OpenJDK Corretto 21.0.13 (/home/arya/.jdks/corretto-21)                  │
│  • Android SDK 34 Platform-Tools & Build-Tools (/home/arya/android-sdk)     │
│  • Swift 6.4.2 Toolchain (/home/arya/.swift/current)                        │
│  • xtool 1.24.0 (/home/arya/.xtool/current) + Darwin iPhoneOS 27.2 SDK     │
│  • Isolated ZLP-Free usbmuxd Daemon (/home/arya/.local/opt/usbmuxd-wsl-zlp) │
│  • Environment Script: source env.sh                                        │
└─────────────────────────────────────────────────────────────────────────────┘
```

---

### 5.2 Environment Activation Script (`env.sh`)

Every terminal session must activate the environment by sourcing `env.sh` from the repository root:

```bash
source env.sh
```

#### Exact Contents of `env.sh`:
```bash
#!/usr/bin/env bash
# Project Niku — Unified Mobile Development Environment (Android & iOS)
# Usage: source env.sh

# Android & Java Configuration
export JAVA_HOME="/home/arya/.jdks/corretto-21"
export ANDROID_HOME="/home/arya/android-sdk"
export ANDROID_SDK_ROOT="/home/arya/android-sdk"

# Swift & iOS Configuration
export SWIFT_HOME="/home/arya/.swift/current"
export XTOOL_HOME="/home/arya/.xtool/current"

# Shared Library Paths (required for ~/.local/bin/idevice* and usbmuxd 1.1.1; xtool wrapper filters this out so DT_RUNPATH $ORIGIN/../lib wins)
case ":${LD_LIBRARY_PATH:-}:" in
  *":/home/arya/.local/lib/x86_64-linux-gnu:"*) ;;
  *) export LD_LIBRARY_PATH="/home/arya/.local/lib/x86_64-linux-gnu${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}" ;;
esac

# Prepend toolchain and user binaries to PATH
export PATH="$HOME/.local/bin:$SWIFT_HOME/usr/bin:$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
```

---

### 5.3 Critical Hardware & Build Workarounds

#### 1. Mach-O `LC_BUILD_VERSION` SDK Rewrite (SwiftUI Liquid Glass Fix)
- **Problem:** Stock `xtool dev build` linked against the Darwin SDK recorded `sdk 17.0` inside Mach-O `LC_BUILD_VERSION`. Apple's runtime detects `sdk < 26.0` and activates backward-compatibility mode, disabling Liquid Glass materials and floating tab bars.
- **Solution:** Linker argument rewriter at `/home/arya/.swiftpm/swift-sdks/darwin.artifactbundle/toolset/bin/ld64.lld` intercepts `-platform_version ios <min> <sdk>` and rewrites it to `-platform_version ios 17.0 27.2.0` (`sdk 27.2`).

#### 2. `xtool` `LD_LIBRARY_PATH` Library Isolation
- **Problem:** `~/.local/lib/x86_64-linux-gnu` contains CLI `libimobiledevice` libraries that collided with `xtool`'s bundled `libusbmuxd-2.0.so.7`, causing `LockdownClient.Error.muxError`.
- **Solution:** Wrapper at `/home/arya/.local/bin/xtool` strips `~/.local/lib/x86_64-linux-gnu` from `LD_LIBRARY_PATH` before invoking `~/.xtool/current/usr/bin/xtool`.

#### 3. WSL2 `usbipd-win` Zero-Length Packet (ZLP) Drop Fix
- **Problem:** `usbmuxd 1.1.1` chunked AFC payloads at `USB_MTU = 49152` (exact multiple of `wMaxPacketSize = 512`), emitting 0-byte ZLPs that `usbipd-win` dropped, stalling `.ipa` installation at `[Connecting] 100%`.
- **Solution:** Isolated, patched `usbmuxd 1.1.1` binary at `/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd` (via [`scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch`](scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch)) setting `USB_MTU = 16383`. Launch as the normal user (without `sudo` so `$HOME` stays `/home/arya`) via `./scripts/start-usbmuxd-wsl-zlp.sh`.

#### 4. Windows Apple Background Services Conflict
- **Problem:** Windows Store "Apple Devices" services (`AppleDevices*`, `AppleMobileDeviceProcess`) lock the physical iPhone USB interface (`05ac:12a8`), causing `usbipd attach` to fail with `Device busy (exported)`.
- **Solution:** Stop Windows Apple background processes before attaching:
  ```powershell
  # Run in Windows PowerShell (Administrator):
  Get-Process *apple* | Stop-Process -Force
  usbipd bind --force --busid 1-4
  usbipd attach --wsl --busid 1-4
  ```

#### 5. iOS 27.2 Programmatic CLI Launch Limitation
- **Finding:** `xtool launch --usb` fails on iOS 17+/27.2 (`DebugserverClient.Error.unknown`) because Apple's CoreDevice RemoteXPC stack requires CoreDevice DVT tunneling or manual launch.
- **Workflow:** Deploy via `cd ios && xtool dev --usb`, then launch via `pymobiledevice3 developer dvt launch com.niku.app` (when RemoteXPC tunnel is active) or tap the **Niku** app icon on the iPhone Home Screen.

---

### 5.4 Standard Build, Test & Preview Commands

#### Android:
```bash
source env.sh
cd /home/arya/projects/niku-mobile/android

# Run full unit test suite (Debug + Release):
./gradlew test
# Or Debug suite only:
./gradlew testDebugUnitTest

# Build debug APK:
./gradlew assembleDebug
# Output APK: /home/arya/projects/niku-mobile/android/app/build/outputs/apk/debug/app-debug.apk

# Deploy to connected device / emulator:
adb install --no-streaming -r app/build/outputs/apk/debug/app-debug.apk
```

#### iOS:
```bash
source env.sh
cd /home/arya/projects/niku-mobile/ios

# Run Linux Swift unit tests (147 Foundation/Core tests across 18 suites; 6 #if os(iOS) tests excluded on Linux):
swift test

# Build native Mach-O application bundle (compiles full iOS target including #if os(iOS) tests):
xtool dev build
# Output bundle: /home/arya/projects/niku-mobile/ios/xtool/Niku.app

# Deploy to physical iPhone over USB:
cd /home/arya/projects/niku-mobile
./scripts/start-usbmuxd-wsl-zlp.sh
cd ios && xtool dev --usb
```

#### Live Previews:
- **Android Emulator Preview:**
  ```bash
  ./scripts/android-preview-emulator.sh start
  ./scripts/android-preview-emulator.sh deploy
  ./scripts/android-preview-emulator.sh status
  ./scripts/android-preview-emulator.sh stop
  ```
- **iPhone Desktop Preview Server (WebCodecs H.265 on `127.0.0.1`):**
  ```bash
  ./scripts/ios-preview-check.sh
  ./scripts/ios-preview.sh --open
  ```
"""


def build_section_6():
    return """
## 6. Complete Development History & Chronological Timeline

### Milestone 1: Foundations & Hardware Validation
- **Milestone 1A (`40eb659`):** Initial native Android (Compose) and iOS (SwiftUI) proof of concept. Established baseline architectures and repository structure.
- **Milestone 1B (`7b7ef14`):** Physical Android hardware deployment on Motorola `moto g play - 2024` (Android 14 API 34). Validated cold launch (`2,747 ms`) and UI dump verification.
- **Milestone 1C & 1C.2 (`e9acfd3`, `c9d67e0`):** Physical iPhone 16 (`iPhone18,1`, iOS 27.2) deployment diagnostics. Isolated `LD_LIBRARY_PATH` wrapper for `xtool`, built ZLP-free `usbmuxd 1.1.1` patch resolving `usbipd-win` bulk packet drops, and verified native SwiftUI execution on hardware.

### Milestone 2: Core Academic Workflows (Phases A–E)
- **Phase A (`9c1d2c9`, `c413020`):** Foundation, domain models, and persistence.
- **Phase B (`4100f7d`, `919431e`):** Home dashboard, Courses list, Course Overview, Planner, Updates, and Settings.
- **Phase C (`e8b9268`, `1f91452`):** Content module tree, Activities tab, Task Detail, Grade calculations, and More tab.
- **Phase D (`5cf623e`, `ada9dd5`):** Native PDF, Video, and Web viewers; initial Telegram-style minimized viewer dock.
- **Phase E (`1e30d16`, `c8558ff`):** QA contrast fixes, dark mode PDF rendering, WebView callback guards, and dynamic type scaling.

### Milestone 3: Previews & Visual Parity
- **Milestone 3 & 3B (`dc69671` to `8ff6583`):** Added Windows Android WHPX emulator helpers (`scripts/android-preview-emulator.sh`) and loopback iOS desktop preview (`scripts/ios-preview.sh`). Removed completion check circles from Home Upcoming Deadlines and standardized Course Grades into the 4-part layout.

### Phase 1 Redesign & User Feedback Refinements (Phases 1.5–1.10)
- **Phase 1 Redesign (`3ce1996`, `39594f8`):** Native UI overhaul across both platforms.
- **Phases 1.5–1.8.1 (`b24f137` to `070f072`):** Removed inline check circles from Planner To-Do (Phase 1.5), removed class schedule / Remaining Classes Today (Phase 1.7), added assignment file picker/resubmission policies, Media3 ExoPlayer on Android, and dock persistence for discussion drafts.
- **Phase 1.9 (`8ad56e5`):** Discussion dark-mode contrast fixes, nested reply targeting chips, camera EXIF normalization, and in-app browser docking.
- **Phase 1.10 (`162f69b`):** Restored native Liquid Glass on iOS via Darwin SDK 27.2 Mach-O linking (`2bd80f8`), restored native `TabView`, eliminated fake custom tab bar, and cleaned up duplicate course headers.

### Phase 2A: Native UI Polish
- **`c3b478f`:** Apple-inspired calendar styling, grades ring charts, official app icon integration across densities, and smooth sheet transitions.

### Phase 2B: Performance Optimization & Architecture Hardening (PRs #1–#3)
- **Phase 2B.1 (`cfdb9fb`):** Diagnostic audit and baseline profiling across Pixel 8 API 34 emulator and iOS microbenchmarks under strict UI Freeze.
- **Phase 2B.2.1 (`9425f50`):** Discussion Draft Persistence Optimization — 300 ms debounced background persistence, monotonic write ordering, zero draft resurrection, lifecycle flushes, and removal of redundant iOS `UserDefaults` mirror writes.
- **Phase 2B.2.2 — PR #1 (merge `85fd08b`, branch tip `7d23c81`, Nov 22, 2026):** Viewer Lifecycle Hygiene & Process Bounding — decoupled unlimited logical session stacks (`ViewerStackState` / `ViewerSessionManager`) from bounded rendering engines (`maximumRetainedWebViews = 2` on iOS, `WebViewSessionTracker` `MAX_WEB_SESSIONS = 2` with `submittedQuizIds` & quiz candidate protection on Android, eager iOS `AVPlayer` teardown on minimize, Android `BoundedPdfPageCache` capped at 4 page references without unsafe `Bitmap.recycle()`).
- **Phase 2B.2.3 — PR #2 (merge `9ac0171`, branch tip `f1458a6`, Nov 22, 2026):** Algorithmic Optimization & Query Memoization — single-pass $O(N)$ iterative `DiscussionTreeBuilder` with heap-allocated stacks (10,000-node cycle/depth safety, 16-entry cache with exact content validation), SwiftUI `DiscussionRepliesSection` `Equatable` isolation, single-pass $O(N)$ 7-day calendar deadline indexing, and monotonic `taskDataVersion` query memoization.
- **Phase 2B.2.4 — PR #3 (merge `1b2232e`, branch tip `30d9e92`, Nov 22, 2026):** Performance Verification & Regression Profiling — defensive mutable-list snapshot audit in Kotlin `DiscussionTreeBuilder`, regression tests (`105` Android / `90` Linux + `6` `#if os(iOS)`), and explicit audit of host hardware profiling availability vs synthetic microbenchmarks.

### Phase 3: UCM Demo Readiness & PR #5 UI Refinements (PRs #4–#5)
- **Phase 3 — PR #4 (merge `2684ad4`, branch tip `c515bd6`, Nov 22, 2026):** UCM Demo Readiness & Institutional Authorization Preparation — authored `docs/UCM_INSTITUTIONAL_AUTHORIZATION_PACKAGE.md`, `docs/UCM_DEMO_SCRIPT.md`, `docs/DEMO_DATA_CONSISTENCY_REPORT.md`, updated `docs/DEMO_VERIFICATION_CHECKLIST.md`, reconciled `Jordan Patel` @ UCM demo dataset, and captured Android emulator verification screenshots (`docs/screenshots/ucm_demo_*.png`).
- **PR #5 (merge `ec5b5ae`, branch tip `fb8a794`, Nov 24, 2026):** Modern Headers & Activity Filter Menu — iOS Home `.large` collapsible title (`HomeView.swift`), Android bold `Home` heading and transparent `Planner`/`Updates` headers (`HomeScreen.kt`, `PlannerScreen.kt`, `UpdatesScreen.kt`), relocated all 7 Course Activities filters into the top-right 3-dot course options menu (shown on `Activities` tab only), temporarily retained iOS `Planner`/`Updates` `.inline` + `.ultraThinMaterial` segmented headers (`8b15386`), and captured 23 iOS/Android screenshots (`docs/screenshots/`).
- **Stage Closure (`v0.1.0-demo`, Nov 24, 2026):** Verified zero unmerged commits across all 5 completed feature branches and deleted them locally and on `origin`, passed all cross-platform builds and unit tests cleanly on `main` @ `ec5b5ae`, created/pushed annotated tag `v0.1.0-demo`, and closed docs reconciliation on `main` @ `18da17a`.

### Phase 4: v0.2.1 — Universal Search & Spotlight (`feature/v0.2.1-universal-search`)
- **v0.2.1 Universal Search & Spotlight (Nov 25, 2026, `feature/v0.2.1-universal-search`):** Implemented native cross-platform offline Universal Search and device indexing per `docs/NIKU_V0.2_MASTER_PRODUCT_SPEC.md`:
  - **Entry & Navigation:** Scroll-aligned inline search bar -> compact top-bar icon on `Home` and `Courses` only (`HomeView.swift` / `CoursesListView.swift`, `HomeScreen.kt` / `CoursesScreen.kt`), native full-screen Search overlay (`SearchOverlayView.swift` / `SearchScreen.kt`), 1-step Back restoration of query/filters/results/scroll, and `Close` returning to origin tab.
  - **Search Core & Native UX:** 7 keyboard-anchored category chips (`All`..`More`) above the keyboard (iOS 26+ Liquid Glass capsule with `.regularMaterial` fallback + `ContentUnavailableView`; Android M3 `FilterChip` strip + `surfaceContainerHigh` search bar + `BackHandler`), NFD/course-code normalization, bounded OSA/Damerau-Levenshtein typo tolerance, deterministic local-timezone NL parsing, 6-tier ranking with `-35` discussion penalty under `All`, Recent Searches/Opened (`<=10`) + `Clear History`, and content-first auto-hiding PDF/Document/Web/Video viewers with native Share Sheets (`UIActivityViewController` / Android `Intent.ACTION_SEND`), floating page counters, and Telegram-style minimized bars.
  - **PDF Full-Text Search & Viewer Highlighting:** `PDFKit` (`PdfTextExtractor.swift`) on iOS and `com.tom-roush:pdfbox-android:2.0.27.0` (`PdfBoxTextExtractor.kt` with `CoordinateTextStripper` word-level `PdfWordBox` bounds, `INDEX_SCHEMA_VERSION = 2`) on Android, exact multi-page occurrence parity (`1 / N` Prev/Next bar + `Clear`), and cache invalidation on `Clear Cache` or file eviction.
  - **Privacy & Native Device Search:** Enforces `mustPostFirst`, `classStatsPermitted`, and `requiresLockDownBrowser` exclusions; iOS private `CoreSpotlight` (`CSSearchableIndex`) + deep-link validation; Android `androidx.appsearch:1.1.0-alpha03` (`LocalStorage` + guarded API 31+ `PlatformStorage`) + `ShortcutManagerCompat` dynamic shortcuts + `singleTop`/`onNewIntent` URI validation; `Settings -> Device Search Indexing` toggle (default `true`).
  - **Stage Closure (`v0.2.1-demo`, Nov 25, 2026):** Owner-approved at `53f3598` on physical iPhone (`arya’s iPhone`, iOS `27.2.1`) and `Niku_Pixel8_API34` Android emulator, merged via PR #6 (`0a9d18d`), and tagged `v0.2.1-demo` (`8f28c2f`).

### Phase 5: v0.2.2 — Advanced Reminders & Native Haptics Foundation (`feature/v0.2.2-advanced-reminders`)
- **v0.2.2 Advanced Reminders & Native Haptics (Nov 25, 2026, `feature/v0.2.2-advanced-reminders`):** Implemented cross-platform local notification scheduling, reconciliation, Settings UI, and semantic haptics per `docs/NIKU_V0.2_MASTER_PRODUCT_SPEC.md`:
  - **Core Scheduling, Serialization & Reliability (`ReminderEngine.swift` / `ReminderScheduler.kt`):** Morning Academic Summary (default `8:00 AM`, 14-day iOS horizon / Android rolling daily summary, overdue/today/7d, suppressed when 0), per-activity-type offsets (`assignment`/`discussion` `2h`, `quiz` `24h`/`2h`, `exam`/`project` `7d`/`24h`/`2h` + `isImportant`), optional class reminders (off by default, `15m`), `22:00–07:00` quiet hours shifting (`quietStart - 5m`, skipping `<= now` or `>= dueAt`) & DST/timezone safety, simultaneous `(dueAt, fireAt)` grouping, completion suppression (manual vs Brightspace without mutating official status), snooze validation & revalidation (`15m`/`30m`/`1h` strictly `< dueAt`, outside quiet hours, and dropped if completed/muted), Lock Screen privacy redaction (`hideSensitiveLockScreenDetails = true`), 60-request iOS chronological cap, `ReconciliationCoordinator` actor+generation serialization preventing stale async restores, and synthetic update delivery without historical catalog replay.
  - **Platform Adapters & UI:** `NotificationCenterAdapter.swift` (`UNUserNotificationCenter` categories `VIEW_ACTIVITY`, `SNOOZE_15M`, `SNOOZE_30M`, `SNOOZE_1H`, `DISMISS_REMINDER` + badge sync) on iOS; `ReminderNotificationManager.kt` + `ReminderBroadcastReceiver.kt` (`AlarmManager` + delivery-time state validation + channels + `TIMEZONE_CHANGED`/`BOOT_COMPLETED`/`MY_PACKAGE_REPLACED` reconciliation) on Android; dedicated `NotificationsSettingsView.swift` / `NotificationsSettingsScreen.kt` subpage, `TaskDetail` Reminder Override + Snooze, and backward-compatible v0.2.1 JSON migration.
  - **Native Haptics Foundation (`HapticManager.swift` / `HapticManager.kt`):** Semantic `Selection`, `Light interaction`, `Success`, `Warning`, and `Error` haptics gated by persistent `Haptic Feedback` toggle (`hapticsEnabled = true` default) in Settings; future screen-level haptic candidates documented without modifying unrelated screens.
  - **Stage Closure (`v0.2.2-demo`, Nov 25, 2026):** Owner-approved on physical iPhone (`arya’s iPhone`, iOS `27.2.1`) and `Niku_Pixel8_API34` Android emulator, merged via PR #7 (`66c3dbd`), and tagged `v0.2.2-demo` (`166a604`).

### Phase 6: v0.2.3 — Home & Lock Screen Widgets (`feature/v0.2.3-widgets`)
- **v0.2.3 Home & Lock Screen Widgets (Nov 25–26, 2026, `feature/v0.2.3-widgets`):** Implemented cross-platform read-only Home & Lock Screen widgets per `docs/NIKU_V0.2_MASTER_PRODUCT_SPEC.md`:
  - **Shared Widget Snapshot & Projection Core (`Core/Widgets/` / `widgets/`):** Versioned `WidgetSnapshot` (`version = 1`), `WidgetSnapshotCodec`, `WidgetSnapshotBuilder`, `WidgetProjection` / `WidgetViewStateProjector`, and `WidgetFormatting` reusing `isCompletedForPlanner` / `isTaskFinishedInPlanner`, `CalendarLogic` / `DateMath`, `Course.classStatsPermitted`, `CoursePreference`, `NotificationSettings.hideSensitiveLockScreenDetails`, overdue-first + `exactSameDueCount` (`+N more` Small/Medium parity), local-day `Completed Today` timestamp accuracy (`manualCompletedAt` / `submittedAt` with no invented legacy dates), boundary/midnight/timezone widget refresh, all 7 `WidgetEmptyState` values, and canonical `niku://` deep links.
  - **iOS WidgetKit Extension 6-Stage Build-Readiness (`Sources/NikuWidget/` + `xtool.widget-enabled.yml` + `NikuWidget-Info.plist` + `Entitlements/`):**
    1. *Source implementation:* **Complete** (`NikuWidgetBundle` with 5 widgets, Home Screen + Lock Screen families, `WidgetIntents.swift`, `#if canImport(WidgetKit) && canImport(SwiftUI) && os(iOS)`, `CFBundleURLTypes` `niku://` in `ios/Info.plist`).
    2. *Native extension compilation:* **Verified** (`arm64-apple-ios`, `38.25s`).
    3. *Extension embedding:* **Verified** in `PlugIns/NikuWidget.appex` (`xtool 1.24.0` `stub.c` / no `Metadata.appintents`).
    4. *Signing/provisioning:* **Blocked** by `xtool 1.24.0` `LoadCommands` entitlement error + `23M99R2PN2` Free Provisioning lacking App Groups.
    5. *Physical installation & Gallery availability:* **Blocked** for `.appex` (`ios/xtool.yml` keeps `product: Niku` so `com.niku.app` free-provisioning workflow is preserved).
  - **Android AppWidgets (`widgets/`):** 5 `AppWidgetProvider`s (`NikuWidgetProviders.kt`) with `onAppWidgetOptionsChanged` Small/Medium/Large resizing, `RemoteViewsService` (`NikuWidgetRemoteViewsService.kt`) scrollable `ListView` collections with mutable `PendingIntent` template for collection rows, `WidgetConfigureActivity.kt` (`ACTION_APPWIDGET_CONFIGURE`, `reconfigurable`), `WidgetPrefsStore.kt` / `WidgetSyncCoordinator.kt`, `values-v31` dynamic color compat, and `widgetCategory="home_screen"` (API 24–34; standard AOSP/Pixel Launcher does not expose third-party phone Lock Screen widgets).
  - **Stage Closure (`v0.2.3-demo`, PR #8):** Merged into `main` and tagged `v0.2.3-demo`; Android widgets runtime-verified and owner-approved on `Niku_Pixel8_API34`.

### Phase 7: v0.2.4 — Siri & System Shortcuts (`v0.2.4-demo`, PR #9)
- **v0.2.4 Siri & System Shortcuts (Nov 26, 2026, PR #9 merged into `main`):** Implemented cross-platform Siri, App Intents, Quick Actions, and Android App Actions BIIs per `docs/NIKU_V0.2_MASTER_PRODUCT_SPEC.md`:
  - **Core Action Engine (`Core/SystemShortcuts/SystemActionEngine.swift` & `shortcuts/SystemActionEngine.kt`):** Deterministic, fake-clock injectable engine implementing all 8 actions (`Due today`, `Due tomorrow`, `Next deadline`, `Overdue assignments`, `Open course` with disambiguation, `Search Niku`, `Add personal task` with Tomorrow 5 PM default + confirmation + bounded 64-token idempotency, `Unread academic updates count`), lock-screen privacy redaction (`hideSensitiveLockScreenDetails && isDeviceLocked`), `systemShortcutsEnabled` enforcement (backward-compatible persistence migration defaulting to `true`), and hard-blocked forbidden actions (`GRADE_QUERY`, `FEEDBACK_QUERY`, `COMPLETE_TASK`, `SUBMIT_ASSIGNMENT`, `PROTECTED_QUIZ_ACTION`, `LIVE_ACTIVITY`, `TIMER`).
  - **iOS Platform Adapters & Control Center (`Platform/SystemShortcutsAdapter.swift`, `Platform/NikuAppIntents.swift`, `Sources/NikuWidget/NikuControlWidgets.swift`):** Static `UIApplicationShortcutItems` (`Search`, `Planner`, `Updates`, `New Task`) + dynamic `UIApplication.shared.shortcutItems` syncing + `NikuAppDelegate` / `NikuSceneDelegate` (`QuickActionCoordinator`) working independently under free provisioning (`23M99R2PN2`); `#if canImport(AppIntents) && os(iOS)` `CourseAppEntity`, all 8 `AppIntent`s, and `NikuAppShortcutsProvider`; `@available(iOS 18.0, *)` `SearchNikuControlWidget` & `NewTaskControlWidget` (`#if canImport(WidgetKit)`). `Metadata.appintents` extraction and Control Center `.appex` embedding require Xcode / paid Apple Developer provisioning.
  - **Android Static Quick Actions, BIIs & Routing (`res/xml/shortcuts.xml`, `SystemShortcutDeepLink.kt`, `AndroidManifest.xml`, `NikuStateHolder.kt`, `MainActivity.kt`):** 4 static App Icon Quick Actions (`Search`, `Planner`, `Updates`, `New Task`) so `DeviceSearchIndexing` dynamic shortcuts never clobber them, plus `<capability>` BII bindings (`actions.intent.OPEN_APP_FEATURE`, `CREATE_THING`, `GET_THING`) compiling cleanly under `compileSdk 34` (live Google Assistant BII routing requires Play Console App Actions verification). Both platforms enforce `flushPendingDrafts()` and active `requiresLockDownBrowser` / quiz guards before `niku://` navigation, and expose a Settings `System Shortcuts` toggle.

### Phase 8: v0.2.5 — Intelligent Downloads & Storage (`feature/v0.2.5-intelligent-storage`)
- **v0.2.5 Intelligent Downloads & Storage (Nov 26, 2026, `feature/v0.2.5-intelligent-storage`):** Implemented cross-platform Telegram-style seamless resource caching per `docs/NIKU_V0.2_MASTER_PRODUCT_SPEC.md`:
  - **Core Storage Engine (`Core/Storage/ResourceCacheManager.swift` & `data/storage/IntelligentResourceCacheManager.kt`):** Pure-Foundation `actor` / Kotlin coroutine engine with `CacheScopeKey` (`accountId`/`institutionId`/`courseId`), atomic `.tmp` -> final rename, SHA-256 & byte-size integrity checks, concurrent request deduplication, bounded transient retries, unknown-size byte-cap enforcement, live network-transition cancellation (`NWPathMonitor` / `ConnectivityManager`), true LRU eviction by `lastAccessedAt` protecting active/minimized viewers and in-flight transfers, archived-course prefetch skip, and offline revocation cleanup. Uses local sample fixtures & injectable mock transports only (no live Brightspace downloads).
  - **PDF Index Invalidation, `Data & Storage` Settings & Haptics:** Syncs `PdfTextIndex` / `PdfSearchIndexCoordinator` on eviction, version replacement, course clear, Clear All, and revocation while preserving authorized metadata. Dedicated `Settings -> Data & Storage` subpage (`DataStorageSettingsView.swift` / `DataStorageSettingsScreen.kt`) with stacked category chart, Wi-Fi (`20/100/10/10 MB`) & Mobile (`5/20/5/5 MB`, off by default) limits, `1/2/5/10 GB` or `Unlimited` max cache cap (`5 GB` default), per-course & Clear All controls with protected-bytes reporting, and subtle native haptics. Zero manual download buttons, bulk downloads, Downloads tab, or routine download notifications.
"""


def build_section_7():
    return """
## 7. Current Verified State (`v0.2.5` on `feature/v0.2.5-intelligent-storage` + `v0.2.4-demo` / `v0.2.3-demo` / `v0.2.2-demo` / `v0.2.1-demo` / `v0.1.0-demo` Baselines)

### 7.1 Verified Git Branch, Base & Tag Status
- **Active Branch (`v0.2.5`):** `feature/v0.2.5-intelligent-storage` (branched from `main` @ `v0.2.4-demo`; pending owner review).
- **Previous Milestones:** `v0.2.4-demo` merged via PR #9 (owner-approved); `v0.2.3-demo` merged via PR #8 (Android widgets owner-approved); `v0.2.2-demo` merged via PR #7 (`66c3dbd`, tagged `166a604`, owner-approved); `v0.2.1-demo` merged via PR #6 (`0a9d18d`, owner-approved `53f3598`, tagged on `8f28c2f`); `v0.1.0-demo` (`1cb22b7a1da28bd2b05aa7e0cce1313e5496b8aa`) on `ec5b5ae` remains intact on `main`.

---

### 7.2 `v0.2.5` Build & Test Verification Results (`feature/v0.2.5-intelligent-storage`)

All commands below were executed sequentially after the final code edits under `source env.sh`:

#### 1. iOS Linux Swift Unit Tests (`swift test`)
- **Command:** `source env.sh && cd /home/arya/projects/niku-mobile/ios && swift test`
- **Exit Code:** `0` (`x86_64-unknown-linux-gnu`)
- **Result:** **187 tests in 20 suites passed, 0 failures** (`5.013s`; `163` baseline across `19` suites + `24` deterministic `v0.2.5` contract tests in `IntelligentStorageTests.swift`).
- **Platform-Gated Tests & Targets (`#if os(iOS)`):** `AppleStorageProviders.swift` (`NWPathMonitor` / `URLSessionResourceTransport`), `NikuWidget` (`#if canImport(WidgetKit) && canImport(SwiftUI) && os(iOS)`), `NikuAppIntents.swift`, `SystemShortcutsAdapter.swift`, `NotificationCenterAdapter.swift`, `UIKitHapticDriver`, `PdfTextExtractor.swift`, `SpotlightIndexer.swift`, and the **6** `#if os(iOS)` `ViewerManager` lifecycle tests do not execute on Linux.

#### 2. iOS Native Mach-O Build (`xtool dev build`)
- **Command:** `source env.sh && cd /home/arya/projects/niku-mobile/ios && xtool dev build`
- **Exit Code:** `0` (**Build complete! (24.42 secs)**, `0` errors)
- **Output Bundle:** `/home/arya/projects/niku-mobile/ios/xtool/Niku.app` (`AppIcon.png`, `Info.plist`).
- **Provisioning Note:** `com.niku.app` free-provisioning workflow (`23M99R2PN2`) is preserved via `ios/xtool.yml` (and `ios/xtool.widget-enabled.yml` preserved).

#### 3. Android Unit Tests, Debug APK & Emulator QA (`./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug --console-plain`)
- **Command:** `source env.sh && cd /home/arya/projects/niku-mobile/android && ./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug --console-plain`
- **Exit Code:** `0` (`BUILD SUCCESSFUL in 19s`, `0` failures, `0` errors, `0` skipped)
- **Result (`testDebugUnitTest` & `testReleaseUnitTest`):** **207 Debug tests + 207 Release tests passed across 16 suites, 0 failures, 0 errors, 0 skipped** (`183` baseline + `24` deterministic `v0.2.5` contract tests in `IntelligentResourceCacheTest.kt`).
- **Output Artifact:** `/home/arya/projects/niku-mobile/android/app/build/outputs/apk/debug/app-debug.apk` (**33M**).
- **Android Emulator QA (`Niku_Pixel8_API34`):** Verified cold (`2686 ms`) / hot (`167 ms`) launch, `Data & Storage` Settings (`449 KB`, `75 KB` protected during Clear All Cache), 5-cycle viewer stress (`0` leaks), Dark Mode, `1.3x` font scale, Home Screen widgets (`3` active), and all `4` static Pixel Launcher shortcuts (`docs/QA_V0.2.5_REPORT.md`).
- **Scope Note:** Uses local sample fixtures & injectable mock transports only; no live Brightspace downloads. Physical iPhone runtime testing deferred pending owner availability.

---

### 7.3 Preserved `v0.1.0-demo` Baseline Metrics (`main` @ `ec5b5ae`)
- **Android Baseline (`v0.1.0-demo`):** `106` Debug + `106` Release unit tests across `11` suites (`0` failures), `app-debug.apk` (`15,272,268` bytes).
- **iOS Baseline (`v0.1.0-demo`):** `91` Linux `swift test` cases across `15` suites (`0` failures) + `6` `#if os(iOS)` compiled tests, `Niku.app` (`13,524,775` bytes).
"""


def build_section_8():
    return """
## 8. Performance Optimizations Completed (`2B.2.1`–`2B.2.4`) & Benchmark Summary

### 8.1 Phase 2B.1 Empirical Baseline Diagnostics (Historical Reference)
Measured prior to Phase 2B.2 optimizations on a Pixel 8 API 34 Android emulator and iOS `ContinuousClock` microbenchmarks:
- **Android Emulator Cold / Warm Startup:** `3,018 ms` avg cold / `11.5 ms` avg warm; memory `52.4 MB` baseline PSS -> `64.8 MB` after 4 courses -> `66.1 MB` PDF active.
- **Android Emulator Baseline Scrolling Jank (`dumpsys gfxinfo`):** Course Content `94.03%`, Discussions `88.00%` (`Davey! 1,999 ms`), Home `74.42%`, Courses `63.89%`, Planner Calendar `51.37%`, Updates `43.75%`, Planner To-Do `14.75%`.
- **iOS Baseline (`ContinuousClock`):** `buildSnapshot` `15.79 ms` on `@MainActor`; synchronous keystroke persistence `~3.82 ms` per character (`0.47 ms` encode + `3.35 ms` file/UserDefaults write).

---

### 8.2 Phase 2B.2.1: Discussion Draft Persistence Benchmarks (Per 100 Keystrokes)

| Metric | Android Baseline | Android 2B.2.1 | iOS Baseline | iOS 2B.2.1 | Improvement |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **JSON Encode Operations** | 100 | **1** | 100 | **1** | **99% reduction** |
| **Disk Persistence Writes** | 100 | **1** | 100 | **1** | **99% reduction** |
| **Main-Thread I/O Blocking** | 21.2 – 47.2 ms | **0.00 ms** | 233.4 – 382.0 ms | **0.00 ms** | **100% eliminated** |
| **Main-Thread Typing Time** | 25.0 – 55.0 ms | **0.63 ms** | 382.0 ms | **0.70 ms** | **> 98% reduction** |
| **UserDefaults Duplicate Write** | N/A | N/A | Active (15 KB mirror) | **Eliminated** | 34.5% faster single write |
| **Resurrection on Discard/Submit** | Vulnerable | **Guaranteed Zero** | Vulnerable | **Guaranteed Zero** | Monotonic sequence guards |

---

### 8.3 Phase 2B.2.2: Viewer Lifecycle Hygiene & Memory Bounding
- **iOS `AVPlayer` Teardown on Minimize:** Verified via `#if os(iOS)` unit tests (`retainedAVPlayersCount == 0`, `activeVideoTimeObserversCount == 0`, async preparation cancellation guard).
- **Bounded WebKit / WebView Pool (`MAX = 2`):** `ViewerManager` (`maximumRetainedWebViews = 2`) and `WebViewPool` / `WebViewSessionTracker` (`MAX_WEB_SESSIONS = 2`) cap retained background web engines (~60% theoretical reduction across 5 web views) while protecting `hasActiveQuizOrForm` / candidate assessments and clearing protection post-submit (`submittedQuizIds`).
- **Android PDF Bitmap Cap (`MAX = 4` pages):** `BoundedPdfPageCache` limits retained page `ImageBitmap` references to 4 pages (~26.4 MB theoretical cap vs ~99 MB for a 15-page deck, ~73% reduction) without `Bitmap.recycle()` crashes.

---

### 8.4 Phase 2B.2.3 & 2B.2.4: Algorithmic & Query Memoization Microbenchmarks
Measured in `Phase2b23AlgorithmicOptimizationTest.kt` and `NikuTests.swift`:

| Benchmark Workload | Android JVM | iOS Swift (Linux) | Optimization Mechanism |
| :--- | :---: | :---: | :--- |
| **Discussion Tree Construction (100 nodes, uncached)** | **299.7 µs** | **396.9 µs** | Single-pass iterative `DiscussionTreeBuilder` ($O(N)$) |
| **Discussion Tree Cached Lookup (100 nodes, memoized)** | **4.3 µs** | **20.0 µs** | 16-entry cache with `ArrayList` snapshots & exact equality |
| **Deep Reply Chain (10,000 nodes linear)** | **60.4 ms** | **48.9 ms** | Heap-allocated stack traversal (0 recursion frames) |
| **Deep Reply Chain with Cycle (10,000 nodes)** | **39.5 ms** | **55.7 ms** | Iterative cycle detection without stack overflow |
| **Wide Breadth Tree (1,000 direct children)** | **1.40 ms** | **3.83 ms** | Single-pass adjacency indexing |
| **Calendar Deadlines Query (Miss vs. Hit)** | **48.3 µs -> 1.32 µs** | **130.2 µs -> 0.20 µs** | Single-pass $O(N)$ `countsByDay` + `taskDataVersion` cache |
"""


def build_section_9():
    return """
## 9. Resolved Phase 2B.1 Bottlenecks & Current Operational Constraints

### 9.1 Phase 2B.1 Performance Bottlenecks (All Resolved in `2B.2.1`–`2B.2.4`)

| Historical Bottleneck | Platform | Resolution Milestone | Verified Outcome |
| :--- | :---: | :---: | :--- |
| **1. Synchronous Keystroke JSON Encode & Disk Write** | iOS & Android | **Phase 2B.2.1** (`9425f50`) | **Resolved:** 300 ms debounce, background actors/coroutines, monotonic tokens, lifecycle flushes. |
| **2. Unbounded `WKWebView` Process Retention** | iOS (& Android) | **Phase 2B.2.2** (PR #1 `85fd08b`) | **Resolved:** Bounded LRU pool (`max = 2`) with active quiz/form protection & reload safety. |
| **3. Unbounded `AVPlayer` Decoder Retention** | iOS | **Phase 2B.2.2** (PR #1 `85fd08b`) | **Resolved:** Eager `AVPlayer` teardown & observer cancellation on dock minimize; timestamp restored. |
| **4. Unbounded Android PDF Bitmap Memory** | Android | **Phase 2B.2.2** (PR #1 `85fd08b`) | **Resolved:** Thread-safe `BoundedPdfPageCache(maxPages = 4)` reference eviction without `Bitmap.recycle()`. |
| **5. $O(N^2)$ Discussion Descendant BFS Traversal** | iOS & Android | **Phase 2B.2.3** (PR #2 `9ac0171`) | **Resolved:** Iterative $O(N)$ `DiscussionTreeBuilder` + 16-entry cache + SwiftUI `Equatable` isolation. |
| **6. Unmemoized Calendar & Monolithic Invalidations** | iOS & Android | **Phase 2B.2.3** (PR #2 `9ac0171`) | **Resolved:** Single-pass $O(N)$ day indexing + `taskDataVersion` caches + `@ObservationIgnored` isolation. |

---

### 9.2 Current Toolchain & Product Constraints

| Constraint / Item | Scope | Current Status & Handling |
| :--- | :---: | :--- |
| **1. Free Apple Team 7-Day Provisioning Expiration** | iOS Toolchain | Personal developer certificates expire after 7 days; requires weekly `xtool dev --usb` re-signing until Apple Developer Program enrollment. |
| **2. iOS 27.2 CoreDevice CLI Launch Limitation** | iOS Toolchain | `xtool launch --usb` fails on iOS 17+/27.2; launch via `pymobiledevice3 developer dvt launch com.niku.app` or manual Home Screen tap. |
| **3. Legacy `Auto-Hide Finished Classes Today` Toggle** | Settings UI | Persisted boolean toggle remains visible in Settings on both platforms even though class schedules were removed from Home and Planner in Phase 1.7. |
| **4. Deferred iOS `Planner` & `Updates` Header Polish** | iOS UI | Temporarily accepted `.inline` + `.ultraThinMaterial` segmented headers in PR #5 (`8b15386`); collapsible large-header behavior deferred. |
"""


def build_section_10():
    return """
## 10. Project Rules & Architectural Guardrails

All contributors and incoming AI agents must uphold the following rules on `main`:

1. **Preserve Approved `v0.1.0-demo` UI Baseline:**
   - Do not modify layouts, typography, spacing, Liquid Glass materials, Material 3 components, or PR #5 header/3-dot menu behaviors without explicit product sign-off.
2. **Native-First Implementation:**
   - Never introduce cross-platform JS/Flutter/hybrid wrappers or simulated CSS glass frames. iOS stays 100% SwiftUI/UIKit/SDK 27.2; Android stays 100% Kotlin/Jetpack Compose Material 3.
3. **Demo-First & FERPA Discipline:**
   - Maintain the `AcademicDataProvider` boundary. Demo Mode data remains synthetic (Jordan Patel @ UCM).
   - Zero unauthenticated Brightspace requests, zero credential scraping, and zero intermediary backend/proxy servers. Student records and OAuth tokens stay strictly on device.
4. **Reliability, Concurrency & Data Safety:**
   - Never run synchronous disk I/O or full JSON serialization on UI threads (`@MainActor` / Android Main thread).
   - Guard all async writes with monotonic generation/sequence tokens (`AtomicLong` on Android, `writeSequenceNumber` / `PersistenceCoordinator` on iOS) and flush on lifecycle transitions.
5. **No Invented Functionality:**
   - Never implement out-of-scope features (native exam engines, LockDown Browser emulation/bypass, social chat, registration portals).
6. **Cross-Platform Parity:**
   - Maintain shared domain rules across iOS and Android (4-part Grades order, no check circles on Home or Planner To-Do rows, Calendar resetting to Today on launch, Updates resetting to Unread, 7 contextual Activities filters in 3-dot menu).
7. **Preserve Host Tooling Workarounds:**
   - Do not alter or delete working environment scripts (`env.sh`, `start-usbmuxd-wsl-zlp.sh`, `/home/arya/.local/bin/xtool`, `ld64.lld` SDK 27.2 rewriter).
"""


def build_section_11():
    return """
## 11. Stage Closure, Known Limitations & Next Stage Readiness

### 11.1 Milestone & Baseline Summary (`v0.2.5` Pending Review on `v0.2.4-demo` / `v0.2.3-demo` / `v0.2.2-demo` / `v0.2.1-demo` / `v0.1.0-demo` Baselines)
- **`v0.1.0-demo` Stage Closure (Preserved on `main` @ `ec5b5ae`):** Performance phases `2B.2.1`–`2B.2.4`, Phase 3 UCM demo/authorization docs, and PR #5 UI header & 3-dot activity filter refinements remain intact under annotated tag `v0.1.0-demo` (`1cb22b7`).
- **`v0.2.1-demo` Universal Search & Spotlight (Merged into `main` via PR #6, Approved at `53f3598`, Tagged `8f28c2f`):** Native cross-platform offline search, PDF full-text extraction/highlighting, content-first viewers, and privacy-gated device indexing (`CoreSpotlight` on iOS; `AppSearch` + `ShortcutManagerCompat` on Android), owner-verified on physical iPhone (`arya’s iPhone`, iOS `27.2.1`) and `Niku_Pixel8_API34` Android emulator.
- **`v0.2.2-demo` Advanced Reminders & Native Haptics Foundation (Merged into `main` via PR #7, Tagged `166a604`, Owner-Approved):** Local scheduling & reconciliation (`ReminderEngine.swift` / `ReminderScheduler.kt`), platform notification adapters, `NotificationsSettingsView` / `NotificationsSettingsScreen`, `TaskDetail` Reminder Override + Snooze, and semantic `HapticManager`, verified with **130** Linux Swift tests, **147** Android Debug/Release tests, and owner device review.
- **`v0.2.3-demo` Home & Lock Screen Widgets (Merged into `main` via PR #8, Android Widgets Owner-Approved):** 5 read-only widgets (`DailySummary`, `NextDeadline`, `UpcomingDeadlines`, `IndividualCourse`, `Updates`), Small/Medium/Large + iOS Lock Screen families, native configuration (`WidgetIntents.swift` / `WidgetConfigureActivity.kt` + mutable `PendingIntent` template + `widget_config_btn` bypassing Android 14 `BAL_BLOCK`), local-day `Completed Today` accuracy (`manualCompletedAt`/`submittedAt`), `+N more` Small/Medium parity, boundary/midnight/timezone refresh, privacy redaction, 7 `WidgetEmptyState` values, and `niku://` deep-link routing, verified with **148** Linux Swift tests (`18` suites, `3.338s`), `Niku.app` (**17M**, `9.45s`), **168** Android Debug/Release tests (`14` suites), `app-debug.apk` (**33M**, `16s`), and live placement/reconfiguration/row navigation on `Niku_Pixel8_API34`. Deferred: iOS WidgetKit signing/App Group provisioning, `Metadata.appintents`, and physical `.appex` deployment.
- **`v0.2.4-demo` Siri & System Shortcuts (Merged into `main` via PR #9, Owner-Approved):** Cross-platform `SystemActionEngine` supporting all 8 academic actions, 4 app-icon quick actions (`Search`, `Planner`, `Updates`, `New Task`), personal task Tomorrow 5 PM default + confirmation + bounded 64-token idempotency, course disambiguation, `niku://` cold/warm routing (`flushPendingDrafts()` + active lockdown/quiz guard), Settings `System Shortcuts` toggle, lock-screen privacy redaction, and hard-blocked forbidden actions, verified with **163** Linux Swift tests (`19` suites), `xtool dev build` (`Niku.app`), **183** Android Debug/Release tests (`0` failures/skipped), and `assembleDebug`.
- **`v0.2.5` Intelligent Downloads & Storage (`feature/v0.2.5-intelligent-storage`, QA Verified / Pending Owner Review):** Cross-platform Telegram-style seamless resource cache (`ResourceCacheManager` / `IntelligentResourceCacheManager`) with `Account/Institution/Course` isolation, atomic `.tmp` -> final rename, SHA-256 & byte-size integrity checks, concurrent deduplication, bounded transient retries, unknown-size byte cap, live network-transition cancellation, true LRU eviction by `lastAccessedAt` protecting active/minimized viewers & in-flight transfers, archived-course prefetch skip, offline revocation cleanup, PDF index invalidation, `Settings -> Data & Storage` subpage, and subtle native haptics, verified with **187** Linux Swift tests (`20` suites, `5.013s`), `xtool dev build` (`Niku.app`, `24.42s`), **207** Android Debug/Release tests (`16` suites, `0` failures/skipped), `assembleDebug` (`app-debug.apk`, **33M**, `19s`), and `Niku_Pixel8_API34` emulator runtime QA (`docs/QA_V0.2.5_REPORT.md`). Uses local fixtures & injectable mock transports only; no live Brightspace downloads; physical iPhone runtime testing deferred.

---

### 11.2 Explicit Known Limitations & Deferred Technical Debt
The following limitations and deferred technical debt are explicitly recorded (and intentionally left unresolved in `v0.2.1`):

1. **Pending UCM IT & Brightspace Authorization:**
   - Niku remains in **offline Demo Mode**. Live OAuth 2.0 PKCE authentication, approved Valence API scopes, and a non-production UCM Brightspace sandbox tenant have **not** yet been provisioned by UCM IT.
2. **Unexecuted `#if os(iOS)` XCTest Lifecycle Tests on Linux:**
   - While `ios` compiles cleanly (`xtool dev build` -> `Niku.app`, `15M`), passes `105` Linux `swift test` cases, and was manually verified by the owner on physical iPhone (`53f3598`), the **6** `#if os(iOS)` `ViewerManager` lifecycle tests (`NikuTests.swift`) require an iOS Simulator/XCTest runner and remain unexecuted on Linux.
3. **Android Launcher-Wide `AppSearch` Surfacing:**
   - `NikuAppSearchManager` writes allowlisted items to `androidx.appsearch` (`LocalStorage` and guarded API 31+ `PlatformStorage`, `1.1.0-alpha03` preserving `compileSdk = 34` / `minSdk = 24`) and publishes `ShortcutManagerCompat` dynamic shortcuts (`ACTION_OPEN_SEARCH_URI`). Dynamic shortcuts surface on compatible API 25+ launchers, whereas launcher-wide AppSearch universal search surfacing depends on OEM launcher support.
4. **Deferred iOS `Planner` & `Updates` Header Refinement:**
   - Per PR #5 (`8b15386`), iOS `PlannerView.swift` and `UpdatesView.swift` temporarily retain `.navigationBarTitleDisplayMode(.inline)` with `.ultraThinMaterial` segmented headers. Collapsible large-title / frosted header alignment with `HomeView` is deferred to a future UI pass.
5. **Outstanding Formal Quantitative Hardware Profiling:**
   - Formal quantitative hardware profiling (`dumpsys gfxinfo` / Perfetto frame-time captures on Android hardware/emulator and Xcode Instruments / live Jetsam memory profiling on iOS) has **not** been re-executed on the current codebase. Section 8 metrics reflect Phase 2B.1 emulator baselines and Phase 2B.2.1–2B.2.3 unit/microbenchmark measurements.
6. **Reminder Platform Constraints (`v0.2.2`):**
   - **No Unsupported Background Execution:** Neither platform runs silent background polling; reminder delivery relies on OS-scheduled local notifications (`UNUserNotificationCenter` / `AlarmManager`) plus foreground/lifecycle reconciliation.
   - **iOS 60-Request Cap & Bounded Horizon:** `UNUserNotificationCenter` enforces a 64-pending-request OS limit; Niku enforces a 60-request chronological cap and a 14-day bounded Morning Academic Summary horizon.
   - **Android `AlarmManager` Doze & Reboot Limits:** Alarm delivery is subject to Android Doze/app-standby buckets and OEM battery optimizations; `ReminderBroadcastReceiver` re-reconciles schedules on `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, and `TIMEZONE_CHANGED`.
   - **Unread Badge Platform Support:** iOS updates the app icon badge via `UNUserNotificationCenter.setBadgeCount`; Android app icon badge/dot surfacing depends on OEM launcher support and active notification channels rather than a universal numeric badge API.
7. **Widget Platform & Signing Constraints (`v0.2.3`):**
   - **6-Stage iOS WidgetKit Extension Build-Readiness (`xtool.widget-enabled.yml` + `NikuWidget-Info.plist` + `Entitlements/`):** Source implementation (Complete), Native extension compilation (Verified `arm64-apple-ios` `38.25s`), Extension embedding (Verified in `PlugIns/NikuWidget.appex`, `xtool 1.24.0` `stub.c` / no `Metadata.appintents`), Signing/provisioning (Blocked by `xtool 1.24.0` `LoadCommands` entitlement error + `23M99R2PN2` Free Provisioning lacking App Groups), Physical installation & Gallery availability (Blocked for `.appex`; `com.niku.app` free-provisioning workflow preserved via `ios/xtool.yml`).
   - **Android API 24–34 `widgetCategory="home_screen"`:** Standard AOSP / Pixel Launcher on API 24–34 does not expose third-party phone Lock Screen widgets.
8. **System Shortcuts & Assistant Toolchain Constraints (`v0.2.4`):**
   - **iOS:** `UIApplicationShortcutItem` quick actions (`Search`, `Planner`, `Updates`, `New Task`) work independently under free provisioning (`23M99R2PN2`); `NikuAppIntents.swift` and `NikuControlWidgets.swift` compile cleanly (`#if canImport(AppIntents)` / `#if canImport(WidgetKit)`), while Siri/Shortcuts `Metadata.appintents` extraction and Control Center `.appex` embedding require Xcode / paid Apple Developer provisioning.
   - **Android:** Static `res/xml/shortcuts.xml` + `<capability>` BII bindings (`OPEN_APP_FEATURE`, `CREATE_THING`, `GET_THING`) compile cleanly under `compileSdk 34`, while live Google Assistant BII routing requires Play Console App Actions verification.

---

### 11.3 Project Owner Manual Physical-Device Testing (`v0.1.0-demo` Separate Record)
- On the `v0.1.0-demo` PR #5 baseline (prior to `v0.2.1`), the **project owner conducted manual interactive testing on physical iOS and Android devices** (evidenced by `docs/screenshots/physical_iphone_home.png` and `docs/screenshots/physical_device_home.png`), observing smooth behavior without significant functional or performance issues. **Physical-device testing of `v0.2.1` on iPhone remains pending.**

---

### 11.4 Repository & Branch Hygiene Status
- **Active Branch:** `main` only (`ec5b5ae73becf23eb9e529014fb2ee9cece4833d`), synchronized with `origin/main`.
- **Deleted Feature Branches:** `phase-2b2-2-viewer-lifecycle`, `phase-2b2-3-algorithmic-optimization`, `phase-2b2-4-performance-verification`, `phase-3-demo-readiness`, and `ui-modern-headers-and-activity-filter` verified at 0 unmerged commits and deleted both locally and on `origin`.
- **Release Tag:** Annotated tag `v0.1.0-demo` (`1cb22b7a1da28bd2b05aa7e0cce1313e5496b8aa`) created on `ec5b5ae` and pushed to `origin`.
- **Local Backup Stash:** `stash@{0}` (`backup: temporary MainTabView launch-arg helper from PR #5 verification`) preserved untouched locally.

---

### 11.5 Next Stage Readiness (Post-UCM Authorization Roadmap)
When UCM IT grants OAuth 2.0 PKCE registration and sandbox access, the next stage is ready to execute in order:
1. **Live `BrightspaceAcademicRepository` Implementation:** Implement `AcademicDataProvider` backed by Valence REST endpoints (`/d2l/api/lp/...`, `/d2l/api/le/...`) with PKCE login (`ASWebAuthenticationSession` / Chrome Custom Tabs), Keychain/Keystore token storage, and SWR delta sync per `docs/BRIGHTSPACE_SYNC_STRATEGY.md`.
2. **iOS & Android Hardware Verification Pass:** Execute the 6 `#if os(iOS)` `ViewerManager` runtime tests on iOS hardware/simulator and capture post-optimization `dumpsys gfxinfo` / Perfetto + Instruments profiles.
3. **Optional UI Polish Pass:** Revisit the deferred iOS `Planner` / `Updates` collapsible frosted headers and evaluate removing the legacy `Auto-Hide Finished Classes Today` toggle from Settings.
"""


def build_section_12():
    return """
## 12. Open Decisions & Missing Information (For Live LMS Integration)

While the offline architecture and Demo Mode (`v0.1.0-demo`) are complete, the following institutional items remain pending **UCM IT and Brightspace Administrator Approval** before live campus rollout:

1. **OAuth 2.0 Client Registration Parameters:**
   - UCM D2L Brightspace Client ID, authorization endpoint, and token exchange endpoint.
   - Approved redirect URI standard (proposed `com.niku.app://oauth/callback` or UCM IT-approved platform scheme / Universal Link; align across institutional registration and app manifests).
2. **Approved Valence API Scopes:**
   - Confirmation of granular Student-role OAuth 2.0 scopes on UCM's Brightspace instance (see `docs/BRIGHTSPACE_API_REQUIREMENTS.md` and `docs/UCM_INSTITUTIONAL_AUTHORIZATION_PACKAGE.md`).
3. **Non-Production Sandbox Tenant Access:**
   - Provisioning of a staging / test Brightspace instance with synthetic student accounts covering weighted grades, file submissions, discussions, and LockDown Browser flags.
4. **Apple Developer Program Enrollment:**
   - Transitioning from free personal team signing (7-day profile expiration) to an institutional or organization Apple Developer Program account for distribution.
"""


def build_section_13():
    return """
## 13. Quick-Reference Appendix

### 13.1 Repository Summary
- **Workspace:** `/home/arya/projects/niku-mobile`
- **Active Git Branch:** `feature/v0.2.5-intelligent-storage` (branched from `main` / `v0.2.4-demo`)
- **Baseline Release Tags:** `v0.2.4-demo` (PR #9) · `v0.2.3-demo` (PR #8) · `v0.2.2-demo` (`166a604`) · `v0.2.1-demo` (`8f28c2f`) · `v0.1.0-demo` (`1cb22b7a1da28bd2b05aa7e0cce1313e5496b8aa` on `ec5b5ae`)
- **Package / Application ID:** `com.niku.app`

### 13.2 Key File & Artifact Locations
- **Environment Script:** [`/home/arya/projects/niku-mobile/env.sh`](env.sh)
- **Documentation Suite:** [`/home/arya/projects/niku-mobile/docs/`](docs/)
- **v0.2 Master Spec:** [`/home/arya/projects/niku-mobile/docs/NIKU_V0.2_MASTER_PRODUCT_SPEC.md`](docs/NIKU_V0.2_MASTER_PRODUCT_SPEC.md)
- **Build Results:** [`/home/arya/projects/niku-mobile/docs/BUILD_RESULTS.md`](docs/BUILD_RESULTS.md)
- **Performance Baseline:** [`/home/arya/projects/niku-mobile/docs/PERFORMANCE_BASELINE.md`](docs/PERFORMANCE_BASELINE.md)
- **UCM Authorization Package:** [`/home/arya/projects/niku-mobile/docs/UCM_INSTITUTIONAL_AUTHORIZATION_PACKAGE.md`](docs/UCM_INSTITUTIONAL_AUTHORIZATION_PACKAGE.md)
- **Android State Holder, Search & Reminders:** [`NikuStateHolder.kt`](android/app/src/main/java/com/niku/app/state/NikuStateHolder.kt), [`NikuSearchEngine.kt`](android/app/src/main/java/com/niku/app/search/NikuSearchEngine.kt), [`NikuAppSearchManager.kt`](android/app/src/main/java/com/niku/app/search/NikuAppSearchManager.kt), [`ReminderScheduler.kt`](android/app/src/main/java/com/niku/app/data/ReminderScheduler.kt), [`HapticManager.kt`](android/app/src/main/java/com/niku/app/platform/HapticManager.kt), [`ReminderNotificationManager.kt`](android/app/src/main/java/com/niku/app/platform/ReminderNotificationManager.kt), [`ReminderBroadcastReceiver.kt`](android/app/src/main/java/com/niku/app/platform/ReminderBroadcastReceiver.kt), [`NotificationsSettingsScreen.kt`](android/app/src/main/java/com/niku/app/ui/screens/NotificationsSettingsScreen.kt)
- **Android WebView Pool & PDF Viewer:** [`WebViewPool.kt`](android/app/src/main/java/com/niku/app/ui/viewers/WebViewPool.kt), [`PdfViewerContent.kt`](android/app/src/main/java/com/niku/app/ui/viewers/PdfViewerContent.kt)
- **iOS Store, Search & Reminders:** [`NikuStore.swift`](ios/Sources/Niku/Core/NikuStore.swift), [`SearchEngine.swift`](ios/Sources/Niku/Core/Search/SearchEngine.swift), [`SpotlightIndexer.swift`](ios/Sources/Niku/Platform/SpotlightIndexer.swift), [`ReminderEngine.swift`](ios/Sources/Niku/Core/ReminderEngine.swift), [`HapticManager.swift`](ios/Sources/Niku/Core/HapticManager.swift), [`NotificationCenterAdapter.swift`](ios/Sources/Niku/Platform/NotificationCenterAdapter.swift), [`NotificationsSettingsView.swift`](ios/Sources/Niku/UI/NotificationsSettingsView.swift)
- **iOS Viewer Stack & Presenter:** [`ViewerManager.swift`](ios/Sources/Niku/Core/ViewerManager.swift), [`UnifiedViewerPresenter.swift`](ios/Sources/Niku/UI/Viewers/UnifiedViewerPresenter.swift)
- **Android Debug APK:** `android/app/build/outputs/apk/debug/app-debug.apk` (`33M`)
- **iOS App Bundle:** `ios/xtool/Niku.app` (`18M` bundle; Mach-O arm64 binary `18,393,832` bytes)

### 13.3 Compact Technical Glossary
- **Valence API:** D2L Brightspace's RESTful web API for learning management data exchange.
- **AcademicSnapshot:** Immutable domain struct containing courses, tasks, modules, grades, announcements, and notifications.
- **Liquid Glass:** Apple's native iOS 26+/27.2 real-time refractive UI material, enabled via SDK 27.2 Mach-O linking.
- **Telegram Dock:** Niku's persistent, floating multi-session minimized viewer bar positioned above the bottom navigation bar.
- **classStatsPermitted:** Course boolean dictating whether class grade distribution metrics may be displayed to students.
- **ZLP (Zero-Length Packet):** USB bulk transfer boundary packet dropped by `usbipd-win`, resolved via custom `usbmuxd 1.1.1` patch.
- **Jetsam:** iOS kernel memory management subsystem that terminates excessive memory consumers (`SIGKILL`).
"""


def build_section_14():
    return """
## 14. Closure Verification & Coverage Audit

| Document Domain | Coverage Level | Evidence & Verification Source |
| :--- | :---: | :--- |
| **Project Identity & Governance** | **Verified** | `InstitutionConfig.swift`, `InstitutionConfig.kt`, `README.md`, UCM docs |
| **Product Specifications** | **Verified** | Audited across all 5 tabs, 3-dot menus, viewers, `v0.1.0-demo` UI, `v0.2.1` Search & Spotlight, `v0.2.2` Advanced Reminders & Native Haptics, `v0.2.3` Home & Lock Screen Widgets, `v0.2.4` Siri & System Shortcuts, and `v0.2.5` Intelligent Downloads & Storage |
| **UI Baseline & PR #5 + v0.2.1–v0.2.5 Deltas** | **Verified** | `HomeView`/`HomeScreen`, `CoursesListView`/`CoursesScreen`, `SearchOverlayView`/`SearchScreen`, `NotificationsSettingsView`/`NotificationsSettingsScreen`, `DataStorageSettingsView`/`DataStorageSettingsScreen`, `TaskDetail`, `NikuWidgets` / `NikuWidgetProviders` + `WidgetConfigureActivity`, `SystemShortcutsAdapter` / `NikuAppIntents` / `res/xml/shortcuts.xml` |
| **Technical Architecture** | **Verified** | `NikuStore.swift`, `NikuStateHolder.kt`, `ReminderEngine.swift`, `ReminderScheduler.kt`, `HapticManager`, `WidgetSnapshot` / `WidgetProjection` / `WidgetSyncCoordinator`, `SystemActionEngine`, `ResourceCacheManager` / `IntelligentResourceCacheManager` |
| **Development Toolchain** | **Verified** | `env.sh`, `libs.versions.toml` (`pdfbox-android`, `appsearch`), `gradle-wrapper.properties`, `Package.swift`, `ld64.lld`, `usbmuxd` |
| **Development History** | **Verified** | Git commit history from `40eb659` through `ec5b5ae` (`v0.1.0-demo`), `8f28c2f` (`v0.2.1-demo`), `166a604` (`v0.2.2-demo`), `v0.2.3-demo`, `v0.2.4-demo`, and `feature/v0.2.5-intelligent-storage` |
| **Current Build & Test State** | **Verified** | iOS `187/20` suites (`swift test`, `5.013s`) + `xtool dev build` (`Niku.app`, `24.42s`); Android `207/16` suites (`testDebugUnitTest` & `testReleaseUnitTest`, `0` failures/skipped), `assembleDebug` (`33M`, `19s`), and `Niku_Pixel8_API34` emulator QA (`docs/QA_V0.2.5_REPORT.md`) |
| **Performance & Limitations** | **Verified** | Phase 2B.1 baselines, 2B.2.1–2B.2.4 benchmarks, `v0.2.5` local fixtures & mock transports only (no live Brightspace downloads), iOS `23M99R2PN2` free-provisioning `.appex`/App Group/`Metadata.appintents` limits, Android `widgetCategory="home_screen"` & Play Console App Actions verification, and `#if os(iOS)` Linux execution caveats explicitly noted |

---
**END OF MASTER HANDOFF SPECIFICATION — `v0.2.5` INTELLIGENT DOWNLOADS & STORAGE (`v0.2.4-demo`, `v0.2.3-demo`, `v0.2.2-demo`, `v0.2.1-demo` & `v0.1.0-demo` BASELINES PRESERVED)**
"""


def main():
    print("Generating NIKU_MASTER_HANDOFF.md...")
    sections = [
        build_section_1(),
        build_section_2(),
        build_section_3(),
        build_section_4(),
        build_section_5(),
        build_section_6(),
        build_section_7(),
        build_section_8(),
        build_section_9(),
        build_section_10(),
        build_section_11(),
        build_section_12(),
        build_section_13(),
        build_section_14(),
    ]

    full_content = "\n".join(sections)

    with open(OUTPUT_FILE, "w", encoding="utf-8") as f:
        f.write(full_content)

    file_size = os.path.getsize(OUTPUT_FILE)
    line_count = len(full_content.splitlines())
    word_count = len(full_content.split())
    print(f"Generated {OUTPUT_FILE}:")
    print(f"  Lines: {line_count}")
    print(f"  Words: {word_count}")
    print(f"  Bytes: {file_size}")


if __name__ == "__main__":
    main()
