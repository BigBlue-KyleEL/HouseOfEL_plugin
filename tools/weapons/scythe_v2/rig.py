"""Effects that follow what happens in the game (how far the hook flew, whether the rift has its twin): bones moved by
formulas. The server sends one whole number, q.variant = phase * 1000000 + (pitch + 90) * 5 * 1000 + length in pixels."""
import numpy as np

from core import AID, GID, RID, cube, dumps, png, r3

LIFE = 'q.life_time'


def num(v, n=4):
    s = f'{float(v):.{n}f}'.rstrip('0').rstrip('.')
    return '0' if s in ('-0', '') else s


class Rig:
    def __init__(self, name, bounds=(60, 40)):
        self.name, self.bounds, self.parts, self.order = name, bounds, {}, []
        self.init = ['v.ph = 0;', 'v.pt = 0;', 'v.n = -1;']
        self.pre = ['v.q = q.variant;', 'v.p = math.floor(v.q / 1000000);', 'v.goal = v.q - math.floor(v.q / 1000) * 1000;',
                    'v.a = (math.floor(v.q / 1000) - v.p * 1000) / 5 - 90;', f'v.pt = v.p != v.ph ? {LIFE} : v.pt;', 'v.ph = v.p;',
                    f'v.t = {LIFE} * 20;', f'v.u = ({LIFE} - v.pt) * 20;']
        self.anim = {}

    def part(self, p, frames, pick='0', lit=False, show='1'):
        """One drawn part: its texture pictures and which one shows (a formula giving the number)."""
        self.parts[p] = dict(bones=[], frames=frames, pick=pick, lit=lit, show=show, vis=[])
        return self

    def bone(self, p, name, parent=None, pivot=(0, 0, 0), rot=None, cubes=(), pos=None, turn=None, scale=None):
        """pivot, rot, pos, turn in toolkit space (x to her right). The three moving ones are formulas or numbers."""
        b = {'name': f'{p}_{name}', 'pivot': [r3(-pivot[0]), r3(pivot[1]), r3(pivot[2])]}
        if parent is not None:
            b['parent'] = f'{p}_{parent}'
        if rot is not None and np.abs(rot).max() > 1e-6:
            b['rotation'] = [r3(-rot[0]), r3(-rot[1]), r3(rot[2])]
        if cubes:
            b['cubes'] = [{**c, 'origin': [r3(c['origin'][k] + b['pivot'][k]) for k in range(3)]} for c in cubes]
        self.parts[p]['bones'].append(b)
        flip = lambda v, f: [(-x if s else x) if not isinstance(x, str) else (f'-({x})' if s else x) for x, s in zip(v, f)]
        a = {}
        if pos is not None:
            a['position'] = flip(pos, (1, 0, 0))
        if turn is not None:
            a['rotation'] = flip(turn, (1, 1, 0))
        if scale is not None:
            a['scale'] = scale
        if a:
            self.anim[b['name']] = {k: [r3(x) if not isinstance(x, str) else x for x in v] if isinstance(v, list) else v for k, v in a.items()}

    def hide(self, p, pattern, when):
        self.parts[p]['vis'].append({f'{p}_{pattern}': when})

    def faces(self, p):
        return sum(len(c['uv']) for b in self.parts[p]['bones'] for c in b.get('cubes', []))

    def write(self, out, folder='v2'):
        n = self.name
        ent = {'identifier': f'hel_weapons:{n}', 'materials': {'default': 'entity_alphatest'}, 'textures': {}, 'geometry': {},
               'animations': {'go': f'{AID}{n}'}, 'scripts': {'initialize': self.init, 'pre_animation': self.pre, 'animate': ['go']},
               'render_controllers': []}
        rcs = {}
        for p, d in self.parts.items():
            h, w = d['frames'][0].shape[:2]
            out[f'models/entity/hel_weapons/{folder}/{n}.{p}.geo.json'] = dumps({'format_version': '1.12.0', 'minecraft:geometry': [{
                'description': {'identifier': f'{GID}{n}.{p}', 'texture_width': w, 'texture_height': h, 'visible_bounds_width': self.bounds[0],
                                'visible_bounds_height': self.bounds[1], 'visible_bounds_offset': [0, 2, 0]}, 'bones': d['bones']}]})
            ent['geometry'][p] = f'{GID}{n}.{p}'
            names, seen = [], {}
            for f in d['frames']:
                blob = png(f)
                if blob not in seen:
                    seen[blob] = f'{p}{len(seen)}'
                    path = f'textures/entity/hel_weapons/{folder}/{n}/{seen[blob]}'
                    out[path + '.png'] = blob
                    ent['textures'][seen[blob]] = path
                names.append('Texture.' + seen[blob])
            rc = {'geometry': f'Geometry.{p}', 'materials': [{'*': 'Material.default'}]}
            if len(names) > 1:
                rc['arrays'] = {'textures': {f'Array.{p}': names}}
                rc['textures'] = [f'Array.{p}[{d["pick"]}]']
            else:
                rc['textures'] = [names[0]]
            if d['vis']:
                rc['part_visibility'] = [{'*': True}, *d['vis']]
            if not d['lit']:
                rc['ignore_lighting'] = True
            rcs[f'{RID}{n}.{p}'] = rc
            ent['render_controllers'].append(f'{RID}{n}.{p}' if d['show'] == '1' else {f'{RID}{n}.{p}': d['show']})
        out[f'render_controllers/hel_weapons_{n}.render_controllers.json'] = dumps({'format_version': '1.10.0', 'render_controllers': rcs})
        out[f'animations/hel_weapons_{n}.animation.json'] = dumps({'format_version': '1.8.0', 'animations': {f'{AID}{n}': {'loop': True, 'bones': self.anim}}})
        out[f'entity/hel_weapons/{n}.entity.json'] = dumps({'format_version': '1.10.0', 'minecraft:client_entity': {'description': ent}})
        return self


def variant(phase, pitch, length):
    """The number the server sends (HEL-Weapons: fx/ScytheFx.variant)."""
    return phase * 1000000 + int(round((pitch + 90) * 5)) * 1000 + int(round(length))


def solid(cells, col, pal):
    """A small texture with one flat colour per cell (2 x 2), side cells a row."""
    side = 4
    while (side // 2) ** 2 < cells:
        side *= 2
    im = np.zeros((side, side, 4), np.uint8)
    for j, c in enumerate(col):
        if c is None:
            continue
        y, x = divmod(j, side // 2)
        im[y * 2:y * 2 + 2, x * 2:x * 2 + 2] = (*pal[c], 255)
    return im


def cell(j, cells):
    side = 4
    while (side // 2) ** 2 < cells:
        side *= 2
    y, x = divmod(j, side // 2)
    return x * 2 + .5, y * 2 + .5, 1, 1
