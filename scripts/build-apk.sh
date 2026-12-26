#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VARIANT="${1:-Debug}"          # Debug or Release
TARGET_ABI="${FREEFOX_TARGET:-aarch64}"
BOOTSTRAP="${FREEFOX_BOOTSTRAP:-0}"
FIREFOX_DIR="${FREEFOX_DIR:-$ROOT_DIR/build/firefox}"

"$ROOT_DIR/scripts/fetch-upstream.sh" "$FIREFOX_DIR"
"$ROOT_DIR/scripts/apply-patches.sh" "$FIREFOX_DIR"

sed "s|--target=aarch64|--target=${TARGET_ABI}|g" "$ROOT_DIR/mozconfig.artifact" \
    > "$FIREFOX_DIR/mozconfig"

cd "$FIREFOX_DIR"

if [[ "$BOOTSTRAP" == "1" ]]; then
    ./mach --no-interactive bootstrap --application-choice=mobile_android_artifact_mode
fi

./mach build
./mach gradle "fenix:assemble${VARIANT}"

OUT_DIR="$ROOT_DIR/dist"
mkdir -p "$OUT_DIR"
VARIANT_LOWER="$(echo "$VARIANT" | tr '[:upper:]' '[:lower:]')"
APK_DIR="$FIREFOX_DIR/objdir-freefox/gradle/build/mobile/android/fenix/app/outputs/apk/${VARIANT_LOWER}"

find "$APK_DIR" -name '*.apk' -exec cp -v {} "$OUT_DIR/" \;
echo "Built FreeFox (${VARIANT}, ${TARGET_ABI}) APK(s) copied to $OUT_DIR"
