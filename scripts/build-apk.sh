#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck disable=SC1091
source "$ROOT_DIR/upstream.env"

VARIANT="${1:-Debug}"          # Debug or Release
TARGET_ABI="${FREEFOX_TARGET:-aarch64}"
BOOTSTRAP="${FREEFOX_BOOTSTRAP:-0}"
SKIP_SYNC="${FREEFOX_SKIP_SYNC:-0}"
FIREFOX_DIR="${FREEFOX_DIR:-$ROOT_DIR/build/firefox}"

if [[ "$SKIP_SYNC" != "1" ]]; then
    "$ROOT_DIR/scripts/fetch-upstream.sh" "$FIREFOX_DIR"
    "$ROOT_DIR/scripts/apply-patches.sh" "$FIREFOX_DIR"
fi

sed "s|--target=aarch64|--target=${TARGET_ABI}|g" "$ROOT_DIR/mozconfig.artifact" \
    > "$FIREFOX_DIR/mozconfig"
export MOZCONFIG="$FIREFOX_DIR/mozconfig"

cd "$FIREFOX_DIR"

if [[ "$BOOTSTRAP" == "1" ]]; then
    ./mach --no-interactive bootstrap --application-choice=mobile_android_artifact_mode --no-agentic-tools
fi

./mach build
./mach gradle "fenix:assemble${VARIANT}"

OUT_DIR="$ROOT_DIR/dist"
mkdir -p "$OUT_DIR"
VARIANT_LOWER="$(echo "$VARIANT" | tr '[:upper:]' '[:lower:]')"
APK_DIR="$FIREFOX_DIR/objdir-freefox/gradle/build/mobile/android/fenix/app/outputs/apk/${VARIANT_LOWER}"

case "$TARGET_ABI" in
    aarch64) ANDROID_ABI="arm64-v8a" ;;
    arm)     ANDROID_ABI="armeabi-v7a" ;;
    x86_64)  ANDROID_ABI="x86_64" ;;
    *)       ANDROID_ABI="$TARGET_ABI" ;;
esac

MATCHED_APKS=()
while IFS= read -r apk; do
    [[ -n "$apk" ]] && MATCHED_APKS+=("$apk")
done < <(find "$APK_DIR" -name "*${ANDROID_ABI}*.apk" | sort)

if [[ "${#MATCHED_APKS[@]}" -gt 0 ]]; then
    for apk in "${MATCHED_APKS[@]}"; do
        cp -v "$apk" "$OUT_DIR/freefox-${UPSTREAM_VERSION}-${ANDROID_ABI}-${VARIANT_LOWER}.apk"
    done
else
    find "$APK_DIR" -name '*.apk' -exec cp -v {} "$OUT_DIR/" \;
fi

echo "Built FreeFox (${VARIANT}, ${TARGET_ABI} / ${ANDROID_ABI}) APK(s) copied to $OUT_DIR"
