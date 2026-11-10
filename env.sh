#!/usr/bin/env bash
# Project Niku — Android Environment Activation Script
# Usage: source env.sh

export JAVA_HOME="/home/arya/.jdks/corretto-21"
export ANDROID_HOME="/home/arya/android-sdk"
export ANDROID_SDK_ROOT="/home/arya/android-sdk"

# Prepend project tools and user binaries to PATH
export PATH="$HOME/.local/bin:$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"

echo "Niku Android environment active:"
echo "  JAVA_HOME:    $JAVA_HOME"
echo "  ANDROID_HOME: $ANDROID_HOME"
echo "  Java version: $(java -version 2>&1 | head -n 1)"
echo "  ADB version:  $(adb version | head -n 1)"
