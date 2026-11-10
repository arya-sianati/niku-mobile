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

When the native Android project is created in subsequent milestones:

1. **Language & Framework:**
   * Kotlin 2.0+ (utilizing the integrated Jetpack Compose compiler)
   * Jetpack Compose with Material 3
2. **Build System:**
   * Gradle Wrapper (`./gradlew`) checked into the repository root
   * Java target compatibility: Java 17 or Java 21 bytecode
3. **Command-Line Builds:**
   * Assemble debug APK: `./gradlew assembleDebug`
   * Run local unit tests: `./gradlew test`
   * Install and run on device: `./gradlew installDebug`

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

## 6. Troubleshooting & Diagnostics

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
