# Tests for share-diff.py's placement transform (rotated / mirrored Litematica shares).
# Run: python -E -P -m unittest discover -s tools/holoprint/test   (also run by `gradlew build`, task checkPackTools)
# share-diff.py reads litematics with Live Backups/analysis/make-litematic.py; without that folder these tests skip.
import importlib.util, itertools, os, tempfile, unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
ANALYSIS = Path(r'D:\Projects\House of EL\Live Backups\analysis')

try:
    import numpy as np
    HAVE = (ANALYSIS / 'make-litematic.py').is_file() and (ANALYSIS / 'holoprint' / 'tile-diff.py').is_file()
except ImportError:
    HAVE = False

if HAVE:
    spec = importlib.util.spec_from_file_location('share_diff', HERE.parent / 'share-diff.py')
    sd = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(sd)
    ml, st = sd.ml, sd.st

COMBOS = [(r, m) for r in ('NONE', 'CLOCKWISE_90', 'CLOCKWISE_180', 'COUNTERCLOCKWISE_90') for m in ('NONE', 'LEFT_RIGHT', 'FRONT_BACK')]

STAIRS = 'minecraft:oak_stairs[facing=east,half=bottom,shape=outer_left,waterlogged=false]'
LOG = 'minecraft:oak_log[axis=x]'
STONE = 'minecraft:stone'
SIGN = 'minecraft:oak_sign[rotation=1,waterlogged=false]'
ORIGIN = (10, 64, 20)

# Fixture schematic (schematic-relative positions, before placement):
#   region "A": Position (0,0,0), Size (2,1,1):    (0,0,0) stairs facing east outer_left, (1,0,0) log axis=x
#   region "B": Position (0,1,2), Size (-1,1,-2):  a box saved dragged backwards; its container starts at
#               min(Position, Position + relEnd(Size)) = (0,1,1):  (0,1,1) stone, (0,1,2) sign rotation=1
# EXPECTED: world blocks for a placement at ORIGIN, worked out by hand from Litematica's rules (mirror z -> -z or
# x -> -x, then rotate CW90 (x,z) -> (-z,x), CCW90 (x,z) -> (z,-x), 180 (x,z) -> (-x,-z), around the origin).
EXPECTED = {
    ('NONE', 'NONE'): {
        (10, 64, 20): STAIRS, (11, 64, 20): LOG, (10, 65, 21): STONE, (10, 65, 22): SIGN},
    ('CLOCKWISE_90', 'NONE'): {
        (10, 64, 20): 'minecraft:oak_stairs[facing=south,half=bottom,shape=outer_left,waterlogged=false]',
        (10, 64, 21): 'minecraft:oak_log[axis=z]', (9, 65, 20): STONE,
        (8, 65, 20): 'minecraft:oak_sign[rotation=5,waterlogged=false]'},
    ('CLOCKWISE_180', 'NONE'): {
        (10, 64, 20): 'minecraft:oak_stairs[facing=west,half=bottom,shape=outer_left,waterlogged=false]',
        (9, 64, 20): LOG, (10, 65, 19): STONE,
        (10, 65, 18): 'minecraft:oak_sign[rotation=9,waterlogged=false]'},
    ('COUNTERCLOCKWISE_90', 'NONE'): {
        (10, 64, 20): 'minecraft:oak_stairs[facing=north,half=bottom,shape=outer_left,waterlogged=false]',
        (10, 64, 19): 'minecraft:oak_log[axis=z]', (11, 65, 20): STONE,
        (12, 65, 20): 'minecraft:oak_sign[rotation=13,waterlogged=false]'},
    ('NONE', 'LEFT_RIGHT'): {
        (10, 64, 20): 'minecraft:oak_stairs[facing=east,half=bottom,shape=outer_right,waterlogged=false]',
        (11, 64, 20): LOG, (10, 65, 19): STONE,
        (10, 65, 18): 'minecraft:oak_sign[rotation=7,waterlogged=false]'},
    ('NONE', 'FRONT_BACK'): {
        (10, 64, 20): 'minecraft:oak_stairs[facing=west,half=bottom,shape=outer_right,waterlogged=false]',
        (9, 64, 20): LOG, (10, 65, 21): STONE,
        (10, 65, 22): 'minecraft:oak_sign[rotation=15,waterlogged=false]'},
    ('CLOCKWISE_90', 'LEFT_RIGHT'): {
        (10, 64, 20): 'minecraft:oak_stairs[facing=south,half=bottom,shape=outer_right,waterlogged=false]',
        (10, 64, 21): 'minecraft:oak_log[axis=z]', (11, 65, 20): STONE,
        (12, 65, 20): 'minecraft:oak_sign[rotation=11,waterlogged=false]'},
}


def palette_entry(key):
    name, props = st.parse(key)
    c = {'Name': (8, name)}
    if props:
        c['Properties'] = (10, {k: (8, v) for k, v in props.items()})
    return c


def region(pos, size, blocks):
    """blocks: {container (x,y,z): key}; everything else air."""
    sx, sy, sz = (abs(s) for s in size)
    keys = ['minecraft:air'] + sorted(set(blocks.values()))
    flat = np.zeros(sx * sy * sz, np.int64)
    for (x, y, z), k in blocks.items():
        flat[(y * sz + z) * sx + x] = keys.index(k)
    bits = max(2, (len(keys) - 1).bit_length())
    return (10, {
        'Position': (10, {'x': (3, pos[0]), 'y': (3, pos[1]), 'z': (3, pos[2])}),
        'Size': (10, {'x': (3, size[0]), 'y': (3, size[1]), 'z': (3, size[2])}),
        'BlockStatePalette': (9, (10, [palette_entry(k) for k in keys])),
        'BlockStates': (12, ml.pack_litematica(flat, bits)),
        'TileEntities': (9, (10, [])), 'Entities': (9, (10, [])),
        'PendingBlockTicks': (9, (10, [])), 'PendingFluidTicks': (9, (10, [])),
    })


def write_fixture(path):
    root = {'Version': (3, 7), 'MinecraftDataVersion': (3, 4556), 'Metadata': (10, {'Name': (8, 'rotation fixture')}),
            'Regions': (10, {
                'A': region((0, 0, 0), (2, 1, 1), {(0, 0, 0): STAIRS, (1, 0, 0): LOG}),
                # container (0,0,0) = schematic (0,1,1), container (0,0,1) = schematic (0,1,2)
                'B': region((0, 1, 2), (-1, 1, -2), {(0, 0, 0): STONE, (0, 0, 1): SIGN}),
            })}
    ml.write_root(path, root)


def world_blocks(regions):
    out = {}
    for (wx, wy, wz), (sx, sy, sz), keys, vol in regions:
        for y, z, x in itertools.product(range(sy), range(sz), range(sx)):
            k = keys[vol[y, z, x]]
            if k != 'minecraft:air':
                out[(wx + x, wy + y, wz + z)] = k
    return out


@unittest.skipUnless(HAVE, 'needs numpy and Live Backups/analysis (make-litematic.py, tile-diff.py)')
class OrientTest(unittest.TestCase):

    def test_orient_moves_every_cell_like_transform_pos(self):
        sy, sz, sx = 2, 3, 4
        vol = np.arange(sy * sz * sx).reshape(sy, sz, sx)
        for r, m in COMBOS:
            with self.subTest(rotation=r, mirror=m):
                out = sd.orient(vol, r, m)
                pts = {v: st.transform_pos(x, y, z, r, m) for (y, z, x), v in np.ndenumerate(vol)}
                lo = [min(p[i] for p in pts.values()) for i in range(3)]
                for v, (x, y, z) in pts.items():
                    self.assertEqual(v, out[y - lo[1], z - lo[2], x - lo[0]])

    def test_region_min_rel_handles_negative_sizes(self):
        self.assertEqual([0, 1, 1], sd.region_min_rel([0, 1, 2], [-1, 1, -2]))
        self.assertEqual([5, 0, -3], sd.region_min_rel([5, 0, -3], [4, 2, 6]))
        self.assertEqual([-2, 0, 0], sd.region_min_rel([0, 0, 0], [-3, 1, 1]))


@unittest.skipUnless(HAVE, 'needs numpy and Live Backups/analysis (make-litematic.py, tile-diff.py)')
class FixturePlacementTest(unittest.TestCase):

    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.TemporaryDirectory()
        cls.path = os.path.join(cls.tmp.name, 'rotation-fixture.litematic')
        write_fixture(cls.path)

    @classmethod
    def tearDownClass(cls):
        cls.tmp.cleanup()

    def test_hand_checked_placements(self):
        for (r, m), want in EXPECTED.items():
            with self.subTest(rotation=r, mirror=m):
                got = world_blocks(sd.read_litematic(self.path, *ORIGIN, r, m))
                self.assertEqual(want, got)

    def test_every_combination_keeps_the_blocks_and_box(self):
        base = world_blocks(sd.read_litematic(self.path, *ORIGIN))
        for r, m in COMBOS:
            with self.subTest(rotation=r, mirror=m):
                regs = sd.read_litematic(self.path, *ORIGIN, r, m)
                got = world_blocks(regs)
                # Each block lands where transform_pos sends it, with its state placed.
                want = {}
                for (x, y, z), k in base.items():
                    dx, dy, dz = st.transform_pos(x - ORIGIN[0], y - ORIGIN[1], z - ORIGIN[2], r, m)
                    want[(ORIGIN[0] + dx, ORIGIN[1] + dy, ORIGIN[2] + dz)] = st.place(k, r, m)
                self.assertEqual(want, got)
                lo, hi = sd.world_box(regs)
                xs, ys, zs = zip(*got)
                self.assertTrue(lo[0] <= min(xs) and hi[0] >= max(xs) and lo[2] <= min(zs) and hi[2] >= max(zs))
                self.assertEqual(sum(1 for _ in base), len(got))

    def test_box_mode_region_files_follow_the_rotation(self):
        # Origin next to a region-file edge: rotating 180 swings the build into the neighbouring file.
        regs = sd.read_litematic(self.path, 512, 64, 512, 'NONE', 'NONE')     # x 512..513, z 512..514
        self.assertEqual(['r.1.1.mca'], sd.region_files(*sd.world_box(regs)))
        regs = sd.read_litematic(self.path, 512, 64, 512, 'CLOCKWISE_180', 'NONE')
        self.assertEqual(['r.0.0.mca', 'r.0.1.mca', 'r.1.0.mca', 'r.1.1.mca'], sd.region_files(*sd.world_box(regs)))

    def test_split_args(self):
        rest, r, m = sd.split_args(['--box', 'x.litematic', '1', '2', '3', '--rotation', 'clockwise_180', '--mirror', 'NONE'])
        self.assertEqual((['--box', 'x.litematic', '1', '2', '3'], 'CLOCKWISE_180', 'NONE'), (rest, r, m))
        self.assertEqual((['a'], 'NONE', 'NONE'), sd.split_args(['a']))


if __name__ == '__main__':
    unittest.main()
