#!/usr/bin/env bash
# Preflight diagnostics for iOS desktop preview on Windows 11 + WSL2.
# Inspects host, patched usbmuxd, isolated pymobiledevice3 venv, Windows Chrome/Edge
# HEVC WebCodecs readiness, and attached iOS device capabilities without mutating state.

set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd -- "${SCRIPT_DIR}/.." && pwd)"
VENV_DIR="${NIKU_IOS_PREVIEW_VENV:-/home/arya/.local/share/niku-ios-preview-venv}"
VENV_PY="${VENV_DIR}/bin/python"
VENV_PMD3="${VENV_DIR}/bin/pymobiledevice3"
ZLP_USBMUXD="${ZLP_USBMUXD:-/home/arya/.local/opt/usbmuxd-wsl-zlp/sbin/usbmuxd}"
USBMUX_ADDR="${USBMUXD_SOCKET_ADDRESS:-/var/run/usbmuxd}"

usage() {
    cat <<'EOF'
Usage: scripts/ios-preview-check.sh [--help]

Verify WSL2 + Windows 11 readiness for iOS desktop preview (pymobiledevice3 11.52.1,
patched ZLP-free usbmuxd, DDI/Developer Mode, Windows Chrome HEVC WebCodecs, and
optional fallback preview tools). Never modifies system files or installs packages.
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        -h|--help)
            usage
            exit 0
            ;;
        *)
            echo "Unknown option: $1" >&2
            usage >&2
            exit 2
            ;;
    esac
done

echo "=== Niku iOS Desktop Preview Preflight (WSL2 + Windows 11) ==="
echo "Repo root: ${REPO_ROOT}"
echo "Kernel:    $(uname -srm)"
echo ""

echo "[1/5] Patched ZLP-free usbmuxd & socket check"
if [[ -x "${ZLP_USBMUXD}" ]]; then
    echo "  OK: patched binary present at ${ZLP_USBMUXD}"
    if command -v readelf >/dev/null 2>&1; then
        rpath_line="$(readelf -d "${ZLP_USBMUXD}" 2>/dev/null | grep -E 'RPATH|RUNPATH' || true)"
        [[ -n "${rpath_line}" ]] && echo "  RPATH: ${rpath_line}"
    fi
else
    echo "  WARN: ${ZLP_USBMUXD} not found"
fi

if [[ -S "${USBMUX_ADDR}" ]]; then
    echo "  OK: socket ${USBMUX_ADDR} exists"
else
    echo "  WARN: socket ${USBMUX_ADDR} not found (USB iOS devices unreachable until usbmuxd starts)"
    echo "        Run in another WSL2 terminal: sudo ${REPO_ROOT}/scripts/start-usbmuxd-wsl-zlp.sh"
fi

running_usbmux="$(ps -eo pid=,args= | awk '/usbmuxd/ && !/awk/ {print $0}' || true)"
if [[ -n "${running_usbmux}" ]]; then
    echo "  Running daemon:"
    printf '    %s\n' "${running_usbmux}"
    if grep -q "/tmp/usbmuxd-test" <<<"${running_usbmux}"; then
        echo "  NOTE: usbmuxd is currently running from /tmp/usbmuxd-test (prefer sudo ./scripts/start-usbmuxd-wsl-zlp.sh for persistent use)"
    fi
else
    echo "  WARN: no usbmuxd process running"
fi
echo ""

echo "[2/5] Isolated pymobiledevice3 venv (${VENV_DIR})"
if [[ ! -x "${VENV_PY}" || ! -x "${VENV_PMD3}" ]]; then
    echo "  FAIL: venv not found at ${VENV_DIR}" >&2
    exit 1
fi
# Always override pymobiledevice3's WSL default (127.0.0.1:27015) so it talks to WSL2's ZLP-free socket.
export USBMUXD_SOCKET_ADDRESS="${USBMUX_ADDR}"
"${VENV_PY}" - <<'PY'
import av
import pmd_pytcp
from importlib.metadata import version

hevc = av.codec.Codec("hevc", "r")
print(f"  OK: pymobiledevice3 {version('pymobiledevice3')}")
print(f"  OK: pmd-pytcp {getattr(pmd_pytcp, '__version__', 'installed')} (no-root --userspace tunnel)")
print(f"  OK: PyAV {av.__version__} (decoder={hevc.name}, is_decoder={hevc.is_decoder} -> cross-platform serve-vnc)")
PY
if [[ -c /dev/net/tun ]]; then
    echo "  OK: /dev/net/tun present (kernel tunnel also possible with sudo if ever needed)"
fi
echo "  NOTE: Using USBMUXD_SOCKET_ADDRESS=${USBMUXD_SOCKET_ADDRESS}"
echo ""

echo "[3/5] usbmuxd device listing & pymobiledevice3 doctor"
mux_json="$("${VENV_PMD3}" usbmux list --usb --usbmux "${USBMUX_ADDR}" 2>&1 || true)"
echo "  usbmux list (--usb): ${mux_json}"
"${VENV_PMD3}" doctor 2>&1 | sed 's/^/  /' || true
echo ""

echo "[4/5] Connected iOS device capability assessment"
"${VENV_PY}" - "${USBMUX_ADDR}" <<'PY'
import asyncio
import sys
from packaging.version import Version
from pymobiledevice3 import usbmux
from pymobiledevice3.lockdown import create_using_usbmux
from pymobiledevice3.services.mobile_image_mounter import MobileImageMounterService, image_type_for_device

usbmux_addr = sys.argv[1]

async def main() -> None:
    try:
        devices = await usbmux.list_devices(usbmux_address=usbmux_addr)
    except Exception as exc:
        print(f"  WARN: could not query usbmuxd at {usbmux_addr}: {exc}")
        return
    usb_devices = [d for d in devices if d.is_usb]
    if not usb_devices:
        print("  No iPhone attached via USB right now.")
        print("  To attach from Windows Admin PowerShell:")
        print("    usbipd list")
        print("    usbipd bind --busid <BUSID>        # once")
        print("    usbipd attach --wsl --busid <BUSID>")
        return
    for dev in usb_devices:
        print(f"  USB Device UDID: {dev.serial}")
        try:
            lockdown = await create_using_usbmux(
                serial=dev.serial, autopair=False, usbmux_address=usbmux_addr
            )
        except Exception as exc:
            print(f"    WARN: lockdown connection failed: {exc}")
            continue
        try:
            ver_str = str(lockdown.product_version)
            ptype = lockdown.product_type
            build = getattr(lockdown, "product_build_version", None) or lockdown.all_values.get("BuildVersion", "?")
            paired = lockdown.paired
            print(f"    Model={ptype} iOS={ver_str} Build={build} Paired={paired}")
            if not paired:
                print("    ACTION: Unlock iPhone and tap 'Trust This Computer'")
                continue
            ver = Version(ver_str)
            dev_mode = await lockdown.get_developer_mode_status() if ver.major >= 16 else True
            img_type = image_type_for_device(lockdown)
            mounted = False
            try:
                async with MobileImageMounterService(lockdown=lockdown) as mounter:
                    mounted = await mounter.is_image_mounted(img_type)
            except Exception as exc:
                print(f"    WARN: DDI status probe failed: {exc}")
            print(f"    DeveloperMode={dev_mode}  DDI({img_type}) mounted={mounted}")
            if ver >= Version("27.0"):
                print("    Capability: iOS >= 27.0 -> LIVE mirroring + touch/keyboard supported!")
                print("      Recommended: ./scripts/ios-preview.sh --mode web   (open in Windows Chrome)")
                print("      Alternative: ./scripts/ios-preview.sh --mode vnc   (PyAV RFB on 127.0.0.1:5901)")
                print("      Fallback:    ./scripts/ios-preview.sh --mode screenshots")
            elif ver >= Version("17.0"):
                print("    Capability: iOS 17–26.x -> display serve-web/serve-vnc UNSUPPORTED (< 27.0).")
                print("      USB preview: ./scripts/ios-preview.sh --mode screenshots (view-only DVT loop)")
                print("      Live LAN:    Windows UxPlay AirPlay (view-only, Wi-Fi LAN)")
            else:
                print("    Capability: iOS < 17 -> legacy screenshotr / mounted DMG only")
        finally:
            await lockdown.close()

asyncio.run(main())
PY
echo ""

echo "[5/5] Windows 11 host compatibility & browser/tool check"
if command -v powershell.exe >/dev/null 2>&1; then
    powershell.exe -NoProfile -NonInteractive -InputFormat None -Command '
        $chrome = "C:\Program Files\Google\Chrome\Application\chrome.exe"
        $edge = "C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"
        $usbipd = "C:\Program Files\usbipd-win\usbipd.exe"
        Write-Output ("  usbipd-win:  " + ($(if (Test-Path $usbipd) { "OK ($usbipd)" } else { "NOT FOUND" })))
        Write-Output ("  Chrome:      " + ($(if (Test-Path $chrome) { "OK (supports WebCodecs hev1 out of the box on this host)" } else { "NOT FOUND" })))
        $hevcExt = Get-AppxPackage *HEVC* -ErrorAction SilentlyContinue
        if (Test-Path $edge) {
            if ($hevcExt) {
                Write-Output "  Edge:        OK (Microsoft HEVC extension installed)"
            } else {
                Write-Output "  Edge:        PRESENT, but Microsoft HEVC extension missing -> use Chrome for serve-web"
            }
        }
        $ux = Get-Command uxplay -ErrorAction SilentlyContinue
        Write-Output ("  UxPlay Win:  " + ($(if ($ux) { "installed (" + $ux.Source + ")" } else { "not installed (optional: winget install -e --id leapbtw.uxplay)" })))
        $tvnc = Get-Command vncviewer -ErrorAction SilentlyContinue
        Write-Output ("  VNC viewer:  " + ($(if ($tvnc) { "installed (" + $tvnc.Source + ")" } else { "not on PATH (optional for --mode vnc: winget install -e --id TigerVNC.TigerVNC)" })))
        $wslcfg = Join-Path $env:USERPROFILE ".wslconfig"
        if (Test-Path $wslcfg) {
            $netMode = (Get-Content $wslcfg | Where-Object { $_ -match "networkingMode" } | Select-Object -First 1)
            Write-Output ("  .wslconfig:  " + ($(if ($netMode) { $netMode.Trim() } else { "present (default nat)" })))
        }
    ' </dev/null 2>&1 || echo "  WARN: Windows PowerShell inspection failed"
else
    echo "  INFO: powershell.exe not found (non-WSL Linux host)"
fi
echo ""
echo "Preflight complete. Everything binds strictly to 127.0.0.1 by default."
