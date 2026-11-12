# Niku — Build & Verification Results

This document tracks verified build outputs, automated test runs, QA resolution status, and physical device testing across **Project Niku** (`iOS` via SwiftPM/`xtool` and `Android` via Gradle).

---

## 1. Latest Verification: Milestone 3 (Desktop Preview, UI Polish & Parity on `main` @ `3c7b811`)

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

## 2. Historical Milestone 2: Phases A–E (Post-Fix `main` @ `9b705f5`)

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

## 3. Historical Baseline: Milestones 1A–1C.2 (Initial PoC & Physical Hardware Tests)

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
