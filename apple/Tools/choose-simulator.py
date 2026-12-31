"""Choose an available phone / tablet on iOS 17+ from simctl's JSON stream."""
import json
import os
import re
import sys


def choose(data, kind, major=""):
    if kind not in ("iPad", "iPhone"):
        raise ValueError("Use iPhone or iPad")
    if major and not major.isdigit():
        raise ValueError("SLOVO_IOS_MAJOR must be an integer")
    candidates = []
    for runtime, devices in data["devices"].items():
        match = re.search(r"\.SimRuntime\.iOS-([0-9-]+)$", runtime)
        if not match:
            continue
        version = tuple(map(int, match[1].split("-")))
        if version[0] < 17 or (major and version[0] != int(major)):
            continue
        for device in devices:
            name = device["name"]
            if not name.startswith(kind) or not device.get("isAvailable", True):
                continue
            rank = int("11-inch" in name) if kind == "iPad" else int("Max" not in name)
            candidates.append((version, rank, name, device["udid"]))
    if not candidates:
        raise ValueError("Missing available " + kind + " on iOS " + (major or "17+"))
    return max(candidates)[-1]


if __name__ == "__main__":
    try:
        print(choose(json.load(sys.stdin), sys.argv[1], os.environ.get("SLOVO_IOS_MAJOR", "")))
    except ValueError as exc:
        raise SystemExit(str(exc))

