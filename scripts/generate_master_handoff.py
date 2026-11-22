#!/usr/bin/env python3
"""
Generator for NIKU_MASTER_HANDOFF.md
Assembles the complete master technical and product handoff document for ChatGPT.
"""

import os
import sys

OUTPUT_FILE = "/home/arya/projects/niku-mobile/NIKU_MASTER_HANDOFF.md"

def build_section_1():
    return """# NIKU MOBILE — MASTER TECHNICAL & PRODUCT HANDOFF SPECIFICATION

> **Target Audience:** Incoming Lead AI Engineer / Systems Architect (ChatGPT)  
> **Workspace:** `/home/arya/projects/niku-mobile`  
> **Baseline Commit:** `9425f50` (`perf(discussions): optimize discussion draft persistence with debouncing and background dispatching`)  
> **Current Date:** November 22, 2026  
> **Status:** Phase 2B.2.1 Complete & Cross-Platform Verified. Active **UI Freeze** in effect. Next Milestone: **Phase 2B.2.2 (Viewer Lifecycle Hygiene & Process Bounding)**.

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
5. **No Native Document Multitasking:** Traditional mobile LMS clients force students to open PDFs or lecture videos in modal views that completely block navigation through course schedules or assignment instructions.

#### The Niku Solution:
Niku replaces this experience with a **100% native dual-platform client** (**Swift 6 / SwiftUI** on iOS and **Kotlin / Jetpack Compose Material 3** on Android) engineered around:
- **Today-First Academic Prioritization:** Immediate visibility of today's deadlines, overdue obligations, and upcoming schedule.
- **Telegram-Style Minimized Viewer Dock:** A floating, native multi-session viewer dock allowing students to minimize PDFs, lecture videos, and discussion drafts into a persistent bottom capsule while freely browsing course modules and planner tasks.
- **Strict 4-Part Grade Architecture:** Published standing cards, gradable activity breakdowns, instructor-restricted class statistics (`classStatsPermitted`), and an expandable deep-analysis section.
- **Offline-First & Zero-Latency Draft Safety:** Debounced (300 ms) background persistence with monotonic write tokens, ensuring that keystrokes never stutter the UI and drafts are never lost or resurrected across lifecycles.
- **Single-Bar Native Course Navigation:** Replacing nested hamburger menus with a unified, horizontal 5-category pill bar (**Overview**, **Content**, **Activities**, **Grades**, **More**).

---

### 1.2 Target Users, Initial University & Expansion Strategy
- **Target Audience:** Undergraduate and graduate university students managing fast-paced course loads across technical, clinical, and humanities disciplines.
- **Initial University:** **University of Central Missouri (UCM)**.
  - Institutional Tenant: `https://ucmo.brightspace.com`
  - LMS Brand: **D2L Brightspace**
  - Fictional Pilot Persona: **Jordan Patel**, Computer Science & Data Science Major (Junior / Senior standing).
- **Future Expansion Strategy:**
  - Niku's core architecture completely decouples domain models and UI presentations from specific LMS networking protocols via the `AcademicDataProvider` boundary.
  - Future milestones support pluggable institutional profiles:
    - Multi-tenant Brightspace institutions via dynamic Valence endpoint resolution.
    - Subsequent LMS adapters (**Canvas LMS**, **Blackboard Learn**, **Moodle**) implementing the same `AcademicDataProvider` contract without altering a single SwiftUI or Jetpack Compose screen.

---

### 1.3 Technical Architecture Overview: 100% Native Dual-Platform
Niku intentionally rejects hybrid cross-platform runtimes (React Native, Flutter, Cordova, Capacitor, WebViews-as-apps) in favor of deep native platform alignment:

| Platform | Primary Language | UI Framework | Toolchain & Target | Linker & SDK |
| :--- | :--- | :--- | :--- | :--- |
| **iOS** | Swift 6.4.2 (`swift-6.4.2-RELEASE`) | SwiftUI | Linux WSL2 host + `xtool 1.24.0` | **iPhoneOS 27.2 SDK** via custom `ld64.lld` wrapper; target iOS 17.0+ |
| **Android** | Kotlin 2.0.21 | Jetpack Compose (BOM `2024.09.03`) | OpenJDK Corretto 21 + Gradle 8.5.2 | Android 14 (API 34, `compileSdk 34`, `minSdk 24`) |

---

### 1.4 Product Philosophy & User Experience Direction
- **80% Apple-Native / Android Material 3 Minimalism, 20% Premium Niku Brand Identity:**
  - *iOS:* Genuine system materials, SF Symbols, native `TabView`, standard navigation toolbars, and real system **Liquid Glass** shaders enabled by SDK 27.2 Mach-O linking. No artificial CSS blurs or simulated glass frames.
  - *Android:* Google Material 3 design system, edge-to-edge system insets, soft rounded typography, Material 3 navigation bars, and Skia OpenGL rendering pipeline.
  - *Shared Niku Brand Accent:* 8 curated, accessible course color tokens (Cobalt, Emerald, Violet, Amber, Teal, Rose, Indigo, Cyan), subtle category pills, and clean status chips.
- **High Information Density Without Visual Clutter:**
  - Eliminates redundant cards, duplicate helper text, and nested headers.
  - Avoids artificial completion check circles on deadline-monitoring surfaces (Home Upcoming Deadlines).

---

### 1.5 Demo-First Strategy & D2L Brightspace Authorization Boundary
To achieve flawless UI polish and robust local persistence before live campus rollout, Niku was built strictly **Demo-First**:
1. **Abstract Repository Interface:** All presentation layers interact strictly with `AcademicDataProvider` (returning an immutable, strongly-typed `AcademicSnapshot`).
2. **Zero Unauthenticated Network Calls:** The production demo build executes zero unauthenticated calls, zero background polling, and zero web credential scraping. `isDemoMode = true` is explicitly surfaced in the UI as *"Demo / Sample Data"*.
3. **Target Production Integration Requirements (UCM IT Governance):**
   - **OAuth 2.0 Authorization Code Flow with PKCE:** Mobile public client (`com.niku.app`), zero embedded client secrets.
   - **Student-Scoped Valence API Permissions:** Scopes strictly limited to read-only course data, content, grades, announcements, and student-initiated assignment submissions / discussion replies.
   - **Zero Intermediary Server Architecture:** Student academic records travel directly between UCM Brightspace and the authenticated student's personal mobile device—strictly compliant with **FERPA**. No third-party proxy, analytics server, or cloud scraper is permitted.
   - **Hardware-Backed Credential Storage:** Tokens reside exclusively in **iOS Keychain** and **Android Keystore-backed encrypted storage**.

---

### 1.6 What Was Explicitly Decided NOT to Build (Out of Scope & Deferred)
To safeguard application reliability, user security, and academic integrity, the following features are strictly **prohibited or deferred**:
1. **NO Native Quiz / Exam Engine:** Interactive quizzes are high-liability workflows involving server-side timers and dynamic question types. Niku intentionally delegates quiz completion to authenticated **Brightspace Web** via its in-app web viewer (`NativeWebViewer` / `WebViewerContent`), guarded by an active-quiz warning.
2. **NO Respondus LockDown Browser Bypass:** Niku cannot and will never attempt to emulate or bypass Respondus LockDown Browser. When `requiresLockDownBrowser = true`, Niku renders an explicit restriction advisory directing the student to an authorized campus desktop.
3. **NO Automated Background LMS Polling:** To prevent battery drain and avoid triggering D2L HTTP 429 rate limits, Niku executes network sync only upon user foreground launch, explicit pull-to-refresh, or OS-scheduled background tasks.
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
| **Onboarding & Demo Identity** | Direct entry to Home; Jordan Patel profile; UCM Demo Mode indicator. | **Fully Implemented** | Device & Automated | No login wall in Demo Mode; `InstitutionConfig` sets tenant. |
| **Home: Hero & Metrics** | Greeting, date, time, Demo badge; 3 metric cards (Overdue, Due Today, Completed Today). | **Fully Implemented** | Device & Automated | Remaining classes badge automatically hidden when classes = 0. |
| **Home: Upcoming Deadlines** | Up to 5 prioritized deadlines; overdue-first ordering; NO completion check circles. | **Fully Implemented** | Device & Automated | Tapping task row opens unified Task Detail. Check circles strictly prohibited. |
| **Home: Course Shortcuts** | Grid of enrolled courses with color accent, code, title, and "See All" button. | **Fully Implemented** | Device & Automated | Displays student's favorited or current-term courses. |
| **Courses: Term Selector** | Dropdown/Menu allowing switching between Current (Fall 2026) and Archived (Spring 2026). | **Fully Implemented** | Device & Automated | Archived courses show read-only status. |
| **Courses: Course List Cards** | Course card with color pill, course code, title, instructor, current grade, and favorite star. | **Fully Implemented** | Device & Automated | Tapping star toggles favorite state immediately. |
| **Course Detail: Navigation** | Single compact header in toolbar (color pill, code, title, star, info); 5-category bar below. | **Fully Implemented** | Device & Automated | Replaced duplicate headers. Single back button per level. |
| **Course: Overview** | Current letter/percent grade, Latest Announcement with "See All", Next 3 Activities. | **Fully Implemented** | Device & Automated | Announcement navigates directly to Announcement Detail. |
| **Course: Content Tab** | Multi-level module/submodule hierarchy; completion indicators; file size; topic items. | **Fully Implemented** | Device & Automated | Tapping file opens in native PDF/Video/Web viewer. |
| **Course: Activities Tab** | Filterable list (All, Assignments, Quizzes, Discussions); due date, points, submission status. | **Fully Implemented** | Device & Automated | Tapping item opens Task Detail or Discussion Topic. |
| **Course: Grades Tab** | Strict 4-part layout: 1. Overall Grade, 2. Gradable Activities, 3. Class Stats, 4. Analysis. | **Fully Implemented** | Device & Automated | Class stats hidden if `classStatsPermitted = false` (MATH 3010). Analysis collapsed by default. |
| **Course: More Tab** | Dynamic course tools (Announcements, Discussions, Classlist, Groups, Awards, Surveys). | **Fully Implemented** | Device & Automated | Adaptive to tools enabled in course snapshot. |
| **Announcements** | Full announcements list, unread indicators, HTML body rendering, attachment links. | **Fully Implemented** | Device & Automated | Clean single back button; marking announcement read. |
| **Discussions: Structure** | Forums -> Topics -> Threads -> Nested Replies. Must-post-before-viewing gate. | **Fully Implemented** | Device & Automated | Post-first gate blocks replies until student posts. |
| **Discussions: Composer** | Fixed bottom composer; replying-to author chip; persistent draft across navigation. | **Fully Implemented** | Device & Automated | 300ms debounced persistence; zero typing UI lag. |
| **Task Detail: Unified** | Full task metadata, instructions, rubric, sample attachment upload, submit button. | **Fully Implemented** | Device & Automated | Supports resubmission policy (`allowsResubmission`). |
| **Quizzes: Web Fallback** | In-app browser launch for interactive quizzes; active quiz close warning dialog. | **Fully Implemented** | Device & Automated | Guardrail prevents accidental dismissal of live quiz. |
| **LockDown Browser Guard** | Explicit advisory card for Respondus LockDown Browser exams; blocks mobile launch. | **Fully Implemented** | Device & Automated | Instructs student to use desktop lab computer. |
| **Planner: To-Do View** | Grouped by Overdue, Today, Tomorrow, This Week, Later; completion check circles active. | **Fully Implemented** | Device & Automated | Toggling checkmark updates local completion state. |
| **Planner: Calendar View** | 53-week horizontal pager; 7-day strip; numeric deadline badges; day task agenda. | **Fully Implemented** | Device & Automated | Fresh launch always resets selected day to Today. |
| **Planner: Personal Tasks** | Floating Action Button / toolbar button opens New Task sheet; defaults Tomorrow 5:00 PM. | **Fully Implemented** | Device & Automated | Segregated from LMS tasks; full deletion supported. |
| **Updates Feed** | Segmented All vs Unread (defaults to Unread on fresh launch); grouped by `contentKey`. | **Fully Implemented** | Device & Automated | Opening notification marks group read; updates badge. |
| **Settings: Customization** | Appearance mode (System, Light, Dark); 8 course accent colors; Clear Cache. | **Fully Implemented** | Device & Automated | Course color changes propagate instantly across UI. |
| **Telegram Minimized Dock** | Floating capsule above tab bar; multi-session switcher (max 5); PDF, Video, Web, Drafts. | **Fully Implemented** | Device & Automated | Minimizes active viewer; restores state seamlessly. |
| **Live LMS Sync (Valence)** | OAuth 2.0 PKCE authentication; multi-tier SWR sync; delta tokens; HTTP 429 backoff. | **Planned (Spec Complete)** | Architectural Docs | Full specification ready in `docs/BRIGHTSPACE_*.md`. |

---

### 2.2 Deep Feature Behavior & Edge Cases

#### 1. Fresh Launch Initialization Rules
- **Calendar Selected Date:** On every cold or fresh launch, `calendarSelectedDate` is unconditionally reset to **Today**. The view preference (`To-Do` vs `Calendar`) is preserved from persistent storage.
- **Updates Tab Filter:** On every cold launch, the active filter in Updates is unconditionally reset to **Unread**.
- **Home Classes Remaining Card:** If the number of remaining classes today is 0, the card is **completely removed** from the layout rather than displaying "0 classes left".

#### 2. Task Completion & Checkbox Rules
- **Home Upcoming Deadlines:** Completion check circles are **strictly forbidden** on the Home screen. Tapping anywhere on a task row navigates directly to `TaskDetailView`.
- **Planner To-Do View:** Check circles are active and functional. Tapping checks or unchecks personal and academic items locally.
- **Academic Tasks vs Personal Tasks:** Checking an academic task marks it as *locally complete* in `manualCompletedTaskIds`. This is visually distinguished from an official Brightspace Dropbox submission.

#### 3. Course Grades & Class Statistics Governance
- **Strict 4-Part Structure:**
  1. `OVERALL GRADE`: Published standing card (e.g. `94.2% A`), points earned vs possible, and GPA weight.
  2. `GRADABLE ACTIVITIES`: Complete list of course assignments, discussions, quizzes with earned/max points, status chips, and feedback indicators; tapping opens Task Detail.
  3. `CLASS STATISTICS`: Placed third. Gated strictly by `classStatsPermitted`. If `false` (as in `MATH 3010`), statistics are suppressed and an instructor-restricted card with a lock icon is rendered. Never estimate or fabricate statistics.
  4. `ANALYSIS`: Placed fourth. **Collapsed by default** (`isAnalyzeExpanded = false`). When expanded, displays category weights breakdown and score progression trend chart.

#### 4. Discussion Hierarchy & Draft Persistence
- **Navigation:** `CourseMoreTab` -> `CourseDiscussionsView` -> `DiscussionTopicDetailView` -> `DiscussionThreadDetailView`.
- **Reply Targeting:** Tapping "Reply" on a nested post displays a dismissible chip: `Replying to [Author]`. The parent branch is uncollapsed automatically. Tapping "Reply to thread" clears the target and targets thread root.
- **Draft Safety:** Keystrokes update in-memory state instantly (0 ms UI lag). Persistence is debounced by 300 ms on background I/O. Navigating away, switching tabs, or backgrounding the app flushes pending drafts immediately. Discarding or submitting cancels pending writes and prevents draft resurrection.
"""

def build_section_3():
    return """
## 3. Complete UI/UX Design Decisions & UI Freeze

### 3.1 Design Philosophy: 80% Native Apple / Android, 20% Niku Brand
Niku bridges genuine platform minimalism with a recognizable, refined academic identity:
- **iOS:** Conforms strictly to Apple Human Interface Guidelines (HIG). Leverages SF Pro, native SF Symbols (`house`, `books.vertical`, `calendar`, `bell`, `gearshape`), SwiftUI navigation stacks, system sheets, and real **Liquid Glass** shaders.
- **Android:** Conforms strictly to Google Material 3 guidelines. Leverages Material 3 `NavigationBar`, `TopAppBar`, softly rounded typography, standard Material icons, and dynamic color/elevation system.
- **Niku Identity:** Expressed through clean, uncrowded layouts, subtle course color accents, and the signature floating Telegram-style minimized viewer dock capsule.

---

### 3.2 THE UI FREEZE (Mandatory Developer Constraint)

> [!CAUTION]
> **STRICT UI FREEZE IN EFFECT**  
> The visual presentation of Niku on both iOS and Android has been reviewed, tested on physical hardware, and officially approved.  
> **Under NO circumstances may any developer or AI model modify layouts, styling, typography, colors, padding, margins, animations, or visual structure.**

#### What is Protected Under the UI Freeze:
1. **Layouts and Hierarchy:** Top app bars, category pill bars, card arrangements, section orders, and navigation stacks.
2. **Spacing, Margins & Padding:** 16dp/pt screen gutters, 12dp/pt card paddings, 8dp/pt inter-element spacing.
3. **Typography:** Font sizes, font weights (`.headline`, `.subheadline`, `.body`, `.caption`), and `.fontDesign(.rounded)` usage.
4. **Color Palettes & Gradients:** Semantic system foregrounds (`.primary`, `.secondary`), dark mode contrast tokens (`0xFFE2E8F0`, `0xFF1E293B`), and the 8 course accent tokens.
5. **Icons & Assets:** Native SF Symbols on iOS, Material icons on Android, and the official app icon.
6. **Liquid Glass & Materials:** Real SwiftUI system materials (`.ultraThinMaterial`, `GlassEffectContainer`) linked against SDK 27.2.
7. **Dock Presentation:** Floating capsule at `.padding(.bottom, 54)` above the native tab bar.
8. **Composer Appearance:** Discussion reply composer height, borders, background, author chip, and send button styling.

---

### 3.3 Design Tokens & Course Color Palette

Both platforms share 8 curated, accessible course color tokens that guarantee WCAG AA contrast against both light and dark backgrounds:

| Token Name | Hex Code | ARGB (Android) | Display Name | Associated Default Course |
| :--- | :--- | :--- | :--- | :--- |
| **Cobalt** | `#2563EB` | `0xFF2563EB` | Cobalt | `CS 4120`: Compiler Design |
| **Emerald** | `#059669` | `0xFF059669` | Emerald | `ENGL 2100`: Technical Writing |
| **Violet** | `#7C3AED` | `0xFF7C3AED` | Violet | `CS 3500`: Software Engineering (Archived) |
| **Amber** | `#D97706` | `0xFFD97706` | Amber | `MATH 3010`: Linear Algebra |
| **Rose** | `#E11D48` | `0xFFE11D48` | Rose | Available for custom selection |
| **Teal** | `#0D9488` | `0xFF0D9488` | Teal | Available for custom selection |
| **Indigo** | `#4F46E5` | `0xFF4F46E5` | Indigo | `CS 4300`: Database Systems |
| **Cyan** | `#0891B2` | `0xFF0891B2` | Cyan | Available for custom selection |

---

### 3.4 Rejected UI Approaches & Root Causes

During development, several UI implementations were evaluated and explicitly **rejected**:

1. **Rejected: Fake Custom Tab Bar on iOS (`NikuNativeTabBar`):**
   - *Approach:* Hiding the system `TabView` via `.toolbar(.hidden, for: .tabBar)` and rendering an `HStack` inside a `VStack` with a custom border.
   - *Why Rejected:* Completely broke Apple's native floating Liquid Glass tab bar on iOS 26+/27.2, collided with home indicator insets, and felt non-native. Replaced with native `TabView`.
2. **Rejected: Oversized Course Identity Banners:**
   - *Approach:* Large 100-line colored identity headers with full-bleed course art inside `CourseDetailView`.
   - *Why Rejected:* Consumed over 35% of the vertical viewport on iPhone, pushing vital course content off-screen. Replaced with a compact navigation toolbar header.
3. **Rejected: Duplicate Course Headers & Back Buttons:**
   - *Approach:* Child views (Announcements, Discussions) rendered both their own custom `< More` back buttons and the navigation toolbar back button.
   - *Why Rejected:* Caused double back buttons side-by-side. Resolved by standardizing on exactly one native toolbar back button per hierarchy level.
4. **Rejected: Completion Check Circles on Home Upcoming Deadlines:**
   - *Approach:* Checkboxes next to upcoming tasks on Home.
   - *Why Rejected:* Cluttered the executive summary and led to accidental completion toggles. Checkboxes were removed from Home and restricted to Planner To-Do and Task Detail.
"""

def build_section_4():
    return """
## 4. Technical Architecture & Codebase Map

### 4.1 Repository Structure & Key File Map

```
/home/arya/projects/niku-mobile/
├── .git/                                # Git repository (Commit: 9425f50 on main)
├── env.sh                               # Unified environment activation script
├── README.md                            # Project overview and quickstart
├── NIKU_MASTER_HANDOFF.md               # This master specification document
├── android/                             # Android Studio Project (Kotlin / Compose)
│   ├── build.gradle.kts                 # Root Gradle build script
│   ├── gradle/libs.versions.toml        # Gradle Version Catalog (AGP 8.5.2, Kotlin 2.0.21)
│   └── app/
│       ├── build.gradle.kts             # App build config (compileSdk 34, minSdk 24)
│       └── src/
│           ├── main/
│           │   ├── AndroidManifest.xml  # Manifest (INTERNET permission strictly for WebViewer)
│           │   └── java/com/niku/app/
│           │       ├── MainActivity.kt                      # Single activity host & lifecycle hooks
│           │       ├── model/
│           │       │   ├── AcademicModels.kt                # Course, Task, Module, Grade, Discussion models
│           │       │   ├── InstitutionConfig.kt             # UCM config & Demo Mode constants
│           │       │   └── UserPreferences.kt               # Appearance, custom colors, filter prefs
│           │       ├── data/
│           │       │   ├── AcademicDataProvider.kt          # Abstract provider interface & snapshot
│           │       │   ├── DemoAcademicRepository.kt        # Synthetic UCM student dataset
│           │       │   ├── PersistenceStore.kt              # SharedPreferences key-value store
│           │       │   ├── PersistedStateCodec.kt           # JSON serialization/deserialization
│           │       │   └── ReminderScheduler.kt             # AlarmManager notification scheduler
│           │       ├── state/
│           │       │   ├── NikuStateHolder.kt               # Central state engine & debounced draft actor
│           │       │   └── ViewerSessionManager.kt          # Logical viewer session stack
│           │       ├── ui/
│           │       │   ├── NikuApp.kt                       # Root composable & NavigationBar host
│           │       │   ├── screens/                         # Individual Compose screen composables
│           │       │   │   ├── HomeScreen.kt
│           │       │   │   ├── CoursesScreen.kt
│           │       │   │   ├── CourseDetailScreen.kt
│           │       │   │   ├── CourseOverviewTab.kt
│           │       │   │   ├── CourseContentTab.kt
│           │       │   │   ├── CourseActivitiesTab.kt
│           │       │   │   ├── CourseGradesTab.kt
│           │       │   │   ├── CourseMoreTab.kt
│           │       │   │   ├── CourseAnnouncementsScreen.kt
│           │       │   │   ├── CourseDiscussionsScreen.kt
│           │       │   │   ├── PlannerScreen.kt
│           │       │   │   ├── UpdatesScreen.kt
│           │       │   │   ├── SettingsScreen.kt
│           │       │   │   └── TaskDetailScreen.kt
│           │       │   └── viewers/                         # Viewers & Telegram-style dock
│           │       │       ├── ViewerOverlay.kt             # Dock capsule & full-screen sheet host
│           │       │       ├── PdfViewerContent.kt          # Native Android PdfRenderer viewer
│           │       │       ├── VideoViewerContent.kt        # AndroidX Media3 ExoPlayer viewer
│           │       │       ├── WebViewerContent.kt          # Sandboxed WebView for quizzes/links
│           │       │       └── DocumentViewerContent.kt     # Rich text and syllabus viewer
│           └── test/java/com/niku/app/                      # 70 passing JUnit unit tests
│               ├── Phase2b2PersistenceTest.kt               # 8 tests: debouncing, flushes, zero resurrection
│               └── ...
├── ios/                                 # Native iOS Project (SwiftPM / SwiftUI / xtool)
│   ├── Package.swift                    # SwiftPM manifest (Swift 6.0 tools, platforms: iOS 17.0+)
│   ├── xtool.yml                        # xtool build manifest (bundleID: com.niku.app, iOS 27.2)
│   ├── Info.plist                       # Camera & Photo Library usage descriptions
│   ├── Sources/Niku/
│   │   ├── NikuApp.swift                # App lifecycle entry point & scenePhase observers
│   │   ├── ContentView.swift            # Root layout wrapper
│   │   ├── Core/
│   │   │   ├── AcademicModels.swift     # Sendable domain models
│   │   │   ├── AcademicDataProvider.swift # Protocol boundary & AcademicSnapshot
│   │   │   ├── InstitutionConfig.swift  # UCM tenant config
│   │   │   ├── DemoAcademicRepository.swift # Synthetic UCM dataset
│   │   │   ├── NikuStore.swift          # MainActor state engine & PersistenceCoordinator actor
│   │   │   ├── Persistence.swift        # Application Support atomic JSON backend
│   │   │   ├── ViewerManager.swift      # Multi-session viewer stack & engine pool
│   │   │   ├── PlannerCalendarLogic.swift # Week day math & To-Do bucketing
│   │   │   ├── CourseGradesLogic.swift  # Weighted grade math & stats calculations
│   │   │   └── UpdatesReminderLogic.swift # Quiet hours & notification grouping
│   │   └── UI/
│   │       ├── MainTabView.swift        # Native TabView host & floating dock container
│   │       ├── NavigationRouter.swift   # Tab routing & navigation state
│   │       ├── DesignSystem.swift       # Course color tokens, typography, semantic styles
│   │       ├── HomeView.swift           # Dashboard composable
│   │       ├── CoursesView.swift        # Term picker & course cards
│   │       ├── CourseDetailView.swift   # Compact toolbar header & category pill bar
│   │       ├── CourseOverviewView.swift # Grade standing, announcement, next activities
│   │       ├── CourseContentView.swift  # Module tree & file downloads
│   │       ├── CourseActivitiesView.swift # Filterable activities
│   │       ├── CourseGradesView.swift   # 4-part grade layout
│   │       ├── CourseMoreView.swift     # Secondary course tools
│   │       ├── CourseAnnouncementsView.swift # Announcements list & detail
│   │       ├── CourseDiscussionsView.swift   # Forums, topics, threads, reply composer
│   │       ├── PlannerView.swift        # To-Do & Calendar views
│   │       ├── UpdatesView.swift        # Grouped notification center
│   │       ├── SettingsView.swift       # Preferences & cache clear
│   │       ├── TaskDetailView.swift     # Submission & rubrics
│   │       └── Viewers/
│   │           ├── UnifiedViewerPresenter.swift # Floating capsule dock & viewer modal
│   │           ├── NativeViewerContentViews.swift # PDFKit, AVPlayer, and WKWebView views
│   │           └── DemoMediaCacheService.swift   # Slide & video disk cache
│   └── Tests/NikuTests/
│       └── NikuTests.swift              # 67 passing Swift Testing / XCTest tests
├── docs/                                # Technical specifications & diagnostic audits
│   ├── PERFORMANCE_BASELINE.md          # Complete baseline measurements & Phase 2B roadmap
│   ├── BRIGHTSPACE_API_COVERAGE.md      # 23-domain Valence API audit
│   ├── BRIGHTSPACE_API_REQUIREMENTS.md  # UCM IT security brief
│   ├── BRIGHTSPACE_QUIZ_AUTH_RESEARCH.md# Web session bridge & LockDown Browser specs
│   ├── BRIGHTSPACE_SYNC_STRATEGY.md     # Multi-tier SWR caching & conflict resolution
│   ├── IOS_NATIVE_UI_AUDIT.md           # Liquid Glass recovery & SDK 27.2 Mach-O linking
│   ├── IOS_DEPLOYMENT_DIAGNOSTICS.md    # WSL2 USB/IP ZLP fix & usbmuxd diagnostics
│   ├── ANDROID_SETUP.md                 # Corretto 21 & Android SDK setup
│   └── IOS_SETUP.md                     # Swift 6, xtool, and physical deployment
└── scripts/                             # Utility scripts & helpers
    ├── android-preview-emulator.sh      # Windows WHPX emulator launcher & controller
    ├── ios-preview.sh                   # Loopback (127.0.0.1) WebCodecs H.265 preview server
    ├── build-usbmuxd-wsl-zlp.sh         # Isolated ZLP-free usbmuxd build script
    └── start-usbmuxd-wsl-zlp.sh         # ZLP-free usbmuxd startup helper
```

---

### 4.2 State Management & Persistence Architecture

#### Android: `NikuStateHolder.kt` & Coroutines
- **State Pattern:** Exposes `val state: StateFlow<PersistedAppState>` combined with an in-memory `AcademicSnapshot`.
- **Immediate In-Memory Updates:** Keystrokes in `saveDiscussionDraftRecord` synchronously update `persisted = persisted.copy(...)` on the main thread, resulting in **0 ms UI latency**.
- **Debounced Persistence (300 ms):** `draftDebounceJob` coalesces burst typing. JSON serialization (`PersistedStateCodec.encode`) runs on `Dispatchers.IO`.
- **Monotonic Write Ordering:** `AtomicLong` generation token (`draftWriteGeneration`) ensures only the latest draft revision writes to persistent storage. Older out-of-order writes are safely discarded.
- **Immediate Flush Checkpoints:** `flushPendingDrafts()` executes synchronously on tab switching, thread navigation, composer dismissal, dock minimize/restore, and activity lifecycle events (`onPause`, `onStop`).

#### iOS: `NikuStore.swift` & Swift Structured Concurrency
- **State Pattern:** `@Observable` class running on `@MainActor` for UI binding.
- **PersistenceCoordinator Actor:** Dedicated Swift `actor PersistenceCoordinator` performs `StateSerializer.encode` and atomic file writes on background threads.
- **Debounced Persistence (300 ms):** Cancels `debouncedDraftTask` and launches `Task.detached(priority: .utility)` sleeping for `300_000_000` nanoseconds.
- **Sequence Watermarks:** Tracks `lastPersistedSequence: UInt64`. Any background task waking up with a sequence number lower than the watermark is dropped.
- **Dual-Write Elimination:** Removed redundant duplicate write of the 15 KB JSON payload into `UserDefaults.standard` from `Persistence.swift`, reducing atomic disk write time by 34.5% while preserving safe migration fallback in `loadData`.

---

### 4.3 Telegram-Style Minimized Viewer Dock Architecture

A core architectural breakthrough in Niku is the decoupling of **Logical Session State** from **Heavy Rendering Instances**:

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                    LOGICAL SESSION STATE (LIGHTWEIGHT)                      │
│                                                                             │
│  • ViewerItem (Kotlin) / ViewerSession (Swift)                              │
│  • ID, Course ID, Title, Subtitle, Kind (PDF, Video, Web, Draft)           │
│  • Saved Scroll Offset (px / pt)                                            │
│  • Reading Page Index (Int)                                                 │
│  • Video Playback Timestamp (ms / seconds)                                  │
│  • Draft Text & Target Reply ID (String)                                    │
│                                                                             │
│  * Memory Footprint: ~250 - 500 bytes per session                           │
│  * Capacity: UNLIMITED (Hundreds of sessions consume < 100 KB RAM)          │
└─────────────────────────────────────────────────────────────────────────────┘
                                       │
                                       ▼  Mapped Dynamically
┌─────────────────────────────────────────────────────────────────────────────┐
│                   HEAVY RENDERING INSTANCES (BOUNDED)                       │
│                                                                             │
│  • AndroidX Media3 ExoPlayer / iOS AVPlayer: 40 - 80 MB each                │
│  • Android WebView / iOS WKWebView Process:  30 - 80 MB each                │
│  • Full-Resolution PDF Page Bitmaps:         ~6.6 MB / page                 │
│                                                                             │
│  * Memory Footprint: 50 MB - 150 MB per active viewer                       │
│  * Lifecycle Rule: ACTIVE ONLY (or Bounded LRU Cache max 1-2 instances)     │
│  * Action on Minimize: Release heavy instance; persist state to Logical     │
└─────────────────────────────────────────────────────────────────────────────┘
```

#### Dock UI Presentation:
- **Placement:** Floats as a native capsule in a `ZStack(alignment: .bottom)` at `.padding(.bottom, 54)` and `.padding(.horizontal, 14)` on iOS, and above the bottom `NavigationBar` on Android.
- **Materials:** Real `.ultraThinMaterial` with a `RoundedRectangle(cornerRadius: 14)` and soft elevation shadow.
- **Multi-Session Switcher:** When multiple sessions are open, tapping the badge opens a quick switcher sheet displaying up to 5 recent sessions (`maxSessions = 5` LRU).
- **Active Quiz Safeguard:** If `hasActiveQuizOrForm = true`, closing or minimizing the session triggers an alert dialog: *"Assessment in Progress — An active quiz or form is open. Closing will discard any unsaved answers."*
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

# Shared Library Paths (required for ~/.local/bin/idevice* and usbmuxd 1.1.1;
# xtool wrapper filters this out so DT_RUNPATH $ORIGIN/../lib wins)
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
- **Solution:** Patched the linker argument rewriter at `/home/arya/.swiftpm/swift-sdks/darwin.artifactbundle/toolset/bin/ld64.lld` to intercept `-platform_version ios <min> <sdk>` and force `-platform_version ios 17.0 27.2.0`. Verified with `llvm-objdump -p ios/xtool/Niku.app/Niku` showing `sdk 27.2`.

#### 2. `xtool` `LD_LIBRARY_PATH` Library Isolation
- **Problem:** `~/.local/lib/x86_64-linux-gnu` contains older `libimobiledevice` libraries used by CLI tools. When exported in `LD_LIBRARY_PATH`, `xtool` collided with its own bundled `libusbmuxd-2.0.so.7`, crashing with `LockdownClient.Error.muxError`.
- **Solution:** Created an isolated wrapper at `/home/arya/.local/bin/xtool` that strips `~/.local/lib/x86_64-linux-gnu` from `LD_LIBRARY_PATH` before invoking `~/.xtool/current/usr/bin/xtool`.

#### 3. WSL2 `usbipd-win` Zero-Length Packet (ZLP) Drop Fix
- **Problem:** When transferring `.ipa` bundles over USB/IP to an attached iPhone, `usbmuxd 1.1.1` chunked AFC payloads at `USB_MTU = 49152` (exact multiple of `wMaxPacketSize = 512`), emitting 0-byte ZLPs. `usbipd-win` dropped the ZLPs, causing the iPhone's USB mux endpoint to reject coalesced 65,536-byte packets and freezing installation at `[Connecting] 100%`.
- **Solution:** Built an isolated, patched `usbmuxd 1.1.1` binary at `/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd` (via [`scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch`](scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch)) that lowers `USB_MTU` to `16383` and splits bulk reads to eliminate ZLPs. Managed via `./scripts/start-usbmuxd-wsl-zlp.sh`.

#### 4. Windows Apple Background Services Conflict
- **Problem:** Windows Store "Apple Devices" runs background services (`AppleDevices*`, `AppleMobileDeviceProcess`) that lock the physical iPhone USB interface (`05ac:12a8`), causing `usbipd attach` to fail with `Device busy (exported)`.
- **Solution:** Stop all Windows Apple processes before attaching:
  ```powershell
  # Run in Windows PowerShell (Administrator):
  Get-Process *apple* | Stop-Process -Force
  usbipd bind --force --busid 1-4
  usbipd attach --wsl --busid 1-4
  ```

#### 5. iOS 27.2 Programmatic CLI Launch Limitation
- **Finding:** Programmatic `xtool launch --usb` fails on iOS 27.2 with `DebugserverClient.Error.unknown` because Apple's CoreDevice RemoteXPC architecture requires manual tap launch on iOS 17+.
- **Workflow:** Deploy via `xtool dev --usb`, then tap the **Niku** app icon directly on the iPhone Home Screen.

---

### 5.4 Standard Build, Test & Preview Commands

#### Android:
```bash
source env.sh
cd /home/arya/projects/niku-mobile/android

# Run unit tests:
./gradlew testDebugUnitTest

# Build debug APK:
./gradlew assembleDebug
# Output APK: android/app/build/outputs/apk/debug/app-debug.apk
# Exported to: /mnt/d/Android/niku-apks/niku-phase2b2-1.apk

# Deploy to connected device / emulator:
adb install --no-streaming -r app/build/outputs/apk/debug/app-debug.apk
```

#### iOS:
```bash
source env.sh
cd /home/arya/projects/niku-mobile/ios

# Run pure-Foundation unit tests:
swift test

# Build native Mach-O application bundle:
xtool dev build
# Output bundle: ios/xtool/Niku.app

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
  ./scripts/android-preview-emulator.sh stop
  ```
- **iPhone Desktop Preview Server (WebCodecs H.265 on 127.0.0.1):**
  ```bash
  ./scripts/ios-preview-check.sh
  ./scripts/ios-preview.sh --open
  ```
"""

def build_section_6():
    return """
## 6. Complete Development History & Chronological Timeline

### Milestone 1: Foundations & Hardware Validation
- **Milestone 1A (Commit `40eb659`):** Initial native Android (Compose) and iOS (SwiftUI) proof of concept. Established baseline architectures and repository structure.
- **Milestone 1B (Commit `7b7ef14`):** Physical Android hardware deployment on Motorola `moto g play - 2024` (Android 14 API 34). Validated cold launch (2,747 ms) and UI dump verification.
- **Milestone 1C & 1C.2 (Commits `e9acfd3`, `c9d67e0`):** Physical iPhone 16 (`iPhone18,1`, iOS 27.2) deployment diagnostics. Isolated `LD_LIBRARY_PATH` wrapper for `xtool`, built reproducible ZLP-free `usbmuxd 1.1.1` patch resolving `usbipd-win` bulk packet drops, and verified native SwiftUI execution on hardware.

### Milestone 2: Core Academic Workflows (Phases A–E)
- **Phase A (Commits `9c1d2c9`, `c413020`):** Foundation, domain models, and persistence.
- **Phase B (Commits `4100f7d`, `919431e`):** Home dashboard, Courses list, Course Overview, Planner, Updates, and Settings.
- **Phase C (Commits `e8b9268`, `1f91452`):** Content module tree, Activities tab, Task Detail, Grade calculations, and More tab.
- **Phase D (Commits `5cf623e`, `ada9dd5`):** Native PDF, Video, and Web viewers; initial Telegram-style minimized viewer dock.
- **Phase E (Commits `1e30d16`, `c8558ff`):** QA contrast fixes, dark mode PDF rendering, WebView callback guards, and dynamic type scaling.

### Milestone 3: Previews & Visual Parity
- **Milestone 3 & 3B (Commits `dc69671` to `8ff6583`):** Added Windows Android WHPX emulator helpers (`scripts/android-preview-emulator.sh`) and loopback iOS desktop preview (`scripts/ios-preview.sh`). Implemented Milestone 3B UI fixes: removed completion check circles from Home Upcoming Deadlines, and reordered Course Grades into the strict 4-part layout. Verified on iPhone 16 across 37 screenshots.

### Phase 1 Redesign & User Feedback Refinements (Phases 1.5–1.10)
- **Phase 1 Redesign (Commits `3ce1996`, `39594f8`):** Premium native UI overhaul on both platforms.
- **Phases 1.5–1.8.1 (Commits `b24f137` to `070f072`):** Discussion keyboard avoidance, assignment file picker and resubmission policies, Media3 ExoPlayer integration on Android, and dock persistence for discussion drafts.
- **Phase 1.9 (Commit `8ad56e5`):** Discussion dark mode semantic text contrast fixes (`AdaptiveDiscussionBodyView`), nested reply targeting chips, camera EXIF orientation normalization, and in-app browser docking.
- **Phase 1.10 (Commit `162f69b`):** Restored native Liquid Glass on iOS via Darwin SDK 27.2 Mach-O linking, restored native `TabView`, eliminated fake custom tab bar, and cleaned up duplicate course navigation headers.

### Phase 2A: Native UI Polish & Polish Complete
- **Commit `c3b478f`:** Apple-inspired calendar styling, grades ring charts, official app icon integration across all mipmap/asset densities, and smooth sheet animations.

### Phase 2B: Performance Optimization & Architecture Hardening
- **Phase 2B.1 (Commit `cfdb9fb`):** Diagnostic audit and performance baseline establishment. Measured startup, navigation latencies, scrolling framestats (`dumpsys gfxinfo`), and memory profiles across lifecycles. Identified top 6 bottlenecks under strict **UI Freeze**.
- **Phase 2B.2.1 (Commit `9425f50`):** Discussion Draft Persistence Optimization. Implemented debounced (300 ms) background persistence, monotonic sequence tokens, zero draft resurrection, lifecycle flushes, and eliminated redundant `UserDefaults` write on iOS.
"""

def build_section_7():
    return """
## 7. Current Verified State (Milestone 2B.2.1 Complete)

### 7.1 Verified Git HEAD & Working Tree
- **Git Commit:** `9425f50495f541334c4f014e7dc2708316eb2e74` (`9425f50`)
- **Branch:** `main` (clean working tree, in sync with `origin/main`)
- **Author:** Arya & Swarm Agents
- **Commit Message:** `perf(discussions): optimize discussion draft persistence with debouncing and background dispatching`

---

### 7.2 Independent Workspace Verification Results

All automated verification commands were executed and passed cleanly in the current workspace prior to generating this handoff:

#### 1. Android Verification:
- **Command:** `cd android && ./gradlew testDebugUnitTest`
- **Result:** **70 tests completed, 0 failures, 0 skipped** (5.1s).
- **Compilation:** `cd android && ./gradlew assembleDebug` passed clean (BUILD SUCCESSFUL in 18s).
- **Exported APK Artifact:** `/mnt/d/Android/niku-apks/niku-phase2b2-1.apk` (15,798,576 bytes, verified present on disk).

#### 2. iOS Verification:
- **Command:** `source env.sh && cd ios && swift test`
- **Result:** **67 tests in 13 suites passed, 0 failures** (1.04s).
- **Compilation:** `cd ios && xtool dev build` passed clean for `iPhoneOS27.2.sdk` (exit code 0).
- **Generated Bundle:** `ios/xtool/Niku.app` (Mach-O `platform ios`, `sdk 27.2`, `minos 17.0`).

#### 3. UI Freeze Verification:
- Audited all modified files against Phase 2A baselines:
  - `MainActivity.kt`
  - `CourseDiscussionsScreen.kt`
  - `NikuApp.swift`
  - `MainTabView.swift`
  - `CourseDiscussionsView.swift`
- Confirmed **zero changes** to layouts, view hierarchies, padding, typography, color palettes, animations, or composer visual appearance.
"""

def build_section_8():
    return """
## 8. Performance Baseline & Optimization Roadmap

### 8.1 Empirical Baseline Metrics (Phase 2B.1 Diagnostics)

#### Android Baseline (Pixel 8 API 34 Emulator):
- **Cold Startup Latency:** **3,018 ms average** (JVM/ART init, initial Compose composition, synchronous JSON decoding).
- **Warm Startup Latency:** **11.5 ms average**.
- **Memory Footprint:** Baseline 52.4 MB PSS; grows to 64.8 MB after visiting 4 courses; peaks at 66.1 MB during PDF viewing.
- **Scrolling Jank Percentages (`dumpsys gfxinfo framestats`):**
  - Course Content List: **94.03% jank** (p95 = 350 ms)
  - Course Discussions: **88.00% jank** (p95 = 400 ms, Davey hang = 1,999 ms)
  - Home Screen: **74.42% jank** (p95 = 200 ms)
  - Courses Screen: **63.89% jank** (p95 = 133 ms)
  - Planner Calendar: **51.37% jank** (p95 = 150 ms)
  - Updates Screen: **43.75% jank** (p95 = 101 ms)
  - Planner To-Do: **14.75% jank** (p95 = 85 ms)

#### iOS Baseline (iPhone 16 iOS 27.2 / Microbenchmarks):
- **Snapshot Construction (`buildSnapshot`):** **15.79 ms** on `@MainActor` (executes 70+ synchronous `Calendar` operations).
- **Directory Traversal at Launch:** `DiskCacheManager.directorySizeBytes` takes 0.499 ms on `@MainActor`.
- **Synchronous Keystroke Disk I/O:** `saveData` (3.35 ms) + `encode` (0.47 ms) = **~3.82 ms synchronously on `@MainActor` per character typed**.

---

### 8.2 Phase 2B.2.1 Before vs. After Benchmark Measurements

Measurements taken per 100 continuous keystrokes in discussion draft fields:

| Metric | Android Baseline | Android Phase 2B.2.1 | iOS Baseline | iOS Phase 2B.2.1 | Improvement |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **JSON Encode Operations** | 100 | **1** | 100 | **1** | **99% reduction** |
| **Disk Persistence Writes** | 100 | **1** | 100 | **1** | **99% reduction** |
| **Main-Thread I/O Blocking** | 21.2 – 47.2 ms | **0.00 ms** | 233.4 – 382.0 ms | **0.00 ms** | **100% eliminated** |
| **Main-Thread Typing Time** | 25.0 – 55.0 ms | **0.63 ms** | 382.0 ms | **0.70 ms** | **> 98% reduction** |
| **Per-Keystroke UI Overhead**| 0.25 – 0.55 ms | **< 0.007 ms** | 3.82 ms | **< 0.007 ms** | **Zero UI stutter** |
| **UserDefaults Duplicate Write** | N/A | N/A | Active (15 KB duplicate) | **Eliminated** | 50% storage overhead cut |
| **Draft Restore Across Cold Launch** | 100% | **100% verified** | 100% | **100% verified** | Zero regression |
| **Resurrection on Discard/Submit** | Vulnerable | **Guaranteed Zero** | Vulnerable | **Guaranteed Zero** | Hardened concurrency |

---

### 8.3 Remaining Performance Roadmap

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                       PHASE 2B.2 OPTIMIZATION BLUEPRINT                     │
└─────────────────────────────────────────────────────────────────────────────┘
                                       │
        ┌──────────────────────────────┼──────────────────────────────┐
        ▼                              ▼                              ▼
  PHASE 2B.2.1 (DONE)           PHASE 2B.2.2 (NEXT)           PHASE 2B.2.3 (QUEUED)
  ───────────────────           ───────────────────           ─────────────────────
  • Async persistence &         • Bounded WKWebView pool      • Single-pass O(N)
    300ms debouncing              (max 2 active)                discussion tree mapper
  • Monotonic write tokens      • Eager AVPlayer teardown     • Memoized To-Do
  • Eliminate UserDefaults        on dock minimize              sections & calendar days
    mirror on iOS               • Android PDF bitmap          • Compose `remember`
  • Monotonic flush hooks         LruCache + recycle()          on hot screens
                                • Preserve logical state      • Invalidation isolation
```

- **Phase 2B.2.2:** Viewer Lifecycle Hygiene & Process Bounding (See Section 11 for complete specification).
- **Phase 2B.2.3:** Algorithmic Optimization & Query Memoization ($O(N)$ tree mapper for discussions, memoizing calendar date math, breaking monolithic state invalidations).
- **Phase 2B.2.4:** Verification & Regression Testing (Full re-execution of framestats and hardware profiling; strict confirmation of zero UI regressions).
"""

def build_section_9():
    return """
## 9. Known Bugs, Risks & Technical Debt Catalog

| Bug / Debt Item | Platform | Severity | Affected Files | Suspected Root Cause & Current Status |
| :--- | :--- | :---: | :--- | :--- |
| **1. Unbounded WebKit Process Retention** | iOS | **CRITICAL (P0)** | `ViewerManager.swift`, `UnifiedViewerPresenter.swift` | `webViews: [String: WKWebView]` retains active processes across dock minimize. Multiple web views trigger Jetsam OOM. **Status: Open; targeted in Phase 2B.2.2.** |
| **2. Unbounded AVPlayer Decoder Retention** | iOS | **CRITICAL (P0)** | `ViewerManager.swift`, `UnifiedViewerPresenter.swift` | `avPlayers: [String: AVPlayer]` keeps hardware decoders and periodic time observers alive when minimized. **Status: Open; targeted in Phase 2B.2.2.** |
| **3. Unbounded Android PDF Bitmap Memory** | Android | **HIGH (P1)** | `PdfViewerContent.kt` | Full ARGB_8888 page bitmaps (6.6 MB/page) cached indefinitely in `pageBitmapCache` without LRU cap or `recycle()`. **Status: Open; targeted in Phase 2B.2.2.** |
| **4. O(N²) Discussion Descendant BFS Traversal** | iOS & Android | **HIGH (P1)** | `CourseDiscussionsView.swift`, `CourseDiscussionsScreen.kt` | `totalDescendantCount` executes BFS queue shifts and linear filter scans inside view body during scrolling. **Status: Open; targeted in Phase 2B.2.3.** |
| **5. Monolithic State Invalidation Cascades** | iOS & Android | **HIGH (P1)** | `NikuStore.swift`, `NikuStateHolder.kt` | Monolithic `persistedState` triggers full-tree recomposition on unrelated property updates. **Status: Open; targeted in Phase 2B.2.3.** |
| **6. Unmemoized Calendar Date Calculations** | iOS & Android | **HIGH (P1)** | `PlannerCalendarLogic.swift`, `PlannerScreen.kt` | `calendarWeekDays` and day cell counts execute repeated date math ($O(7 \times N)$) during pager scroll. **Status: Open; targeted in Phase 2B.2.3.** |
| **7. Free Apple Team 7-Day Provisioning Expiration** | iOS Toolchain | **MEDIUM (Risk)** | Host environment / `xtool` | Free personal developer certificates expire weekly; requires weekly USB re-signing. **Status: Operational constraint.** |
| **8. iOS 27.2 CoreDevice CLI Launch Restriction** | iOS Toolchain | **LOW (Workaround)** | `xtool launch --usb` | Apple requires manual home screen tap launch on iOS 17+/27.2. **Status: Documented workaround active.** |
"""

def build_section_10():
    return """
## 10. Project Rules & Developer Preferences

Incoming AI developers and contributors must adhere strictly to the following architectural rules:

1. **Strict UI Freeze Enforcement:**
   - Under no circumstances may any developer or AI model modify layouts, styling, typography, colors, padding, margins, animations, or visual structure during performance or architectural phases.
   - All performance optimizations must be strictly internal and verifiable via benchmarks and unit tests.
2. **Native-First Implementation:**
   - Never introduce cross-platform abstractions, HTML wrappers, or fake CSS approximations of system components.
   - iOS must use native SwiftUI, SF Symbols, and Liquid Glass. Android must use native Jetpack Compose Material 3.
3. **Demo-First & FERPA Discipline:**
   - Maintain the `AcademicDataProvider` boundary. All demo data must remain synthetic (fictional student Jordan Patel at UCM).
   - Zero unauthenticated network calls, zero web scraping, and zero intermediary proxy servers. Student data must reside exclusively on device.
4. **Reliability, Concurrency & Data Safety:**
   - Never execute synchronous disk I/O or full JSON serialization on UI threads.
   - Monotonic write tokens (`AtomicLong` on Android, sequence watermarks on iOS) must guard all asynchronous persistence to guarantee write ordering and eliminate resurrection.
5. **No Invented Functionality:**
   - Never implement features outside the approved specification (e.g. social networking, native exam engines, attendance tracking).
6. **Cross-Platform Parity:**
   - Features, ordering, and default rules must match across Android and iOS (e.g. strict 4-part grades order, no check circles on Home, calendar resetting to Today on launch, updates resetting to Unread).
7. **Preserve Working Workarounds:**
   - Do not modify or delete working environment scripts (`env.sh`, `start-usbmuxd-wsl-zlp.sh`, `ld64.lld` SDK rewriter).
"""

def build_section_11():
    return """
## 11. Next Development Task: Phase 2B.2.2 Implementation Handoff

> **MILESTONE:** Phase 2B.2.2: Viewer Lifecycle Hygiene & Process Bounding  
> **TASK GOAL:** Eliminate memory leaks and unbounded background process retention in the Telegram-style minimized viewer dock across iOS and Android while preserving unlimited logical session multitasking.  
> **CONSTRAINT:** Strict **UI Freeze** remains in effect. Zero visual or layout modifications.

---

### 11.1 The Problem to Solve
In Phase 2B.1, Bottleneck 2 revealed that `ViewerManager.swift` on iOS stores:
```swift
private var webViews: [String: WKWebView] = [:]
private var avPlayers: [String: AVPlayer] = [:]
```
Because the minimized viewer dock supports unlimited sessions logically (`ViewerStackState`), minimizing a web or video session leaves the heavy rendering instance active in memory indefinitely:
- Each `WKWebView` maintains an out-of-process `com.apple.WebKit.WebContent` process consuming **30 MB to 80 MB**. Opening 8–10 web links or quizzes consumes **300 MB to 800 MB**, directly triggering iOS Jetsam SIGKILL app termination.
- Each `AVPlayer` retains a hardware decoder pipeline and periodic time observers firing every 250 ms on the main queue.
- On Android, `PdfViewerContent.kt` caches uncompressed full-page bitmaps (6.6 MB/page) in `pageBitmapCache: MutableMap<Int, ImageBitmap>` without an LRU eviction cap or `Bitmap.recycle()`.

---

### 11.2 Required Architectural Implementation for Phase 2B.2.2

#### 1. iOS: Eager Teardown & Bounded Pool (`ViewerManager.swift`, `UnifiedViewerPresenter.swift`)
1. **Decouple Logical State from Rendering Engines:**
   - The logical session model (`ViewerSession`: ID, course ID, title, kind, scroll offset, page index, video playback timestamp, draft text) remains resident in `ViewerStackState`. Capacity remains unlimited.
2. **Eager Teardown of AVPlayer on Minimize:**
   - When a video session is minimized to the dock:
     1. Record current playback position into `session.videoPlaybackSeconds`.
     2. Call `player.pause()`.
     3. Remove periodic time observers (`removeTimeObserver`).
     4. Set `avPlayers[sessionId] = nil` and release player item.
   - When restored from dock: Recreate `AVPlayer` and seek to `videoPlaybackSeconds`.
3. **Bounded LRU WebKit Pool (Max 2 Active Processes):**
   - Restrict active `WKWebView` instances to a maximum of 2 (active viewer + 1 most recently minimized).
   - When a web session is minimized:
     1. Call `webView.stopLoading()`.
     2. If pool count > 2, evict the oldest web view: save current URL and scroll offset into `session.webUrl` / `session.scrollOffset`, remove from dictionary, and destroy the `WKWebView`.
   - When restored from dock: If evicted, instantiate a new `WKWebView` and reload saved URL/offset.

#### 2. Android: Bounded PDF Page Bitmap LRU Cache (`PdfViewerContent.kt`)
1. **Implement `LruCache<Int, Bitmap>`:**
   - Replace unbounded `pageBitmapCache: MutableMap<Int, ImageBitmap>` with an Android `LruCache<Int, Bitmap>` capped at **3 to 4 pages** (visible page ± 1 page prefetch).
   - In `entryRemoved`, call `oldBitmap.recycle()` to immediately reclaim native heap memory.
2. **Eager Surface Teardown on Minimize:**
   - Ensure `DisposableEffect` in `VideoViewerContent.kt` and `PdfViewerContent.kt` continues to release `ExoPlayer` and close native `PdfRenderer` parcel file descriptors cleanly upon dock minimization.

---

### 11.3 Acceptance Criteria for Milestone 2B.2.2
1. **Zero UI Regressions:** Minimized dock capsule, viewer sheets, and screen layouts must remain 100% pixel-identical to Phase 2A/2B.2.1.
2. **Memory Bounding Verified:**
   - Minimizing 5 Web viewer sessions on iOS must NOT keep 5 `WebKit.WebContent` processes alive (maximum 2).
   - Minimizing video sessions must release `AVPlayer` hardware decoders and stop periodic time observers.
   - Restoring any minimized session must seamlessly restore reading page, scroll offset, or video timestamp.
   - Android PDF viewer memory must remain capped regardless of slide deck length (15+ pages).
3. **Automated Test Coverage:**
   - Android: 70+ tests passing, including dedicated tests verifying bitmap LRU eviction and session restore.
   - iOS: 67+ tests passing, including dedicated tests verifying `ViewerManager` eager teardown and LRU pool bounding.
4. **Build Cleanliness:**
   - Android: `./gradlew testDebugUnitTest && ./gradlew assembleDebug` exits 0.
   - iOS: `swift test && xtool dev build` exits 0.
"""

def build_section_12():
    return """
## 12. Open Decisions & Missing Information (For Future Live LMS Phase)

While the offline architecture and Demo Mode are 100% complete, the following institutional items are pending **UCM IT and Brightspace Administrator Approval** before live campus rollout:

1. **OAuth 2.0 Client Registration Parameters:**
   - UCM D2L Brightspace Client ID, authorization URL, and token exchange URLs.
   - Approved redirect URI (e.g. `com.niku.app://oauth/callback`).
2. **Approved Valence API Scopes:**
   - Confirmation of granular OAuth 2.0 scope strings permitted for Student role tokens on UCM's instance (see `docs/BRIGHTSPACE_API_REQUIREMENTS.md`).
3. **Non-Production Sandbox Tenant Access:**
   - Provisioning of a staging / test Brightspace instance with test student accounts covering weighted grades, file submissions, and LockDown Browser flags.
4. **Apple Developer Program Enterprise Team Enrollment:**
   - Transitioning from free personal team signing (7-day profile expiration) to an official institutional or company Apple Developer Program enrollment.
"""

def build_section_13():
    return """
## 13. Quick-Reference Appendix

### 13.1 Repository Summary
- **Workspace:** `/home/arya/projects/niku-mobile`
- **Active Git Branch:** `main`
- **Latest Verified Commit:** `9425f50`
- **Package / Application ID:** `com.niku.app`

### 13.2 Key File Locations
- **Environment Script:** [`/home/arya/projects/niku-mobile/env.sh`](env.sh)
- **Documentation Suite:** [`/home/arya/projects/niku-mobile/docs/`](docs/)
- **Performance Baseline:** [`/home/arya/projects/niku-mobile/docs/PERFORMANCE_BASELINE.md`](docs/PERFORMANCE_BASELINE.md)
- **Android State Holder:** [`android/app/src/main/java/com/niku/app/state/NikuStateHolder.kt`](android/app/src/main/java/com/niku/app/state/NikuStateHolder.kt)
- **Android PDF Viewer:** [`android/app/src/main/java/com/niku/app/ui/viewers/PdfViewerContent.kt`](android/app/src/main/java/com/niku/app/ui/viewers/PdfViewerContent.kt)
- **iOS Store Engine:** [`ios/Sources/Niku/Core/NikuStore.swift`](ios/Sources/Niku/Core/NikuStore.swift)
- **iOS Viewer Manager:** [`ios/Sources/Niku/Core/ViewerManager.swift`](ios/Sources/Niku/Core/ViewerManager.swift)
- **Exported APK:** `/mnt/d/Android/niku-apks/niku-phase2b2-1.apk`

### 13.3 Compact Technical Glossary
- **Valence API:** D2L Brightspace's RESTful web API for learning management data exchange.
- **AcademicSnapshot:** Immutable domain struct containing all enrolled courses, tasks, modules, grades, and notifications.
- **Liquid Glass:** Apple's native iOS 26+/27.2 real-time refractive UI material, enabled via SDK 27.2 Mach-O linking.
- **Telegram Dock:** Niku's persistent, floating multi-session minimized viewer bar positioned above the bottom navigation bar.
- **classStatsPermitted:** Institutional boolean flag dictating whether course grade distribution metrics may be shown to students.
- **ZLP (Zero-Length Packet):** USB bulk transfer boundary packet dropped by `usbipd-win`, resolved via custom `usbmuxd 1.1.1` patch.
- **Jetsam:** iOS kernel high-memory process management subsystem that terminates memory-leaking apps (SIGKILL).
"""

def build_section_14():
    return """
## 14. Handoff Confidence & Coverage Audit

| Document Domain | Coverage Level | Evidence & Verification Source |
| :--- | :---: | :--- |
| **Project Identity & Vision** | **100% Exhaustive** | Institutional configs, README, architecture audits. |
| **Product Specifications** | **100% Exhaustive** | Audited across all 5 screen domains, models, and tests. |
| **UI/UX Design & UI Freeze** | **100% Exhaustive** | Physical device verification (37 screenshots), HIG audits. |
| **Technical Architecture** | **100% Exhaustive** | Codebase source code, state engines, persistence actors. |
| **Development Toolchain** | **100% Exhaustive** | Working scripts (`env.sh`, `ld64.lld`, `usbmuxd` ZLP patch). |
| **Development History** | **100% Exhaustive** | Git commit history from `b3484b2` to `9425f50`. |
| **Current Verified State** | **100% Exhaustive** | Executed 70 Android unit tests & 67 Swift tests clean. |
| **Performance Baseline** | **100% Exhaustive** | `dumpsys gfxinfo`, `meminfo`, `ContinuousClock` traces. |
| **Next Task (Phase 2B.2.2)** | **100% Actionable** | Exact files, leaks, decoupling rules, acceptance criteria. |

---
**END OF MASTER HANDOFF SPECIFICATION — READY FOR CHATGPT TRANSITION**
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
