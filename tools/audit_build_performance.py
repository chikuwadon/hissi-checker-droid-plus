#!/usr/bin/env python3
"""Measure unsigned builds and test caches on a trusted, isolated runner.

Performance mode requires an extracted trusted baseline source tree. No signing
credentials are passed to Gradle. Results are written to the requested path.
"""

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import statistics
import subprocess
import tempfile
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
    return "PASS" if hits > 0 else "INCONCLUSIVE"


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


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--baseline-dir", type=Path)
    parser.add_argument("--baseline-label", default="v1.4.0")
    parser.add_argument("--mode", choices=("performance", "cache", "full"), default="full")
    parser.add_argument("--samples", type=int, choices=range(1, 6), default=3)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    project = Path.cwd().resolve()
    baseline = args.baseline_dir.resolve() if args.baseline_dir else None
    if args.mode != "cache" and (baseline is None or project == baseline or not (baseline / "app/build.gradle").is_file()):
        parser.error("performance measurement requires a separate baseline source tree")
    properties = (project / "gradle.properties").read_text(encoding="utf-8")
    for setting in ("org.gradle.caching=false", "systemProp.kotlin.caching.enabled=false"):
        if setting not in {line.strip() for line in properties.splitlines()}:
            parser.error(f"Expected the safe default {setting}")
    expected = audit_versions(project)
    kotlin_version = expected["org.jetbrains.kotlin:kotlin-gradle-plugin"]
    env = build_environment()
    report = {"mode": args.mode, "baseline": args.baseline_label if args.mode != "cache" else None, "method": {
        "task": ":app:assembleRelease",
        "clean_builds": args.samples,
        "dependency_cache": "warmed before timing",
        "build_cache": "disabled for timing",
        "configuration_cache": "disabled for timing",
        "signing": "unsigned for timing",
        "clock": "monotonic wall time including Gradle startup",
    }, "clean_seconds": {"baseline": [], "development": []}}
    with tempfile.TemporaryDirectory(prefix="hissi-build-audit-") as tmp:
        tmp = Path(tmp)
        # Keep logs and the isolated local cache private and out of uploaded artifacts.
        tmp.chmod(0o700)
        run = lambda directory, flags, name, **kw: run_gradle(
            directory, flags, tmp, name, env, **kw
        )
        no_cache = ["--no-build-cache", "--no-configuration-cache"]
        offline = ["--offline", *no_cache]
        if args.mode in ("performance", "full"):
            run(project, [*no_cache, ":app:assembleRelease"], "warm-development")
            run(baseline, [*no_cache, ":app:assembleRelease"], "warm-baseline")
            for iteration in range(1, args.samples + 1):
                order = [("baseline", baseline), ("development", project)]
                if iteration % 2 == 0:
                    order.reverse()
                for label, directory in order:
                    run(directory, [*offline, ":app:clean"], f"clean-{label}-{iteration}")
                    _, seconds, _ = run(directory, [*offline, ":app:assembleRelease"],
                                        f"timed-{label}-{iteration}")
                    report["clean_seconds"][label].append(seconds)

            report["clean_summary"] = summarize_timings(report["clean_seconds"])

        if args.mode in ("cache", "full"):
            # Validate the selected graph before allowing any build-cache trial.
            run(project, [*no_cache, "-I", "tools/resolved-dependency-snapshot.gradle",
                          ":app:compileDebugUnitTestKotlin", ":app:lintDebug",
                          ":app:assembleDebug", "exportResolvedDependencySnapshot"],
                "snapshot-debug", daemon=False)
            snapshot = project / "build/reports/dependencies/resolved-snapshot.json"
            # Detached AGP tool configurations can select their own versions. The
            # dedicated dependency-submission workflow validates its own graph.
            # Check the compiler and plugin in both variants for this cache audit.
            release_snapshot = tmp / "release-snapshot.json"
            run(project, [*no_cache, "-I", "tools/resolved-dependency-snapshot.gradle",
                          f"-PresolvedSnapshotOutput={release_snapshot}",
                          ":app:assembleRelease", "exportResolvedDependencySnapshot"],
                "snapshot-release", daemon=False)
            kotlin = {}
            for variant, graph in (("debug", snapshot), ("release", release_snapshot)):
                validate_snapshot_structure(graph, expected)
                kotlin[variant] = {}
                for module in ("kotlin-gradle-plugin", "kotlin-compiler-embeddable"):
                    versions = selected_versions(graph, module)
                    if kotlin_version not in versions or (
                        module == "kotlin-gradle-plugin" and versions != [kotlin_version]
                    ):
                        raise RuntimeError(f"Unexpected selected {variant} {module} versions: {versions}")
                    kotlin[variant][module] = versions
            report["security"] = {
                "selected_kotlin": kotlin,
                "declared_versions": expected,
                "snapshot_structure_validated": True,
                "full_dependency_audit": "separate audited dependency submission workflow",
                "cve_2026_53914_fixed_from": "2.4.20",
                "kotlin_caching_enabled": False,
                "remote_build_cache_used": False,
            }
            # Test strict configuration-cache storage and reuse on the normal QA tasks.
            qa = [":app:testDebugUnitTest", ":app:lintDebug", ":app:assembleDebug",
                  ":app:assembleRelease"]
            run(project, [*offline, ":app:clean"], "clean-configuration")
            cc_flags = ["--offline", "--no-build-cache", "--configuration-cache",
                        "--configuration-cache-problems=fail", *qa]
            first, first_s, first_log = run(project, cc_flags, "configuration-store", required=False)
            second, second_s, second_log = (1, None, "")
            if first == 0:
                second, second_s, second_log = run(
                    project, cc_flags, "configuration-reuse", required=False
                )
            reused = "Reusing configuration cache" in second_log or "Configuration cache entry reused" in second_log
            report["configuration_cache"] = {
                "compatible": first == 0 and second == 0 and reused,
                "store_exit": first, "reuse_exit": second, "reused": reused,
                "store_seconds": first_s, "reuse_seconds": second_s,
            }
            if first or second or not reused:
                relevant = first_log if first else second_log
                report["configuration_cache"]["diagnostics"] = [
                    line.replace(str(project), "<project>").replace(str(tmp), "<temporary>")
                    for line in relevant.splitlines()
                    if re.search(r"configuration cache problem|cannot serialize|not supported|"
                                 r"cannot be reused|discarded|FAILURE:", line, re.IGNORECASE)
                ][:12]
                print("\n".join(relevant.splitlines()[-35:]), flush=True)
                # A combined task graph can fail on one tool while normal app
                # builds remain compatible. Check the two app variants separately.
                report["configuration_cache"]["individual"] = {}
                for name, task in (("debug", ":app:assembleDebug"),
                                   ("release", ":app:assembleRelease")):
                    flags = ["--offline", "--no-build-cache", "--configuration-cache",
                             "--configuration-cache-problems=fail", task]
                    code, store_s, _ = run(project, flags, f"configuration-{name}-store", required=False)
                    reuse_code, reuse_s, output = (1, None, "")
                    if code == 0:
                        reuse_code, reuse_s, output = run(
                            project, flags, f"configuration-{name}-reuse", required=False
                        )
                    hit = "Reusing configuration cache" in output or "Configuration cache entry reused" in output
                    report["configuration_cache"]["individual"][name] = {
                        "compatible": code == 0 and reuse_code == 0 and hit,
                        "store_exit": code, "reuse_exit": reuse_code, "reused": hit,
                        "store_seconds": store_s, "reuse_seconds": reuse_s,
                    }
            _, incremental_s, _ = run(project, [*offline, *qa], "configuration-off-incremental")
            report["configuration_cache"]["off_incremental_seconds"] = incremental_s

            # Never share this cache, and refuse a remote cache configured by build logic.
            cache = tmp / "local-build-cache"
            cache.mkdir(mode=0o700)
            init = tmp / "isolated-cache.gradle"
            init.write_text("""gradle.settingsEvaluated { settings ->
      if (settings.buildCache.remote != null) {
        throw new GradleException('Remote build cache is forbidden for this audit')
      }
      settings.buildCache.local.directory = new File(System.getenv('HISSI_AUDIT_CACHE_DIR'))
      settings.buildCache.local.enabled = true
    }
    """, encoding="utf-8")
            env["HISSI_AUDIT_CACHE_DIR"] = str(cache)
            cache_flags = ["--offline", "--no-configuration-cache", "--build-cache",
                           "-I", str(init)]
            run(project, [*offline, ":app:clean"], "clean-cache-reference")
            run(project, [*offline, ":app:assembleRelease"], "cache-reference")
            reference = apk_fingerprint(project)
            run(project, [*offline, ":app:clean"], "clean-cache-populate")
            _, populate_s, _ = run(project, [*cache_flags, ":app:assembleRelease"], "cache-populate")
            first_hash, first_entries = apk_fingerprint(project)
            run(project, [*offline, ":app:clean"], "clean-cache-restore")
            _, restore_s, restore_log = run(project, [*cache_flags, ":app:assembleRelease"], "cache-restore")
            second_hash, second_entries = apk_fingerprint(project)
            hits = len(re.findall(r"^> Task .* FROM-CACHE$", restore_log, re.MULTILINE))
            status = verify_cache_restore(reference, (first_hash, first_entries),
                                          (second_hash, second_entries), hits)
            report["build_cache"] = {
                "status": status,
                "reference_apk_bytes_identical": reference[0] == second_hash,
                "scope": "private temporary local directory only",
                "restored_tasks": hits, "populate_seconds": populate_s,
                "restore_seconds": restore_s, "apk_entries_identical": True,
                "apk_bytes_identical": first_hash == second_hash,
                "default_enabled": False,
            }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
