import os
from pathlib import Path
import subprocess
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "ci-android-sdk.sh"


class AndroidSdkSetupTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.sdk = self.root / "sdk"
        self.bin = self.root / "bin"
        self.bin.mkdir()
        self.calls = self.root / "calls"
        manager = self.bin / "sdkmanager"
        manager.write_text('#!/bin/sh\nprintf "%s\\n" "$*" >> "$SDK_CALLS"\nexit "${SDK_STATUS:-0}"\n')
        manager.chmod(0o755)
        self.env = dict(os.environ, ANDROID_HOME=str(self.sdk),
                        SDK_CALLS=str(self.calls), PATH=str(self.bin) + os.pathsep + os.environ["PATH"])

    def install_sdk(self):
        platform = self.sdk / "platforms/android-37.0"
        tools = self.sdk / "build-tools/37.0.0"
        platform.mkdir(parents=True)
        tools.mkdir(parents=True)
        for file in (platform / "android.jar", platform / "source.properties", tools / "source.properties"):
            file.touch()
        for name in ("aapt", "aapt2", "apksigner", "zipalign"):
            file = tools / name
            file.touch()
            file.chmod(0o755)

    def run_setup(self, **env):
        return subprocess.run(["bash", str(SCRIPT)], env=dict(self.env, **env),
                              capture_output=True, text=True)

    def test_reuses_complete_sdk_and_creates_agp_alias(self):
        self.install_sdk()
        result = self.run_setup()
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertFalse(self.calls.exists())
        self.assertEqual("android-37.0", os.readlink(self.sdk / "platforms/android-37"))
        self.assertEqual(0, self.run_setup().returncode)

    def test_incomplete_install_is_rejected_after_install_attempt(self):
        self.install_sdk()
        (self.sdk / "build-tools/37.0.0/apksigner").unlink()
        result = self.run_setup()
        self.assertNotEqual(0, result.returncode)
        self.assertIn("platforms;android-37.0 build-tools;37.0.0", self.calls.read_text())
        self.assertFalse((self.sdk / "platforms/android-37").exists())

    def test_sdkmanager_failure_is_not_hidden(self):
        result = self.run_setup(SDK_STATUS="7")
        self.assertEqual(7, result.returncode)


if __name__ == "__main__":
    unittest.main()
