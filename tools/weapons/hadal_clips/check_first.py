"""Bedrock's own view against the client mod's, every move, every half tick (python check_first.py <mcpack>): reads the built
pack the way the game does (scythe_v2/view.py) and measures how far each part is from where build_first.py has it."""
import json
import sys
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE), str(HERE.parent), str(HERE.parent / 'scythe_v2')]
import numpy as np  # noqa: E402
import bedrock_first as BF  # noqa: E402
import build_first as B1  # noqa: E402
import molang  # noqa: E402
import view  # noqa: E402
from core import rot  # noqa: E402


def spots(pk, d, env, skip=()):
    """{part: (place, turn, size) in eye space}, from geometry + clips + scripts"""
    geo, add = pk.geo[d['geometry']['first']], {}
    for a in d['scripts']['animate']:
        name, w = next(iter(a.items()))
        w = molang.run(w, env)
        if not w:
            continue
        an = pk.anim[d['animations'][name]]
        t = molang.run(an['anim_time_update'], env) if 'anim_time_update' in an else env['q']['life_time']
        for b, c in an['bones'].items():
            o = add.setdefault(b, {'rotation': np.zeros(3), 'position': np.zeros(3), 'scale': np.ones(3)})
            for ch, v in c.items():
                x = view.channel(v, t, env)
                o[ch] = o[ch] * (1 + (x - 1) * w) if ch == 'scale' else o[ch] + x * w
    W = {}

    def world(b):
        if b not in W:
            pv, r0, par = geo[b][3], geo[b][4], geo[b][5]
            a = add.get(b, {'rotation': np.zeros(3), 'position': np.zeros(3), 'scale': np.ones(3)})
            m = rot(r0 + a['rotation'] * [-1, -1, 1]) @ np.diag(a['scale'])
            T = pv + a['position'] * [-1, 1, 1] - m @ pv
            if par:
                p = world(par)
                m, T = p[0] @ m, p[0] @ T + p[1]
            W[b] = m, T
        return W[b]
    eye, out = np.array([0, 27.4, -.7]), {}
    eye = np.array([-BF.EYE[0], BF.EYE[1], BF.EYE[2]])
    for b in geo:
        if b + '_at' in geo:
            m, T = world(b)
            k = np.linalg.norm(m, axis=0)
            out[b] = BF.Q @ (m @ eye + T - eye) / 16, BF.Q @ (m / np.maximum(k, 1e-9)), k
    return out


def env_for(ids, n, t, **q):
    now = 50 + (t + .02) / 20                               # just after the tick: a key that jumps has jumped
    own = {'q': {'life_time': now, 'is_local_player': 1., 'modified_distance_moved': 0., 'modified_move_speed': 0., 'vertical_speed': 0.,
                 'is_sprinting': 0., 'target_x_rotation': float(BF.DOWN), **q},
           'v': {BF.USE[2:]: float(BF.FIRST + ids[n]), BF.AT[2:]: 50.}}
    return {'t': {}, 'this': 0., 'v': {}, 'c': {'is_first_person': 1., 'owning_entity': own, 'item_slot': 'main_hand'}, 'q': {'life_time': now, 'delta_time': 1.}}


def think(d, e, frames=30):
    for x in d['scripts']['initialize']:
        molang.run(x, e)
    for _ in range(frames):
        for x in d['scripts']['pre_animation']:
            molang.run(x, e)
    return e


def main(files):
    pk = view.Pack({p: b for p, b in files.items() if 'hadal' in p and not p.startswith('particles')})
    cs = B1.clips()
    ids = {n: i + 1 for i, n in enumerate(cs)}
    world, worst, n_ = BF.standing(), {}, 0
    for item in ('knell', 'chain'):
        d = pk.att['hel_weapons:hadal_' + item]
        for n in cs:
            if n not in d['animations'] or n in BF.CARRY:
                continue
            c = cs[n]
            for t in range(0, c.ticks, max(1, c.ticks // 24)):
                e = think(d, env_for(ids, n, t))
                assert abs(e['v']['n'] - ids[n]) < .1, f'{item} {n} {t}: shows {e["v"]["n"]}'
                S = spots(pk, d, e)
                f, w = c.frames[t], world.get(n)
                for b, (p, R, k) in BF.parts(f, w[min(t, len(w) - 1)] if w else None, item).items():
                    p1, R1, k1 = S[b]
                    n_ += 1
                    if k == 0:
                        assert k1.max() < .01, f'{item} {n} {t} {b}: should be gone'
                        continue
                    a = np.degrees(np.arccos(np.clip((np.trace(R1.T @ R) - 1) / 2, -1, 1)))
                    for what, v in (('blocks', np.linalg.norm(p1 - p)), ('degrees', a), ('size', abs(k1[1] - k))):
                        if v > worst.get(what, (0,))[0]:
                            worst[what] = v, item, n, t, b
    for w, v in worst.items():
        print(f'worst {w}: {v[0]:.4f} {v[1:]}')
    # standing, walking, running, the breathing: chosen by the item itself
    d, dc = pk.att['hel_weapons:hadal_knell'], pk.att['hel_weapons:hadal_chain']
    for dd, n, q, want in ((d, 'ready', {}, 'ready'), (d, 'idle', {}, 'idle'), (d, 'ready', {'modified_move_speed': 1.}, 'walk'), (d, 'ready', {'modified_move_speed': 1., 'is_sprinting': 1.}, 'run'),
                           (dc, 'chain_idle', {}, 'chain_idle'), (dc, 'chain_idle', {'modified_move_speed': 1.}, 'chain_walk')):
        e = think(dd, env_for(ids, n, 7, **q))
        assert e['v']['n'] == ids[want], (n, q, e['v']['n'])
    print('parts measured', n_)
    assert worst['blocks'][0] < .02 and worst['degrees'][0] < 4 and worst['size'][0] < .06, worst
    print('OK')


if __name__ == '__main__':
    z = zipfile.ZipFile(sys.argv[1])
    main({n: z.read(n) for n in z.namelist()})
