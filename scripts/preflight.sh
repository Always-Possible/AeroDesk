#!/usr/bin/env bash
set -euo pipefail

SKIP_CI_CHECK=0
while [[ $# -gt 0 ]]; do
    case "$1" in
        --skip-ci-check)
            SKIP_CI_CHECK=1
            shift
            ;;
        -h|--help)
            echo "Usage: scripts/preflight.sh [--skip-ci-check]"
            exit 0
            ;;
        *)
            echo "Error: unknown argument '$1'" >&2
            exit 1
            ;;
    esac
done

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$REPO_ROOT"

echo "[1/7] CI conflict check..."
if [[ "$SKIP_CI_CHECK" -eq 0 ]]; then
    "$SCRIPT_DIR/ci_watch.sh" --check
else
    echo "Skipped (--skip-ci-check)."
fi

echo "[2/7] Checking protected root files..."
PROTECTED_FILES=(
    "LICENSE"
    "COMMERCIAL-LICENSE.md"
    "THIRD_PARTY_NOTICES.md"
    "README.md"
    ".gitignore"
)
for pf in "${PROTECTED_FILES[@]}"; do
    if [[ ! -f "$pf" ]]; then
        echo "Error: protected root file '$pf' is missing." >&2
        exit 1
    fi
    if ! git diff --quiet HEAD -- "$pf"; then
        echo "Error: protected root file '$pf' has been modified." >&2
        exit 1
    fi
done

echo "[3/7] Verifying SPDX license headers..."
EXPECTED_SPDX="// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial"
spdx_failed=0
while IFS= read -r -d '' src_file; do
    first_line="$(head -n 1 "$src_file" | tr -d '\r')"
    if [[ "$first_line" != "$EXPECTED_SPDX" ]]; then
        echo "Missing or invalid SPDX header: $src_file" >&2
        spdx_failed=1
    fi
done < <(find . -type f \( -name '*.kt' -o -name '*.java' -o -name '*.kts' \) -not -path './.git/*' -print0)
if [[ "$spdx_failed" -ne 0 ]]; then
    exit 1
fi

echo "[4/7] Validating XML and JSON files..."
python3 - <<'PYEOF'
import glob
import json
import sys
import xml.etree.ElementTree as ET

xml_files = sorted(glob.glob("**/src/**/*.xml", recursive=True))
for xf in xml_files:
    try:
        ET.parse(xf)
    except ET.ParseError as exc:
        print(f"XML syntax error in {xf}: {exc}", file=sys.stderr)
        sys.exit(1)

json_files = sorted(
    set(
        glob.glob("runtime-manifests/*.json")
        + glob.glob("runtime-manifests/src/**/*.json", recursive=True)
    )
)
for jf in json_files:
    try:
        with open(jf, "r", encoding="utf-8") as f:
            json.load(f)
    except Exception as exc:
        print(f"JSON syntax error in {jf}: {exc}", file=sys.stderr)
        sys.exit(1)

print(f"Validated {len(xml_files)} XML and {len(json_files)} JSON file(s).")
PYEOF

echo "[5/7] Checking shell script syntax..."
bash -n scripts/*.sh

echo "[6/7] Scanning tracked and pending files for forbidden attribution terms..."
FORBIDDEN_ERE="[g]emini|[a]ntigravity|[a]ntigem|[c]laude|[o]pencode|[c]odex|ai-[g]enerated"
if git grep -niE "$FORBIDDEN_ERE"; then
    echo "Error: forbidden attribution term found in tracked files." >&2
    exit 1
fi
while IFS= read -r untracked; do
    [[ -z "$untracked" ]] && continue
    if grep -niE "$FORBIDDEN_ERE" "$untracked" >/dev/null 2>&1; then
        echo "Error: forbidden attribution term found in untracked file '$untracked'." >&2
        exit 1
    fi
done < <(git ls-files --others --exclude-standard)

echo "[7/7] Blocking restricted secrets and binary artifacts..."
blocked=0
while IFS= read -r candidate; do
    [[ -z "$candidate" ]] && continue
    base="$(basename "$candidate")"
    case "$base" in
        *.jks|*.keystore|*.apk|*.aab|.env|keystore.properties)
            echo "Error: blocked file in working tree/index: $candidate" >&2
            blocked=1
            ;;
    esac
done < <(
    {
        git diff --cached --name-only
        git ls-files --others --exclude-standard
    } | sort -u
)
if [[ "$blocked" -ne 0 ]]; then
    exit 1
fi

echo "Preflight checks passed."
