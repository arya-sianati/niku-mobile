# Niku — Milestone 1A: Native Build Proof of Concept

This document records the results of compiling native Android and iOS applications for **Project Niku** from the WSL2 Ubuntu development environment.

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

## 5. Distinction Between Builds and Physical Device Deployment

> [!IMPORTANT]
> **Compilation vs. Physical Device Deployment:**
> * **Native Compilations:** Both Android and iOS binaries have been successfully compiled, linked, and verified on this workstation.
> * **Physical Device Deployment:** Physical device deployment has **NOT** been performed in this milestone.
> * **Updated WSL2 iOS Device Bridge Diagnostics (Milestone 1C):** The earlier `xtool devices` `LockdownClient.Error.muxError` was caused by `~/.local/lib/x86_64-linux-gnu` in `LD_LIBRARY_PATH` overriding `xtool`'s `DT_RUNPATH` (`$ORIGIN/../lib`), which is now resolved by the `/home/arya/.local/bin/xtool` wrapper (see [IOS_DEPLOYMENT_DIAGNOSTICS.md](IOS_DEPLOYMENT_DIAGNOSTICS.md)). Device detection, signing, and packaging now succeed, while `.ipa` transfer over `usbipd-win` remains blocked at `[Connecting] 100%` by USB/IP ZLP drops (`asyncReadComplete, message was too large (65536 bytes, max = 65535)`).
> * **Signing Status:** The iOS binary is built in unsigned debug mode. Physical device deployment will require Apple code signing configuration in a subsequent milestone.
