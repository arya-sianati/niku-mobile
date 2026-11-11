#!/usr/bin/env bash
set -euo pipefail

# Start or verify the isolated WSL2 ZLP-avoidance usbmuxd daemon
# (or fall back to the original ~/.local/bin/usbmuxd with --original).

PREFIX="${USBMUXD_WSL_PREFIX:-$HOME/.local/opt/usbmuxd-wsl-zlp}"
PATCHED_BIN="$PREFIX/sbin/usbmuxd"
ORIGINAL_BIN="$HOME/.local/bin/usbmuxd"
LOCAL_LIBDIR="$HOME/.local/lib/x86_64-linux-gnu"
STATE_DIR="${XDG_STATE_HOME:-$HOME/.local/state}"

MODE="patched"
DRY_RUN=0

usage() {
  cat <<'EOF'
Usage: start-usbmuxd-wsl-zlp.sh [--original] [--dry-run|--check]

Options:
  --original          Use original ~/.local/bin/usbmuxd with LD_LIBRARY_PATH
  --dry-run, --check  Verify target binary and RPATH/shared libs without sudo
  -h, --help          Show this help message
EOF
}

die() {
  echo "Error: $*" >&2
  exit 1
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --original)
      MODE="original"
      shift
      ;;
    --dry-run|--check)
      DRY_RUN=1
      shift
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Error: unknown option: $1" >&2
      usage >&2
      exit 2
      ;;
  esac
done

if [[ "$MODE" == "patched" ]]; then
  TARGET_BIN="$PATCHED_BIN"
  LOG_FILE="$STATE_DIR/usbmuxd-wsl-zlp.log"
else
  TARGET_BIN="$ORIGINAL_BIN"
  LOG_FILE="$STATE_DIR/usbmuxd-original.log"
fi

verify_target() {
  command -v ldd >/dev/null 2>&1 || die "Required tool not found: ldd"
  [[ -x "$TARGET_BIN" ]] || die "Target binary not found or not executable: $TARGET_BIN"

  local version_out ldd_out
  if [[ "$MODE" == "patched" ]]; then
    command -v readelf >/dev/null 2>&1 || die "Required tool not found: readelf"
    version_out="$(env -i "$TARGET_BIN" -V)"
    ldd_out="$(env -i ldd "$TARGET_BIN")"
  else
    [[ -d "$LOCAL_LIBDIR" ]] || die "Library directory not found: $LOCAL_LIBDIR"
    version_out="$(env -i LD_LIBRARY_PATH="$LOCAL_LIBDIR" "$TARGET_BIN" -V)"
    ldd_out="$(env -i LD_LIBRARY_PATH="$LOCAL_LIBDIR" ldd "$TARGET_BIN")"
  fi

  if grep -q 'not found' <<<"$ldd_out"; then
    die "Missing shared libraries for $TARGET_BIN:"$'\n'"$ldd_out"
  fi

  echo "Verified $MODE binary: $TARGET_BIN ($version_out)"

  if [[ "$MODE" == "patched" ]]; then
    local rpath_out
    rpath_out="$(readelf -d "$TARGET_BIN" | grep -E 'RPATH|RUNPATH' || true)"
    if ! grep -Fq '(RPATH)' <<<"$rpath_out"; then
      die "Expected DT_RPATH in $TARGET_BIN, found: ${rpath_out:-<none>}"
    fi
    if ! grep -Fq "$LOCAL_LIBDIR" <<<"$rpath_out"; then
      die "Expected $LOCAL_LIBDIR in RPATH of $TARGET_BIN, found: $rpath_out"
    fi
    echo "ELF RPATH: $rpath_out"
  else
    echo "Runtime library path: LD_LIBRARY_PATH=$LOCAL_LIBDIR"
  fi

  echo "Shared library resolution:"
  echo "$ldd_out"
}

verify_target

if [[ "$DRY_RUN" -eq 1 ]]; then
  echo "Dry-run mode: would run:"
  echo "  sudo pkill -x usbmuxd || true"
  echo "  sudo rm -f /var/run/usbmuxd /var/run/usbmuxd.pid"
  if [[ "$MODE" == "patched" ]]; then
    echo "  nohup sudo \"$TARGET_BIN\" -f -v </dev/null >>\"$LOG_FILE\" 2>&1 &"
  else
    echo "  nohup sudo env LD_LIBRARY_PATH=\"$LOCAL_LIBDIR\" \"$TARGET_BIN\" -f -v </dev/null >>\"$LOG_FILE\" 2>&1 &"
  fi
  exit 0
fi

mkdir -p "$STATE_DIR"
echo "Stopping any running usbmuxd..."
sudo pkill -x usbmuxd || true
sleep 0.5

echo "Removing stale socket and PID files..."
sudo rm -f /var/run/usbmuxd /var/run/usbmuxd.pid

echo "Starting $TARGET_BIN (log: $LOG_FILE)..."
: >"$LOG_FILE"
if [[ "$MODE" == "patched" ]]; then
  nohup sudo "$TARGET_BIN" -f -v </dev/null >>"$LOG_FILE" 2>&1 &
else
  nohup sudo env LD_LIBRARY_PATH="$LOCAL_LIBDIR" "$TARGET_BIN" -f -v </dev/null >>"$LOG_FILE" 2>&1 &
fi

sleep 1
if ! pgrep -x usbmuxd >/dev/null 2>&1; then
  echo "Error: usbmuxd exited unexpectedly. Startup log:" >&2
  cat "$LOG_FILE" >&2 || true
  exit 1
fi

echo "usbmuxd running (PID(s): $(pgrep -x usbmuxd | tr '\n' ' ' | sed 's/ $//')). Startup log:"
head -n 20 "$LOG_FILE"
