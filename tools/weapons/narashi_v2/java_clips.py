"""Narashi's 42 clips for the client mod: python -B java_clips.py [the mod's assets folder]  ->  nara_clips.bin
Every joint per tick as a turn (quaternion) and a place, like the Hadal Knell's: in between two ticks, and from clip to clip, it
always turns the short way. Her space: units, feet at 0, y up, she faces -z, her right is +x."""
import struct
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np

import clips as C
from staff import SOFT

X = C.X
MOD = C.HERE.parents[3] / 'Plugin-Source-Fabric-Narashi-V2/fabric/src/client/resources/assets/houseofel'
HIP, NECK = np.array([0, 12., 0]), np.array([0, 24., 0])
RARM, LARM, RLEG, LLEG = np.array([5., 22, 0]), np.array([-5., 22, 0]), np.array([1.9, 12, 0]), np.array([-1.9, 12, 0])
PARTS = ('crescent', 'lantern', 'bub', 'bubg', 'tas0', 'tas1')   # the order of the pieces in the held item (java_staff.py)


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


UPPER = ('body', 'head', 'rightArm', 'leftArm', 'rightItem')


def pose(local, parts, own, ownparts):
    """One tick -> the numbers of the file: turns, then places and sizes."""
    W, U = chain(local), chain(local, UPPER)
    B, b = W['body']
    r, a = W['rightArm']
    S, s = W['rightItem']                                     # the staff hangs on this bone, its origin on HAND
    at = lambda w, p: w[0] @ p + w[1]
    turns = [B, B.T @ W['head'][0], B.T @ r, B.T @ W['leftArm'][0], W['rightLeg'][0], W['leftLeg'][0], r.T @ S, U['body'][0]]
    places = [at(W['body'], HIP), at(W['rightLeg'], RLEG), at(W['leftLeg'], LLEG), r.T @ (at(W['rightItem'], C.HAND) - at(W['rightArm'], RARM)),
              at(U['body'], HIP)]
    d = X.D(C.STAFF)
    for rows, first in ((parts, None), (ownparts, own)):
        i = d.inner(rows)
        turns += [i[p][0] for p in PARTS]
        places += [i[p][1] for p in PARTS] + [i[p][2] * np.ones(3) for p in PARTS]
        if first is not None:                                 # her view: from the eye, x right, y up, z behind her
            R, p = first
            Y = np.diag([-1., 1, -1])
            turns.append(Y @ R @ Y)
            places.append(Y @ (p + C.P0 - C.EYE))
    return np.concatenate([np.concatenate([quat(R) for R in turns]), np.concatenate(places)])


def rows(n):
    return n, np.array([pose(*r) for r in zip(*C.frames(n))])


def write(path):
    with ProcessPoolExecutor(7) as ex:
        data = dict(ex.map(rows, C.NAMES))
    b = bytearray(b'NSC1') + struct.pack('>Hf', len(C.NAMES), C.FS)
    for bone in PARTS:                                        # what each part hangs on, and where it turns
        p, o = C.STAFF.bones[bone]
        b += struct.pack('>b3f', PARTS.index(p) if p in PARTS else -1, *o)
    nq = 4 * (8 + 6 + 7)
    for n in C.NAMES:
        D = data[n]
        name = n.encode()
        flags = C.LOOP[n] | (n not in C.NOUP) << 1 | (n in C.AIMED) << 2
        b += struct.pack('>B', len(name)) + name + struct.pack('>HBf', len(D) - 1, flags, SOFT[n])
        q = np.round(D[:, :nq] * 32767)
        p = np.round(D[:, nq:] * 256)
        assert np.abs(p).max() < 32768, n
        b += np.concatenate([q, p], 1).astype('>i2').tobytes()
    # the bubbles in her own view (own.py): four that slip out while she runs, and the way of the one she blows for herself
    import own
    for p, vx, vy, life, size in own.places():
        b += struct.pack('>7f', *p, vx, vy, life, size)
    ts, P = own.blown()
    b += struct.pack('>B', len(ts)) + b''.join(struct.pack('>4f', t, *p) for t, p in zip(ts, P))
    Path(path).write_bytes(bytes(b))
    return len(b), data


if __name__ == '__main__':
    print(write((Path(sys.argv[1]) if len(sys.argv) > 1 else MOD) / 'nara_clips.bin')[0], 'bytes')
