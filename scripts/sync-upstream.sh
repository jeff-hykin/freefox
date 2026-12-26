#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck disable=SC1091
source "$ROOT_DIR/upstream.env"

DRY_RUN=0
for arg in "$@"; do
    case "$arg" in
        --dry-run)
            DRY_RUN=1
            ;;
        *)
            echo "Unknown option: $arg" >&2
            exit 2
            ;;
    esac
done

echo "Checking latest commit on ${UPSTREAM_REPO} (${UPSTREAM_BRANCH})..."

AUTH_HEADER=()
if [[ -n "${GITHUB_TOKEN:-}" ]]; then
    AUTH_HEADER=(-H "Authorization: Bearer ${GITHUB_TOKEN}")
fi

LATEST_COMMIT="$(
    curl -fsSL "${AUTH_HEADER[@]}" \
        "https://api.github.com/repos/${UPSTREAM_REPO}/commits/${UPSTREAM_BRANCH}" \
        | python3 -c 'import json, sys; print(json.load(sys.stdin)["sha"])'
)"

LATEST_VERSION="$(
    curl -fsSL "https://raw.githubusercontent.com/${UPSTREAM_REPO}/${LATEST_COMMIT}/browser/config/version_display.txt" \
        | tr -d '\r\n'
)"

echo "Current pinned: Firefox ${UPSTREAM_VERSION} (${UPSTREAM_COMMIT})"
echo "Latest upstream: Firefox ${LATEST_VERSION} (${LATEST_COMMIT})"

if [[ "$LATEST_COMMIT" == "$UPSTREAM_COMMIT" ]]; then
    echo "Already up to date!"
    exit 0
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

PATCH_FILES=()
while IFS= read -r line; do
    [[ -n "$line" ]] && PATCH_FILES+=("$line")
done < <(
    grep -hE '^\+\+\+ b/' "$ROOT_DIR"/patches/*.patch \
        | sed 's|^+++ b/||' \
        | sort -u
)

echo "Downloading ${#PATCH_FILES[@]} patched file(s) at ${LATEST_COMMIT} to test patch compatibility..."
for rel_path in "${PATCH_FILES[@]}"; do
    mkdir -p "$TMP_DIR/$(dirname "$rel_path")"
    curl -fsSL "https://raw.githubusercontent.com/${UPSTREAM_REPO}/${LATEST_COMMIT}/${rel_path}" \
        -o "$TMP_DIR/$rel_path"
done

git -C "$TMP_DIR" init -q
git -C "$TMP_DIR" config user.name "FreeFox Upstream Sync"
git -C "$TMP_DIR" config user.email "freefox@localhost"
git -C "$TMP_DIR" add -A
git -C "$TMP_DIR" commit -q -m "Upstream Firefox ${LATEST_VERSION} (${LATEST_COMMIT})"

SERIES=()
while IFS= read -r line; do
    [[ -n "$line" ]] && SERIES+=("$line")
done < <(grep -vE '^\s*(#|$)' "$ROOT_DIR/patches/series")
FAILED=0
for patch_name in "${SERIES[@]}"; do
    if git -C "$TMP_DIR" apply --check "$ROOT_DIR/patches/$patch_name"; then
        git -C "$TMP_DIR" apply "$ROOT_DIR/patches/$patch_name"
        echo "  [OK] $patch_name"
    else
        echo "  [CONFLICT] $patch_name failed to apply against Firefox ${LATEST_VERSION} (${LATEST_COMMIT})" >&2
        FAILED=1
    fi
done

if [[ "$FAILED" -ne 0 ]]; then
    echo "" >&2
    echo "One or more patches need rebasing for Firefox ${LATEST_VERSION}." >&2
    echo "To rebase locally:" >&2
    echo "  1. Update UPSTREAM_VERSION and UPSTREAM_COMMIT in upstream.env" >&2
    echo "  2. Run ./scripts/fetch-upstream.sh --patch-check-only" >&2
    echo "  3. Resolve conflicts in build/patch-check and regenerate patches/" >&2
    exit 1
fi

if [[ "$DRY_RUN" -eq 1 ]]; then
    echo "Dry run succeeded: all patches apply cleanly to Firefox ${LATEST_VERSION} (${LATEST_COMMIT})."
    exit 0
fi

cat > "$ROOT_DIR/upstream.env" <<EOF
# Pinned upstream Mozilla Firefox (Fenix) source
# Updated automatically by scripts/sync-upstream.sh and .github/workflows/upstream-sync.yml
UPSTREAM_REPO="${UPSTREAM_REPO}"
UPSTREAM_BRANCH="${UPSTREAM_BRANCH}"
UPSTREAM_VERSION="${LATEST_VERSION}"
UPSTREAM_COMMIT="${LATEST_COMMIT}"
EOF

echo "Updated upstream.env to Firefox ${LATEST_VERSION} (${LATEST_COMMIT})!"
