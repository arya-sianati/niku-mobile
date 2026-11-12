#!/usr/bin/env bash
# Launch an iOS desktop preview session from WSL2 strictly bound to 127.0.0.1.
# Defaults USBMUXD_SOCKET_ADDRESS=/var/run/usbmuxd so pymobiledevice3 uses WSL2's
# ZLP-free usbmuxd rather than Windows' 127.0.0.1:27015.

set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd -- "${SCRIPT_DIR}/.." && pwd)"
VENV_DIR="${NIKU_IOS_PREVIEW_VENV:-/home/arya/.local/share/niku-ios-preview-venv}"
VENV_PY="${VENV_DIR}/bin/python"
VENV_PMD3="${VENV_DIR}/bin/pymobiledevice3"
VIEWER_PY="${SCRIPT_DIR}/ios-preview-screenshot-viewer.py"
USBMUX_ADDR="${USBMUXD_SOCKET_ADDRESS:-/var/run/usbmuxd}"

MODE="auto"
BIND_HOST="127.0.0.1"
PORT=""
UDID=""
OUT_FILE=""
TUNNEL_ARG=""
USE_TUNNEL=0
DO_MOUNT=1
OPEN_CHROME=0
DRY_RUN=0
DRY_IOS_VERSION=""
INTERVAL="1.5"
SCREENSHOT_ENGINE="dvt"

usage() {
    cat <<'EOF'
Usage: scripts/ios-preview.sh [OPTIONS]

Launch a localhost-only (127.0.0.1) desktop preview for a USB-attached iPhone.

Modes (--mode):
  auto         Detect iOS version: uses 'web' on iOS >= 27.0, 'screenshots' on iOS 17–26.x
  web          Live interactive HEVC WebCodecs browser mirror + touch/keyboard (iOS >= 27.0)
               Binds 127.0.0.1:8080; open in Windows Google Chrome (Edge lacks HEVC ext)
  vnc          Live interactive PyAV-decoded RFB/VNC mirror + touch/keyboard (iOS >= 27.0)
               Binds 127.0.0.1:5901; connect with any Windows VNC viewer
  screenshots  View-only periodic PNG viewer on 127.0.0.1:8080 (works on iOS 17–18 and 27.2)
  shot         Capture a single PNG screenshot and exit (DVT by default, or --core-device)

Options:
  --mode <MODE>           auto | web | vnc | screenshots | shot (default: auto)
  --bind <HOST>           Must remain loopback (127.0.0.1 or localhost)
  --port <PORT>           Override default port (web/screenshots: 8080, vnc: 5901)
  --udid <UDID>           Target device UDID (defaults to first USB device)
  --tunnel <UDID>         Use existing tunneld tunnel (default: no-root --userspace)
  --out <PATH>            Output PNG path for --mode shot
  --interval <SEC>        Refresh interval for --mode screenshots (default: 1.5)
  --core-device           For --mode screenshots/shot: use CoreDevice screen-capture (needs DDI)
  --no-mount              Skip automatic 'mounter auto-mount' before streaming
  --open                  Open http://127.0.0.1:<port>/ in Windows Chrome (web/screenshots)
  --dry-run               Print preflight & exact commands without running the server
  --ios-version <VER>     Optional version hint when using --mode auto --dry-run offline
  -h, --help              Show this help message
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --mode)
            MODE="${2:?missing value for --mode}"
            shift 2
            ;;
        --bind)
            BIND_HOST="${2:?missing value for --bind}"
            shift 2
            ;;
        --port)
            PORT="${2:?missing value for --port}"
            shift 2
            ;;
        --udid)
            UDID="${2:?missing value for --udid}"
            shift 2
            ;;
        --tunnel)
            if [[ $# -lt 2 ]]; then
                echo "Missing value for --tunnel (pass '' to auto-select from tunneld)" >&2
                exit 2
            fi
            USE_TUNNEL=1
            TUNNEL_ARG="$2"
            shift 2
            ;;
        --out)
            OUT_FILE="${2:?missing value for --out}"
            shift 2
            ;;
        --interval)
            INTERVAL="${2:?missing value for --interval}"
            shift 2
            ;;
        --core-device)
            SCREENSHOT_ENGINE="core-device"
            shift
            ;;
        --no-mount)
            DO_MOUNT=0
            shift
            ;;
        --open)
            OPEN_CHROME=1
            shift
            ;;
        --dry-run)
            DRY_RUN=1
            shift
            ;;
        --ios-version)
            DRY_IOS_VERSION="${2:?missing value for --ios-version}"
            shift 2
            ;;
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

case "${MODE}" in
    auto|web|vnc|screenshots|shot) ;;
    *)
        echo "Invalid --mode: ${MODE}" >&2
        exit 2
        ;;
esac

if [[ "${BIND_HOST}" != "127.0.0.1" && "${BIND_HOST}" != "localhost" ]]; then
    echo "Security check: refusing non-loopback --bind '${BIND_HOST}'. Only 127.0.0.1/localhost is permitted." >&2
    exit 2
fi
BIND_HOST="127.0.0.1"

if [[ ! -x "${VENV_PY}" || ! -x "${VENV_PMD3}" ]]; then
    echo "Isolated pymobiledevice3 venv missing at ${VENV_DIR}" >&2
    exit 1
fi

export USBMUXD_SOCKET_ADDRESS="${USBMUX_ADDR}"
export PYMOBILEDEVICE3_USBMUX="${USBMUX_ADDR}"
[[ -n "${UDID}" ]] && export PYMOBILEDEVICE3_UDID="${UDID}"

detect_usb_device() {
    "${VENV_PY}" - "${USBMUX_ADDR}" "${UDID}" <<'PY'
import asyncio
import json
import sys
from pymobiledevice3 import usbmux
from pymobiledevice3.lockdown import create_using_usbmux

usbmux_addr = sys.argv[1]
want_udid = sys.argv[2] or None

async def main() -> int:
    devices = await usbmux.list_devices(usbmux_address=usbmux_addr)
    usb = [d for d in devices if d.is_usb]
    if want_udid:
        usb = [d for d in usb if d.matches_udid(want_udid)]
    if not usb:
        return 1
    dev = usb[0]
    lockdown = await create_using_usbmux(
        serial=dev.serial, autopair=False, usbmux_address=usbmux_addr
    )
    try:
        print(json.dumps({
            "udid": dev.serial,
            "product_type": lockdown.product_type,
            "product_version": str(lockdown.product_version),
            "paired": bool(lockdown.paired),
        }))
    finally:
        await lockdown.close()
    return 0

raise SystemExit(asyncio.run(main()))
PY
}

version_ge_27() {
    "${VENV_PY}" - "$1" <<'PY'
import sys
from packaging.version import Version
raise SystemExit(0 if Version(sys.argv[1]) >= Version("27.0") else 1)
PY
}

DEVICE_VER="${DRY_IOS_VERSION}"
if [[ ${DRY_RUN} -eq 0 || "${MODE}" == "auto" ]]; then
    if [[ ${DRY_RUN} -eq 1 && -n "${DRY_IOS_VERSION}" ]]; then
        :
    else
        if [[ ! -S "${USBMUX_ADDR}" && "${USBMUX_ADDR}" == /* ]]; then
            echo "usbmuxd socket not found at ${USBMUX_ADDR}." >&2
            echo "Start patched ZLP-free usbmuxd first: sudo ${REPO_ROOT}/scripts/start-usbmuxd-wsl-zlp.sh" >&2
            exit 1
        fi
        if ! dev_info="$(detect_usb_device 2>/dev/null)"; then
            echo "No paired USB iOS device detected at ${USBMUX_ADDR}." >&2
            echo "Attach iPhone via Windows usbipd-win and run: ${SCRIPT_DIR}/ios-preview-check.sh" >&2
            exit 1
        fi
        read -r DET_UDID DET_TYPE DET_VER DET_PAIRED < <(
            "${VENV_PY}" -c 'import json,sys; d=json.loads(sys.stdin.read()); print(d["udid"], d["product_type"], d["product_version"], d["paired"])' <<<"${dev_info}"
        )
        echo "Detected ${DET_TYPE} (iOS ${DET_VER}, UDID=${DET_UDID}, paired=${DET_PAIRED})"
        if [[ "${DET_PAIRED}" != "True" ]]; then
            echo "Device is not paired yet. Unlock the iPhone and accept 'Trust This Computer'." >&2
            exit 1
        fi
        [[ -z "${UDID}" ]] && UDID="${DET_UDID}"
        export PYMOBILEDEVICE3_UDID="${UDID}"
        DEVICE_VER="${DET_VER}"
    fi
fi

if [[ "${MODE}" == "auto" ]]; then
    if version_ge_27 "${DEVICE_VER}"; then
        MODE="web"
    else
        MODE="screenshots"
        echo "Note: iOS ${DEVICE_VER} < 27.0 -> live HEVC display streaming unsupported; falling back to view-only DVT screenshots."
    fi
fi

if [[ -z "${PORT}" ]]; then
    if [[ "${MODE}" == "vnc" ]]; then
        PORT="5901"
    else
        PORT="8080"
    fi
fi
if ! [[ "${PORT}" =~ ^[0-9]+$ ]] || (( PORT < 1 || PORT > 65535 )); then
    echo "Invalid --port '${PORT}' (must be 1..65535)" >&2
    exit 2
fi

DEV_ARGS=(--usbmux "${USBMUX_ADDR}")
[[ -n "${UDID}" ]] && DEV_ARGS+=(--udid "${UDID}")
CORE_DEV_ARGS=()
if [[ ${USE_TUNNEL} -eq 1 ]]; then
    DEV_ARGS+=(--tunnel "${TUNNEL_ARG}")
    CORE_DEV_ARGS+=(--tunnel "${TUNNEL_ARG}")
else
    DEV_ARGS+=(--userspace)
    CORE_DEV_ARGS+=(--userspace)
fi

run_or_print() {
    printf '+ %s\n' "$*"
    if [[ ${DRY_RUN} -eq 0 ]]; then
        "$@"
    fi
}

exec_or_print() {
    printf '+ %s\n' "$*"
    if [[ ${DRY_RUN} -eq 0 ]]; then
        exec "$@"
    fi
}

maybe_mount_ddi() {
    [[ ${DO_MOUNT} -eq 0 ]] && return 0
    echo "Ensuring Developer Disk Image is mounted (mounter auto-mount)..."
    run_or_print "${VENV_PMD3}" mounter auto-mount "${DEV_ARGS[@]}"
}

maybe_open_chrome() {
    local url="$1"
    [[ ${OPEN_CHROME} -eq 0 || ${DRY_RUN} -eq 1 ]] && return 0
    if command -v powershell.exe >/dev/null 2>&1; then
        powershell.exe -NoProfile -NonInteractive -InputFormat None -Command "
            \$chrome = 'C:\Program Files\Google\Chrome\Application\chrome.exe'
            if (Test-Path \$chrome) { Start-Process -FilePath \$chrome -ArgumentList '${url}' }
        " </dev/null >/dev/null 2>&1 || true
    fi
}

case "${MODE}" in
    web)
        maybe_mount_ddi
        echo "Starting live WebCodecs iOS mirror strictly on http://${BIND_HOST}:${PORT}/"
        echo "Open in Windows Google Chrome (Edge on this Windows 11 host lacks the Microsoft HEVC Video Extension)."
        maybe_open_chrome "http://${BIND_HOST}:${PORT}/"
        exec_or_print "${VENV_PMD3}" developer core-device display serve-web \
            --bind "${BIND_HOST}" --http-port "${PORT}" --no-audio "${CORE_DEV_ARGS[@]}"
        ;;
    vnc)
        maybe_mount_ddi
        echo "Starting live PyAV VNC mirror strictly on vnc://${BIND_HOST}:${PORT}"
        echo "Note: Linux host has no AudioToolbox playback; RFB video + mouse touch + keyboard work cross-platform."
        exec_or_print "${VENV_PMD3}" developer core-device display serve-vnc \
            --bind "${BIND_HOST}" --port "${PORT}" --decoder av "${CORE_DEV_ARGS[@]}"
        ;;
    screenshots)
        if [[ "${SCREENSHOT_ENGINE}" == "core-device" ]]; then
            maybe_mount_ddi
        fi
        VIEWER_ARGS=(--bind "${BIND_HOST}" --port "${PORT}" --engine "${SCREENSHOT_ENGINE}" --interval "${INTERVAL}")
        [[ -n "${UDID}" ]] && VIEWER_ARGS+=(--udid "${UDID}")
        [[ ${USE_TUNNEL} -eq 1 ]] && VIEWER_ARGS+=(--tunnel "${TUNNEL_ARG}")
        echo "Starting view-only screenshot loop strictly on http://${BIND_HOST}:${PORT}/"
        maybe_open_chrome "http://${BIND_HOST}:${PORT}/"
        exec_or_print "${VENV_PY}" "${VIEWER_PY}" "${VIEWER_ARGS[@]}"
        ;;
    shot)
        if [[ -z "${OUT_FILE}" ]]; then
            OUT_FILE="${REPO_ROOT}/ios-screenshot-$(date +%Y%m%d-%H%M%S).png"
        fi
        if [[ "${SCREENSHOT_ENGINE}" == "core-device" ]]; then
            maybe_mount_ddi
            exec_or_print "${VENV_PMD3}" developer core-device screen-capture screenshot "${CORE_DEV_ARGS[@]}" "${OUT_FILE}"
        else
            exec_or_print "${VENV_PMD3}" developer dvt screenshot "${DEV_ARGS[@]}" "${OUT_FILE}"
        fi
        ;;
esac
