#!/usr/bin/env bash
set -euo pipefail

usage() {
    cat <<'EOF'
Usage: scripts/ci_watch.sh <--check|--status|--wait|--wait-full> [--branch <name>] [--export-downloads]

Modes:
  --check             Exit non-zero if target branch has a queued/in_progress CI run
  --status            Print a single-shot status line for the latest CI run
  --wait              Poll every 30s (max 120s); download & verify aerodesk-apk on success
  --wait-full         Poll every 30s (max 600s); download & verify aerodesk-apk on success

Options:
  --branch <name>     Target branch or tag name (default: current branch, or 'main' if detached)
  --export-downloads  Copy verified APK into Android Downloads/AeroDesk if writable
EOF
}

MODE=""
TARGET_BRANCH=""
EXPORT_DOWNLOADS=0

while [[ $# -gt 0 ]]; do
    case "$1" in
        --check|--status|--wait|--wait-full)
            if [[ -n "$MODE" ]]; then
                echo "Error: multiple mode flags specified ($MODE and $1)." >&2
                exit 1
            fi
            MODE="$1"
            shift
            ;;
        --branch)
            if [[ $# -lt 2 || -z "${2:-}" ]]; then
                echo "Error: --branch requires a value." >&2
                exit 1
            fi
            TARGET_BRANCH="$2"
            shift 2
            ;;
        --export-downloads)
            EXPORT_DOWNLOADS=1
            shift
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        *)
            echo "Error: unknown option '$1'" >&2
            usage >&2
            exit 1
            ;;
    esac
done

if [[ -z "$MODE" ]]; then
    usage >&2
    exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
LOCK_FILE="$REPO_ROOT/.ci-lock"
BUILDS_DIR="/home/always-possible/AeroDesk-builds"

cleanup() {
    rm -f "$LOCK_FILE" 2>/dev/null || true
}

acquire_lock() {
    if ! (set -o noclobber; printf '%s\n' "$$" > "$LOCK_FILE") 2>/dev/null; then
        local existing_pid=""
        existing_pid="$(cat "$LOCK_FILE" 2>/dev/null || true)"
        if [[ -n "$existing_pid" && "$existing_pid" =~ ^[0-9]+$ ]] && kill -0 "$existing_pid" 2>/dev/null; then
            echo "Error: another ci_watch.sh instance (PID $existing_pid) holds .ci-lock." >&2
            exit 1
        fi
        rm -f "$LOCK_FILE" 2>/dev/null || true
        if ! (set -o noclobber; printf '%s\n' "$$" > "$LOCK_FILE") 2>/dev/null; then
            echo "Error: failed to acquire .ci-lock atomically." >&2
            exit 1
        fi
    fi
    trap cleanup EXIT INT TERM
}

if [[ "$MODE" == "--wait" || "$MODE" == "--wait-full" ]]; then
    acquire_lock
fi

if [[ -z "$TARGET_BRANCH" ]]; then
    BRANCH_HEAD="$(git -C "$REPO_ROOT" rev-parse --abbrev-ref HEAD)"
    if [[ "$BRANCH_HEAD" == "HEAD" || -z "$BRANCH_HEAD" ]]; then
        TARGET_BRANCH="main"
    else
        TARGET_BRANCH="$BRANCH_HEAD"
    fi
fi

REMOTE_URL="$(git -C "$REPO_ROOT" remote get-url origin)"

notify_termux() {
    local title="$1"
    local content="$2"
    if command -v termux-notification >/dev/null 2>&1; then
        termux-notification --title "$title" --content "$content" >/dev/null 2>&1 || true
    fi
}

set +e
python3 - "$MODE" "$TARGET_BRANCH" "$REMOTE_URL" "$BUILDS_DIR" "$EXPORT_DOWNLOADS" <<'PYEOF'
import hashlib
import json
import os
import re
import shutil
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile

mode, branch, remote_url, builds_dir, export_flag = sys.argv[1:6]
export_downloads = export_flag == "1"


def parse_owner_repo(url: str) -> str:
    m = re.search(r"github\.com[:/]([^/]+/[^/.]+?)(?:\.git)?$", url.strip())
    if not m:
        raise RuntimeError(f"Cannot parse GitHub owner/repo from remote URL: {url}")
    return m.group(1)


def read_github_token() -> str:
    cred_path = os.path.expanduser("~/.git-credentials")
    if not os.path.isfile(cred_path):
        raise RuntimeError("~/.git-credentials not found; cannot authenticate to GitHub API.")
    with open(cred_path, "r", encoding="utf-8") as f:
        for raw_line in f:
            line = raw_line.strip()
            if not line or line.startswith("#"):
                continue
            parsed = urllib.parse.urlparse(line)
            if parsed.hostname and parsed.hostname.lower() == "github.com" and parsed.password:
                return urllib.parse.unquote(parsed.password)
    raise RuntimeError("No github.com token found in ~/.git-credentials.")


class NoAuthRedirectHandler(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        new_req = super().redirect_request(req, fp, code, msg, headers, newurl)
        if new_req is not None:
            new_host = urllib.parse.urlparse(newurl).hostname
            old_host = urllib.parse.urlparse(req.full_url).hostname
            if new_host != old_host and "Authorization" in new_req.headers:
                del new_req.headers["Authorization"]
        return new_req


opener = urllib.request.build_opener(NoAuthRedirectHandler())


def api_get_json(url: str, token: str) -> dict:
    req = urllib.request.Request(
        url,
        headers={
            "Accept": "application/vnd.github+json",
            "Authorization": f"Bearer {token}",
            "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": "AeroDesk-CI-Watch",
        },
    )
    try:
        with opener.open(req, timeout=20) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        if exc.code in (401, 403):
            raise RuntimeError(
                f"GitHub API returned HTTP {exc.code}. Ensure the PAT in ~/.git-credentials "
                "has 'Actions: Read' (or 'repo') permission."
            ) from None
        raise RuntimeError(f"GitHub API request failed with HTTP {exc.code}.") from None
    except urllib.error.URLError as exc:
        raise RuntimeError(f"Network error contacting GitHub API: {exc.reason}") from None


def download_file(url: str, token: str, dest_path: str) -> None:
    req = urllib.request.Request(
        url,
        headers={
            "Accept": "application/vnd.github+json",
            "Authorization": f"Bearer {token}",
            "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": "AeroDesk-CI-Watch",
        },
    )
    try:
        with opener.open(req, timeout=60) as resp, open(dest_path, "wb") as out:
            while True:
                chunk = resp.read(65536)
                if not chunk:
                    break
                out.write(chunk)
    except urllib.error.HTTPError as exc:
        if exc.code in (401, 403):
            raise RuntimeError(
                f"Artifact download returned HTTP {exc.code}. Ensure the PAT in ~/.git-credentials "
                "has 'Actions: Read' (or 'repo') permission."
            ) from None
        raise RuntimeError(f"Artifact download failed with HTTP {exc.code}.") from None


def latest_run(owner_repo: str, branch_name: str, token: str):
    q_branch = urllib.parse.quote(branch_name, safe="")
    url = f"https://api.github.com/repos/{owner_repo}/actions/runs?branch={q_branch}&per_page=1"
    data = api_get_json(url, token)
    runs = data.get("workflow_runs") or []
    if runs:
        return runs[0]
    fallback_url = f"https://api.github.com/repos/{owner_repo}/actions/runs?per_page=10"
    fallback_data = api_get_json(fallback_url, token)
    for r in fallback_data.get("workflow_runs") or []:
        if r.get("head_branch") == branch_name:
            return r
    return None


def try_export_to_downloads(apk_path: str) -> None:
    candidates = [
        "/storage/emulated/0/Download/AeroDesk",
        os.path.expanduser("~/storage/downloads/AeroDesk"),
    ]
    for target_dir in candidates:
        parent = os.path.dirname(target_dir)
        if not os.path.isdir(parent):
            continue
        try:
            os.makedirs(target_dir, exist_ok=True)
            dest = os.path.join(target_dir, os.path.basename(apk_path))
            shutil.copy2(apk_path, dest)
            print(f"Exported APK to Downloads: {dest}")
            return
        except OSError:
            continue
    print("Downloads export skipped (Android Download directory not mounted/writable).")


def download_and_verify_artifact(owner_repo: str, run_id: int, token: str) -> None:
    url = f"https://api.github.com/repos/{owner_repo}/actions/runs/{run_id}/artifacts"
    data = api_get_json(url, token)
    artifacts = data.get("artifacts") or []
    target = next((a for a in artifacts if a.get("name") == "aerodesk-apk"), None)
    if target is None:
        raise RuntimeError(f"Artifact 'aerodesk-apk' not found on run #{run_id}.")

    run_dir = os.path.join(builds_dir, f"run-{run_id}")
    os.makedirs(run_dir, exist_ok=True)
    zip_path = os.path.join(run_dir, "aerodesk-apk.zip")

    download_file(target["archive_download_url"], token, zip_path)
    with zipfile.ZipFile(zip_path, "r") as zf:
        zf.extractall(run_dir)
    os.remove(zip_path)

    apk_files = [f for f in os.listdir(run_dir) if f.endswith(".apk")]
    if not apk_files:
        raise RuntimeError(f"No .apk file extracted from aerodesk-apk artifact in {run_dir}.")

    sums_path = os.path.join(run_dir, "SHA256SUMS.txt")
    expected_sums = {}
    if os.path.isfile(sums_path):
        with open(sums_path, "r", encoding="utf-8") as sf:
            for line in sf:
                parts = line.strip().split()
                if len(parts) >= 2:
                    expected_sums[os.path.basename(parts[1])] = parts[0].lower()

    for apk_name in sorted(apk_files):
        apk_path = os.path.join(run_dir, apk_name)
        h = hashlib.sha256()
        with open(apk_path, "rb") as af:
            while True:
                blk = af.read(65536)
                if not blk:
                    break
                h.update(blk)
        actual_sha = h.hexdigest().lower()
        expected_sha = expected_sums.get(apk_name)
        if expected_sha and actual_sha != expected_sha:
            raise RuntimeError(
                f"SHA-256 mismatch for {apk_path}: expected {expected_sha}, got {actual_sha}"
            )
        status_note = "verified" if expected_sha else "computed"
        print(f"Downloaded APK: {apk_path}")
        print(f"SHA-256 ({status_note}): {actual_sha}")
        if export_downloads:
            try_export_to_downloads(apk_path)


def main() -> int:
    owner_repo = parse_owner_repo(remote_url)
    token = read_github_token()

    if mode == "--check":
        run = latest_run(owner_repo, branch, token)
        if run is None:
            print(f"CI clear on '{branch}': no workflow runs found.")
            return 0
        status = run.get("status", "unknown")
        run_id = run.get("id")
        sha = (run.get("head_sha") or "")[:7]
        if status in ("queued", "in_progress", "waiting", "pending"):
            print(
                f"CI busy on '{branch}': run #{run_id} ({sha}) is {status}. "
                "Wait before editing or pushing."
            )
            return 2
        conclusion = run.get("conclusion")
        print(f"CI clear on '{branch}': latest run #{run_id} ({sha}) {status}/{conclusion}.")
        return 0

    if mode == "--status":
        run = latest_run(owner_repo, branch, token)
        if run is None:
            print(f"[{branch}] No workflow runs found.")
            return 0
        print(
            f"[{branch}] run #{run.get('id')} ({(run.get('head_sha') or '')[:7]}): "
            f"status={run.get('status')} conclusion={run.get('conclusion')} "
            f"url={run.get('html_url')}"
        )
        return 0

    max_seconds = 600.0 if mode == "--wait-full" else 120.0
    deadline = time.monotonic() + max_seconds
    poll_interval = 30.0
    while True:
        run = latest_run(owner_repo, branch, token)
        if run is None:
            print(f"[{branch}] No workflow runs found yet.", flush=True)
        else:
            run_id = run.get("id")
            status = run.get("status", "unknown")
            conclusion = run.get("conclusion")
            sha = (run.get("head_sha") or "")[:7]
            print(f"[{branch}] run #{run_id} ({sha}): status={status} conclusion={conclusion}", flush=True)

            if status == "completed":
                if conclusion == "success":
                    download_and_verify_artifact(owner_repo, run_id, token)
                    return 10
                print(f"CI failed on run #{run_id} (conclusion={conclusion}): {run.get('html_url')}")
                return 11

        remaining = deadline - time.monotonic()
        if remaining <= 0:
            print(
                f"CI still running ({int(max_seconds)}s wait window reached) — "
                "re-run scripts/ci_watch.sh --status or scripts/ci_watch.sh --wait."
            )
            return 0
        time.sleep(min(poll_interval, remaining))


try:
    sys.exit(main())
except RuntimeError as err:
    print(f"Error: {err}", file=sys.stderr)
    sys.exit(1)
PYEOF
rc=$?
set -e

if [[ "$rc" -eq 10 ]]; then
    notify_termux "AeroDesk CI: success" "Build succeeded on ${TARGET_BRANCH}."
    exit 0
elif [[ "$rc" -eq 11 ]]; then
    notify_termux "AeroDesk CI: failed" "Build failed on ${TARGET_BRANCH}."
    exit 1
else
    exit "$rc"
fi
