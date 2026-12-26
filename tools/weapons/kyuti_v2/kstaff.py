"""KyutiCorgi's Wind Staff V2 in her hand on Bedrock, moving with her 24 clips: for everyone else (geometry "t") and in her own view
("f", the mirrored model: the wing stays on the outside of the screen). Built like Narashi's staff V2 (narashi_v2/staff.py), which
is on live:
  - ONE bone holds on to the hand and never moves itself; everything that moves hangs under it
  - the body clip tells the staff which clip runs through two variables the game itself declares public, and the number on the
    player (mark_variant) is the backup
  - no "- this" on positions
New here: the pinwheel. It keeps one angle of its own (v.wa) that every clip only speeds up or slows down, so it never jerks."""
import hashlib
import io
import pickle
from pathlib import Path

import numpy as np
from PIL import Image

import kclips as C
from core import AID, GID, RID, dumps, r3

X = C.X
SG_R, SG_P = np.array([-1, -1, 1.]), np.array([-1, 1, 1.])    # how the files write a turn and a shift
USE, AT = 'v.fp_melee_spear_use_attachable_rotation_z', 'v.fp_melee_spear_attack_attachable_rotation_z'
TP = 'animation.hel_weapons.tp.kyuti_'
# ticks a clip takes to come in over the last one: what she does on a press is there at once
SOFT = {**{n: 5 for n in C.NAMES}, **{n: 2 for n in ('gust_a', 'gust_b', 'gust_c', 'breeze_in', 'breeze', 'breeze_out', 'clear', 'whirl', 'plant',
        'eye_start', 'eye', 'eye_throw', 'kite_launch', 'kite_end')}}


def table(var, d, other):
    s = other
    for k, v in reversed(list(d.items())):
        s = f'({var} == {k} ? {v} : {s})'
    return s


def tkey(i):
    return f'{i / 20:.2f}'


def fp_text(v, shift=False):
    """Not in her own view: there the staff has clips of its own."""
    return f'v.is_first_person ? 0 : {v:g}' if shift else f'v.is_first_person ? 0 : ({v:g} - this)'


def channel(A, tol, write, pre=None):
    """Rows per tick -> keys. pre: {tick: the same turn as it was written until then} (clips.jumps)."""
    A, pre = np.array(A, float), pre or {}
    if not pre and np.abs(A - A[0]).max() < 1e-6:
        return write(A[0])
    return {tkey(i): {'pre': write(pre[i]), 'post': write(A[i])} if i in pre else write(A[i]) for i in C.thin(A, tol, pre)}


def fmt(v):
    return [r3(x) for x in v]


ANG = {}                                                       # {(what, bone): {clip: angles per tick}}, written so that blends go the short way


def turn(kind, b, n, rest=0.):
    """-> (angles as the file writes them, what they were called before a jump)"""
    A = ANG[kind, b][n]
    return (A - rest) * SG_R, {i: (v - rest) * SG_R for i, v in C.jumps(A).items()}


def body_clip(n):
    body = C.frames(n)[0]
    out = {}
    for b in body[0]:
        A, pre = turn('body', b, n)
        P = np.array([f[b][1] for f in body])
        e = {'rotation': channel(A, .25, lambda v: [fp_text(r3(x)) for x in v], pre)}
        if np.abs(P).max() > 2e-3:
            e['position'] = channel(P * SG_P, .03, lambda v: [fp_text(r3(x), shift=True) for x in v])
        out[b] = e
    L = C.ticks(n) / 20
    tl = {'0.0': f'{USE} = {C.LINK + C.ID[n]}; {AT} = q.life_time;'}
    a = {'loop': True if C.LOOP[n] else 'hold_on_last_frame', 'animation_length': r3(L, 4), 'timeline': tl, 'bones': out}
    r = {TP + n: a}
    # she walks: the game moves her legs and hips
    r[TP + n + '_up'] = {**a, 'bones': {b: c for b, c in out.items() if b not in ('root', 'waist', 'rightLeg', 'leftLeg')}}
    return r


def part_clip(n, view):
    """The feathers, the hidden half of the wing and the plumes; in her own view the whole staff too."""
    _, parts, fp, fparts = C.frames(n)
    rows, out = parts if view == 't' else fparts, {}
    d = MODEL[view]
    inner = [d.inner(l) for l in rows]
    for b in inner[0]:
        if b in (f'{view}_staff', f'{view}_wheel'):
            continue
        A, pre = turn(view, b, n, d.rest[b])
        P = np.array([f[b][1] for f in inner])
        e = {}
        if np.abs(A).max() > 1e-2:
            e['rotation'] = channel(A, .3, fmt, pre)
        if np.abs(P).max() > 2e-3:
            e['position'] = channel(P * SG_P, .03, fmt)
        if e:
            out[b] = e
    if view == 'f':
        A, pre = turn('f', 'f_staff', n)
        out['f_staff'] = {'rotation': channel(A, .08, fmt, pre),
                          'position': channel(np.array([p for _, p in fp]) * SG_P, .02, fmt)}
    # the clock is all ours, loops too, as the scythe's (seen in the game): "loop" with a clock of one's own made Narashi's jitter
    L = r3(C.ticks(n) / 20, 4)
    now = f'(v.n == {C.ID[n]} ? v.t : v.ot)'
    return {'loop': 'hold_on_last_frame', 'animation_length': L,
            'anim_time_update': f'math.mod({now}, {L:g})' if C.LOOP[n] else f'math.min({now}, {L - .001:g})', 'bones': out}


MODEL = {'t': X.D(C.STAFF, off=C.P0, pre='t_'), 'f': X.D(C.STAFF, K=(1, 1, -1), sc=C.FS, off=C.P0, pre='f_')}


def _settle(k):
    what, b = k
    if what == 'body':
        rows = {n: [f[b][0] for f in C.frames(n)[0]] for n in C.NAMES}
    elif b == 'f_staff':
        rows = {n: [r for r, _ in C.frames(n)[2]] for n in C.NAMES}
    else:
        rows = {n: [MODEL[what].inner(l)[b][0] for l in C.frames(n)[1 if what == 't' else 3]] for n in C.NAMES}
    return k, C.settle(rows)


def settle_all(cache=None):
    """Half a minute's work, kept in our own build folder while nothing it is made from changes."""
    if ANG:
        return
    key = hashlib.sha1(b''.join(f.read_bytes() for f in sorted([*(C.HERE / 'film').glob('*.py'), C.HERE / 'kclips.py']))).hexdigest()
    kept = cache and Path(cache) / 'kyuti-angles.pickle'
    if kept and kept.exists():
        k, a = pickle.loads(kept.read_bytes())
        if k == key:
            ANG.update(a)
            return
    todo = [('body', b) for b in X.PB] + [(v, v + '_' + b) for v in 'tf' for b in C.STAFF.bones if b not in ('staff', 'wheel')] + [('f', 'f_staff')]
    ANG.update(map(_settle, todo))
    if kept:
        kept.parent.mkdir(parents=True, exist_ok=True)
        kept.write_bytes(pickle.dumps((key, dict(ANG))))


def speeds():
    """Degrees a second the wheel turns, as one formula of the clip and its time."""
    rows = {}
    for n in C.NAMES:
        a = C.spin(n, 't')
        v = np.gradient(a)[:, None] * 20
        k = C.thin(v, 45)
        f = f'{v[-1, 0]:.0f}'
        for i, j in reversed(list(zip(k, k[1:]))):
            p, q = v[i, 0], v[j, 0]
            f = f'(v.t < {r3(j / 20):g} ? {p:.0f} + {(q - p) / (j - i) * 20:.0f} * (v.t - {r3(i / 20):g}) : {f})'
        rows[C.ID[n]] = f'{v.mean():.0f}' if C.LOOP[n] else f
    return table('v.n', rows, '100')


def scripts():
    """v.n / v.t: the clip that runs and its seconds; v.o / v.ot: the one before, fading out while v.w goes from 0 to 1."""
    ln = {C.ID[n]: f'{C.ticks(n) / 20:g}' for n in C.NAMES if not C.LOOP[n]}
    return [
        'v.fp = c.is_first_person ? 1 : 0; v.now = c.owning_entity->q.life_time;',
        f'v.i1 = (c.owning_entity->{USE} ?? 0) - {C.LINK}; v.s1 = c.owning_entity->{AT} ?? 0;',
        # the backup: clip + 64 * its age in ticks + 8192 * (0 or 1, so that the same clip again is a new number)
        'v.mk = c.owning_entity->q.mark_variant ?? 0;',
        '(v.mk != v.mp) ? { v.mp = v.mk; v.i2 = math.mod(v.mk, 64); v.s2 = v.now - math.mod(math.floor(v.mk / 64), 128) / 20; };',
        '(v.i1 < 1 || v.i1 > %d || v.s1 > v.now + 0.1 || (v.i2 > 0 && v.s2 > v.s1 + 0.6)) ? { v.i1 = v.i2; v.s1 = v.s2; };' % len(C.NAMES),
        # a short loop that is fading out may start over and write its number once more: the player's own number is right then
        '(v.i2 > 0 && v.i1 != v.i2 && v.s1 > v.s2 + 0.15) ? { v.i1 = v.i2; v.s1 = v.s2; };',
        # a loop is sent again every two seconds; one that is not has been forgotten
        f"v.len = {table('v.i1', ln, '4.5')};",
        '(v.i1 < 1 || v.now - v.s1 > v.len + 0.4) ? { v.i1 = 1; v.s1 = 0; };',
        '(v.i1 != v.n || (v.s1 > v.ss + 0.05 && v.len < 4.5)) ? { v.o = v.n; v.os = v.ss; v.n = v.i1; v.w = v.o == v.n ? 1 : 0; v.wl = v.w; };',
        'v.ss = v.s1; v.t = math.max(0, v.now - v.ss); v.ot = math.max(0, v.now - v.os);',
        f"v.w = math.min(1, v.w + q.delta_time * 20 / {table('v.n', {C.ID[n]: f'{s:g}' for n, s in SOFT.items() if s != 5}, '5')});",
        'v.wl = math.min(1, v.wl + q.delta_time * 4);',          # what hangs on the staff others see never snaps
        f'v.wv = {speeds()};',
        'v.ws = v.ws + (v.wv - v.ws) * math.min(1, q.delta_time * 8); v.wa = math.mod(v.wa + v.ws * math.min(0.1, q.delta_time), 360);',
    ]


INIT = 'v.n = 1; v.o = 1; v.ss = 0; v.os = 0; v.w = 1; v.wl = 1; v.mp = -1; v.i2 = 0; v.s2 = -99; v.wa = 0; v.ws = 90;'


def build(out, cache=None):
    """Everything of the held staff; the body clips go into the shared player file. out: {path: bytes}"""
    import json
    settle_all(cache)
    im = C.STAFF.tex[0]
    b = io.BytesIO()
    Image.fromarray(im).save(b, 'PNG')
    tex = 'textures/entity/hel_weapons/kyuti/staff_v2'
    out[tex + '.png'] = b.getvalue()
    bind = "c.is_first_person ? 'body' : q.item_slot_to_bone_name(c.item_slot)"
    for v, d in MODEL.items():
        g = X.geo_json(f'{GID}kyuti_staff.{v}', [d], im.shape[1], im.shape[0], vb=(8, 8, (0, 2, 0)))
        bones = g['minecraft:geometry'][0]['bones']
        bones[0]['parent'] = 'held'
        bones.insert(0, {'name': 'held', 'pivot': [0, 24, 0], 'binding': bind})
        out[f'models/entity/hel_weapons/kyuti/staff_v2_{v}.geo.json'] = dumps(g)
    file = json.loads(out['animations/hel_weapons_tp.animation.json'])
    anims, use, play = {}, {}, []
    for v in 'tf':
        anims[f'{AID}kyuti_staff.{v}.wheel'] = {'loop': True, 'bones': {f'{v}_wheel': {'rotation': [0, 0, '-v.wa']}}}
        use[f'{v}_wheel'] = f'{AID}kyuti_staff.{v}.wheel'
        play.append({f'{v}_wheel': f'{"!" if v == "t" else ""}v.fp'})
    for n in C.NAMES:
        file['animations'].update(body_clip(n))
        i = C.ID[n]
        for v in 'tf':
            k = 'v.wl' if v == 't' else 'v.w'
            w = f'v.n == {i} ? {k} : (v.o == {i} ? 1 - {k} : 0)'
            anims[f'{AID}kyuti_staff.{v}.{n}'] = part_clip(n, v)
            use[f'{v}_{n}'] = f'{AID}kyuti_staff.{v}.{n}'
            play.append({f'{v}_{n}': f'{"!" if v == "t" else ""}v.fp ? ({w}) : 0'})
    out['animations/hel_weapons_tp.animation.json'] = dumps(file)
    out['animations/hel_weapons/kyuti/staff_v2.animation.json'] = dumps({'format_version': '1.8.0', 'animations': anims})
    out['render_controllers/hel_weapons_kyuti_staff.render_controllers.json'] = dumps({'format_version': '1.10.0', 'render_controllers': {f'{RID}kyuti_staff': {
        'arrays': {'geometries': {'Array.geo': ['Geometry.t', 'Geometry.f']}}, 'geometry': 'Array.geo[v.fp]',
        'materials': [{'*': 'v.is_enchanted ? Material.enchanted : Material.default'}], 'textures': ['Texture.default', 'Texture.enchanted']}}})
    out['attachables/hel_weapons/kyuti/kyuti_staff.json'] = dumps({'format_version': '1.10.0', 'minecraft:attachable': {'description': {
        'identifier': 'hel_weapons:kyuti_staff', 'materials': {'default': 'entity_alphatest', 'enchanted': 'entity_alphatest_glint'},
        'textures': {'default': tex, 'enchanted': 'textures/misc/enchanted_item_glint'}, 'geometry': {v: f'{GID}kyuti_staff.{v}' for v in 'tf'},
        'animations': use, 'scripts': {'initialize': [INIT], 'pre_animation': scripts(), 'animate': play}, 'render_controllers': [f'{RID}kyuti_staff']}}})
