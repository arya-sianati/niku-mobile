# Niku — Native Build Proof of Concept & Physical Device Verification (Milestones 1A–1C.2)

This document records the results of compiling native Android and iOS applications for **Project Niku** from the WSL2 Ubuntu development environment (Milestone 1A) and summarizes subsequent physical hardware deployment verification (Milestones 1B and 1C / 1C.2).

---

## 1. Summary of Build Proof of Concept

Both native mobile applications compile successfully on the Linux WSL2 workstation.

| Metric | Android Application | iOS Application |
| :--- | :--- | :--- |
| **Language** | Kotlin 2.0.21 | Swift 6.4.2 |
| **UI Framework** | Jetpack Compose (Material 3) | SwiftUI |
| **Build Tool** | Gradle 8.9 (Gradle Wrapper) | xtool 1.24.0 (SwiftPM + Darwin SDK) |
| **Target Architecture** | ARM64 / x86_64 Android bytecode & DEX | Mach-O 64-bit ARM64 (iOS) |
| **Target Platform** | Android 14 (API 34) | iOS 17.0+ |
| **Build Artifact** | `android/app/build/outputs/apk/debug/app-debug.apk` (9.1 MB) | `ios/xtool/Niku.app` (`Niku` binary + `Info.plist`) |
| **Build Status** | **SUCCESS** (`BUILD SUCCESSFUL in 1m 10s`) | **SUCCESS** (`Build complete in 11.79s`) |
| **Smoke Tests** | **PASSED** (JUnit 4 academic data tests) | **PASSED** (Swift Testing academic data suite) |

---

## 2. Shared Native Feature: Sample Academic Data

Both applications display identical native startup screens presenting core academic entities:

* **Academic Term:** Fall 2026
* **Courses:**
  * `CS 4120`: Mobile Application Development (3 Credits, Grade: A, Dr. Vance)
  * `CS 4300`: Database Systems (3 Credits, Grade: A-, Prof. Sterling)
  * `MATH 3010`: Linear Algebra (3 Credits, Grade: B+, Dr. Chen)
  * `ENGL 2100`: Technical Communication (3 Credits, Grade: A, Prof. Miller)
* **Upcoming Deadlines:**
  * Mobile Proof of Concept — Due Nov 14, 11:59 PM (In Progress)
  * SQL Indexing Benchmark — Due Nov 17, 5:00 PM (Upcoming)
  * Eigenvalues Problem Set — Due Nov 20, 11:59 PM (Upcoming)

---

## 3. Android Build Verification

### Build Command:
```bash
source env.sh
cd android
./gradlew test assembleDebug
```

### Build Output:
* **APK File:** `android/app/build/outputs/apk/debug/app-debug.apk`
* **APK Size:** 9.1 MB
* **DEX Processing:** Multi-DEX merge succeeded without errors.
* **Unit Tests:** `AcademicDataTest` executed 2 tests with 0 failures.

---

## 4. iOS Build Verification (xtool)

### Build Command:
```bash
source env.sh
cd ios
swift test           # Local smoke tests
xtool dev build      # Cross-compilation to iOS arm64 .app bundle
```

### Build Output:
* **App Bundle:** `ios/xtool/Niku.app`
* **Binary:** `ios/xtool/Niku.app/Niku` (`Mach-O 64-bit arm64 executable`)
* **Darwin SDK Slice:** Epoch 4, darwinTools 1.1.0, oam 1.4.1 (Slim SDK)
* **Unit Tests:** Swift Testing suite executed 2 tests in 1 suite with 0 failures.

---

## 5. Physical Device Deployment & Signing Status (Milestones 1B & 1C / 1C.2)

### Android Physical Device Deployment (Milestone 1B)
* **Status:** **PASSED** on Motorola `moto g play - 2024` (Android 14 / API 34, `arm64-v8a`) via `adb install --no-streaming`. See [ANDROID_DEVICE_TEST.md](ANDROID_DEVICE_TEST.md).

### iOS Physical Device Deployment (Milestone 1C / 1C.2)
* **Status:** **PASSED** (USB installation and manual device launch verified on physical iPhone: `ProductType: iPhone18,1`, `ProductVersion: 27.2`, `BuildVersion: 24B119`, `CPUArchitecture: arm64e`, `<UDID>`).
* **Resolved WSL2 / USB Bridge Blockers:**
  1. **`LD_LIBRARY_PATH` library collision:** Resolved by the `/home/arya/.local/bin/xtool` wrapper so `xtool` uses its bundled `libimobiledevice` / `libusbmuxd-2.0.so.7` via `DT_RUNPATH` (`$ORIGIN/../lib`).
  2. **`usbipd-win` bulk-OUT ZLP drop:** Resolved via the reproducible, isolated ZLP-free `usbmuxd 1.1.1` build at `/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd` (`DT_RPATH` = `~/.local/lib/x86_64-linux-gnu`), leaving `/home/arya/.local/bin/usbmuxd` untouched (see [`scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch`](../scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch), [`scripts/build-usbmuxd-wsl-zlp.sh`](../scripts/build-usbmuxd-wsl-zlp.sh), and [`scripts/start-usbmuxd-wsl-zlp.sh`](../scripts/start-usbmuxd-wsl-zlp.sh)).
* **Deployment & Installation Verification:**
  * After stopping Windows `AppleDevices*`, resetting USB, and attaching via `usbipd attach --wsl --busid 1-4`, `idevice_id -l`, `idevicepair validate`, `ideviceinfo` (`TrustedHostAttached: true`), `idevicesyslog`, and `xtool devices --no-wait` all succeeded.
  * `xtool dev --usb` (`XTL_DEBUG_ERRORS=1`) completed `[Unpacking app] 100%`, `[Preparing device] 100%`, `[Provisioning] 100%`, `[Signing] 100%`, `[Packaging] 100%`, `[Connecting] 100%`, `[Installing] 100%`, and `[Verifying] 100%` (`exit 0`, ~4s USB install, `0` `Send ZLP` events, `0` `asyncReadComplete` / `handleMuxInput` / `unhandled payload` errors; `ideviceinfo` remained healthy afterward).
  * `installation_proxy` confirmed `Niku` installed under bundle identifier `XTL-<TEAM_ID>.com.niku.app`.
* **Launch & Runtime Verification:**
  * Programmatic CLI launch (`xtool launch --usb`) failed on iOS `27.2` with `SwiftyMobileDevice.DebugserverClient.Error.unknown` (`com.apple.debugserver.DVTSecureSocketProxy` is unsupported on iOS 17+ / `27.2` without a mounted Developer Disk Image and CoreDevice RemoteXPC tunneling).
  * **Manual Home Screen Launch:** Launching **Niku** directly on the physical iPhone succeeded; user verification confirmed the SwiftUI `Current Courses` and `Upcoming Deadlines` sections and scrolling work properly.
* **Signing Lifecycle:** Signed with a Free Personal Team provisioning profile (`XTL-<TEAM_ID>.com.niku.app`), which expires after **7 days**, enforces a **3 active sideloaded apps** limit per device, and may prompt to revoke/replace an existing `iOS Development` certificate during re-provisioning. Re-sign and reinstall weekly using `./scripts/start-usbmuxd-wsl-zlp.sh` and `cd ios && xtool dev --usb`.

See [IOS_DEPLOYMENT_DIAGNOSTICS.md](IOS_DEPLOYMENT_DIAGNOSTICS.md) and [IOS_SETUP.md](IOS_SETUP.md) for diagnostic details, WSL/Windows restart recovery, and signing instructions.
