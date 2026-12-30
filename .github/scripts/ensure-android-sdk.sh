#!/usr/bin/env bash
# Hosted images may have an installed SDK but no sdkmanager in PATH.
set -euo pipefail
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$sdk" || ! -d "$sdk" ]]; then
  echo "Android SDK root not found" >&2
  exit 1
fi
export ANDROID_HOME="$sdk" ANDROID_SDK_ROOT="$sdk"
if [[ -n "${GITHUB_ENV:-}" ]]; then
  printf 'ANDROID_HOME=%s\nANDROID_SDK_ROOT=%s\n' "$sdk" "$sdk" >> "$GITHUB_ENV"
fi
packages=()
[[ -f "$sdk/platforms/android-35/android.jar" ]] || packages+=("platforms;android-35")
[[ -x "$sdk/build-tools/35.0.0/apksigner" && -x "$sdk/build-tools/35.0.0/aapt" ]] || packages+=("build-tools;35.0.0")
if (( ${#packages[@]} )); then
  manager="$(command -v sdkmanager || true)"
  if [[ ! -x "$manager" && -d "$sdk/cmdline-tools" ]]; then
    manager="$(find -L "$sdk/cmdline-tools" -type f -path '*/bin/sdkmanager' -print | sort -V | tail -n 1)"
  fi
  if [[ ! -x "$manager" && -x "$sdk/tools/bin/sdkmanager" ]]; then
    manager="$sdk/tools/bin/sdkmanager"
  fi
  [[ -x "$manager" ]] || { echo "Android SDK command-line tools unavailable" >&2; exit 1; }
  "$manager" --sdk_root="$sdk" "${packages[@]}"
fi
test -f "$sdk/platforms/android-35/android.jar"
test -x "$sdk/build-tools/35.0.0/apksigner"
test -x "$sdk/build-tools/35.0.0/aapt"
echo "Android 35 and build-tools 35.0.0 verified."
