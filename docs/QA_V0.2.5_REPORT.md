# NIKU v0.2.5 — Comprehensive QA, Regression & Reliability Report

**Campaign Branch:** `feature/v0.2.5-intelligent-storage` (PR #10)  
**Starting Commit:** `7f1f0658f6205a36805e62d2d30579631a9c8eb5`  
**Scope:** Cross-platform code audit, concurrency & security hardening, full `v0.1.0`–`v0.2.5` regression suites, Android emulator (`Niku_Pixel8_API34`) runtime & UI/accessibility verification, performance profiling, and targeted bug fixes.  
**Unattended Execution Note:** Physical iPhone hardware was unavailable during this campaign; physical iOS runtime verification is explicitly recorded as **Deferred** (not failed). PR #10 was **not** merged and `v0.2.5` was **not** tagged.

---

## 1. Executive Summary

The `v0.2.5` QA, regression, and reliability campaign completed all automated verification, deep architectural/security audits, and Android emulator runtime checks on `feature/v0.2.5-intelligent-storage`:

- **4 high/medium-impact defects (Findings A–D) + 1 Android launcher-slot bug** were identified and fixed across iOS and Android, with regression tests added to both suites (`test19`–`test24` in `IntelligentStorageTests.swift` and `IntelligentResourceCacheTest.kt`).
- **iOS Automated Suite & Build (`source env.sh`):** `swift test` passed **187 tests in 20 suites** (`0` failures, `5.013s`; `163` baseline + `24` `v0.2.5` tests); `xtool dev build` succeeded (`Build complete! (24.42 secs)`, `0` errors, `ios/xtool/Niku.app`).
- **Android Automated Suite & Build (`source env.sh`):** `./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug --console=plain` passed **207 tests in 16 suites** in both Debug and Release (`0` failures, `0` errors, `0` skipped; `183` baseline + `24` `v0.2.5` tests) and built `android/app/build/outputs/apk/debug/app-debug.apk` (**33M**, `BUILD SUCCESSFUL in 19s`).
- **Android Runtime & Profiling (`Niku_Pixel8_API34`, `emulator-5554`):** Verified cold (`2686 ms`) and warm/hot (`167 ms`) launch, `Data & Storage` Settings UI (`449 KB` cached, `75 KB` protected), minimized viewer cache protection during **Clear All Cache**, 5-cycle viewer stress without Activity/View leaks, Home Screen widgets (`5` providers registered, `3` active instances), 4-slot Pixel Launcher quick actions, Dark Mode, `1.3x` font scaling, and clean `logcat` (`0` fatal/ANR/StrictMode errors).

**Merge Readiness Recommendation:** **Ready for Owner Review & Merge of PR #10** (once owner completes deferred physical iPhone runtime check of `Data & Storage` Settings and live `NWPathMonitor` transitions).

---

## 2. Full Test Matrix & Outcomes

| Area / Platform | Verification Method | Result | Notes |
| :--- | :--- | :---: | :--- |
| **iOS Core + `v0.2.5` Storage (`x86_64-linux`)** | `swift test` | **PASS** | `187` tests in `20` suites (`0` failures, `5.013s`) |
| **iOS Native Arm64 Build (`iPhoneOS27.2.sdk`)** | `xtool dev build` | **PASS** | `ios/xtool/Niku.app` (`24.42s`, `0` errors) |
| **Android Debug Unit Tests** | `./gradlew testDebugUnitTest` | **PASS** | `207` tests in `16` suites (`0` failures, `0` errors, `0` skipped) |
| **Android Release Unit Tests** | `./gradlew testReleaseUnitTest` | **PASS** | `207` tests in `16` suites (`0` failures, `0` errors, `0` skipped) |
| **Android Debug APK Build** | `./gradlew assembleDebug` | **PASS** | `app-debug.apk` (`33M`, `BUILD SUCCESSFUL in 19s`) |
| **Android Cold & Hot Launch** | `am start -W` on `Niku_Pixel8_API34` | **PASS** | Cold `2686 ms` (`WaitTime: 2690 ms`), Hot `167 ms` (`WaitTime: 171 ms`) |
| **Android `Data & Storage` + Protected Clear** | Emulator UI + `run-as com.niku.app` disk check | **PASS** | `449 KB` -> `75 KB` protected PDF preserved; `6` unprotected evicted |
| **Android 5-Tab, Search, Reminders Regression** | Emulator UI walkthrough | **PASS** | All 5 tabs, `Syllabus` + `Content` search, Notifications & Reminders |
| **Android Dark Mode & `1.3x` Font Scale** | `cmd uimode night` + `font_scale 1.3` | **PASS** | Clean contrast, zero text clipping or overlap |
| **Android 5-Cycle Viewer Stress & Leak Check** | `dumpsys meminfo` + `gfxinfo` | **PASS** | `Activities: 3 -> 1`, `Views: 31 -> 12` (no Activity/View leak) |
| **Android Home Screen Widgets (`v0.2.3`)** | `dumpsys appwidget` + Launcher capture | **PASS** | `5` providers registered, `3` active (`id=9, 10, 12`) |
| **Android 4-Slot App Icon Quick Actions (`v0.2.4`)** | Pixel Launcher long-press popup | **PASS** | Fixed & verified: `Search Niku`, `Open Planner`, `Academic Updates`, `Add Personal Task` |
| **Android `logcat` Stability Check** | `adb logcat -d` | **PASS** | `0` `AndroidRuntime`, `FATAL`, `ANR in`, or `StrictMode` errors |
| **Physical iPhone Runtime (`v0.2.5`)** | Physical `iPhoneOS` device | **DEFERRED** | Physical iPhone unavailable during unattended campaign |
| **iOS `#if os(iOS)` `ViewerManager` Tests (6)** | Xcode / iOS Simulator | **UNTESTED** | Excluded on Linux host (`swift test`) |
| **iOS `.appex` / Siri / Play Console BII** | Xcode / Paid Apple Dev / Play Console | **BLOCKED / DEFERRED** | Signing/provisioning & external console gates |

---

## 3. Bugs Discovered, Root Causes & Verified Fixes

| ID | Severity | Platform | Root Cause | Fix & Verification |
| :--- | :---: | :--- | :--- | :--- |
| **Finding A** | **High** | Android | `IntelligentResourceCacheManager.revokeAccess()` did not record a monotonic revocation generation when no manifest entry existed yet, allowing an in-flight download for a newly revoked resource to commit after revocation. | Added monotonic `revocationGenerations` tracking plus pre-flight, pre-move, and mutex-guarded commit checks in `IntelligentResourceCacheManager.kt`. Covered by `IntelligentResourceCacheTest.kt` (`test19`–`test24`). |
| **Finding B** | **High** | iOS | `NikuStore.clearAllIntelligentCache()` and `clearCourseCache()` could fail to preserve active/minimized viewer files across both `resourceCacheManager` and legacy `diskCacheDirectoryURL`. | Updated `NikuStore.swift` and `ResourceCacheManager.swift` (`clearUnprotectedLegacyFiles`) to honor `isViewerProtected` and `retiredProtectedFiles` in both stores. Covered by `IntelligentStorageTests.swift` (`test19`–`test24`). |
| **Finding C** | **Medium** | iOS & Android | Local/existing file registration (`registerExistingFile` / `registerLocalFile`) lacked full `.tmp` cleanup, SHA-256/byte-size verification, budget reservation, and revocation checks. | Hardened both `registerExistingFile` (Android) and throwing `registerLocalFile` (iOS) with `.tmp` atomic staging/cleanup, SHA-256/size checks, concurrent `reservedBytes` / `reservedBytesByAttempt` budget checks, and revocation enforcement. |
| **Finding D** | **Medium** | iOS & Android | Viewer PDF/video resolution and seeding wrote to legacy un-managed directories (`cacheDir/niku_pdfs` on Android, bypassing `resourceCacheManager` on iOS), causing Settings double-counting, Main-thread IO (`SettingsScreen`), and unprotected/prematurely deleted version files. | Unified `PdfDemoGenerator.resolveOrGenerateManagedPdf()`, `PdfViewerContent`, `SettingsScreen` (`Dispatchers.IO` + single source of truth), `NikuStore.resolveDemoPDFURL`/`resolveDemoVideoURL`/`cachedResourceURL`, `NativePdfViewerView`/`NativeVideoViewerView`, and `UnifiedViewerPresenter` onto the intelligent cache manager. |
| **Finding E** | **Medium** | Android | Pixel Launcher limits the app-icon long-press popup to **4** shortcut slots, and `NikuAppSearchManager.kt` computed `dynamicBudget = (maxAllowed - 4).coerceAtLeast(0)` (`5 - 4 = 1`), publishing 1 dynamic shortcut that displaced the 4th static quick action (`Add Personal Task`). | Updated `NikuAppSearchManager.kt` (`dynamicBudget = (maxAllowed - 5).coerceAtLeast(0)`) so all 4 static quick actions (`Search Niku`, `Open Planner`, `Academic Updates`, `Add Personal Task`) remain visible while AppSearch indexing stays active. Verified on `Niku_Pixel8_API34`. |

---

## 4. Security & Storage Integrity Audit

- **Path Traversal Prevention:**
  - Android: `IntelligentResourceCacheManager.kt` enforces `sanitizeSegment` (stripping `..` and leading `.`), `sanitizeExtension`, and `resolveSafeCacheFile` canonical path containment checks.
  - iOS: `ResourceCacheModels.swift` / `ResourceCacheManager.swift` enforce `CacheScopeKey.init(from:)` sanitization, `sanitizeExtension`, and `isContained` path containment checks.
- **Atomic Writes & Corrupt Manifest Recovery:** Both platforms write downloads to `.tmp` files, verify SHA-256 and byte-size integrity before atomic rename, and safely clean up corrupt manifests without crashing.
- **Lock-Screen & Shortcut Privacy:** `v0.2.4` lock-screen redaction and `systemShortcutsEnabled` gating remain intact.
- **Zero Live LMS Calls:** Verified zero outbound Brightspace API requests; all sample data comes from local fixtures and injectable mock transports.

---

## 5. Android Runtime Verification & Performance Measurements (`Niku_Pixel8_API34`)

- **Launch Latency:**
  - Cold launch: `TotalTime: 2686 ms`, `WaitTime: 2690 ms`
  - Hot launch: `TotalTime: 167 ms`, `WaitTime: 171 ms`
- **Intelligent Storage & Viewer Protection:**
  - Opening `CS 4120` Syllabus PDF populated `cache/niku_resource_cache/` and `manifest_v1.json` (`3339 B`, `7` PDFs, `449 KB`).
  - Minimizing the PDF and opening **Settings -> Data & Storage** displayed `449 KB` total, `1 open or minimized viewer item(s) (75 KB) are protected from eviction.`, and per-course totals (`CS 4120: 203 KB`, `CS 4300: 188 KB`, `MATH 3010: 57 KB`).
  - Tapping **Clear All Cache** while the PDF remained minimized evicted the 6 unprotected files while preserving `content_item-cs4120-syllabus_v2.pdf` (`77,703 B` / `75 KB`), shrinking `manifest_v1.json` to `507 B` and updating `CS 4120` to `75 KB`. Restoring the minimized PDF and running **Find in PDF** succeeded.
- **5-Cycle Viewer Stress (`dumpsys meminfo` + `dumpsys gfxinfo`):**
  - **Before:** `TOTAL PSS: 123658 KB`, `Java Heap: 20360 KB`, `Native Heap: 35468 KB`, `Views: 31`, `Activities: 3`; `gfxinfo`: `1015 frames, 252 janky (24.83%), 90th: 53ms, 95th: 133ms, 99th: 900ms`.
  - **After:** `TOTAL PSS: 159147 KB`, `Java Heap: 15528 KB`, `Native Heap: 75788 KB`, `Views: 12`, `Activities: 1` (no Activity or View leak); `gfxinfo`: `524 frames, 88 janky (16.79%), 90th: 53ms, 95th: 65ms, 99th: 85ms`.
- **Runtime Screenshots (Artifact Directory):**
  - `qa_v025_data_storage_light.png` — Light Mode `Data & Storage` (`449 KB`, `75 KB` protected)
  - `qa_v025_data_storage_dark.png` — Dark Mode Settings + minimized `CS 4120 Course Syllabus` dock bar
  - `qa_v025_home_widgets.png` — Home Screen `ENGL 2100 Today` & `Updates` widgets
  - `qa_v025_launcher_4_shortcuts_fixed.png` — Pixel Launcher 4-slot popup showing all 4 static quick actions

---

## 6. Remaining Technical Debt & Platform Limitations

1. **Physical iOS Runtime Verification (Deferred):** Physical iPhone was unavailable during this unattended campaign; `Data & Storage` UI, `NWPathMonitor` transitions, and `Niku.app` runtime behavior on `iPhoneOS` await owner verification.
2. **iOS `ViewerManager` & Linux Platform Adapters:** `6` `#if os(iOS)` `ViewerManager` tests and `#if os(iOS)` adapters (`AppleStorageProviders`, `NikuAppIntents`, `SystemShortcutsAdapter`, `NikuWidget`) compile in `xtool dev build` but do not execute on Linux `swift test`.
3. **Apple & Google Signing / Console Gates:** iOS WidgetKit `.appex` signing, App Group provisioning (`23M99R2PN2` Free Provisioning + `xtool 1.24.0` `LoadCommands`), `Metadata.appintents` extraction (Siri/Shortcuts/Control Center), and Google Assistant BII Play Console verification remain deferred pending paid developer provisioning / Xcode / Play Console.
4. **Brightspace OAuth 2.0 / Valence API:** Zero live Brightspace downloads or push notifications until UCM IT API authorization is granted.
