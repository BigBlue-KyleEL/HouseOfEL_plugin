"""How much a tablet draws: held scythe + every effect, tick by tick, read from the finished pack. Usage: faces.py <HEL-Weapons.mcpack>"""
import sys
import zipfile
from concurrent.futures import ProcessPoolExecutor
from functools import lru_cache

import held
import view
from rig import variant
from view_rig import play

G = [str(x) for x in range(3)]
# (effect, from tick, to tick, its number); a view's list. o = what others see, h = what she sees
R = variant


def scenes():
    n = {}
    for f in 'ne':
        n[f'attack {f}'] = [('slash_hit1_' + f, 3, 14, 0), ('slash_hit2_' + f, 17, 27, 0)], [(20, 1), (30, 2)], f
        g = [(1, 0), (2, 1), (4, 1)] if f == 'e' else [(1, 0), (3, 1)]
        for d in ('veil', 'veil_left'):
            n[f'{d} {f}'] = [(f'line_{d}_{f}', 0, 11, 130), *[(f'ghost_{d}_{i}_{f}', t, t + 10, 0) for t, i in g]], 1 if d == 'veil' else 3, f
        n[f'hook {f}'] = [('hook_out_' + f, 2, 11, R(0, 5, 24.9 * 16)), ('hook_in_' + f, 11, 40, R(1, 5, 24.9 * 16)), ('hook_wrap_' + f, 11, 40, 0),
                          ('hook_bite_' + f, 11, 19, 0), *([('hook_side_e', 11, 40, R(0, 0, 60)), ('hook_wrap_small_e', 11, 40, 0)] * 3 if f == 'e' else [])], 7, f
        s = 19
        b = s + (10 if f == 'e' else 0)
        n[f'crescent {f}'] = [('crescent_' + f, 2, s + 4, lambda t: R(1 if t >= 17 else 0, 5, 314)), ('cres_dust_' + f, s, s + 7, 0),
                              *([('cres_coil', s, s + 11, 0)] if f == 'e' else []), ('cres_burst_' + f, b, b + 13, 0), ('cres_cut_' + f, b + 3, b + 14, 0)], 12, f
        n[f'rifts {f}'] = [('rift_' + f, 0, 40, R(1, 0, 0)), ('rift_open_up_' + f, 2, 15, 0), ('rift_' + f, 6, 40, lambda t: R(1 if t >= 1 else 0, 0, 0)),
                           ('rift_joined_' + f, 7, 16, 0), ('rift_joined_' + f, 7, 16, 0), ('rift_link_' + f, 7, 14, R(0, 0, 160)), ('rift_pass_' + f, 20, 28, 0)], 17, f
    n['transformation'] = [('eclipse_*', 0, 90, 0), ('sun_*', 13, 51, 0), ('slash_eclipse_e', 43, 55, 0)], 18, 'n>e36'
    n['exhale'] = [('exhale_*', 0, 66, 0), ('exhale_cut', 2, 11, 0)], 19, 'e>n15'
    return n


@lru_cache(1)
def pack():
    with zipfile.ZipFile(sys.argv[1] if len(sys.argv) > 1 else PATH) as z:
        names = [x for x in z.namelist() if any(k in x for k in ('_v2', '/v2', 'scythe', 'miriyoku', 'weapons_tp.anim'))]
        root = '' if any(x.startswith('entity/') for x in names) else next(x.split('/')[0] for x in names) + '/'
        return view.Pack({x[len(root):]: z.read(x) for x in names if not x.endswith('/')})


def quads(faces):
    return sum(len(x[0]) for x in faces)


def scythe(form, sk, t, fp):
    """The item t ticks into skill sk; it remembers, so it is played from the start."""
    d = pack().att[f'hel_weapons:miriyoku_scythe_{held.FORMS[form]}_v']
    v, n, o = {}, max(1, int(t)), None
    for i in ((0, n - 1, n) if n > 1 else (0, 1)):
        now = 5 + (t * i / n) / 20
        own = {'q': {'life_time': now, 'mark_variant': 0., 'modified_move_speed': 0., 'is_sprinting': 0.},
               'v': {'attack_time': 0., 'fp_melee_spear_use_attachable_rotation_z': float(sk), 'fp_melee_spear_attack_attachable_rotation_z': 5.}}
        e = {'v': v, 'c': {'is_first_person': float(fp), 'owning_entity': own, 'item_slot': 'main_hand'}, 'q': {'delta_time': .05}}
        if i:
            e['ready'] = 1
        o = view.draw_list(pack(), d, e, 1 + i / 20)
    return quads(o)


def count(job):
    name, who = job
    fx, sk, form = scenes()[name]
    peak = (0, 0, 0, 0, 0)
    end = max(x[2] for x in fx) if not name.startswith(('hook', 'rift')) else 32
    for t in range(0, min(end, 95)):
        f = form
        if '>' in form:
            f = form[0] if t < int(form[3:]) else form[2]
        k = sk if isinstance(sk, int) else 0
        h = scythe(f, k, t + .5, who == 'h')
        e = 0
        on = 0
        for n, a, b, num in fx:
            if a <= t < b and not n.startswith('sun'):
                on += 1
                e += quads(play(pack(), 'v2_' + n.replace('*', who), num if callable(num) else (lambda _, x=num: x), t - a + .5, fps=5))
            elif a <= t < b:
                on, e = on + 1, e + 1
        if h + e > peak[0]:
            peak = (h + e, t, h, e, on)
    return name, who, peak


if __name__ == '__main__':
    PATH = sys.argv[1]
    jobs = [(n, w) for n in scenes() for w in 'ho']
    with ProcessPoolExecutor(6) as pool:
        out = {}
        for n, w, p in pool.map(count, sorted(jobs, key=lambda j: j[0] not in ('transformation', 'exhale')), chunksize=1):
            out[n, w] = p
    print('peak faces (tick; scythe + effects; effect entities)   what she sees | what others see')
    for n in scenes():
        print(f'{n:18}', ' | '.join('%5d (t%d; %d + %d; %d)' % out[n, w] for w in 'ho'))
