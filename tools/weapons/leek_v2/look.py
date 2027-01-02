"""Draws what the Bedrock files show, with our own reader of the game's formulas (scythe_v2/view.py): an offline check, not the
game. look.py <pickle or mcpack> <picture.png> <cols> <clip:tick[:view[:mode]]> ...   view: t (seen by others) / f (his own)"""
import json
import pickle
import sys
import zipfile
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / 'scythe_v2'))
import view  # noqa: E402
from core import rot  # noqa: E402
from view_rig import play  # noqa: E402
from PIL import Image, ImageDraw  # noqa: E402

PIVOT = {'root': (0, 0, 0), 'waist': (0, 12, 0), 'body': (0, 24, 0), 'head': (0, 24, 0), 'rightArm': (5, 22, 0), 'leftArm': (-5, 22, 0), 'rightLeg': (1.9, 12, 0), 'leftLeg': (-1.9, 12, 0), 'rightItem': (6, 15, 1)}
PARENT = {'waist': 'root', 'body': 'waist', 'head': 'body', 'rightArm': 'body', 'leftArm': 'body', 'rightLeg': 'root', 'leftLeg': 'root', 'rightItem': 'rightArm'}
BOX = {'head': ((-4, 24, -4), (4, 32, 4), (214, 170, 140)), 'body': ((-4, 12, -2), (4, 24, 2), (70, 90, 120)), 'rightArm': ((4, 12, -2), (8, 24, 2), (200, 150, 120)), 'leftArm': ((-8, 12, -2), (-4, 24, 2), (200, 150, 120)),
       'rightLeg': ((-.1, 0, -2), (3.9, 12, 2), (50, 60, 90)), 'leftLeg': ((-3.9, 0, -2), (.1, 12, 2), (50, 60, 90))}


FULL = '--full' in sys.argv
CAM = [(-26, 30, -52), (4, 24, 0), 52]


def load(p):
    if p.endswith('.pickle'):
        d = pickle.load(open(p, 'rb'))
        return {**d['full' if FULL else 'bedrock'], **{k: v for k, v in d['bedrock'].items() if 'v2_leek' not in k}} if 'bedrock' in d else d
    z = zipfile.ZipFile(p)
    return {n: z.read(n) for n in z.namelist() if 'leek' in n or 'ducky' in n or 'hel_weapons_tp' in n}


class Look:
    def __init__(self, files):
        self.pk = view.Pack({p: b for p, b in files.items() if 'leek' in p or 'ducky' in p or 'hel_weapons_tp' in p})
        self.tp = json.loads(files['animations/hel_weapons_tp.animation.json'])['animations']
        a = json.loads(files['animations/hel_weapons_tp.animation.json'])['animations']
        self.ids = {n[len('animation.hel_weapons.tp.ducky_'):]: int(c['timeline']['0.0'].split('= ')[1].split(';')[0]) for n, c in a.items() if '.ducky_' in n and 'timeline' in c}
        self.bind = {}
        for v in 'tf':
            for b in json.loads(files[f'models/entity/hel_weapons/leek/held_{v}.geo.json'])['minecraft:geometry'][0]['bones']:
                if 'binding' in b:
                    self.bind[v, b['name']] = b['binding']
                elif 'parent' in b:
                    self.bind[v, b['name']] = self.bind[v, b['parent']]

    def body(self, clip, t):
        a = self.tp['animation.hel_weapons.tp.ducky_' + clip]['bones']
        env = {'q': {'target_x_rotation': 0., 'target_y_rotation': 0.}, 'v': {'is_first_person': 0.}, 'this': 0.}
        W = {}
        for b in PIVOT:
            c, pv = a.get(b, {}), np.array(PIVOT[b], float)
            r = view.channel(c['rotation'], t / 20, env) if 'rotation' in c else np.zeros(3)
            p = view.channel(c['position'], t / 20, env) if 'position' in c else np.zeros(3)
            R = rot(r * [-1, -1, 1])
            T = pv + p * [-1, 1, 1] - R @ pv
            if b in PARENT:
                A = W[PARENT[b]]
                R, T = A[0] @ R, A[0] @ T + A[1]
            W[b] = (R, T)
        return W

    def item(self, clip, t, fp=False, form=None, how='clip', before=0):
        """The faces of the item in its own space. how: clip = the body clip told it, mark = only the server's number did."""
        i = self.ids[clip]
        form = form or ('aura' if clip.startswith(('aura', 'sonic', 'chop', 'to_leek', 'return', 'guard')) else 'leek')
        d = self.pk.att[f'hel_weapons:ducky_{form}_v2']
        own = {'q': {'life_time': 5 + t / 20, 'mark_variant': 0. if how == 'clip' else float(i + 64), 'is_local_player': 1. if fp else 0., 'modified_distance_moved': 0.},
               'v': {'fp_melee_spear_use_attachable_rotation_z': float(i) if how == 'clip' else 0., 'fp_melee_spear_attack_attachable_rotation_z': 5.}}
        if clip.endswith(('walk', 'run')):
            own['q']['modified_distance_moved'] = t * (.8634 if clip.endswith('walk') else 1.)
        e = {'v': {}, 'c': {'is_first_person': 1. if fp else 0., 'owning_entity': own, 'item_slot': 'main_hand'}, 'q': {'delta_time': 1.}}
        o = view.draw_list(self.pk, d, e, 5 + t / 20)
        self.on = e['v'].get('on', 0)                             # who carries Quaver just now
        return o

    def shot(self, clip, t, v='t', fx=(), **k):
        """fx: [(effect, the clip's tick it starts on)]"""
        o = self.item(clip, t, v == 'f', **k)
        if v == 'f':
            s = view.Shot((0, 27.4, -.7), 180, 0, 70, w=480, h=300)
            s.draw([x for x in o if not x[5].endswith('.holo')])
            return s.image(), s.count
        s = view.Shot.look(*CAM, w=480, h=360)
        for n, t0 in fx:
            if t >= t0:
                s.draw([x[:5] for x in play(self.pk, 'v2_' + n, lambda _: 0, t - t0 + .01, fps=5)])
        W = self.body(clip, t)
        for b, (lo, hi, col) in BOX.items():
            lo, hi = np.array(lo, float), np.array(hi, float)
            c = lo + view.UNIT * (hi - lo)
            q = np.array([c[ix] for ix, _ in view.F.values()])
            n = np.array([x for _, x in view.F.values()], float)
            tex = np.full((1, 1, 4), 255, np.uint8)
            tex[0, 0, :3] = col
            s.draw([(q @ W[b][0].T + W[b][1], n @ W[b][0].T, np.tile([0, 0, 1, 1.], (6, 1)), tex, False)])
        faces = 0
        for x in o:                                               # each group of bones on what it is bound to
            q, n, uv, tex, bright, name, box = x
            faces += len(q)
            kind = name.rsplit('.', 1)[1]
            on = {'quaver': None, 'angel': None}.get(kind, 'rightItem')
            if on is None:
                on = 'head' if self.on == 1 else 'root'
            R, T = W[on]
            pv = np.array(PIVOT[on], float)
            q = (q - [0, 24, 0] + pv) @ R.T + T
            if kind == 'holo':                                    # see-through: mixed with what is behind, nearest only
                back = s.px.copy()
                z = s.z.copy()
                a = tex.copy()
                a[..., 3] = 255
                s.draw([(q, n @ R.T, uv, a, True)], cull=True)
                m = (s.z != z)[..., None] * float(tex[..., 3].mean() / 255)
                s.px = back * (1 - m) + s.px * m
            else:
                s.draw([(q, n @ R.T, uv, tex, bright)])
        return s.image(), faces


if __name__ == '__main__':
    L = Look(load(sys.argv[1]))
    cols, ims, fx = int(sys.argv[3]), [], []
    for a in sys.argv[4:]:
        if a.startswith('--'):                                    # --cam=x,y,z,lookx,looky,lookz,fov  --fx=effect@tick,...
            k, _, o = a.partition('=')
            if k == '--cam':
                q = [float(x) for x in o.split(',')]
                CAM[:] = [tuple(q[:3]), tuple(q[3:6]), q[6]]
            if k == '--fx':
                fx = [(x.split('@')[0], float(x.split('@')[1])) for x in o.split(',') if x]
            continue
        c, t, *r = a.split(':')
        v = r[0] if r else 't'
        im, n = L.shot(c, float(t), v, fx, **({'how': r[1]} if len(r) > 1 else {}))
        ImageDraw.Draw(im).text((6, 4), f'{a}  {n} faces', fill=(0, 0, 0))
        ims.append(im)
    w, h = max(i.width for i in ims), max(i.height for i in ims)
    o = Image.new('RGB', (w * cols, h * -(-len(ims) // cols)))
    for i, im in enumerate(ims):
        o.paste(im, (i % cols * w, i // cols * h))
    o.save(sys.argv[2])
