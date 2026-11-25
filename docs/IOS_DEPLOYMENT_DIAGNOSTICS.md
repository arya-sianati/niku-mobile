# Niku iOS Deployment Diagnostics (Milestone 1C / 1C.2)

> **Historical Snapshot (Milestone 1C / 1C.2):** This document is preserved as the initial WSL2 `xtool` / `usbmuxd` bring-up diagnostic record. For current iOS build/signing/preview commands see [iOS Setup](IOS_SETUP.md), and for the current **`v0.1.0-demo`** release baseline (`main` @ `ec5b5ae`, **91** Linux Swift tests + **6** `#if os(iOS)` runtime tests, `13,524,775`-byte `Niku.app`, PR #5 refinements, and the separate record of the project owner's manual physical-device testing), see [Build & Verification Results](BUILD_RESULTS.md) and [Niku Master Handoff](../NIKU_MASTER_HANDOFF.md).

This document records the diagnostic findings, root-cause fixes, and completed physical iPhone deployment verification from WSL2 Ubuntu 24.04 using `xtool 1.24.0` and `usbmuxd 1.1.1`.

## Summary

1. **Solved: `xtool devices` `LockdownClient.Error.muxError` under `LD_LIBRARY_PATH`:**
   `env.sh` and `~/.bashrc` prepended `/home/arya/.local/lib/x86_64-linux-gnu` to `LD_LIBRARY_PATH` so `~/.local/bin/idevice*` and `~/.local/bin/usbmuxd` (which lack `RUNPATH`) can resolve their shared libraries. Because glibc prioritizes `LD_LIBRARY_PATH` over ELF `DT_RUNPATH` (`$ORIGIN/../lib`), `xtool` loaded `~/.local`'s older `libimobiledevice-1.0.so.6` alongside `xtool`'s bundled `libusbmuxd-2.0.so.7`, causing `LockdownClient.Error.muxError`. Resolved via the `/home/arya/.local/bin/xtool` wrapper.
2. **Resolved up to packaging (Milestone 1C): Device detection, Lockdown TLS, provisioning, and signing:**
   Isolating `xtool` from `/home/arya/.local/lib/x86_64-linux-gnu` allowed `xtool devices`, `xtool devices --no-wait`, and `xtool dev --usb` to build `Niku.app`, prepare the device over Lockdown TLS, renew the Free Personal Team development certificate, sign, package, and open AFC/`installation_proxy` channels.
3. **Solved (Milestone 1C.2): `.ipa` upload over WSL2 USB/IP (`usbipd-win` ZLP drop):**
   Stock `usbmuxd 1.1.1` triggered zero-length packets (ZLPs) on `49152`-byte bulk OUT transfers (`wMaxPacketSize = 512`), which `usbipd-win` dropped, causing the iPhone's USB mux driver to reject coalesced `65536`-byte reads (`max = 65535`). A reproducible, isolated `usbmuxd 1.1.1` build ([`usbmuxd-1.1.1-wsl-zlp.patch`](../scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch), [`build-usbmuxd-wsl-zlp.sh`](../scripts/build-usbmuxd-wsl-zlp.sh), [`start-usbmuxd-wsl-zlp.sh`](../scripts/start-usbmuxd-wsl-zlp.sh)) installed to `/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd` eliminates bulk-OUT ZLPs while leaving `/home/arya/.local/bin/usbmuxd` untouched. `xtool dev --usb` (`XTL_DEBUG_ERRORS=1`) completed `[Installing] 100%` and `[Verifying] 100%` (`exit 0`, ~4s USB install, `0` ZLP events, `0` mux errors), and `installation_proxy` confirmed `Niku` installed as `XTL-<TEAM_ID>.com.niku.app`.
4. **Verified Runtime & Known CLI Launch Limitation on iOS `27.2`:**
   Programmatic `xtool launch --usb` failed on iOS `27.2` with `SwiftyMobileDevice.DebugserverClient.Error.unknown` because `com.apple.debugserver.DVTSecureSocketProxy` is unsupported on iOS 17+ / `27.2` without a mounted Developer Disk Image (`ideviceimagemounter --list` empty) and CoreDevice RemoteXPC tunneling. Manual launch directly from the iPhone Home Screen succeeded: the SwiftUI application (`Current Courses` and `Upcoming Deadlines` screens and scrolling) was verified working on the device.

---

## Verified Environment & USB State

- **WSL2 Host:** Ubuntu 24.04, `eth0` `172.29.104.30/20` (`nat` mode), `avahi-daemon` `inactive`
- **Toolchain:** Swift `6.4.2`, `xtool 1.24.0`, Darwin SDK (`slim`, `epoch=4,darwinTools=1.1.0,oam=1.4.1`)
- **USB Utilities:** `libimobiledevice 1.3.0` in `~/.local/bin/`, stock `usbmuxd 1.1.1` in `~/.local/bin/usbmuxd` (preserved untouched), isolated ZLP-free `usbmuxd 1.1.1` in `/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd` (`DT_RPATH` = `~/.local/lib/x86_64-linux-gnu`), `libusb-1.0.27`
- **USB Passthrough (`usbipd-win`):**
  - Initial `usbipd attach --wsl --busid 1-4` failed with `Device busy (exported)` while `AppleDevices`, `AppleMobileDeviceHelper`, `AppleMobileDeviceLauncher`, and `AppleMobileDeviceProcess` were running on Windows (`Get-Service *Apple*` returned empty; Windows Store Apple Devices does not run the legacy TCP port `27015` multiplexer).
  - Stopping those Windows processes and running `usbipd unbind`, `usbipd bind --force`, and `usbipd attach --wsl --busid 1-4` attached `05ac:12a8` to WSL2 (`lsusb` Bus 001 Device 005).
- **`usbmuxd` & `libimobiledevice` Validation:**
  - Socket `/var/run/usbmuxd` permissions: `srw-rw-rw- 1 root root`.
  - After USB reset + `usbipd attach --wsl --busid 1-4` (with Windows `AppleDevices*` stopped), `idevice_id -l` (reporting `<UDID>`), `idevicepair validate` (`SUCCESS: Validated pairing with device`), `ideviceinfo`, `idevicesyslog`, and `xtool devices --no-wait` all succeeded.
  - `ideviceinfo` returned `DeviceClass: iPhone`, `ProductType: iPhone18,1`, `ProductVersion: 27.2`, `BuildVersion: 24B119`, `CPUArchitecture: arm64e`, `PasswordProtected: false`, `TrustedHostAttached: true`.

---

## Root Cause 1: `LD_LIBRARY_PATH` Library Collision & `usbmuxd` Crashes

| Binary | Expected `libimobiledevice` / `libusbmuxd` | Size / Version | Linker Mechanism |
| --- | --- | --- | --- |
| `~/.local/bin/idevice*`, `usbmuxd` | `~/.local/lib/x86_64-linux-gnu/libimobiledevice-1.0.so.6` + `libusbmuxd-2.0.so.6` | `153,712` B / `43,016` B (`1.3.0`) | `LD_LIBRARY_PATH` (no `RUNPATH`) |
| `~/.xtool/current/usr/bin/xtool` | `~/.xtool/xtool-1.24.0/usr/lib/libimobiledevice-1.0.so.6` + `libusbmuxd-2.0.so.7` + `libimobiledevice-glue-1.0.so.0` | `318,745` B / `45,217` B (`2.1.0`) / `88,897` B | `DT_RUNPATH` (`$ORIGIN/../lib`) |

- Because `LD_LIBRARY_PATH` overrides `DT_RUNPATH`, inheriting `/home/arya/.local/lib/x86_64-linux-gnu` forced `xtool` to mix `~/.local`'s `libimobiledevice-1.0.so.6` with `xtool`'s `libusbmuxd-2.0.so.7`, resulting in `LockdownClient.Error.muxError`.
- Under that mismatched state, `/home/arya/.local/bin/usbmuxd` (`1.1.1`) also experienced a `SIGABRT` (`signal 6`, logged in `/var/log/syslog`), leaving a stale `/var/run/usbmuxd` socket (`ECONNREFUSED`) until restarted, and logged `Client died mid-connect, aborting device 1 connection` (`libimobiledevice/usbmuxd#156`).

### Applied Safe Fix

1. Replaced the `/home/arya/.local/bin/xtool` symlink with a POSIX shell wrapper that strips `~/.local/lib/x86_64-linux-gnu` from `LD_LIBRARY_PATH` (preserving any unrelated library paths) before `exec`ing `"${XTOOL_HOME:-$HOME/.xtool/current}/usr/bin/xtool" "$@"`.
2. Updated [env.sh](../env.sh) to guard `LD_LIBRARY_PATH` against duplicate prepending and document why `xtool` must remain isolated from `~/.local/lib/x86_64-linux-gnu`.
3. Verified via `LD_DEBUG=libs` after sourcing `env.sh` that `xtool` resolves `libimobiledevice-1.0.so.6`, `libplist-2.0.so.4`, `libusbmuxd-2.0.so.7`, and `libimobiledevice-glue-1.0.so.0` from `/home/arya/.xtool/xtool-1.24.0/usr/bin/../lib/`, while `idevice_id` and `ideviceinfo` keep working.

---

## Root Cause 2: `usbipd-win` Zero-Length Packet (ZLP) Drop at `[Connecting] 100%`

Running `env -u LD_LIBRARY_PATH XTL_DEBUG_ERRORS=1 xtool dev --usb` passed:

- `Planning...` / `Building for debugging...` (`[3/3] Niku-App-product`, `1.04 secs`)
- `[Unpacking app] 100%`
- `[Preparing device] 100%`
- `[Provisioning] 100%` (after user confirmation to revoke the prior development certificate)
- `[Signing] 100%`
- `[Packaging] 100%`
- `[Connecting] 100%` (Lockdown handshake, AFC port `52293`, and `installation_proxy` port `52295` opened; initial `55`, `65`, and `73` byte AFC control exchanges succeeded)

At `19:46:22.171`, `xtool` wrote the first 128 KiB (`131,072`-byte) AFC payload on `sport=17 dport=52293`. `usbmuxd 1.1.1` chunked it at `USB_MTU = 49152` (an exact multiple of `wMaxPacketSize = 512`):

- `len=49116` + 36B header (`49152` B URB) -> `Send ZLP` (`0`-byte URB)
- `len=49116` + 36B header (`49152` B URB) -> `Send ZLP` (`0`-byte URB)
- `len=32840` + 36B header (`32876` B URB)

Because Windows USB/IP passthrough (`dorssel/usbipd-win#867`, `#924`, `#959`; `xtool-org/xtool#19`) drops/does not honor the `0`-byte ZLP boundary across bulk OUT transfers, the iPhone's USB mux endpoint concatenated consecutive transfers and rejected them:

```text
[19:46:22.173][1] device_control_input: ERROR (on device): asyncReadComplete, message was too large (65536 bytes, max = 65535)
[19:46:22.175][1] device_control_input: ERROR (on device): asyncReadComplete, message was too large (65536 bytes, max = 65535)
[19:46:22.175][1] device_control_input: ERROR (on device): handleMuxInput expected 0 bytes, received 108
```

Total bytes sent: `49152 + 49152 + 32876 = 131,180 = 65536 + 65536 + 108`.

### Post-Failure State

After the malformed USB mux read, the iPhone's USB mux stream began returning `device_control_input: Got unhandled payload type 4`, leaving subsequent connections to `lockdownd` failing after timeout with `Mux error (-8)` (`ideviceinfo`) / `LockdownClient.Error.muxError` (`xtool devices`) until the USB connection is detached/reattached or replugged.

---

## Applied Fix for Root Cause 2: Reproducible Isolated ZLP-Free `usbmuxd 1.1.1`

To resolve the `usbipd-win` bulk-OUT ZLP drop permanently without relying on `/tmp` artifacts, modifying host networking, installing legacy Windows Apple services, or altering `/home/arya/.local/bin/usbmuxd`, a reproducible isolated `usbmuxd 1.1.1` build and startup workflow was added under `scripts/`:

1. **Patch — [`scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch`](../scripts/patches/usbmuxd-1.1.1-wsl-zlp.patch):**
   - `src/usb.h`: Lowers `USB_MTU` from `49152` (exact multiple of `wMaxPacketSize = 512`) to `16383`.
   - `src/usb.h` / `src/usb.c`: Adds `usb_get_max_packet_size()` to inspect the active bulk endpoint's `wMaxPacketSize`.
   - `src/device.c`: Updates `device_client_process()` so any TCP read whose framed length `(mux_header_size + sizeof(struct tcphdr) + size)` is divisible by `wMaxPacketSize` is split into `(size - 1) + 1` valid TCP mux segments, preventing bulk-OUT ZLPs even on smaller or tail reads.
   - `src/utils.h` / `src/utils.c`: Fixes the duplicate `enum plist_format_t` definition for `libplist-dev 2.3.0`.
2. **Build Script — [`scripts/build-usbmuxd-wsl-zlp.sh`](../scripts/build-usbmuxd-wsl-zlp.sh):**
   - Builds the patched `usbmuxd 1.1.1` and installs the isolated binary to `/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd` with `DT_RPATH` set to `~/.local/lib/x86_64-linux-gnu`.
   - Leaves `/home/arya/.local/bin/usbmuxd` and system packages untouched.
3. **Startup / Restore Helper — [`scripts/start-usbmuxd-wsl-zlp.sh`](../scripts/start-usbmuxd-wsl-zlp.sh):**
   - Starts the isolated `/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd` daemon after WSL or Windows restarts.
   - `--dry-run`: Verifies prerequisites without altering active processes.
   - `--original`: Switches back to `/home/arya/.local/bin/usbmuxd`.

---

## Milestone 1C.2 Physical Deployment Verification

After resetting the USB connection, stopping Windows `AppleDevices*` processes, re-attaching via `usbipd attach --wsl --busid 1-4`, and running the ZLP-free `usbmuxd`:

1. **Device Connectivity & Pairing:**
   - `idevice_id -l` (`<UDID>`), `idevicepair validate`, `ideviceinfo` (`ProductType: iPhone18,1`, `ProductVersion: 27.2`, `BuildVersion: 24B119`, `CPUArchitecture: arm64e`, `TrustedHostAttached: true`), `idevicesyslog`, and `xtool devices --no-wait` all succeeded.
2. **USB Deployment (`xtool dev --usb` with `XTL_DEBUG_ERRORS=1`):**
   - Completed all stages cleanly: `[Unpacking app] 100%` -> `[Preparing device] 100%` -> `[Provisioning] 100%` -> `[Signing] 100%` -> `[Packaging] 100%` -> `[Connecting] 100%` -> `[Installing] 100%` -> `[Verifying] 100%`.
   - Exited with code `0` (~4s USB install).
   - Logged `0` `Send ZLP` events and `0` `asyncReadComplete` / `handleMuxInput` / `unhandled payload` errors in `usbmuxd`.
   - `ideviceinfo` remained healthy after installation (USB mux stream did not wedge).
3. **Installed App Verification:**
   - `installation_proxy` confirmed `Niku` installed on the device under team-scoped bundle identifier `XTL-<TEAM_ID>.com.niku.app`.

---

## Root Cause 3: `xtool launch --usb` Failure on iOS `27.2` vs. Manual Launch

- **Programmatic CLI Launch Failed:** Running `xtool launch --usb` failed on iOS `27.2` with `SwiftyMobileDevice.DebugserverClient.Error.unknown`. On iOS 17+ / `27.2`, the legacy `com.apple.debugserver.DVTSecureSocketProxy` lockdown service is unsupported without a mounted Developer Disk Image (`ideviceimagemounter --list` empty) and CoreDevice RemoteXPC tunneling.
- **Manual Launch Succeeded:** Launching **Niku** directly from the iPhone Home Screen succeeded. User verification on the physical device confirmed the SwiftUI application renders properly (`Current Courses` and `Upcoming Deadlines` sections) and scrolls smoothly.

---

## Signing Lifecycle, Weekly Re-Signing & Restart Recovery

### Free Apple Account Signing Constraints
- **7-Day Provisioning Expiration:** Free Personal Team provisioning profiles expire after **7 days**; the app must be re-signed and reinstalled weekly by reconnecting USB (starting the isolated daemon via `./scripts/start-usbmuxd-wsl-zlp.sh`) and running `cd ios && xtool dev --usb`.
- **Certificate & App Limits:** Re-provisioning on a free account may prompt to revoke/replace an existing `iOS Development` certificate, enforces a **3 active sideloaded apps** limit per device, and scopes bundle IDs (`XTL-<TEAM_ID>.com.niku.app`).

### Restore & Reuse After WSL or Windows Restarts
1. **Windows PowerShell (Administrator):**
   ```powershell
   Get-Process *apple* | Stop-Process -Force
   usbipd list
   usbipd bind --force --busid <BUSID>
   usbipd attach --wsl --busid <BUSID>
   ```
2. **WSL2 Terminal:**
   ```bash
   ./scripts/start-usbmuxd-wsl-zlp.sh --dry-run   # Optional prerequisite check
   ./scripts/start-usbmuxd-wsl-zlp.sh             # Start isolated ZLP-free usbmuxd
   idevice_id -l
   idevicepair validate
   ideviceinfo
   xtool devices --no-wait
   ```
   - To rebuild the isolated binary (if missing or after updates): `./scripts/build-usbmuxd-wsl-zlp.sh`
   - To revert to the original stock `usbmuxd` (`/home/arya/.local/bin/usbmuxd`): `./scripts/start-usbmuxd-wsl-zlp.sh --original`

See [IOS_SETUP.md](IOS_SETUP.md) for full setup and weekly re-signing instructions, and [BUILD_RESULTS.md](BUILD_RESULTS.md) for the consolidated Milestone 1A–1C.2 build and deployment status.
