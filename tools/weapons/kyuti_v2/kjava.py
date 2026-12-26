"""KyutiCorgi's Wind Staff V2 on Java, and its picture in the inventory (both games).
  hel_weapons:kyuti_staff        what she holds: the whole staff in one piece, standing as in "ready"; in her own view the mirrored one
                                 (the wing stays on the outside of the screen). All that a player without our mod needs.
  hel_weapons:kyuti_staff_parts  the same staff in 29 pieces; the client mod (0.5.2) shows this and moves every piece (WindAnim)
  hel_weapons:kyuti_staff_own    the mirrored pieces, for her own view
The staff is 80 units tall, an item model may be 48: everything is written at half its size and doubled where it is shown.
  python -B kjava.py [the mod's assets folder]  ->  kyuti_clips.bin: every joint per tick, as Narashi's (narashi_v2/java_clips.py)."""
import functools
import json
import math
import struct
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image

import kclips as C
import core as S
import view as V
from kstaff import SOFT

X = C.X
A = 'assets/hel_weapons/'
TEX = 'hel_weapons:item/kyuti/staff_v2'
MOD = C.HERE.parents[3] / 'Plugin-Source-Fabric-Kyuti-V2/fabric/src/client/resources/assets/houseofel'
HIP, NECK = np.array([0, 12., 0]), np.array([0, 24., 0])
RARM, LARM, RLEG, LLEG = np.array([5., 22, 0]), np.array([-5., 22, 0]), np.array([1.9, 12, 0]), np.array([-1.9, 12, 0])
# the moving pieces, in the order of the item; the wheel last (it has no turn in the file, only its speed). All else is "staff".
MOVES = ['wing', 'wing2', *[f'feather{i}' for i in range(5)], *[f'twin{i}' for i in range(5)],
         *[f'tail{k}_{i}' for k, n in enumerate((6, 5, 4)) for i in range(n)]]
PARTS = [*MOVES, 'wheel']
MIR = np.diag([-1., 1, 1])


def quat(R):
    t = np.trace(R)
    c = [R[0, 0], R[1, 1], R[2, 2], t]
    k = int(np.argmax(c))
    q = np.zeros(4)
    if k == 3:
        q[:] = [R[2, 1] - R[1, 2], R[0, 2] - R[2, 0], R[1, 0] - R[0, 1], 1 + t]
    else:
        i, j, m = k, (k + 1) % 3, (k + 2) % 3
        q[i], q[j], q[m], q[3] = 1 + R[i, i] - R[j, j] - R[m, m], R[j, i] + R[i, j], R[m, i] + R[i, m], R[m, j] - R[j, m]
    return q / np.linalg.norm(q)


def chain(local, only=None):
    """{bone: (turn, shift)} in its parent -> in her space. only: these bones move, the others stay as they are made."""
    W = {}
    for b, (p, o) in X.PB.items():
        R, T = local[b] if only is None or b in only else (np.eye(3), np.zeros(3))
        o = np.array(o, float)
        Q, u = W[p] if p else (np.eye(3), np.zeros(3))
        W[b] = (Q @ R, Q @ (o + T - R @ o) + u)
    return W


@functools.lru_cache(None)
def model(K):
    return X.D(C.STAFF, K=K)


UPPER = ('body', 'head', 'rightArm', 'leftArm', 'rightItem')


def own(n, t):
    """Her view: (turn, place of the grip) from the eye, x right, y up, z behind her; the model is the mirrored one."""
    H = C.solved(n)[1]
    R, p, L = X.fpat(H, t if t < C.ticks(n) or not C.LOOP[n] else 0)
    return R @ MIR / C.FS, p


def pose(n, t, local, parts, ownparts):
    """One tick -> the numbers of the file: turns, then places."""
    W, U = chain(local), chain(local, UPPER)
    B, r, Q = W['body'][0], W['rightArm'][0], W['rightItem'][0]
    at = lambda w, p: w[0] @ p + w[1]
    turns = [B, B.T @ W['head'][0], B.T @ r, B.T @ W['leftArm'][0], W['rightLeg'][0], W['leftLeg'][0], r.T @ Q, U['body'][0]]
    places = [at(W['body'], HIP), at(W['rightLeg'], RLEG), at(W['leftLeg'], LLEG), r.T @ (at(W['rightItem'], C.HAND) - at(W['rightArm'], RARM)),
              at(U['body'], HIP)]
    for rows, K in ((parts, (1, 1, 1)), (ownparts, (-1, 1, 1))):
        i = model(K).inner(rows)
        turns += [i[p][0] for p in MOVES]
        places.append(i['wing2'][1])
    R, p = own(n, t)
    turns.append(R)
    places.append(p)
    return np.concatenate([np.concatenate([quat(R) for R in turns]), np.concatenate(places)])


def rows(n):
    b, p, f, fp = C.frames(n)
    return n, np.array([pose(n, t, *r) for t, r in enumerate(zip(b, p, fp))])


def write(path):
    """@return its size, and the rows"""
    with ProcessPoolExecutor(6) as ex:
        data = dict(ex.map(rows, C.NAMES))
    b = bytearray(b'WSC1') + struct.pack('>HfB', len(C.NAMES), C.FS, len(PARTS))
    for bone in PARTS:                                        # what each part hangs on, and where it turns
        p, o = C.STAFF.bones[bone]
        b += struct.pack('>b3f', PARTS.index(p) if p in PARTS else -1, *o)
    nq = 4 * (8 + 2 * len(MOVES) + 1)
    for n in C.NAMES:
        D = data[n]
        name = n.encode()
        b += struct.pack('>B', len(name)) + name + struct.pack('>HBf', len(D) - 1, C.LOOP[n], SOFT[n])
        q, p = np.round(D[:, :nq] * 32767), np.round(D[:, nq:] * 256)
        a = C.spin(n, 't')
        v = np.round(np.gradient(a) * 64)[:, None]             # degrees the wheel turns, a tick
        assert np.abs(p).max() < 32768 and np.abs(v).max() < 32768, n
        b += np.concatenate([q, p, v], 1).astype('>i2').tobytes()
    Path(path).write_bytes(bytes(b))
    return len(b), data


# ---------------------------------------------------------------- the item

def faces(mirrored):
    """{bone: its faces}, as the finished Bedrock file has them (unturned, the grip at 0,0,0)"""
    d = model((-1, 1, 1) if mirrored else (1, 1, 1))
    im = C.STAFF.tex[0]
    g = json.loads(S.dumps(X.geo_json('geometry.x', [d], im.shape[1], im.shape[0])))
    return d, V.Pack({'models/entity/x.geo.json': S.dumps(g)}).geo['geometry.x']


def stand(d, row, wheel=0.):
    """Every bone where the pose has it: {bone: (R, T)}"""
    i, W = d.inner(row), {}
    c, s = math.cos(math.radians(wheel)), math.sin(math.radians(wheel))
    for b, (p, o) in d.bones.items():
        R, m = i[b]
        if b == 'wheel':
            R = np.array([[c, -s, 0], [s, c, 0], [0, 0, 1.]])
        T = o + m - R @ o
        if p:
            Q, u = W[p]
            R, T = Q @ R, Q @ T + u
        W[b] = (R, T)
    return W


def elements(fs):
    import kjballs
    els = kjballs.elements(fs, scale=2, mid=(0, 16, 0), glass=False)   # half size, the grip at 8, 0, 8
    for e in els:
        del e['shade_direction_override'], e['light_emission']         # lit like any item
        assert min(e['from'] + e['to']) >= -16 and max(e['from'] + e['to']) <= 32, e
    return els


def moved(f, W):
    R, T = W
    q, n, uv, pv, r0, par, boxes = f
    return q @ R.T + T, n @ R.T, uv, None, True, None, [(c @ R.T + T, k) for c, k in boxes]


def display(w):
    """How the one-piece staff is held. Third person: upright in the fist, a little forward. First person: the resting picture of
    her clip, brought near the hand (that looks the same from the eye)."""
    sys.path.append(str(C.HERE.parent))
    from make_anchor3d import _hold
    r3 = lambda v: [round(float(x), 3) for x in v]
    R, p = own('ready', 0)
    k = .72 * 16 / -p[2]
    at = p * k - np.array([.56, -.52, -.72]) * 16              # the game's own place of a held item
    turn = lambda m: np.degrees([math.atan2(-m[1, 2], m[2, 2]), math.asin(np.clip(m[0, 2], -1, 1)), math.atan2(-m[0, 1], m[0, 0])])   # Rx Ry Rz
    sc = 2 * C.FS * k
    first = {'rotation': r3(turn(R)), 'translation': r3(at + R @ np.array([0, 8., 0]) * sc), 'scale': r3([sc] * 3)}
    d = {'thirdperson_righthand': _hold(-8, 100, 2., out=.4, turn=90), 'firstperson_righthand': first,
         'ground': {'rotation': [0, 0, 0], 'translation': [0, 5, 0], 'scale': [.9] * 3},
         'fixed': {'rotation': [0, 180, 0], 'translation': [0, -2, 0], 'scale': [.9] * 3},
         'head': {'rotation': [0, 0, 0], 'translation': [0, 10, 0], 'scale': [1.1] * 3}}
    for h in ('thirdperson', 'firstperson'):
        d[f'{h}_lefthand'] = dict(d[f'{h}_righthand'])
    return d


def icon(size=64, lean=-45., cut=(-14., 15.), fine=4):
    """The staff leaning across the slot, wing and wheel large: a stretch of plain handle is left out. Hard pixels."""
    d, geo = faces(False)
    W = stand(d, C.frames('ready')[1][0], -20.)
    c, s = math.cos(math.radians(lean)), math.sin(math.radians(lean))
    tex, P, Z, T = C.STAFF.tex[0], [], [], []
    H, w = tex.shape[:2]
    for b, f in geo.items():
        q, n, uv = moved(f, W[b])[:3]
        for Q, N, (u, v, du, dv) in zip(q, n, uv):
            if N[2] > -1e-3:                                   # one looks at her from the front
                continue
            m = int(np.ceil(max(np.linalg.norm(Q[1] - Q[0]), np.linalg.norm(Q[2] - Q[0])) * 1.6 * fine)) + 2
            a, e = (x.ravel() for x in np.meshgrid((np.arange(m) + .5) / m, (np.arange(m) + .5) / m))
            p = Q[0] + a[:, None] * (Q[1] - Q[0]) + e[:, None] * (Q[2] - Q[0])
            P.append(p)
            T.append(tex[np.clip(((v + e * dv) * H).astype(int), 0, H - 1), np.clip(((u + a * du) * w).astype(int), 0, w - 1)])
    P, T = np.concatenate(P), np.concatenate(T)
    ok = (T[:, 3] > 0) & ((P[:, 1] < cut[0]) | (P[:, 1] > cut[1]))
    P, T = P[ok], T[ok]
    y = np.where(P[:, 1] > cut[1], P[:, 1] - (cut[1] - cut[0]), P[:, 1])
    x = -P[:, 0]                                               # her right is on the left
    x, y = c * x - s * y, s * x + c * y
    lo, hi = np.array([x.min(), y.min()]), np.array([x.max(), y.max()])
    k = (size - .01) / (hi - lo).max()
    mid = (lo + hi) / 2
    i, j = np.floor((x - mid[0]) * k + size / 2).astype(int), np.floor(size / 2 - (y - mid[1]) * k).astype(int)
    out = np.zeros((size, size, 4), np.uint8)
    o = np.argsort(-P[:, 2], kind='stable')                    # what is nearest comes last
    out[np.clip(j[o], 0, size - 1), np.clip(i[o], 0, size - 1)] = T[o]
    return Image.fromarray(out)


def build(bedrock, java):
    """@return faces of the whole staff"""
    ref = lambda m: {'type': 'minecraft:model', 'model': m}
    java[f'{A}textures/item/kyuti/staff_v2.png'] = bedrock['textures/entity/hel_weapons/kyuti/staff_v2.png']
    pic = S.png(np.array(icon()))
    bedrock['textures/items/hel_weapons/kyuti/staff.png'] = pic
    java[f'{A}textures/item/kyuti/staff_icon.png'] = pic
    java[f'{A}models/item/kyuti/staff_icon.json'] = S.dumps({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'hel_weapons:item/kyuti/staff_icon'}})
    count = 0
    names = ('staff', *PARTS)
    for mirrored, pre in ((False, ''), (True, 'own_')):
        d, geo = faces(mirrored)
        body, parts, _, fparts = C.frames('ready')
        W = stand(d, (fparts if mirrored else parts)[0], 20. * (1 if mirrored else -1))
        whole = []
        for part in names:
            bones = {'staff': ('staff', 'crook'), 'wheel': ('wheel', 'blade0', 'blade1', 'blade2', 'blade3')}.get(part, (part,))
            fs = []
            for b in bones:
                R, T = np.eye(3), np.zeros(3)
                if b.startswith('blade'):                      # the four sails are fixed to the wheel
                    R = S.rot(geo[b][4])
                    T = geo[b][3] - R @ geo[b][3]
                fs.append(moved(geo[b], (R, T)))
                whole.append(moved(geo[b], W[b]))
            java[f'{A}models/item/kyuti/staff_v2_{pre}{part}.json'] = S.dumps({'textures': {'0': TEX, 'particle': TEX}, 'elements': elements(fs)})
        els = elements(whole)
        count = sum(len(e['faces']) for e in els)
        java[f'{A}models/item/kyuti/staff_v2{"_own" if mirrored else ""}.json'] = S.dumps(
            {'textures': {'0': TEX, 'particle': TEX}, 'display': display(mirrored), 'elements': els})
        java[f'{A}items/kyuti_staff_{"own" if mirrored else "parts"}.json'] = S.dumps(
            {'model': {'type': 'minecraft:composite', 'models': [ref(f'{TEX}_{pre}{p}') for p in names]}})
    java[f'{A}items/kyuti_staff.json'] = S.dumps({'model': {'type': 'minecraft:select', 'property': 'minecraft:display_context', 'cases': [
        {'when': ['gui', 'on_shelf'], 'model': ref('hel_weapons:item/kyuti/staff_icon')},
        {'when': ['firstperson_righthand', 'firstperson_lefthand'], 'model': ref(TEX + '_own')}], 'fallback': ref(TEX)}})
    return count


if __name__ == '__main__':
    print(write((Path(sys.argv[1]) if len(sys.argv) > 1 else MOD) / 'kyuti_clips.bin')[0], 'bytes')
