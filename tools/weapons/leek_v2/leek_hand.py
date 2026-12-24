"""The plain items of leek_java.py, for Java players without the client mod."""
import json

import numpy as np

import java_bake
import view
from core import dumps, png
from java_bake import Sheet, model
from leek_java import pieces


def see_through(sheet, tex, uv):
    """java_bake.texel for the hologram: keeps how faint it is."""
    h, w = tex.shape[:2]
    u, v, du, dv = uv[0] * w, uv[1] * h, uv[2] * w, uv[3] * h
    x, y0, y1 = int(min(u, u + du)), int(np.floor(min(v, v + dv) + .01)), int(np.ceil(max(v, v + dv) - .01))
    c = tex[y0:max(y1, y0 + 1), x:x + 1].repeat(2, 1).copy()
    c[..., 3] = (c[..., 3] * .42).astype(np.uint8)               # the game shows several of its layers at once: seen in game, not worked out
    return sheet.put(c), .5, v - y0, 1.5, v + dv - y0


def in_hand(files):
    """The plain item for whoever has no client mod: the leek as it lies in his hand in the resting pose, no moving leaves; in Aura
    Mode with the hologram round it. Quaver as a model of his own, for a display on his head or beside him."""
    pk, out = view.Pack({p: b for p, b in files.items() if 'leek' in p or 'ducky' in p}), {}
    A, V = 'assets/hel_weapons/', 'item/ducky/v2/'
    ids = {n[len('animation.hel_weapons.tp.ducky_'):]: int(c['timeline']['0.0'].split('= ')[1].split(';')[0])
           for n, c in json.loads(files['animations/hel_weapons_tp.animation.json'])['animations'].items() if '.ducky_' in n and 'timeline' in c}

    def drawn(form, fp):
        own = {'q': {'life_time': 5., 'mark_variant': 0., 'is_local_player': float(fp), 'modified_distance_moved': 0.},
               'v': {'fp_melee_spear_use_attachable_rotation_z': float(ids[form + '_ready']), 'fp_melee_spear_attack_attachable_rotation_z': 5.}}
        e = {'v': {}, 'c': {'is_first_person': float(fp), 'owning_entity': own, 'item_slot': 'main_hand'}, 'q': {'delta_time': 1.}}
        return view.draw_list(pk, pk.att[f'hel_weapons:ducky_{form}_v2'], e, 5.)

    def write(name, xs, show, faint=False):
        sheet, bad = Sheet(), []
        if faint:
            keep, java_bake.texel = java_bake.texel, see_through
        try:
            ps = pieces(sheet, xs, bad)
        finally:
            if faint:
                java_bake.texel = keep
        lo, hi = np.min([c - np.linalg.norm(n) / 2 for c, n, *_ in ps], 0), np.max([c + np.linalg.norm(n) / 2 for c, n, *_ in ps], 0)
        mid, scale = ((lo + hi) / 2).round(2), max(round(float((hi - lo).max()) / 2 / 23.8, 3), .25)
        im, at = sheet.pack()
        out[f'{A}textures/{V}{name}.png'] = png(im)
        out[f'{A}models/{V}{name}.json'] = dumps(model(ps, at, (im.shape[1], im.shape[0]), scale, f'hel_weapons:{V}{name}', mid, show(mid, scale)))
        return mid, scale
    hand = lambda m, z: {k: {'rotation': [90, 0, 0], 'translation': [float(m[0]), float(-m[2]), float(m[1]) - 24], 'scale': [z] * 3} for k in ('thirdperson_righthand', 'thirdperson_lefthand')}
    # in his own view the files are turned round (held.py, Q) and measured from the eye at 27.4
    eye = lambda m, z: {'firstperson_righthand': {'rotation': [0, 180, 0], 'translation': [round(float(-m[0] - 8.96), 2), round(float(m[1] - 27.4 + 8.32), 2), round(float(-m[2] - .7 + 11.52), 2)], 'scale': [z] * 3}}
    ref, sizes = lambda n: {'type': 'minecraft:model', 'model': f'hel_weapons:{V}{n}'}, {}
    kind = lambda x: x[5].rsplit('.', 1)[-1]
    for form, bird in (('leek', 'quaver'), ('aura', 'angel')):
        d, own = drawn(form, False), drawn(form, True)
        write(form, [x for x in d if kind(x) == form], hand)
        write(form + '_own', [x for x in own if kind(x) == form], eye)
        parts = [ref(form)]
        if form == 'aura':
            write('hologram', [x for x in d if kind(x) == 'holo'], hand, True)
            parts.append(ref('hologram'))
        q = [x for x in d if kind(x) == bird]
        mid = np.concatenate([x[0] for x in q]).reshape(-1, 3)
        foot = np.array([(mid[:, 0].min() + mid[:, 0].max()) / 2, mid[:, 1].min(), (mid[:, 2].min() + mid[:, 2].max()) / 2])
        q = [(x[0] - foot, *x[1:6], [(c - foot, f) for c, f in x[6]]) for x in q]
        m, z = write(bird, q, lambda m, z: None)
        sizes[bird] = {'scale': z, 'middle': [round(float(v), 2) for v in m]}
        out[f'{A}items/fx/v2/leek_{bird}.json'] = dumps({'model': ref(bird)})
        flat = {'type': 'minecraft:model', 'model': f'hel_weapons:{V}{form}_icon'}
        out[f'{A}models/{V}{form}_icon.json'] = dumps({'parent': 'minecraft:item/generated', 'textures': {'layer0': f'hel_weapons:{V}{form}_icon'}})
        out[f'{A}textures/{V}{form}_icon.png'] = files[f'textures/items/hel_weapons/ducky/{form}_v2.png']
        out[f'{A}items/ducky_{form}_v2.json'] = dumps({'model': {'type': 'minecraft:select', 'property': 'minecraft:display_context', 'cases': [
            {'when': ['gui', 'on_shelf', 'fixed', 'ground'], 'model': flat}, {'when': ['firstperson_righthand', 'firstperson_lefthand'], 'model': ref(form + '_own')}],
            'fallback': parts[0] if len(parts) == 1 else {'type': 'minecraft:composite', 'models': parts}}})
    return out, sizes
