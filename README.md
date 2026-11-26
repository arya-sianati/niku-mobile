# Niku

Native **iOS** (Swift 6 / SwiftUI) and **Android** (Kotlin / Jetpack Compose) academic life companion tailored for **University of Central Missouri (UCM)** Brightspace workflows.

> **Current Status (`v0.2.5` on `feature/v0.2.5-intelligent-storage`, Pending Owner Review; `v0.2.4-demo`, `v0.2.3-demo`, `v0.2.2-demo`, `v0.2.1-demo`, `v0.1.0-demo` preserved on `main`):** Internal offline **Demo Mode** (`InstitutionConfig` configured for **UCM** with fictional student **Jordan Patel**; PRs #1–#9 merged on `main`, with **v0.2.5 Intelligent Downloads & Storage** implemented on `feature/v0.2.5-intelligent-storage`). Zero live Brightspace API calls are executed until official UCM D2L OAuth 2.0 / Valence API authorization is approved.

---

## Core Features

* **Direct Demo Mode Entry:** Opens immediately into **Home** with a subtle **`Demo / Sample Data`** badge and a single provider boundary (`AcademicDataProvider`) ready for future UCM Brightspace integration.
* **Today-First Home:** Opens with a native **Home** header (collapsible `.large` navigation title on iOS; bold `Home` heading on Android), displays **3** **Today Summary** cards (**Overdue**, **Due Today**, **Completed Today**), **Upcoming Deadlines** (up to 5 tasks routing directly to Task Detail/Planner), and favorited **Course Shortcuts**—without class-schedule or updates-stream clutter.
* **Single-Bar Course Navigation & Filtered Activities:** Each course uses one horizontal Apple Mail-style category bar (**Overview**, **Content**, **Activities**, **Grades**, **More**) with nested module/submodule drill-down, **7 activity filters** (**All Activities**, **Incomplete Only**, **Assignments**, **Discussions**, **Quizzes**, **Exams**, **Projects**) tucked into the top-right **3-dot** course options menu when **Activities** is active, weighted grade charts (respecting instructor `classStatsPermitted` restrictions), and course-adaptive **More** tools.
* **Planner & Updates UI Baseline:** Both platforms align **Planner** (**To-Do** without inline check circles; **Calendar** with collapsible `Academic Tasks` and `External Events` sections) and **Updates** (**All** / **Unread**, defaulting to **Unread**). Android uses transparent scrollable headers (`Home`, `Planner`, `Updates`), while iOS retains `.inline` + `.ultraThinMaterial` headers on **Planner** and **Updates** (collapsible/frosted iOS header refinement is **deferred**).
* **Universal Search & Spotlight (`v0.2.1`):** Scroll-aligned search bar on **Home** and **Courses** (collapsing cleanly to a header search icon on scroll) opening a native full-screen search overlay (iOS 26+ Liquid Glass capsule & native `.regularMaterial` fallback + `ContentUnavailableView`; Android Material 3 `surfaceContainerHigh` search header + `BackHandler`) with **7** keyboard-anchored bottom category chips (`All`, `Courses`, `Activities`, `Content`, `Discussions`, `Updates`, `More`), bounded typo tolerance (`<=3`: 0 edits, `4..6`: 1 edit, `>=7`: 2 edits), bidirectional course-code tokenization (`cs4120` <-> `cs 4120`), deterministic local-timezone natural-language queries (`overdue`, `today`, `tomorrow`, `this week`, `next week`, `upcoming`, `unfinished`, `completed`, `unread`), offline **PDF full-text search** (`PDFKit` on iOS; `pdfbox-android:2.0.27.0` on Android) with exact page jump + Prev/Next (`1 / N`) match bar & word-level highlight boxes, Back restoration, and privacy-gated device indexing (`CoreSpotlight` private on-device index on iOS; `androidx.appsearch:1.1.0-alpha03` `LocalStorage` + guarded API 31+ `PlatformStorage` + `ShortcutManagerCompat` dynamic shortcuts on Android, controlled by **Settings -> Device Search Indexing**). Content-first PDF, Document, Web, and Video viewers feature auto-hiding floating toolbars (Liquid Glass on iOS 26+, Material 3 on Android), native Share Sheets, floating PDF page counters, and a Telegram-style minimized viewer bar.
* **Home & Lock Screen Widgets (`v0.2.3`):** Read-only **Daily Summary**, **Next Deadline** (`+N more` exact-same-due grouping with Small/Medium parity), **Upcoming Deadlines**, **Individual Course**, and **Updates** widgets across Small/Medium/Large sizes (plus iOS Lock Screen `.accessoryCircular`/`.accessoryRectangular`/`.accessoryInline`), native per-instance configuration (`WidgetIntents.swift` `AppIntent` on iOS; `WidgetConfigureActivity` `reconfigurable` on Android with mutable `PendingIntent` template for collection rows), local-day `Completed Today` accuracy (`manualCompletedAt`/`submittedAt` with no invented legacy dates), boundary/midnight/timezone widget refresh, privacy redaction (`hideGradesOnWidgets`, `hideSensitiveOnLockScreen`, `isGradeRestricted`), 7 empty/unavailable/stale states, and `niku://` deep-link routing. *(Platform notes: iOS `xtool.widget-enabled.yml` + `NikuWidget-Info.plist` + `Entitlements/` achieve source completion, `arm64-apple-ios` compilation in `38.25s`, and `PlugIns/NikuWidget.appex` embedding [`xtool 1.24.0` `stub.c` / no `Metadata.appintents`], while signing/provisioning, physical `.appex` install, and Gallery availability are blocked by `xtool 1.24.0` `LoadCommands` entitlement error + `23M99R2PN2` Free Provisioning lacking App Groups; `com.niku.app` free-provisioning workflow is preserved. Android API 24–34 registers `widgetCategory="home_screen"` with no third-party phone Lock Screen widgets on standard AOSP/Pixel Launcher.)*
* **Siri & System Shortcuts (`v0.2.4`):** Deterministic `SystemActionEngine` supporting all **8** academic actions (`Due today`, `Due tomorrow`, `Next deadline`, `Overdue assignments`, `Open course` with disambiguation, `Search Niku`, `Add personal task` with Tomorrow 5 PM default + confirmation + bounded 64-token idempotency, `Unread academic updates count`), **4** app-icon quick actions (`Search`, `Planner`, `Updates`, `New Task`) with cold/warm `niku://` deep-link routing (`flushPendingDrafts()` + active lockdown/quiz guard), Settings **System Shortcuts** toggle (`systemShortcutsEnabled`), lock-screen privacy redaction, and hard-blocked forbidden actions (grade/feedback queries, completion, submission, protected quiz actions, Live Activities, timers). *(Platform notes: iOS `UIApplicationShortcutItem` quick actions work independently under free provisioning; `Platform/NikuAppIntents.swift` and `Sources/NikuWidget/NikuControlWidgets.swift` compile cleanly via `#if canImport(...)`, while `Metadata.appintents` extraction and Control Center `.appex` embedding require Xcode / paid Apple Developer provisioning. Android static `res/xml/shortcuts.xml` + `<capability>` BII bindings compile cleanly under `compileSdk 34`, while live Google Assistant BII routing requires Play Console App Actions verification.)*
* **Intelligent Downloads & Storage (`v0.2.5`):** Telegram-style seamless resource cache (`ResourceCacheManager` on iOS / `IntelligentResourceCacheManager` on Android) with zero manual download buttons, bulk downloads, Downloads tab, or routine download notifications. Supports `Account/Institution/Course` scope isolation, atomic `.tmp` -> final rename, SHA-256 & byte-size verification, concurrent request deduplication, bounded transient retries, unknown-size byte caps, live network-transition cancellation (`NWPathMonitor` / `ConnectivityManager`), true LRU eviction by `lastAccessedAt` protecting active/minimized viewers and in-flight transfers, archived-course auto-prefetch skip, offline revocation cleanup, PDF full-text index invalidation, and a dedicated **Settings -> Data & Storage** subpage with category breakdown bar, Wi-Fi (`20/100/10/10 MB`) & Mobile (`5/20/5/5 MB`, off by default) limits, `1/2/5/10 GB` or `Unlimited` max cache cap (`5 GB` default), per-course & Clear All controls with protected-bytes reporting, and subtle native haptics. *(Local fixtures & injectable mock transports only; no live Brightspace downloads.)*
* **Verification & Stage Scope (`v0.2.5` + `v0.2.4-demo` / `v0.2.3-demo` / `v0.2.2-demo` / `v0.2.1-demo` / `v0.1.0-demo` baselines):** `v0.1.0-demo` (`ec5b5ae`, **106** Android / **91** Linux Swift tests), `v0.2.1-demo` (`8f28c2f`, `121` Android / `105` Linux Swift tests), `v0.2.2-demo` (`166a604`, PR #7, `147` Android / `130` Linux Swift tests), `v0.2.3-demo` (PR #8, `168` Android / `148` Linux Swift tests), and `v0.2.4-demo` (PR #9, `183` Android / `163` Linux Swift tests) remain intact. **v0.2.5** (`feature/v0.2.5-intelligent-storage`, pending owner review) is verified with **181** Linux Swift unit tests (**20** suites, `0` failures), clean `xtool dev build` (`Niku.app`, **18M**, `28.56s`), **201** Debug + **201** Release Android unit tests (**16** suites, `0` failures, `0` skipped), and clean `assembleDebug` (`app-debug.apk`, **33M**, `30s`). Remaining limitations: local fixtures & injectable mock transports only (no live Brightspace downloads); Siri, Apple Shortcuts, Control Center, WidgetKit `.appex` signing/App Group provisioning (`23M99R2PN2` Free Provisioning + `xtool 1.24.0` `LoadCommands`), `Metadata.appintents` extraction (requires Xcode), and Google Play Console App Actions BII verification; no live Brightspace push/polling or unsupported background execution; Android `widgetCategory="home_screen"` (API 24–34); iOS 60-request pending cap / 14-day morning summary horizon; Android `AlarmManager` Doze/OEM battery limits; platform-dependent unread badge support; the **6** `#if os(iOS)` `ViewerManager` lifecycle tests unexecuted on Linux; formal hardware profiling; deferred iOS `Planner`/`Updates` header refinements; and OEM-dependent Android launcher `AppSearch` surfacing.
* **Shared Task Detail:** Unified detail view from Home, Courses, Planner, Updates, and Search supporting local **Save Draft**, sample attachment picking, simulated assignment submission, discussion replies, Brightspace Web fallback for interactive quizzes, explicit **Respondus LockDown Browser** notices for proctored exams, and **v0.2.2** per-task **Reminder Override** + Snooze controls.
* **Planner (`To-Do` & Swipeable `Calendar`):** Separates local checklist status from Brightspace submission status, defaults **`New Personal Task`** creation to **Tomorrow at 5:00 PM**, and swipes across weekly strips with numeric deadline badges. Persists Planner view preference across launches while resetting `calendarSelectedDate` to Today on each fresh launch.
* **Updates, Advanced Reminders & Native Haptics (`v0.2.2`):** Updates defaults to **`Unread`** on every fresh launch, groups duplicate notifications by `contentKey`, and marks opened items/groups read on navigation. **v0.2.2** extends local scheduling with a dedicated **Notifications & Reminders** Settings subpage, **8:00 AM** customizable Morning Summary (suppressed when 0 unfinished items), per-activity-type offsets (`2h` assignments/discussions, `24h`/`2h` quizzes, `7d`/`24h`/`2h` exams/projects), optional class reminders (off by default), **10:00 PM – 7:00 AM** quiet hours shifting & DST safety, simultaneous `(dueAt, fireAt)` grouping, completion suppression (manual or Brightspace), snooze (`15m`/`30m`/`1h` `< dueAt`), Lock Screen privacy redaction, per-course mute/task overrides, `View activity` / `Snooze` / `Dismiss` OS actions, and a semantic **Native Haptics Foundation** (`Selection`, `Light interaction`, `Success`, `Warning`, `Error`) gated by a persistent **Haptic Feedback** toggle (`true` by default).
* **Settings & Telegram-Style Viewers:** Supports `System / Light / Dark` themes, 8 persistent course accent tokens, real viewer disk cache clearing, and an unlimited logical multi-session **MinimizedViewerBar** + switcher across **PDF**, **Video**, **Document**, and **Web** viewers with bounded background rendering pools and active-quiz close confirmation.

---

## Architecture Summary

| Platform | Tech Stack & Entry Points | Data & State Boundary | Persistence & Viewers |
| :--- | :--- | :--- | :--- |
| **iOS** (`ios/`) | Swift 6.0 (`Package.swift`), SwiftUI, `xtool` (`bundleID: com.niku.app`) | `ios/Sources/Niku/Core/` (`AcademicDataProvider`, `DemoAcademicRepository`, `NikuStore`, `ReminderEngine.swift`, `HapticManager.swift`, `Core/Search/`, `Core/Widgets/`, `Core/SystemShortcuts/`, `Core/Storage/ResourceCacheManager.swift`) + `Sources/NikuWidget/` (`NikuControlWidgets.swift`) + `Platform/` (`PDFKit`, `CoreSpotlight`, `NotificationCenterAdapter.swift`, `NikuAppIntents.swift`, `SystemShortcutsAdapter.swift`, `AppleStorageProviders.swift`) + `UI/` (`NotificationsSettingsView.swift`, `DataStorageSettingsView.swift`, `UI/Search/`) | `ApplicationSupportPersistenceBackend` (`Application Support/Niku/`) + `ResourceCacheManager` / `DiskCacheManager` (`Caches/NikuViewerCache/`); `PDFKit`, `AVKit`, `WKWebView` |
| **Android** (`android/`) | Kotlin, Jetpack Compose Material 3, Gradle (`compileSdk 34`, `minSdk 24`, `applicationId: com.niku.app`) | `android/app/src/main/java/com/niku/app/` (`data/AcademicDataProvider`, `DemoAcademicRepository`, `data/ReminderScheduler.kt`, `data/storage/IntelligentResourceCacheManager.kt`, `state/NikuStateHolder`, `platform/` [`HapticManager.kt`, `ReminderNotificationManager.kt`, `ReminderBroadcastReceiver.kt`], `ui/screens/` [`NotificationsSettingsScreen.kt`, `DataStorageSettingsScreen.kt`], `search/`, `widgets/`, `shortcuts/`, `res/xml/shortcuts.xml`, `pdfbox-android`, `AppSearch`) | `SharedPreferencesPersistenceStore` (`PersistedStateCodec`) + `IntelligentResourceCacheManager` / `NikuCacheManager`; `PdfRenderer` + `pdfbox-android`, `VideoView`, pooled `WebView` (`WebViewPool`) |

---

## Build, Test & Device Quickstart (WSL2 Ubuntu)

Initialize the shared Java, Android SDK, Swift 6, and `xtool` environment from the repository root first:

```bash
source env.sh
```

### Android (Gradle + ADB)

1. **Run unit tests and build debug APK:**
   ```bash
   cd android && ./gradlew test && ./gradlew assembleDebug
   ```
2. **Install onto an attached Android device** (via Wireless Debugging or USB `usbipd`—see [Android Setup](docs/ANDROID_SETUP.md)):
   ```bash
   adb devices
   cd android && ./gradlew installDebug
   ```
   *(If wireless streaming stalls, install directly with `adb install --no-streaming -r android/app/build/outputs/apk/debug/app-debug.apk` as documented in [Android Device Test](docs/ANDROID_DEVICE_TEST.md).)*

### iPhone / iOS (Swift + `xtool` + WSL2 USB)

1. **Run pure-Foundation unit tests on Linux and build `Niku.app`:**
   ```bash
   cd ios && swift test && xtool dev build
   ```
2. **Deploy to a physical iPhone over USB from WSL2:**
   * From **Windows PowerShell (Administrator)**, stop Windows Apple background services (`Get-Process *apple* | Stop-Process -Force`) and attach the iPhone to WSL2 (`usbipd bind --force --busid <BUSID>` and `usbipd attach --wsl --busid <BUSID>`).
   * In **WSL2**, start the ZLP-avoidance `usbmuxd` daemon (required so `.ipa` uploads over `usbipd-win` do not stall) and install via `xtool`:
     ```bash
     ./scripts/start-usbmuxd-wsl-zlp.sh
     cd ios && xtool dev --usb
     ```
   * After installation completes, launch via `pymobiledevice3 developer dvt launch` (when a RemoteXPC DVT tunnel is active) or **tap the Niku app icon directly on the iPhone Home Screen** (see [iOS Setup](docs/IOS_SETUP.md) for iOS `17+ / 27.2` launch notes, `ld64.lld` SDK notes, and 7-day free-team re-signing).

---

## Desktop Preview & Visual Testing

Run focused unit tests (after `source env.sh`):

```bash
cd ios && swift test
cd android && ./gradlew testDebugUnitTest
```

### Android Emulator (Windows Host `D:\Android`)

Launch the WHPX-accelerated Windows Android emulator (`Niku_Pixel8_API34`), deploy from WSL2, capture PNG screenshots, and shut down cleanly (no Windows startup auto-launch):

```bash
./scripts/android-preview-emulator.sh start
./scripts/android-preview-emulator.sh status
./scripts/android-preview-emulator.sh deploy
./scripts/android-preview-emulator.sh screenshot home
./scripts/android-preview-emulator.sh stop
```

### iPhone Desktop Preview (`127.0.0.1` Loopback Only)

After attaching the iPhone via `usbipd` and starting WSL2's ZLP-free `usbmuxd` (`./scripts/start-usbmuxd-wsl-zlp.sh`), run preflight checks and launch a strictly `127.0.0.1`-bound preview (`Ctrl+C` stops the server cleanly):

```bash
./scripts/ios-preview-check.sh
./scripts/ios-preview.sh --open
```

* **Security & Lifecycle:** `scripts/ios-preview.sh` refuses any non-loopback `--bind` address (`127.0.0.1` only; open in Windows **Google Chrome** on iOS `27.2`). Neither preview helper registers Windows boot/startup tasks; always run `./scripts/android-preview-emulator.sh stop` when finished with the Android emulator. See [Android Setup](docs/ANDROID_SETUP.md) and [iOS Setup](docs/IOS_SETUP.md) for full details.

---

## Documentation

* **Stage Handoff & Product Specs:**
  * [Niku Master Handoff](NIKU_MASTER_HANDOFF.md) — Current `v0.2.1` + `v0.1.0-demo` architecture, cross-platform feature map, stage closure limits, and workspace reference
  * [Niku v0.2 Master Product Specification](docs/NIKU_V0.2_MASTER_PRODUCT_SPEC.md) — Approved v0.2.1–v0.2.6 product specification and evidence standards
* **Builds, Tests & Performance:**
  * [Build & Verification Results](docs/BUILD_RESULTS.md) — Current `v0.2.1` test/build metrics, `v0.1.0-demo` (`ec5b5ae`) baseline, PR #5 screenshot artifacts, and physical-device / platform notes
  * [Performance Baseline & Optimizations](docs/PERFORMANCE_BASELINE.md) — Phase 2B.1 diagnostics, completed Phase 2B.2.1–2B.2.4 optimizations, and `v0.1.0-demo` closure status
* **UCM Demo & QA Walkthroughs:**
  * [Demo Verification Checklist](docs/DEMO_VERIFICATION_CHECKLIST.md) — Repeatable presenter and QA walkthrough covering all 5 tabs, v0.2.1 Universal Search & Spotlight, PR #5 UI flows, persistence rules, and viewers
  * [UCM Demo Script](docs/UCM_DEMO_SCRIPT.md) — Walkthrough script and screenshot tour for stakeholder demonstrations
  * [Demo Data Consistency Report](docs/DEMO_DATA_CONSISTENCY_REPORT.md) — Cross-platform parity summary between iOS and Android offline demo fixtures
  * [UCM Institutional Authorization Package](docs/UCM_INSTITUTIONAL_AUTHORIZATION_PACKAGE.md) — UCM IT / Brightspace approval brief and readiness package
* **Brightspace Integration Architecture (Pre-Auth Reference):**
  * [Brightspace API Requirements](docs/BRIGHTSPACE_API_REQUIREMENTS.md) — Demo isolation, Valence scope targets, web/LockDown Browser boundaries, and OAuth/FERPA items
  * [Brightspace API Coverage](docs/BRIGHTSPACE_API_COVERAGE.md) — Feature-to-Valence endpoint mapping and demo vs. target API coverage
  * [Brightspace Sync Strategy](docs/BRIGHTSPACE_SYNC_STRATEGY.md) — Background sync, caching, and due-date delta refresh architecture
  * [Brightspace Quiz Auth Research](docs/BRIGHTSPACE_QUIZ_AUTH_RESEARCH.md) — Assessment session handling, Demo WebView boundaries, and live SSO design notes
* **Environment Setup & Historical Milestone Snapshots:**
  * [Android Environment Setup](docs/ANDROID_SETUP.md) & [iOS Environment Setup](docs/IOS_SETUP.md)
  * Historical bring-up & pre-PR #5 snapshots: [Android Physical Device Test (M1B)](docs/ANDROID_DEVICE_TEST.md), [iOS Deployment Diagnostics (M1C)](docs/IOS_DEPLOYMENT_DIAGNOSTICS.md), [iOS Native UI Audit (Phase 1.9/1.10)](docs/IOS_NATIVE_UI_AUDIT.md)
