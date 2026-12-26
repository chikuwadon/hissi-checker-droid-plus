import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from audit_build_performance import apk_fingerprint, build_environment, run_gradle


class BuildPerformanceAuditTest(unittest.TestCase):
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

    def test_failed_gradle_is_reported(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp)
            failure = subprocess.CompletedProcess(["gradle"], 1)
            with patch("audit_build_performance.subprocess.run", return_value=failure):
                code, _, _ = run_gradle(path, ["help"], path, "optional", {}, required=False)
                self.assertEqual(code, 1)
                with self.assertRaises(RuntimeError):
                    run_gradle(path, ["help"], path, "required", {})
