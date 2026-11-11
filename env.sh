#!/usr/bin/env bash
# Project Niku — Unified Mobile Development Environment (Android & iOS)
# Usage: source env.sh

# Android & Java Configuration
export JAVA_HOME="/home/arya/.jdks/corretto-21"
export ANDROID_HOME="/home/arya/android-sdk"
export ANDROID_SDK_ROOT="/home/arya/android-sdk"

# Swift & iOS Configuration
export SWIFT_HOME="/home/arya/.swift/current"
export XTOOL_HOME="/home/arya/.xtool/current"

# Shared Library Paths (required for ~/.local/bin/idevice* and usbmuxd 1.1.1; xtool wrapper filters this out so DT_RUNPATH $ORIGIN/../lib wins)
case ":${LD_LIBRARY_PATH:-}:" in
  *":/home/arya/.local/lib/x86_64-linux-gnu:"*) ;;
  *) export LD_LIBRARY_PATH="/home/arya/.local/lib/x86_64-linux-gnu${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}" ;;
esac

# Prepend toolchain and user binaries to PATH
export PATH="$HOME/.local/bin:$SWIFT_HOME/usr/bin:$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"

echo "Niku Mobile development environment active:"
echo "  JAVA_HOME:     $JAVA_HOME"
echo "  ANDROID_HOME:  $ANDROID_HOME"
echo "  SWIFT_HOME:    $SWIFT_HOME"
echo "  Java version:  $(java -version 2>&1 | head -n 1)"
echo "  ADB version:   $(adb version 2>&1 | head -n 1)"
echo "  Swift version: $(swift --version 2>&1 | head -n 1)"
echo "  xtool version: $(xtool --version 2>&1 | head -n 1)"
