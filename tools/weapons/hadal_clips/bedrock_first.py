"""Kyle's Hadal Knell in his own view on BEDROCK, every move (port_spike_packs.py calls build). Same clips as the client mod's
(build_first.py): his two arms, the anchor, the chain between his fists.

What Bedrock can and cannot do, and what follows from it:
  - while he holds a thing the game hides his own arm, and a pack cannot get at his skin: so the arms here belong to the
    weapon, a diver's gloves and sleeves, the same for everybody who holds it
  - everything hangs on 'body', not on the hand: that way Actions & Stuff's arm swing does not carry it off (all our Bedrock
    players use it). Measured with miriyoku's scythe: the eye is at (0, 27.4, 0.7) there, x right, y up, z into the screen
  - which clip runs: his body's clip says so (its timeline sets the two public player variables the scythe uses; FIRST +
    clip number). Standing, walking and running with it the item sees for itself
  - the chain that lies in the world ends at his body's fist, there is no moving it for his eyes alone: a short end hangs from
    the fist he sees, out of the picture, and the world's chain comes up from there
"""
import json
import math
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE), str(HERE.parent)]
import build_first as B1  # noqa: E402

FIRST = 200                                                  # the scythe says 1-19, ducky 1-40, Narashi 101-160
EYE = np.array([0, 27.4, .7])                                # as the files write it
Q = np.diag([-1., 1, -1])                                    # eye space -> the space the file's angles are made in
USE, AT = 'v.fp_melee_spear_use_attachable_rotation_z', 'v.fp_melee_spear_attack_attachable_rotation_z'
CARRY = ('ready', 'idle', 'tip', 'walk', 'run', 'chain_idle', 'chain_walk')
STRIDE = {'walk': 12, 'run': 10, 'chain_walk': 12}
ANCHOR, LINK = .9 * B1.SMALL, .5
DOWN = 14                                                    # the Maw's anchor is drawn for this look; v.wd turns it to where he looks
PIECES, LENGTH = 5, 1.22                                     # between his fists: a chain does not get shorter, it hangs lower
AID, GID, RID = 'animation.hel_weapons.hadal_first.', 'geometry.hel_weapons.hadal_first.', 'controller.render.hel_weapons.hadal_first'
dumps = lambda o: json.dumps(o, separators=(',', ':')).encode()


def r3(v, n=3):
    v = round(float(v), n) + 0.
    return int(v) if v == int(v) else v


def euler(m):
    return np.degrees([np.arctan2(m[2, 1], m[2, 2]), np.arcsin(np.clip(-m[2, 0], -1, 1)), np.arctan2(m[1, 0], m[0, 0])])


def near(e, prev):
    best = None
    for v in (e, np.array([e[0] + 180, 180 - e[1], e[2] + 180])):
        v = prev + ((v - prev + 180) % 360 - 180)
        if best is None or np.abs(v - prev).sum() < np.abs(best - prev).sum():
            best = v
    return best


def thin(rows, tol):
    """Which ticks to keep: every other one a straight line between its neighbours already gives."""
    v, out, a = np.array(rows, float), [0], 0
    while a < len(v) - 1:
        b = a + 1
        while b + 1 < len(v):
            u = np.arange(1, b - a + 1) / (b + 1 - a)
            if np.abs(v[a] + (v[b + 1] - v[a]) * u[:, None] - v[a + 1:b + 1]).max() > tol:
                break
            b += 1
        out.append(b)
        a = b
    return out


def channel(rows, tol):
    rows = np.array(rows, float)
    if np.abs(rows - rows[0]).max() < tol:
        return [r3(x) for x in rows[0]]
    return {f'{i / 20:.2f}': [r3(x) for x in rows[i]] for i in thin(rows, tol)}


# ---------------------------------------------------------------------------------------------------------------- the parts

def along(d, roll=45.):
    """A turn that lays a piece's own y along d."""
    d = B1.unit(d)
    a, v, c = np.array([0, 1., 0]), np.cross([0, 1., 0], d), float(d[1])
    if c < -.9999:
        R = B1.rx(180)
    else:
        k = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
        R = np.eye(3) + k + k @ k / (1 + c)
    return R @ B1.ry(roll)


def hanging(f):
    """The chain from fist to fist and the end that hangs from his right one: [(from, to)]"""
    d = float(np.linalg.norm(f.l - f.r))
    sag = min(.3, max(.05, math.sqrt(max(0, 3 * d * (LENGTH - d) / 8))))
    p = [f.r + (f.l - f.r) * (i / PIECES) + [0, -sag * 4 * i / PIECES * (1 - i / PIECES) - .02, 0] for i in range(PIECES + 1)]
    q = [f.r + v for v in ([0, -.02, 0], [.03, -.27, .02], [.07, -.52, .06], [.13, -.76, .14])]
    return list(zip(p, p[1:])) + list(zip(q, q[1:]))


def standing():
    """The anchor where his body has it (rammed into the ground at the Maw), from his eye while he looks a little down."""
    import build
    out = {}
    for n, c in build.clips().items():
        if not n.startswith('maw_'):
            continue
        rows = []
        for p in c.poses:
            if p.a is None:
                rows.append(None)
                continue
            R, t = p.world()['rightArm']
            m = .9375 / 16
            look = B1.rx(DOWN)
            rows.append((look @ (((R @ p.o + t) * m) - [0, 1.62, 0]), look @ R @ p.a))
        out[n] = rows
    return out


def parts(f, world, item):
    """{bone: (place, turn, size or None)} for one tick, eye space in blocks. size: along y, or 0 = not there."""
    o = {'arm_r': (f.r, B1.matrix(f.right()), 1), 'arm_l': (f.l, B1.matrix(f.left()), 1)}
    if item == 'knell':
        if f.show == B1.WORLD and world is not None:
            o['anchor'] = (*world, .8 / ANCHOR * .9375)
        else:
            o['anchor'] = (f.a, B1.matrix(f.q), 1 if f.show == B1.OWN else 0)
    else:
        for i, (a, b) in enumerate(hanging(f)):
            o[f'c{i}'] = ((a + b) / 2, along(b - a), np.linalg.norm(b - a) * 2 * 1.04)
    return o


def base(cs, item):
    """The turn each part has at rest. The clips only say how far from it, so that blending two of them goes the short way."""
    return {b: Q @ R for b, (_, R, _) in parts(cs['ready' if item == 'knell' else 'chain_idle'].frames[0], None, item).items()}


def turn(R, prev):
    """-> (angles so far, as the file writes them)"""
    e = near(euler(R), prev)
    return e, e * [-1, -1, 1]


def clip(c, item, rest, world):
    rows = {}
    prev = {b: np.zeros(3) for b in rest}
    last = {}
    for i, f in enumerate(c.frames):
        w = world.get(c.name)
        for b, (p, R, k) in parts(f, w[min(i, len(w) - 1)] if w else None, item).items():
            if k == 0 and b in last:                         # gone: it stays where it was, at no size
                p, R = last[b]
            last[b] = p, R
            B = rest[b]
            prev[b], e = turn(B.T @ Q @ R, prev[b])
            q = B.T @ Q @ np.asarray(p, float) * 16 * [-1, 1, 1]
            rows.setdefault(b, []).append((e, q, [1, k, 1] if b[0] == 'c' else [k] * 3))
    bones = {}
    for b, r in rows.items():
        e, p, k = (np.array([x[i] for x in r], float) for i in range(3))
        bones[b] = {'rotation': channel(e, .35), 'position': channel(p, .025)}
        if np.abs(k - 1).max() > 1e-6:
            jump = {}
            if b[0] == 'c':
                bones[b]['scale'] = channel(k, .012)
            else:                                            # there or not there: no growing
                for i, x in enumerate(k):
                    if i == 0 or np.abs(x - k[i - 1]).max() > 1e-6:
                        v = [r3(y) for y in x]
                        jump[f'{i / 20:.2f}'] = v if i == 0 else {'pre': [r3(y) for y in k[i - 1]], 'post': v}
                bones[b]['scale'] = jump if len(jump) > 1 else next(iter(jump.values()))
    return {'loop': True if c.loop else 'hold_on_last_frame', 'animation_length': r3(max(c.ticks, 1) / 20, 4), 'bones': bones}


# ------------------------------------------------------------------------------------------------------------- the pictures

def sleeve():
    """4 x 12 px a side, four sides and the fist's end: a diver's rubber glove, a brass cuff with bolts, a dark oilskin sleeve."""
    from PIL import Image
    im = Image.new('RGBA', (20, 12))
    rubber = [(38, 44, 48), (46, 53, 57), (56, 64, 68), (68, 77, 80)]
    brass = [(112, 74, 30), (150, 102, 42), (188, 136, 62), (222, 176, 96)]
    skin = [(27, 52, 66), (33, 62, 78), (40, 73, 90), (49, 86, 104)]
    n = lambda x, y, s: (math.sin(x * 12.9898 + y * 78.233 + s * 37.719) * 43758.5453) % 1
    for side in range(5):
        for x in range(4):
            for y in range(12 if side < 4 else 4):           # y 0 = the fist's end
                v = n(x + side * 4, y, 3)
                if side == 4 or y < 4:
                    c = rubber[min(3, int(v * 2.2) + (1 if side in (0, 4) else 0))]
                    if side < 4 and y == 0 and x in (1, 3):
                        c = rubber[0]                        # between the fingers
                elif y < 6:
                    c = brass[min(3, int(v * 1.6) + (2 if y == 4 else 0))]
                    if y == 5 and x == 1:
                        c = brass[3]
                else:
                    c = skin[min(3, int(v * 2.4) + (1 if side == 0 else 0))]
                    if (y + x) % 5 == 0:
                        c = skin[0]                          # a fold
                im.putpixel((side * 4 + x, y), (*c, 255))
    return im


def shapes():
    import make_anchor3d as a3
    a3.SHAPES.setdefault('chain2', lambda: {k: v for k, v in a3.chain_voxels().items() if -4 <= k[1] < 4})   # two links
    return a3


def atlas():
    """anchor 64 x 64, right of it chain 32 x 32 and the sleeve under that."""
    from PIL import Image
    a3 = shapes()
    im = Image.new('RGBA', (96, 64))
    im.paste(a3.texture('anchor'), (0, 0))
    im.paste(a3.texture('chain2'), (64, 0))
    im.paste(sleeve(), (64, 32))
    return im


def cubes(shape, k, at):
    """make_anchor3d's cubes, k times as big (k: one number or one per axis), their picture at {@code at}."""
    a3 = shapes()
    k = np.ones(3) * k
    out = []
    for c in a3.bedrock_geometry(shape, 'x')['minecraft:geometry'][0]['bones'][0]['cubes']:
        uv = {f: {'uv': [u['uv'][0] + at[0], u['uv'][1] + at[1]], 'uv_size': u['uv_size']} for f, u in c['uv'].items()}
        out.append({'origin': [r3(c['origin'][i] * k[i] + EYE[i], 4) for i in range(3)], 'size': [r3(c['size'][i] * k[i], 4) for i in range(3)], 'uv': uv})
    return out


def arm_cube():
    u = lambda i, h=12: {'uv': [64 + 4 * i, 32], 'uv_size': [4, h]}
    return [{'origin': [r3(EYE[0] - 2), r3(EYE[1] - 1.2), r3(EYE[2] - 2)], 'size': [4, 12, 4],
             # the fist is the lower end: the picture's first row
             'uv': {**{f: {'uv': [64 + 4 * i, 44], 'uv_size': [4, -12]} for i, f in enumerate(('north', 'east', 'south', 'west'))}, 'down': u(4, 4), 'up': u(4, 4)}}]


def geometry(item, rest):
    e = [r3(x) for x in EYE]
    b = [{'name': 'held', 'pivot': [0, 24, 0], 'binding': "'body'"}, {'name': 'sway', 'parent': 'held', 'pivot': e}]
    if item == 'knell':
        b.append({'name': 'stand', 'parent': 'sway', 'pivot': e})
    for n in rest:
        b.append({'name': n + '_at', 'parent': 'stand' if n == 'anchor' else 'sway', 'pivot': e})
        shape = arm_cube() if n.startswith('arm') else cubes('anchor', ANCHOR, (0, 0)) if n == 'anchor' else cubes('chain2', (LINK, 1, LINK), (64, 0))
        b.append({'name': n, 'parent': n + '_at', 'pivot': e, 'cubes': shape})
    return {'format_version': '1.16.0', 'minecraft:geometry': [{'description': {'identifier': GID + item, 'texture_width': 96, 'texture_height': 64,
            'visible_bounds_width': 8, 'visible_bounds_height': 8, 'visible_bounds_offset': [0, 1.5, 0]}, 'bones': b}]}


# ----------------------------------------------------------------------------------------------------------------- the item

def table(var, d, other):
    ks = sorted(d)

    def go(a):
        if len(a) == 1:
            return f'({var} == {a[0]} ? {d[a[0]]} : {other})'
        m = len(a) // 2
        return f'({var} < {a[m]} ? {go(a[:m])} : {go(a[m:])})'
    return go(ks)


def scripts(cs, ids, item, plays):
    ln = {i: '99' if plays[n] == 2 else f'{cs[n].ticks / 20 + (4.6 if cs[n].loop else .35):g}' for n, i in ids.items() if n not in CARRY}
    o = 'c.owning_entity->'
    if item == 'knell':
        stay = f"(v.go > 0.5 ? ({o}q.is_sprinting ? {ids['run']} : {ids['walk']}) : (v.i1 == {ids['idle']} && v.go < 0.1 ? {ids['idle']} : {ids['ready']}))"
    else:
        stay = f"(v.go > 0.5 ? {ids['chain_walk']} : {ids['chain_idle']})"
    time = {}
    for n, i in ids.items():
        L = cs[n].ticks / 20
        t = 'v.now' if n in CARRY else '(v.now - v.s)'
        time[i] = (f'math.mod({o}q.modified_distance_moved * {38.17 / 360 * STRIDE[n] / 20:.5f}, {L:g})' if n in STRIDE else
                   f'math.mod({t}, {L:g})' if cs[n].loop else f'math.min({t}, {L:g})')
    return [
        f'v.fp = c.is_first_person && {o}q.is_local_player ? 1 : 0; v.now = {o}q.life_time; v.dt = math.min(q.delta_time * 20, 1);',
        f'v.i1 = ({o}{USE} ?? 0) - {FIRST}; v.s1 = {o}{AT} ?? 0;',
        # how much he walks, 0 to 1, a little late
        f'v.go = v.go + (({o}q.modified_move_speed > 0.1 ? 1 : 0) - v.go) * math.min(1, v.dt * 0.35);',
        f"v.ok = v.i1 > 0 && v.i1 <= {max(ids.values())} && v.now >= v.s1 - 0.1 && v.now - v.s1 < {table('v.i1', ln, '0')};",
        f'v.k = v.ok ? v.i1 : {stay}; v.ks = v.ok ? v.s1 : 0;',
        # the one before fades out where it stood; the same loop sent again is no new clip
        f"(v.k != v.n || (v.ok && v.ks > v.s + 0.05 && !{table('v.k', {i: '1' for n, i in ids.items() if cs[n].loop}, '0')})) ? {{ v.o = v.n; v.ot = v.t; v.w = (v.n == 0 || v.o == v.k) ? 1 : 0; v.n = v.k; }};",
        'v.s = v.ks; v.w = math.min(1, v.w + v.dt / 3);',
        f"v.t = {table('v.n', time, '0')};",
        # its weight: it sinks when he lands and floats when he falls (two dampened springs, as in the client mod)
        f'v.vy = math.clamp(({o}q.vertical_speed ?? 0) / 20, -2, 2);',
        '(v.vy > -0.02 && v.fell < -0.25) ? { v.dv = v.dv - math.min(0.11, -v.fell * 0.13); };',
        'v.fell = v.vy > -0.02 ? 0 : math.min(v.fell, v.vy);',
        'v.dv = v.dv + ((math.clamp(-v.vy * 0.16, -0.07, 0.10) - v.d) * 0.30 - v.dv * 0.42) * v.dt; v.d = math.clamp(v.d + v.dv * v.dt, -0.25, 0.15);',
        # a move that is already running when the item appears (a catch): the anchor does not come up from below first
        'v.up = v.ok ? 1 : math.min(1, v.up + v.dt / 8);',
        *([f"v.wd = {table('v.n', stands(cs, ids), '0')} ? {o}q.target_x_rotation - {DOWN} : 0;"] if item == 'knell' else []),
    ]


def stands(cs, ids):
    """{clip number: while the anchor stands in the world}"""
    out = {}
    for n, i in ids.items():
        on = [k for k, f in enumerate(cs[n].frames) if f.show == B1.WORLD]
        if on:
            assert on == list(range(on[0], on[-1] + 1)), n
            out[i] = f'(v.t >= {r3(on[0] / 20)} && v.t < {r3((on[-1] + 1) / 20) if on[-1] < len(cs[n].frames) - 1 else 99})'
    return out


INIT = 'v.n = 0; v.o = 0; v.s = 0; v.t = 0; v.ot = 0; v.w = 1; v.go = 0; v.d = 0; v.dv = 0; v.fell = 0; v.up = {up}; v.wd = 0;'
KNELL = [*CARRY[:5], 'heave', 'heave_hold', 'catch', 'heavy_bash', 'heavy_bash_walk', 'maw_open', 'maw_haul', 'maw_slam', 'maw_rise', 'lightning', 'bell_plant']


def build(out):
    """Adds first person to the two items (hadal_knell, hadal_chain); how others see them stays exactly as it is."""
    import build as B3
    import io
    cs, plays = B1.clips(), {n: B3.TABLE[n][0] for n in B3.TABLE}
    ids = {n: i + 1 for i, n in enumerate(cs)}
    tp = json.loads(out['animations/hel_weapons_tp.animation.json'])
    for n, i in ids.items():                                 # his body's clip tells the item which one runs, and since when
        t = tp['animations']['animation.hel_weapons.tp.hadal_' + n].setdefault('timeline', {})
        k = next(iter(t), '0.0')
        t[k] = f'{USE} = {FIRST + i}; {AT} = q.life_time;' + (' ' + t[k] if k in t else '')
    out['animations/hel_weapons_tp.animation.json'] = dumps(tp)
    b = io.BytesIO()
    atlas().save(b, 'PNG')
    tex = 'textures/entity/hel_weapons/hadal/first'
    out[tex + '.png'] = b.getvalue()
    world = standing()
    out['render_controllers/hel_weapons_hadal_first.render_controllers.json'] = dumps({'format_version': '1.10.0', 'render_controllers': {RID: {
        'geometry': 'Geometry.first', 'materials': [{'*': 'Material.default'}], 'textures': ['Texture.first']}}})
    for item, names in (('knell', KNELL), ('chain', [n for n in cs if n not in CARRY[:5] and n not in ('heave', 'heave_hold')])):
        rest = base(cs, item)
        f = f'attachables/hel_weapons/hadal/hadal_{item}.json'
        a = json.loads(out[f])
        d = a['minecraft:attachable']['description']
        g = f'models/entity/hel_weapons/hadal/hadal_{item}_held.geo.json'
        held = json.loads(out[g])                            # the old guess at first person goes
        G = held['minecraft:geometry'][0]
        G['bones'] = [x for x in G['bones'] if not x['name'].startswith('fp')]
        out[g] = dumps(held)
        third = json.loads(out[f'animations/hel_weapons_hadal_{item}.animation.json'])
        third['animations'] = {k: v for k, v in third['animations'].items() if k.endswith('.third')}
        for v in third['animations'].values():
            v['bones'].pop('fp', None)
        out[f'animations/hel_weapons_hadal_{item}.animation.json'] = dumps(third)
        anims = {AID + item + '.rest': {'loop': True, 'bones': {
            'sway': {'position': [0, 'v.d * 16 - 17 * (1 - v.up) * (1 - v.up)', 0], 'rotation': ['v.d * -40', 0, 0]},
            **({'stand': {'rotation': ['v.wd', 0, 0]}} if item == 'knell' else {}),
            **{n + '_at': {'rotation': [r3(x) for x in euler(R) * [-1, -1, 1]]} for n, R in rest.items()}}}}
        use, play = {'third': d['animations']['third'], 'rest': AID + item + '.rest'}, [{'third': '!v.fp'}, {'rest': 'v.fp'}]
        mine = {n: ids[n] for n in names}
        for n in names:
            c = clip(cs[n], item, rest, world)
            c['anim_time_update'] = f'v.n == {ids[n]} ? v.t : v.ot'
            anims[f'{AID}{item}.{n}'] = c
            use[n] = f'{AID}{item}.{n}'
            play.append({n: f'v.fp ? (v.n == {ids[n]} ? v.w : (v.o == {ids[n]} ? 1 - v.w : 0)) : 0'})
        out[f'animations/hel_weapons_hadal_first_{item}.animation.json'] = dumps({'format_version': '1.8.0', 'animations': anims})
        out[f'models/entity/hel_weapons/hadal/first_{item}.geo.json'] = dumps(geometry(item, rest))
        d['geometry']['first'] = GID + item
        d['textures']['first'] = tex
        d['animations'] = use
        d['scripts'] = {'initialize': [INIT.replace('{up}', '0' if item == 'knell' else '1')], 'pre_animation': scripts(cs, mine, item, plays), 'animate': play}
        d['render_controllers'] = [{'controller.render.item_default': '!v.fp'}, {RID: 'v.fp'}]
        out[f] = dumps(a)
    return ids
