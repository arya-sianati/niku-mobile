# iOS Development Environment Setup for Niku

This document details the configuration of the native iOS development toolchain in the WSL2 Ubuntu 24.04 environment using **Swift 6**, **SwiftUI**, and **xtool**.

---

## 1. Toolchain & Installed Components

All developer tooling has been installed in isolated user-space directories without modifying system packages:

| Component | Version | Installation Location |
| :--- | :--- | :--- |
| **Swift Toolchain** | Swift 6.4.2 (Swift 6.4.2-RELEASE) | `/home/arya/.swift/swift-6.4.2` (`~/.swift/current`) |
| **Swift Package Manager** | Swift 6.4.2 | `/home/arya/.swift/current/usr/bin/swift-package` |
| **Language Server (`sourcekit-lsp`)** | Swift 6.4.2 | `/home/arya/.swift/current/usr/bin/sourcekit-lsp` |
| **xtool CLI** | 1.24.0 | `/home/arya/.xtool/xtool-1.24.0` (`~/.xtool/current`) |
| **CLI Wrapper** | `xtool` | `/home/arya/.local/bin/xtool` (filters `~/.local/lib/x86_64-linux-gnu` from `LD_LIBRARY_PATH` before exec'ing `~/.xtool/current/usr/bin/xtool`) |
| **Device Utilities (`libimobiledevice`)** | 1.3.0 (`ideviceinfo`, `idevicepair`, etc.) | `/home/arya/.local/bin/` |
| **USB Multiplexer (`usbmuxd`, stock)** | 1.1.1 | `/home/arya/.local/bin/usbmuxd` (preserved untouched) |
| **USB Multiplexer (`usbmuxd-wsl-zlp`)** | 1.1.1 (WSL2 ZLP-free patch) | `/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd` (`DT_RPATH` = `~/.local/lib/x86_64-linux-gnu`) |
| **WSL2 ZLP Patch & Helpers** | Reproducible build/start scripts | [`scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch`](../scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch), [`scripts/build-usbmuxd-wsl-zlp.sh`](../scripts/build-usbmuxd-wsl-zlp.sh), [`scripts/start-usbmuxd-wsl-zlp.sh`](../scripts/start-usbmuxd-wsl-zlp.sh) |

---

## 2. Environment Activation

### Unified Project Script (`env.sh`)
Activate both Android and iOS toolchains in any subshell:

```bash
source env.sh
```

### Persistent Configuration (`~/.bashrc`)
The environment is persistently added to `~/.bashrc`:

```bash
# Android & Java Development Environment
export JAVA_HOME="/home/arya/.jdks/corretto-21"
export ANDROID_HOME="/home/arya/android-sdk"
export ANDROID_SDK_ROOT="/home/arya/android-sdk"

# Swift & iOS Development Environment
export SWIFT_HOME="/home/arya/.swift/current"
export XTOOL_HOME="/home/arya/.xtool/current"
# Required for ~/.local/bin/idevice* and usbmuxd; note ~/.local/bin/xtool filters this directory out
# so xtool loads its own bundled libimobiledevice/libusbmuxd-2.0.so.7 via DT_RUNPATH ($ORIGIN/../lib).
export LD_LIBRARY_PATH="/home/arya/.local/lib/x86_64-linux-gnu:${LD_LIBRARY_PATH:-}"

export PATH="$HOME/.local/bin:$SWIFT_HOME/usr/bin:$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
```

---

## 3. Verification Commands

Run the following commands to confirm the iOS toolchain operates correctly:

```bash
source env.sh
swift --version
swift package --version
sourcekit-lsp --help
xtool --version
xtool --help
ideviceinfo --version
usbmuxd --version
```

Expected outputs:
* `Swift version 6.4.2 (swift-6.4.2-RELEASE)`
* `Swift Package Manager - Swift 6.4.2`
* `xtool 1.24.0`
* `ideviceinfo 1.3.0`
* `usbmuxd 1.1.1`

---

## 4. Physical iPhone Connection Procedure

Because the iOS Simulator requires the macOS Darwin kernel and cannot run on Linux or WSL2, all testing must be performed on a **physical iPhone**.

### Prerequisites on Windows Host:
`usbipd-win` must be installed on the Windows host to forward USB devices into WSL2:

1. Open PowerShell on Windows (Administrator) and install `usbipd-win`:
   ```powershell
   winget install dorssel.usbipd-win
   ```
2. Restart the terminal or PC if prompted.

### Attaching iPhone to WSL2:
1. Connect the iPhone via USB cable to the PC.
2. Unlock the iPhone screen. If prompted with **"Trust This Computer?"**, tap **Trust** and enter the device passcode.
3. Enable **Developer Mode** on iOS 16+:
   * Go to *Settings -> Privacy & Security -> Developer Mode*.
   * Toggle **Developer Mode** to **On** and follow prompts to reboot the iPhone.
4. On Windows host, open PowerShell (Administrator) and stop Windows Apple Devices background processes (which otherwise lock the USB device with `Device busy (exported)`) before binding and attaching:
   ```powershell
   # Stop Windows Apple Devices processes locking the USB interface
   Get-Process *apple* | Stop-Process -Force

   # List connected USB devices and identify the Apple Mobile Device BUSID (e.g. 1-4)
   usbipd list
   usbipd bind --force --busid <BUSID>
   usbipd attach --wsl --busid <BUSID>
   ```
5. Inside WSL2 terminal (start the isolated ZLP-free `usbmuxd` so `usbipd-win` bulk-OUT transfers do not drop ZLPs during `.ipa` installation):
   ```bash
   source env.sh

   # Optional: check prerequisites without changing running processes
   ./scripts/start-usbmuxd-wsl-zlp.sh --dry-run

   # Start the isolated ZLP-free usbmuxd (/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd)
   ./scripts/start-usbmuxd-wsl-zlp.sh

   # Verify the device is recognized and paired
   idevice_id -l
   idevicepair validate
   ideviceinfo
   xtool devices --no-wait
   ```

### Restore & Reuse After WSL or Windows Restarts:
WSL2 restarts stop background Linux daemons, and Windows restarts or USB unplug/replug events reset `usbipd` passthrough:

1. **Windows PowerShell (Administrator):**
   ```powershell
   Get-Process *apple* | Stop-Process -Force
   usbipd list
   usbipd bind --force --busid <BUSID>
   usbipd attach --wsl --busid <BUSID>
   ```
2. **WSL2 Terminal:**
   ```bash
   source env.sh
   ./scripts/start-usbmuxd-wsl-zlp.sh
   idevice_id -l
   idevicepair validate
   ideviceinfo
   xtool devices --no-wait
   ```
3. **Rebuilding or Reverting `usbmuxd`:**
   * If `/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd` needs to be built or rebuilt (applying [`scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch`](../scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch) without touching `/home/arya/.local/bin/usbmuxd` or system packages):
     ```bash
     ./scripts/build-usbmuxd-wsl-zlp.sh
     ```
   * To switch back to the unmodified stock binary (`/home/arya/.local/bin/usbmuxd`):
     ```bash
     ./scripts/start-usbmuxd-wsl-zlp.sh --original
     ```

---

## 5. Apple Darwin / iOS SDK Installation

> [!NOTE]
> The Darwin SDK (`slim`, `epoch=4,darwinTools=1.1.0,oam=1.4.1`) is installed and active in this environment. The instructions below remain documented for reference or re-installation.

To compile SwiftUI applications for iOS, `xtool` requires the official Apple Darwin SDK slice extracted from an official Xcode archive.

### Requirements:
* **Source:** Official Apple Developer portal: [developer.apple.com/download/all/](https://developer.apple.com/download/all/)
* **Compatible File:** `Xcode.xip` or `Xcode.app` (Xcode 15.x or 16.x)
* **Storage Requirements:**
  * Download file: ~3.5 GB to ~12 GB (depending on Xcode version)
  * Extracted SDK: ~1.5 GB to ~4 GB
  * A `--slim` option is available in `xtool` to discard non-essential headers/assets and minimize disk usage.
* **Licensing:** Apple's Xcode Software License Agreement applies. The archive must be downloaded directly from your Apple Developer account.

### Installation Process:
Once `Xcode.xip` has been downloaded to your system (e.g., placed in `/mnt/c/Users/arya/Downloads/Xcode.xip` or `/home/arya/`):

```bash
# Install the SDK using xtool (using the slim flag to save disk space)
xtool sdk install /path/to/Xcode.xip --slim

# Verify SDK status
xtool sdk status
```

---

## 6. Apple Developer Authentication & Code Signing

Apple requires all binaries executing on physical hardware to be signed with an Apple Developer provisioning profile.

### Signing Modes Available in `xtool`:

#### Mode 1: App Store Connect API Key (Recommended)
* **Account Type:** Paid Apple Developer Program ($99/year).
* **Components:**
  * Issuer ID (UUID from App Store Connect)
  * Key ID (e.g. `ABC123XYZ`)
  * Private key file (`AuthKey_<KeyID>.p8`)
* **Login Command:**
  ```bash
  xtool auth login --mode key
  ```
* **Advantages:** Automated certificate generation, 1-year profile validity, completely headless (no 2FA friction during builds).

#### Mode 2: Apple ID Username & Password (Free Personal Team)
* **Account Type:** Any free personal Apple ID.
* **Login Command:**
  ```bash
  xtool auth login --mode password --username your-apple-id@example.com
  ```
* **Limitations & Signing Behavior:**
  * Provisioning profiles expire after **7 days** — apps must be re-signed and reinstalled weekly.
  * Maximum of **3 active sideloaded apps** per device.
  * Bundle IDs are team-scoped by `xtool` (for example, `XTL-<TEAM_ID>.com.niku.app`).
  * Re-provisioning on a free account may prompt to revoke/replace an existing `iOS Development` certificate.
  * Interactive Two-Factor Authentication (2FA) verification code required during setup.

> [!IMPORTANT]
> Never share your Apple ID password, 2FA codes, or `.p8` private keys with automated agents or commit them to source control. Run `xtool auth login` directly in your terminal when you are ready.

### Building, Installing & Weekly Re-Signing (`xtool dev --usb`)
1. Ensure the iPhone is attached to WSL2 and the isolated ZLP-free `usbmuxd` daemon is running:
   ```bash
   source env.sh
   ./scripts/start-usbmuxd-wsl-zlp.sh
   cd ios
   xtool dev --usb
   ```
   (`XTL_DEBUG_ERRORS=1 xtool dev --usb` prints verbose stage diagnostics from `[Unpacking app] 100%` through `[Installing] 100%` and `[Verifying] 100%`.)
2. **Launching the App on iOS 17+ / `27.2`:**
   * Programmatic CLI launch via `xtool launch --usb` fails on iOS `27.2` with `SwiftyMobileDevice.DebugserverClient.Error.unknown` because `com.apple.debugserver.DVTSecureSocketProxy` is unsupported on iOS 17+ / `27.2` without a mounted Developer Disk Image (`ideviceimagemounter --list` empty) and CoreDevice RemoteXPC tunneling.
   * After `xtool dev --usb` finishes installing, **tap the Niku app icon directly on the iPhone Home Screen** to launch and test it (or use `pymobiledevice3 developer dvt launch` when an active RemoteXPC DVT tunnel is established).
3. **Weekly Re-Signing (Before 7-Day Expiry):**
   * Reconnect the iPhone over USB (stopping Windows `AppleDevices*` processes and running `usbipd attach --wsl --busid <BUSID>`), run `./scripts/start-usbmuxd-wsl-zlp.sh`, and re-run `cd ios && xtool dev --usb`.

---

## 7. iPhone Desktop Preview (`pymobiledevice3` 11.52.1 + WSL2)

For desktop viewing and control of a USB-attached physical iPhone from WSL2 + Windows 11, Niku uses an isolated Python virtual environment running **`pymobiledevice3 11.52.1`** alongside [`scripts/ios-preview-check.sh`](../scripts/ios-preview-check.sh) and [`scripts/ios-preview.sh`](../scripts/ios-preview.sh).

### Isolated Environment & Critical `USBMUXD_SOCKET_ADDRESS` Override

* **Isolated Venv:** `/home/arya/.local/share/niku-ios-preview-venv` (contains `pymobiledevice3 11.52.1`, `pmd-pytcp 0.3.9` for no-root `--userspace` RemoteXPC tunneling, `av 19.0.2` with `hevc` decoder for cross-platform VNC, and `developer_disk_image 0.3.0`; system Python packages are untouched).
* **Critical WSL2 Socket Fix:** On WSL, `pymobiledevice3` defaults `usbmuxd` to Windows TCP `127.0.0.1:27015`, which fails with `ConnectionRefusedError` against our `usbipd-win` + WSL2 ZLP-free daemon. Both preview scripts export **`USBMUXD_SOCKET_ADDRESS=/var/run/usbmuxd`** (and pass `--usbmux /var/run/usbmuxd`) so `pymobiledevice3` talks to WSL2's ZLP-free `/var/run/usbmuxd` socket. Export `USBMUXD_SOCKET_ADDRESS=/var/run/usbmuxd` manually if invoking `pymobiledevice3` directly from the venv.

### Mirroring & Control Capabilities (`iOS 27.2` vs `iOS 17–26`)

| Target iOS Version | Preview Mode | Interaction & Browser Notes |
| :--- | :--- | :--- |
| **iOS `>= 27.0` (e.g. `iOS 27.2`)** | `serve-web` (`--mode web`, default in `auto`) | **Live HEVC WebCodecs stream + PC mouse/touch, drag, keyboard & hardware buttons** without Xcode or WebDriverAgent (auto-mounts Cryptex1 DDI via `mounter auto-mount` over `--userspace` tunnel). Binds `http://127.0.0.1:8080/`. **Use Google Chrome** (supports WebCodecs `hev1` out of the box; **Microsoft Edge on this host lacks the Microsoft HEVC Video Extension**). Audio is disabled (`--no-audio`; AudioToolbox is macOS-only). |
| **iOS `>= 27.0` (e.g. `iOS 27.2`)** | `serve-vnc` (`--mode vnc --decoder av`) | **Live PyAV HEVC-to-BGRA RFB 3.8 server + mouse/touch & keyboard control** without Xcode/WDA on `vnc://127.0.0.1:5901` (connect with any Windows VNC viewer such as TigerVNC; no audio on Linux). |
| **iOS `17–26.x`** | `screenshots` (`--mode screenshots`, fallback in `auto`) | **View-only** periodic PNG browser viewer (`http://127.0.0.1:8080/`) via [`scripts/ios-preview-screenshot-viewer.py`](../scripts/ios-preview-screenshot-viewer.py) using `developer dvt screenshot` (default; no DDI needed on iOS 17+) or `--core-device`. Interactive USB touch injection on iOS `< 27.0` requires building WebDriverAgent with Xcode on macOS. |
| **iOS `17–26.x` (Alternative)** | Windows **UxPlay** AirPlay receiver | Optional wireless **view-only** AirPlay mirroring over local Wi-Fi (`winget install -e --id leapbtw.uxplay`, not pre-installed; running on Windows avoids `.wslconfig` `networkingMode=mirrored` changes). No touch control. |

### Loopback Security & Usage (`scripts/ios-preview-check.sh` / `scripts/ios-preview.sh`)

> [!IMPORTANT]
> **Loopback-Only (`127.0.0.1`) Binding:**
> [`scripts/ios-preview.sh`](../scripts/ios-preview.sh) and [`scripts/ios-preview-screenshot-viewer.py`](../scripts/ios-preview-screenshot-viewer.py) refuse any non-loopback `--bind` address (`0.0.0.0` or LAN IPs). WSL2 `networkingMode=nat` forwards `127.0.0.1` to Windows Chrome/VNC without exposing preview ports to the network, and no Windows startup tasks are registered.

1. Attach the iPhone from Windows PowerShell (Admin) and start WSL2 ZLP-free `usbmuxd` (run without `sudo` so `$HOME` stays `/home/arya` for `STATE_DIR` logs/PID files; the script elevates internally when starting `usbmuxd`):
   ```bash
   ./scripts/start-usbmuxd-wsl-zlp.sh
   ```
2. Run the non-mutating preflight check (verifies ZLP `usbmuxd`, `/var/run/usbmuxd`, venv `pymobiledevice3` + PyAV, `doctor`, attached iOS capabilities, and Windows Chrome/Edge/VNC readiness):
   ```bash
   ./scripts/ios-preview-check.sh
   ```
3. Start desktop preview (press **`Ctrl+C`** in the WSL2 terminal to stop the server and close the tunnel cleanly):
   ```bash
   # Auto-detect iOS version (web on >= 27.0, screenshots on 17–26.x) and open Chrome
   ./scripts/ios-preview.sh --open

   # Explicit modes or offline dry-run check
   ./scripts/ios-preview.sh --mode web --open
   ./scripts/ios-preview.sh --mode vnc
   ./scripts/ios-preview.sh --mode screenshots --open
   ./scripts/ios-preview.sh --mode shot --out ios-screen.png
   ./scripts/ios-preview.sh --mode auto --ios-version 27.2 --dry-run
   ```

---

## 8. Troubleshooting & Diagnostics

* **Windows `usbipd attach` fails with `Device busy (exported)`:**
  Close Windows Apple Devices background processes in elevated PowerShell (`Get-Process *apple* | Stop-Process -Force`) before running `usbipd bind --force --busid <BUSID>` and `usbipd attach --wsl --busid <BUSID>`.
* **Device not detected (`idevice_id -l` empty):**
  Ensure the device is unlocked and attached via `usbipd attach --wsl --busid <BUSID>` from Windows PowerShell, and confirm the daemon is running with `./scripts/start-usbmuxd-wsl-zlp.sh`.
* **`.ipa` upload stalls or fails at `[Connecting] 100%` (`asyncReadComplete, message was too large` / `Mux error (-8)`):**
  Ensure you are running `/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd` via `./scripts/start-usbmuxd-wsl-zlp.sh` rather than stock `/home/arya/.local/bin/usbmuxd`. If the USB mux stream is already wedged, detach and re-attach the USB device in Windows PowerShell (`usbipd detach --busid <BUSID>` then `usbipd attach --wsl --busid <BUSID>`) before restarting `usbmuxd`.
* **`xtool launch --usb` fails with `SwiftyMobileDevice.DebugserverClient.Error.unknown`:**
  Expected on iOS 17+ / `27.2` without a mounted Developer Disk Image and CoreDevice RemoteXPC tunneling; launch **Niku** manually from the iPhone Home Screen after `xtool dev --usb` completes `[Verifying] 100%`.
* **Lockdown error / Pairing failed:**
  Disconnect cable, unlock iPhone, reconnect cable, and tap **"Trust"** on the phone screen. Run `idevicepair pair` and `idevicepair validate` in WSL2.
* **Developer Mode not enabled:**
  On the device, visit *Settings -> Privacy & Security -> Developer Mode*. iOS will not launch custom builds without Developer Mode enabled.
* **SDK status check:**
  Run `xtool sdk status` to check whether Darwin SDK is installed and ready.
* **`ld64.lld` Mach-O SDK `27.2` `LC_BUILD_VERSION` rewrite:**
  The `xtool` / Darwin SDK toolchain links arm64 Mach-O binaries using `/home/arya/.swiftpm/swift-sdks/darwin.artifactbundle/toolset/bin/ld64.lld`, which relies on the toolchain's `LC_BUILD_VERSION` SDK `27.2` rewrite compatibility handling when linking against `iPhoneOS27.2.sdk` on Linux.
* **Linux `swift test` vs `#if os(iOS)` runtime tests:**
  Running `source env.sh && cd ios && swift test` executes **91** cross-platform Swift unit tests across **15** suites on `x86_64-unknown-linux-gnu`. Six additional runtime tests in `Phase2b2ViewerLifecycleTests` (`ios/Tests/NikuTests/NikuTests.swift` L2428–2603: `AVPlayer` teardown, `WKWebView` LRU retention/eviction, and active quiz/form protection) are wrapped in `#if os(iOS)` because they instantiate `UIKit`, `WebKit`, and `AVFoundation`; they compile cleanly under `xtool dev build` (`iPhoneOS27.2.sdk`) and require an iOS Simulator or physical iOS XCTest runner to execute at runtime.
* **Programmatic launch on iOS `17+ / 27.2`:**
  Use `pymobiledevice3 developer dvt launch` only when an active RemoteXPC DVT tunnel is established; otherwise install with `cd ios && xtool dev --usb` and tap the **Niku** app icon directly on the iPhone Home Screen.

For full forensic root-cause details and physical verification logs, see [IOS_DEPLOYMENT_DIAGNOSTICS.md](IOS_DEPLOYMENT_DIAGNOSTICS.md) and [BUILD_RESULTS.md](BUILD_RESULTS.md).
