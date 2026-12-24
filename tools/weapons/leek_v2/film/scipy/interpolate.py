import numpy as np


class PchipInterpolator:
    """Monotone cubic through the keys, same formulas as scipy's."""

    def __init__(self, x, y, axis=0):
        x, y = np.asarray(x, float), np.moveaxis(np.asarray(y, float), axis, 0)
        self.shape, y = y.shape[1:], y.reshape(len(x), -1)
        h = np.diff(x)[:, None]
        d = np.diff(y, axis=0) / h
        m = np.zeros_like(y)
        if len(x) == 2:
            m[:] = d[0]
        else:
            w1, w2 = 2 * h[1:] + h[:-1], h[1:] + 2 * h[:-1]
            ok = d[:-1] * d[1:] > 0
            with np.errstate(divide='ignore', invalid='ignore'):
                m[1:-1] = np.where(ok, (w1 + w2) / (w1 / d[:-1] + w2 / d[1:]), 0)
            m[0], m[-1] = self.end(h[0], h[1], d[0], d[1]), self.end(h[-1], h[-2], d[-1], d[-2])
        self.x, self.y, self.h, self.m = x, y, h, m

    @staticmethod
    def end(h0, h1, d0, d1):
        v = ((2 * h0 + h1) * d0 - h0 * d1) / (h0 + h1)
        v = np.where(np.sign(v) != np.sign(d0), 0, v)
        return np.where((np.sign(d0) != np.sign(d1)) & (np.abs(v) > 3 * np.abs(d0)), 3 * d0, v)

    def __call__(self, t):
        t = np.asarray(t, float)
        q = t.reshape(-1)
        i = np.clip(np.searchsorted(self.x, q, side='right') - 1, 0, len(self.x) - 2)
        h, s = self.h[i], ((q - self.x[i]) / self.h[i][:, 0])[:, None]
        o = (self.y[i] * (1 + 2 * s) * (1 - s) ** 2 + h * self.m[i] * s * (1 - s) ** 2
             + self.y[i + 1] * s * s * (3 - 2 * s) + h * self.m[i + 1] * s * s * (s - 1))
        return o.reshape(t.shape + self.shape)
