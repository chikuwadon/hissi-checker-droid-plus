import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from ci_change_scope import version_only

class ChangeScopeTests(unittest.TestCase):
    base = "android {\n  versionCode = 157\n  versionName = '1.5.0-dev.6'\n}\n"
    def test_version_only(self):
        self.assertTrue(version_only(self.base, self.base.replace("157", "158").replace("dev.6", "dev.7")))
    def test_dependency_change(self):
        self.assertFalse(version_only(self.base, self.base.replace("157", "158") + "dependencies {}\n"))
    def test_unchanged(self):
        self.assertFalse(version_only(self.base, self.base))
    def test_missing_field(self):
        self.assertFalse(version_only("versionCode = 1", "versionCode = 2"))
    def test_duplicate_field(self):
        self.assertFalse(version_only(self.base, self.base + "versionCode = 158\n"))
    def test_expression(self):
        self.assertFalse(version_only(self.base, self.base.replace("157", "157 + 1")))
