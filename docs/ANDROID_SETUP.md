# Android Development Environment Setup for Niku

This document details the configuration of the native Android development toolchain in the WSL2 Ubuntu 24.04 environment for **Project Niku**.

---

## 1. Toolchain & Installed Components

All developer tooling has been installed in isolated user-space directories (`~/.jdks/` and `~/android-sdk/`) without altering system packages or impacting other projects.

| Component | Version | Installation Location |
| :--- | :--- | :--- |
| **Java JDK** | OpenJDK 21.0.13 LTS (Amazon Corretto 21.0.13.0.11) | `/home/arya/.jdks/corretto-21` |
| **Java Compiler (`javac`)** | 21.0.13 | `/home/arya/.jdks/corretto-21/bin/javac` |
| **Android SDK Root** | API 34 Stack | `/home/arya/android-sdk` |
| **Command-Line Tools** | 22.0 (Google package `15859902_latest`) | `/home/arya/android-sdk/cmdline-tools/latest/bin` |
| **Platform-Tools (`adb`)** | 37.0.1 (ADB 1.0.41) | `/home/arya/android-sdk/platform-tools/adb` |
| **Build-Tools** | 34.0.0 | `/home/arya/android-sdk/build-tools/34.0.0` |
| **SDK Platform** | Android 34 (UpsideDownCake) | `/home/arya/android-sdk/platforms/android-34` |
| **Utilities (`unzip`, `zip`)** | UnZip 6.00 / Zip 3.0 | `/home/arya/.local/bin/` |

---

## 2. Environment Variables

### Persistent Configuration (`~/.bashrc`)
The following configuration has been appended to `/home/arya/.bashrc`:

```bash
# Android & Java Development Environment
export JAVA_HOME="/home/arya/.jdks/corretto-21"
export ANDROID_HOME="/home/arya/android-sdk"
export ANDROID_SDK_ROOT="/home/arya/android-sdk"
export PATH="$HOME/.local/bin:$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
```

### Project-Specific Activation Script (`env.sh`)
From the repository root (`/home/arya/projects/niku-mobile`), activate the toolchain in any subshell:

```bash
source env.sh
```

---

## 3. Verification Commands

Run the following commands to confirm the environment is operating correctly:

```bash
source env.sh
java -version
javac -version
adb version
sdkmanager --list_installed
```

Expected output confirms:
* `openjdk version "21.0.13"`
* `javac 21.0.13`
* `Android Debug Bridge version 1.0.41 (Version 37.0.1-15733141)`
* Installed packages: `build-tools;34.0.0`, `platform-tools`, `platforms;android-34`

---

## 4. Android Development Workflow

Android development builds from the Gradle project inside `android/` (run `source env.sh` from the repository root first):

1. **Language & Framework:**
   * Kotlin `2.0.21` (utilizing the integrated Jetpack Compose compiler)
   * Jetpack Compose with Material 3 (`compileSdk 34`, `minSdk 24`)
2. **Build System:**
   * Gradle Wrapper (`android/gradlew`, Gradle `8.9`, Android Gradle Plugin `8.5.2`) checked into `android/`
   * Java target compatibility: Java 17 (Android Studio JBR 21 / `JAVA_HOME` configured by `env.sh`)
3. **Command-Line Builds (from `android/`):**
   * Assemble debug APK: `cd android && ./gradlew assembleDebug` (outputs `android/app/build/outputs/apk/debug/app-debug.apk`)
   * Run local unit tests: `cd android && ./gradlew test` (or `./gradlew test --rerun-tasks`)
   * Install debug build on connected device/emulator: `cd android && ./gradlew installDebug`

---

## 5. Physical Device Testing & Connectivity

### Option A: Wireless Debugging (Primary)
Available on Android 11+ without USB cables:

1. Connect the phone and the Windows host machine to the **same local Wi-Fi network**.
2. On the Android phone, enable **Developer Options**:
   * *Settings -> About Phone -> Tap "Build Number" 7 times*.
3. Go to *Settings -> System -> Developer Options*:
   * Enable **Wireless Debugging**.
   * Tap into **Wireless Debugging** -> Tap **Pair device with pairing code**.
   * Note the **IP address**, **Pairing Port**, and 6-digit **Wi-Fi pairing code**.
4. Inside WSL2 terminal:
   ```bash
   adb pair <phone-ip>:<pairing-port>
   # Enter the 6-digit code when prompted
   ```
5. On the phone, view the connection port under "IP address & Port", then connect:
   ```bash
   adb connect <phone-ip>:<connection-port>
   adb devices
   ```

> [!NOTE]
> **Network / AP Isolation Warning:**
> Campus, corporate, or hotel Wi-Fi networks (such as networks using `ucmo.local`) frequently enable **Client/AP Isolation**, preventing connected devices from talking to one another. If `adb connect` times out, use Option B or Option C below.

---

### Option B: USB Passthrough via `usbipd-win` (Fallback 1)
Physical USB attachment directly to the WSL2 virtual machine:

1. On the Windows host, install `usbipd-win` (via PowerShell):
   ```powershell
   winget install dorssel.usbipd-win
   ```
2. Connect the phone via USB and enable **USB Debugging** on the device.
3. In PowerShell (Administrator):
   ```powershell
   usbipd list
   # Identify the BUSID corresponding to the Android device
   usbipd bind --busid <BUSID>
   usbipd attach --wsl --busid <BUSID>
   ```
4. Inside WSL2:
   ```bash
   adb devices
   ```
   (Accept the "Allow USB debugging?" prompt on the phone screen).

---

### Option C: Windows Host ADB Bridge (Fallback 2)
If `usbipd` is unavailable, use the Windows host's ADB server:

1. Connect the phone to Windows via USB.
2. In Windows command prompt:
   ```cmd
   adb -a nodaemon server start
   ```
3. Inside WSL2, route ADB client requests to the Windows host gateway (`172.29.96.1`):
   ```bash
   export ADB_SERVER_SOCKET=tcp:172.29.96.1:5037
   adb devices
   ```

---

## 6. Windows-Hosted Android Emulator Preview (`D:\Android`)

To preview the Android UI directly on the Windows 11 desktop without touching limited `C:\` disk space or altering the WSL2 toolchain at `/home/arya/android-sdk`, a minimal standalone Windows Android SDK and AVD are installed on **`D:\Android`**.

### Storage Layout & Hardware Acceleration

| Component | Location / Spec | Notes |
| :--- | :--- | :--- |
| **Windows SDK Root** | `D:\Android\Sdk` | Minimal install: `cmdline-tools;latest` (`23.0`), `platform-tools` (`37.0.1`, matching WSL2 `adb`), `emulator` (`37.2.13`), `system-images;android-34;default;x86_64` |
| **AVD Home & Profile** | `D:\Android\avd\Niku_Pixel8_API34.avd` | Pixel 8 (`1080x2400`, `420dpi`), `hw.ramSize=3072`, `vm.heapSize=512`, `hw.gpu.enabled=yes`, `hw.gpu.mode=auto`, `hw.keyboard=yes`, `disk.dataPartition.size=4096M` |
| **Runtime & Temp State** | `D:\Android\.android`, `D:\Android\tmp` | Keeps `C:\` user profile and `/home/arya/android-sdk` untouched |
| **Acceleration** | Windows **WHPX** + **NVIDIA GeForce GTX 1650 Ti** | `emulator-check.exe accel` passes with WHPX (`10.0.26340`) alongside active WSL2 Hyper-V; launches with `-gpu auto` (Emulator `37.2.13` rejects `-gpu angle_indirect`) |

* **No Windows Boot Auto-Start:** Nothing is registered in Windows startup tasks or services; launch and shut down strictly on demand.

### WSL2 <-> Windows `adb.exe -a` Bridge

`scripts/android-preview-emulator.sh` starts the Windows host ADB server (`D:\Android\Sdk\platform-tools\adb.exe -a -P 5037 nodaemon server`) and the emulator window via `Win32_Process.Create`. From WSL2, `/home/arya/android-sdk/platform-tools/adb` connects automatically over the Windows host gateway IP (resolved from `ip route show default`, e.g., `tcp:172.29.96.1:5037`) using `ADB_SERVER_SOCKET`:

```bash
export ADB_SERVER_SOCKET="tcp:$(ip route show default | awk '{print $3; exit}'):5037"
adb devices -l
```

### Deploying, Screenshotting & Stopping (`scripts/android-preview-emulator.sh`)

```bash
# Start Windows adb -a server + visible emulator and wait for sys.boot_completed=1
./scripts/android-preview-emulator.sh start

# Inspect Windows emulator/ADB processes, TCP :5037 socket, and WSL2 adb status
./scripts/android-preview-emulator.sh status

# Install debug APK (pass --build to run ./gradlew assembleDebug first) and launch Niku
./scripts/android-preview-emulator.sh deploy [--build]

# Capture a PNG screenshot (default dir: ${XDG_STATE_HOME:-$HOME/.local/state}/niku-android-screenshots)
./scripts/android-preview-emulator.sh screenshot [name]

# Gracefully stop Windows emulator(s) (adb.exe emu kill) and shut down Windows adb.exe
./scripts/android-preview-emulator.sh stop
```

Supported flags: `--avd <name>`, `--gpu <mode>`, `--build`, `--out-dir <dir>`, `--dry-run`.

> [!WARNING]
> **Security & Port `5037` Cleanup:**
> `adb.exe -a` binds TCP port **`5037`** (`0.0.0.0:5037`) while active so WSL2 NAT can communicate with the Windows ADB server. Always run `./scripts/android-preview-emulator.sh stop` when finished previewing—it stops `qemu-system-x86_64` gracefully and calls Windows `adb.exe -P 5037 kill-server` so TCP port `5037` is closed completely.

---

## 7. Troubleshooting & Diagnostics

* **ADB unauthorized:** Check the phone screen and tap "Always allow from this computer".
* **ADB server conflict:** Kill running instances and restart:
  ```bash
  adb kill-server
  adb start-server
  ```
* **Verify SDK Manager Licenses:**
  ```bash
  yes | sdkmanager --licenses
  ```
* **Clean temp files:**
  Temporary installation caches can be found at `~/android-sdk/.temp/` and safely purged if needed.
