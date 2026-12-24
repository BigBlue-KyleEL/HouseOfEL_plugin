"""miriyoku's V2 body clips for Java: the approved third-person poses (the .bbmodel files) as Player Animation Library clips for
the client mod. Usage: java_clips.py <client mod>/fabric/src/client/resources/assets/houseofel/player_animations/scythe.json

"_up" clips (she walks) leave the legs to the game and stand upright: root and waist are taken out again, as on Bedrock.
Hit 1 still spins while she walks (Kyle 2026-12-24): there the whole player turns, bone "body"."""
import json
import sys
from pathlib import Path

import numpy as np

import body as Y
from core import euler, rot

S = np.diag([-1., -1., 1.])                          # model space: x and y the other way round
NECK = np.array([0, 24., 0])
PARTS = {'body': ('torso', (0, 24., 0), (0, 0, 0)), 'head': ('head', (0, 24., 0), (0, 0, 0)),
         'rightArm': ('right_arm', (5., 22, 0), (-5, 2, 0)), 'leftArm': ('left_arm', (-5., 22, 0), (5, 2, 0)),
         'rightLeg': ('right_leg', (1.9, 12, 0), (-1.9, 12, 0)), 'leftLeg': ('left_leg', (-1.9, 12, 0), (1.9, 12, 0))}
# vanilla's hold of an item in the hand (Rx -90, Ry 180, then this shift, in pixels) and her scythe's place in it (its "display")
RA, O = rot((-90, 0, 0)) @ rot((0, 180, 0)), np.array([1., 2, -10])
REST = np.array([0, -3., -3])                         # in a hanging hand the Java scythe sits this far from where the pose files have it


def zyx(m):
    b = -np.arcsin(np.clip(m[2, 0], -1, 1))
    return np.arctan2(m[1, 0], m[0, 0]), b, np.arctan2(m[2, 1], m[2, 2])


def item(Ra, ta, Rs, ts):
    """right_item from the arm's and the scythe's place in the world (see spikes/weapon-visuals/tools/pal_tp_clips.py)."""
    p, ts = np.array(PARTS['rightArm'][1]), ts - Rs @ REST
    c, Rj = S @ (Ra.T @ (Rs @ p + ts - ta) - p), S @ Ra.T @ Rs @ S
    q = c + (Rj - np.eye(3)) @ RA @ O
    a, b, g = zyx(RA.T @ Rj @ RA)
    return [q[0], -q[1], q[2]], [-g, -a, -b]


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


def smooth_item(k):
    """right_item is turned Rz(-y) Ry(-z) Rx(-x): its middle angle is z."""
    q = smooth([(v[0], v[2], v[1]) for v in k])
    return q[:, [0, 2, 1]]


def keys(ts, v, d, whole=0):
    """One key per time; a finished whole turn is taken off again."""
    v, off, out = np.array(v, float), {}, {}
    for c in range(v.shape[1]) if whole and len(v) > 1 else ():
        cut = Y.turns(ts, v[:, c], whole)
        if cut:
            off.setdefault(cut[0], []).append((c, cut[1]))
    row = lambda q: [round(float(x) + 0., d) for x in q]
    for i, t in enumerate(ts):
        out[f'{t:.4f}' if off else f'{t:.3f}'] = row(v[i])
        for c, n in off.get(i, ()):
            v[i:, c] -= n * whole
        if i in off:
            out[f'{t + Y.SNAP:.4f}'] = row(v[i])
    return out


def clip(name, up, length, loop):
    step = .05
    ts = [*np.arange(0, length - 1e-6, step), length]
    rows = {n: ([], []) for n in (*(v[0] for k, v in PARTS.items() if not up or 'Leg' not in k), 'right_item')}
    for t in ts:
        W = Y.at('normal', name, t * 20)
        if up:
            Rw, Tw = W['waist']
            W = {b: (Rw.T @ R, Rw.T @ (T - Tw)) for b, (R, T) in W.items()}
        for b, (n, pv, at) in PARTS.items():
            if n not in rows:
                continue
            R, T = W[b]
            p = S @ (R @ np.array(pv) + T - NECK) - at
            rows[n][0].append([p[0], -p[1], p[2]])
            rows[n][1].append(np.radians(euler(S @ R @ S)))
        p, r = item(*W['rightArm'], *W['scythe'])
        rows['right_item'][0].append(p)
        rows['right_item'][1].append(r)
    bones = {}
    for n, (p, r) in rows.items():
        r = np.degrees((smooth_item if n == 'right_item' else smooth)(r))
        bones[n] = {'rotation': keys(ts, r, 2, 360), 'position': keys(ts, p, 3)}
        for ch, v in list(bones[n].items()):                      # nothing moves: one key
            if len({tuple(q) for q in v.values()}) == 1:
                bones[n][ch] = {'0.000': next(iter(v.values()))}
    if up and name == 'hit1':
        bones['body'] = {'rotation': keys(ts, np.array([[0, Y.spin(t * 20), 0] for t in ts]), 2, 360)}
    return {'loop': loop, 'animation_length': round(float(length), 3), 'bones': bones}


def main(path):
    src = json.loads((Y.V2 / 'Game files' / 'hel_weapons_tp_v2.animation.json').read_text(encoding='utf-8'))['animations']
    f = Path(path)
    d = json.loads(f.read_text(encoding='utf-8'))
    d['animations'] = {k: v for k, v in d['animations'].items() if not k.startswith('v2_')}
    jobs = {k.split('.')[-1]: v for k, v in src.items()}
    jobs['v2_ready_up'] = jobs['v2_ready']
    for k, a in jobs.items():
        d['animations'][k] = clip(k[3:].removesuffix('_up'), k.endswith('_up'), a['animation_length'], a['loop'])
    f.write_text(json.dumps(d, separators=(',', ':')), encoding='utf-8', newline='\n')
    print(len(jobs), 'clips,', f.stat().st_size // 1024, 'KB')


if __name__ == '__main__':
    main(sys.argv[1])
