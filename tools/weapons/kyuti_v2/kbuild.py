"""Everything of the Wind Staff V2 for both packs, in one file: kbuild.py <out.pickle>. Runs in a process of its own: the film's
modules have the same names as the other weapons'. port_spike_packs.kyuti_v2 puts it into the packs."""
import pickle
import sys
import tempfile

import numpy as np

import kclips as C
import kcheck
import kfx
import kjava
import kjfx
import kstaff
import view as V
from view_rig import play


def effects(files, count):
    """Every effect played in our own reader of the game's formulas: a typo there fails without a word on a tablet. -> problems"""
    pk, bad = V.Pack({p: b for p, b in files.items() if '/kyuti/' in p or 'kyuti_' in p}), []
    for i, d in pk.ent.items():
        n = i.split(':')[1].removeprefix('kyuti_')
        most, _, life = count[n]
        for t in (.02, life * .4, life * .8) if life else (.02, 8, 31, 158):
            for v in (450000, 612271) if life else (0, 1, 612271):
                try:
                    if any(not np.isfinite(x[0]).all() for x in play(pk, 'kyuti_' + n, lambda _: v, t, fps=2, env={'camera_rotation': lambda i: (10., 20.)[int(i)]})):
                        bad.append(f'{n} at {t:g}: a point that is no number')
                except Exception as e:                            # noqa: BLE001 - any failure here is a broken effect
                    bad.append(f'{n} at {t:g}: {e!r}')
        names = [b for g in d['geometry'].values() for b in pk.geo.get(g, ())]
        if len(names) != len(set(names)):
            bad.append(f'{n}: two bones with one name (the game would move both)')
        bad += [f'{n}: no geometry {g}' for g in d['geometry'].values() if g not in pk.geo]
        bad += [f'{n}: no picture {p}' for p in d['textures'].values() if p + '.png' not in files]
        if most > 400:
            bad.append(f'{n}: {most} faces')
    return bad


def main(out):
    with tempfile.TemporaryDirectory() as tmp:
        from pathlib import Path
        bedrock, java = {'animations/hel_weapons_tp.animation.json': b'{"format_version":"1.8.0","animations":{}}'}, {}
        kstaff.build(bedrock, Path(tmp))
    count = kfx.build(bedrock)
    faces = kjava.build(bedrock, java)
    table, rep = kjfx.build(bedrock, java)
    bad = kcheck.run(bedrock)[0] + effects(bedrock, count)
    life = {n: s[1] for n, s in kfx.shots().items()}
    pickle.dump(dict(bedrock=bedrock, java=java, table=table, clips=C.table(), wheels=C.wheels(), problems=[str(b) for b in bad],
                     fx=''.join(f'{n} {life.get(n, 0):g}\n' for n in sorted(count)), count=count, faces=faces,
                     loops=[n for n, s in kfx.shots().items() if s[2].get('loop')], aimed=[n for n, s in kfx.shots().items() if s[2].get('pitch')]), open(out, 'wb'))
    print(f'Wind Staff V2: {len(bedrock)} + {len(java)} files, {len(bad)} problems')


if __name__ == '__main__':
    main(sys.argv[1])
