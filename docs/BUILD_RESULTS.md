# Niku — Build & Verification Results

This document tracks verified build outputs, automated test runs, QA resolution status, and physical device testing across **Project Niku** (`iOS` via SwiftPM/`xtool` and `Android` via Gradle).

---

## 1. Current Milestone (`v0.2.5` — Intelligent Downloads & Storage on `feature/v0.2.5-intelligent-storage`, QA Verified / Pending Owner Review)

- **Branch & Base:** `feature/v0.2.5-intelligent-storage` branched from `main` (`v0.2.4-demo`). Implementation + comprehensive QA, security/concurrency hardening (`Findings A–D`), and Android runtime verification complete; **pending owner review** (PR #10).
- **Toolchain & Scope:** Preserves Android `compileSdk 34`, `minSdk 24`, `targetSdk 34`, Gradle `8.9`, AGP `8.5.2`, Kotlin `2.0.21` (zero new Gradle dependencies), and SwiftPM `swift-tools-version: 6.0` / `xtool` targeting `iPhoneOS27.2.sdk` (`ios/xtool.yml` and `ios/xtool.widget-enabled.yml` preserved). Zero live Brightspace API calls; local sample fixtures & injectable mock transports (`ResourceTransport` / `NetworkMonitor` / `DiskSpaceProvider`), true LRU eviction by `lastAccessedAt`, active/minimized/in-flight protection, monotonic revocation generations, path-traversal guards, PDF full-text index invalidation/reindexing, `Data & Storage` Settings subpage, and subtle native haptics. No download buttons, download-all, bulk downloads, Downloads tab, or routine download notifications.

### Automated Verification Commands & Results (`source env.sh`)

| Platform / Check | Command | Exit | Elapsed / Notes | Verified Output |
| :--- | :--- | :---: | :--- | :--- |
| **iOS Linux Swift Tests** | `source env.sh && cd ios && swift test` | `0` | `5.013s` (`x86_64-unknown-linux-gnu`, `0` failures) | **187 tests in 20 suites passed** (`163` baseline + `24` deterministic `v0.2.5` cases in `IntelligentStorageTests.swift`). Excludes `6` `#if os(iOS)` `ViewerManager` tests and `#if os(iOS)` platform adapters |
| **iOS Mach-O App Build** | `source env.sh && cd ios && xtool dev build` | `0` | **Build complete! (24.42 secs)** (`0` errors) | `ios/xtool/Niku.app` (`Niku` arm64 executable) |
| **Android Unit Tests & Debug APK** | `source env.sh && cd android && ./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug --console=plain` | `0` | `BUILD SUCCESSFUL in 19s` (`0` failures/errors/skipped) | `testDebugUnitTest`: **207 tests in 16 suites passed, 0 failures, 0 errors, 0 skipped**; `testReleaseUnitTest`: **207 tests in 16 suites passed, 0 failures, 0 errors, 0 skipped** (`183` baseline + `24` `IntelligentResourceCacheTest` cases)<br>APK: `android/app/build/outputs/apk/debug/app-debug.apk` (**33M**) |
| **Android Emulator Runtime QA (`Niku_Pixel8_API34`)** | `adb` + `dumpsys` + `uiautomator` | `0` | Cold `2686 ms`, Hot `167 ms`, 5-cycle stress `0` leaks, `0` fatal `logcat` errors | Verified `Data & Storage` (`449 KB` / `75 KB` protected during Clear All Cache), 5 tabs, Dark Mode, `1.3x` font scale, Home Screen widgets (`3` active), and all `4` static Pixel Launcher shortcuts (`docs/QA_V0.2.5_REPORT.md`) |

### Remaining Limitations (`v0.2.5`)

1. **Local Fixtures & Injectable Mock Transports Only:** No live Brightspace downloads or background LMS fetch are executed until UCM IT Brightspace OAuth 2.0 / Valence API authorization is approved.
2. **Physical iOS Device Runtime Review Deferred:** Automated contract tests, native `xtool dev build`, and Android emulator runtime QA (`Niku_Pixel8_API34`) pass; physical iPhone runtime testing of `Data & Storage` Settings and live `NWPathMonitor` transitions remains deferred until owner review.

---

## 2. Previous Milestone (`v0.2.4-demo` — Siri & System Shortcuts on `main`, PR #9)

- **Branch & Base:** `feature/v0.2.4-system-shortcuts` branched from `main` (`v0.2.3-demo`). Implementation complete across iOS and Android; **pending owner review**.
- **Toolchain & Scope:** Preserves Android `compileSdk 34`, `minSdk 24`, `targetSdk 34`, Gradle `8.9`, AGP `8.5.2`, Kotlin `2.0.21` (zero new Gradle dependencies), and SwiftPM `swift-tools-version: 6.0` / `xtool` targeting `iPhoneOS27.2.sdk`. Zero live Brightspace API calls; deterministic `SystemActionEngine`, `niku://` deep-link routing, static/dynamic quick actions, `AppIntent`s / Control Center widgets (`#if canImport(...)`), Android `res/xml/shortcuts.xml` + `<capability>` BII bindings, lock-screen privacy redaction, and `systemShortcutsEnabled` persistence migration only.

### Automated Verification Commands & Results (`source env.sh`)

| Platform / Check | Command | Exit | Elapsed / Notes | Verified Output |
| :--- | :--- | :---: | :--- | :--- |
| **iOS Linux Swift Tests** | `source env.sh && cd ios && swift test` | `0` | `x86_64-unknown-linux-gnu` (`0` failures) | **163 tests in 19 suites passed** (`148` baseline + `15` deterministic `v0.2.4` cases in `SystemShortcutsTests.swift`). Excludes `6` `#if os(iOS)` `ViewerManager` tests and `#if os(iOS)` platform adapters |
| **iOS Mach-O App Build** | `source env.sh && cd ios && xtool dev build` | `0` | **Build complete! (1.88s)** (`0` errors) | `ios/xtool/Niku.app` (`AppIcon.png`, `Info.plist`, `Niku`; no `Metadata.appintents`, expected on `xtool 1.24.0` without Xcode) |
| **Android Unit Tests & Debug APK** | `source env.sh && cd android && ./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug --console=plain` | `0` | `BUILD SUCCESSFUL in 27s` (`0` failures/errors/skipped) | `testDebugUnitTest`: **183 tests passed, 0 failures, 0 errors, 0 skipped**; `testReleaseUnitTest`: **183 tests passed, 0 failures, 0 errors, 0 skipped** (`168` baseline + `15` `SystemShortcutsV024Test` cases)<br>APK: `android/app/build/outputs/apk/debug/app-debug.apk` |

### Platform Capabilities & Toolchain Notes (`v0.2.4`)

1. **iOS Quick Actions vs AppIntents / Control Center:** `UIApplicationShortcutItem` quick actions (`Search`, `Planner`, `Updates`, `New Task`) work independently under free provisioning (`23M99R2PN2`). `Platform/NikuAppIntents.swift` and `Sources/NikuWidget/NikuControlWidgets.swift` compile cleanly (`#if canImport(AppIntents)` / `#if canImport(WidgetKit)`), while Siri/Shortcuts `Metadata.appintents` extraction and Control Center `.appex` embedding require Xcode / paid Apple Developer provisioning.
2. **Android Static Shortcuts & App Actions BIIs:** `res/xml/shortcuts.xml` (4 static App Icon Quick Actions) + `<capability>` BII bindings (`actions.intent.OPEN_APP_FEATURE`, `CREATE_THING`, `GET_THING`) compile cleanly under `compileSdk 34`, while live Google Assistant BII routing requires Play Console App Actions verification.
3. **Owner UI & Device Runtime Review Pending:** Automated tests and native builds pass on both platforms; interactive device runtime testing remains pending owner review.

---

## 2. Previous Milestone (`v0.2.3-demo` — Home & Lock Screen Widgets on `main`, PR #8)

- **Branch & Base:** `feature/v0.2.3-widgets` branched from `main` @ `166a604` (`v0.2.2-demo`). Implementation complete across iOS and Android; **pending owner review**.
- **Toolchain & Scope:** Preserves Android `compileSdk 34`, `minSdk 24`, `targetSdk 34`, Gradle `8.9`, AGP `8.5.2`, Kotlin `2.0.21` (zero new Gradle dependencies), and SwiftPM `swift-tools-version: 6.0` / `xtool` targeting `iPhoneOS27.2.sdk`. Zero live Brightspace API calls; read-only widget snapshots (`WidgetSnapshot` `version = 1`), native configuration, privacy redaction, and `niku://` deep-link routing only.

### Automated Verification Commands & Results (`source env.sh`)

| Platform / Check | Command | Exit | Elapsed / Notes | Verified Output |
| :--- | :--- | :---: | :--- | :--- |
| **iOS Linux Swift Tests** | `source env.sh && cd ios && swift test` | `0` | `3.338s` (`x86_64-unknown-linux-gnu`, `0` failures) | **148 tests in 18 suites passed** (`130` baseline + `18` deterministic `v0.2.3` cases in `WidgetTests.swift`). Excludes `6` `#if os(iOS)` `ViewerManager` tests and `#if os(iOS)` platform adapters |
| **iOS Mach-O App Build** | `source env.sh && cd ios && xtool dev build` | `0` | **Build complete! (9.45 secs)** (`0` errors) | `ios/xtool/Niku.app` (**17M** bundle) |
| **Android Unit Tests & Debug APK** | `source env.sh && cd android && ./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug --console=plain` | `0` | `BUILD SUCCESSFUL in 16s` (`0` failures/errors/skipped) | `testDebugUnitTest`: **168 tests in 14 suites, 0 failures, 0 errors, 0 skipped**; `testReleaseUnitTest`: **168 tests in 14 suites, 0 failures, 0 errors, 0 skipped** (`147` baseline + `21` `WidgetsV023Test` cases)<br>APK: `android/app/build/outputs/apk/debug/app-debug.apk` (**33M**) |

### Widget Extension, Provisioning & Reliability Notes (`v0.2.3`)

1. **6-Stage iOS WidgetKit Extension Build-Readiness Status (`xtool.widget-enabled.yml` + `NikuWidget-Info.plist` + `Entitlements/`):**
   - **Stage 1 — Source Implementation (Complete):** `ios/Sources/NikuWidget/` (`NikuWidgetBundle`, `DailySummaryWidget`, `NextDeadlineWidget`, `UpcomingDeadlinesWidget`, `IndividualCourseWidget`, `UpdatesWidget`, `WidgetIntents`), `ios/Sources/Niku/Core/Widgets/`, `ios/xtool.widget-enabled.yml`, `ios/NikuWidget-Info.plist`, and `ios/Entitlements/` (`Niku.entitlements`, `NikuWidget.entitlements`) are implemented.
   - **Stage 2 — Native Extension Compilation (Verified):** `arm64-apple-ios` compilation verified (`38.25s`).
   - **Stage 3 — Extension Embedding (Verified):** Embedded in `PlugIns/NikuWidget.appex` (`xtool 1.24.0` `stub.c` / no `Metadata.appintents`).
   - **Stage 4 — Signing & Provisioning (Blocked):** Blocked by `xtool 1.24.0` `LoadCommands` entitlement error + `23M99R2PN2` (`Xcode Free Provisioning Program (iOS)`) lacking `com.apple.security.application-groups`.
   - **Stage 5 — Physical Installation (Blocked for `.appex`):** `.appex` installation blocked without paid Apple Developer signing/App Groups; `ios/xtool.yml` preserves `product: Niku` so `com.niku.app` remains deployable on `23M99R2PN2`.
   - **Stage 6 — Gallery Availability (Blocked for `.appex`):** WidgetKit gallery availability on physical iPhone awaits paid Apple Developer signing and App Group provisioning.
2. **Reliability Fixes (`v0.2.3`):** Android mutable `PendingIntent` template for `RemoteViewsService` collection rows, `Completed Today` local-day timestamp accuracy (`manualCompletedAt` / `submittedAt` with no invented legacy dates), `Next Deadline` `+N more` Small/Medium parity, and boundary/midnight/timezone widget refresh.
3. **Android Home Screen Capability (`widgetCategory="home_screen"`):** All 5 Android `AppWidgetProvider`s and `WidgetConfigureActivity` (`reconfigurable`) run cleanly under `compileSdk 34` / `minSdk 24` / `targetSdk 34` with `RemoteViewsService` collections and `values-v31` dynamic color compatibility. Standard AOSP / Pixel Launcher on API 24–34 does not expose third-party phone Lock Screen widgets.
4. **Owner UI & Device Runtime Review Pending:** Automated tests and native builds pass on both platforms; interactive Android emulator/device widget placement, resizing, configuration, and deep-link testing remains pending owner review.

---

## 2. Previous Milestone (`v0.2.2-demo` — Advanced Reminders & Native Haptics on `main` @ `166a604`)

- **Branch, Merge & Tag:** PR #7 (`66c3dbd`, finalized at `166a604`) merged into `main` and tagged `v0.2.2-demo` (owner-approved on physical iPhone `arya’s iPhone` iOS `27.2.1` and `Niku_Pixel8_API34` Android emulator).
- **Toolchain & Scope:** Preserves Android `compileSdk 34`, `minSdk 24`, `targetSdk 34`, Gradle `8.9`, AGP `8.5.2`, Kotlin `2.0.21`, and SwiftPM `swift-tools-version: 6.0` / `xtool` targeting `iPhoneOS27.2.sdk`. Zero live Brightspace API calls; local scheduling (`UNUserNotificationCenter` on iOS; `AlarmManager` / `NotificationManagerCompat` + `BroadcastReceiver` on Android) and semantic native haptics (`HapticManager`) only.

### Automated Verification Commands & Results (`source env.sh`)

| Platform / Check | Command | Exit | Elapsed / Notes | Verified Output |
| :--- | :--- | :---: | :--- | :--- |
| **iOS Linux Swift Tests** | `source env.sh && cd ios && swift test` | `0` | `3.482s` (`x86_64-unknown-linux-gnu`, `0` failures) | **130 tests in 17 suites passed** (`105` baseline + `25` deterministic fake-clock `v0.2.2` cases in `AdvancedRemindersTests.swift`). Excludes `6` `#if os(iOS)` `ViewerManager` tests and `#if os(iOS)` platform adapters |
| **iOS Mach-O App Build** | `source env.sh && cd ios && xtool dev build` | `0` | **Build complete! (23.17 secs)** (`0` errors) | `ios/xtool/Niku.app` (**17M** bundle; `Niku` Mach-O binary **16M**) |
| **Android Unit Tests & Debug APK** | `source env.sh && cd android && ./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug --console=plain` | `0` | `BUILD SUCCESSFUL in 26s` (`0` failures/errors/skipped) | `testDebugUnitTest`: **147 tests in 13 suites passed**; `testReleaseUnitTest`: **147 tests in 13 suites passed**<br>APK: `android/app/build/outputs/apk/debug/app-debug.apk` (**33M**) |

### Cross-Platform Test Suite Highlights & Reliability Corrections (`v0.2.2`)

- **iOS (`AdvancedRemindersTests.swift`, `25` `@Test` cases):** Deterministic fake-clock coverage for Morning Academic Summary (default `8:00 AM`, 14-day bounded horizon skipping empty days and prioritizing deadlines over class reminders, 0-item suppression), per-activity-type offsets (`assignment`/`discussion` `2h`, `quiz` `24h`/`2h`, `exam`/`project` `7d`/`24h`/`2h` + `isImportant`), optional class reminders (off by default, `15m`), quiet hours (`22:00–07:00`, shift earlier to `quietStart - 5m`, skip `<= now` or `>= dueAt`), simultaneous deadline grouping (`dueAt` + `fireAt`), snooze validation & revalidation (`15m`/`30m`/`1h` strictly `< dueAt`, outside quiet hours, and dropped if completed/muted), completion suppression (manual vs Brightspace), Lock Screen redaction (`hideSensitiveLockScreenDetails = true`), 60-request chronological cap, `ReconciliationCoordinator` actor + `latestGeneration`/`cancelGeneration` serialization (preempting stale async restores; Test 22 synchronized via `coordinator.currentGeneration`), synthetic new academic update delivery without historical catalog replay + badge sync, v0.2.1 JSON migration, and `HapticService` gating (`hapticsEnabled = true`).
- **Android (`AdvancedRemindersV022Test.kt`, `26` tests):** Deterministic fake-clock coverage across `ReminderScheduler.kt`, `PersistedStateCodec.kt` (`niku_persisted_state_v1` v0.2.1 migration), `NikuStateHolder.kt` reconciliation, `ReminderBroadcastReceiver.kt` delivery-time state validation (re-checking persisted state, completion, course mute, quiet hours, and `dueAt` before posting), rolling daily summary rescheduling, snooze revalidation, synthetic update delivery without historical replay, `HapticManager.kt` (`hapticsEnabled`), quiet hours/DST, grouping, per-course mute, per-task override, and Lock Screen redaction.

### Honest Platform Capabilities, Limitations & Unexecuted Checks (`v0.2.2`)

1. **Owner UI & Device Runtime Review Pending:** Automated tests and native builds pass on both platforms; interactive UI review of `NotificationsSettingsView` / `NotificationsSettingsScreen`, `TaskDetail` Reminder Override, OS notification actions (`View activity`, `Snooze 15m/30m/1h`, `Dismiss`), and physical-device haptics remains pending owner review.
2. **No Unsupported Background Execution:** Neither platform runs silent background polling; reminder delivery relies on OS-scheduled local notifications (`UNUserNotificationCenter` / `AlarmManager`) plus foreground/lifecycle reconciliation.
3. **iOS 60-Request Cap & Bounded Horizon:** `UNUserNotificationCenter` enforces a 64-pending-request OS limit; Niku enforces a 60-request chronological cap and a 14-day bounded Morning Academic Summary horizon.
4. **Android `AlarmManager` Doze & Reboot Limits:** Alarm delivery is subject to Android Doze/app-standby buckets and OEM battery optimizations; `ReminderBroadcastReceiver` re-reconciles schedules on `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, and `TIMEZONE_CHANGED`.
5. **Unread Badge Platform Support:** iOS updates the app icon badge via `UNUserNotificationCenter.setBadgeCount`; Android app icon badge/dot surfacing depends on OEM launcher support and active notification channels rather than a universal numeric badge API.
6. **Linux `#if os(iOS)` Platform Guards:** `NotificationCenterAdapter.swift` (`UNUserNotificationCenter`), `UIKitHapticDriver`, and the `6` `#if os(iOS)` `ViewerManager` lifecycle tests compile under `xtool dev build` (`iPhoneOS27.2.sdk`) but do not execute on Linux.

---

## 3. Previous Milestone (`v0.2.1-demo` — Universal Search & Spotlight on `main`)

- **Branch, Merge & Tag:** PR #6 (approved code commit `53f359892da849b9904551381503bac563e5e2f1`) merged into `main` and tagged `v0.2.1-demo` (preserves `v0.1.0-demo` annotated tag `1cb22b7` on `ec5b5ae` intact; `feature/v0.2.1-universal-search` deleted cleanly; `v0.2.2` not started).
- **Owner Manual Verification:** The project owner verified and approved both native applications on **physical iPhone** (`arya’s iPhone`, iOS `27.2.1`, installed at `53f3598` via `xtool dev --usb`) and **`Niku_Pixel8_API34` Android emulator** (`45765f1`, zero subsequent Android code changes in `53f3598`), confirming scroll-aligned search bar transitions, keyboard-anchored 7-category search, 1-row PDF search, synchronized iOS `.pageSheet` presentation with black backdrop & interactive swipe-down cancellation, and clean Android Material 3 viewer overflow.
- **Toolchain & New Dependencies:** Preserves Android `compileSdk 34`, `minSdk 24`, `targetSdk 34`, Gradle `8.9`, AGP `8.5.2`, Kotlin `2.0.21` while adding `com.tom-roush:pdfbox-android:2.0.27.0` and `androidx.appsearch:{appsearch,appsearch-local-storage,appsearch-platform-storage}:1.1.0-alpha03`; preserves SwiftPM `swift-tools-version: 6.0`, `.iOS(.v17)`, and `xtool` targeting `iPhoneOS27.2.sdk` (using system `PDFKit` and `CoreSpotlight` on iOS).

### Automated Verification Commands & Results (`source env.sh`)

| Platform / Check | Command | Exit | Elapsed / Notes | Verified Output |
| :--- | :--- | :---: | :--- | :--- |
| **Android Unit Tests & Debug APK (Clean Rerun)** | `cd android && ./gradlew test --rerun-tasks assembleDebug --rerun-tasks` | `0` | `58s` (`65` tasks executed, **0** Kotlin warnings, `0` errors) | `testDebugUnitTest`: **121 tests / 12 suites passed**; `testReleaseUnitTest`: **121 tests / 12 suites passed** (`0` failures/errors/skipped)<br>APK: `android/app/build/outputs/apk/debug/app-debug.apk` (**33M**) |
| **iOS Linux Swift Tests** | `cd ios && swift test` | `0` | `1.719s` (`x86_64-unknown-linux-gnu`) | **105 tests / 16 suites passed** (`0` failures). Excludes **6** `#if os(iOS)` `ViewerManager` lifecycle tests and `#if canImport(PDFKit/CoreSpotlight) && os(iOS)` platform adapters |
| **iOS Mach-O App Build** | `cd ios && xtool dev build` | `0` | `1.62s` (`0` errors, `0` warnings) | `ios/xtool/Niku.app` (**15M** Mach-O `Niku` executable & bundle) |

### Android Unit Test Suite Breakdown (`121` tests in `12` suites)

Verified in `android/app/build/test-results/testDebugUnitTest/*.xml` and `testReleaseUnitTest/*.xml` (zero `androidTest` instrumented tests on disk):
1. `AcademicDataTest` (`5`)
2. `CourseDetailsAndMoreTest` (`14`)
3. `Phase110Test` (`3`)
4. `Phase17AndroidTest` (`9`)
5. `Phase18AndroidTest` (`15`)
6. `Phase2b23AlgorithmicOptimizationTest` (`20`)
7. `Phase2b2PersistenceTest` (`8`)
8. `Phase2b2ViewerLifecycleTest` (`15`)
9. `PlannerAndCalendarTest` (`9`)
10. `UniversalSearchTest` (`15`) — normalization, bounded typo tolerance, NL temporal/status queries, 6-tier ranking & discussion penalty, `mustPostFirst` / `classStatsPermitted` / `requiresLockDownBrowser` exclusions, multi-select `0 courses selected`, PDF index invalidation & occurrence-count parity (`3 == 3`), deep-link validation, Spotlight/AppSearch allowlist exclusions (`activity:task-math3010-exam2` excluded), and `DeviceSearchSyncCoordinator` stale-record cleanup across local/platform AppSearch & serialized rapid-toggle opt-out ordering
11. `UpdatesAndReminderTest` (`2`)
12. `ViewerSessionAndCacheTest` (`6`)

### iOS Test Coverage Note (`105` Executed on Linux + `6` `#if os(iOS)` Unexecuted)

- **Executed & Passed on Linux (`105` / `16` suites):** All `91` baseline tests across `15` `@Suite` blocks in `ios/Tests/NikuTests/NikuTests.swift` **plus `14` new `@Test` cases** in `ios/Tests/NikuTests/UniversalSearchTests.swift` (`@Suite("v0.2.1 Universal Search & Spotlight Tests")`), covering normalization, bounded typo tolerance, NL queries, ranking & discussion penalty, PDF index metadata & disk reconciliation/invalidation, security/privacy gates, conservative `SpotlightAllowlist` & `DeepLinkValidator`, in-session `0 courses selected` persistence across `Close -> Reopen`, and `SpotlightSyncCoordinator` serialization & generation guards preventing in-flight rebuilds from republishing after opt-out.
- **Compiled Only — Unexecuted on Linux (`6` `#if os(iOS)` tests + iOS Platform Frameworks):** The `6` `#if os(iOS)` tests in `Phase2b2ViewerLifecycleTests` (`NikuTests.swift`) and the iOS-only `PDFKit` (`PdfTextExtractor.swift`) and `CoreSpotlight` (`SpotlightIndexer.swift`) adapters compile cleanly under `xtool dev build` (`iPhoneOS27.2.sdk`) but do **not** execute on Linux.

### Live Android Emulator Verification (`Niku_Pixel8_API34`, API 34 — Light & Dark)

Verified live on `Niku_Pixel8_API34` (API 34) after the final APK rebuild (`33M`):
- **Home & Courses Search Entry:** Top-of-scroll `InlineSearchBarTrigger` collapsing cleanly into the top-bar search icon on scroll (`CoursesScreen` places the search icon left of the 3-dot term menu), with zero header overlap or layout shift in Light and Dark modes.
- **Full-Screen Search & Filters:** Recent Searches / Recently Opened / `Clear History`; `cs4120` course-code tokenization ranking; `Courses` multi-select sheet (Current/Archived, `Select All` / `Clear All`, explicit `0 courses selected` banner); Dark mode search & course filter chips.
- **PDF Full-Text Search & Highlight Parity:** Searching `eigenvalues` returns 1 row for the PDF showing `Page 1 (3 matches)` and context snippet; tapping opens `PdfViewerContent` directly to Page 1 with exact `1 / 3` match bar parity, tight word-level `Canvas` highlight boxes, and working Prev/Next navigation; Android System Back restores exact query, filters, ranked results, and scroll position; **Updates** and **Planner** remain untouched.

### Honest Platform Capabilities & Unexecuted Checks (`v0.2.1`)

1. **Physical iPhone Runtime Verification Pending Hardware:** `xtool dev build` and Linux `swift test` pass (`0` errors, `0` warnings), but physical iPhone runtime execution—including `CoreSpotlight` indexing/tapping (`CSSearchableIndex`), `PDFKit` extraction/highlighting, the **6** `#if os(iOS)` `ViewerManager` lifecycle tests, and iOS Spotlight UI screenshots—remains unexecuted on Linux until tested on physical iOS hardware or an iOS Simulator.
2. **Android Launcher-Wide AppSearch Surfacing:** `NikuAppSearchManager` writes to `AppSearch` `LocalStorage` and guarded API 31+ `PlatformStorage` plus `ShortcutManagerCompat` dynamic shortcuts (`ACTION_OPEN_SEARCH_URI`). Dynamic shortcuts surface on compatible API 25+ launchers, whereas launcher-wide AppSearch universal search surfacing depends on OEM launcher support.
3. **Carried Forward from `v0.1.0-demo`:** Pending UCM IT Brightspace OAuth 2.0 / Valence API authorization (`Demo Mode` only), deferred iOS `Planner`/`Updates` collapsible/frosted header polish, and formal post-optimization hardware profiling (`dumpsys gfxinfo` / Perfetto / Instruments).

---

## 4. Release Baseline (`v0.1.0-demo` — Post-PR #5 on `main` @ `ec5b5ae`)

- **Repository & Release Baseline:** `main` @ `ec5b5ae73becf23eb9e529014fb2ee9cece4833d`, tagged **`v0.1.0-demo`** (`1cb22b7a1da28bd2b05aa7e0cce1313e5496b8aa`, annotated internal demo baseline; PRs #1–#5 merged, all completed feature branches cleaned up).
- **Toolchain Baseline:** Gradle `8.9`, Android Gradle Plugin `8.5.2`, Kotlin `2.0.21`, `compileSdk 34`, `minSdk 24`; SwiftPM / `xtool` targeting `iPhoneOS27.2.sdk` (Apple arm64 Mach-O) + Linux `swift test` (`x86_64-unknown-linux-gnu`).

### Automated Verification Commands & Results (`source env.sh`)

| Platform / Check | Command | Exit | Elapsed / Notes | Verified Output |
| :--- | :--- | :---: | :--- | :--- |
| **Android Unit Tests (UP-TO-DATE)** | `cd android && ./gradlew test` | `0` | `19.749s` | All tasks succeeded (`UP-TO-DATE`) |
| **Android Unit Tests (Clean Rerun)** | `cd android && ./gradlew test --rerun-tasks` | `0` | `67.683s` (`45/45` tasks executed) | `testDebugUnitTest`: **106 tests / 11 suites passed** (`3.829s`); `testReleaseUnitTest`: **106 tests / 11 suites passed** (`3.656s`); `0` failures/errors/skipped |
| **Android Debug Build (UP-TO-DATE)** | `cd android && ./gradlew assembleDebug` | `0` | `2.696s` | Clean build |
| **Android Debug Build (Clean Rerun)** | `cd android && ./gradlew assembleDebug --rerun-tasks` | `0` | `32.301s` (`36/36` tasks executed) | `android/app/build/outputs/apk/debug/app-debug.apk` (**15,272,268 bytes**) |
| **iOS Linux Swift Tests** | `cd ios && swift test` | `0` | `21.142s` wall (`19.14s` build, `1.582s` run) | **91 tests / 15 suites passed** (`0` failures; XCTest runner `0` tests). Excludes `6` `#if os(iOS)` runtime tests (see below) |
| **iOS Mach-O App Build** | `cd ios && xtool dev build` | `0` | `10.537s` wall (`9.28s` build) | `ios/xtool/Niku.app` (**13,524,775 bytes** dir total: `Niku` arm64 executable **13,206,184 bytes**, `AppIcon.png` **316,269 bytes**, `Info.plist` **2,322 bytes**) |

### Android Unit Test Suite Breakdown (`106` tests in `11` suites)

Verified in `android/app/build/test-results/testDebugUnitTest/*.xml` (with zero `androidTest` instrumented tests on disk):
1. `AcademicDataTest` (`5`)
2. `CourseDetailsAndMoreTest` (`14`)
3. `Phase110Test` (`3`)
4. `Phase17AndroidTest` (`9`)
5. `Phase18AndroidTest` (`15`)
6. `Phase2b23AlgorithmicOptimizationTest` (`20`)
7. `Phase2b2PersistenceTest` (`8`)
8. `Phase2b2ViewerLifecycleTest` (`15`)
9. `PlannerAndCalendarTest` (`9`)
10. `UpdatesAndReminderTest` (`2`)
11. `ViewerSessionAndCacheTest` (`6`)

### iOS Test Coverage Note (`91` Executed on Linux + `6` `#if os(iOS)` Awaiting iOS Runner)

`ios/Tests/NikuTests/NikuTests.swift` contains `97` `@Test` functions across `15` `@Suite` blocks:
- **Executed & Passed on Linux (`91` / `15` suites):** All cross-platform data, model, persistence (`Phase 2B.2.1`), session-stack (`Phase 2B.2.2`), algorithmic/calendar optimization (`Phase 2B.2.3`), and UCM demo-fixture verification tests run cleanly via `swift test`.
- **Compiled Only — Unexecuted on Linux (`6` `#if os(iOS)` tests):** `Phase2b2ViewerLifecycleTests` (`NikuTests.swift` L2428–2603) guards `testAVPlayerTeardownOnMinimize`, `testBoundedWebKitRetentionAndLRUEviction`, `testProtectActiveFormsFromEviction`, `testDuplicatePlayerAcquisitionObserverClearing`, `testNeverEvictsWhenAllSessionsAreProtected`, and `testProtectsQuizCandidateFromEviction` behind `#if os(iOS)` because they instantiate `UIKit`/`WebKit`/`AVFoundation`. These compile without errors under `xtool dev build` (`iPhoneOS27.2.sdk`) but do **not** run under Linux `swift test`.

### PR #5 UI Refinements & Visual Screenshot Verification (`docs/screenshots/`)

- **Home:** iOS uses the default `.large` collapsible `"Home"` title; Android adds a bold `"Home"` header inside `LazyColumn`. Both display **3** Today Summary stat cards (`Overdue`, `Due Today`, `Completed Today`), `Demo / Sample Data` indicator, `Upcoming Deadlines` (no check circles), and favorited `Courses` (class schedule / `Remaining Classes Today` removed).
- **Planner & Updates:** Android uses transparent `Column` headers + bold `headlineMedium`; iOS retains stable `.inline` + `.ultraThinMaterial` segmented headers (`To-Do` / `Calendar`, `All` / `Unread` defaulting to `Unread`) while collapsible/frosted iOS header refinements remain deferred.
- **Course Detail Activity Filtering:** Inline activity filter bar removed; all **7** filters (`All Activities`, `Incomplete Only`, `Assignments`, `Discussions`, `Quizzes`, `Exams`, `Projects`) live in the top-right 3-dot course options menu (shown only when `Activities` is active).
- **Captured Artifacts (`34` PNGs in `docs/screenshots/`):**
  - Android Emulator (`679b742`): `home_top_light.png`, `home_scrolled.png`, `home_scrolled_light.png`, `planner_todo.png`, `planner_todo_light.png`, `planner_calendar.png`, `planner_calendar_light.png`, `updates_all.png`, `updates_all_light.png`, `updates_unread.png`, `updates_unread_light.png`, `course_overview_menu_no_filter.png`, `course_activities_menu_open.png`, `course_activities_menu_open_light.png`, `course_activities_filtered_assignments.png`
  - iPhone (`8b15386`): `iphone_home_screen.png`, `iphone_planner_calendar_dark.png`, `iphone_planner_calendar_light.png`, `iphone_planner_empty_light.png`, `iphone_planner_todo_dark.png`, `iphone_planner_todo_light.png`, `iphone_updates_all_dark.png`, `iphone_updates_all_light.png`, `iphone_updates_unread_dark.png`, `iphone_updates_unread_light.png`
  - Physical Launcher Captures (`fb8a794`): `physical_device_home.png`, `physical_iphone_home.png` (plus earlier PR #4 `ucm_demo_*.png` baselines).

### Project Owner Manual Physical-Device Testing

Separate from formal automated benchmarks and profiling runs, the project owner manually installed and exercised the current builds directly on physical iOS and Android devices during stage review, reporting smooth, responsive operation with **no significant functional or performance issues observed**.

### Unexecuted Checks & Outstanding Stage Items

1. **Pending UCM IT Authorization:** Official UCM D2L Brightspace OAuth 2.0 / Valence API credentials and sandbox tenant access remain pending (`Demo Mode` only).
2. **Deferred iOS Header Refinements:** Collapsible/frosted iOS header redesign for `Planner` and `Updates` is deferred to a follow-up UI pass.
3. **Apple Platform Unit Test Execution:** Running the **6** `#if os(iOS)` `ViewerManager` runtime tests requires an iOS Simulator or attached iOS XCTest runner.
4. **Formal Quantitative Hardware Profiling:** Re-capturing `dumpsys gfxinfo` / Perfetto frame metrics on post-2B.2.4 / `ec5b5ae` Android builds and Apple Instruments memory/WebKit/AVPlayer telemetry on physical iOS hardware remains outstanding.

---

## 4. Historical Milestone 3B: Live iPhone 27.2 Preview, Device Deployment, Android Verification & Final UI Fixes on `main` @ `baced78`

Verified sequentially on `main` (`baced78`, clean working tree) with physical iPhone hardware deployment and desktop preview, Android emulator verification, and approved final UI corrections:

| Platform | Verification Command | Result & Timing | Test Coverage | Artifact / Device Target |
| :--- | :--- | :--- | :--- | :--- |
| **iOS** | `cd ios && source ../env.sh >/dev/null && swift test && xtool dev build`<br>`xtool dev --usb` (device install) | `swift test`: Exit `0` (**0.519s**, **0** warnings)<br>`xtool dev build`: Exit `0` (**`1.66s`**, **0** warnings / **0** errors)<br>`xtool dev --usb`: Exit `0` (**inst 100%, verify 100%**) | **29 / 29 tests** in **7 suites** passed (`0` skipped, `0` failures; Linux Swift Testing on `x86_64-unknown-linux-gnu`) | `ios/xtool/Niku.app`<br>**Physical iPhone** (`iPhone18,1`, iOS `27.2`, Build `24B119`, UDID `00008150-00041D993CF2401C`) |
| **Android** | `cd android && source ../env.sh >/dev/null && ./gradlew testDebugUnitTest assembleDebug --rerun-tasks` | Exit `0` (**`BUILD SUCCESSFUL in 15s`**, `22 actionable tasks: 22 executed`, **0** Kotlin warnings / errors) | **27 / 27 unit tests** across **5 suites** passed (`0` skipped, `0` failures, `0` errors) | `android/app/build/outputs/apk/debug/app-debug.apk` (`9.9M`)<br>**Android Emulator** (`Niku_Pixel8_API34`, Android 34 / API 34) |

### Milestone 3B UI Fixes & Feature Verification

* **Home Upcoming Deadlines (Check Circles Removed):**
  * Removed completion check circles from Upcoming Deadlines on both iOS (`HomeUpcomingSectionView`) and Android (`HomeScreen.kt` via `showCompletionToggle = false`).
  * Preserved exact task row dimensions, typography, spacing, padding, tag chips, overdue-first ordering, and 5-task limit.
  * Entire task row remains interactive and opens full-screen `TaskDetailView` / `TaskDetailScreen`.
  * Completion circles remain fully functional in Planner To-Do (`PlannerView` / `PlannerScreen`) and Task Detail.
* **Course Grades Screen (Strict 4-Part Section Order):**
  * Reordered Grades screen on both iOS (`CourseGradesView.swift`) and Android (`CourseGradesTab.kt`) into exact required order:
    1. **OVERALL GRADE:** Published standing card (e.g. `94.2% A`), points earned vs possible, and GPA weight.
    2. **GRADABLE ACTIVITIES:** Complete list of course assignments, discussions, quizzes with earned/max points, status chips, and feedback indicators; tapping any item opens unified Task Detail.
    3. **CLASS STATISTICS:** Placed after Gradable Activities. Shows instructor-permitted statistics (mean, median, high, low) for permitted courses (`CS 4120`, `ENGL 2100`). For restricted courses (`MATH 3010`, `MATH 2410`), displays a clear instructor-restricted explanation with a lock icon and strictly suppresses fabricated statistics.
    4. **ANALYSIS:** Bottom expandable section, **collapsed by default** (`isAnalyzeExpanded = false` / `analyzeExpanded = false`). When expanded, displays category weights breakdown and score trend charts. Does not duplicate the full Class Statistics card.

### Physical iPhone Hardware Deployment & Live Desktop Preview (`iPhone18,1`, iOS 27.2)

* **Physical Device Setup:**
  * Physical iPhone (`iPhone18,1`, iOS `27.2`, Build `24B119`, UDID `00008150-00041D993CF2401C`) connected via `usbipd-win` (`Bus 001 Device 006: ID 05ac:12a8`).
  * Isolated, persistent ZLP-free usbmuxd running cleanly (`/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd -f -v` on `/var/run/usbmuxd`).
  * App built and installed directly onto physical hardware via `xtool dev --usb` (`unpack 100%`, `prep 100%`, `prov 100%`, `sign 100%`, `pkg 100%`, `conn 100%`, `inst 100%`, `verify 100%`).
* **Live Desktop Preview Server (`scripts/ios-preview.sh --mode web --open`):**
  * Streamed live H.265/HEVC display output to Windows Google Chrome via WebCodecs on `http://127.0.0.1:8080/`.
  * Automated remote touch interaction driven via HTTP POST `/touch` with normalized UInt16 coordinates (`x: 0..65535`, `y: 0..65535`).
* **Physical Device Visual Verification (37 Screenshots):**
  * Captured 37 high-resolution screenshots via `pymobiledevice3 developer dvt screenshot` in `scratch/screenshots/ios/m3b/`:
    * `02_home_tab.png`, `37_home_final.png`: Home tab with greeting, Today summary (2 overdue, 1 due today, 0 classes left, 2 unread), upcoming deadlines without check circles, and course shortcuts.
    * `04_courses_tab.png`, `05_cs4120_overview.png`: Courses list with term switcher, course cards, single horizontal category pill bar, and course overview.
    * `08_cs4120_grades_screen.png`, `10_cs4120_grades_scrolled.png`: CS 4120 Grades showing Overall Grade (`94.2% A`), Gradable Activities list, and Class Statistics (mean 87.4%, median 89.0%, high 98.5%, low 64.0%).
    * `11_cs4120_analysis_expanded.png`, `12_cs4120_analysis_charts.png`: Analysis section expanded, showing category weights bar chart and score progression trend chart.
    * `13_task_detail.png`: Full Task Detail view opened by tapping Home task row; completion toggle and submission flow intact.
    * `19_math3010_grades_top.png`, `20_math3010_grades_scrolled.png`, `21_math3010_analysis_expanded.png`: MATH 3010 Grades showing Overall Grade (`88.5% B+`), Gradable Activities, instructor-restricted notice with lock icon in Class Statistics, and collapsed-by-default Analysis.
    * `26_updates_tab.png`: Updates tab opening on Unread filter by default, with grouped announcements and unread badge.
    * `27_planner_tab.png`, `28_planner_calendar_tab.png`: Planner To-Do view with intact completion circles; Calendar weekly strip with numeric deadline badges.
    * `29_new_task_sheet.png`: New Personal Task sheet defaulting to Tomorrow at 5:00 PM.
    * `34_pdf_viewer.png`, `35_minimized_viewer.png`, `36_minimized_closed.png`: In-app PDF viewer displaying Lecture 9 slides, minimizing to docked `MinimizedViewerBar` above the bottom tab bar, and dismissing cleanly.

### Android Emulator Verification (`Niku_Pixel8_API34`)

* **Host & Launch:** Windows Android SDK `Niku_Pixel8_API34` emulator started via [`scripts/android-preview-emulator.sh`](../scripts/android-preview-emulator.sh).
* **Test & Build:** 27 / 27 unit tests passed in 15s across 5 suites (`AcademicDataTest`, `CourseDetailsAndMoreTest`, `PlannerAndCalendarTest`, `UpdatesAndReminderTest`, `ViewerSessionAndCacheTest`); debug APK assembled cleanly (`9.9M`).
* **Visual Verification (10 Screenshots):**
  * Captured in `scratch/screenshots/android/m3b/`:
    * `01_home_light.png`, `02_home_dark.png`: Verified Home upcoming tasks have no check circles.
    * `04_cs4120_grades_scrolled.png`: Verified CS 4120 4-section order (Overall Grade -> Gradable Activities -> Class Statistics -> Analysis collapsed).
    * `05_cs4120_grades_analysis_expanded.png`: Verified Analysis expanded with category weights and score trend Canvas charts.
    * `07_math3010_grades_scrolled.png`, `08b_math3010_grades_analysis_expanded.png`: Verified MATH 3010 restricted Class Statistics card and collapsed/expanded Analysis.
* **Clean Shutdown:** Emulator stopped cleanly with zero lingering processes or orphaned sockets.

---

## 4. Historical Milestone 3 (Desktop Preview, UI Polish & Parity on `main` @ `3c7b811`)

Verified sequentially on `main` (`3c7b811`, clean working tree) after Phase 5 P0–P2 polish and cross-platform parity updates:

| Platform | Verification Command | Result & Timing | Test Coverage | Artifact |
| :--- | :--- | :--- | :--- | :--- |
| **iOS** | `cd ios && source ../env.sh >/dev/null && swift test && xtool dev build` | `swift test`: Exit `0` (**0.495s**, **0** warnings)<br>`xtool dev build`: Exit `0` (**`Build complete! (6.38 secs)`**, **0** warnings / **0** errors) | **28 / 28 tests** in **7 suites** passed (`0` skipped, `0` failures; Linux Swift Testing on `x86_64-unknown-linux-gnu`) | `ios/xtool/Niku.app` |
| **Android** | `cd android && source ../env.sh >/dev/null && ./gradlew testDebugUnitTest assembleDebug --rerun-tasks` | Exit `0` (**`BUILD SUCCESSFUL in 19s`**, `42 actionable tasks: 42 executed`, **0** Kotlin warnings / errors) | **26 / 26 unit tests** across **5 suites** passed (`0` skipped, `0` failures, `0` errors) | `android/app/build/outputs/apk/debug/app-debug.apk` (`9.9M`) |

> [!IMPORTANT]
> **Pending Live Hardware & USB Validation:**
> **Live iOS 27.2 desktop preview (`serve-web` / `serve-vnc` / Cryptex1 DDI auto-mount over `usbipd-win`) and physical Motorola (`moto g play - 2024`) & physical iPhone (`iPhone18,1`, iOS `27.2`) USB hardware validation remain pending until devices are connected via USB.**

### Android Test Suite Breakdown (`testDebugUnitTest` @ `3c7b811`)

* `AcademicDataTest`: 5 tests passed
* `CourseDetailsAndMoreTest`: 7 tests passed
* `PlannerAndCalendarTest`: 7 tests passed
* `UpdatesAndReminderTest`: 2 tests passed
* `ViewerSessionAndCacheTest`: 5 tests passed

### Android Emulator Preview & After-Polish Visual Verification (`Niku_Pixel8_API34`)

* **Desktop Emulator Host (`D:\Android`):** Verified minimal Windows SDK (`D:\Android\Sdk`: `cmdline-tools;latest` `23.0`, `platform-tools` `37.0.1`, `emulator` `37.2.13`, `system-images;android-34;default;x86_64`) and `D:\Android\avd\Niku_Pixel8_API34.avd` (`1080x2400`, `420dpi`) running on Windows WHPX (`10.0.26340`) + NVIDIA GeForce GTX 1650 Ti (`-gpu auto`), driven from WSL2 via [`scripts/android-preview-emulator.sh`](../scripts/android-preview-emulator.sh) (`start`, `status`, `deploy`, `screenshot`, `stop`) over `ADB_SERVER_SOCKET=tcp:172.29.96.1:5037`. Verified `./scripts/android-preview-emulator.sh stop` exits `qemu-system-x86_64` via Windows `adb.exe emu kill` and shuts down Windows `adb.exe` (`0` remaining processes and `0` listening TCP `5037` sockets).
* **Live Visual Inspection:** Pre-polish walkthrough (`34` PNG screenshots) caught 6 live UI/layout issues; post-polish live walkthrough on `emulator-5554` (`3e20946` APK and final `3c7b811` APK, `9.9M`) captured and visually inspected **9 after-polish PNG screenshots** (`after_01_home_light.png` through `after_07_grades_collapsed.png`), confirming:
  * Crisp white status/nav bar icons in Dark Mode (`WindowInsetsControllerCompat`).
  * Non-clipped 5-pill Course category bar (`Overview` .. `More`) at `1080x2400` and multi-level `CourseContentTab` System Back navigation stepping up folder levels inside the course.
  * Single Planner `+` button without duplicate `"Personal"` chips or truncated Calendar room labels.
  * Pinned `TaskDetailScreen` top bar below status bar clock with IME open (`Save Draft` / `Submit (Demo)` reachable), non-occluded `ViewerOverlay` controls above the bottom navigation bar, and landscape cutout/nav-bar clearance on `MinimizedViewerBar`.
  * Archived `Spring 2026` courses (`CS 3500`, `MATH 2410`), `MATH 3010` instructor-restricted stats message, collapsed-by-default `Analyze Grades & Weights` on `CS 4120`, and `Updates -> Mark All as Read` (`View All Updates` CTA).

### iOS Desktop Preview Dry-Run & Loopback Self-Tests (`pymobiledevice3` 11.52.1)

* **Isolated Preview Environment:** `/home/arya/.local/share/niku-ios-preview-venv` (`pymobiledevice3 11.52.1`, `pmd-pytcp 0.3.9`, `av 19.0.2` HEVC decoder, `developer_disk_image 0.3.0`) paired with [`scripts/ios-preview-check.sh`](../scripts/ios-preview-check.sh), [`scripts/ios-preview.sh`](../scripts/ios-preview.sh), and [`scripts/ios-preview-screenshot-viewer.py`](../scripts/ios-preview-screenshot-viewer.py) exporting `USBMUXD_SOCKET_ADDRESS=/var/run/usbmuxd`.
* **Offline & Loopback Checks Passed:** `bash -n` on all 3 preview shell scripts, `py_compile`, `ios-preview-check.sh` (confirming Windows **Google Chrome** WebCodecs `hev1` `supported: true` vs Microsoft Edge `supported: false`), `ios-preview.sh --dry-run` (`27.2` -> `serve-web`, `18.4` -> DVT `screenshots`), non-loopback `--bind` refusal, and `ios-preview-screenshot-viewer.py --self-test` (loopback HTTP + synthetic PNG + Windows `Invoke-WebRequest` `127.0.0.1` round-trip + clean `SIGTERM`).

### Milestone 3 P0–P2 UI Polish & Cross-Platform Parity Summary

* **Dataset & Stats Parity:** Aligned `jordan.patel@ucmo.edu` + `@ucmo.edu` emails; `Spring 2026` archived courses (`CS 3500` Software Engineering `93.5% A` permitted; `MATH 2410` Discrete Structures `90.0% A-` restricted); unified `MATH 3010` (`classStatsPermitted = false`) and `ENGL 2100` (`classStatsPermitted = true`, including `gi-2100-1`) across both platforms; Android `gradedRows` course-level stats guard; course-specific quiz HTML on iOS; `referenceNowMillis`-relative Award dates on Android; and `Analyze` collapsed by default on both platforms (`isAnalyzeExpanded = false` / `analyzeExpanded = false`).
* **P0/P1 Layout, Insets, IME & Navigation:** Fixed Android Home `Overdue` tile + Planner segment routing; Android `adjustResize` + `.imePadding()` + `clearFocus()` and iOS `.scrollDismissesKeyboard(.interactively)` + Done toolbar; Android `WindowInsetsControllerCompat` system bar contrast; `ViewerOverlay` + `MinimizedViewerBar` `navigationBarsPadding()` / horizontal `displayCutout` insets and `TaskDetailScreen` nested `Scaffold` inset deduplication; Android multi-level `CourseContentTab` system `BackHandler`; iOS `-84...84` day `ClassSession` generation, `ViewerStackState.minimizeActive()` LockDown guard & quiz LRU protection; iOS 2×2 interactive Home Summary tiles + manual task toggles; iOS `UpdatesView` `"View All Updates"` CTA, child `item.target` routing, and `.contentItem` Content drilldown; and Android `WebViewPool.reloadSession` + `"Page Unavailable Offline"` card.
* **P2 Contrast, Scaling & Parity:** WCAG AA adaptive foreground inks (`textColor` on iOS; `accessibleInk` / `onSolidColor` on Android), Course category bar pill sizing + auto-scroll, single Planner `+` + non-duplicated `"Personal"` chip, Calendar `calendarShowWeekends` weekend clamping on both platforms, dimmed notification sub-controls when master toggle is off, `44pt` / `48dp` minimum touch targets, constrained/scrollable sheets & `TimePicker`s, and interactive Video viewer chapters & playback-speed controls on Android.

---

## 5. Historical Milestone 2: Phases A–E (Post-Fix `main` @ `9b705f5`)

Verified sequentially on `main` (`9b705f5`, clean working tree) after Phase E QA fixes:

| Platform | Verification Command | Result & Timing | Test Coverage | Artifact |
| :--- | :--- | :--- | :--- | :--- |
| **iOS** | `cd ios && source ../env.sh >/dev/null && swift test && xtool dev build` | `swift test`: Exit `0` (`2.07s` build, **0 warnings**)<br>`xtool dev build`: Exit `0` (**`7.08s`**, wall `8.244s`, **0 warnings / 0 errors**) | **24 / 24 tests** in **7 suites** passed (`0.136s`, `0` skipped, `0` failures; Linux Swift Testing on `x86_64-unknown-linux-gnu`) | `ios/xtool/Niku.app` (`8.2M` `Niku` binary + `1.5K` `Info.plist`) |
| **Android** | `cd android && source ../env.sh >/dev/null && ./gradlew testDebugUnitTest assembleDebug --rerun-tasks` | Exit `0` (**`BUILD SUCCESSFUL in 19s`**, `42 actionable tasks: 42 executed`, **0 Kotlin warnings / errors**) | **20 / 20 unit tests** across **5 suites** passed (`0` skipped, `0` failures, `0` errors) | `android/app/build/outputs/apk/debug/app-debug.apk` (`9.8M`) |

> [!IMPORTANT]
> **Physical Hardware Status (Post-Milestone 2):**
> Milestone 2 (`9b705f5`) was verified via Linux cross-compilation/Gradle builds and unit test suites only. **Physical iPhone and Android devices were NOT re-tested after Milestone 2.** Re-deploy to hardware and walk through [DEMO_VERIFICATION_CHECKLIST.md](DEMO_VERIFICATION_CHECKLIST.md) prior to live on-device demonstrations.

### Android Test Suite Breakdown (`testDebugUnitTest` @ `9b705f5`)

* `AcademicDataTest`: 4 tests passed (`0.122s`)
* `CourseDetailsAndMoreTest`: 5 tests passed (`0.021s`)
* `PlannerAndCalendarTest`: 4 tests passed (`0.031s`)
* `UpdatesAndReminderTest`: 2 tests passed (`0.023s`)
* `ViewerSessionAndCacheTest`: 5 tests passed (`0.035s`)

### Confirmed Phase E QA Fixes on `main` (`9b705f5`)

* **iOS (4/4 QA defects resolved + LockDown check):**
  1. **Dark Mode PDF Contrast:** `DemoMediaCacheService.swift` draws an explicit `UIColor.white` page background with fixed dark-ink colors and bumps generated PDF filename (`-v2.pdf`).
  2. **Grouped Updates Expand Behavior:** `UpdatesView.swift` toggles `expandedGroupKeys` in-place without marking items read until opened (`onOpenGroup`).
  3. **Cached `WKWebView` Restore Callback:** `UnifiedViewerPresenter.swift` defers `emitCurrentSnapshot()` via `Task { @MainActor in ... }`.
  4. **Dynamic Type & Accessibility:** `PlannerView.swift` applies `@ScaledMetric` (`weeklyStripHeight = 86`); `CourseDetailView.swift` uses a semantic `Button` + accessibility hint for the latest announcement card.
  5. **LockDown Browser Guard:** Enforced across viewer UI controls in `UnifiedViewerPresenter.swift` (`canMinimize = !session.resource.requiresLockDownBrowser` hides drag pill, disables swipe-to-minimize, hides minimize button), `LockDownBrowserRestrictedView`, and `isQuizOrFormCandidate: false` in `ViewerManager.swift` *(note: `ViewerStackState.minimizeActive()` in `ViewerManager.swift` has no redundant model-layer guard, though UI prevents invoking it)*.
* **Android (5/5 QA defects resolved):**
  1. **`PdfRenderer` Thread Safety & Scroll Restoration:** `PdfViewerContent.kt` synchronizes `PdfHandle` access (`closed` flag + `Dispatchers.IO` close) and defers scroll restore/tracking until `renderedBitmap != null` + `withFrameNanos`.
  2. **LockDown Browser Non-Minimizability:** Guarded in `ViewerSessionManager.kt`, mapped `BackHandler` -> `requestClose` in `NikuApp.kt`, and disabled pill/swipe/minimize controls in `ViewerOverlay.kt` (covered in `ViewerSessionAndCacheTest.kt`).
  3. **Dark Mode Pill Contrast:** `CourseDetailScreen.kt` and `ViewerOverlay.kt` use `Color.White` instead of dark `onPrimary` (`#0B1F44`) over saturated course color pills.
  4. **`WebViewPool`, Quiz Submission & Rotation State:** `WebViewPool.kt` defers `onStateChanged` via `webView.post`, escapes HTML, and syncs dark theme (`prefers-color-scheme: dark` + `html.dark`); `NikuDemoBridge.onQuizSubmitted()` clears `hasActiveQuizOrForm` upon submitting the demo quiz; `MainActivity.kt` hosts `NikuStateHolder` inside `NikuActivityViewModel` and calls `WebViewPool.clearAll()` in `onCleared()`.
  5. **Font-Scale Sizing & Course Info Stats Guard:** `HomeScreen.kt` (`heightIn(min = 34.dp)`), `PlannerScreen.kt` (`defaultMinSize(34.dp)`), and `CourseDetailScreen.kt` (`CourseInfoScreen` passes `classStats` only when `course.classStatsPermitted` is true).

---

## 6. Historical Baseline: Milestones 1A–1C.2 (Initial PoC & Physical Hardware Tests)

The records below document the Milestone 1A build proof of concept and the last completed physical handset deployments (Milestones 1B and 1C / 1C.2).

### Milestone 1A Summary

| Metric | Android Application | iOS Application |
| :--- | :--- | :--- |
| **Language** | Kotlin 2.0.21 | Swift 6.4.2 |
| **UI Framework** | Jetpack Compose (Material 3) | SwiftUI |
| **Build Tool** | Gradle 8.9 (Gradle Wrapper) | xtool 1.24.0 (SwiftPM + Darwin SDK) |
| **Target Architecture** | ARM64 / x86_64 Android bytecode & DEX | Mach-O 64-bit ARM64 (iOS) |
| **Target Platform** | Android 14 (API 34) | iOS 17.0+ |
| **Build Artifact** | `android/app/build/outputs/apk/debug/app-debug.apk` (9.1 MB) | `ios/xtool/Niku.app` (`Niku` binary + `Info.plist`) |
| **Build Status** | **SUCCESS** (`BUILD SUCCESSFUL in 1m 10s`) | **SUCCESS** (`Build complete in 11.79s`) |
| **Smoke Tests** | **PASSED** (`AcademicDataTest`: 2 tests, 0 failures) | **PASSED** (Swift Testing: 2 tests in 1 suite, 0 failures) |

* **iOS Darwin SDK Slice:** Epoch 4, darwinTools 1.1.0, oam 1.4.1 (Slim SDK).

### Android Physical Device Deployment (Milestone 1B)
* **Status:** **PASSED** (Milestone 1B APK; **not re-tested after Milestone 2**) on Motorola `moto g play - 2024` (Android 14 / API 34, `arm64-v8a`) via `adb install --no-streaming`. See [ANDROID_DEVICE_TEST.md](ANDROID_DEVICE_TEST.md).

### iOS Physical Device Deployment (Milestone 1C / 1C.2)
* **Status:** **PASSED** (Milestone 1C/1C.2 `.app` build; **not re-tested after Milestone 2**) on physical iPhone (`ProductType: iPhone18,1`, `ProductVersion: 27.2`, `BuildVersion: 24B119`, `CPUArchitecture: arm64e`).
* **Resolved WSL2 / USB Bridge Blockers:**
  1. **`LD_LIBRARY_PATH` library collision:** Resolved by the `/home/arya/.local/bin/xtool` wrapper so `xtool` uses its bundled `libimobiledevice` / `libusbmuxd-2.0.so.7` via `DT_RUNPATH` (`$ORIGIN/../lib`).
  2. **`usbipd-win` bulk-OUT ZLP drop:** Resolved via the isolated ZLP-free `usbmuxd 1.1.1` build at `/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd` (`DT_RPATH` = `~/.local/lib/x86_64-linux-gnu`), leaving `/home/arya/.local/bin/usbmuxd` untouched (see [`scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch`](../scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch), [`scripts/build-usbmuxd-wsl-zlp.sh`](../scripts/build-usbmuxd-wsl-zlp.sh), and [`scripts/start-usbmuxd-wsl-zlp.sh`](../scripts/start-usbmuxd-wsl-zlp.sh)).
* **Deployment & Installation Verification (Milestone 1C.2):**
  * After stopping Windows `AppleDevices*`, resetting USB, and attaching via `usbipd attach --wsl --busid 1-4`, `idevice_id -l`, `idevicepair validate`, `ideviceinfo` (`TrustedHostAttached: true`), `idevicesyslog`, and `xtool devices --no-wait` all succeeded.
  * `xtool dev --usb` (`XTL_DEBUG_ERRORS=1`) completed `[Unpacking app] 100%` through `[Installing] 100%` and `[Verifying] 100%` (`exit 0`, ~4s USB install, `0` `Send ZLP` events). `installation_proxy` confirmed installation under `XTL-<TEAM_ID>.com.niku.app`.
* **Launch & Signing Notes:**
  * Programmatic CLI launch (`xtool launch --usb`) fails on iOS `17+ / 27.2` with `SwiftyMobileDevice.DebugserverClient.Error.unknown` (`com.apple.debugserver.DVTSecureSocketProxy` requires a mounted Developer Disk Image and CoreDevice RemoteXPC tunneling); tap **Niku** directly on the iPhone Home Screen instead.
  * Free Personal Team profiles expire after **7 days** (3 active sideloaded apps limit); re-sign and reinstall weekly with `./scripts/start-usbmuxd-wsl-zlp.sh` and `cd ios && xtool dev --usb`.

See [IOS_DEPLOYMENT_DIAGNOSTICS.md](IOS_DEPLOYMENT_DIAGNOSTICS.md) and [IOS_SETUP.md](IOS_SETUP.md) for diagnostic details, WSL/Windows restart recovery, and signing instructions.
