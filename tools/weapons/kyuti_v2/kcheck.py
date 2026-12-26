"""Reads the built pack back and compares it with the film: every clip, every tick, her body, the staff in the hand, her own view;
every corner of the staff with its feathers; then plays the link between body and staff, and looks for blends that would whirl.
@return problems"""
import numpy as np

import kclips as C
import klook as look
import view as V
from core import rot

X = C.X


def angle(A, B):
    return np.degrees(np.arccos(np.clip((np.einsum('...ij,...ij->...', A, B) - 1) / 2, -1, 1)))


def rots(e):
    return np.array([rot(v) for v in e])


def staff_pose(pk, view, clip, t, wheel=0.):
    """{bone: (R, T, scale)} of the staff's clip on its own model."""
    a = pk.anim[f'animation.hel_weapons.v2.kyuti_staff.{view}.{clip}']
    geo = pk.geo[f'geometry.hel_weapons.v2.kyuti_staff.{view}']
    L, W = a['animation_length'], {}
    s = t / 20 % L if C.LOOP[clip] else min(t / 20, L)
    env = {'q': {}, 'v': {}, 'c': {}, 't': {}, 'this': 0.}
    for b, (_, _, _, pv, r0, par, _) in geo.items():
        c = a['bones'].get(b, {}) if not b.endswith('_wheel') else {'rotation': [0, 0, -wheel]}
        r, p = (V.channel(c[k], s, env) if k in c else np.zeros(3) for k in ('rotation', 'position'))
        R = rot(r0 + np.array(r) * [-1, -1, 1]) @ np.diag(V.channel(c['scale'], s, env) if 'scale' in c else np.ones(3))
        T = pv + np.array(p) * [-1, 1, 1] - R @ pv
        if par:
            q, u = W[par]
            R, T = q @ R, q @ T + u
        W[b] = (R, T)
    return W


def clip_errors(pk, n):
    """How far the files are from the film (units, 16 = a block): body, staff in the hand, her own view."""
    w = np.zeros(3)
    F, H = C.solved(n)
    st = C.STAFF
    pts = {b: np.array([[-4, 0, -4], [4, 24, 4.]]) for b in X.PB}
    bone = np.array([st.bn[i] for i in st.B])
    for t in sorted({*range(0, C.ticks(n) + 1, max(2, C.ticks(n) // 8)), C.ticks(n)}):
        k = t if t < C.ticks(n) or not C.LOOP[n] else 0
        W, L = X.at(F, k)
        b0 = W['base']
        mine = look.body_world(pk, n, t)
        for b in X.PB:
            if b == 'rightItem':
                continue
            R, p = b0[0].T @ W[b][0], b0[0].T @ (W[b][1] - b0[1])
            w[0] = max(w[0], np.abs(pts[b] @ R.T + p - pts[b] @ mine[b][0].T - mine[b][1]).max())
        for view, film, turned in (('t', st.world(L, (b0[0].T @ W['staff'][0], b0[0].T @ (W['staff'][1] - b0[1]))), C.spin(n, 't')[k]),
                                   ('f', None, C.spin(n, 'f')[k])):
            if view == 'f':
                R, p, L2 = X.fpat(H, k)
                film = st.world(L2, (R, p))
            S = staff_pose(pk, view, n, t, turned)
            geo = pk.geo[f'geometry.hel_weapons.v2.kyuti_staff.{view}']
            for b in st.bones:
                q = st.Q[bone == b].reshape(-1, 3)
                if not len(q):
                    continue
                a = q @ film[b][0].T + film[b][1]
                m = geo[f'{view}_{b}'][0].reshape(-1, 3) @ S[f'{view}_{b}'][0].T + S[f'{view}_{b}'][1]
                if view == 't':
                    m = (m - C.P0 + C.HAND) @ mine['rightItem'][0].T + mine['rightItem'][1]
                else:
                    m = (m - C.EYE) * [-1, 1, -1]
                # the same corners, in whatever order the file keeps them
                d = np.linalg.norm(a[:, None] - m[None], axis=2)
                i = 1 if view == 't' else 2
                w[i] = max(w[i], d.min(1).max(), d.min(0).max())
    return w


def whirls(pk):
    """Blending clip A into the start of clip B: how much farther than needed a bone turns on the way."""
    env = {'v': {'is_first_person': 0}, 'q': {'target_x_rotation': 0}, 'c': {}, 't': {}, 'this': 0.}
    out = []
    for name, bones, get in (('body', ('rightArm', 'rightItem', 'leftArm', 'waist', 'head'), lambda n: pk.anim['animation.hel_weapons.tp.kyuti_' + n]),
                             ('her view', ('f_staff',), lambda n: pk.anim['animation.hel_weapons.v2.kyuti_staff.f.' + n])):
        for b in bones:
            E = {n: np.array([V.channel(get(n)['bones'][b]['rotation'], t / 20 + 1e-6, env) for t in range(0, C.ticks(n) + 1)]) * [-1, -1, 1] for n in C.NAMES}
            for B in C.NAMES:
                a = np.concatenate([E[A][::4] if C.LOOP[A] or A.startswith(('gust', 'idle')) else E[A][-1:] for A in C.NAMES if A != B])
                who = np.concatenate([[A] * len(E[A][::4] if C.LOOP[A] or A.startswith(('gust', 'idle')) else E[A][-1:]) for A in C.NAMES if A != B])
                steps = np.linspace(0, 1, 9)
                R = np.array([rots(a * (1 - s) + E[B][0] * s) for s in steps])
                way = angle(R[1:], R[:-1]).sum(0)
                need = angle(R[0], R[-1])
                off = np.array([C.often(str(q), B) >= 10 for q in who])
                way = np.where(off, way, need + (way - need) * .5)       # rare ones count half
                i = int(np.argmax(way - need))
                out.append((float(way[i] - need[i]), name, b, str(who[i]), B, round(float(way[i])), round(float(need[i]))))
    return sorted(out, reverse=True)


def link(pk):
    """The staff's own memory, played at 60 pictures a second: which clip it shows after what she does."""
    import molang
    d = pk.att['hel_weapons:kyuti_staff']
    v, bad = {'is_enchanted': 0}, []
    env = {'v': v, 't': {}, 'this': 0.}

    def step(now, use, at, mark=0, first=0):
        env['q'] = {'delta_time': 1 / 60, 'life_time': now}
        env['c'] = {'is_first_person': first, 'owning_entity': {'v': {'fp_melee_spear_use_attachable_rotation_z': use, 'fp_melee_spear_attack_attachable_rotation_z': at},
                                                              'q': {'life_time': now, 'mark_variant': mark}}}
        for e in ([] if env.get('ready') else d['scripts']['initialize']) + d['scripts']['pre_animation']:
            molang.run(e, env)
        env['ready'] = 1

    def run(t0, t1, *a, **k):
        for i in range(int(round((t1 - t0) * 60)) + 1):
            step(t0 + i / 60, *a, **k)
        return C.NAMES[int(v['n']) - 1]

    def want(what, got, name):
        if got != name:
            bad.append(f'link: {what}: shows {got}, not {name}')
    want('nothing sent yet', run(10, 11, 0, 0), 'ready')
    want('the scythe was in her hand before', run(11, 12, 7, 11), 'ready')
    want("Narashi's staff was in her hand before", run(11, 12, 142, 11), 'ready')
    want('a gust', run(12, 12.1, 206, 12), 'gust_a')
    if abs(v['t'] - .1) > .02 or v['w'] < .99:
        bad.append(f'link: a gust is not fully there after 2 ticks ({v["t"]:.2f} s, {v["w"]:.2f})')
    want('the next gust', run(12.3, 12.35, 207, 12.3), 'gust_b')
    want('her own view, same gust', run(12.35, 12.4, 207, 12.3, first=1), 'gust_b')
    want('a gust long over', run(12.4, 14.5, 207, 12.3), 'ready')
    want('a loop', run(15, 17, 210, 15), 'breeze')
    want('the loop, sent again', run(17, 19, 210, 17), 'breeze')
    fast = v['ws']
    want('a loop nobody sends any more', run(19, 25, 210, 17), 'ready')
    if not fast > 1300 or not 60 < v['ws'] < 130:
        bad.append(f'link: the wheel turns {fast:.0f} degrees a second in the breeze and {v["ws"]:.0f} at rest')
    want('the number on the player alone', run(30, 30.2, 0, 0, mark=7), 'gust_b')
    want('... the same clip again', run(30.3, 30.4, 0, 0, mark=7 + 8192), 'gust_b')
    if v['t'] > .2:
        bad.append('link: the same clip again did not start over')
    want('a short loop ends and writes its number again', (run(35, 35.5, 210, 35, mark=10), run(35.5, 35.6, 201, 35.5, mark=1), run(35.6, 36, 210, 35.9, mark=1))[-1], C.NAMES[0])
    want('all 24 numbers', ' '.join(run(40 + 6 * i, 40.1 + 6 * i, 201 + i, 40 + 6 * i) for i in range(24)), ' '.join(C.NAMES))
    return bad


def swings(pk, most=8.):
    """How far each feather and plume goes in one picture (1/60 s), with the loop's own seam: a jump there is what jittered on Narashi's staff."""
    env, bad, top = {'v': {}, 'q': {}, 'c': {}, 't': {}, 'this': 0.}, [], (0, '')
    for v in 'tf':
        for n in C.NAMES:
            a = pk.anim[f'animation.hel_weapons.v2.kyuti_staff.{v}.{n}']
            L = a['animation_length']
            t = np.minimum(np.arange(int(round(L * 60)) + 1) / 60, L - 1e-7)
            for b, c in a['bones'].items():
                if b == 'f_staff' or not isinstance(c.get('rotation'), dict):
                    continue
                R = rots(np.array([V.channel(c['rotation'], x, env) for x in t]))
                w = float(angle(R[1:], R[:-1]).max())
                if C.LOOP[n]:
                    w = max(w, float(angle(R[0], R[-1])))
                top = max(top, (w, f'{b} in {n}'))
                if w > (12. if b.endswith('_wing2') else most):         # the second wing unfolds: one planned half turn, not a thing that hangs
                    bad.append(f'{b} in {n} jumps {w:.0f} degrees within one picture')
    print(f'  feathers and plumes: at most {top[0]:.1f} degrees a picture ({top[1]})')
    return bad


def run(files):
    from concurrent.futures import ProcessPoolExecutor
    pk = V.Pack(files)
    bad = link(pk) + swings(pk)
    with ProcessPoolExecutor(6) as ex:
        w = dict(zip(C.NAMES, ex.map(clip_errors, [pk] * len(C.NAMES), C.NAMES)))
    for i, (what, most) in enumerate((('body', .35), ('staff in her hand', .8), ('her own view', .15))):
        n = max(w, key=lambda k: w[k][i])
        print(f'  {what}: at most {w[n][i]:.2f} units from the film ({n})')
        if w[n][i] > most:
            bad.append(f'{what}: {n} is {w[n][i]:.2f} units off')
    wh = whirls(pk)
    for w_, what, b, a, z, way, need in wh:
        # what really follows on what; the rain is never broken off
        if w_ > (60 if C.often(a, z) >= 40 else 190) and a not in ('idle_twirl',):
            bad.append(f'{what}: {b} whirls {way} degrees from {a} to {z}, {need} would do')
    return bad, wh


def effects(files, count):
    """Every effect played in our own reader of the game's formulas: a typo there fails without a word on a tablet. -> problems"""
    from view_rig import play
    pk, bad = V.Pack({p: b for p, b in files.items() if 'kyuti' in p}), []
    env = {'camera_rotation': lambda i: (10., 20.)[int(i)]}
    for i, d in pk.ent.items():
        n = i.split(':')[1]
        if n not in count:
            continue
        life = count[n][2]
        for t in (.02, life * .4, life * .8) if life else (.02, 8, 31):
            for v in (lambda x: 0, lambda x: 1 if x < 5 else 28213) if not life else (lambda x: 0,):
                try:
                    o = play(pk, n, v, t, fps=10, env=env)
                    if any(not np.isfinite(x[0]).all() for x in o):
                        bad.append(f'{n} at {t:g}: a point that is no number')
                except Exception as e:                            # noqa: BLE001 - any failure here is a broken effect
                    bad.append(f'{n} at {t:g}: {e!r}')
        names = [b for g in d['geometry'].values() for b in pk.geo.get(g, ())]
        bad += [f'{n}: no geometry {g}' for g in d['geometry'].values() if g not in pk.geo]
        if len(names) != len(set(names)):
            bad.append(f'{n}: two bones with one name (the game would move both)')
        for p in d['textures'].values():
            if p + '.png' not in files:
                bad.append(f'{n}: no picture {p}')
    return bad


if __name__ == '__main__':
    import pickle
    import sys
    bad, wh = run(pickle.load(open(sys.argv[1], 'rb')) if sys.argv[1].endswith('.pickle') else look.load(sys.argv[1]))
    print('\n'.join(bad) or 'no problems')
    for x in wh[:14]:
        print('whirl', x)
