#!/usr/bin/env python3
"""Build deterministic GJP1 and MPY1 packs from checksum-pinned published sources."""
import hashlib
import json
from pathlib import Path
import subprocess
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / "build/upstream"
DEST = ROOT / "build/dict-packs"
SOURCES = {
    "core": "9dec317cab2879474d39bffea4f3f481288d87952c9b5e19d6897b0d5e0d3613",
    "ipadic": "24909fd751c0b439f7af5131b080eb65bc85062f0c4977ca4a71c76abe74e0b6",
}

def main():
    CACHE.mkdir(parents=True, exist_ok=True)
    DEST.mkdir(parents=True, exist_ok=True)
    jars = []
    for module, checksum in SOURCES.items():
        name = f"kuromoji-{module}-0.9.0.jar"
        path = CACHE / name
        if not path.exists():
            path.write_bytes(urllib.request.urlopen(f"https://repo.maven.apache.org/maven2/com/atilika/kuromoji/kuromoji-{module}/0.9.0/{name}").read())
        assert hashlib.sha256(path.read_bytes()).hexdigest() == checksum, name
        jars.append(str(path))
    import os
    cp = os.pathsep.join(jars)
    subprocess.run(["javac", "-cp", cp, "-d", str(CACHE), str(ROOT / "scripts/ExportJapanese.java")], check=True)
    subprocess.run(["java", "-cp", cp + os.pathsep + str(CACHE), "ExportJapanese", str(DEST / "japanese.gjp")], check=True)
    subprocess.run(["python3", str(ROOT / "scripts/generate_mandarin_table.py")], check=True)
    subprocess.run(["python3", str(ROOT / "scripts/build_core_pack.py")], check=True)
    manifest = {}
    for name in ["japanese.gjp", "mandarin.bin"]:
        data = (DEST / name).read_bytes()
        manifest[name] = {"size": len(data), "sha256": hashlib.sha256(data).hexdigest(), "url": f"https://github.com/nyxiereal/glyphmind/releases/download/dict-v1/{name}"}
    manifest["core.gmd"] = json.loads((ROOT / "data/core-pack.json").read_text())
    print(json.dumps(manifest, indent=2))
    (DEST / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    committed = ROOT / "data/packs.json"
    if committed.exists():
        assert json.loads(committed.read_text()) == manifest, "Pack output changed; review before updating pins"

if __name__ == "__main__":
    main()
