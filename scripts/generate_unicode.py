#!/usr/bin/env python3
"""Generate Unicode 16 source tables for the downloadable core pack."""
import argparse
import json
from pathlib import Path
import unicodedata

VERSION = "16.0.0"
ROOT = Path(__file__).resolve().parents[1]


def boundaries(category):
    result = []
    inside = False
    for point in range(0x110000):
        present = unicodedata.category(chr(point)).startswith(category)
        if present != inside:
            result.append(point)
            inside = present
    if inside:
        result.append(0x110000)
    return result


def lower_ranges():
    ranges = []
    for point in range(0x110000):
        lowered = chr(point).lower()
        if len(lowered) != 1:
            assert point == 0x130 and lowered == "i\u0307"
            continue
        delta = ord(lowered) - point
        if delta == 0:
            continue
        if ranges and ranges[-1][1] + 1 == point and ranges[-1][2] == delta:
            ranges[-1][1] = point
        else:
            ranges.append([point, point, delta])
    return [value for row in ranges for value in row]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    assert unicodedata.unidata_version == VERSION, f"Need Unicode {VERSION}, got {unicodedata.unidata_version}"
    tables = {"letterBounds": boundaries("L"), "markBounds": boundaries("M"), "lowercaseRanges": lower_ranges()}
    source = json.dumps(tables, separators=(",", ":")) + "\n"
    path = ROOT / "data/unicode16.json"
    if args.check:
        assert path.read_text() == source, "Unicode tables changed"
    else:
        path.write_text(source)


if __name__ == "__main__":
    main()
