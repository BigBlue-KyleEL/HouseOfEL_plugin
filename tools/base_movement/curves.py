"""The three scipy curves Kyle's source uses, so that build.py runs without scipy. build.py checks the outcome against his exported rows."""
import sys, types
import numpy as np

class CubicHermiteSpline:
    def __init__(s, x, y, dydx, axis=0, **k): s.x, s.y, s.m = np.asarray(x, float), np.asarray(y, float), np.asarray(dydx, float)
    def _at(s, t, d):
        t = np.asarray(t, float); i = np.clip(np.searchsorted(s.x, t, side="right") - 1, 0, len(s.x) - 2); h = s.x[i + 1] - s.x[i]; u = (t - s.x[i]) / h
        if s.y.ndim > t.ndim: 
            for _ in range(s.y.ndim - 1): h, u = np.expand_dims(h, -1), np.expand_dims(u, -1)
        a, b, m, n = s.y[i], s.y[i + 1], s.m[i], s.m[i + 1]
        if d: return ((6*u*u - 6*u) * a + (6*u - 6*u*u) * b) / h + (3*u*u - 4*u + 1) * m + (3*u*u - 2*u) * n
        return (2*u**3 - 3*u*u + 1) * a + (u**3 - 2*u*u + u) * h * m + (3*u*u - 2*u**3) * b + (u**3 - u*u) * h * n
    def __call__(s, t): return s._at(t, 0)
    def derivative(s): return lambda t: s._at(t, 1)

class PchipInterpolator(CubicHermiteSpline):
    def __init__(s, x, y, axis=0, **k):
        x, y = np.asarray(x, float), np.asarray(y, float); sh = y.shape; Y = y.reshape(len(x), -1); h = np.diff(x); M = np.zeros_like(Y)
        def end(h0, h1, a, b):
            d = ((2*h0 + h1) * a - h0 * b) / (h0 + h1)
            return 0. if np.sign(d) != np.sign(a) else 3*a if np.sign(a) != np.sign(b) and abs(d) > 3*abs(a) else d
        for c in range(Y.shape[1]):
            k = np.diff(Y[:, c]) / h
            if len(x) == 2: M[:, c] = k[0]; continue
            for i in range(1, len(x) - 1):
                w1, w2 = 2*h[i] + h[i-1], h[i] + 2*h[i-1]; M[i, c] = 0 if k[i-1] * k[i] <= 0 else (w1 + w2) / (w1 / k[i-1] + w2 / k[i])
            M[0, c] = end(h[0], h[1], k[0], k[1]); M[-1, c] = end(h[-1], h[-2], k[-1], k[-2])
        super().__init__(x, y, M.reshape(sh))

class CubicSpline(CubicHermiteSpline):
    """not-a-knot and periodic, one or more columns"""
    def __init__(s, x, y, axis=0, bc_type="not-a-knot", **k):
        x, y = np.asarray(x, float), np.asarray(y, float); n = len(x); h = np.diff(x); sl = (np.diff(y, axis=0).T / h).T; A = np.zeros((n, n)); B = np.zeros_like(y)
        for i in range(1, n - 1): A[i, i-1], A[i, i], A[i, i+1] = h[i], 2*(h[i-1] + h[i]), h[i-1]; B[i] = 3*(h[i]*sl[i-1] + h[i-1]*sl[i])
        if bc_type == "periodic":
            A[0, 0], A[0, 1], A[0, n-2] = 2*(h[-1] + h[0]), h[-1], h[0]; B[0] = 3*(h[0]*sl[-1] + h[-1]*sl[0]); A[-1, 0], A[-1, -1] = 1, -1
        else:
            d = x[2] - x[0]; A[0, 0], A[0, 1] = h[1], d; B[0] = ((h[0] + 2*d) * h[1] * sl[0] + h[0]**2 * sl[1]) / d
            d = x[-1] - x[-3]; A[-1, -1], A[-1, -2] = h[-2], d; B[-1] = (h[-1]**2 * sl[-2] + (2*d + h[-1]) * h[-2] * sl[-1]) / d
        super().__init__(x, y, np.linalg.solve(A, B))

def install():
    try: import scipy.interpolate
    except ImportError:
        s, i, o = (types.ModuleType(n) for n in ("scipy", "scipy.interpolate", "scipy.optimize"))
        i.CubicHermiteSpline, i.PchipInterpolator, i.CubicSpline, o.least_squares, s.interpolate, s.optimize = CubicHermiteSpline, PchipInterpolator, CubicSpline, None, i, o
        sys.modules.update({"scipy": s, "scipy.interpolate": i, "scipy.optimize": o})
