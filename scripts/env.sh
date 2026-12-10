#!/usr/bin/env bash
# Source this before any gradle/sdkmanager command: `source scripts/env.sh`.
# Toolchain is user-local on purpose: no sudo, no shell rc edits.
JAVA_HOME="$(ls -d "$HOME"/opt/jdk-17* 2>/dev/null | head -1)"
export JAVA_HOME
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$HOME/opt/gradle-8.9/bin:$PATH"
if [[ -z "$JAVA_HOME" ]]; then echo "env.sh: JDK 17 not found under ~/opt" >&2; return 1 2>/dev/null || exit 1; fi
