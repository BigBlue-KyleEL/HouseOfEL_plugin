"""assets/houseofel/base_movement.bin out of Kyle's approved movement tables (MC 3D Assets/Player Base Movement).
Run again when one of the three json files changes:  python build.py "<that folder>"
Format: HBM1, count, then per array: name (UTF), rank, dims, big-endian floats. Read by BaseTables.java."""
import json, struct, sys, os
import numpy as np
D = sys.argv[1] + "/"
A, B, L = (json.load(open(D + f, encoding="utf-8")) for f in ("base-movement-tables.json", "base-movement-tables-2.json", "weapon-legs.json"))
# clips his leg file does not have, made with his knees.py (0.5.1); his own always win
for w, cs in json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "weapon-legs-more.json"), encoding="utf-8"))["clips"].items():
    for n, c in cs.items(): L["clips"][w].setdefault(n, c)
out = {}
def put(n, x): out[n] = np.asarray(x, dtype=">f4")
for n, t in A["tables"].items():
    put(n, t["free"]); put(n + "/hold", t["hold_right_arm"])
T = B["tables"]
# Three movements turn too fast for the exported rows (up to 1.5 degrees off in between), so they come 8 times finer out of
# the same functions in source.zip. Every 8th row has to be the exported one.
sys.path.insert(0, D + "source.zip")
import curves; curves.install()
import poses2 as Z
from kin import vec
FINE = 8
def wrap(t):
    for i in range(6):
        c = slice(i * 7 + 3, i * 7 + 6)
        for k in range(1, len(t)): t[k, c] = t[k - 1, c] + (t[k, c] - t[k - 1, c] + 180) % 360 - 180
    return t
for n, f, rows in (("sneak_walk", Z.sneak, 48), ("tread", lambda x: Z.tread(x * 30), 30), ("swim", Z.swim, 52)):
    t = np.array([vec(f(i / rows / FINE)) for i in range(rows * FINE)]); d = np.abs(t[::FINE] - np.array(T[n]))
    d[:, [i for i in range(42) if i % 7 in (3, 4, 5)]] %= 360
    assert np.minimum(d, 360 - d).max() < .002, (n, d.max())
    put(n, wrap(t))
for n in ("sneak_idle", "sit", "eat_arm", "bite"): put(n, T[n])        # the ladder, the animals, the boat and the bow are functions in Body.java
for n, v in T["finish"].items(): put("finish/" + n, v)
for n, v in T["gulp"].items(): put("gulp/" + n, v)
put("burp_chance", [T["burp_chance"]])
put("heavy_walk", L["heavy_walk"])
for w, cs in L["clips"].items():
    for n, c in cs.items():
        assert len(c["right_leg"]) == c["ticks"] + 1, n
        put(f"legs/{w}/{n}", np.hstack([c["right_leg"], c["left_leg"]]))
STRIDE = {"walk": 0, "sprint": 1, "heavy_walk": 2}
for w, gs in L["gaits"].items():
    for n, g in gs.items(): put(f"gait/{w}/{n}", [STRIDE[g["stride"]], g["strides"], g["step"], g["ticks"], g["sink"]])
F = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../fabric/src/client/resources/assets/houseofel/base_movement.bin")
with open(F, "wb") as f:
    f.write(b"HBM1" + struct.pack(">H", len(out)))
    for n, a in out.items():
        b = n.encode(); f.write(struct.pack(">H", len(b)) + b + struct.pack(">B", a.ndim) + struct.pack(f">{a.ndim}H", *a.shape) + a.tobytes())
print(len(out), "arrays", os.path.getsize(F) // 1024, "KB")
