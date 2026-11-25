# Niku — UCM Brightspace API & Integration Requirements

Technical brief for **University of Central Missouri (UCM)** IT, Identity Management, and D2L Brightspace administrators detailing Niku's offline demo isolation, target Brightspace integration boundary, non-native web/proctoring guardrails, and exact authorization items required before live campus deployment.

> [!NOTE]
> **Brightspace Integration Technical Specification Suite:**
> * **API Coverage & Endpoint Matrix:** [BRIGHTSPACE_API_COVERAGE.md](BRIGHTSPACE_API_COVERAGE.md) — Comprehensive audit of all 23 feature domains, Valence endpoints, scopes, permissions, and fallbacks.
> * **Sync, SWR & Cache Strategy:** [BRIGHTSPACE_SYNC_STRATEGY.md](BRIGHTSPACE_SYNC_STRATEGY.md) — Multi-tier cache lifecycle, stale-while-revalidate, deadline propagation, and rate limit backoff.
> * **Quiz Authentication & Proctoring:** [BRIGHTSPACE_QUIZ_AUTH_RESEARCH.md](BRIGHTSPACE_QUIZ_AUTH_RESEARCH.md) — OAuth vs web session separation, SSO cookie persistence, Respondus LockDown Browser guardrails, and UCM administrator onboarding checklist.

---

## 1. Architecture Separation: Demo Mode vs. Future Live Brightspace

Niku (`ios/` in Swift 6 / SwiftUI and `android/` in Kotlin / Jetpack Compose) is architected so **all presentation, persistence, and planner logic run against an abstract repository interface**, completely decoupled from live LMS networking:

| Component | iOS (`ios/Sources/Niku/Core/`) | Android (`android/app/src/main/java/com/niku/app/`) | Role |
| :--- | :--- | :--- | :--- |
| **Provider Contract** | `protocol AcademicDataProvider: Sendable` (`AcademicDataProvider.swift`) | `interface AcademicDataProvider` (`data/AcademicDataProvider.kt`) | Single data-loading boundary returning `AcademicSnapshot` |
| **Institution Config** | `InstitutionConfig.ucmDefault` (`InstitutionConfig.swift`) | `InstitutionConfig.UCM` (`model/InstitutionConfig.kt`) | Centralized UCM identity, LMS label (`Brightspace`), and `isDemoMode` / status flags |
| **Current Demo Source** | `DemoAcademicRepository` | `DemoAcademicRepository` | Supplies static/synthetic sample courses, tasks, modules, grades, and notifications |
| **Local User State** | `ApplicationSupportPersistenceBackend` (`Application Support/Niku/niku_persisted_state_v1.json`) | `SharedPreferencesPersistenceStore` (`PersistedStateCodec`) | Persists personal tasks, drafts, preferences, read states, and local checkmarks on device |

### Zero Unauthenticated Brightspace Calls in Demo Builds

* Neither app currently connects to UCM's Brightspace tenant, campus SSO, or any backend server (`isDemoMode = true`, displayed in-app as **Demo / Sample Data** / *"Demo Mode — Official Brightspace API Authorization Pending"*).
* No credential prompts, WebView credential scraping, or background LMS polling exist in the demo codebase.
* Android's sole manifest permission (`<uses-permission android:name="android.permission.INTERNET" />` in `android/app/src/main/AndroidManifest.xml`) is strictly scoped to user-initiated navigation inside the in-app web viewer (`WebViewerContent`).

Integrating UCM Brightspace requires adding one authenticated `AcademicDataProvider` implementation plus an OAuth 2.0 session manager and switching `InstitutionConfig` from Demo Mode to UCM's approved tenant endpoints—without rewriting UI screens.

---

## 2. Target D2L Brightspace / Valence Operations vs. Web-Fallback Boundaries

### A. Candidate Native API Operations (Subject to UCM Scope Approval)

When UCM authorization is granted, Niku's data model (`AcademicModels.swift` / `AcademicModels.kt`) maps directly to student-scoped Brightspace / Valence API capabilities:

| App Surface | Data / Action Needed | Notes |
| :--- | :--- | :--- |
| **Profile & Terms** | Authenticated user (`whoami`), active/archived course enrollments, course metadata | Populates Home shortcuts and Courses term filter (`Fall` / archived prior terms) |
| **Course Overview** | Course announcements (`News`), instructor info, syllabus/course metadata | Displayed in Course Overview and Announcements modal/sheet |
| **Course Content** | Table of contents (modules, submodules, topics), topic file downloads/links, topic completion state | Drives hierarchical drill-down and PDF/Video/Document/Web native viewers |
| **Activities & Task Detail** | Assignments (Dropbox folders, due dates, rubrics, attachments, student submissions) and Discussion forums/topics/posts/replies | Supports reading rubrics/attachments, submitting assignments (replacing simulated submit), and posting discussion replies |
| **Grades & Analyze** | Student grade values, weighted categories, feedback comments, and optional class statistics | See strict class-statistics visibility rule in Section 2C below |
| **Updates Feed** | Brightspace announcements, grade release alerts, due-soon items, content update events | Supports Niku's `contentKey` deduplication and cross-tab unread badge |
| **Adaptive Course Tools** | Course Groups, Checklists, Awards, Classlist (People), and Surveys (only where enabled in a given course) | Enables course-specific **More** menus without hardcoding unused tabs |

### B. Features Intentionally Remaining on Brightspace Web / Proctored Desktop

Niku explicitly avoids reimplementing high-risk or proctored assessment workflows natively:

1. **Interactive Quizzes & Exams:**
   * Niku displays quiz deadlines, time limits, attempt limits, and grade outcomes in Planner and Task Detail.
   * In offline **Demo Mode**, taking or resuming an interactive quiz uses the dockable in-app web viewer (`NativeWebViewer` / `WebViewerContent`), protected by an active-session close warning (`hasActiveQuizOrForm = true`) plus an external browser launch option (`CustomTabsIntent` on Android). In the proposed **live UCM integration**, authenticated quiz execution delegates to OS-managed browser sessions (`SFSafariViewController` / Chrome Custom Tabs) to preserve campus SSO cookies and hardware MFA (see [BRIGHTSPACE_QUIZ_AUTH_RESEARCH.md](BRIGHTSPACE_QUIZ_AUTH_RESEARCH.md)).
2. **Respondus LockDown Browser Exams (`requiresLockDownBrowser = true`):**
   * Assessments flagged with LockDown Browser requirements cannot be launched or bypassed inside Niku's mobile viewers.
   * Niku renders deadline/preparation metadata alongside an explicit restriction notice instructing the student to complete the exam in the authorized Respondus LockDown Browser desktop/campus environment.
3. **External LTI Tools & Specialized Course Integrations:**
   * External publisher homework, labs, and campus links route via browser/web handoff rather than bespoke native UI.

### C. Instructor-Restricted Class Statistics Policy (`classStatsPermitted`)

* Course and item grade comparisons (`ClassStatistics` / `GradeClassStats`) render **only** when Brightspace reports that the instructor permits students to view class statistics (`classStatsPermitted = true`).
* When restricted (`classStatsPermitted = false`, demonstrated uniformly in **`MATH 3010`** — plus archived **Spring 2026** course **`MATH 2410`** — across both iOS and Android, while **`ENGL 2100`**, `CS 4120`, `CS 4300`, and archived **Spring 2026** course **`CS 3500`** have `classStatsPermitted = true`), Niku keeps the `Analyze` section collapsed by default on both platforms, hides class average/median/distribution charts, and surfaces an explicit restriction message (*e.g., instructor-hidden class statistics*) rather than estimating or exposing hidden distribution metrics.

---

## 3. UCM IT & Brightspace Investigation / Authorization Items

Before provisioning a live `BrightspaceDataProvider`, UCM IT and the LMS team should review and confirm the following items (exact endpoints, scope strings, and limits must be verified against UCM's active D2L Brightspace release):

### 1. OAuth 2.0 App Registration (Mobile Public Client)

* **Client Type & Flow:** Register Niku as a native/public OAuth 2.0 application using **Authorization Code Flow with PKCE** (no embedded static client secret in mobile binaries).
* **Identifiers & Redirect URIs:**
  * Confirm UCM's D2L **Client ID**, Brightspace tenant domain, OAuth authorization URL, and token exchange/refresh URLs.
  * Approve redirect URI(s) matching Niku's package/bundle identifiers (`com.niku.app` in `ios/xtool.yml` and `android/app/build.gradle.kts`, e.g., custom scheme `com.niku.app://oauth/callback` or Universal/App Links such as `https://niku.ucmo.edu/auth/callback` subject to UCM IT standards).
* **SSO & Refresh Lifecycle:** Confirm how campus Identity Provider SSO integrates with D2L OAuth 2.0 using OS-native browser sessions (`ASWebAuthenticationSession` on iOS, Chrome Custom Tabs on Android), refresh-token TTL, and forced sign-out/revocation rules.

### 2. D2L Brightspace / Valence API Scopes & Permissions

Confirm exact OAuth 2.0 scope names (`<tool>:<resource>:<access>`) permitted for **Student** role tokens on UCM's Brightspace instance across:

* **Core Identity & Enrollments** (user profile, enrolled org units, academic terms/semesters, pinned courses)
* **Announcements / News & Notifications / Activity Feed** (read announcements, updates, optional read-state sync)
* **Content & Content Completion** (read module/submodule hierarchy, fetch topic metadata & authorized file URLs, read/update student topic completion)
* **Assignments / Dropbox** (read assignment folders, rubrics, attachments, submission history; upload draft/submitted files)
* **Discussions** (read forums/topics/threads; post student replies)
* **Grades & Class Statistics** (read student grade objects, category weights, feedback; read class stats strictly gated by course visibility settings)
* **Supplementary Course Tools** (read student-visible Groups, Checklists + item checkoffs, Awards, Classlist/People if permitted by campus privacy policy, Surveys)

### 3. Sandbox & Test Student / Course Access

* Provision access to a non-production **UCM Brightspace sandbox/test tenant** before production approval.
* Provide dedicated **test student** and **test instructor** accounts with sample courses covering: weighted vs unweighted grades, class statistics enabled vs instructor-hidden, multi-level submodules, file submission assignments, discussions, standard web quizzes, and a Respondus LockDown Browser exam flag.

### 4. API Rate Limits & Sync Constraints

* Document UCM / D2L per-user and per-client API rate limits, burst thresholds, and concurrency expectations.
* Confirm HTTP caching / conditional request behavior (`ETag` / timestamp filtering) and establish acceptable foreground-refresh intervals so Niku never generates automated background polling load against Brightspace.

### 5. FERPA, Student Data Governance & Token Storage Policy

* **Data Minimization & Zero Intermediary Server:** Confirm architectural review under FERPA showing student records travel directly between UCM Brightspace and the authenticated student's personal device—no third-party proxy servers or analytics/crash-telemetry collection of academic records.
* **Token Storage Standards:** Require OAuth access and refresh tokens to reside strictly in hardware-backed OS credential stores (**iOS Keychain** with device-only protection; **Android Keystore-backed encrypted storage**), never in plain JSON preferences or logs.
* **Device Cache & Sign-Out Cleanup:** Define maximum offline cache retention (and confirm sign-out / token revocation wipes both credentials and cached academic files/JSON snapshots in addition to user-triggered **Settings -> Clear Cache**).
