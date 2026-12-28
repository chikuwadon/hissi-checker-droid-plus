from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[2]


class BuildAuditWorkflowTest(unittest.TestCase):
    def test_audit_is_manual_and_has_no_signing_secrets(self):
        workflow = (ROOT / ".github/workflows/build-performance-cache-audit.yml").read_text()
        events = re.search(r"(?ms)^on:\n(.*?)(?=^permissions:)", workflow)
        self.assertIsNotNone(events)
        self.assertRegex(events.group(1), r"^  workflow_dispatch:\n    inputs:")
        self.assertNotRegex(events.group(1), r"(?m)^  (push|pull_request|schedule):")
        self.assertIn("options: [performance, cache, full]", workflow)
        self.assertIn("contents: read", workflow)
        self.assertIn("persist-credentials: false", workflow)
        self.assertIn("cache-disabled: true", workflow)
        self.assertIn("tools/audit_build_performance.py", workflow)
        self.assertIn("actions/upload-artifact@", workflow)
        self.assertNotIn("secrets.", workflow)

    def test_retired_release_job_cannot_publish(self):
        workflow = (ROOT / ".github/workflows/public-ci.yml").read_text()
        for removed in ("publish-v1-4-0", "gh release create", "gh release edit",
                        "contents: write", "github.event.before", "baseline_version=v1.3.2"):
            self.assertNotIn(removed, workflow)
        self.assertIn("sha256sum -c SHA256SUMS.txt", workflow)

    def test_normal_ci_keeps_quality_and_signing_checks_without_audit(self):
        workflow = (ROOT / ".github/workflows/public-ci.yml").read_text()
        for required in (
            ":app:testDebugUnitTest", ":app:lintDebug", ":app:assembleDebug",
            "Build signed QA APK", "apksigner", "tools/audit_apk_size.py",
            "Archive APK size comparison", "Archive R8 mapping",
        ):
            with self.subTest(required=required):
                self.assertIn(required, workflow)
        for removed in ("audit_build_performance.py", "stage6_audit.py",
                        "hissi-stage6", "audit-provenance.json"):
            with self.subTest(removed=removed):
                self.assertNotIn(removed, workflow)


if __name__ == "__main__":
    unittest.main()
