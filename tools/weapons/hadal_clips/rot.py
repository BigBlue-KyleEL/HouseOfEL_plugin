"""Small rotation helpers (numpy only). Matrices act on columns; angles in degrees."""
import math
import numpy as np


def Rx(a):
    c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def Ry(a):
    c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def Rz(a):
    c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def zyx(e):
    """x, y, z angles -> Rz Ry Rx, the order both games use for body parts."""
    return Rz(e[2]) @ Ry(e[1]) @ Rx(e[0])


def quat(R):
    t = np.trace(R)
    c = [R[0, 0], R[1, 1], R[2, 2], t]
    k = int(np.argmax(c))
    q = np.zeros(4)
    if k == 3:
        q[:] = [R[2, 1] - R[1, 2], R[0, 2] - R[2, 0], R[1, 0] - R[0, 1], 1 + t]
    else:
        i, j, l = k, (k + 1) % 3, (k + 2) % 3
        q[i] = 1 - t + 2 * R[i, i]
        q[j] = R[j, i] + R[i, j]
        q[l] = R[l, i] + R[i, l]
        q[3] = R[l, j] - R[j, l]
    return q / np.linalg.norm(q)


def mat(q):
    x, y, z, w = np.asarray(q, float) / np.linalg.norm(q)
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                     [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                     [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])


def slerp(A, B, k):
    a, b = quat(A), quat(B)
    d = float(a @ b)
    if d < 0:
        b, d = -b, -d
    if d > 0.9995:
        return mat(a * (1 - k) + b * k)
    w = math.acos(d)
    return mat((a * math.sin((1 - k) * w) + b * math.sin(k * w)) / math.sin(w))


def euler(R, near=None):
    """x, y, z angles of R; of the two spellings (and full turns) the one nearest to {@code near}, else the smallest."""
    y = math.degrees(math.asin(max(-1, min(1, -R[2, 0]))))
    if abs(R[2, 0]) > 0.99999:                               # straight up: x and z turn about the same line
        z = 0.0 if near is None else near[2]
        d = math.degrees(math.atan2(R[0, 1], R[0, 2])) if R[2, 0] < 0 else math.degrees(math.atan2(-R[0, 1], -R[0, 2]))
        x = d + z if R[2, 0] < 0 else d - z
        a = np.array([x, y, z])
    else:
        a = np.array([math.degrees(math.atan2(R[2, 1], R[2, 2])), y, math.degrees(math.atan2(R[1, 0], R[0, 0]))])
    if near is None:
        b = np.array([_turn(a[0] + 180), _turn(180 - a[1]), _turn(a[2] + 180)])
        a = np.array([_turn(v) for v in a])
        return a if np.abs(a).max() <= np.abs(b).max() else b
    near = np.asarray(near, float)
    best = None
    for c in (a, np.array([a[0] + 180, 180 - a[1], a[2] + 180])):
        c = c - 360 * np.round((c - near) / 360)
        if best is None or np.abs(c - near).sum() < np.abs(best - near).sum():
            best = c
    return best


def _turn(v):
    return (v + 180) % 360 - 180


def ease(k):
    k = max(0.0, min(1.0, k))
    return k * k * (3 - 2 * k)
