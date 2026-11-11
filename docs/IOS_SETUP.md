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
| **USB Multiplexer (`usbmuxd`)** | 1.1.1 | `/home/arya/.local/bin/usbmuxd` |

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
4. On Windows host, open PowerShell (Administrator):
   ```powershell
   # List connected USB devices
   usbipd list

   # Identify the BUSID corresponding to Apple Mobile Device (e.g. 1-4)
   usbipd bind --busid <BUSID>
   usbipd attach --wsl --busid <BUSID>
   ```
5. Inside WSL2 terminal:
   ```bash
   # Start the USB multiplexer daemon if not already running
   usbmuxd &

   # Verify the device is recognized
   idevice_id -l
   ideviceinfo
   xtool devices
   ```

---

## 5. Apple Darwin / iOS SDK Installation (Next Step)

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
* **Limitations:**
  * Provisioning profiles expire after **7 days** (apps must be re-signed and reinstalled weekly).
  * Maximum of **3 active sideloaded apps** per device.
  * Interactive Two-Factor Authentication (2FA) verification code required during setup.

> [!IMPORTANT]
> Never share your Apple ID password, 2FA codes, or `.p8` private keys with automated agents or commit them to source control. Run `xtool auth login` directly in your terminal when you are ready.

---

## 7. Troubleshooting & Diagnostics

* **Device not detected (`idevice_id -l` empty):**
  Ensure the device is unlocked and attached via `usbipd attach --wsl --busid <BUSID>` from Windows PowerShell. Run `usbmuxd -f -v` to inspect USB handshakes.
* **Lockdown error / Pairing failed:**
  Disconnect cable, unlock iPhone, reconnect cable, and tap **"Trust"** on the phone screen. Run `idevicepair pair` in WSL2.
* **Developer Mode not enabled:**
  On the device, visit *Settings -> Privacy & Security -> Developer Mode*. iOS will not launch custom builds without Developer Mode enabled.
* **SDK status check:**
  Run `xtool sdk status` to check whether Darwin SDK is installed and ready.
