"""Tests for the project analyzer and evidence-based scoring helper."""

from __future__ import annotations

import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "scripts"))

from analyze_project import analyze_project  # noqa: E402
from score_design import ReviewInputError, WEIGHTS, calculate_score  # noqa: E402


class ProjectAnalyzerTests(unittest.TestCase):
    def test_detects_flutter_project_and_theme_signals(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "pubspec.yaml").write_text(
                "name: sample\n"
                "dependencies:\n"
                "  flutter:\n"
                "    sdk: flutter\n"
                "  go_router: ^14.0.0\n",
                encoding="utf-8",
            )
            source = root / "lib" / "main.dart"
            source.parent.mkdir()
            source.write_text(
                "final theme = ThemeData(useMaterial3: true);",
                encoding="utf-8",
            )
            (root / ".env").write_text("SECRET=do-not-read", encoding="utf-8")

            result = analyze_project(root)

            self.assertIn("Flutter", result["frameworks"])
            self.assertIn("Android", result["platforms"])
            self.assertIn("iOS", result["platforms"])
            self.assertIn("lib/main.dart", result["theme_signals"]["flutter"])
            self.assertNotIn(".env", result["manifests"])

    def test_detects_compose_version_in_gradle(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            gradle = root / "app" / "build.gradle.kts"
            gradle.parent.mkdir()
            gradle.write_text(
                'implementation("androidx.compose.material3:material3:1.5.0")',
                encoding="utf-8",
            )
            (root / "app" / "MainActivity.kt").write_text(
                "import androidx.compose.material3.MaterialTheme",
                encoding="utf-8",
            )
            result = analyze_project(root)
            self.assertIn("Jetpack Compose", result["frameworks"])
            self.assertEqual(
                result["dependencies"]["androidx.compose.material3:material3"], "1.5.0"
            )

    def test_rejects_missing_project_directory(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            with self.assertRaises(ValueError):
                analyze_project(Path(directory) / "missing")


class DesignScoringTests(unittest.TestCase):
    def _document(self, status: str = "pass") -> dict:
        return {
            "project": "Test",
            "checks": {
                name: {
                    "status": status,
                    "evidence": f"Evidence for {name}",
                }
                for name in WEIGHTS
            },
        }

    def test_all_pass_scores_100(self) -> None:
        result = calculate_score(self._document())
        self.assertEqual(result["score"], 100.0)
        self.assertEqual(result["applicable_weight"], 100)

    def test_partial_is_half_weight(self) -> None:
        document = self._document()
        document["checks"]["material_foundations"]["status"] = "partial"
        self.assertEqual(calculate_score(document)["score"], 90.0)

    def test_not_applicable_is_removed_from_denominator(self) -> None:
        document = self._document()
        document["checks"]["adaptive_layout"]["status"] = "na"
        result = calculate_score(document)
        self.assertEqual(result["score"], 100.0)
        self.assertEqual(result["applicable_weight"], 90)
        self.assertEqual(result["excluded_weight"], 10)

    def test_missing_category_is_rejected(self) -> None:
        document = self._document()
        del document["checks"]["verification"]
        with self.assertRaises(ReviewInputError):
            calculate_score(document)

    def test_missing_evidence_is_rejected(self) -> None:
        document = self._document()
        document["checks"]["verification"]["evidence"] = " "
        with self.assertRaises(ReviewInputError):
            calculate_score(document)

    def test_all_not_applicable_is_rejected(self) -> None:
        with self.assertRaises(ReviewInputError):
            calculate_score(self._document("na"))


if __name__ == "__main__":
    unittest.main()
