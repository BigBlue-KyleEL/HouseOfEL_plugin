# Writes the fixtures HEL-Blueprint's wrong-block tests share with share-diff.py:
#   tools/holoprint/test/fixture/norm-parity.json      block states and what tile-diff's norm() makes of them
#   HEL-Blueprint/src/test/resources/rotation-fixture-cw180.design.json.gz
#                                                       test_share_diff's two-region fixture placed CLOCKWISE_180 at
#                                                       (10, 64, 20), as share-diff writes designs
# Run after changing norm() or the design format:  python -E -P tools/holoprint/test/make_wrongblock_fixtures.py
# (test_norm_parity.py fails when norm-parity.json no longer matches tile-diff's norm()).
import importlib.util, json, os, sys, tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import test_share_diff as tsd   # noqa: E402  (loads share-diff.py and the fixture writer)

sd = tsd.sd

CASES = [
    'minecraft:air', 'minecraft:cave_air', 'minecraft:void_air', 'minecraft:stone',
    'minecraft:water[level=0]', 'minecraft:water[level=7]', 'minecraft:lava[level=3]',
    'minecraft:grass_block[snowy=false]', 'minecraft:grass_block[snowy=true]', 'minecraft:podzol[snowy=false]',
    'minecraft:oak_leaves[distance=7,persistent=true,waterlogged=false]',
    'minecraft:wheat[age=7]', 'minecraft:redstone_wire[east=side,north=none,power=15,south=up,west=none]',
    'minecraft:oak_sapling[stage=1]', 'minecraft:farmland[moisture=7]', 'minecraft:note_block[instrument=harp,note=12,powered=false]',
    'minecraft:observer[facing=up,powered=true]', 'minecraft:dispenser[facing=north,triggered=true]',
    'minecraft:oak_stairs[facing=east,half=bottom,shape=outer_left,waterlogged=false]',
    'minecraft:oak_door[facing=north,half=upper,hinge=left,open=false,powered=false]',
    'minecraft:chiseled_bookshelf[facing=south,slot_0_occupied=true,slot_1_occupied=false,slot_2_occupied=false,slot_3_occupied=false,slot_4_occupied=false,slot_5_occupied=true]',
    'minecraft:mud_brick_wall[east=tall,north=none,south=none,up=true,waterlogged=false,west=none]',
    'minecraft:spruce_slab[type=double,waterlogged=false]', 'minecraft:snow[layers=1]',
]


def main():
    td = sd.td
    cases = [{'in': c, 'out': td.norm(c)} for c in CASES]
    (HERE / 'fixture' / 'norm-parity.json').write_text(json.dumps(cases, indent=1) + '\n', encoding='utf-8', newline='\n')

    res = HERE.parent.parent.parent / 'HEL-Blueprint' / 'src' / 'test' / 'resources'
    res.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        lit = os.path.join(tmp, 'rotation-fixture.litematic')
        tsd.write_fixture(lit)
        regs = sd.read_litematic(lit, *tsd.ORIGIN, 'CLOCKWISE_180', 'NONE')
        (x0, y0, z0), (x1, y1, z1) = sd.world_box(regs)
        sx, sy, sz = x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1
        import numpy as np
        dkeys = ['minecraft:air']; kidx = {'minecraft:air': 0}
        dv = np.full((sy, sz, sx), -1, np.int32)
        for (wx, wy, wz), (rx, ry, rz), keys, vol in regs:
            for k in keys:
                if k not in kidx: kidx[k] = len(dkeys); dkeys.append(k)
            lut = np.array([kidx[k] for k in keys], np.int32)
            dv[wy - y0:wy - y0 + ry, wz - z0:wz - z0 + rz, wx - x0:wx - x0 + rx] = lut[vol]
        inside = dv >= 0
        doc = sd.design_doc('rotation-fixture', (x0, y0, z0), (sx, sy, sz), dkeys, np.where(inside, dv, 0), inside)
        sd.write_design(str(res / 'rotation-fixture-cw180.design.json.gz'), doc)
    print('wrote', HERE / 'fixture' / 'norm-parity.json', 'and', res / 'rotation-fixture-cw180.design.json.gz')


if __name__ == '__main__':
    main()
