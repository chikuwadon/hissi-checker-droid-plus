#!/usr/bin/env python3
"""Measure unsigned builds and test isolated caches."""

import argparse
import json
from pathlib import Path
import tempfile
from build_audit_common import audit_versions, build_environment, run_gradle, summarize_timings
from audit_build_cache import audit_cache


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
            audit_cache(project, tmp, env, run, no_cache, offline, expected, kotlin_version, report)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
