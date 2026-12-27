import io
import json
import os
from datetime import datetime, timedelta, timezone
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import stage6_audit as audit


NOW = datetime(2026, 12, 27, tzinfo=timezone.utc)
HEAD = "a" * 40
BASE = "b" * 40
CONFIG = "c" * 64
RUNTIME = "d" * 64


def run_record():
    return {
        "id": 123, "path": audit.WORKFLOW, "event": "pull_request",
        "status": "completed", "conclusion": "success", "head_sha": HEAD,
        "head_repository": {"full_name": audit.REPOSITORY},
        "actor": {"login": "chikuwadon"}, "triggering_actor": {"login": "chikuwadon"},
        "pull_requests": [{"number": 53}],
    }


def report_bytes():
    return json.dumps({
        "baseline": "v1.4.0",
        "clean_seconds": {"baseline": [30.0, 31.0], "development": [25.0, 26.0]},
        "security": {"snapshot_structure_validated": True, "remote_build_cache_used": False},
        "build_cache": {"default_enabled": False, "apk_entries_identical": True},
        "configuration_cache": {"compatible": False},
    }).encode()


def provenance(report):
    return {
        "schema": 1, "mode": "measured", "run_id": 123, "head_sha": HEAD,
        "pr": 53, "config_digest": CONFIG, "baseline_sha": BASE,
        "runtime_digest": RUNTIME, "measured_checkout_sha": HEAD,
        "measured_run_id": 123, "measured_at": NOW.isoformat(),
        "report_sha256": audit.digest(report),
    }


class Stage6AuditTest(unittest.TestCase):
    def test_only_successful_maintainer_runs_of_same_pr_are_trusted(self):
        self.assertTrue(audit.trusted_run(run_record(), 53))
        self.assertFalse(audit.trusted_run(run_record(), 54))
        for key, value in (
            ("path", ".github/workflows/other.yml"), ("event", "push"),
            ("status", "in_progress"), ("conclusion", "failure"),
            ("head_repository", {"full_name": "other/repo"}),
            ("actor", {"login": "other"}), ("triggering_actor", {"login": "other"}),
            ("head_sha", "bad"), ("pull_requests", []),
        ):
            with self.subTest(key=key):
                self.assertFalse(audit.trusted_run({**run_record(), key: value}, 53))

    def test_provenance_requires_matching_inputs_and_intact_report(self):
        report = report_bytes()
        p = provenance(report)
        args = (report, run_record(), 53, CONFIG, BASE, RUNTIME, NOW)
        self.assertTrue(audit.valid_provenance(p, *args))
        for key, value in (
            ("schema", 2), ("run_id", 124), ("head_sha", "e" * 40), ("pr", 54),
            ("config_digest", "e" * 64), ("baseline_sha", "e" * 40),
            ("runtime_digest", "e" * 64), ("report_sha256", "e" * 64),
            ("measured_checkout_sha", "invalid"), ("measured_run_id", 0),
            ("measured_at", (NOW - timedelta(days=8)).isoformat()),
            ("measured_at", (NOW + timedelta(seconds=1)).isoformat()),
            ("measured_at", "2026-12-27T00:00:00"),
        ):
            with self.subTest(key=key, value=value):
                self.assertFalse(audit.valid_provenance({**p, key: value}, *args))
        self.assertFalse(audit.valid_provenance(p, report + b" ", *args[1:]))
        self.assertTrue(audit.valid_provenance({**p, "mode": "reused"}, *args))

    def test_report_requires_safe_cache_evidence(self):
        report = json.loads(report_bytes())
        self.assertTrue(audit.valid_report(json.dumps(report).encode()))
        for section, key, value in (
            ("security", "remote_build_cache_used", True),
            ("security", "snapshot_structure_validated", False),
            ("build_cache", "default_enabled", True),
            ("build_cache", "apk_entries_identical", False),
            ("clean_seconds", "development", [0, 1]),
        ):
            changed = json.loads(report_bytes())
            changed[section][key] = value
            with self.subTest(section=section, key=key):
                self.assertFalse(audit.valid_report(json.dumps(changed).encode()))
        self.assertFalse(audit.valid_report(b"{}"))
        self.assertFalse(audit.valid_report(b"not json"))

    def test_archive_requires_unique_bounded_entries(self):
        def archive(entries):
            stream = io.BytesIO()
            with ZipFile(stream, "w") as z:
                for name, data in entries:
                    z.writestr(name, data)
            return stream.getvalue()
        report = report_bytes()
        p = provenance(report)
        entries = [("audit-provenance.json", json.dumps(p)), ("build-audit.json", report)]
        self.assertEqual(audit.read_archive(archive(entries)), (p, report))
        with self.assertRaises(ValueError):
            audit.read_archive(archive(entries[:1]))
        with self.assertRaises(ValueError):
            audit.read_archive(archive([entries[0], ("build-audit.json", b"x" * (audit.MAX_REPORT + 1))]))
        with self.assertRaises(ValueError):
            audit.read_archive(b"x" * (audit.MAX_ARCHIVE + 1))

    def test_missing_runtime_or_history_runs_fresh_audit(self):
        with patch.object(audit, "gh_json", side_effect=OSError) as gh:
            self.assertIsNone(audit.find_reusable(53, CONFIG, BASE, None, 999, NOW))
            gh.assert_not_called()
            self.assertIsNone(audit.find_reusable(53, CONFIG, BASE, RUNTIME, 999, NOW))
        with patch.object(audit, "gh_json", return_value={"workflow_runs": [run_record()]}), \
             patch.object(audit, "download_artifact", side_effect=ValueError):
            self.assertIsNone(audit.find_reusable(53, CONFIG, BASE, RUNTIME, 999, NOW))

    def test_history_reuse_requires_valid_report(self):
        report = report_bytes()
        p = provenance(report)
        with patch.object(audit, "gh_json", return_value={"workflow_runs": [run_record()]}), \
             patch.object(audit, "download_artifact", return_value=(p, report)):
            self.assertEqual(audit.find_reusable(53, CONFIG, BASE, RUNTIME, 999, NOW), (p, report))
            self.assertIsNone(audit.find_reusable(53, "e" * 64, BASE, RUNTIME, 999, NOW))

    def test_artifact_requires_matching_run_and_digest(self):
        artifact = {
            "id": 456, "name": audit.ARTIFACT, "expired": False, "size_in_bytes": 10,
            "digest": "sha256:" + "a" * 64,
            "workflow_run": {"id": 123, "head_sha": HEAD},
        }
        with patch.object(audit, "gh_json", return_value={"artifacts": [artifact]}), \
             patch.object(audit.subprocess, "run") as download:
            self.assertIsNone(audit.download_artifact(123, "b" * 40))
            download.assert_not_called()
            def corrupt_download(*args, **kwargs):
                kwargs["stdout"].write(b"corrupt")
            download.side_effect = corrupt_download
            self.assertIsNone(audit.download_artifact(123, HEAD))

    def test_fresh_audit_and_reuse_write_provenance(self):
        previous = Path.cwd()
        with tempfile.TemporaryDirectory() as tmp:
            try:
                os.chdir(tmp)
                def git(*args):
                    return subprocess.check_output(["git", *args], stderr=subprocess.DEVNULL).decode().strip()
                git("init", "-q")
                Path("build.gradle").write_text("old", encoding="utf-8")
                git("add", ".")
                identity = ("-c", "user.name=Test", "-c", "user.email=test@example.org")
                git(*identity, "commit", "-qm", "base")
                base = git("rev-parse", "HEAD")
                Path("build.gradle").write_text("new", encoding="utf-8")
                Path("tools").mkdir()
                # The stand-in checks that audit credentials never reach Gradle.
                Path("tools/audit_build_performance.py").write_text(
                    "import os, pathlib, sys\n"
                    "assert 'GH_TOKEN' not in os.environ\n"
                    "pathlib.Path(sys.argv[sys.argv.index('--output')+1]).write_bytes("
                    + repr(report_bytes()) + ")\n", encoding="utf-8"
                )
                git("add", ".")
                git(*identity, "commit", "-qm", "candidate")
                head = git("rev-parse", "HEAD")
                out = Path(tmp) / "out"
                env = {"GITHUB_REPOSITORY": audit.REPOSITORY, "GITHUB_ACTOR": "chikuwadon",
                       "GITHUB_EVENT_NAME": "pull_request", "HISSI_PR_NUMBER": "53",
                       "GITHUB_RUN_ID": "123", "HISSI_PR_HEAD_SHA": head, "GH_TOKEN": "secret"}
                argv = ["stage6_audit.py", "--base", base, "--baseline-sha", BASE,
                        "--baseline-dir", tmp, "--output-dir", str(out)]
                with patch.dict(os.environ, env), patch.object(sys, "argv", argv), \
                     patch.object(audit, "runtime_digest", return_value=RUNTIME), \
                     patch.object(audit, "find_reusable", return_value=None):
                    audit.main()
                first = json.loads((out / "audit-provenance.json").read_text())
                self.assertEqual(first["mode"], "measured")
                self.assertEqual(first["measured_checkout_sha"], head)
                env["GITHUB_RUN_ID"] = "124"
                with patch.dict(os.environ, env), patch.object(sys, "argv", argv), \
                     patch.object(audit, "runtime_digest", return_value=RUNTIME), \
                     patch.object(audit, "find_reusable", return_value=(first, report_bytes())):
                    audit.main()
                second = json.loads((out / "audit-provenance.json").read_text())
                self.assertEqual(second["mode"], "reused")
                self.assertEqual(second["measured_run_id"], 123)
                self.assertEqual(second["run_id"], 124)
            finally:
                os.chdir(previous)

    def test_configuration_digest_tracks_build_inputs(self):
        previous = Path.cwd()
        with tempfile.TemporaryDirectory() as tmp:
            try:
                os.chdir(tmp)
                def git(*args):
                    return subprocess.check_output(["git", *args], stderr=subprocess.DEVNULL)
                git("init", "-q")
                for name in ("app/build.gradle", "app/src/main/java/Test.kt",
                             "app/src/main/AndroidManifest.xml", "tools/check.py", "README.md"):
                    path = Path(name)
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_text("initial", encoding="utf-8")
                git("add", ".")
                git("-c", "user.name=Test", "-c", "user.email=test@example.org", "commit", "-qm", "base")
                initial = audit.config_digest("HEAD")
                Path("app/src/main/java/Test.kt").write_text("source change", encoding="utf-8")
                Path("README.md").write_text("documentation change", encoding="utf-8")
                git("add", ".")
                git("-c", "user.name=Test", "-c", "user.email=test@example.org", "commit", "-qm", "source")
                self.assertEqual(audit.config_digest("HEAD"), initial)
                Path("app/src/main/AndroidManifest.xml").write_text("manifest change", encoding="utf-8")
                git("add", ".")
                git("-c", "user.name=Test", "-c", "user.email=test@example.org", "commit", "-qm", "manifest")
                self.assertNotEqual(audit.config_digest("HEAD"), initial)
                manifest_digest = audit.config_digest("HEAD")
                Path("tools/check.py").write_text("tool change", encoding="utf-8")
                git("add", ".")
                git("-c", "user.name=Test", "-c", "user.email=test@example.org", "commit", "-qm", "tool")
                self.assertNotEqual(audit.config_digest("HEAD"), manifest_digest)
            finally:
                os.chdir(previous)


if __name__ == "__main__":
    unittest.main()
