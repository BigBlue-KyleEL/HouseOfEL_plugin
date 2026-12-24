"""Stand-in: this PC has no OpenCV. Only what the film scripts use to make their textures and noise."""
import numpy as np

INTER_NEAREST, INTER_LINEAR, INTER_CUBIC, INTER_AREA = 0, 1, 2, 3


def _axis(a, n, how, axis, k):
    m = a.shape[axis]
    p = (np.arange(n) + .5) / k - .5
    if how == INTER_NEAREST:
        return np.take(a, np.clip(np.floor(np.arange(n) / k).astype(int), 0, m - 1), axis)
    i = np.floor(p).astype(int)
    f = p - i
    if how == INTER_CUBIC:
        A = -.75
        w = [((A * (f + 1) - 5 * A) * (f + 1) + 8 * A) * (f + 1) - 4 * A, ((A + 2) * f - (A + 3)) * f * f + 1]
        g = 1 - f
        w += [((A + 2) * g - (A + 3)) * g * g + 1]
        w += [1 - w[0] - w[1] - w[2]]
        o = range(-1, 3)
    else:
        w, o = [1 - f, f], range(0, 2)
    s = [1] * a.ndim
    s[axis] = n
    return sum(np.take(a, np.clip(i + j, 0, m - 1), axis).astype(float) * v.reshape(s) for j, v in zip(o, w))


def resize(a, size, fx=0, fy=0, interpolation=INTER_LINEAR):
    h, w = a.shape[:2]
    nw, nh = size if size else (int(round(w * fx)), int(round(h * fy)))
    o = _axis(_axis(a, nh, interpolation, 0, nh / h), nw, interpolation, 1, nw / w)
    return (np.clip(np.round(o), 0, 255) if a.dtype == np.uint8 else o).astype(a.dtype)


def erode(a, k):
    r = k.shape[0] // 2
    p = np.pad(a, r, mode='edge')
    return np.min([p[y:y + a.shape[0], x:x + a.shape[1]] for y in range(2 * r + 1) for x in range(2 * r + 1)], 0)


def fillConvexPoly(m, p, c):
    """The film's shadows: not used in the game."""


def line(*a):
    """The film's crosshair."""
