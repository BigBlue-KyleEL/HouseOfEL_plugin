"""What the film's code takes from cv2, scipy and its own C drawing engine, in numpy: enough to POSE and MEASURE everything it
made. It draws no pictures (scythe_v2/view.py does that here). `filmcore.py` (there: core.py), `pose.py`, `staff2.py`, `fx.py` import from this file;
those import lines are the only thing changed in the approved source (Source.zip of 2026-12-24)."""
import numpy as np

INTER_NEAREST, INTER_LINEAR, INTER_CUBIC, INTER_AREA = 0, 1, 2, 3


def resize(im, size=None, fx=None, fy=None, interpolation=1):
    """Whole-number enlarging only (the ground's noise)."""
    f = int(fx or size[0] // im.shape[1])
    big = np.kron(im, np.ones((f, f), im.dtype))
    if interpolation != INTER_CUBIC:
        return big
    k = np.hanning(2 * f + 1)
    k /= k.sum()
    for a in (0, 1):
        big = np.apply_along_axis(lambda v: np.convolve(v, k, 'same'), a, big)
    return big.astype(im.dtype)


def fillConvexPoly(*a):
    pass


class NoEngine:
    def __getattr__(self, n):
        raise RuntimeError('the film engine is not part of the build: look at the built files with scythe_v2/view.py')


class PchipInterpolator:
    """Monotone cubic through points along axis 0, the same formula as scipy's (Fritsch-Carlson, three-point ends)."""

    def __init__(self, x, y, axis=0):
        x, y = np.asarray(x, float), np.asarray(y, float)
        self.x, self.y, h = x, y, np.diff(x)
        s = h.reshape(-1, *[1] * (y.ndim - 1))
        m = np.diff(y, axis=0) / s
        d = np.zeros_like(y)
        if len(x) == 2:
            d[:] = m[0]
        else:
            w1, w2 = 2 * s[1:] + s[:-1], s[1:] + 2 * s[:-1]
            ok = m[1:] * m[:-1] > 0
            with np.errstate(all='ignore'):
                d[1:-1] = np.where(ok, (w1 + w2) / (w1 / m[:-1] + w2 / m[1:]), 0)
            d[0], d[-1] = self.end(s[0], s[1], m[0], m[1]), self.end(s[-1], s[-2], m[-1], m[-2])
        self.d = d

    @staticmethod
    def end(h0, h1, m0, m1):
        d = ((2 * h0 + h1) * m0 - h0 * m1) / (h0 + h1)
        d = np.where(np.sign(d) != np.sign(m0), 0, d)
        return np.where((np.sign(m0) != np.sign(m1)) & (np.abs(d) > 3 * np.abs(m0)), 3 * m0, d)

    def __call__(self, t):
        t = np.asarray(t, float)
        i = np.clip(np.searchsorted(self.x, t, 'right') - 1, 0, len(self.x) - 2)
        h = self.x[i + 1] - self.x[i]
        u = (t - self.x[i]) / h
        sh = (*u.shape, *[1] * (self.y.ndim - 1))
        u, h = u.reshape(sh), h.reshape(sh)
        a, b = u * u * (3 - 2 * u), u * (1 - u)
        return self.y[i] * (1 - a) + self.y[i + 1] * a + h * b * ((1 - u) * self.d[i] - u * self.d[i + 1])


class CubicSpline:
    """Cubic through points along axis 0, not-a-knot ends, the same as scipy's."""

    def __init__(self, x, y):
        x, y = np.asarray(x, float), np.asarray(y, float)
        n, h, m = len(x), np.diff(x), np.diff(y, axis=0) / np.diff(x)[:, None]
        A, b = np.zeros((n, n)), np.zeros_like(y)
        for i in range(1, n - 1):
            A[i, i - 1:i + 2] = h[i], 2 * (h[i - 1] + h[i]), h[i - 1]
            b[i] = 3 * (h[i] * m[i - 1] + h[i - 1] * m[i])
        d = x[2] - x[0]
        A[0, :2] = h[1], d
        b[0] = ((h[0] + 2 * d) * h[1] * m[0] + h[0] ** 2 * m[1]) / d
        d = x[-1] - x[-3]
        A[-1, -2:] = d, h[-2]
        b[-1] = (h[-1] ** 2 * m[-2] + (2 * d + h[-1]) * h[-2] * m[-1]) / d
        if n == 3:                                             # both ends say the same: one parabola
            A[0], A[2], b[0], b[2] = (1, 1, 0), (0, 1, 1), 2 * m[0], 2 * m[1]
        self.x, self.y, self.d = x, y, np.linalg.solve(A, b)

    __call__ = PchipInterpolator.__call__
