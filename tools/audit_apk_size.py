#!/usr/bin/env python3
"""Compare compressed APK entries without extracting or modifying either APK."""
import argparse
import json
from collections import Counter
from pathlib import Path
from zipfile import ZipFile


def inventory(path):
    groups = Counter()
    with ZipFile(path) as apk:
        for entry in apk.infolist():
            if entry.is_dir():
                continue
            name = entry.filename
            group = "DEX" if name.endswith(".dex") else name.split("/")[0]
            groups[group] += entry.compress_size
    size = Path(path).stat().st_size
    groups["ZIP/signing overhead"] = size - sum(groups.values())
    return {"bytes": size, "groups": dict(sorted(groups.items()))}


def compare(before, after):
    return {
        "before": before, "after": after,
        "delta_bytes": after["bytes"] - before["bytes"],
        "group_delta": {key: after["groups"].get(key, 0) - before["groups"].get(key, 0)
                        for key in sorted(before["groups"].keys() | after["groups"].keys())},
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path)
    parser.add_argument("candidate", type=Path)
    args = parser.parse_args()
    print(json.dumps(compare(inventory(args.baseline), inventory(args.candidate)), indent=2))
