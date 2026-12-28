#!/usr/bin/env bash
# GitHub runners may already contain the exact SDK packages needed by this project.
set -euo pipefail

sdk_root="${ANDROID_HOME:?ANDROID_HOME must be set}"
platform="$sdk_root/platforms/android-37.0"
tools="$sdk_root/build-tools/37.0.0"

sdk_ready() {
  [[ -f "$platform/android.jar" && -f "$platform/source.properties" &&
     -f "$tools/source.properties" && -x "$tools/aapt" &&
     -x "$tools/aapt2" && -x "$tools/apksigner" && -x "$tools/zipalign" ]]
}

if [[ "${1:-}" == "--check-only" ]]; then
  sdk_ready
  exit $?
fi

if ! sdk_ready; then
  sdkmanager "platforms;android-37.0" "build-tools;37.0.0"
fi
if ! sdk_ready; then
  echo "Android SDK Platform 37.0 or Build Tools 37.0.0 is incomplete." >&2
  exit 1
fi

# AGP looks for android-37 even when sdkmanager installs android-37.0.
if [[ ! -e "$sdk_root/platforms/android-37" ]]; then
  ln -sfn android-37.0 "$sdk_root/platforms/android-37"
fi
echo "Android SDK Platform 37.0 and Build Tools 37.0.0 ready."
