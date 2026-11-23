# Niku

Native **iOS** (Swift 6 / SwiftUI) and **Android** (Kotlin / Jetpack Compose) academic life companion tailored for **University of Central Missouri (UCM)** Brightspace workflows.

> **Current Status:** Offline **Demo Mode** (`InstitutionConfig` configured for **UCM** with fictional student **Jordan Patel**). Zero live Brightspace API calls are executed until official UCM D2L OAuth 2.0 / Valence API authorization is approved.

---

## Core Features

* **Direct Demo Mode Entry:** Opens immediately into **Home** with a subtle **`Demo / Sample Data`** indicator and a single provider boundary (`AcademicDataProvider`) ready for future UCM Brightspace integration.
* **Today-First Home:** Displays **Today Summary** cards, **Upcoming Deadlines**, conditional **Remaining Classes Today** (automatically hidden when 0 classes remain), and favorited **Course Shortcuts**—without a cluttered updates stream.
* **Single-Bar Course Navigation:** Each course uses one horizontal Apple Mail-style category bar (**Overview**, **Content**, **Activities**, **Grades**, **More**) with nested module/submodule drill-down, compact activity filtering, weighted grade charts (respecting instructor `classStatsPermitted` restrictions), and course-adaptive **More** tools.
* **Shared Task Detail:** Unified detail view from Home, Courses, Planner, and Updates supporting local **Save Draft**, sample attachment picking, simulated assignment submission, discussion replies, Brightspace Web fallback for interactive quizzes, and explicit **Respondus LockDown Browser** notices for proctored exams.
* **Planner (`To-Do` & Swipeable `Calendar`):** Separates local checklist status from Brightspace submission status, defaults **`New Personal Task`** creation to **Tomorrow at 5:00 PM**, and swipes across weekly strips with numeric deadline badges. Persists Planner view preference across launches while resetting `calendarSelectedDate` to Today on each fresh launch.
* **Updates & Quiet-Hours Reminders:** Defaults to **`Unread`** on every fresh launch, groups duplicate notifications by `contentKey`, marks opened items/groups read on navigation, and schedules deadline previews respecting **`8:00 AM`** default time and **`10:00 PM – 7:00 AM`** quiet hours.
* **Settings & Telegram-Style Viewers:** Supports `System / Light / Dark` themes, 8 persistent course accent tokens, real viewer disk cache clearing, and an unlimited logical multi-session **MinimizedViewerBar** + switcher across **PDF**, **Video**, **Document**, and **Web** viewers with bounded background rendering pools and active-quiz close confirmation.

---

## Architecture Summary

| Platform | Tech Stack & Entry Points | Data & State Boundary | Persistence & Viewers |
| :--- | :--- | :--- | :--- |
| **iOS** (`ios/`) | Swift 6.0 (`Package.swift`), SwiftUI, `xtool` (`bundleID: com.niku.app`) | `ios/Sources/Niku/Core/` (`AcademicDataProvider` protocol, `InstitutionConfig.ucmDefault`, `DemoAcademicRepository`, `NikuStore`, pure Foundation domain engines) | `ApplicationSupportPersistenceBackend` (`Application Support/Niku/`) + `DiskCacheManager` (`Caches/NikuViewerCache/`); `PDFKit`, `AVKit`, `WKWebView` |
| **Android** (`android/`) | Kotlin, Jetpack Compose Material 3, Gradle (`compileSdk 34`, `minSdk 24`, `applicationId: com.niku.app`) | `android/app/src/main/java/com/niku/app/` (`data/AcademicDataProvider` interface, `InstitutionConfig.UCM`, `DemoAcademicRepository`, `state/NikuStateHolder`, `ReminderScheduler`) | `SharedPreferencesPersistenceStore` (`PersistedStateCodec`) + `NikuCacheManager`; `PdfRenderer`, `VideoView`, pooled `WebView` (`WebViewPool`) |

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
   * Tap the **Niku** app icon directly on the iPhone Home Screen to launch (see [iOS Setup](docs/IOS_SETUP.md) for iOS `17+ / 27.2` launch notes and 7-day free-team re-signing).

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

* [Demo Verification Checklist](docs/DEMO_VERIFICATION_CHECKLIST.md) — Repeatable presenter and QA walkthrough covering all 5 tabs, flows, persistence rules, and viewers
* [Brightspace API Requirements](docs/BRIGHTSPACE_API_REQUIREMENTS.md) — UCM IT / Brightspace brief covering demo isolation, Valence scope targets, web/LockDown Browser boundaries, and OAuth/FERPA items
* [Build & Verification Results](docs/BUILD_RESULTS.md) — Verified build outputs, unit test runs, desktop preview checks, and physical hardware test status
* [Android Environment Setup](docs/ANDROID_SETUP.md) & [Android Physical Device Test](docs/ANDROID_DEVICE_TEST.md)
* [iOS Environment Setup](docs/IOS_SETUP.md) & [iOS Deployment Diagnostics](docs/IOS_DEPLOYMENT_DIAGNOSTICS.md)
