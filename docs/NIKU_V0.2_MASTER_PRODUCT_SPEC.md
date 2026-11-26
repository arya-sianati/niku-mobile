# Niku v0.2 — Master Product Specification

**Status:** `v0.2.1` (Universal Search & Spotlight) completed, owner-approved, merged via PR #6, and tagged `v0.2.1-demo` (`8f28c2f`). `v0.2.2` (Advanced Reminders & Native Haptics Foundation) completed, owner-approved, merged via PR #7, and tagged `v0.2.2-demo` (`166a604`). `v0.2.3` (Home & Lock Screen Widgets) completed, Android widgets owner-approved, merged via PR #8, and tagged `v0.2.3-demo` (with iOS WidgetKit extension signing/App Intents metadata/physical deployment deferred pending paid Apple Developer provisioning). Milestones `v0.2.4`–`v0.2.6` are approved product scope (implementation not started).  
**Baseline:** `v0.1.0-demo` preserved at `ec5b5ae73becf23eb9e529014fb2ee9cece4833d` (tag `1cb22b7`); `v0.2.1-demo` (`8f28c2f`, PR #6), `v0.2.2-demo` (`166a604`, PR #7), and `v0.2.3-demo` (PR #8) merged into `main`.  
**Repository:** `arya-sianati/niku-mobile`  
**Target:** Native iOS and Android, UCM-first, offline Demo Mode.  
**Purpose:** Durable source of truth for six approved independent development milestones. Save this file as `docs/NIKU_V0.2_MASTER_PRODUCT_SPEC.md` in the repository.

## 1. Scope and development contract

| Milestone | Approved feature | Dependency / boundary |
|---|---|---|
| v0.2.1 | Universal Search & Spotlight | Existing academic data, routing, local PDF resources; cache lifecycle interface |
| v0.2.2 | Advanced Reminders | Shared completion/deadline rules; local notifications |
| v0.2.3 | Home and Lock Screen widgets | Reuse reminder/completion/date logic and read-only academic snapshots |
| v0.2.4 | Siri and system shortcuts | Reuse search, deep links, personal task creation and summary queries |
| v0.2.5 | Intelligent downloads and storage | Existing viewers/cache; search PDF index invalidation |
| v0.2.6 | Calendar integration | Device calendar adapters, direct provider adapters, import/export and permissions |

Implement one milestone at a time; use parallel platform agents within a milestone if useful, with a single integration/review owner. Each milestone gets a new branch from current main, a focused PR, automated tests, native builds and visual/runtime evidence where available. Do not merge without project-owner approval. Update existing README, master handoff generator/handoff and relevant documents when needed; avoid redundant documents. Keep the stable tag intact. Version milestone labels do not imply public releases.

### Non-goals and preserved constraints

- Deferred: study timer/focus mode, Live Activities/Android Live Updates, academic notes/annotation editor, Apple Watch/Wear OS, AI assistant, study buddy matching. No placeholder screens for these.
- Deferred technical debt: iOS Planner/Updates header redesign, six iOS-only viewer runtime tests, formal hardware performance profiling. Do not reopen merely as part of these milestones. Record genuine regressions if found.
- No live Brightspace login, requests, credentials, restricted data downloads, submissions, scraping or bypassing institutional controls until the owner explicitly confirms authorization. No new university-dependent integration work. Continue using clearly labeled synthetic Jordan Patel fixtures and the existing AcademicDataProvider boundary. Calendar accounts are a separate integration and require their own consent/registration.
- Preserve five main tabs (Home, Courses, Planner, Updates, Settings), existing visual baseline, native SwiftUI and Compose conventions, course category navigation, viewer dock, draft persistence, exam safeguards, and local/official completion distinction. Only approved feature-related UI may change. Android is a first-class platform, not a port afterthought.
- Maintain existing deployment targets and WSL2/xtool/Gradle tooling. Android baseline compileSdk 34/minSdk 24; any necessary SDK or dependency changes must be justified, reviewed, compatible and tested; never raise minSdk casually. Check current actual build config before coding. Use system APIs where practical; gracefully handle platform/version limitations rather than claiming unavailable parity.
- Shared contracts per platform (not necessarily shared source): stable route IDs, completion semantics, local time/calendar boundaries, academic snapshot updates and invalidation, settings persistence and migration. No duplicated sources of truth. Bounded async work, cancellation and no main-thread blocking. Keep drafts/personal data outside evictable resource storage. No telemetry or public academic indexing. Do not add cloud/AI/backend services merely for these features.
- Prefer native accessible controls, precise aligned spacing/margins, theme-aware colors, dynamic text, VoiceOver/TalkBack, reduced motion/transparency support, good safe-area behavior. Avoid duplicate headers, large custom chrome, excess navigation, and layout jumps. Explain compromises explicitly.
- Baseline reported: 106 Android tests (debug and release suites), 91 Linux Swift tests, both native app builds; owner manual physical-device testing found no significant issues. Six iOS-only tests remain unexecuted. App build alone does not establish iOS test-bundle compilation or execution. Report actual evidence, not guarantees.

## 2. v0.2.1 — Universal Search & Spotlight

### Entry and navigation

- Home AND Courses root pages: full search bar below the large page title at top; as user scrolls it disappears/transitions to a compact magnifying-glass icon in the top navigation area, aligned with the title's collapse. Restore full field when returning to top. One visible entry at a time; no layout jitter or title overlap. No search icon on the other three main tabs and no new tab.
- Both entries open the same native full-screen search experience, inspired by Apple Settings search. Keyboard focus on opening; clear/cancel/back behavior; native Android equivalent. Reuse existing routes and viewer; do not create parallel detail screens.
- When a result opens, back returns to the exact search session: query, filters, ranked results, scroll position. Preserve originating tab and navigation context; closing search returns to that page. Filters remembered within app session, reset to All on a fresh launch. Query/scroll restored on result back, not required to persist across process death.
- Before typing: recent searches, recently opened resources, clear search history. No suggested courses or upcoming-deadline panel. Store recent data locally; no recording private query text outside app. No long-press result actions in this version.

### Coverage and filter UX

- Search courses/codes, instructors, assignments, projects, exams and quizzes (metadata and authorized instructions only), course modules/content, document names, cached PDF text, assignment instructions, announcements, discussion titles/posts/replies, grades and feedback, personal tasks, calendar events, settings, archived courses. Future notes are not implemented or indexed until that feature exists.
- Only data actually present and authorized in the local provider/cache; no restricted question bodies, protected quiz contents, unauthorized grade statistics, remote crawling, or fabricated results. Include existing synthetic events; future imported events should use the same index interface once Calendar ships.
- Category filters only (`All`, `Courses`, `Activities`, `Content`, `Discussions`, `Updates`, `More`), where `Courses` searches course entities specifically. Present categories as a compact, horizontally scrollable native strip anchored immediately above the keyboard (glass segmented strip on iOS 26+ with native material fallback; Material 3 `FilterChip` strip on Android) that moves smoothly to the bottom safe area when the keyboard is dismissed without overlapping a minimized viewer bar. Individual user-facing multi-course selectors, Select All/Clear All course controls, Term filters, Completion-status filters, and Advanced filter menus are removed from the Search UI (internal engine capabilities may remain without exposing extra UI controls). Clean centered native empty states without mascots.

### Ranking and result presentation

- One relevance-ranked list, not category sections or a best-match carousel. Exact title/code first, partial title next, relevant unfinished activities, remaining current-term metadata, document-body matches, archived content lower by default. Deterministic tie-breaking and no duplicate entity rows. Respect explicit filters. Implement local case/diacritic normalization, course code normalization (`CS4300` / `CS 4300`), partial and typo-tolerant search, useful keyword matching, and basic deterministic natural-language rules (e.g. `assignments due tomorrow`, `overdue quizzes`). Use local timezone/day boundaries. No AI/semantic cloud search. Ranking is a starting policy to validate with fixtures, not a prescribed scoring formula.
- Discussion results are individual matching post/reply/thread results, deliberately ranked lower in general search, not an expandable discussion-results section. Each row shows the title, appropriate course/thread context, and a snippet around the matching phrase including words before and after; highlight match where feasible. Deduplicate repeated hits within the same entity; avoid a flood of near-identical results (bounded result batches, more via normal scrolling, not a collapsed category). Explicit Discussions filter gives normal relevance ordering. Tap opens corresponding thread/post location where the existing route supports it; preserve search on back.
- Rows include clear type, title and relevant course/date or matched text. Existing course colors where meaningful. Each type links to its existing canonical destination: course, activity, content resource/viewer, announcement, discussion, grades/feedback, planner event/task, settings page. If exact entity is no longer available, show a safe unavailable state rather than navigating incorrectly. Grade/feedback result text only within Niku, respecting access boundaries.

### PDF content search

- Index actual text of locally available PDFs, not only filenames or fake fixture metadata. A single row per PDF for a repeated phrase, with total occurrence count (not merely page count), matching excerpt, and matching page information. Tap opens exact matching page and highlights match where supported; previous/next match controls in existing viewer. Do not recreate viewer. Preserve ordinary viewing position and viewer lifecycle safeguards; use stable document/version/page anchors and validate file still exists.
- No OCR requirement, no forced downloading to satisfy a search. Image-only/password-protected or unsupported PDFs are filename searchable; show an honest limitation. PDF extraction is off-main-thread, bounded, incremental and cancellable. Remove text index on file eviction/access revocation/replacement while retaining authorized title metadata. Test deletion/replacement/version and duplicate occurrence counts. v0.2.5 connects automatic cache events later; v0.2.1 must support the current cache/sample files without depending on that future phase.
- iOS: PDFKit document search/selections are suitable; validate native app route/return behavior. Android: baseline PdfRenderer does not provide native text search on older OS versions; page text/search methods added API 35. Evaluate a maintained, license-compatible, local text extraction/search approach covering existing supported Android versions, page coordinates/overlay with correct transforms, and memory limits. Do not claim native API 35 support on API 34. If a safe compatible highlight implementation cannot be delivered, report exact unsupported device/version and propose a narrow fallback for approval; do not silently drop core requirement or raise minSdk. No unverified library adoption.

### Index and Spotlight

- A local, provider-independent search engine/index per platform; app-wide index updated incrementally when academic state/cache changes. Stable identifiers, deduplication, cancellation of stale queries, asynchronous index rebuild, bounded memory/work, avoid unnecessary full reindex on every keystroke. Local persistent recent history/settings; session search state. Prefer straightforward measured approach over premature infrastructure. No network requests.
- iOS Core Spotlight private on-device index enabled by default, Settings toggle to disable and remove all Niku entries; reenable rebuilds. Limit OS-visible information to non-sensitive titles/course names (including safe sample labeling in demo). Do not expose grades, feedback, discussion bodies, private notes, personal events, protected materials, or PDF excerpts through OS-wide search; conservative allowlist of non-sensitive titles. Never mark public indexing eligible. Validate deep-link IDs and authorization; remove stale entries on revocation/deletion/disable. Avoid publishing actual student data externally.
- Android: equivalent in-app search is mandatory. Use supported private/local platform search integrations where genuinely available and appropriate (e.g. AppSearch for local indexing, system entry points if supported); do not claim all launchers expose universal content search. Document actual device capability. Provide opt-out for external indexing where implemented.

### Acceptance

- UI top/scrolled on both Home and Courses, light/dark, no header overlap; full-screen search and correct keyboard/back behavior. All categories and filters, multiple courses, archived, zero results, recent clearing, typo/course codes/date queries, deterministic ranks and discussion snippets, navigation/back restoration; actual PDF text/occurrence count/page highlight/next previous; index invalidation; Spotlight on/off and route validation; Android compatibility evidence. No long-press actions or unrelated UI changes. Use synthetic fixture tests and real native UI evidence where available.

## 3. v0.2.2 — Advanced Reminders

**Status:** Implemented, owner-approved, and merged into `main` via PR #7 (`v0.2.2-demo`). Actual OS limitations: iOS enforces a 60-request pending notification cap with a bounded 14-day morning summary horizon; Android `AlarmManager.setAndAllowWhileIdle` is subject to Doze and OEM battery restrictions; unread app icon badge support varies on Android launchers; no remote push or live Brightspace polling is enabled until UCM IT authorization.

Extend existing reminder engine/settings; do not rebuild unnecessarily. Local scheduling only in demo; incoming live announcements/grades/deadline changes need future authorized data. No push service or polling Brightspace.

### Behavior and defaults

- Four notification types: morning academic summary, grouped deadline reminders, important activity reminders (exams/projects), academic updates (demo/local; live incoming later). Suppress academic task reminders if manually completed in Niku OR official completion/submission in latest available snapshot. Do not change official submission status when manually marked complete. Cancel/reschedule on completion, reversal, deadline/timezone changes or settings changes. Cannot guarantee fresh remote completion when offline or cancellation after OS already delivered.
- Morning summary at 8 AM default, customizable. Include unfinished items (today/overdue/upcoming week); suppress if nothing unfinished needs attention. Avoid redundant reminders, no repeated overdue nags during day. Group reminders with identical due time into one notification; show count and concise activity/course list, route to matching task(s).
- Default schedules (relative to due time; morning digest independent): regular assignments and discussions 2 hours before; quizzes 24h and 2h; exams and projects 7d, 24h, 2h; personal tasks user-selected; overdue morning only; optional class reminders off by default. All timing defaults customizable by type, specific activity overrides, per-course mute. If an offset is already past, skip rather than send retroactive floods.
- Quiet hours default 10 PM–7 AM, customizable; move affected reminder earlier to valid time where possible, never after deadline; handle overnight ranges/DST. Deduplicate coincident schedules. Native OS delivery limitations and permission denial must be respected. Snooze choices 15/30/60 minutes only if before deadline, respecting quiet hours. View activity, snooze, dismiss; no direct completion or submission from notifications.
- Grades/feedback and announcement notifications enabled with importance controls; hide actual grades/private details on Lock Screen by default; system sounds; app icon badge represents unread academic updates (platform support varies). Existing Updates tab remains history for academic updates; do not create a duplicate notification feed.

### Settings UI

Dedicated native Notifications & Reminders subpage: master toggle; daily summary enable/time; deadline reminder enable; expandable per-type subpages with add/remove/edit offsets and visible summary; grouped reminders toggle; individual activity override entry; academic updates (grades/feedback, announcements, course content, importance); per-course preferences/mute; quiet hours time picker; privacy; OS permission status/link to settings; preserve useful schedule preview. Disabled master disables dependent actions. Preserve existing preferences via migration and avoid overwhelming root Settings. Equivalent functionality iOS and Android, not identical system styles.

Acceptance: fake-clock tests for completion, quiet hours, DST, past deadlines, equal due grouping, duplicates, changes, snooze, muted courses and permissions; real local notifications where possible. Preserve baseline task/planner behavior. No promise of exact delivery under OS restrictions.

### Native Haptics Foundation & Future Candidates

- **Implemented Foundation (`v0.2.2`):** Semantic haptic events (`Selection`, `Light interaction`, `Success`, `Warning`, `Error`) implemented via `HapticManager.swift` (`UIKitHapticDriver` on iOS, `NoOpHapticDriver` on Linux) and `HapticManager.kt` on Android, gated by a persistent **Haptic Feedback** toggle in Settings (`hapticsEnabled`, default `true`).
- **Future Integration Candidates (deferred without modifying unrelated existing screens in `v0.2.2`):** Task completion toggle feedback, pull-to-refresh threshold feedback, search filter selection, calendar day selection, and viewer gesture snap.

## 4. v0.2.3 — Home & Lock Screen Widgets

**Status:** Merged into `main` via PR #8 (`9a6993a`, tagged `v0.2.3-demo`), Android widgets owner-approved (`148` Linux `swift test` cases / `168` Android unit tests passing; runtime-verified on `Niku_Pixel8_API34` with Home Screen placement, `WidgetConfigureActivity` reconfiguration via `⚙`, and collection row navigation). iOS WidgetKit signing, provisioning, App Intents metadata, and physical `.appex` deployment are **deferred** pending a paid Apple Developer account / Xcode signing.
- **6-Stage iOS WidgetKit Extension Build-Readiness (`xtool.widget-enabled.yml` + `NikuWidget-Info.plist` + `Entitlements/`):**
  1. **Source implementation (Complete):** `ios/Sources/Niku/Core/Widgets/` (`WidgetSnapshot`, `WidgetProjection`, `WidgetSnapshotStore`), `ios/Sources/NikuWidget/` (`NikuWidgetBundle`, `WidgetIntents`, `#if canImport(WidgetKit) && canImport(SwiftUI) && os(iOS)`), `CFBundleURLTypes` (`niku://`) in `ios/Info.plist`, `ios/xtool.widget-enabled.yml`, `ios/NikuWidget-Info.plist`, and `ios/Entitlements/`.
  2. **Native extension compilation (Verified):** `arm64-apple-ios` compilation verified (`38.25s`).
  3. **Extension embedding (Verified):** Embedded in `PlugIns/NikuWidget.appex` (`xtool 1.24.0` `stub.c` / no `Metadata.appintents`).
  4. **Signing/provisioning (Blocked):** Blocked by `xtool 1.24.0` `LoadCommands` entitlement error + `23M99R2PN2` (`Xcode Free Provisioning Program (iOS)`) lacking `com.apple.security.application-groups`.
  5. **Physical installation (Blocked for `.appex`):** `.appex` installation blocked without paid Apple Developer signing; `ios/xtool.yml` keeps `product: Niku` so `com.niku.app` free-provisioning deployment remains preserved.
  6. **Gallery availability (Blocked for `.appex`):** Awaits paid Apple Developer account and App Group provisioning.
- **Reliability & Parity Fixes (`v0.2.3`):** Android mutable `PendingIntent` template for collection rows, `Completed Today` local-day timestamp accuracy (`manualCompletedAt` / `submittedAt` with no invented legacy dates), `Next Deadline` `+N more` Small/Medium parity, and boundary/midnight/timezone widget refresh.
- **Android API 24–34 Capability:** All 5 `AppWidgetProvider` widgets (`DailySummary`, `NextDeadline`, `UpcomingDeadlines`, `IndividualCourse`, `Updates`) and `WidgetConfigureActivity` (`reconfigurable`) are implemented under `compileSdk 34`, `minSdk 24`, `targetSdk 34` with `widgetCategory="home_screen"` (zero new dependencies). Standard AOSP / Pixel Launcher on API 24–34 does not expose third-party phone Lock Screen widgets.

Read-only informational widgets; no completion actions, calendar widget, in-app widget gallery, study/notes/timer features. Multiple instances configurable via system widget editor. Default all courses, select individual course where relevant (individual course widget requires a course; optional scope on other types). Tapping opens exact relevant destination; small widgets may have one destination per OS rules. Completed tasks hidden by default in deadline lists, optionally show; Daily Summary includes completed count.

| Widget | Required content | Small | Medium | Large |
|---|---|:---:|:---:|:---:|
| Daily summary | Overdue, Due Today, Due This Week, Completed Today counts | Yes | Yes | No |
| Next deadline | One nearest unfinished activity + count of additional activities with exact same due timestamp (`+2 more`), course and due time/countdown | Yes | Yes | No |
| Upcoming deadlines | Ordered upcoming activities, course and due date/time | Yes | Yes | Yes |
| Individual course | Selected course, published overall grade if available/privacy allows, upcoming course deadlines | Yes | Yes | Yes |
| Updates | Unread count and recent academic updates | Yes | Yes | Yes |

- Urgent deadlines countdown, later normal date/time (system refresh-aware; don't promise continuous refresh). All caught up/empty/no grade/no courses states. Use existing shared completion and time logic. Course colors and native appearance/tinted widgets where supported. No synthetic data presented as actual. Widget surface data minimization, especially grades/private details.
- iOS Lock Screen circular/rectangular/inline where suitable: due-today count, next deadline, unread count, next agenda item (not a calendar widget). Hide sensitive details on locked screens by default. Android native widgets and supported Lock Screen hosts; do not promise unsupported launchers/lockscreen behavior. Equivalent responsive size classes, not hardcoded iPhone dimensions.
- iOS WidgetKit extension/shared App Group snapshot requires valid signing/entitlements and actual extension embedding. Investigate existing xtool pipeline; if unsupported, report blocker, don't claim successful install from main app build. Android app widgets via appropriate supported framework. Use minimal sanitized snapshots and stable routing; refresh on data changes within system budget, timezone/date transitions; no continuous background polling. See official WidgetKit refresh docs.

Acceptance: real widget gallery/install where available, all five types/sizes/configs, theme/privacy, tap routes, grouping count, empty states, snapshot updates, lockscreen host availability. Build and verify extension separately where possible.

## 5. v0.2.4 — Siri & System Shortcuts

No independent voice assistant. Use native App Intents/Shortcuts/Siri and Android native app shortcuts/voice integrations where supported. Reuse approved search, planning, summary and navigation contracts.

- Commands/actions: due today; due tomorrow; next deadline; overdue assignments; open course by name/code; search Niku; add personal task with confirmation; unread update count. Respect completion rules and current local data. Show disambiguation for similar course names; no hallucinated response or background data access beyond permissions.
- Apple Shortcuts integration; Control Center controls for Search Niku and Add Personal Task where supported; app-icon long-press shortcuts Search, Planner, Updates, New Task. Android corresponding pinned/static/dynamic shortcuts and supported assistant integrations; no promise of identical voice capabilities across assistants/launchers.
- No grade voice query, completion by voice, automated assignment submission or protected quiz actions. Personal task creation uses existing validation/defaults and confirmation. Lock-screen privacy and system authentication requirements respected. Settings option to disable integrations; remove dynamic entries as supported and clearly distinguish OS-managed controls. Offline where platform supports it; no backend/AI required.

Acceptance: command intent tests, deep link cold/warm launch, creation confirmation/cancel, permission/lockscreen, feature disable, unsupported device fallback. No Live Activities or timer.

## 6. v0.2.5 — Intelligent Downloads & Storage

Telegram-style seamless resource cache, replacing manual download workflows. No download button, download-all, module/course bulk action, or standalone progress notifications. Resource opens normally; cache hit loads locally, miss retrieves on demand when authorized provider eventually supports it. Automatically cache eligible resources under size/network rules; invisible routine process, minimal loading/error/retry indicator only when necessary. Large videos stream when supported; no forced whole-file wait. No background LMS fetch now: local sample fixtures and injected fake transport only.

### Data & Storage settings

- Dedicated native settings page: storage totals/chart by Documents/Videos/Images/Other, per-course usage and clear controls, cache management; no main tab. Automatic downloads separate Wi-Fi and mobile data switches and per-type maximum file size. Default mobile auto-download disabled; Wi-Fi enabled with configurable conservative limits. Proposed starting examples from design: Wi-Fi documents 20 MB/videos 100 MB/images & other 10 MB; mobile documents 5 MB/videos 20 MB/images & other 5 MB if enabled. These precise per-type numbers were illustrative, not independently fixed by owner; choose and document sensible defaults without changing approved behavior. Zero means off. Allow changing limit, show units and difference between automatic and explicit open.
- Max cache default 5 GB, customizable including Unlimited subject to device disk headroom. LRU means evict least recently accessed first when space needed; not frequency count. No age-based eviction below limit. Protect active/minimized sessions, in-flight operations and any other necessary references; if no safe candidates, skip automatic caching or safely stream/fail with recoverable state. Do not delete student drafts, tasks, settings or academic metadata. Keep media cache separate from persistent student data. User can clear per course or all cached resources with appropriate confirmation. Clearing cache must preserve active safety and report protected bytes if necessary.
- Use app-private storage; deduplicate by trustworthy identity/version/hash as appropriate; atomic completed files, partial-file cleanup/resume where possible, integrity/size checks. Account/institution/course isolation; cache metadata actual bytes, access timestamps, resource IDs/versions and index invalidation. Never trust unknown size for automatic download without an enforced byte cap; respect network changes, metered data, disk headroom, cancellation. Background work subject to platform constraints.
- Refresh stale cached files when newer version available; keep old valid copy until successful replacement, unless access revoked. No automatic prefetch of archived course resources, on-demand only. Delete media and text index on course access revocation/account disconnect when known, safe handling of active viewers; no network needed to enforce known revocation. Remove PDF full-text search entries on eviction, preserve authorized title/metadata. Do not read restricted resources or bypass DRM/quiz restrictions.
- Future authorized download/stream provider plug-in only after permission; actual live refresh/metadata authorization not implemented now. Existing external viewer behavior not a loophole for LMS access.

Acceptance: local fixtures/mock transfer and network type, thresholds/boundaries, unknown sizes, mobile/Wi-Fi switches, duplicate/version behavior, cancellation, active files protected, deterministic LRU, storage limit, course clear, index invalidation, viewer offline/reopen, no manual download UI. Native UI and builds both platforms.

## 7. v0.2.6 — Calendar Integration

Optional separate Calendar Settings page within existing Settings; use existing Planner External Events section. Academic data stays authoritative; changing an external event must never change an official academic deadline. Import personal events and export academic events; opt-in, independent of Brightspace authorization. No cloud developer relay by default.

### Connection methods

- Device calendars (EventKit iOS, Calendar Provider Android), including configured iCloud/Google/Outlook calendars where available. Multiple selectable calendars.
- Direct Google Calendar accounts and Microsoft Outlook personal/work/school accounts on BOTH platforms, even when not configured at device level. Multiple accounts; direct connections require provider app registration/client IDs, approved native OAuth flow (PKCE where supported), least-privilege read/write scopes, secure token storage and revocation handling. Do not embed secrets or request passwords. No real account login until separately registered and explicitly consented. If provider or school policy blocks third-party app, surface honest limitation. Direct iCloud account API is not required (device integration). Read-only ICS URL subscriptions and ICS file import/export; validate/sanitize file/URL input; no background requests without consent.
- Use provider adapters (device, Google, Outlook, ICS), consistent event IDs/account and calendar IDs, source attribution, read/write capability matrix, sync state/error/last sync time, local cache. Mock providers for demo. Distinguish granted OS/provider permissions from in-app enable/visibility controls; read-only and write access independently requested where supported. For EventKit, OS may grant broader access than app chooses to use; don't misrepresent scopes. User-selected destination and explicit opt-in export; never write to arbitrary external calendars.

### Settings and behavior

- Calendar Settings: Connected Accounts (device, Google, Outlook, subscription, Add Calendar Account), connection/status/last sync, per-account settings, reconnect/disconnect, access management, Import Events/Export Academic Events, Sync Now, visible calendars, event categories, calendar colors, week display, time zone, privacy/permissions, disconnect all with confirmation. Keep existing week/agenda preferences. Native platform design, not one endless form.
- Per account: read/import, export/manage Niku events, automatic synchronization toggle, selectable calendars, granted access status; connection/reconnect/disconnect. Import now/auto import, export now/auto export, ICS import/export, subscriptions, account/course/activity selection. Imported events appear in existing External Events with source and appropriate colors. Create external events via native editor or supported provider adapter; explicit consent, opening/editing imported event in native editor where available or safe provider UI. Never rewrite imported events without user action.
- Export default dedicated `Niku Academic` calendar on selected writable destination (user chooses). Allow assignments, discussions, quizzes, exams, projects; optional personal tasks off by default; select courses. Zero-duration deadline marker where supported, accurate time zone/all-day semantics. Remove exported deadline when completed by default; update changed deadlines; avoid duplicate alerts from exported events. Only manage records explicitly created by Niku, identified via stable provenance; never delete unrelated external events. Disconnect optionally remove Niku-created events with permission/confirmation; clear cached data and revoke/disconnect credentials. Show conflicts normally; no automatic rescheduling.
- Avoid duplicate import when same account/event appears via device + direct provider; use provider event IDs/UIDs and conservative mapping; deduplicate own exports from Planner import, avoid duplicate recurring occurrences; do not merge distinct events on title alone. Handle recurrence, all-day, timezones/DST, deleted events, sync token invalidation, partial failures, stale cache, rate limits, and permission revocation. No strict guarantee of background delivery. Search integration uses allowed locally cached calendar events inside Niku, not OS Spotlight private events.
- Never export grade/feedback/private content; clear sample data labeling and explicit demo export consent. Local/private storage; no unnecessary broad scopes or account data. Direct calendar OAuth requires separate external setup and may be independently blocked; use test adapters while preserving real native device/ICS functionality if available. No invented provider approval.

Acceptance: multiple providers/accounts/calendar selections, read-only/denied/revoked access, import/export dry-run + explicit confirmation, updates/deletion of Niku-created events only, duplicates/device-direct/recurrence/time zones, no official deadline mutation, disconnection cleanup, search refresh and planner display. Separate report of actual provider registrations/consent and mock vs real tests.

## 8. Evidence and handoff standard

Every PR report: base/head SHAs, exact changes/changed files, test commands and actual counts (Android baseline 106, Swift Linux baseline 91; counts may increase), both native builds, actual UI screenshots and platform/device/OS, what was not run, new known limitations, privacy/permissions and no unauthorized LMS calls, feature acceptance checklist, status open awaiting review. Use `source env.sh` and existing scripts/docs; do not claim screenshots or physical tests absent evidence. Keep unrelated stashes untouched. No automatic merge; no next milestone until owner review. If a dependency/OS entitlement/SDK limitation blocks a requirement, complete unaffected work, report gap and proposed options for owner review.

### References for implementation verification (official platform docs)

- Apple Core Spotlight private indexes: https://developer.apple.com/documentation/corespotlight/adding-your-app-s-content-to-spotlight-indexes
- Apple PDFKit search: https://developer.apple.com/documentation/pdfkit/search-operations
- Android PdfRenderer.Page API / API-level details: https://developer.android.com/reference/android/graphics/pdf/PdfRenderer.Page
- Apple WidgetKit refresh budgets: https://developer.apple.com/documentation/widgetkit/keeping-a-widget-up-to-date

These references establish platform capabilities, not proof of Niku implementation. Verify remaining platform-specific APIs and permissions at implementation time against official documentation and actual toolchain.
