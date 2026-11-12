# Niku — Build & Verification Results

This document tracks verified build outputs, automated test runs, QA resolution status, and physical device testing across **Project Niku** (`iOS` via SwiftPM/`xtool` and `Android` via Gradle).

---

## 1. Latest Verification: Milestone 2 / Phases A–E (Post-Fix `main` @ `9b705f5`)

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

## 2. Historical Baseline: Milestones 1A–1C.2 (Initial PoC & Physical Hardware Tests)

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
