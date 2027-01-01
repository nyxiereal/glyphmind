#!/usr/bin/env python3
"""Build GMD1 core data without embedding any model or lookup tables in Kotlin."""
import hashlib
import json
from pathlib import Path
import struct

ROOT = Path(__file__).resolve().parents[1]
DEST = ROOT / "build/dict-packs"
KINDS = ["map", "chars", "charSet", "set", "pairs", "list", "string"]


def utf(text):
    value = text.encode("utf-8")
    assert len(value) <= 65535
    return struct.pack(">H", len(value)) + value


def main():
    DEST.mkdir(parents=True, exist_ok=True)
    model = (ROOT / "data/detector.bin").read_bytes()
    assert hashlib.sha256(model).hexdigest() == json.loads((ROOT / "data/accuracy.json").read_text())["model_sha256"]
    unicode = json.loads((ROOT / "data/unicode16.json").read_text())
    binary = bytearray(b"GMD1" + struct.pack(">I", len(model)) + model)
    for name in ["letterBounds", "markBounds", "lowercaseRanges"]:
        values = unicode[name]
        binary += struct.pack(f">I{len(values)}i", len(values), *values)
    tables = json.loads((ROOT / "data/core-tables.json").read_text())
    aliases = dict((ROOT / "data/mandarin-variants.txt").read_text().split())
    aliases.update(tables["Mandarin.aliases"]["rows"])
    tables["Mandarin.aliases"]["rows"] = sorted(aliases.items())
    binary += struct.pack(">H", len(tables))
    for name, table in tables.items():
        rows = table["rows"]
        assert len({row[0] for row in rows}) == len(rows), name
        binary += utf(name) + bytes([KINDS.index(table["kind"])]) + struct.pack(">I", len(rows))
        for key, value in rows:
            binary += utf(key) + utf(value)
    output = DEST / "core.gmd"
    output.write_bytes(binary)
    pin = {"size": len(binary), "sha256": hashlib.sha256(binary).hexdigest(),
           "url": "https://github.com/nyxiereal/glyphmind/releases/download/dict-v3/core.gmd"}
    committed = ROOT / "data/core-pack.json"
    if committed.exists():
        assert json.loads(committed.read_text()) == pin, "Core data changed; review and update its pin"
    else:
        committed.write_text(json.dumps(pin, indent=2) + "\n")
    print(json.dumps(pin, indent=2))


if __name__ == "__main__":
    main()
