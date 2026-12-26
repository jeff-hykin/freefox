#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CHECK_ONLY=0
TARGET_DIR=""

for arg in "$@"; do
    case "$arg" in
        --check)
            CHECK_ONLY=1
            ;;
        *)
            TARGET_DIR="$arg"
            ;;
    esac
done

TARGET_DIR="${TARGET_DIR:-$ROOT_DIR/build/firefox}"

if [[ ! -d "$TARGET_DIR/.git" ]]; then
    echo "Error: $TARGET_DIR is not a git repository. Run scripts/fetch-upstream.sh first." >&2
    exit 1
fi

SERIES=()
while IFS= read -r line; do
    [[ -n "$line" ]] && SERIES+=("$line")
done < <(grep -vE '^\s*(#|$)' "$ROOT_DIR/patches/series")

if [[ "$CHECK_ONLY" -eq 1 ]]; then
    echo "Verifying ${#SERIES[@]} patch(es) cleanly apply in sequence against $TARGET_DIR..."
    # Apply inside a temporary worktree/copy or clean rollback so target stays clean
    for patch_name in "${SERIES[@]}"; do
        echo "  -> checking $patch_name"
        git -C "$TARGET_DIR" apply --check "$ROOT_DIR/patches/$patch_name"
        git -C "$TARGET_DIR" apply "$ROOT_DIR/patches/$patch_name"
    done
    git -C "$TARGET_DIR" checkout -- .
    echo "All ${#SERIES[@]} patch(es) verified cleanly!"
    exit 0
fi

echo "Copying overlay files into $TARGET_DIR..."
cp -R "$ROOT_DIR/overlay/." "$TARGET_DIR/"

echo "Applying ${#SERIES[@]} patch(es) to $TARGET_DIR..."
for patch_name in "${SERIES[@]}"; do
    echo "  -> applying $patch_name"
    git -C "$TARGET_DIR" apply --check "$ROOT_DIR/patches/$patch_name"
    git -C "$TARGET_DIR" apply "$ROOT_DIR/patches/$patch_name"
done

echo "FreeFox overlay and patches applied cleanly to $TARGET_DIR"
