"""Shared helpers for isolated build audits."""

import hashlib
import json
import os
import re
import statistics
import subprocess
import time
from zipfile import ZipFile

def build_environment():
    env = os.environ.copy()
    for key in list(env):
        if key.startswith("HISSI_KEYSTORE_") or key in {
            "GH_TOKEN", "GITHUB_TOKEN", "ACTIONS_RUNTIME_TOKEN",
            "ACTIONS_ID_TOKEN_REQUEST_TOKEN", "GRADLE_ENCRYPTION_KEY",
        }:
            env.pop(key)
    return env


def apk_fingerprint(directory):
    files = list((directory / "app/build/outputs/apk/release").glob("*.apk"))
    if len(files) != 1:
        raise RuntimeError(f"Expected one unsigned release APK, found {len(files)}")
    path = files[0]
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    with ZipFile(path) as archive:
        names = archive.namelist()
        if len(names) != len(set(names)):
            raise RuntimeError("Duplicate APK ZIP entries")
        entries = {
            entry.filename: (hashlib.sha256(archive.read(entry)).hexdigest(),
                             entry.compress_type, entry.external_attr)
            for entry in archive.infolist() if not entry.is_dir()
        }
    return digest, entries


def verify_cache_restore(reference, populated, restored, hits):
    if reference[1] != populated[1] or reference[1] != restored[1]:
        raise RuntimeError("Cached APK contents differ from the uncached build")
    return "PASS" if hits > 0 and reference[0] == populated[0] == restored[0] else "INCONCLUSIVE"


def relevant_cache_hits(output):
    return re.findall(r"^> Task (:app:(?:compile|merge|process|dex|minify|shrink|package)[\w]*) FROM-CACHE$", output, re.MULTILINE)


def summarize_timings(samples):
    baseline = statistics.median(samples["baseline"])
    development = statistics.median(samples["development"])
    return {
        "baseline_median": baseline,
        "development_median": development,
        "improvement_percent": round((baseline - development) / baseline * 100, 2),
        "ranges": {key: [min(values), max(values)] for key, values in samples.items()},
    }


def selected_versions(snapshot, module):
    resolved = json.loads(snapshot.read_text(encoding="utf-8"))["manifests"]["settings.gradle"]["resolved"]
    prefix = f"org.jetbrains.kotlin:{module}:"
    return sorted(key.removeprefix(prefix) for key in resolved if key.startswith(prefix))


def declared_version(path, module, configuration):
    pattern = re.compile(
        r"^\s*" + re.escape(configuration) + r"\s*\(?\s*['\"]"
        + re.escape(module) + r":([0-9]+(?:\.[0-9]+){2})['\"]",
        re.MULTILINE,
    )
    versions = pattern.findall(path.read_text(encoding="utf-8"))
    if len(versions) != 1:
        raise RuntimeError(f"Expected one literal declaration for {module} in {path}")
    return versions[0]


def audit_versions(project):
    root = project / "build.gradle"
    versions = {
        "com.android.tools.build:gradle": declared_version(root, "com.android.tools.build:gradle", "classpath"),
        "org.jsoup:jsoup": declared_version(project / "app/build.gradle", "org.jsoup:jsoup", "implementation"),
        "org.jetbrains.kotlin:kotlin-gradle-plugin": declared_version(root, "org.jetbrains.kotlin:kotlin-gradle-plugin", "classpath"),
    }
    # Independent security floor for CVE-2026-53914.
    if tuple(map(int, versions["org.jetbrains.kotlin:kotlin-gradle-plugin"].split("."))) < (2, 4, 20):
        raise RuntimeError("Kotlin version is below the cache security floor")
    return versions


def validate_snapshot_structure(snapshot, expected):
    resolved = json.loads(snapshot.read_text(encoding="utf-8"))["manifests"]["settings.gradle"]["resolved"]
    for module in ("com.android.tools.build:gradle", "org.jsoup:jsoup"):
        required = f"{module}:{expected[module]}"
        if required not in resolved:
            raise RuntimeError(f"Missing selected dependency: {required}")
    for key, node in resolved.items():
        for dependency in node.get("dependencies", []):
            if dependency not in resolved:
                raise RuntimeError(f"Missing dependency edge: {key} -> {dependency}")


def run_gradle(directory, args, log_dir, name, env, required=True, daemon=True):
    start = time.monotonic()
    log = log_dir / (name + ".log")
    with log.open("w", encoding="utf-8") as stream:
        result = subprocess.run(
            ["gradle", "--daemon" if daemon else "--no-daemon", "--console=plain", *args],
            cwd=directory, env=env, stdout=stream, stderr=subprocess.STDOUT,
            check=False,
        )
    seconds = round(time.monotonic() - start, 3)
    output = log.read_text(encoding="utf-8", errors="replace")
    print(f"{name}: {seconds:.3f}s, exit={result.returncode}", flush=True)
    if result.returncode and required:
        print("\n".join(output.splitlines()[-50:]), flush=True)
        raise RuntimeError(f"{name} failed")
    return result.returncode, seconds, output


