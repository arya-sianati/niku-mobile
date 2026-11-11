# Niku iOS Deployment Diagnostics (Milestone 1C)

This document records the diagnostic findings from attempting physical iPhone deployment from WSL2 Ubuntu 24.04 using `xtool 1.24.0` and `usbmuxd 1.1.1`.

## Summary

1. **Solved: `xtool devices` `LockdownClient.Error.muxError` under `LD_LIBRARY_PATH`:**
   `env.sh` and `~/.bashrc` prepended `/home/arya/.local/lib/x86_64-linux-gnu` to `LD_LIBRARY_PATH` so `~/.local/bin/idevice*` and `~/.local/bin/usbmuxd` (which lack `RUNPATH`) can resolve their shared libraries. Because glibc prioritizes `LD_LIBRARY_PATH` over ELF `DT_RUNPATH` (`$ORIGIN/../lib`), `xtool` loaded `~/.local`'s older `libimobiledevice-1.0.so.6` alongside `xtool`'s bundled `libusbmuxd-2.0.so.7`, causing `LockdownClient.Error.muxError`.
2. **Resolved up to packaging: Device detection, Lockdown TLS, provisioning, and signing:**
   Isolating `xtool` from `/home/arya/.local/lib/x86_64-linux-gnu` allowed `xtool devices`, `xtool devices --no-wait`, and `xtool dev --usb` to build `Niku.app`, prepare the device over Lockdown TLS, renew the Free Personal Team development certificate, sign, package, and open AFC/installation_proxy channels.
3. **Blocked: `.ipa` upload over WSL2 USB/IP (`usbipd-win` ZLP drop):**
   During `[Connecting] 100%`, transferring the first 128 KiB AFC write fails on the USB/IP bridge because `usbipd-win` drops zero-length packets (ZLPs) after `49152`-byte bulk OUT transfers (`wMaxPacketSize = 512`), causing the iPhone's USB mux driver to reject coalesced `65536`-byte reads (`max = 65535`). Physical installation, launch, and Developer Mode verification did not complete.

---

## Verified Environment & USB State

- **WSL2 Host:** Ubuntu 24.04, `eth0` `172.29.104.30/20` (`nat` mode), `avahi-daemon` `inactive`
- **Toolchain:** Swift `6.4.2`, `xtool 1.24.0`, Darwin SDK (`slim`, `epoch=4,darwinTools=1.1.0,oam=1.4.1`)
- **USB Utilities:** `libimobiledevice 1.3.0` in `~/.local/bin/`, `usbmuxd 1.1.1` in `~/.local/bin/`, `libusb-1.0.27`
- **USB Passthrough (`usbipd-win`):**
  - Initial `usbipd attach --wsl --busid 1-4` failed with `Device busy (exported)` while `AppleDevices`, `AppleMobileDeviceHelper`, `AppleMobileDeviceLauncher`, and `AppleMobileDeviceProcess` were running on Windows (`Get-Service *Apple*` returned empty; Windows Store Apple Devices does not run the legacy TCP port `27015` multiplexer).
  - Stopping those Windows processes and running `usbipd unbind`, `usbipd bind --force`, and `usbipd attach --wsl --busid 1-4` attached `05ac:12a8` to WSL2 (`lsusb` Bus 001 Device 005).
- **`usbmuxd` & `libimobiledevice` Validation (pre-transfer):**
  - Socket `/var/run/usbmuxd` permissions: `srw-rw-rw- 1 root root`.
  - `idevice_id -l` listed 1 connected device.
  - `idevicepair validate` reported `SUCCESS: Validated pairing with device`.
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

## Recommended Next Diagnostics / Paths

Physical iPhone installation from WSL2 over `usbipd-win` remains blocked by the USB/IP ZLP boundary bug without modifying host networking or installing Apple software:

1. **Reset the wedged USB mux state first:** Unplug and reconnect the iPhone (or run `usbipd detach --busid 1-4 && usbipd attach --wsl --busid 1-4` in elevated PowerShell after closing Windows `AppleDevices*` processes), then verify `ideviceinfo` and `xtool devices --no-wait` succeed again.
2. **Test `usbipd-win` version on Windows (`usbipd --version`):** Check whether `usbipd-win` is below the latest release (`4.3+` / `5.x`) and test an update if an upstream ZLP fix is available for Windows WinUSB.
3. **Host/Native Alternative (requires explicit user decision outside current restrictions):**
   - Upstream `xtool#19` recommends either running `xtool` on native Linux/macOS USB (bypassing Windows `usbipd-win`), **or** forwarding Windows port `27015` (which requires legacy Apple Mobile Device Service / iTunes + explicit WSL/firewall port forwarding approval via `USBMUXD_SOCKET_ADDRESS`), **or** testing WSL2 `mirrored` networking + mDNS/Avahi for `xtool install --network` after explicit WSL networking approval.
