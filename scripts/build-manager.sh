#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

gradle_args=(--no-daemon :manager:assembleDebug)
if [[ -n "${ANDROID_HOME:-}" && -x "${ANDROID_HOME}/build-tools/34.0.0/aapt2" ]]; then
    gradle_args=(-Pandroid.aapt2FromMavenOverride="${ANDROID_HOME}/build-tools/34.0.0/aapt2" "${gradle_args[@]}")
fi
./gradlew "${gradle_args[@]}"
