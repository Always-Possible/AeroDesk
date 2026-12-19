#!/usr/bin/env bash
set -euo pipefail

usage() {
    cat <<'EOF'
Usage: scripts/release.sh <alpha|beta|rc|stable> [major.minor.patch] [--yes]

Gated AeroDesk release tool:
  - Requires clean working tree on 'milestone-1' and passes scripts/preflight.sh
  - Keeps current version.properties if tag v<VERSION_NAME> does not exist and channel matches,
    otherwise calls scripts/bump_version.sh
  - Updates CHANGELOG.md from git log since previous tag
  - Dry-run by default (preview only); pass --yes to commit, merge to main, tag, and push
EOF
}

CHANNEL=""
OVERRIDE_SEMVER=""
CONFIRM=0

while [[ $# -gt 0 ]]; do
    case "$1" in
        alpha|beta|rc|stable)
            if [[ -n "$CHANNEL" ]]; then
                echo "Error: channel specified more than once." >&2
                exit 1
            fi
            CHANNEL="$1"
            shift
            ;;
        --yes)
            CONFIRM=1
            shift
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        *)
            if [[ "$1" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ && -z "$OVERRIDE_SEMVER" ]]; then
                OVERRIDE_SEMVER="$1"
                shift
            else
                echo "Error: unexpected argument '$1'" >&2
                usage >&2
                exit 1
            fi
            ;;
    esac
done

if [[ -z "$CHANNEL" ]]; then
    usage >&2
    exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$REPO_ROOT"

CURR_BRANCH="$(git rev-parse --abbrev-ref HEAD)"
if [[ "$CURR_BRANCH" != "milestone-1" ]]; then
    echo "Error: release.sh must be run from branch 'milestone-1' (current: '$CURR_BRANCH')." >&2
    exit 1
fi

if [[ -n "$(git status --porcelain)" ]]; then
    echo "Error: working tree is not clean. Commit or stash changes first." >&2
    exit 1
fi

"$SCRIPT_DIR/preflight.sh"

read_prop() {
    local key="$1"
    grep -E "^${key}=" "$REPO_ROOT/version.properties" | head -n1 | cut -d'=' -f2- | tr -d '[:space:]'
}

CURR_NAME="$(read_prop VERSION_NAME)"
CURR_CODE="$(read_prop VERSION_CODE)"
CURR_CHANNEL="$(read_prop RELEASE_CHANNEL)"
CURR_BASE="${CURR_NAME%%-*}"

tag_exists() {
    local tag="$1"
    if git rev-parse -q --verify "refs/tags/${tag}" >/dev/null 2>&1; then
        return 0
    fi
    if git remote get-url origin >/dev/null 2>&1; then
        local remote_match=""
        if remote_match="$(git ls-remote --tags origin "refs/tags/${tag}" 2>/dev/null)"; then
            if [[ -n "$remote_match" ]]; then
                return 0
            fi
        fi
    fi
    return 1
}

NEED_BUMP=1
if [[ "$CHANNEL" == "$CURR_CHANNEL" ]] && [[ -z "$OVERRIDE_SEMVER" || "$OVERRIDE_SEMVER" == "$CURR_BASE" ]]; then
    if ! tag_exists "v${CURR_NAME}"; then
        NEED_BUMP=0
    fi
fi

# Compute target version without modifying working tree during dry-run
if [[ "$NEED_BUMP" -eq 0 ]]; then
    TARGET_NAME="$CURR_NAME"
    TARGET_CODE="$CURR_CODE"
    TARGET_CHANNEL="$CURR_CHANNEL"
else
    NEW_BASE="${OVERRIDE_SEMVER:-$CURR_BASE}"
    if [[ "$CHANNEL" == "stable" ]]; then
        TARGET_NAME="$NEW_BASE"
    elif [[ "$NEW_BASE" == "$CURR_BASE" && "$CURR_NAME" =~ ^${CURR_BASE}-${CHANNEL}\.([0-9]+)$ ]]; then
        NEXT_NUM=$((BASH_REMATCH[1] + 1))
        TARGET_NAME="${NEW_BASE}-${CHANNEL}.${NEXT_NUM}"
    else
        TARGET_NAME="${NEW_BASE}-${CHANNEL}.1"
    fi
    TARGET_CODE=$((CURR_CODE + 1))
    TARGET_CHANNEL="$CHANNEL"
    if tag_exists "v${TARGET_NAME}"; then
        echo "Error: target tag 'v${TARGET_NAME}' already exists." >&2
        exit 1
    fi
fi

PREV_TAG="$(git describe --tags --abbrev=0 2>/dev/null || true)"
RELEASE_KIND="prerelease"
if [[ "$TARGET_CHANNEL" == "stable" ]]; then
    RELEASE_KIND="stable"
fi

GENERATED_SECTION="$(python3 - "$TARGET_NAME" "$PREV_TAG" <<'PYEOF'
import re
import subprocess
import sys

target_name, prev_tag = sys.argv[1:3]
rev_range = f"{prev_tag}..HEAD" if prev_tag else "HEAD"
raw = subprocess.check_output(
    ["git", "log", "--no-merges", "--pretty=%s", rev_range],
    text=True,
)
forbidden = re.compile(
    r"[g]emini|[a]ntigravity|[a]ntigem|[c]laude|[o]pencode|[c]odex|ai-[g]enerated",
    re.IGNORECASE,
)

added, changed, fixed, other = [], [], [], []
for line in raw.splitlines():
    msg = line.strip()
    if not msg or forbidden.search(msg):
        continue
    low = msg.lower()
    if low.startswith(("fix", "bugfix", "hotfix", "revert")) or " fix " in low:
        fixed.append(f"- {msg}")
    elif low.startswith(("feat", "add")) or low.startswith("implement"):
        added.append(f"- {msg}")
    elif low.startswith(("ci", "build", "chore", "refactor", "perf", "docs", "style")):
        changed.append(f"- {msg}")
    else:
        other.append(f"- {msg}")

prev_label = prev_tag if prev_tag else "initial"
out = [f"Upgrade Summary: {prev_label} -> v{target_name}", ""]
for title, items in [
    ("Added / Implemented", added),
    ("Changed / Optimised", changed),
    ("Fixed", fixed),
    ("Other", other),
]:
    if items:
        out.append(f"### {title}")
        out.extend(items)
        out.append("")

if not any([added, changed, fixed, other]):
    out.append("### Summary")
    out.append(f"- Release `v{target_name}` prepared from `milestone-1`.")
    out.append("")

out.append("Powered by Always Possible")
print("\n".join(out))
PYEOF
)"

echo "========================================"
echo "AeroDesk Release Preview"
echo "  Tag:             v${TARGET_NAME}"
echo "  Version Code:    ${TARGET_CODE}"
echo "  Channel:         ${TARGET_CHANNEL} (${RELEASE_KIND})"
echo "  Previous Tag:    ${PREV_TAG:-none (initial)}"
echo "  Bump Needed:     $([[ "$NEED_BUMP" -eq 1 ]] && echo "yes" || echo "no (using current version.properties)")"
echo "========================================"
echo "$GENERATED_SECTION"
echo "========================================"

if [[ "$CONFIRM" -ne 1 ]]; then
    echo "Dry-run only (no files changed, nothing committed or pushed). Re-run with --yes to publish."
    exit 0
fi

if [[ "$NEED_BUMP" -eq 1 ]]; then
    if [[ -n "$OVERRIDE_SEMVER" ]]; then
        "$SCRIPT_DIR/bump_version.sh" "$CHANNEL" "$OVERRIDE_SEMVER"
    else
        "$SCRIPT_DIR/bump_version.sh" "$CHANNEL"
    fi
fi

python3 - "$TARGET_NAME" "$GENERATED_SECTION" <<'PYEOF'
import datetime
import os
import re
import sys

target_name, section_body = sys.argv[1:3]
today = datetime.date.today().isoformat()
changelog_path = "CHANGELOG.md"

existing = ""
if os.path.isfile(changelog_path):
    with open(changelog_path, "r", encoding="utf-8") as f:
        existing = f.read()
else:
    existing = "# Changelog\n\nAll notable changes to **AeroDesk** (Powered by Always Possible) are documented in this file.\n"

new_header = f"## [{target_name}] - {today}\n\n{section_body.strip()}\n"
pattern = re.compile(
    rf"^##\s+\[{re.escape(target_name)}\][^\n]*\n.*?(?=^##\s+\[|\Z)",
    re.MULTILINE | re.DOTALL,
)

if pattern.search(existing):
    updated = pattern.sub(new_header + "\n", existing, count=1)
else:
    first_section = re.search(r"^##\s+\[", existing, re.MULTILINE)
    if first_section:
        idx = first_section.start()
        updated = existing[:idx] + new_header + "\n" + existing[idx:]
    else:
        updated = existing.rstrip() + "\n\n" + new_header

with open(changelog_path, "w", encoding="utf-8") as f:
    f.write(updated.rstrip() + "\n")
PYEOF

if ! git diff --quiet -- version.properties CHANGELOG.md; then
    git add version.properties CHANGELOG.md
    git commit -m "chore(release): prepare v${TARGET_NAME}"
fi

git push origin milestone-1

git checkout main
git pull --ff-only origin main
git merge --no-ff milestone-1 -m "Merge milestone-1 for v${TARGET_NAME}"
git tag -a "v${TARGET_NAME}" -m "AeroDesk v${TARGET_NAME} (${TARGET_CHANNEL}) - Powered by Always Possible"
git push origin main
git push origin "v${TARGET_NAME}"
git checkout milestone-1

echo "Release tag v${TARGET_NAME} pushed. Tracking CI build..."
"$SCRIPT_DIR/ci_watch.sh" --branch "v${TARGET_NAME}" --wait || true
echo "Release URL: https://github.com/alwayspossible0-pixal/AeroDesk/releases/tag/v${TARGET_NAME}"
