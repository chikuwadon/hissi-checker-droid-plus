import sys
import tempfile
import unittest
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from audit_apk_size import inventory, compare


class ApkSizeTest(unittest.TestCase):
    def test_compressed_groups_and_overhead(self):
        with tempfile.TemporaryDirectory() as directory:
            a = Path(directory) / "a.apk"
            b = Path(directory) / "b.apk"
            for path, count in ((a, 100), (b, 200)):
                with ZipFile(path, "w", compression=ZIP_DEFLATED) as apk:
                    apk.writestr("classes.dex", bytes(range(count)))
                    apk.writestr("assets/example", "test")
            first, second = inventory(a), inventory(b)
            self.assertEqual(first["bytes"], sum(first["groups"].values()))
            self.assertEqual(second["bytes"], sum(second["groups"].values()))
            delta = compare(first, second)
            self.assertEqual(delta["delta_bytes"], sum(delta["group_delta"].values()))
            self.assertGreater(delta["group_delta"]["DEX"], 0)
            self.assertEqual(0, delta["group_delta"]["assets"])
