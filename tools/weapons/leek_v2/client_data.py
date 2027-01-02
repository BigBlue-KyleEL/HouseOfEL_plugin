"""ducky's leek V2 for the Java client mod: his body clips for Player Animation Library, and the leek, its hologram and Quaver as
models with one place per bone and tick (an item model has no moving bones). Usage: client_data.py <client mod folder>

assets/houseofel/player_animations/ducky_leek.json   the body ("ducky_<clip>", "_up" = his legs and hips are the game's)
assets/houseofel/leek_v2/leek.bin                    models and tracks (read by weapons/LeekArt.java)
assets/houseofel/textures/leek_v2/*.png              their textures"""
import json
import struct
import sys
from pathlib import Path

import numpy as np

from clips import BIG, FS, SC, TURNED, inv, level, mul, outside, own  # first: it sets the paths of the film's scripts
import art
import pose
import spell

S = np.diag([-1., -1., 1.])                          # model space: x and y the other way round
NECK = np.array([0, 24., 0])
PARTS = {'body': ('torso', (0, 24., 0), (0, 0, 0)), 'head': ('head', (0, 24., 0), (0, 0, 0)),
         'rightArm': ('right_arm', (5., 22, 0), (-5, 2, 0)), 'leftArm': ('left_arm', (-5., 22, 0), (5, 2, 0)),
         'rightLeg': ('right_leg', (1.9, 12, 0), (-1.9, 12, 0)), 'leftLeg': ('left_leg', (-1.9, 12, 0), (1.9, 12, 0))}
# clips he can walk through: they also come without legs and lift. Standing still while he sneaks or rides uses the ready ones
UP = ('leek_ready', 'aura_ready', 'to_aura', 'to_leek', 'note_tap_a', 'note_tap_b', 'note_solo_in', 'note_solo', 'note_solo_out',
      'chop_swing', 'return_39', 'pearl_throw', 'pearl_land', 'encore', 'slash_throw', 'guard_in', 'guard', 'guard_hit', 'guard_down')
FACES = ('north', 'south', 'east', 'west', 'up', 'down')


def smooth(k):
    """Angles without jumps of a whole turn, and without the other way of writing the same turn in between."""
    out = [np.asarray(k[0], float)]
    for v in k[1:]:
        best = None
        for w in (np.asarray(v, float), np.array([v[0] + np.pi, np.pi - v[1], v[2] + np.pi])):
            w = out[-1] + (w - out[-1] + np.pi) % (2 * np.pi) - np.pi
            if best is None or np.abs(w - out[-1]).sum() < np.abs(best - out[-1]).sum():
                best = w
        out.append(best)
    return np.array(out)


def body_rows(c, up):
    """{part: ([place], [angles])} per tick, as the library wants them."""
    rows = {n: ([], []) for k, (n, _, _) in PARTS.items() if not up or 'Leg' not in k}
    for W in c.body:
        if up:
            w = inv(level(W) if c.name in TURNED else W['waist'])
            W = {b: mul(w, v) for b, v in W.items()}
        for b, (n, pv, at) in PARTS.items():
            if n in rows:
                R, T = W[b]
                p = S @ (R @ np.array(pv) + T - NECK) - at
                rows[n][0].append([p[0], -p[1], p[2]])
                rows[n][1].append(np.radians(SC.euler(S @ R @ S)))
    return {n: (np.array(p), np.degrees(smooth(r))) for n, (p, r) in rows.items()}


def body_clip(c, up):
    bones = {}
    for n, (p, r) in body_rows(c, up).items():
        key = lambda v, d: {f'{i / 20:.3f}': [round(float(x) + 0., d) for x in q] for i, q in enumerate(v)}
        bones[n] = {'rotation': key(r, 2), 'position': key(p, 3)}
        for ch, v in list(bones[n].items()):                      # nothing moves: one key
            if len({tuple(q) for q in v.values()}) == 1:
                bones[n][ch] = {'0.000': next(iter(v.values()))}
    # held at its end, so that the next clip blends in from there and not from arms that hang down
    return {'loop': True if c.loop else 'hold_on_last_frame', 'animation_length': round(c.n / 20, 3), 'bones': bones}


def layer_clip(c, rest):
    """A hit in the Chop's stance, to be added to it (LeekV2.Added): the difference to the stance at tick 20, where the clip was made."""
    class Two:
        body = [rest, *c.body]
    bones = {}
    for n, (p, r) in body_rows(Two, False).items():
        w = np.clip((c.n - np.arange(c.n + 1)) / 3, 0, 1)[:, None]
        key = lambda v, d: {f'{i / 20:.3f}': [round(float(x) + 0., d) for x in q] for i, q in enumerate(v)}
        bones[n] = {'rotation': key((r[1:] - r[0]) * w, 2), 'position': key((p[1:] - p[0]) * w, 3)}
    return {'loop': False, 'animation_length': round(c.n / 20, 3), 'bones': bones}


def quat(R):
    m = R / np.cbrt(max(np.linalg.det(R), 1e-9))
    K = np.array([[m[0, 0] - m[1, 1] - m[2, 2], 0, 0, 0], [m[0, 1] + m[1, 0], m[1, 1] - m[0, 0] - m[2, 2], 0, 0],
                  [m[0, 2] + m[2, 0], m[1, 2] + m[2, 1], m[2, 2] - m[0, 0] - m[1, 1], 0],
                  [m[2, 1] - m[1, 2], m[0, 2] - m[2, 0], m[1, 0] - m[0, 1], m[0, 0] + m[1, 1] + m[2, 2]]]) / 3
    w, v = np.linalg.eigh(K)
    return v[:, np.argmax(w)]


class Out:
    def __init__(self):
        self.b = bytearray()

    def u8(self, v):
        self.b += struct.pack('>B', int(v))

    def u16(self, v):
        self.b += struct.pack('>H', int(v))

    def f(self, *v):
        self.b += struct.pack(f'>{len(v)}f', *map(float, v))

    def text(self, s):
        e = s.encode()
        self.u16(len(e))
        self.b += e

    def shorts(self, a):
        a = np.round(np.asarray(a, float)).astype(int)
        assert np.abs(a).max(initial=0) < 32768, a
        self.b += a.astype('>i2').tobytes()

    def track(self, M):
        """One bone: a turn and a place per tick (one of each when it never moves)."""
        q = np.array([quat(R) for R, _ in M])
        for i in range(1, len(q)):
            if q[i] @ q[i - 1] < 0:
                q[i] = -q[i]
        p = np.array([t for _, t in M])
        q, p = np.round(q * 32767), np.round(p * 128)
        for v in (q, p):
            still = np.abs(v - v[0]).max() < 1
            self.u8(1 if still else 0)
            self.shorts(v[:1] if still else v)


def model(o, name, tex):
    """The quads of one model, by bone. Corner order: top left, top right, bottom left, bottom right, as seen from outside."""
    m = art.get(name)
    h, w = m.tex[0].shape[:2]
    o.text(name)
    o.text(tex)
    o.u8(len(m.bn))
    for b in m.bn:
        o.text(b)
        o.f(*m.bones[b][1])
    o.u16(len(m.Q))
    for q, n, u, b in zip(m.Q, m.N, m.U, m.B):
        o.u8(b)
        o.f(*n)
        for c, t in zip(q, u):
            o.f(*c, t[0] / w, t[1] / h)
    return m


BOLTS = 10


def bolts(o):
    """Film 1's crackle: ten pairs of thin jagged lines along the leek, a part each ("z<which>_<0 or 1>"); as in held.py."""
    o.text('bolts')
    o.text('bolt')
    names = [f'z{k}_{i}' for k in range(BOLTS) for i in range(2)]
    o.u8(len(names))
    for n in names:
        o.text(n)
        o.f(0, 0, 0)
    quads = []
    for b in range(len(names)):
        r = np.random.default_rng((41, b // 2, b % 2))
        a, y = r.uniform(0, 6.28), r.uniform(0, 26)
        p = np.array([np.cos(a) * 2.6, y, np.sin(a) * 2.6])
        q = (p + [r.uniform(-3, 3), r.uniform(5, 9), r.uniform(-3, 3)]) * 1.15
        P = (p + (q - p) * np.linspace(0, 1, 4)[:, None] + np.r_[[np.zeros(3)], r.uniform(-1, 1, (2, 3)), [np.zeros(3)]]) * art.LS
        for j, (u, v) in enumerate(zip(P[:-1], P[1:])):
            d, w, x = (v - u) / np.linalg.norm(v - u), (.42 if j < 2 else .3) / 2, .25 if j < 2 else .75
            e = np.cross(d, [1., 0, 0] if abs(d[0]) < .8 else [0, 0, 1.])
            e /= np.linalg.norm(e)
            for s in (e, np.cross(d, e)):                          # two crossing planes, each seen from both sides
                for t in (s, -s):
                    n = np.cross(t, d)
                    quads.append((b, n, [v - t * w, v + t * w, u - t * w, u + t * w], x))
    o.u16(len(quads))
    for b, n, c, x in quads:
        o.u8(b)
        o.f(*n)
        for q in c:
            o.f(*q, x, .5)


def clip(o, c):
    o.text(c.name)
    o.u8(c.view == 'fp')
    o.u8(c.form == 'aura')
    o.u8(c.loop)
    o.u16(c.n)
    lb = art.get(c.form).bn
    qb = art.get('angel' if c.form == 'aura' else 'quaver').bn
    for b in lb:
        o.track([x[b] for x in c.leek])
    at = [c.quav[t] if c.on[t] in ('head', 'eye') else c.quaver_at_base(t) if c.on[t] else c.quav[max(t - 1, 0)] for t in range(c.n + 1)]
    for t, on in enumerate(c.on):
        o.u8({None: 0, 'head': 1, 'root': 2, 'eye': 3}[on])
    o.shorts([s * 1000 for s in c.size])
    for b in qb:
        o.track([x[b] for x in at])


def holo_texture():
    """The leek's texture, 35 % of it and 65 % light; how see-through it is comes from the vertex and the pattern."""
    im = art.get('aura').tex[0].copy()
    im[..., :3] = (im[..., :3] * .35 + np.array(pose.HI) * .65).astype(np.uint8)
    return im


def main(root):
    base = Path(root) / 'fabric/src/client/resources/assets/houseofel'
    clips = {}
    for c in outside().values():
        clips[f'ducky_{c.name}'] = layer_clip(c, outside()['chop_stance'].body[20]) if c.name.startswith('chop_hurt') else body_clip(c, False)
        if c.name in UP:
            assert c.name + '_up' not in outside(), c.name
            clips[f'ducky_{c.name}_up'] = body_clip(c, True)
    spell.files(clips, 'ducky_', True)
    f = base / 'player_animations/ducky_leek.json'
    f.write_text(json.dumps({'format_version': '1.8.0', 'animations': clips}, separators=(',', ':')), encoding='utf-8', newline='\n')
    print(len(clips), 'body clips', f.stat().st_size // 1024, 'KB')
    o = Out()
    o.u8(1)                                                    # version of this file
    o.f(FS, BIG)
    names = (('leek', 'leek'), ('aura', 'aura'), ('quaver', 'quaver'), ('angel', 'angel'))
    o.u8(len(names) + 1)
    t = base / 'textures/leek_v2'
    t.mkdir(parents=True, exist_ok=True)
    for n, x in names:
        m = model(o, n, x)
        (t / f'{x}.png').write_bytes(SC.png(m.tex[0]))
    bolts(o)
    (t / 'bolt.png').write_bytes(SC.png(np.repeat(np.array([[[250, 255, 254, 255], [134, 238, 226, 255]]], np.uint8), 8, 1).repeat(4, 0)))
    (t / 'white.png').write_bytes(SC.png(np.full((4, 4, 4), 255, np.uint8)))
    (t / 'holo.png').write_bytes(SC.png(holo_texture()))
    all_ = [*outside().values(), *own().values()]
    o.u8(len(all_))
    for c in all_:
        clip(o, c)
    f = base / 'leek_v2/leek.bin'
    f.parent.mkdir(exist_ok=True)
    f.write_bytes(bytes(o.b))
    import zlib
    print(len(all_), 'tracks', len(o.b) // 1024, 'KB, zipped', len(zlib.compress(bytes(o.b))) // 1024, 'KB')


if __name__ == '__main__':
    main(sys.argv[1])
