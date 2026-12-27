#!/usr/bin/env python3
"""Reuse a recent, trusted Stage 6 configuration audit or run a fresh one.

Normal CI, signing and APK-size checks always run independently. The reused
timings and cache experiment describe the recorded checkout, not new sources.
No cache is enabled by this script for normal or signed builds.
"""

import argparse
from datetime import datetime, timedelta, timezone
import hashlib
import json
import math
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
from zipfile import BadZipFile, ZipFile

from audit_build_performance import build_environment


REPOSITORY = "chikuwadon/hissi-checker-droid-plus"
WORKFLOW = ".github/workflows/public-ci.yml"
ARTIFACT = "hissi-stage6-build-and-size-audit"
MAX_ARCHIVE = 4 * 1024 * 1024
MAX_REPORT = 1024 * 1024
MAX_AGE = timedelta(days=7)
SHA = re.compile(r"[0-9a-f]{40}")


def digest(data):
    return hashlib.sha256(data).hexdigest()


def git(*args):
    return subprocess.check_output(["git", *args])


def config_path(path):
    # Only exclude known source and documentation locations. Build scripts,
    # manifests, rules, tools and unknown new paths remain covered.
    if path.startswith("app/src/") and path.endswith((".kt", ".java")):
        return False
    if path.startswith((".agents/", "docs/")) and path.endswith(".md"):
        return False
    if path in {"README.md", "CHANGELOG.md", "AGENTS.md"}:
        return False
    return True


def config_digest(ref):
    entries = git("ls-tree", "-r", "-z", "--full-tree", ref).split(b"\0")
    selected = []
    for entry in entries:
        if not entry:
            continue
        _, path = entry.split(b"\t", 1)
        if config_path(os.fsdecode(path)):
            selected.append(entry)
    # Tree entries include paths, file modes and blob IDs.
    return digest(b"\0".join(selected))


def runtime_digest(env):
    # Missing runner/SDK identity means a fresh audit, never an inferred hit.
    keys = ("RUNNER_OS", "RUNNER_ARCH", "ImageOS", "ImageVersion")
    if any(not env.get(key) for key in keys):
        return None
    sdk = env.get("ANDROID_HOME") or env.get("ANDROID_SDK_ROOT")
    if not sdk:
        return None
    try:
        files = [Path(sdk) / "platforms/android-37/source.properties",
                 Path(sdk) / "build-tools/37.0.0/source.properties"]
        sdk_hashes = [digest(path.read_bytes()) for path in files]
        safe_env = build_environment()
        java = subprocess.check_output(["java", "-version"], stderr=subprocess.STDOUT,
                                       env=safe_env, timeout=30).decode()
        gradle = subprocess.check_output(["gradle", "--version"], stderr=subprocess.STDOUT,
                                         env=safe_env, timeout=60).decode()
        version = re.search(r"(?m)^Gradle ([^\s]+)", gradle)
        if not version:
            return None
    except (OSError, subprocess.SubprocessError, UnicodeError):
        return None
    identity = [*[env[key] for key in keys], sdk_hashes, java, version.group(1)]
    return digest(json.dumps(identity, sort_keys=True).encode())


def gh_json(endpoint):
    return json.loads(subprocess.check_output(
        ["gh", "api", endpoint], timeout=60, stderr=subprocess.DEVNULL
    ))


def trusted_run(run, pr):
    return (
        run.get("path") == WORKFLOW
        and run.get("event") == "pull_request"
        and run.get("status") == "completed"
        and run.get("conclusion") == "success"
        and (run.get("head_repository") or {}).get("full_name") == REPOSITORY
        and (run.get("actor") or {}).get("login") == "chikuwadon"
        and (run.get("triggering_actor") or {}).get("login") == "chikuwadon"
        and any(item.get("number") == pr for item in run.get("pull_requests", []))
        and bool(SHA.fullmatch(run.get("head_sha") or ""))
    )


def read_archive(raw):
    import io
    if len(raw) > MAX_ARCHIVE:
        raise ValueError("artifact too large")
    with ZipFile(io.BytesIO(raw)) as archive:
        names = archive.namelist()
        for name in ("audit-provenance.json", "build-audit.json"):
            if names.count(name) != 1 or archive.getinfo(name).file_size > MAX_REPORT:
                raise ValueError("invalid audit artifact")
        return (json.loads(archive.read("audit-provenance.json")),
                archive.read("build-audit.json"))


def valid_report(raw):
    try:
        report = json.loads(raw)
        times = report["clean_seconds"]
        values = times["baseline"] + times["development"]
        return (
            report["baseline"] == "v1.4.0"
            and len(times["baseline"]) == len(times["development"]) == 2
            and all(type(n) in (int, float) and math.isfinite(n) and n > 0 for n in values)
            and report["security"]["snapshot_structure_validated"] is True
            and report["security"]["remote_build_cache_used"] is False
            and report["build_cache"]["default_enabled"] is False
            and report["build_cache"]["apk_entries_identical"] is True
            and isinstance(report["configuration_cache"]["compatible"], bool)
        )
    except (KeyError, TypeError, ValueError):
        return False


def valid_provenance(p, report, run, pr, config, baseline, runtime, now):
    try:
        measured = datetime.fromisoformat(p["measured_at"])
        return (
            p["schema"] == 1 and p["mode"] in ("measured", "reused")
            and p["run_id"] == run["id"] and p["head_sha"] == run["head_sha"]
            and p["pr"] == pr and p["config_digest"] == config
            and p["baseline_sha"] == baseline and p["runtime_digest"] == runtime
            and bool(SHA.fullmatch(p["measured_checkout_sha"]))
            and type(p["measured_run_id"]) is int and p["measured_run_id"] > 0
            and timedelta(0) <= now - measured <= MAX_AGE
            and p["report_sha256"] == digest(report) and valid_report(report)
        )
    except (KeyError, TypeError, ValueError):
        return False


def download_artifact(run_id, head_sha):
    data = gh_json(f"repos/{REPOSITORY}/actions/runs/{run_id}/artifacts?per_page=100")
    candidates = [a for a in data.get("artifacts", [])
                  if a.get("name") == ARTIFACT and not a.get("expired")
                  and 0 < a.get("size_in_bytes", 0) <= MAX_ARCHIVE]
    if len(candidates) != 1:
        return None
    artifact = candidates[0]
    source = artifact.get("workflow_run") or {}
    if source.get("id") != run_id or source.get("head_sha") != head_sha:
        return None
    expected = artifact.get("digest") or ""
    if not re.fullmatch(r"sha256:[0-9a-f]{64}", expected):
        return None
    with tempfile.TemporaryFile() as stream:
        subprocess.run(["gh", "api", f"repos/{REPOSITORY}/actions/artifacts/{artifact['id']}/zip"],
                       stdout=stream, stderr=subprocess.DEVNULL, check=True, timeout=90)
        if stream.tell() > MAX_ARCHIVE:
            return None
        stream.seek(0)
        raw = stream.read()
    if digest(raw) != expected.removeprefix("sha256:"):
        return None
    return read_archive(raw)


def find_reusable(pr, config, baseline, runtime, current_run, now):
    if runtime is None:
        return None
    try:
        endpoint = (f"repos/{REPOSITORY}/actions/workflows/public-ci.yml/runs"
                    "?event=pull_request&status=success&per_page=30")
        runs = gh_json(endpoint).get("workflow_runs", [])
        checked = 0
        for run in runs:
            if run.get("id") == current_run or not trusted_run(run, pr):
                continue
            checked += 1
            if checked > 3:
                break
            try:
                result = download_artifact(run["id"], run["head_sha"])
                if result and valid_provenance(*result, run, pr, config, baseline, runtime, now):
                    return result
            except (OSError, subprocess.SubprocessError, ValueError, KeyError, TypeError,
                    AttributeError, OverflowError, BadZipFile, RuntimeError) as error:
                # A malformed, expired or unavailable artifact is a cache miss.
                # Never print API responses or credentials.
                print(f"Stage 6 artifact unavailable ({type(error).__name__})", flush=True)
    except (OSError, subprocess.SubprocessError, ValueError, KeyError, TypeError, AttributeError):
        print("Stage 6 history unavailable; running a fresh audit.", flush=True)
    return None


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", required=True)
    parser.add_argument("--baseline-sha", required=True)
    parser.add_argument("--baseline-dir", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    args = parser.parse_args()
    if not SHA.fullmatch(args.base) or not SHA.fullmatch(args.baseline_sha):
        parser.error("expected full commit SHAs")
    config = config_digest("HEAD")
    if config == config_digest(args.base):
        print("No Stage 6 build configuration changes.")
        return
    env = os.environ
    pr = int(env.get("HISSI_PR_NUMBER", "0"))
    run_id = int(env.get("GITHUB_RUN_ID", "0"))
    head = env.get("HISSI_PR_HEAD_SHA", "")
    if (env.get("GITHUB_REPOSITORY") != REPOSITORY or
            env.get("GITHUB_ACTOR") != "chikuwadon" or
            env.get("GITHUB_EVENT_NAME") != "pull_request" or
            not pr or not run_id or not SHA.fullmatch(head)):
        parser.error("Stage 6 audit requires a trusted maintainer pull request")
    checkout = git("rev-parse", "HEAD").decode().strip()
    runtime = runtime_digest(env)
    now = datetime.now(timezone.utc)
    result = find_reusable(pr, config, args.baseline_sha, runtime, run_id, now)
    args.output_dir.mkdir(parents=True, exist_ok=True)
    report_path = args.output_dir / "build-audit.json"
    if result:
        previous, report = result
        report_path.write_bytes(report)
        measured = {key: previous[key] for key in
                    ("measured_at", "measured_run_id", "measured_checkout_sha")}
        mode = "reused"
        print(f"Reusing Stage 6 configuration audit from run {measured['measured_run_id']}.",
              flush=True)
    else:
        report_path.unlink(missing_ok=True)
        subprocess.run([sys.executable, "tools/audit_build_performance.py",
                        "--baseline-dir", str(args.baseline_dir), "--output", str(report_path)],
                       env=build_environment(), check=True)
        report = report_path.read_bytes()
        if not valid_report(report):
            raise RuntimeError("Stage 6 report validation failed")
        measured = {"measured_at": now.isoformat(), "measured_run_id": run_id,
                    "measured_checkout_sha": checkout}
        mode = "measured"
    provenance = {
        "schema": 1, "mode": mode, "run_id": run_id, "head_sha": head, "pr": pr,
        "checkout_sha": checkout, "config_digest": config,
        "baseline_sha": args.baseline_sha, "runtime_digest": runtime,
        "report_sha256": digest(report), **measured,
    }
    (args.output_dir / "audit-provenance.json").write_text(
        json.dumps(provenance, indent=2) + "\n", encoding="utf-8"
    )


if __name__ == "__main__":
    main()
