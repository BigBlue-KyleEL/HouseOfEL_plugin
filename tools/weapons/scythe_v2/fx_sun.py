"""The flat eclipse of the transformation: one picture that turns to every viewer by itself."""
import numpy as np

from core import AID, GID, RID, cube, dumps, png, r3, tkey
from fx_eclipse import S, eclipse_at

T0, T1 = 13, 51


def write(out, name, size, rise, up):
    """The carrier stands at the eclipse's final place, yaw 0. rise: (ticks, heights) in pixels. up: also tilts to the viewer."""
    n, f = f'v2_{name}', 'textures/entity/hel_weapons/v2/v2_sun/'
    frames, seen, tex = [], {}, {}
    ts = np.arange(T0, T1, 1.)
    for t in ts:
        im = eclipse_at(float(t) + .5)[0]
        blob = png(im)
        if blob not in seen:
            seen[blob] = f'sun{len(seen)}'
            out[f + seen[blob] + '.png'] = blob
            tex[seen[blob]] = f + seen[blob]
        frames.append('Texture.' + seen[blob])
    big = S * size * 1.1
    k = np.arange(T0, T1 + .1, .5)
    z = [eclipse_at(float(min(t, T1 - .01)))[1] / 1.1 for t in k]
    life = lambda t: tkey(t - T0)
    anim = {'loop': 'hold_on_last_frame', 'animation_length': r3((T1 - T0) / 20, 4), 'bones': {
        'sun_at': {'position': {life(t): [0, r3(y, 2), 0] for t, y in rise if t >= T0}},
        'sun_face': {'rotation': ['q.camera_rotation(0)' if up else 0, 'q.camera_rotation(1)', 0], 'scale': {life(t): r3(v) for t, v in zip(k, z)}}}}
    out[f'models/entity/hel_weapons/v2/{n}.geo.json'] = dumps({'format_version': '1.12.0', 'minecraft:geometry': [{
        'description': {'identifier': f'{GID}{n}', 'texture_width': S, 'texture_height': S, 'visible_bounds_width': 40, 'visible_bounds_height': 40,
                        'visible_bounds_offset': [0, 0, 0]},
        'bones': [{'name': 'sun_at', 'pivot': [0, 0, 0]}, {'name': 'sun_face', 'parent': 'sun_at', 'pivot': [0, 0, 0],
                                                         'cubes': [cube((0, 0, 0), (big, big, 0), {'south': (0, 0, S, S)})]}]}]})
    out[f'animations/hel_weapons_{n}.animation.json'] = dumps({'format_version': '1.8.0', 'animations': {f'{AID}{n}': anim}})
    out[f'render_controllers/hel_weapons_{n}.render_controllers.json'] = dumps({'format_version': '1.10.0', 'render_controllers': {f'{RID}{n}': {
        'geometry': 'Geometry.sun', 'materials': [{'*': 'Material.default'}], 'arrays': {'textures': {'Array.sun': frames}},
        'textures': [f'Array.sun[math.clamp(math.floor(q.life_time * 20), 0, {len(frames) - 1})]'], 'ignore_lighting': True}}})
    out[f'entity/hel_weapons/{n}.entity.json'] = dumps({'format_version': '1.10.0', 'minecraft:client_entity': {'description': {
        'identifier': f'hel_weapons:{n}', 'materials': {'default': 'entity_alphatest'}, 'textures': tex, 'geometry': {'sun': f'{GID}{n}'},
        'animations': {'go': f'{AID}{n}'}, 'scripts': {'animate': ['go']}, 'render_controllers': [{f'{RID}{n}': f'q.life_time < {r3((T1 - T0) / 20)}'}]}}})


def both(out):
    write(out, 'sun_o', 1.24, [(t, float(np.interp(t, [13, 24, 41, 46], [-34, 0, 3, 0]))) for t in (13, 24, 41, 46)], False)
    write(out, 'sun_h', 2.5, [(13, -12), (20, -12), (34, 0)], True)
