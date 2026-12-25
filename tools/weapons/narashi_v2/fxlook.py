"""Pictures of the BUILT effects, see-through ones too, from the pack's own files.
fxlook.py <pack.mcpack> <out.png> <effect[=number]:tick> ...   (number = q.variant)"""
import sys

import numpy as np

import look
import view as V
from view_rig import play


class Shot(V.Shot):
    """Draws like the game: solid things first come first; see-through ones hide their backs and are mixed over what is there."""

    def fx(self, pk, faces, M=None, name=''):
        for q, n, uv, tex, bright, rc, *_ in faces:
            glass = pk.rc[rc]['materials'][0]['*'].endswith(('glass', 'own')) or 'ride_bubble' in name
            if M is not None:
                q, n = q * M[2] @ M[0].T + M[1], n @ M[0].T
            for i in range(len(q)):
                self.one(q[i], n[i], uv[i], tex, glass)
        return self

    def one(self, q, n, uv, tex, glass):
        q = q - self.cam
        if glass and q.mean(0) @ n > 0:
            return
        self.count += 1
        d = q @ self.fw
        if d.max() < .6:
            return
        dd = np.maximum(d, .6)
        x, y = self.w / 2 + q @ self.rt / dd * self.f, self.h / 2 - q @ self.up / dd * self.f
        x0, x1, y0, y1 = max(0, int(x.min())), min(self.w, int(x.max()) + 2), max(0, int(y.min())), min(self.h, int(y.max()) + 2)
        if x0 >= x1 or y0 >= y1:
            return
        e1, e2 = q[1] - q[0], q[2] - q[0]
        nn, l1, l2, c = np.cross(e1, e2), e1 @ e1, e2 @ e2, e1 @ e2
        det = l1 * l2 - c * c
        if det < 1e-9:
            return
        r = self.ray[y0:y1, x0:x1]
        with np.errstate(divide='ignore', invalid='ignore'):
            s = (q[0] @ nn) / (r @ nn)
            hit = r * s[..., None] - q[0]
            a, b = hit @ e1, hit @ e2
            u, v = (a * l2 - b * c) / det, (b * l1 - a * c) / det
            m = (s > .5) & (s < self.z[y0:y1, x0:x1]) & (u >= 0) & (u < 1) & (v >= 0) & (v < 1)
        if not m.any():
            return
        tx = np.clip(((uv[0] + uv[2] * u[m]) * tex.shape[1]).astype(int), 0, tex.shape[1] - 1)
        ty = np.clip(((uv[1] + uv[3] * v[m]) * tex.shape[0]).astype(int), 0, tex.shape[0] - 1)
        c4 = tex[ty, tx].astype(float)
        k = c4[:, 3] > (0 if glass else 127)
        yy, xx = np.where(m)
        yy, xx, al = yy[k] + y0, xx[k] + x0, (c4[k, 3:] / 255 if glass else 1.)
        self.px[yy, xx] = c4[k, :3] * al + self.px[yy, xx] * (1 - al)
        self.z[yy, xx] = s[m][k]


def faces(pk, name, t, variant=0, cam=(0, 0)):
    f = variant if callable(variant) else lambda _: variant
    return play(pk, name, f, max(t, .02), env={'camera_rotation': lambda i: cam[int(i)]})


def picture(pk, name, t, variant=0, w=380, h=320, yaw=25., pitch=12., floor=True):
    q = faces(pk, name, t, variant)
    o = np.concatenate([x[0] for x in q]).reshape(-1, 3) if q else np.zeros((1, 3))
    lo, hi = o.min(0), o.max(0)
    c, r = (lo + hi) / 2, max(6., np.linalg.norm(hi - lo) / 2)
    y, p = np.radians([yaw, pitch])
    cam = c + np.array([np.sin(y) * np.cos(p), np.sin(p), -np.cos(y) * np.cos(p)]) * r * 2.7
    q = faces(pk, name, t, variant, (pitch, 180 + yaw))
    up = max(0., -lo[1] + (0 if floor and lo[1] > -2 else 40))
    s = Shot.look(cam + [0, up, 0], c + [0, up, 0], 44, w=w, h=h)
    s.cam = cam + [0, up, 0]
    s.fx(pk, q, (np.eye(3), np.array([0, up, 0]), 1.), name)
    im = s.image()
    from PIL import ImageDraw
    ImageDraw.Draw(im).text((4, 3), f'{name} {t:g} {s.count}f', fill=(0, 0, 0))
    return im


if __name__ == '__main__':
    pk = V.Pack(look.load(sys.argv[1]))
    ims = []
    for a in sys.argv[3:]:
        n, t = a.split(':')
        n, _, v = n.partition('=')
        ims.append(picture(pk, n if n.startswith(('bubble3d', 'orb3d', 'ride_b')) else 'nara_' + n, float(t), float(v or 0)))
    look.sheet(ims, 5).save(sys.argv[2])
