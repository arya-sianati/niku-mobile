# Niku Mobile — Android Physical Device Test Report (Milestone 1B)

> **Historical Snapshot (Milestone 1B):** This document is preserved as the original Milestone 1B physical device bring-up record. For the current **`v0.1.0-demo`** release baseline (`main` @ `ec5b5ae`, **106** Android unit tests in `11` suites, `15,272,268`-byte debug APK, PR #5 UI updates, emulator/device screenshot captures, and the separate record of the project owner's manual physical-device testing), see [Build & Verification Results](BUILD_RESULTS.md) and [Niku Master Handoff](../NIKU_MASTER_HANDOFF.md).

This document records the physical Android hardware deployment and runtime validation of the Niku debug application (`com.niku.app`) built in Milestone 1A.

## Test Environment & Target Device

- **Device Model:** Motorola `moto g play - 2024` (device codename: `fogona`)
- **Operating System:** Android 14 (API 34)
- **CPU ABI:** `arm64-v8a`
- **APK Artifact:** `android/app/build/outputs/apk/debug/app-debug.apk` (9,478,407 bytes)
- **Host Environment:** Ubuntu 24.04 on WSL2 using `env.sh` (`JAVA_HOME` Corretto 21, Android SDK Platform-Tools / ADB `1.0.41`)

*(Device serial numbers and local network addresses are intentionally omitted.)*

## ADB Connectivity Findings

1. **Wireless Debugging over Windows Mobile Hotspot (WSL2 NAT):**
   - Wireless pairing and connection attempts timed out / failed with `protocol fault` from WSL2 because Windows isolates the Mobile Hotspot adapter from the WSL2 NAT virtual switch.
   - No WSL networking or host firewall configurations were modified.
2. **USB Debugging Fallback (`usbipd-win` + WSL2 udev):**
   - Connected the handset via USB and forwarded the device into WSL2 using `usbipd-win` (`usbipd bind --force --busid <busid>` followed by `usbipd attach --wsl --busid <busid>`).
   - Configured `/etc/udev/rules.d/51-android.rules` in WSL2 for Motorola USB vendor ID `22b8` (`GROUP="plugdev"`, `MODE="0666"`) and authorized the RSA debugging prompt on the device, bringing `adb devices -l` to an authorized `device` state.
3. **APK Installation Behavior over `usbipd-win`:**
   - Standard streamed `adb install` stalled during transfer over the USB/IP bridge.
   - Using push install (`adb install --no-streaming -r android/app/build/outputs/apk/debug/app-debug.apk`) resolved the stall immediately (`1 file pushed, 0 skipped`, `9478407 bytes in 0.183s` at `49.5 MB/s`, `Success`).

## Functional Verification Results

| Check | Command / Method | Result |
| :--- | :--- | :--- |
| **APK Installation** | `adb install --no-streaming -r android/app/build/outputs/apk/debug/app-debug.apk` | **Pass** — Push install completed (`Success`) |
| **Initial Cold Launch** | `adb shell am start -W -n com.niku.app/.MainActivity` | **Pass** — `Status: ok`, `LaunchState: COLD`, `TotalTime: 2747` ms, `WaitTime: 2759` ms (PID `17471`) |
| **Native UI Rendering & Mock Data** | `uiautomator dump` on active screen (`androidx.compose.ui.platform.ComposeView`) | **Pass** — Verified `"Niku"` top bar, `"Academic Life Manager • Fall 2026"`, `"Current Courses"` (`CS 4120`, `CS 4300`, `MATH 3010`, `ENGL 2100`), and `"Upcoming Deadlines"` (`Mobile Proof of Concept`, `SQL Indexing Benchmark`) |
| **Clean Close (`force-stop`)** | `adb shell am force-stop com.niku.app` + `adb shell pidof com.niku.app` | **Pass** — Process terminated cleanly (`none`) |
| **Clean Reopen** | `adb shell am start -W -n com.niku.app/.MainActivity` + `pidof` + UI dump | **Pass** — `Status: ok`, `LaunchState: COLD`, `TotalTime: 1448` ms, `WaitTime: 1465` ms (new PID `18548`); full dashboard UI rendered |
| **Runtime Stability (`logcat`)** | `adb logcat -d --pid=<pid> '*:W'` and fatal/crash filters across both runs | **Pass** — Zero `FATAL EXCEPTION`s, zero crashes, zero unhandled exceptions in `com.niku.app` |

### `logcat` Notes

- Filtering `adb logcat -d` for `com.niku.app` (`PID 17471` initial launch + background/foreground transition, and `PID 18548` cold relaunch) showed no Java/Kotlin exceptions or crashes.
- Only benign debug/framework messages were logged for `com.niku.app`:
  - `SnapshotStateList` ART lock-verification warnings (`non-optimized dex code` in the debug APK)
  - `W OpenGLRenderer: Unknown dataspace 0`
  - `E OpenGLRenderer: Unable to match the desired swap behavior.` (benign Android 14 surface warning; app remained responsive and rendered normally)

## Summary & Remaining Blockers

- **Android Milestone 1B:** Complete. No Android application code changes were required.
- **Pre-existing / Out-of-Scope Items:**
  - Live D2L Brightspace authentication and API integration remain unimplemented (scheduled for a future milestone).
  - iOS physical device deployment (`xtool`) remains separate from this milestone.
