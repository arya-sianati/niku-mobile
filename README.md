# Niku

Native **iOS** (Swift 6 / SwiftUI) and **Android** (Kotlin / Jetpack Compose) academic life companion tailored for **University of Central Missouri (UCM)** Brightspace workflows.

> **Current Status (`v0.2.1` Universal Search & Spotlight on `feature/v0.2.1-universal-search`; `v0.1.0-demo` on `main` @ `ec5b5ae`):** Internal offline **Demo Mode** (`InstitutionConfig` configured for **UCM** with fictional student **Jordan Patel**; PRs #1–#5 merged + **v0.2.1 Universal Search & Spotlight** implemented). Zero live Brightspace API calls are executed until official UCM D2L OAuth 2.0 / Valence API authorization is approved.

---

## Core Features

* **Direct Demo Mode Entry:** Opens immediately into **Home** with a subtle **`Demo / Sample Data`** badge and a single provider boundary (`AcademicDataProvider`) ready for future UCM Brightspace integration.
* **Today-First Home:** Opens with a native **Home** header (collapsible `.large` navigation title on iOS; bold `Home` heading on Android), displays **3** **Today Summary** cards (**Overdue**, **Due Today**, **Completed Today**), **Upcoming Deadlines** (up to 5 tasks routing directly to Task Detail/Planner), and favorited **Course Shortcuts**—without class-schedule or updates-stream clutter.
* **Single-Bar Course Navigation & Filtered Activities:** Each course uses one horizontal Apple Mail-style category bar (**Overview**, **Content**, **Activities**, **Grades**, **More**) with nested module/submodule drill-down, **7 activity filters** (**All Activities**, **Incomplete Only**, **Assignments**, **Discussions**, **Quizzes**, **Exams**, **Projects**) tucked into the top-right **3-dot** course options menu when **Activities** is active, weighted grade charts (respecting instructor `classStatsPermitted` restrictions), and course-adaptive **More** tools.
* **Planner & Updates UI Baseline:** Both platforms align **Planner** (**To-Do** without inline check circles; **Calendar** with collapsible `Academic Tasks` and `External Events` sections) and **Updates** (**All** / **Unread**, defaulting to **Unread**). Android uses transparent scrollable headers (`Home`, `Planner`, `Updates`), while iOS retains `.inline` + `.ultraThinMaterial` headers on **Planner** and **Updates** (collapsible/frosted iOS header refinement is **deferred**).
* **Universal Search & Spotlight (`v0.2.1`):** Scroll-aligned search bar on **Home** and **Courses** (collapsing cleanly to a header search icon on scroll) opening a native full-screen search overlay (iOS 26+ Liquid Glass capsule & native `.regularMaterial` fallback + `ContentUnavailableView`; Android Material 3 `surfaceContainerHigh` search header + `BackHandler`) with **7** keyboard-anchored bottom category chips (`All`, `Courses`, `Activities`, `Content`, `Discussions`, `Updates`, `More`), bounded typo tolerance (`<=3`: 0 edits, `4..6`: 1 edit, `>=7`: 2 edits), bidirectional course-code tokenization (`cs4120` <-> `cs 4120`), deterministic local-timezone natural-language queries (`overdue`, `today`, `tomorrow`, `this week`, `next week`, `upcoming`, `unfinished`, `completed`, `unread`), offline **PDF full-text search** (`PDFKit` on iOS; `pdfbox-android:2.0.27.0` on Android) with exact page jump + Prev/Next (`1 / N`) match bar & word-level highlight boxes, Back restoration, and privacy-gated device indexing (`CoreSpotlight` private on-device index on iOS; `androidx.appsearch:1.1.0-alpha03` `LocalStorage` + guarded API 31+ `PlatformStorage` + `ShortcutManagerCompat` dynamic shortcuts on Android, controlled by **Settings -> Device Search Indexing**). Content-first PDF, Document, Web, and Video viewers feature auto-hiding floating toolbars (Liquid Glass on iOS 26+, Material 3 on Android), native Share Sheets, floating PDF page counters, and a Telegram-style minimized viewer bar.
* **Verification & Stage Scope (`v0.2.1` + `v0.1.0-demo` baseline):** `v0.1.0-demo` remains intact on `main` (`ec5b5ae`, **106** Android / **91** Linux Swift tests, owner manual physical-device testing). On `feature/v0.2.1-universal-search`, verified with **121** Debug + **121** Release Android unit tests (**12** suites, `0` failures, `0` warnings), clean `./gradlew assembleDebug` (`33M`), live Light/Dark Android UI verification on `Niku_Pixel8_API34` (API 34), **105** Linux Swift unit tests (**16** suites, `0` failures), and clean `xtool dev build` (`Niku.app`, `15M` binary / `16M` bundle). Pending items remain official UCM Brightspace OAuth authorization, physical iPhone runtime verification (including `CoreSpotlight` / `PDFKit` on-device behavior and the **6** `#if os(iOS)` `ViewerManager` tests), formal hardware profiling, and deferred iOS header refinements.
* **Shared Task Detail:** Unified detail view from Home, Courses, Planner, Updates, and Search supporting local **Save Draft**, sample attachment picking, simulated assignment submission, discussion replies, Brightspace Web fallback for interactive quizzes, and explicit **Respondus LockDown Browser** notices for proctored exams.
* **Planner (`To-Do` & Swipeable `Calendar`):** Separates local checklist status from Brightspace submission status, defaults **`New Personal Task`** creation to **Tomorrow at 5:00 PM**, and swipes across weekly strips with numeric deadline badges. Persists Planner view preference across launches while resetting `calendarSelectedDate` to Today on each fresh launch.
* **Updates & Quiet-Hours Reminders:** Defaults to **`Unread`** on every fresh launch, groups duplicate notifications by `contentKey`, marks opened items/groups read on navigation, and schedules deadline previews respecting **`8:00 AM`** default time and **`10:00 PM – 7:00 AM`** quiet hours.
* **Settings & Telegram-Style Viewers:** Supports `System / Light / Dark` themes, 8 persistent course accent tokens, real viewer disk cache clearing, and an unlimited logical multi-session **MinimizedViewerBar** + switcher across **PDF**, **Video**, **Document**, and **Web** viewers with bounded background rendering pools and active-quiz close confirmation.

---

## Architecture Summary

| Platform | Tech Stack & Entry Points | Data & State Boundary | Persistence & Viewers |
| :--- | :--- | :--- | :--- |
| **iOS** (`ios/`) | Swift 6.0 (`Package.swift`), SwiftUI, `xtool` (`bundleID: com.niku.app`) | `ios/Sources/Niku/Core/` (`AcademicDataProvider`, `DemoAcademicRepository`, `NikuStore`, `Core/Search/` pure-Foundation search engine) + `Platform/` (`PDFKit`, `CoreSpotlight`) + `UI/Search/` | `ApplicationSupportPersistenceBackend` (`Application Support/Niku/`) + `DiskCacheManager` (`Caches/NikuViewerCache/`); `PDFKit`, `AVKit`, `WKWebView` |
| **Android** (`android/`) | Kotlin, Jetpack Compose Material 3, Gradle (`compileSdk 34`, `minSdk 24`, `applicationId: com.niku.app`) | `android/app/src/main/java/com/niku/app/` (`data/AcademicDataProvider`, `DemoAcademicRepository`, `state/NikuStateHolder`, `search/` offline search, `pdfbox-android`, `AppSearch`/`ShortcutManagerCompat`) | `SharedPreferencesPersistenceStore` (`PersistedStateCodec`) + `NikuCacheManager`; `PdfRenderer` + `pdfbox-android`, `VideoView`, pooled `WebView` (`WebViewPool`) |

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
