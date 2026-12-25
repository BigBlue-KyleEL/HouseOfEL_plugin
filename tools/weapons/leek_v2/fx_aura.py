"""Aura Mode's rings and sparks (film 1): they run as long as he is in it, so they turn by formula instead of by keys.
Bedrock: one entity. Java: two rings that the plugin turns, and the sparks as a loop of 22 models (all three also as entities of
their own in the 'full' files, which is what Java is baked from)."""
import numpy as np

from record import FC, SC, PAL, note
import fx

cube, dumps, r3, rot = SC.cube, SC.dumps, SC.r3, SC.rot
KIND, H, LOOP, SPARKS = ('8t', '8p', '2t', '8w'), 8., 22, 13
RING = ((6, 5., 15.5, 7), (-8, -7., 12.5, 6))                     # tilt, degrees a tick, radius, things on it
START = 78                                                        # the film's tick it starts at: where the mode switch leaves off


class Atlas:
    def __init__(self):
        self.ims, self.y = [], 0

    def add(self, im):
        y, self.y = self.y, self.y + im.shape[0]
        self.ims.append(im)
        return y

    def image(self):
        o = np.zeros((self.y, max(i.shape[1] for i in self.ims), 4), np.uint8)
        y = 0
        for i in self.ims:
            o[y:y + i.shape[0], :i.shape[1]] = i
            y += i.shape[0]
        return o


def moved(cubes, z, at, dy):
    """A little model's cubes, z times as big, round `at`; their picture starts dy lower."""
    o = []
    for c in cubes:
        uv = {f: {'uv': [u['uv'][0], u['uv'][1] + dy], 'uv_size': u['uv_size']} for f, u in c['uv'].items()}
        o.append({'origin': [r3(c['origin'][i] * z + (-at[0], at[1], at[2])[i]) for i in range(3)], 'size': [r3(v * z) for v in c['size']], 'uv': uv})
    return o


def pieces(at, light, turning=True):
    """-> ring bones, ring animation"""
    ys = {k: at.add(note(k, light).tex) for k in KIND}
    pal = at.add(np.repeat(np.array([[(*c, 255) for c in PAL]], np.uint8), 2, 0))
    cell = lambda c: (FC.PALK.index(c) + .25, pal + .5, .5, 1)
    def box(p, s, c):
        k = cell(c)
        if light:
            return [cube(p, (s, s, 0), {'south': k}), cube(p, (0, s, s), {'west': k}), cube(p, (s, 0, s), {'up': k})]
        return [cube(p, (s, s, s), {f: k for f in SC.ALL})]
    B, A, T = [], {}, 'q.life_time * 20'
    piv = lambda p: [r3(-p[0]), r3(p[1]), r3(p[2])]
    for g, (tilt, sp, rad, m) in enumerate(RING):
        e = np.array([tilt, 0, tilt if g else 0], float)          # Rz @ Rx
        c = np.array([0, H, 0])
        B.append({'name': f'tilt{g}', 'pivot': piv(c), 'rotation': [r3(-e[0]), 0, r3(e[2])]})
        for n, w in ((f'spin{g}', sp), (f'dust{g}', sp * 1.2)):
            B.append({'name': n, 'parent': f'tilt{g}', 'pivot': piv(c)})
            if turning:
                A[n] = {'rotation': [0, f'0 - math.mod({T} * {w:g} + {START * w % 360:g}, 360)', 0]}
        for i in range(m):
            a = np.radians(i * 360 / m)
            p = c + [rad * np.cos(a), 0 if g else -1.5, -rad * np.sin(a)]
            n = f'it{g}_{i}'
            if i % 2 == 0:
                k = KIND[(i // 2 + g) % 4]
                q, own, first = moved(note(k, light).cubes, .42, p, ys[k]), -3., i * 50.
            else:
                q, own, first = box(p, 1.5, 'p' if (i + g) % 4 == 1 else 'h' if i % 3 else 't'), 7., 0.
            b = {'name': n, 'parent': f'spin{g}', 'pivot': piv(p), 'cubes': q}
            if turning:
                bob = f'1.5 * math.sin(({T} + {START}) * 9.74 + {i * 114.6:g})' if g else f'math.sin(({T} + {START}) * 7.45 + {i * 57.3:g})'
                A[n] = {'position': [0, bob, 0], 'rotation': [0 if i % 2 == 0 else -30, f'0 - math.mod({T} * {own - sp:g} + {(first + START * (own - sp)) % 360:g}, 360)', 0]}
            else:
                b['rotation'] = [0 if i % 2 == 0 else -30, r3(-first), 0]
            B.append(b)
        dust = []
        for j in range(26):
            if (j * 7 + g * 3) % 5 >= 2:
                a = np.radians(j * 360 / 26)
                dust += box(c + [(rad + 1) * np.cos(a), 0, -(rad + 1) * np.sin(a)], .6, 't' if j % 3 else 'd')
        B.append({'name': f'bits{g}', 'parent': f'dust{g}', 'pivot': piv(c), 'cubes': dust})
    return B, A, box


def sparks(box, r=9., h=26.):
    """Pixels that climb off him, one after the other for ever."""
    B, A = [], {}
    cols = ('t', 'h', 'd', 'p', 't')
    for i in range(SPARKS):
        q = np.random.default_rng((7, i))
        an, d, up, life = q.uniform(0, 6.28), r * q.uniform(.4, 1.), h * q.uniform(.5, 1), LOOP * q.uniform(.75, 1.)
        born = i * LOOP / SPARKS
        n, pos, size, turn = f'up_{i}', {}, {}, {}
        B.append({'name': n, 'pivot': [0, 0, 0], 'cubes': box(np.zeros(3), 1.05, cols[i % 5])})
        for t in sorted({*np.arange(0, LOOP + .1, 2.), born, min(LOOP, born + life) if born + life <= LOOP else born + life - LOOP}):
            u = ((t - born) % LOOP) / life
            f = lambda u: [r3(-np.cos(an + u) * d, 2), r3(1 + up * min(u, 1) ** 1.2, 2), r3(np.sin(an + u) * d, 2)]
            z = lambda u: r3(max(0, 1 - u) ** .5)
            k = SC.tkey(t)
            if abs(t - born) < 1e-6:
                pos[k], size[k] = {'pre': f(1), 'post': f(0)}, {'pre': [0, 0, 0], 'post': [1, 1, 1]}
            else:
                pos[k], size[k] = f(u), [z(u)] * 3
        A[n] = {'position': pos, 'scale': size, 'rotation': [0, -40 * (i % 9), 0]}
    return B, A


def entity(out, name, B, A, tex, folder='v2'):
    n = 'v2_' + name
    ident = f'{SC.GID}{n}'
    out[f'textures/entity/hel_weapons/{folder}/{n}/all.png'] = SC.png(tex)
    out[f'models/entity/hel_weapons/{folder}/{n}.geo.json'] = dumps({'format_version': '1.12.0', 'minecraft:geometry': [{'description': {
        'identifier': ident, 'texture_width': tex.shape[1], 'texture_height': tex.shape[0], 'visible_bounds_width': 4, 'visible_bounds_height': 4, 'visible_bounds_offset': [0, 1, 0]}, 'bones': B}]})
    rc = f'{SC.RID}{n}'
    out[f'render_controllers/hel_weapons_{n}.render_controllers.json'] = dumps({'format_version': '1.10.0', 'render_controllers': {rc: {
        'geometry': 'Geometry.all', 'materials': [{'*': 'Material.default'}], 'textures': ['Texture.all'], 'ignore_lighting': True}}})
    d = {'identifier': f'hel_weapons:{n}', 'materials': {'default': 'entity_alphatest'}, 'textures': {'all': f'textures/entity/hel_weapons/{folder}/{n}/all'},
         'geometry': {'all': ident}, 'render_controllers': [rc]}
    if A:
        out[f'animations/hel_weapons_{n}.animation.json'] = dumps({'format_version': '1.8.0', 'animations': {f'{SC.AID}{n}': {'loop': True, 'animation_length': LOOP / 20, 'bones': A}}})
        d['animations'], d['scripts'] = {'go': f'{SC.AID}{n}'}, {'animate': ['go']}
    out[f'entity/hel_weapons/{n}.entity.json'] = dumps({'format_version': '1.10.0', 'minecraft:client_entity': {'description': d}})
    return sum(len(c['uv']) for b in B for c in b.get('cubes', ()))


def bedrock():
    out, at = {}, Atlas()
    B, A, box = pieces(at, True)
    b, a = sparks(box)
    return out, entity(out, 'leek_aura', B + b, {**A, **a}, at.image())


def full():
    out = {}
    for g in (0, 1):
        at = Atlas()
        B, _, _ = pieces(at, False, False)
        keep = [x for x in B if x['name'][-1] == str(g) and '_' not in x['name'] or x['name'].startswith(f'it{g}_')]
        keep[0] = {k: v for k, v in keep[0].items() if k != 'rotation'}       # the plugin tilts it
        entity(out, f'leek_ring{g}', keep, {}, at.image())
    at = Atlas()
    _, _, box = pieces(at, False, False)
    B, A = sparks(box)
    entity(out, 'leek_sparks', B, A, at.image())
    return out
