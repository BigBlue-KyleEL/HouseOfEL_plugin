"""Draws our pack without the game: it reads the built files (geometry, bones, keyframes, Molang, texture frames, which part
shows when) and counts the faces. A preview only: flat daylight, no game lighting. Never call it a screenshot."""
import io
import json

import numpy as np
from PIL import Image

import molang
from core import rot

F = {"north": ([2, 3, 1, 0], (0, 0, -1)), "south": ([7, 6, 4, 5], (0, 0, 1)), "west": ([3, 7, 0, 4], (-1, 0, 0)),
     "east": ([6, 2, 5, 1], (1, 0, 0)), "down": ([4, 5, 0, 1], (0, -1, 0)), "up": ([3, 2, 7, 6], (0, 1, 0))}
UNIT = np.array([[0, 0, 0], [1, 0, 0], [1, 1, 0], [0, 1, 0], [0, 0, 1], [1, 0, 1], [1, 1, 1], [0, 1, 1]], float)
LIGHT = np.array([-.35, .5, -.79]) / np.linalg.norm([-.35, .5, -.79])


class Pack:
    """files: {path: bytes}"""

    def __init__(self, files):
        self.f, self.geo, self.anim, self.rc, self.ent, self.att, self.tex = files, {}, {}, {}, {}, {}, {}
        for p, b in files.items():
            if not p.endswith('.json'):
                continue
            if p.startswith('models/entity/'):
                for g in json.loads(b)['minecraft:geometry']:
                    self.geo[g['description']['identifier']] = self.faces(g)
            elif p.startswith('animations/'):
                self.anim.update(json.loads(b)['animations'])
            elif p.startswith('render_controllers/'):
                self.rc.update(json.loads(b)['render_controllers'])
            elif p.startswith('entity/'):
                d = json.loads(b)['minecraft:client_entity']['description']
                self.ent[d['identifier']] = d
            elif p.startswith('attachables/'):
                d = json.loads(b)['minecraft:attachable']['description']
                self.att[d['identifier']] = d

    def faces(self, g):
        """All faces in the bone's own space (toolkit x), per bone."""
        d = g['description']
        out, par, names = {}, {}, {}
        for b in g['bones']:
            q, n, uv, box = [], [], [], []
            for c in b.get('cubes', []):
                o, s, inf = np.array(c['origin'], float), np.array(c['size'], float), float(c.get('inflate', 0))
                lo = np.array([-(o[0] + s[0]), o[1], o[2]]) - inf
                C = lo + UNIT * (s + 2 * inf)
                R = np.eye(3)
                if 'rotation' in c:
                    r, pv = c['rotation'], c.get('pivot', b['pivot'])
                    R, pv = rot([-r[0], -r[1], r[2]]), np.array([-pv[0], pv[1], pv[2]], float)
                    C = (C - pv) @ R.T + pv
                box.append((C[[0, 1, 3, 4]], [(len(q) + k, f) for k, f in enumerate(c['uv'])]))
                for f, u in c['uv'].items():
                    ix, nn = F[f]
                    (u0, v0), (w, h) = u['uv'], u.get('uv_size', (1, 1))
                    if f in ('up', 'down'):
                        u0, v0, w, h = u0 + w, v0 + h, -w, -h
                    q.append(C[ix])
                    n.append(R @ np.array(nn, float))
                    uv.append([u0 / d['texture_width'], v0 / d['texture_height'], w / d['texture_width'], h / d['texture_height']])
            pv = b.get('pivot', [0, 0, 0])
            r = b.get('rotation', [0, 0, 0])
            out[b['name']] = (np.array(q).reshape(-1, 4, 3), np.array(n).reshape(-1, 3), np.array(uv).reshape(-1, 4),
                              np.array([-pv[0], pv[1], pv[2]], float), np.array([-r[0], -r[1], r[2]], float), b.get('parent'), box)
        return out

    def texture(self, path):
        if path not in self.tex:
            self.tex[path] = np.array(Image.open(io.BytesIO(self.f[path + '.png'])).convert('RGBA'))
        return self.tex[path]


def channel(v, t, env):
    """One animation channel at t seconds."""
    if isinstance(v, dict):
        ks = sorted(((float(k), x) for k, x in v.items()), key=lambda k: k[0])
        val = lambda x, side: [molang.run(e, env) for e in tri(x[side] if isinstance(x, dict) else x)]
        if t <= ks[0][0]:
            return np.array(val(ks[0][1], 'pre' if t < ks[0][0] else 'post'))
        for (a, x), (b, y) in zip(ks, ks[1:]):
            if a <= t < b:
                p, q = np.array(val(x, 'post')), np.array(val(y, 'pre'))
                return p + (q - p) * (t - a) / (b - a)
        return np.array(val(ks[-1][1], 'post'))
    return np.array([molang.run(e, env) for e in tri(v)])


def tri(v):
    return v if isinstance(v, list) else [v] * 3


def draw_list(pk, d, env, life):
    """The faces an entity or attachable shows: [(corners, normals, uv, texture, bright)], in its own space."""
    env = {'t': {}, 'this': 0., **env}
    env['q'] = {'life_time': life, **env.get('q', {})}
    env.setdefault('v', {})
    sc = d.get('scripts', {})
    for e in sc.get('initialize', []):
        if not env.get('ready'):
            molang.run(e, env)
    for e in sc.get('pre_animation', []):
        molang.run(e, env)
    add = {}
    for a in sc.get('animate', []):
        name, w = (a, 1.) if isinstance(a, str) else next(iter(a.items()))
        w = molang.run(w, env)
        if not w:
            continue
        an = pk.anim[d['animations'][name]]
        L = an.get('animation_length', 0)
        t = life
        if 'anim_time_update' in an:
            t = molang.run(an['anim_time_update'], env)
        if L:
            t = t % L if an.get('loop') is True else min(t, L)
        e2 = {**env, 'q': {**env['q'], 'anim_time': t}}
        for b, c in an['bones'].items():
            o = add.setdefault(b, {'rotation': np.zeros(3), 'position': np.zeros(3), 'scale': np.ones(3)})
            for ch, v in c.items():
                if ch == 'relative_to':
                    continue
                x = channel(v, t, e2)
                o[ch] = o[ch] * (1 + (x - 1) * w) if ch == 'scale' else o[ch] + x * w
    out = []
    for r in d['render_controllers']:
        name, cond = (r, True) if isinstance(r, str) else next(iter(r.items()))
        if not molang.run(cond, env):
            continue
        rc = pk.rc[name]
        e2 = {**env, 'arrays': {k: v for g in rc.get('arrays', {}).values() for k, v in g.items()}}
        g = molang.run(rc['geometry'], e2).split('.', 1)[1]
        geo = pk.geo[d['geometry'][g]]
        tex = pk.texture(d['textures'][molang.run(rc['textures'][0], e2).split('.', 1)[1]])
        show = {b: True for b in geo}
        for rule in rc.get('part_visibility', []):
            pat, ok = next(iter(rule.items()))
            ok = bool(molang.run(ok, e2))
            for b in geo:
                if b == pat or pat == '*' or (pat.endswith('*') and b.startswith(pat[:-1])):
                    show[b] = ok
        W = {}

        def world(b):
            if b not in W:
                _, _, _, pv, r0, par, _ = geo[b]
                a = add.get(b, {'rotation': np.zeros(3), 'position': np.zeros(3), 'scale': np.ones(3)})
                m = rot(r0 + a['rotation'] * [-1, -1, 1]) @ np.diag(a['scale'])
                T = pv + a['position'] * [-1, 1, 1] - m @ pv
                if par:
                    pr, pt = world(par)
                    m, T = pr @ m, pr @ T + pt
                W[b] = (m, T)
            return W[b]
        Q, N, U, B, seen = [], [], [], [], 0
        for b, (q, n, uv, *_, box) in geo.items():
            if not len(q) or not show[b]:
                continue
            m, T = world(b)
            if abs(np.linalg.det(m)) < 1e-9 and np.abs(m).max() < 1e-4:
                continue
            Q.append(q @ m.T + T)
            N.append(n @ np.linalg.inv(m + np.eye(3) * 1e-9) if np.abs(np.linalg.det(m)) > 1e-9 else n)
            U.append(uv)
            B += [(c @ m.T + T, [(seen + i, f) for i, f in fs]) for c, fs in box]      # each cube: 4 corners, its faces
            seen += len(q)
        if Q:
            N = np.concatenate(N)
            out.append((np.concatenate(Q), N / np.maximum(np.linalg.norm(N, axis=1), 1e-9)[:, None], np.concatenate(U), tex, bool(rc.get('ignore_lighting')), name, B))
    return out


class Shot:
    """A perspective picture. yaw 0 looks ahead (-z), + turns right; pitch + looks down."""

    def __init__(self, cam, yaw, pitch, fov, w=640, h=360, sky=(196, 210, 222), ground=(121, 137, 88), dark=0.):
        y, p = np.radians([yaw, pitch])
        self.fw = np.array([np.sin(y) * np.cos(p), -np.sin(p), -np.cos(y) * np.cos(p)])
        self.rt = np.array([np.cos(y), 0, np.sin(y)])
        self.up = np.cross(self.rt, self.fw)
        self.cam, self.w, self.h, self.f = np.array(cam, float), w, h, h / 2 / np.tan(np.radians(fov / 2))
        a, b = (np.arange(w) - w / 2 + .5) / self.f, (h / 2 - np.arange(h) - .5) / self.f
        self.ray = self.fw + b[:, None, None] * self.up + a[None, :, None] * self.rt
        dy = self.ray[..., 1]
        s = np.where(dy < -1e-3, -self.cam[1] / np.where(dy < -1e-3, dy, -1), 0)
        X, Z = self.cam[0] + self.ray[..., 0] * s, self.cam[2] + self.ray[..., 2] * s
        ck = ((np.floor(X / 16) + np.floor(Z / 16)) % 2)[..., None]
        g = np.array(ground, float) * (1 - .06 * ck)
        k = np.array([112, 22, 44.])
        self.px = np.where((dy < -1e-3)[..., None], g * (1 - .8 * dark), np.array(sky, float) * (1 - dark) + k * dark * .6)
        self.z = np.where(dy < -1e-3, s, np.inf)
        self.count = 0

    @classmethod
    def look(cls, cam, at, fov, **k):
        d = np.array(at, float) - cam
        return cls(cam, np.degrees(np.arctan2(d[0], -d[2])), -np.degrees(np.arctan2(d[1], np.hypot(d[0], d[2]))), fov, **k)

    def draw(self, faces, M=None, over=False, cull=False):
        """M = (R, T, scale) places them in the world. over: drawn on top of the world, like the thing in her hand."""
        if over:
            self.z = np.full_like(self.z, np.inf)
        for q, n, uv, tex, bright, *_ in faces:
            if M is not None:
                q, n = q * M[2] @ M[0].T + M[1], n @ M[0].T
            self.count += len(q)
            q = q - self.cam
            d = q @ self.fw
            sx, sy = q @ self.rt, q @ self.up
            ok = d.max(1) > .6
            for i in np.where(ok)[0]:
                dd = np.maximum(d[i], .6)
                x, y = self.w / 2 + sx[i] / dd * self.f, self.h / 2 - sy[i] / dd * self.f
                x0, x1, y0, y1 = max(0, int(x.min())), min(self.w, int(x.max()) + 2), max(0, int(y.min())), min(self.h, int(y.max()) + 2)
                if d[i].min() < .6:
                    x0, x1, y0, y1 = 0, self.w, 0, self.h
                if x0 >= x1 or y0 >= y1:
                    continue
                e1, e2 = q[i][1] - q[i][0], q[i][2] - q[i][0]
                nn = np.cross(e1, e2)
                l1, l2 = e1 @ e1, e2 @ e2
                if l1 < 1e-9 or l2 < 1e-9:
                    continue
                r = self.ray[y0:y1, x0:x1]
                den = r @ nn
                with np.errstate(divide='ignore', invalid='ignore'):
                    s = (q[i][0] @ nn) / den
                    hit = r * s[..., None] - q[i][0]
                    # the two edges of a panel stand at a right angle, a sheared one is solved the long way
                    c = e1 @ e2
                    det = l1 * l2 - c * c
                    a, b = hit @ e1, hit @ e2
                    u, v = (a * l2 - b * c) / det, (b * l1 - a * c) / det
                    m = (s > .5) & (s < self.z[y0:y1, x0:x1]) & (u >= 0) & (u < 1) & (v >= 0) & (v < 1)
                if not m.any():
                    continue
                tx = np.clip(((uv[i][0] + uv[i][2] * u[m]) * tex.shape[1]).astype(int), 0, tex.shape[1] - 1)
                ty = np.clip(((uv[i][1] + uv[i][3] * v[m]) * tex.shape[0]).astype(int), 0, tex.shape[0] - 1)
                c4 = tex[ty, tx]
                k = c4[:, 3] > 127
                sh = 1. if bright else .68 + .2 * max(0, n[i] @ LIGHT) + .12 * max(0, n[i][1])
                yy, xx = np.where(m)
                yy, xx = yy[k] + y0, xx[k] + x0
                self.px[yy, xx] = c4[k, :3] * sh
                self.z[yy, xx] = s[m][k]
        return self

    def image(self):
        return Image.fromarray(np.clip(self.px, 0, 255).astype(np.uint8))


def body_faces(kind, clip, t, with_scythe=True):
    """Her stand-in body (and scythe) in a clip, from the approved model."""
    import body as Y
    from bbcommon import cube_corners
    m = Y.model(kind)
    ps = Y.at(kind, clip, t)
    out = {}
    for e in m.cubes:
        if not with_scythe and e['name'] == 'scythe':
            continue
        R, T = ps[m.name(m.element_parent[e['uuid']])]
        C, r = cube_corners(e)
        C = C @ R.T + T
        for f, (ix, nn) in F.items():
            u = e['faces'].get(f)
            if not u or u.get('texture') is None:
                continue
            i = m.tex_index(u['texture'])
            w, h = m.tex_uv(i)
            a, b, c, d = u['uv']
            o = out.setdefault(i, ([], [], []))
            o[0].append(C[ix])
            o[1].append(R @ r @ np.array(nn, float))
            o[2].append([a / w, b / h, (c - a) / w, (d - b) / h])
    return [(np.array(q), np.array(n), np.array(u), np.array(m.image(i)), False) for i, (q, n, u) in out.items()]
