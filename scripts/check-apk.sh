#!/usr/bin/env bash
# Fails if the debug APK requests INTERNET. Positive control: it must see POST_NOTIFICATIONS,
# which the manifest declares, or the check is not reading the APK at all.
set -euo pipefail
source "$(dirname "$0")/env.sh"
apk="app/build/outputs/apk/debug/app-debug.apk"
perms="$("$ANDROID_HOME/build-tools/35.0.0/aapt2" dump permissions "$apk")"
grep -q "android.permission.POST_NOTIFICATIONS" <<< "$perms" || { echo "check-apk: control failed, POST_NOTIFICATIONS not seen"; exit 1; }
if grep -q "android.permission.INTERNET" <<< "$perms"; then echo "check-apk: FAIL, APK requests INTERNET"; exit 1; fi
echo "check-apk: OK, no INTERNET permission"
