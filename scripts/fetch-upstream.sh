#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck disable=SC1091
source "$ROOT_DIR/upstream.env"

MODE="full"
TARGET_DIR=""

for arg in "$@"; do
    case "$arg" in
        --patch-check-only)
            MODE="patch-check"
            ;;
        *)
            TARGET_DIR="$arg"
            ;;
    esac
done

if [[ "$MODE" == "patch-check" ]]; then
    TARGET_DIR="${TARGET_DIR:-$ROOT_DIR/build/patch-check}"
    rm -rf "$TARGET_DIR"
    mkdir -p "$TARGET_DIR"

    PATCH_FILES=()
    while IFS= read -r line; do
        [[ -n "$line" ]] && PATCH_FILES+=("$line")
    done < <(
        grep -hE '^\+\+\+ b/' "$ROOT_DIR"/patches/*.patch \
            | sed 's|^+++ b/||' \
            | sort -u
    )

    echo "Fetching ${#PATCH_FILES[@]} patched upstream file(s) from ${UPSTREAM_REPO}@${UPSTREAM_COMMIT} (${UPSTREAM_VERSION})..."
    for rel_path in "${PATCH_FILES[@]}"; do
        mkdir -p "$TARGET_DIR/$(dirname "$rel_path")"
        curl -fsSL "https://raw.githubusercontent.com/${UPSTREAM_REPO}/${UPSTREAM_COMMIT}/${rel_path}" \
            -o "$TARGET_DIR/$rel_path"
    done

    git -C "$TARGET_DIR" init -q
    git -C "$TARGET_DIR" config user.name "FreeFox Patch Check"
    git -C "$TARGET_DIR" config user.email "freefox@localhost"
    git -C "$TARGET_DIR" add -A
    git -C "$TARGET_DIR" commit -q -m "Upstream Firefox ${UPSTREAM_VERSION} (${UPSTREAM_COMMIT})"
    echo "Ready for patch verification at $TARGET_DIR"
    exit 0
fi

TARGET_DIR="${TARGET_DIR:-$ROOT_DIR/build/firefox}"
FETCH_DEPTH="${FREEFOX_FETCH_DEPTH:-50}"

if [[ -d "$TARGET_DIR/.git" ]]; then
    echo "Updating existing upstream checkout at $TARGET_DIR to ${UPSTREAM_COMMIT} (${UPSTREAM_VERSION}, depth=${FETCH_DEPTH})..."
    git -C "$TARGET_DIR" fetch --depth "$FETCH_DEPTH" origin "$UPSTREAM_COMMIT"
    git -C "$TARGET_DIR" checkout --force "$UPSTREAM_COMMIT"
    git -C "$TARGET_DIR" clean -fdx -e objdir-freefox -e .gradle -e mozconfig
else
    echo "Cloning ${UPSTREAM_REPO} (${UPSTREAM_BRANCH} @ ${UPSTREAM_COMMIT}, Firefox ${UPSTREAM_VERSION}, depth=${FETCH_DEPTH})..."
    mkdir -p "$(dirname "$TARGET_DIR")"
    git init -q "$TARGET_DIR"
    git -C "$TARGET_DIR" remote add origin "https://github.com/${UPSTREAM_REPO}.git"
    git -C "$TARGET_DIR" fetch --depth "$FETCH_DEPTH" origin "$UPSTREAM_COMMIT"
    git -C "$TARGET_DIR" checkout --force FETCH_HEAD
fi

echo "Upstream Firefox ${UPSTREAM_VERSION} checked out at $TARGET_DIR"
