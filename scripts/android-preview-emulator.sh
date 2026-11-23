#!/usr/bin/env bash
set -euo pipefail

# Manage the Windows-hosted Android Emulator (D:\Android\Sdk & D:\Android\avd)
# from WSL2 and deploy/screenshot the Niku Android debug app over ADB.
# Does NOT install anything on Windows boot or touch C:\ for SDK/AVD storage.

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd -- "$SCRIPT_DIR/.." && pwd)"

WIN_BASE_DIR="${NIKU_WIN_ANDROID_DIR:-D:\\Android}"
WIN_SDK_ROOT="${NIKU_WIN_ANDROID_SDK_ROOT:-$WIN_BASE_DIR\\Sdk}"
WIN_AVD_HOME="${NIKU_WIN_ANDROID_AVD_HOME:-$WIN_BASE_DIR\\avd}"
WIN_USER_HOME="${NIKU_WIN_ANDROID_USER_HOME:-$WIN_BASE_DIR\\.android}"
WIN_TMP_DIR="${NIKU_WIN_ANDROID_TMP_DIR:-$WIN_BASE_DIR\\tmp}"
AVD_NAME="${NIKU_ANDROID_AVD:-Niku_Pixel8_API34}"
GPU_MODE="${NIKU_ANDROID_GPU:-auto}"
ADB_PORT="${NIKU_ANDROID_ADB_PORT:-5037}"

WSL_ENV_FILE="${NIKU_ENV_FILE:-/home/arya/projects/niku-mobile/env.sh}"
WSL_ADB="${WSL_ADB_BIN:-/home/arya/android-sdk/platform-tools/adb}"
DEFAULT_APK="$REPO_ROOT/android/app/build/outputs/apk/debug/app-debug.apk"
FALLBACK_APK="/home/arya/projects/niku-mobile/android/app/build/outputs/apk/debug/app-debug.apk"
DEFAULT_SHOT_DIR="${XDG_STATE_HOME:-$HOME/.local/state}/niku-android-screenshots"

APP_ID="com.niku.app"
MAIN_ACTIVITY="com.niku.app/.MainActivity"

DRY_RUN=0
BUILD_APK=0
OUT_DIR="${NIKU_ANDROID_SHOT_DIR:-$DEFAULT_SHOT_DIR}"

usage() {
  cat <<'EOF'
Usage: android-preview-emulator.sh <command> [options]

Commands:
  start                 Start Windows adb -a server + visible Android emulator and wait for boot
  stop                  Gracefully stop running Windows emulator(s) and Windows adb server
  status                Check Windows WHPX/ADB socket, WSL2 adb reachability, and emulator status
  deploy [--build]      Install debug APK (building with Gradle if --build or missing) and launch Niku
  screenshot [name]     Capture a PNG screenshot via adb exec-out screencap -p into --out-dir

Options:
  --avd <name>          AVD name in D:\Android\avd (default: Niku_Pixel8_API34)
  --gpu <mode>          Emulator -gpu mode (default: auto)
  --build               Force ./gradlew assembleDebug before installing (for deploy)
  --out-dir <dir>       Screenshot output directory
  --dry-run             Print actions without starting/killing processes or modifying device
  -h, --help            Show this help message
EOF
}

die() {
  echo "Error: $*" >&2
  exit 1
}

require_cmd() {
  command -v "$1" >/dev/null 2>&1 || die "Required command not found: $1"
}

win_host_ip() {
  local gw
  gw="$(ip route show default 2>/dev/null | awk '{print $3; exit}')"
  [[ -n "$gw" ]] || die "Unable to determine Windows host gateway IP from 'ip route show default'"
  echo "$gw"
}

run_ps() {
  local script="$1"
  powershell.exe -NoProfile -NonInteractive -InputFormat None -Command "$script" </dev/null
}

wsl_adb() {
  local host
  host="$(win_host_ip)"
  ADB_SERVER_SOCKET="tcp:${host}:${ADB_PORT}" "$WSL_ADB" "$@"
}

ensure_prereqs() {
  require_cmd powershell.exe
  require_cmd ip
  [[ -x "$WSL_ADB" ]] || die "WSL2 adb binary not found at $WSL_ADB"
}

ensure_win_adb_server() {
  local host
  host="$(win_host_ip)"
  if timeout 2 bash -c "</dev/tcp/${host}/${ADB_PORT}" >/dev/null 2>&1 && \
     timeout 3 env ADB_SERVER_SOCKET="tcp:${host}:${ADB_PORT}" "$WSL_ADB" devices >/dev/null 2>&1; then
    return 0
  fi

  echo "Starting Windows adb.exe -a server on 0.0.0.0:$ADB_PORT..."
  if [[ "$DRY_RUN" -eq 1 ]]; then
    echo "[dry-run] Start-Process adb.exe -ArgumentList '-a','-P','$ADB_PORT','nodaemon','server'"
    return 0
  fi

  run_ps "
    \$ErrorActionPreference = 'Stop';
    New-Item -ItemType Directory -Force -Path '$WIN_TMP_DIR', '$WIN_USER_HOME' | Out-Null;
    Copy-Item \"\$env:USERPROFILE\\.android\\adbkey\", \"\$env:USERPROFILE\\.android\\adbkey.pub\" '$WIN_USER_HOME\\' -Force -ErrorAction SilentlyContinue;
    Get-Process adb -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue;
    Start-Sleep -Milliseconds 300;
    \$startup = New-CimInstance -ClassName Win32_ProcessStartup -ClientOnly -Property @{ ShowWindow = [uint16]0 };
    \$cmd = 'cmd.exe /c set ANDROID_SDK_ROOT=$WIN_SDK_ROOT&& set ANDROID_HOME=$WIN_SDK_ROOT&& set ANDROID_USER_HOME=$WIN_USER_HOME&& set ANDROID_AVD_HOME=$WIN_AVD_HOME&& set TEMP=$WIN_TMP_DIR&& set TMP=$WIN_TMP_DIR&& $WIN_SDK_ROOT\\platform-tools\\adb.exe -a -P $ADB_PORT nodaemon server > $WIN_TMP_DIR\\adb-server.out.log 2> $WIN_TMP_DIR\\adb-server.err.log';
    \$res = Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{ CommandLine = \$cmd; CurrentDirectory = '$WIN_BASE_DIR'; ProcessStartupInformation = \$startup };
    if (\$res.ReturnValue -ne 0) { throw \"Win32_Process.Create failed with \$(\$res.ReturnValue)\" }
    Start-Sleep -Milliseconds 800;
    Write-Output \"ADB_PID=\$(\$res.ProcessId)\";
    exit 0
  "
}

cmd_start() {
  ensure_prereqs
  ensure_win_adb_server

  local running_emu
  running_emu="$(run_ps "
    \$p = @(Get-Process qemu-system-x86_64 -ErrorAction SilentlyContinue) | Select-Object -First 1;
    if (\$p) { Write-Output \$p.Id }
    exit 0
  " | tr -d '\r')"

  if [[ -n "$running_emu" ]]; then
    echo "Emulator already running (Windows qemu PID=$running_emu)."
  else
    echo "Launching Windows Android Emulator ($AVD_NAME, gpu=$GPU_MODE)..."
    if [[ "$DRY_RUN" -eq 1 ]]; then
      echo "[dry-run] Win32_Process.Create $WIN_SDK_ROOT\\emulator\\emulator.exe -avd $AVD_NAME -gpu $GPU_MODE -no-boot-anim -no-metrics"
      return 0
    fi
    run_ps "
      \$ErrorActionPreference = 'Stop';
      New-Item -ItemType Directory -Force -Path '$WIN_TMP_DIR' | Out-Null;
      \$startup = New-CimInstance -ClassName Win32_ProcessStartup -ClientOnly -Property @{ ShowWindow = [uint16]1 };
      \$cmd = 'cmd.exe /c set ANDROID_SDK_ROOT=$WIN_SDK_ROOT&& set ANDROID_HOME=$WIN_SDK_ROOT&& set ANDROID_USER_HOME=$WIN_USER_HOME&& set ANDROID_AVD_HOME=$WIN_AVD_HOME&& set TEMP=$WIN_TMP_DIR&& set TMP=$WIN_TMP_DIR&& $WIN_SDK_ROOT\\emulator\\emulator.exe -avd $AVD_NAME -gpu $GPU_MODE -no-snapshot-load -no-boot-anim -no-metrics > $WIN_TMP_DIR\\emulator-stdout.log 2> $WIN_TMP_DIR\\emulator-stderr.log';
      \$res = Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{ CommandLine = \$cmd; CurrentDirectory = '$WIN_BASE_DIR'; ProcessStartupInformation = \$startup };
      if (\$res.ReturnValue -ne 0) { throw \"Win32_Process.Create failed with \$(\$res.ReturnValue)\" }
      Write-Output \"EMULATOR_LAUNCHER_PID=\$(\$res.ProcessId)\";
      exit 0
    "
  fi

  if [[ "$DRY_RUN" -eq 1 ]]; then
    return 0
  fi

  echo "Waiting for emulator boot via ADB_SERVER_SOCKET=tcp:$(win_host_ip):$ADB_PORT..."
  wsl_adb wait-for-device
  wsl_adb shell 'i=0; while [ "$(getprop sys.boot_completed)" != "1" ]; do i=$((i+1)); if [ "$i" -ge 120 ]; then exit 1; fi; sleep 1; done'
  echo "Emulator booted:"
  wsl_adb devices -l
}

cmd_stop() {
  ensure_prereqs
  local host
  host="$(win_host_ip)"
  if [[ "$DRY_RUN" -eq 1 ]]; then
    echo "[dry-run] Windows adb.exe -P $ADB_PORT -s <emulator-serial> emu kill (with ANDROID_USER_HOME=$WIN_USER_HOME)"
    echo "[dry-run] Windows adb.exe -P $ADB_PORT kill-server"
    return 0
  fi

  local serials=""
  if timeout 1 bash -c "</dev/tcp/${host}/${ADB_PORT}" >/dev/null 2>&1; then
    serials="$(timeout 3 env ADB_SERVER_SOCKET="tcp:${host}:${ADB_PORT}" "$WSL_ADB" devices 2>/dev/null | awk 'NR>1 && $1 ~ /^emulator-/ {print $1}' || true)"
  fi

  local stopped_any=0
  for serial in $serials; do
    stopped_any=1
    echo "Stopping $serial via Windows adb.exe..."
    run_ps "
      \$env:ANDROID_SDK_ROOT = '$WIN_SDK_ROOT';
      \$env:ANDROID_HOME = '$WIN_SDK_ROOT';
      \$env:ANDROID_USER_HOME = '$WIN_USER_HOME';
      \$env:ANDROID_AVD_HOME = '$WIN_AVD_HOME';
      & '$WIN_SDK_ROOT\\platform-tools\\adb.exe' -P $ADB_PORT -s '$serial' emu kill;
      exit 0
    " || true
  done

  local has_win_procs
  has_win_procs="$(run_ps "
    \$e = Get-Process qemu-system-x86_64 -ErrorAction SilentlyContinue;
    \$a = Get-Process adb -ErrorAction SilentlyContinue;
    if (\$e -or \$a) { Write-Output 'yes' } else { Write-Output 'no' }
    exit 0
  " | tr -d '\r')"

  if [[ "$stopped_any" -eq 0 && "$has_win_procs" == "no" ]]; then
    echo "No running Android emulator or Windows adb.exe process found."
    return 0
  fi

  if [[ "$stopped_any" -eq 0 ]]; then
    run_ps "
      Get-Process qemu-system-x86_64 -ErrorAction SilentlyContinue | ForEach-Object { [void]\$_.CloseMainWindow() };
      exit 0
    " || true
  fi

  echo "Waiting for Windows emulator process to exit cleanly..."
  run_ps "
    \$deadline = (Get-Date).AddSeconds(25);
    while ((Get-Date) -lt \$deadline) {
      if (-not (Get-Process qemu-system-x86_64 -ErrorAction SilentlyContinue)) { break }
      Start-Sleep -Milliseconds 500;
    }
    \$leftover = Get-Process qemu-system-x86_64 -ErrorAction SilentlyContinue;
    if (\$leftover) {
      Write-Warning 'Emulator did not exit within 25s after emu kill; terminating remaining qemu-system-x86_64 process(es).';
      \$leftover | Stop-Process -Force -ErrorAction SilentlyContinue;
    }
    if (Get-Process adb -ErrorAction SilentlyContinue) {
      \$env:ANDROID_SDK_ROOT = '$WIN_SDK_ROOT';
      \$env:ANDROID_HOME = '$WIN_SDK_ROOT';
      \$env:ANDROID_USER_HOME = '$WIN_USER_HOME';
      \$env:ANDROID_AVD_HOME = '$WIN_AVD_HOME';
      & '$WIN_SDK_ROOT\\platform-tools\\adb.exe' -P $ADB_PORT kill-server | Out-Null;
      Start-Sleep -Milliseconds 400;
      Get-Process adb -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue;
    }
    exit 0
  "
  echo "Android emulator and Windows adb.exe stopped cleanly."
}

cmd_status() {
  ensure_prereqs
  local host
  host="$(win_host_ip)"
  echo "Windows host gateway: $host"
  echo "WSL2 adb version:     $("$WSL_ADB" version | head -n 1)"
  run_ps "
    \$emu = Get-Process qemu-system-x86_64 -ErrorAction SilentlyContinue | Select-Object Id, MainWindowTitle;
    \$adbProc = Get-Process adb -ErrorAction SilentlyContinue | Select-Object Id, StartTime;
    Write-Host '=== Windows Processes & Sockets ===';
    if (\$emu) { Write-Host (\$emu | Format-Table -AutoSize | Out-String).TrimEnd() } else { Write-Host 'Emulator: not running' }
    if (\$adbProc) { Write-Host (\$adbProc | Format-Table -AutoSize | Out-String).TrimEnd() } else { Write-Host 'Windows adb.exe: not running' }
    (netstat -ano -p TCP | Select-String ':$ADB_PORT\s') | ForEach-Object { Write-Host \$_.Line };
    exit 0
  "
  echo "=== WSL2 ADB Devices (ADB_SERVER_SOCKET=tcp:$host:$ADB_PORT) ==="
  if timeout 1 bash -c "</dev/tcp/${host}/${ADB_PORT}" >/dev/null 2>&1; then
    timeout 5 env ADB_SERVER_SOCKET="tcp:${host}:${ADB_PORT}" "$WSL_ADB" devices -l || echo "Unable to reach Windows ADB server at tcp:${host}:${ADB_PORT}"
  else
    echo "Windows ADB server is not listening on tcp:${host}:${ADB_PORT}"
  fi
}

resolve_apk_path() {
  if [[ "$BUILD_APK" -eq 1 || ! -f "$DEFAULT_APK" ]]; then
    if [[ "$BUILD_APK" -eq 0 && -f "$FALLBACK_APK" ]]; then
      echo "$FALLBACK_APK"
      return 0
    fi
    if [[ "$DRY_RUN" -eq 1 ]]; then
      echo "$DEFAULT_APK"
      return 0
    fi
    echo "Building debug APK in $REPO_ROOT/android..." >&2
    if [[ -f "$WSL_ENV_FILE" ]]; then
      # shellcheck disable=SC1090
      source "$WSL_ENV_FILE" >/dev/null
    fi
    (cd "$REPO_ROOT/android" && ./gradlew assembleDebug) >&2
  fi
  [[ -f "$DEFAULT_APK" ]] || die "Debug APK not found at $DEFAULT_APK"
  echo "$DEFAULT_APK"
}

cmd_deploy() {
  ensure_prereqs
  local apk
  apk="$(resolve_apk_path)"
  echo "APK: $apk"
  if [[ "$DRY_RUN" -eq 1 ]]; then
    echo "[dry-run] wsl_adb install -r \"$apk\""
    echo "[dry-run] wsl_adb shell am start -W -n \"$MAIN_ACTIVITY\""
    return 0
  fi
  wsl_adb wait-for-device
  wsl_adb install -r "$apk"
  wsl_adb shell am start -W -n "$MAIN_ACTIVITY"
}

cmd_screenshot() {
  ensure_prereqs
  local name="${1:-screen_$(date +%Y%m%d_%H%M%S)}"
  name="${name%.png}.png"
  local dest="$OUT_DIR/$name"
  if [[ "$DRY_RUN" -eq 1 ]]; then
    echo "[dry-run] wsl_adb exec-out screencap -p > \"$dest\""
    return 0
  fi
  mkdir -p "$OUT_DIR"
  wsl_adb wait-for-device
  wsl_adb exec-out screencap -p > "$dest"
  [[ -s "$dest" ]] || die "Captured empty screenshot at $dest"
  echo "Saved screenshot: $dest ($(du -h "$dest" | awk '{print $1}'))"
}

[[ $# -ge 1 ]] || { usage >&2; exit 2; }
COMMAND="$1"
shift

POSITIONAL=()
while [[ $# -gt 0 ]]; do
  case "$1" in
    --avd)
      [[ $# -ge 2 ]] || die "Missing value for --avd"
      AVD_NAME="$2"
      shift 2
      ;;
    --gpu)
      [[ $# -ge 2 ]] || die "Missing value for --gpu"
      GPU_MODE="$2"
      shift 2
      ;;
    --build)
      BUILD_APK=1
      shift
      ;;
    --out-dir)
      [[ $# -ge 2 ]] || die "Missing value for --out-dir"
      OUT_DIR="$2"
      shift 2
      ;;
    --dry-run)
      DRY_RUN=1
      shift
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    -*)
      die "Unknown option: $1"
      ;;
    *)
      POSITIONAL+=("$1")
      shift
      ;;
  esac
done

case "$COMMAND" in
  start)
    cmd_start
    ;;
  stop)
    cmd_stop
    ;;
  status)
    cmd_status
    ;;
  deploy)
    cmd_deploy
    ;;
  screenshot)
    cmd_screenshot "${POSITIONAL[0]:-}"
    ;;
  -h|--help)
    usage
    ;;
  *)
    die "Unknown command: $COMMAND"
    ;;
esac
