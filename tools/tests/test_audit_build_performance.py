import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from audit_build_performance import measure_incremental
from audit_build_cache import configuration_input_invalidated
from build_audit_common import apk_fingerprint, audit_versions, build_environment, run_gradle, summarize_timings, verify_cache_restore, relevant_cache_hits


class BuildPerformanceAuditTest(unittest.TestCase):
    def test_versions_follow_gradle_and_keep_security_floor(self):
        with tempfile.TemporaryDirectory() as tmp:
            project = Path(tmp)
            (project / "app").mkdir()
            root = project / "build.gradle"
            (project / "app/build.gradle").write_text("  implementation 'org.jsoup:jsoup:1.25.0'\n")
            root.write_text("  classpath('com.android.tools.build:gradle:9.6.0') {\n"
                            "  classpath 'org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.22'\n")
            self.assertEqual(audit_versions(project), {
                "com.android.tools.build:gradle": "9.6.0",
                "org.jsoup:jsoup": "1.25.0",
                "org.jetbrains.kotlin:kotlin-gradle-plugin": "2.4.22",
            })
            root.write_text(root.read_text().replace("2.4.22", "2.4.19"))
            with self.assertRaisesRegex(RuntimeError, "security floor"):
                audit_versions(project)
            root.write_text(root.read_text().replace("2.4.19", "2.4.+"))
            with self.assertRaisesRegex(RuntimeError, "literal declaration"):
                audit_versions(project)

    def test_removes_signing_and_ci_credentials(self):
        with patch.dict(os.environ, {
            "HISSI_KEYSTORE_PASSWORD": "test",
            "HISSI_KEYSTORE_PATH": "test",
            "GH_TOKEN": "test",
            "GITHUB_TOKEN": "test",
            "GRADLE_ENCRYPTION_KEY": "test",
            "PATH": "/usr/bin",
        }, clear=True):
            self.assertEqual(build_environment(), {"PATH": "/usr/bin"})

    def test_fingerprint_checks_entries_and_rejects_multiple_apks(self):
        with tempfile.TemporaryDirectory() as tmp:
            project = Path(tmp)
            output = project / "app/build/outputs/apk/release"
            output.mkdir(parents=True)
            with self.assertRaises(RuntimeError):
                apk_fingerprint(project)
            with ZipFile(output / "one.apk", "w") as apk:
                apk.writestr("classes.dex", b"test")
            digest, entries = apk_fingerprint(project)
            self.assertEqual(len(digest), 64)
            self.assertEqual(list(entries), ["classes.dex"])
            (output / "two.apk").touch()
            with self.assertRaises(RuntimeError):
                apk_fingerprint(project)

    def test_cache_restore_requires_hits_and_uncached_reference(self):
        reference = ("hash", {"classes.dex": "contents"})
        self.assertEqual(verify_cache_restore(reference, reference, reference, 0), "INCONCLUSIVE")
        self.assertEqual(verify_cache_restore(reference, reference, reference, 1), "PASS")
        with self.assertRaisesRegex(RuntimeError, "uncached build"):
            verify_cache_restore(reference, ("other", {}), ("other", {}), 1)

    def test_cache_byte_difference_is_inconclusive(self):
        reference = ("hash", {"classes.dex": "contents"})
        self.assertEqual(verify_cache_restore(reference, reference, ("different", reference[1]), 1), "INCONCLUSIVE")

    def test_relevant_cache_hits(self):
        output = "> Task :other:compileReleaseKotlin FROM-CACHE\n> Task :app:compileReleaseKotlin FROM-CACHE\n> Task :app:assembleRelease FROM-CACHE"
        self.assertEqual(relevant_cache_hits(output), [":app:compileReleaseKotlin"])

    def test_configuration_input_requires_new_entry(self):
        self.assertTrue(configuration_input_invalidated("Configuration cache entry stored."))
        self.assertFalse(configuration_input_invalidated("Reusing configuration cache."))
        self.assertFalse(configuration_input_invalidated("BUILD SUCCESSFUL"))

    def test_summary_uses_medians(self):
        result = summarize_timings({"baseline": [10, 20, 100], "development": [8, 10, 12]})
        self.assertEqual(result["improvement_percent"], 50.0)

    def test_incremental_probe_removed_on_failure(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            source = root / "app/src/main/java"
            source.mkdir(parents=True)
            def fail(*args, **kwargs):
                raise RuntimeError("build failed")
            with self.assertRaisesRegex(RuntimeError, "build failed"):
                measure_incremental(root, fail, [], "test")
            self.assertFalse((source / "HissiBuildAuditProbe.kt").exists())

    def test_failed_gradle_is_reported(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp)
            failure = subprocess.CompletedProcess(["gradle"], 1)
            with patch("build_audit_common.subprocess.run", return_value=failure):
                code, _, _ = run_gradle(path, ["help"], path, "optional", {}, required=False)
                self.assertEqual(code, 1)
                with self.assertRaises(RuntimeError):
                    run_gradle(path, ["help"], path, "required", {})
