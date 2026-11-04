"""Build the House of EL Java client modpack (.mrpack) from modpack.lock.json + the House of EL client mod jar.

The Modrinth App installs the pack: Fabric loader + every mod in the lock file downloaded from Modrinth (exact
version, sha1 + sha512 checked by the app), plus the House of EL client mod itself from the pack's overrides/mods.
Better Combat is All Rights Reserved: it is only REFERENCED (a Modrinth download), never included.

  python tools/weapons/build_mrpack.py [--client-jar fabric/build/libs/HEL-GUI-0.2.0.jar] [--version 0.2.0]
Writes build/modpack/House-of-EL-<version>.mrpack. Building only; this does not send it anywhere.
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
FIXED_TIME = (2026, 11, 4, 0, 0, 0)


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--lock", type=Path, default=Path(__file__).with_name("modpack.lock.json"))
    ap.add_argument("--client-jar", type=Path, default=ROOT / "fabric" / "build" / "libs" / "HEL-GUI-0.2.0.jar")
    ap.add_argument("--version", default="0.2.0")
    ap.add_argument("--out", type=Path, default=ROOT / "build" / "modpack")
    a = ap.parse_args(argv)

    lock = json.loads(a.lock.read_text(encoding="utf-8"))
    client = a.client_jar.read_bytes()
    with zipfile.ZipFile(io.BytesIO(client)) as z:
        meta = json.loads(z.read("fabric.mod.json"))
    if any("bettercombat" in m["file"].lower() and "url" not in m for m in lock["mods"]):
        raise SystemExit("Better Combat must be a download reference")

    index = {
        "formatVersion": 1, "game": "minecraft", "versionId": a.version, "name": lock["name"],
        "summary": "House of EL Java client pack: the House of EL mod, Player Animation Library, Entity Player Compat, "
                   "Better Combat and their requirements.",
        "files": [{"path": f"mods/{m['file']}", "hashes": {"sha1": m["sha1"], "sha512": m["sha512"]},
                   "env": {"client": "required", "server": "unsupported"}, "downloads": [m["url"]],
                   "fileSize": m["size"]} for m in lock["mods"]],
        "dependencies": {"minecraft": lock["minecraft"], "fabric-loader": lock["fabric-loader"]},
    }
    client_name = f"HoEL-Client-{meta['version']}.jar"
    a.out.mkdir(parents=True, exist_ok=True)
    out = a.out / f"House-of-EL-{a.version}.mrpack"
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
        for name, data in (("modrinth.index.json", json.dumps(index, indent=1).encode()),
                           (f"overrides/mods/{client_name}", client)):
            info = zipfile.ZipInfo(name, FIXED_TIME)
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, data)
    out.write_bytes(buf.getvalue())
    print(f"{out} sha1 {hashlib.sha1(buf.getvalue()).hexdigest()} ({len(index['files'])} Modrinth mods + {client_name})")


if __name__ == "__main__":
    main()
