"""The new staff on Java and its picture in the inventory (both games).
  hel_weapons:narashi_staff        what she holds: the whole staff in one piece. That is all a player without our mod needs.
  hel_weapons:narashi_staff_parts  the same staff in seven pieces, no hold of its own: the client mod (0.4.7) shows this instead and
                                   moves every piece (NaraStaff). Order: staff, then java_clips.PARTS.
  hel_weapons:fx/nara_own_run/_blow  the bubbles in her own view that belong to a clip (own.py), also for the mod."""
import json
import math

import numpy as np
from PIL import Image

import clips as C
import core as S
import jballs
import view as V
from core import GID

A = 'assets/hel_weapons/'
STAFF = 'hel_weapons:item/narashi/staff_v2'
PARTS = ('crescent', 'lantern', 'bub', 'bubg', 'tas0', 'tas1')
CUT = (-9., 1.)                                               # the picture leaves this much of the plain handle out: a bigger ring in the slot


def front(k=2):
    """The staff from the front, k pixels a unit, the glow of the golden bubble left out."""
    m = C.STAFF
    tex = m.tex[0]
    xs = 9 - (np.arange(int(17 * k)) + .5) / k                 # one looks at her: her right is on the left
    ys = np.array([y for y in 30.5 - (np.arange(int(43 * k)) + .5) / k if not CUT[0] < y < CUT[1]])
    im, near = np.zeros((len(ys), len(xs), 4), np.uint8), np.full((len(ys), len(xs)), 9e9)
    for b in m.boxes:
        if b['bone'] == 'bubg' or 'north' not in b['faces']:
            continue
        a, c = np.minimum(b['a'], b['b']), np.maximum(b['a'], b['b'])
        u0, v0, u1, v1 = b['faces']['north']
        for j in np.where((ys >= a[1]) & (ys < c[1]))[0]:
            for i in np.where((xs >= a[0]) & (xs < c[0]))[0]:
                if a[2] >= near[j, i]:
                    continue
                u, v = u0 + (u1 - u0) * (c[0] - xs[i]) / (c[0] - a[0]), v0 + (v1 - v0) * (c[1] - ys[j]) / (c[1] - a[1])
                t = tex[min(max(int(v), min(v0, v1)), max(v0, v1) - 1), min(max(int(u), min(u0, u1)), max(u0, u1) - 1)]
                if t[3]:
                    im[j, i], near[j, i] = t, a[2]
    return im


def icon():
    im = front()
    y, x = np.where(im[..., 3])
    im = im[y.min():y.max() + 1, x.min():x.max() + 1]
    h, w = im.shape[:2]
    assert h <= 64 and w <= 64, (h, w)
    out = np.zeros((64, 64, 4), np.uint8)                      # a power of two (Bedrock's item atlas)
    out[(64 - h) // 2:(64 - h) // 2 + h, (64 - w) // 2:(64 - w) // 2 + w] = im
    return Image.fromarray(out)


def display():
    """How the one-piece staff is held. Third person: the fist where hers is, upright and a little forward, like the staff before.
    First person: exactly the resting picture of her clip, brought near the hand (that looks the same from the eye)."""
    from make_anchor3d import _hold
    r3 = lambda v: [round(float(x), 3) for x in v]
    R, p = C.frames('ready')[2][0]
    Y = np.diag([-1., 1, -1])
    R, p = Y @ R @ Y, Y @ (p + C.P0 - C.EYE)
    k = .72 * 16 / -p[2]
    at = p * k - np.array([.56, -.52, -.72]) * 16              # the game's own place of a held item
    # the model lies with its origin 8 above the middle's bottom: display turns about the block's middle (8, 8, 8)
    turn = lambda m: np.degrees([math.atan2(-m[1, 2], m[2, 2]), math.asin(np.clip(m[0, 2], -1, 1)), math.atan2(-m[0, 1], m[0, 0])])   # Rx Ry Rz
    first = lambda R, at, sc: {'rotation': r3(turn(R)), 'translation': r3(at + R @ np.array([0, 8., 0]) * sc), 'scale': r3([sc] * 3)}
    third = _hold(-8, 100, 1., out=.4, turn=90)
    d = {'thirdperson_righthand': third, 'firstperson_righthand': first(R, at, C.FS * k),
         'ground': {'rotation': [0, 0, 0], 'translation': [0, 5, 0], 'scale': [.55] * 3},
         'fixed': {'rotation': [0, 180, 0], 'translation': [0, -.6, 0], 'scale': [.55] * 3},
         'head': {'rotation': [0, 0, 0], 'translation': [0, 10, 0], 'scale': [.65] * 3}}
    for h in ('thirdperson', 'firstperson'):
        d[f'{h}_lefthand'] = dict(d[f'{h}_righthand'])
    return d


def build(bedrock, java):
    pic = S.png(np.array(icon()))
    bedrock['textures/items/hel_weapons/narashi/staff.png'] = pic
    java[f'{A}textures/item/narashi/staff_icon.png'] = pic
    java[f'{A}models/item/narashi/staff_icon.json'] = S.dumps({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'hel_weapons:item/narashi/staff_icon'}})
    # the very same faces as Bedrock's model, read back from the finished file
    geo = V.Pack({p: b for p, b in bedrock.items() if p.endswith('narashi/staff_v2_t.geo.json')}).geo[f'{GID}nara_staff.t']
    java[f'{A}textures/item/narashi/staff_v2.png'] = bedrock['textures/entity/hel_weapons/narashi/staff_v2.png']
    for old in ('textures/item/narashi/staff3d.png', 'models/item/narashi/staff3d.json'):
        java.pop(A + old, None)
    whole, ref = [], lambda m: {'type': 'minecraft:model', 'model': m}
    for part in ('staff', *PARTS):
        q, n, uv, pv, r0, par, boxes = geo['t_' + part]
        assert not np.any(r0), part
        els = jballs.elements([(q, n, uv, None, True, None, boxes)], mid=(0, 32, 0), glass=False)   # the origin (her fist) at 8, 0, 8
        for e in els:
            del e['shade_direction_override'], e['light_emission']      # the staff is lit like any item
            assert min(e['from'] + e['to']) >= -16 and max(e['from'] + e['to']) <= 32, (part, e)
        if part != 'bubg':
            whole += els
        java[f'{A}models/item/narashi/staff_v2_{part}.json'] = S.dumps({'textures': {'0': STAFF, 'particle': STAFF}, 'elements': els})
    java[f'{A}models/item/narashi/staff_v2.json'] = S.dumps({'textures': {'0': STAFF, 'particle': STAFF}, 'display': display(), 'elements': whole})
    java[f'{A}items/narashi_staff.json'] = S.dumps({'model': {'type': 'minecraft:select', 'property': 'minecraft:display_context',
        'cases': [{'when': ['gui', 'on_shelf'], 'model': ref('hel_weapons:item/narashi/staff_icon')}], 'fallback': ref(STAFF)}})
    java[f'{A}items/narashi_staff_parts.json'] = S.dumps({'model': {'type': 'minecraft:composite', 'models': [ref(f'{STAFF}_{p}') for p in ('staff', *PARTS)]}})
    # her own bubbles: both are 16 units wide = as big as the mod makes them
    pk = V.Pack({p: b for p, b in bedrock.items() if 'narashi/nara_own' in p})
    geo = pk.geo[f'{GID}nara_own']
    sheets = [np.array(Image.open(__import__('io').BytesIO(bedrock[f'textures/entity/hel_weapons/narashi/nara_own/{i}.png']))) for i in range(4)]
    for bone, name in (('own_r0', 'nara_own_run'), ('own_blow', 'nara_own_blow')):
        q, n, uv, pv, r0, par, boxes = geo[bone]
        jballs.item(java, name, jballs.elements([(q, n, uv, None, True, None, boxes)], scale=1 / 16, mid=C.EYE), sheets)
    return len(whole)


if __name__ == '__main__':
    import sys
    icon().save(sys.argv[1])
