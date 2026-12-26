"""Pictures of the BUILT staff and clips (read back from the pack's own files), to hold next to the approved videos.
look.py <pack.mcpack or folder> <out.png> <third|first> <clip:tick> ..."""
import json
import sys
import zipfile

import numpy as np

import kclips as C
import view as V
from core import rot

X = C.X
PB = X.PB                                                      # her bones and pivots


def load(path):
    if str(path).endswith('.pickle'):
        import pickle
        return pickle.load(open(path, 'rb'))
    z = zipfile.ZipFile(path)
    return {n: z.read(n) for n in z.namelist() if not n.endswith('/')}


def body_world(pk, clip, t, pitch=0.):
    """{bone: (R, T)}: the player as the game poses her from our file ("- this" cancels the game's own pose)."""
    a = pk.anim['animation.hel_weapons.tp.kyuti_' + clip]
    L = a['animation_length']
    s = t / 20 % L if a['loop'] is True else min(t / 20, L)
    env = {'v': {'is_first_person': 0}, 'q': {'target_x_rotation': pitch}, 'c': {}, 't': {}, 'this': 0.}
    W = {}
    for b, (par, pv) in PB.items():
        c, pv = a['bones'].get(b, {}), np.array(pv, float)
        r = V.channel(c['rotation'], s, env) if 'rotation' in c else np.zeros(3)
        p = V.channel(c['position'], s, env) if 'position' in c else np.zeros(3)
        R = rot(np.array(r) * [-1, -1, 1])
        T = pv + np.array(p) * [-1, 1, 1] - R @ pv
        if par:
            q, u = W[par]
            R, T = q @ R, q @ T + u
        W[b] = (R, T)
    return W


def person(W):
    m = X.G('body')
    g = m.geo({b: W[b] for b in m.bn}, X.Tex())
    return film_faces(g, m)


def film_faces(g, m):
    q, n, uv = np.array(g[0], float), np.array(g[1], float), np.array(g[2], float)
    im = m.tex[0]
    h, w = im.shape[:2]
    u = np.stack([uv[:, 0, 0] / w, uv[:, 0, 1] / h, (uv[:, 1, 0] - uv[:, 0, 0]) / w, (uv[:, 2, 1] - uv[:, 0, 1]) / h], 1)
    return [(q, n, u, im, False)]


def owner(clip, t0, now):
    """What the staff reads of her: the clip that runs since t0 (seconds of her life)."""
    return {'v': {'fp_melee_spear_use_attachable_rotation_z': C.LINK + C.ID[clip] if clip else 0, 'fp_melee_spear_attack_attachable_rotation_z': t0},
            'q': {'life_time': now, 'mark_variant': 0}}


def staff(pk, first, seq, now, env=None, dt=.05):
    """The held staff's faces at `now`, after playing seq = [(clip, start)] step by step like the game does."""
    d, env = pk.att['hel_weapons:kyuti_staff'], env or {'v': {'is_enchanted': 0}, 'c': {}}
    out, s = None, max(0., now - 1.)
    while True:
        s = min(s, now)
        cur = [c for c in seq if c[1] <= s + 1e-6]
        env['c'] = {'is_first_person': 1 if first else 0, 'item_slot': 'main_hand', 'owning_entity': owner(*(cur[-1] if cur else (None, 0)), s)}
        env['q'] = {'delta_time': dt}
        out = V.draw_list(pk, d, env, s)
        env['ready'] = 1
        if s >= now:
            return out
        s += dt


def third(pk, clip, t, w=420, h=420, yaw=30., pitch=0.):
    now = 5 + t / 20
    f = staff(pk, False, [(clip, 5.)], now)
    W = body_world(pk, clip, t, pitch)
    R, T = W['rightItem']
    y = np.radians(yaw)
    at = np.array([0, 19., 0])
    cam = at + [np.sin(y) * 62, 14, -np.cos(y) * 62]
    s = V.Shot.look(cam, at, 50, w=w, h=h)
    # item point (0, 24, 0) sits on rightItem's pivot
    s.draw(person(W)).draw(f, (R, R @ (C.HAND - C.P0) + T, 1.))
    return s.image()


def first(pk, clip, t, w=640, h=360):
    f = staff(pk, True, [(clip, 5.)], 5 + t / 20)
    # her own view (as measured with the scythe): the file's +x is right, +y up, +z into the screen, the eye at (0, 27.4, .7);
    # the viewer keeps x mirrored, so both x and z turn round here
    from kfxlook import Shot
    s = Shot([0, 25.9, 0], 0, 0, 70, w=w, h=h)
    g = [((q - C.EYE) * [-1, 1, -1], n * [-1, 1, -1], u, tx, b, *r) for q, n, u, tx, b, *r in f]
    s.cam = np.zeros(3)
    own = [x for x in g if 'kyuti_own' in x[5]]
    s.draw([x for x in g if 'kyuti_own' not in x[5]], over=True)
    s.fx(pk, own)
    return s.image()


def sheet(ims, cols):
    from PIL import Image
    w, h = ims[0].size
    o = Image.new('RGB', (w * cols, h * -(-len(ims) // cols)))
    for i, m in enumerate(ims):
        o.paste(m, (i % cols * w, i // cols * h))
    return o


if __name__ == '__main__':
    pk = V.Pack(load(sys.argv[1]))
    f = third if sys.argv[3] == 'third' else first
    sheet([f(pk, c.split(':')[0], float(c.split(':')[1])) for c in sys.argv[4:]], 4).save(sys.argv[2])
