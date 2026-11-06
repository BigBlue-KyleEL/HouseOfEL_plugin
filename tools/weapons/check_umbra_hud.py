"""Checks the Bedrock Umbra bar (build/weapons-packs/HEL-Weapons.mcpack, ui/hel_weapons/umbra.json) against every
Umbra value, without Bedrock: each shard's visibility condition is evaluated the way Bedrock's JSON UI does it
('%.Ns' * text = first N characters, only single-digit N; text - piece = text with EVERY copy of piece removed),
for codes made like HEL-Weapons' UmbraCode.encode. Run after port_spike_packs.py:  python tools/weapons/check_umbra_hud.py
"""
import json
import re
import sys
import zipfile
from pathlib import Path

PACK = Path(__file__).resolve().parents[2] / "build" / "weapons-packs" / "HEL-Weapons.mcpack"


class S(str):
    def __sub__(a, b):
        return S(str(a).replace(str(b), ""))


class SL:
    def __init__(self, n):
        self.n = n

    def __mul__(self, x):
        return S(str(x)[:self.n])


def evaluate(expr, code):
    py = re.sub(r"'%\.(\d)s' \* ", r"SL(\1) * ", expr.replace("#code", "CODE")).replace("= '", " == '")
    return eval(py, {}, {"CODE": S(code), "SL": SL})


def encode(value, eclipse, maxv=100):   # mirrors UmbraCode.encode
    s, per = "v", maxv / 10
    for i in range(10):
        if i == 8:
            s += "z"
        inn = value - i * per
        s += "f" if inn >= per - 1e-6 else "h" if inn >= per / 2 - 1e-6 else "e"
    return s + ("e" if eclipse else "n")


def main():
    ui = json.loads(zipfile.ZipFile(PACK).read("ui/hel_weapons/umbra.json"))
    lengths = {int(n) for n in re.findall(r"%\.(\d+)s", json.dumps(ui))}
    if max(lengths) > 9:
        sys.exit(f"slice lengths above 9 used: {sorted(lengths)} (Bedrock only handles single digits)")
    def walk(controls):
        for c in controls:
            name, ctl = list(c.items())[0]
            yield name, ctl
            yield from walk(ctl.get("controls", []))
    everything = list(walk(ui["bar"]["controls"]))
    shards = [(n, c) for n, c in everything if n.startswith("shard_")]
    panel = dict(everything)["shards"]
    vis = panel["bindings"][0]["source_property_name"]
    for kept, want in (("helumbra:x", False), ("", False), ("helumbra:" + encode(50, False), True)):
        got = eval(vis.replace("#preserved_text", repr(kept)).replace(" = ", " == "))
        if got != want:
            sys.exit(f"shard panel visibility wrong for kept={kept!r}: {got}")
    bad = 0
    for value in [x / 2 for x in range(201)]:
        for ecl in (False, True):
            code = encode(value, ecl)
            want = {k: ("en" if ch == "e" else ch + code[12]) for k, ch in enumerate(code[1:9] + code[10:12])}
            got = {}
            for name, ctl in shards:
                if evaluate(ctl["bindings"][1]["source_property_name"], code):
                    got.setdefault(int(name.split("_")[1]), []).append(name.split("_")[2])
            for k in range(10):
                if got.get(k, []) != [want[k]]:
                    bad += 1
                    print("wrong:", value, ecl, code, "shard", k, got.get(k), "want", want[k])
    if any(evaluate(ctl["bindings"][1]["source_property_name"], "x") for _, ctl in shards):
        bad += 1
        print("wrong: the hidden code shows a shard")
    print("Umbra HUD check:", "OK (402 codes)" if not bad else f"{bad} problem(s)")
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
