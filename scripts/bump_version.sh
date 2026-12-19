#!/usr/bin/env bash
set -euo pipefail

usage() {
    cat <<'EOF'
Usage: scripts/bump_version.sh <alpha|beta|rc|stable> [major.minor.patch]

Updates version.properties as the single source of truth:
  - Increments VERSION_CODE by +1
  - Computes next VERSION_NAME for the target channel
  - Verifies no duplicate local or remote v<VERSION_NAME> tag exists
EOF
}

if [[ $# -lt 1 || $# -gt 2 ]]; then
    usage >&2
    exit 1
fi

TARGET_CHANNEL="$1"
OVERRIDE_SEMVER="${2:-}"

case "$TARGET_CHANNEL" in
    alpha|beta|rc|stable) ;;
    -h|--help)
        usage
        exit 0
        ;;
    *)
        echo "Error: invalid channel '$TARGET_CHANNEL' (expected alpha, beta, rc, or stable)." >&2
        exit 1
        ;;
esac

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
VERSION_FILE="$REPO_ROOT/version.properties"

if [[ ! -f "$VERSION_FILE" ]]; then
    echo "Error: $VERSION_FILE not found." >&2
    exit 1
fi

read_prop() {
    local key="$1"
    grep -E "^${key}=" "$VERSION_FILE" | head -n1 | cut -d'=' -f2- | tr -d '[:space:]'
}

CURR_NAME="$(read_prop VERSION_NAME)"
CURR_CODE="$(read_prop VERSION_CODE)"
CURR_CHANNEL="$(read_prop RELEASE_CHANNEL)"

if [[ -z "$CURR_NAME" || -z "$CURR_CODE" || ! "$CURR_CODE" =~ ^[0-9]+$ ]]; then
    echo "Error: malformed $VERSION_FILE" >&2
    exit 1
fi

CURR_BASE="${CURR_NAME%%-*}"
if [[ ! "$CURR_BASE" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    echo "Error: cannot parse base semver from VERSION_NAME='$CURR_NAME'" >&2
    exit 1
fi

if [[ -n "$OVERRIDE_SEMVER" ]]; then
    if [[ ! "$OVERRIDE_SEMVER" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
        echo "Error: [major.minor.patch] must match X.Y.Z (got '$OVERRIDE_SEMVER')." >&2
        exit 1
    fi
    NEW_BASE="$OVERRIDE_SEMVER"
else
    NEW_BASE="$CURR_BASE"
fi

if [[ "$TARGET_CHANNEL" == "stable" ]]; then
    NEW_NAME="$NEW_BASE"
else
    if [[ "$NEW_BASE" == "$CURR_BASE" && "$CURR_NAME" =~ ^${CURR_BASE}-${TARGET_CHANNEL}\.([0-9]+)$ ]]; then
        PREV_NUM="${BASH_REMATCH[1]}"
        NEXT_NUM=$((PREV_NUM + 1))
        NEW_NAME="${NEW_BASE}-${TARGET_CHANNEL}.${NEXT_NUM}"
    else
        NEW_NAME="${NEW_BASE}-${TARGET_CHANNEL}.1"
    fi
fi

NEW_CODE=$((CURR_CODE + 1))
TAG_NAME="v${NEW_NAME}"

# Ensure no duplicate tag exists locally
if git -C "$REPO_ROOT" rev-parse -q --verify "refs/tags/${TAG_NAME}" >/dev/null 2>&1; then
    echo "Error: local Git tag '${TAG_NAME}' already exists." >&2
    exit 1
fi

# Check remote tags if origin is configured (gracefully handle offline environments)
if git -C "$REPO_ROOT" remote get-url origin >/dev/null 2>&1; then
    if REMOTE_OUT="$(git -C "$REPO_ROOT" ls-remote --tags origin "refs/tags/${TAG_NAME}" 2>/dev/null)"; then
        if [[ -n "$REMOTE_OUT" ]]; then
            echo "Error: remote Git tag '${TAG_NAME}' already exists on origin." >&2
            exit 1
        fi
    else
        echo "Warning: unable to query remote origin tags (offline or unreachable); checked local tags only." >&2
    fi
fi

cat > "$VERSION_FILE" <<EOF
VERSION_NAME=${NEW_NAME}
VERSION_CODE=${NEW_CODE}
RELEASE_CHANNEL=${TARGET_CHANNEL}
EOF

echo "Updated version.properties:"
echo "  VERSION_NAME:    ${CURR_NAME} -> ${NEW_NAME}"
echo "  VERSION_CODE:    ${CURR_CODE} -> ${NEW_CODE}"
echo "  RELEASE_CHANNEL: ${CURR_CHANNEL} -> ${TARGET_CHANNEL}"
