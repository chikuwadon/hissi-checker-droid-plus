"""Configuration and local build cache safety checks."""

import re
from build_audit_common import apk_fingerprint, selected_versions, validate_snapshot_structure, verify_cache_restore, relevant_cache_hits


def configuration_input_invalidated(output):
    return ("Configuration cache entry stored" in output
            and "Reusing configuration cache" not in output
            and "Configuration cache entry reused" not in output)


def audit_cache(project, tmp, env, run, no_cache, offline, expected, kotlin_version, report):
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
    run(project, [*offline, ":app:clean"], "clean-configuration-reference")
    run(project, [*offline, *qa], "configuration-reference")
    cc_reference = apk_fingerprint(project)
    _, off_reuse_s, _ = run(project, [*offline, *qa], "configuration-off-reuse")
    run(project, [*offline, ":app:clean"], "clean-configuration")
    cc_flags = ["--offline", "--no-build-cache", "--configuration-cache",
                "--configuration-cache-problems=fail", *qa]
    first, first_s, first_log = run(project, cc_flags, "configuration-store", required=False)
    second, second_s, second_log = (1, None, "")
    if first == 0:
        if apk_fingerprint(project)[1] != cc_reference[1]:
            raise RuntimeError("Configuration cache store changed APK contents")
        second, second_s, second_log = run(
            project, cc_flags, "configuration-reuse", required=False
        )
    reused = "Reusing configuration cache" in second_log or "Configuration cache entry reused" in second_log
    if second == 0 and apk_fingerprint(project)[1] != cc_reference[1]:
        raise RuntimeError("Configuration cache reuse changed APK contents")
    report["configuration_cache"] = {
        "status": "PASS" if first == 0 and second == 0 and reused else "INCONCLUSIVE",
        "off_reuse_seconds": off_reuse_s,
        "compatible": first == 0 and second == 0 and reused,
        "store_exit": first, "reuse_exit": second, "reused": reused,
        "store_seconds": first_s, "reuse_seconds": second_s,
    }
    if first == 0 and second == 0 and reused:
        properties = project / "settings.gradle"
        original = properties.read_bytes()
        try:
            properties.write_bytes(original + b"\n// Configuration cache audit input probe\n")
            code, _, output = run(project, cc_flags, "configuration-input-change")
            if code != 0 or not configuration_input_invalidated(output):
                raise RuntimeError("Configuration cache did not invalidate after settings script change")
            if apk_fingerprint(project)[1] != cc_reference[1]:
                raise RuntimeError("Configuration input change altered APK contents")
            report["configuration_cache"]["input_invalidated"] = True
        finally:
            properties.write_bytes(original)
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
    relevant_hits = relevant_cache_hits(restore_log)
    status = verify_cache_restore(reference, (first_hash, first_entries),
                                  (second_hash, second_entries), len(relevant_hits))
    # Change a packaged asset to verify that a cache hit cannot restore stale APK contents.
    assets = project / "app/src/main/assets"
    existed = assets.exists()
    assets.mkdir(parents=True, exist_ok=True)
    probe = assets / "hissi-build-audit-probe.txt"
    if probe.exists():
        raise RuntimeError("Audit probe already exists")
    try:
        probe.write_text("audit-input-v1", encoding="utf-8")
        run(project, [*offline, ":app:clean"], "clean-changed-reference")
        run(project, [*offline, ":app:assembleRelease"], "changed-reference")
        changed_reference = apk_fingerprint(project)
        if changed_reference[1] == reference[1]:
            raise RuntimeError("Audit asset did not change APK contents")
        run(project, [*offline, ":app:clean"], "clean-changed-cache")
        run(project, [*cache_flags, ":app:assembleRelease"], "changed-cache")
        if apk_fingerprint(project)[1] != changed_reference[1]:
            raise RuntimeError("Stale cached APK after input change")
    finally:
        probe.unlink(missing_ok=True)
        if not existed and not any(assets.iterdir()):
            assets.rmdir()
    report["build_cache"] = {
        "changed_input_matches_uncached": True,
        "status": status,
        "reference_apk_bytes_identical": reference[0] == second_hash,
        "scope": "private temporary local directory only",
        "restored_tasks": hits, "relevant_restored_tasks": relevant_hits, "populate_seconds": populate_s,
        "restore_seconds": restore_s, "apk_entries_identical": True,
        "apk_bytes_identical": first_hash == second_hash,
        "default_enabled": False,
    }
