"""Everything of miriyoku's scythe V2 for the Bedrock pack (called by port_spike_packs.py).
Art and timing: the approved videos of 2026-12-23/24 and "Weapon Animation Toolkit.zip" next to them."""
import json
import re
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np

import body
import fx_body
import fx_crescent
import fx_eclipse
import fx_exhale
import fx_hook
import fx_rift
import fx_sun
import held
from core import PAL, Entity, Part, r3
from fx_common import STONE

SOURCE = Path(r'D:/Projects/House of EL/MC 3D Assets/Members/Miriyoku/Scythe Animations V2')
TP = 'animation.hel_weapons.tp.'
# how long each baked entity lives (ticks), filled by entities(); the plugin's ScytheFx has the same numbers (checked by a test)
LIFE = {}


def timeline(skill):
    """Writes the running skill on the player where her item can read it: only variables the game's own player file declares
    "public" can be read from an item, and nobody but a spear uses these two (client 1.26.71)."""
    if not skill:
        return {'0.0': 'v.fp_melee_spear_use_attachable_rotation_z = 0;'}
    return {'0.0': f'v.fp_melee_spear_use_attachable_rotation_z = {skill}; v.fp_melee_spear_attack_attachable_rotation_z = q.life_time;'}


def num(v):
    """The angle in "v.is_first_person ? 0 : 24 - this"."""
    return float(v) if not isinstance(v, str) else float(re.search(r': (-?[\d.]+)', v)[1])


def back(bone):
    """A whole turn that is over is taken off (body.turns): the key there jumps back to where the next clip starts."""
    r = bone.get('rotation')
    if not isinstance(r, dict) or len(r) < 2:
        return
    ks = sorted(r, key=float)
    cut = {}
    for c in range(3):
        x = body.turns(ks, [num(r[k][c]) for k in ks], 360)
        if x:
            cut[c] = x
    for c, (i, n) in cut.items():
        less = lambda v: re.sub(r': (-?[\d.]+)', lambda m: f': {r3(float(m[1]) - 360 * n)}', v)
        for j in range(i, len(ks)):
            old = r[ks[j]]
            pre, post = (old['pre'], old['post']) if isinstance(old, dict) else (old, old)
            off = lambda v: [less(x) if q == c else x for q, x in enumerate(v)]
            r[ks[j]] = {'pre': pre, 'post': off(post)} if j == i else {'pre': off(pre), 'post': off(post)} if isinstance(old, dict) else off(old)


def biggest_step(bone):
    """The most one angle changes between two neighbouring keys."""
    r = bone.get('rotation')
    if not isinstance(r, dict):
        return 0
    ks = sorted(r, key=float)
    side = lambda k, w: [num(x) for x in (r[k][w] if isinstance(r[k], dict) else r[k])]
    return max((abs(x - y) for a, b in zip(ks, ks[1:]) for x, y in zip(side(a, 'post'), side(b, 'pre'))), default=0)


def body_clips(file):
    """The approved body clips, each telling the item which skill runs. "- this" stays on turns (it replaces the game's own
    pose) and goes from positions, where nobody has seen it work."""
    src = json.loads((SOURCE / 'Game files' / 'hel_weapons_tp_v2.animation.json').read_text(encoding='utf-8'))['animations']
    ids = {v[0]: k for k, v in held.SKILLS.items()}
    ready = src[TP + 'v2_ready']                                  # walking: the game moves her legs, we hold the rest (the _up rule)
    src[TP + 'v2_ready_up'] = {**ready, 'bones': {k: json.loads(json.dumps(v)) for k, v in ready['bones'].items() if k not in ('root', 'waist', 'leftLeg', 'rightLeg')}}
    plain = lambda v: re.sub(r' - this$', '', v) if isinstance(v, str) else [plain(x) for x in v] if isinstance(v, list) else {k: plain(x) for k, x in v.items()} if isinstance(v, dict) else v
    # hit 1 spins while she walks too: the whole player turns, on top of what the game does with her (Kyle 2026-12-24)
    src[TP + 'v2_hit1_up']['bones']['root'] = {'rotation': {k: [0, f'v.is_first_person ? 0 : {r3(num(v[1]) - 24)}', 0]
                                                            for k, v in src[TP + 'v2_hit1']['bones']['root']['rotation'].items()}}
    for k, a in src.items():
        n = k.split('.v2_')[1]
        for b in a['bones'].values():
            before = biggest_step(b)
            back(b)
            assert biggest_step(b) < before + 1e-3, f'{n}: taking the finished turn off made a jump'
        for b in a['bones'].values():
            if 'position' in b:
                b['position'] = plain(b['position'])
        a['timeline'] = timeline(ids.get(n.removesuffix('_up'), 0))
        file['animations'][k] = a
    for n in ('idle_relaxed', 'unsheathe', 'sheathe', 'off'):
        file['animations'][TP + n]['timeline'] = timeline(0)
    for n in ('idle_ready', 'swing', 'swing_left'):               # replaced by v2_ready, v2_run, v2_hit1, v2_hit2
        file['animations'].pop(TP + n, None)


def entities():
    """Every effect as (name, what makes it)."""
    F = lambda n, spec, parts, **k: (n, lambda: Entity('v2_' + n, *spec()[:3], parts, **k))
    for f in 'ne':
        p = PAL[f]
        for h in ('hit1', 'hit2') + (('eclipse',) if f == 'e' else ()):
            yield F(f'slash_{h}_{f}', lambda h=h, f=f: fx_body.slash(h, f), {'cut': Part(fps=2)}, bounds=(12, 8))
        for d in fx_body.DIRS:
            for i, at in enumerate((1.8, 2.6)):
                yield F(f'ghost_{d}_{i}_{f}', lambda f=f, d=d, at=at: fx_body.ghost(f, d, at), {'ghost': Part(fps=2), 'tool': Part(fps=2)}, bounds=(10, 6))
            fn, a, b, far = fx_body.dash_line(f, d)
            # its number = how many pixels she really came
            yield F(f'line_{d}_{f}', lambda s=(fn, a, b): s, {'cut': Part(fps=2, groups=99)}, bounds=(26, 6),
                    hide={'cut': {i: f'q.variant >= {r3(x, 1)}' for i, x in enumerate(far) if x > 8}})
        yield f'hook_out_{f}', lambda f=f: fx_hook.hook_out(f)
        yield f'hook_in_{f}', lambda f=f: fx_hook.hook_in(f)
        yield f'hook_wrap_{f}', lambda f=f: fx_hook.hook_wrap(f)
        yield F(f'hook_bite_{f}', lambda f=f: fx_hook.bite(f), {'bite': Part(p)}, bounds=(8, 6))
        yield f'crescent_{f}', lambda f=f: fx_crescent.fly(f)
        yield F(f'cres_burst_{f}', lambda f=f: (lambda t: fx_crescent.burst(f, t), 0, 13), dict(blade=Part(lit=True, groups=1), heart=Part(p), ring=Part(), flash=Part(p),
                streak=Part(p), streak2=Part(p), bits=Part(p), **{f'ray{g}': Part(p) for g in range(4)}), bounds=(14, 8))
        yield F(f'cres_dust_{f}', lambda f=f: (fx_crescent.dust(f), 0, 7), dict(dust=Part(p)), bounds=(8, 6))
        yield F(f'cres_cut_{f}', lambda f=f: (lambda t: fx_crescent.scored(f, t), 0, 11), dict(cut=Part()), bounds=(12, 4))
        yield f'rift_{f}', lambda f=f: fx_rift.tear(f)
        for u in (0, 1):
            yield F(f'rift_open{"_up" if u else ""}_{f}', lambda u=u: fx_rift.opening(u), dict(puff=Part(p), puff2=Part(p), **{f'seam{j}': Part(p) for j in range(3)}), bounds=(8, 8))
        yield F(f'rift_shut_{f}', lambda: (fx_rift.shutting, 0, 9), dict(puff=Part(p), **{f'seam{j}': Part(p) for j in range(3)}), bounds=(8, 8))
        yield F(f'rift_joined_{f}', lambda: (lambda t: fx_rift.puff('puff', t, n=34, life=9., sp=1.5, seed=9), 0, 9), dict(puff=Part(p)), bounds=(8, 8))
        yield F(f'rift_pass_{f}', lambda: (lambda t: fx_rift.puff('puff', t, life=8., sp=1.2, seed=7), 0, 8), dict(puff=Part(p)), bounds=(8, 8))
        # from the new rift to its twin; the number says how steep and how far, like the hook's
        yield F(f'rift_link_{f}', lambda: (fx_rift.streak, 0, 6.5), dict(streak=Part(p, groups=99)), bounds=(60, 40),
                root={'rotation': ['math.floor(math.mod(q.variant, 1000000) / 1000) / 5 - 90', 0, 0], 'scale': [1, 1, f'math.mod(q.variant, 1000) / {fx_rift.LINK:g}']})
    yield 'hook_side_e', fx_hook.hook_side
    yield 'hook_wrap_small_e', lambda: fx_hook.hook_wrap('e', True)
    e = PAL['e']
    yield F('cres_coil', lambda: (fx_crescent.coil, 0, 11), {'in': Part(e), 'knot': Part(e)}, bounds=(12, 6))
    yield F('exhale_cut', fx_body.exhale_cut, {'cut': Part(fps=2)}, bounds=(14, 10))
    for v in 'oh':                                                # what the others see, and what she sees herself
        yield F(f'eclipse_{v}', lambda v=v: (lambda t: fx_eclipse.world(t, v == 'h'), 0, 90), dict(
            ground=Part(), wave=Part(), scar=Part(fps=.34), souls=Part(lit=True, groups=99), late=Part(lit=True), trails=Part(e, groups=8),
            stones=Part(STONE, lit=True), ash=Part(e, groups=4), heart=Part(fx_eclipse.HEART), ring=Part(), low=Part(), bits=Part(e, groups=5), spark=Part(e),
            ribbon0=Part(), ribbon1=Part(), **{f'ray{g}': Part(e) for g in range(4)}), bounds=(24, 14))
        yield F(f'exhale_{v}', lambda v=v: (lambda t: fx_exhale.world(t, v == 'h'), 0, 66), dict(
            ground=Part(), scar=Part(fps=.34), souls=Part(lit=True, groups=99), little=Part(lit=True), trails=Part(e, groups=6), stones=Part(STONE, lit=True),
            ash=Part(e, groups=4), **{k: Part(e, groups=6) for k in ('in', 'down', 'veins', 'bite', 'bits', 'flash', 'spark')}, breath=Part(fx_exhale.BREATH),
            bitering=Part(), ring=Part(), low=Part(), wall=Part(fps=2), **{f'flower{j}': Part() for j in range(3)}, **{f'ray{g}': Part(e) for g in range(4)}), bounds=(20, 14))


def fogs(out):
    """The sky going dark: steps of fog the server pushes and pops (vanilla's fog file format)."""
    for i in range(1, 5):
        d = i / 4
        mix = '#%02x%02x%02x' % tuple(int(round(a * (1 - d) + b * d)) for a, b in ((178, 104), (196, 16), (214, 44)))
        layer = {'fog_start': r3(.7 - .62 * d), 'fog_end': r3(1.0 - .3 * d), 'fog_color': mix, 'render_distance_type': 'render'}
        out[f'fogs/hel_weapons_dusk_{i}.json'] = (json.dumps({'format_version': '1.16.100', 'minecraft:fog_settings': {
            'description': {'identifier': f'hel_weapons:dusk_{i}'}, 'distance': {'air': layer, 'weather': layer}}}) + '\n').encode()


def _share(k, n):
    """Bakes every n-th effect. -> its files, {name: (life in ticks or None, faces per half tick)}"""
    files, stats = {}, {}
    names = [x[0] for x in entities()]
    slow = [x for x in names if x[:7] in ('eclipse', 'exhale_') and x != 'exhale_cut']       # one of the four big ones each
    order = slow + [x for x in names if x not in slow]
    mine = set(order[k::n])
    for name, make in entities():
        if name in mine:
            e = make()
            e.write(files)
            stats[name] = (e.t1 - e.t0, [e.drawn(t) for t in e.ts]) if isinstance(e, Entity) else (None, [sum(e.faces(p) for p in e.parts)])
    return files, stats


def build(out):
    """Adds everything to the pack. -> {name: (life, faces)}"""
    f = held.FORMS
    J = lambda p: json.loads(out[p])
    A = 'hel_weapons/miriyoku/'
    live = {k: J(f'models/entity/{A}{f[k]}_scythe_v.geo.json') for k in 'ne'}
    old = {k: (J(f'attachables/{A}{f[k]}_scythe_v.json'), J(f'animations/{A}{f[k]}_scythe.animation.json')) for k in 'ne'}
    held.build(out, live, old)
    shares = 4                                                     # four processes: a minute becomes twenty seconds
    with ProcessPoolExecutor(shares) as pool:
        parts = list(pool.map(_share, range(shares), [shares] * shares))
    done = {}
    for files, stats in parts:
        out.update(files)
        done.update(stats)
    LIFE.update({n: v[0] for n, v in done.items()})
    fx_sun.both(out)
    LIFE.update(sun_o=fx_sun.T1 - fx_sun.T0, sun_h=fx_sun.T1 - fx_sun.T0)
    fogs(out)
    p = 'animations/hel_weapons_tp.animation.json'
    d = J(p)
    body_clips(d)
    out[p] = (json.dumps(d, separators=(',', ':')) + '\n').encode()
    return done


def check(out):
    """Plays every effect in our own reader of the game's formulas: a typo there fails without a word on a tablet."""
    import view
    from rig import variant
    from view_rig import play
    pk, bad = view.Pack({p: b for p, b in out.items() if '/v2' in p or '_v2' in p}), []
    for i, d in pk.ent.items():
        n = i.split(':')[1]
        t1 = LIFE.get(n[3:]) or 12
        for t in (0, t1 * .3, t1 * .8):
            try:
                if n.startswith('v2_sun'):
                    continue                                      # turns by q.camera_rotation, which only the game has
                play(pk, n, lambda x: variant(1 if x > 4 else 0, 10, 120), t, fps=5)
            except Exception as e:                                # noqa: BLE001 - any failure here is a broken effect
                bad.append(f'{n} at {t:g}: {e!r}')
        for g in d['geometry'].values():
            if g not in pk.geo:
                bad.append(f'{n}: no geometry {g}')
            names = [b for q in d['geometry'].values() for b in pk.geo.get(q, ())]
        if len(names) != len(set(names)):
            bad.append(f'{n}: two bones with one name (the game would move both)')
    for n in ('hook_out', 'hook_in', 'hook_side', 'crescent', 'rift_link'):       # the aim: 40 degrees down must go down
        for f in 'ne':
            if f'hel_weapons:v2_{n}_{f}' not in pk.ent:
                continue
            for a in (40, -40):
                q = np.concatenate([x[0] for x in play(pk, f'v2_{n}_{f}', lambda _: variant(0, a, 300), 3, fps=20) if '.c' not in x[5][-3:]]).reshape(-1, 3)
                want = np.array([0, -np.sin(np.radians(a)), -np.cos(np.radians(a))])
                m, far = q.mean(0), q[np.argsort(-np.linalg.norm(q, axis=1))[:40]].mean(0)
                if m @ want < .9 * np.linalg.norm(m) or far @ want < .9 * np.linalg.norm(far):
                    bad.append(f'{n}_{f}: aimed at {a} it goes to {m.round()}')
    return bad
