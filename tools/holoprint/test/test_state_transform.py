# Tests for state_transform.py (block-state rotate / mirror for rotated Litematica placements).
# Run: python -E -P -m unittest discover -s tools/holoprint/test   (also run by `gradlew build`, task checkPackTools)
import gzip, importlib.util, json, unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location('state_transform', HERE.parent / 'state_transform.py')
st = importlib.util.module_from_spec(spec)
spec.loader.exec_module(st)

VANILLA = HERE.parent / 'vanilla-transform' / 'transforms-26.3.json.gz'
OPS = ('CLOCKWISE_90', 'CLOCKWISE_180', 'COUNTERCLOCKWISE_90', 'LEFT_RIGHT', 'FRONT_BACK')


def vanilla():
    return json.load(gzip.open(VANILLA, 'rt', encoding='utf-8'))


def apply(key, op):
    return st.rotate(key, op) if op in st.ROTATIONS else st.mirror(key, op)


class TableTest(unittest.TestCase):
    """Hand-checked cases for every row of the property table."""

    def check(self, key, expected):
        for op, want in expected.items():
            with self.subTest(key=key, op=op):
                self.assertEqual(want, apply(key, op))

    def test_facing_horizontal_and_vertical(self):
        self.check('minecraft:furnace[facing=north,lit=false]', {
            'CLOCKWISE_90': 'minecraft:furnace[facing=east,lit=false]',
            'CLOCKWISE_180': 'minecraft:furnace[facing=south,lit=false]',
            'COUNTERCLOCKWISE_90': 'minecraft:furnace[facing=west,lit=false]',
            'LEFT_RIGHT': 'minecraft:furnace[facing=south,lit=false]',
            'FRONT_BACK': 'minecraft:furnace[facing=north,lit=false]'})
        self.check('minecraft:observer[facing=up,powered=false]', {op: 'minecraft:observer[facing=up,powered=false]' for op in OPS})

    def test_axis(self):
        self.check('minecraft:oak_log[axis=x]', {'CLOCKWISE_90': 'minecraft:oak_log[axis=z]', 'CLOCKWISE_180': 'minecraft:oak_log[axis=x]',
                                                 'COUNTERCLOCKWISE_90': 'minecraft:oak_log[axis=z]', 'LEFT_RIGHT': 'minecraft:oak_log[axis=x]'})
        self.check('minecraft:oak_log[axis=y]', {op: 'minecraft:oak_log[axis=y]' for op in OPS})

    def test_sign_rotation(self):
        self.check('minecraft:oak_sign[rotation=1,waterlogged=false]', {
            'CLOCKWISE_90': 'minecraft:oak_sign[rotation=5,waterlogged=false]',
            'CLOCKWISE_180': 'minecraft:oak_sign[rotation=9,waterlogged=false]',
            'COUNTERCLOCKWISE_90': 'minecraft:oak_sign[rotation=13,waterlogged=false]',
            'LEFT_RIGHT': 'minecraft:oak_sign[rotation=7,waterlogged=false]',
            'FRONT_BACK': 'minecraft:oak_sign[rotation=15,waterlogged=false]'})

    def test_stairs(self):
        # Facing along the mirror axis: facing flips and left/right swap.
        self.check('minecraft:oak_stairs[facing=north,half=top,shape=outer_left,waterlogged=false]', {
            'CLOCKWISE_90': 'minecraft:oak_stairs[facing=east,half=top,shape=outer_left,waterlogged=false]',
            'LEFT_RIGHT': 'minecraft:oak_stairs[facing=south,half=top,shape=outer_right,waterlogged=false]',
            # Facing across the mirror axis: facing stays, left/right still swap (vanilla leaves it: see the module).
            'FRONT_BACK': 'minecraft:oak_stairs[facing=north,half=top,shape=outer_right,waterlogged=false]'})
        self.check('minecraft:oak_stairs[facing=east,half=bottom,shape=inner_left,waterlogged=false]', {
            'FRONT_BACK': 'minecraft:oak_stairs[facing=west,half=bottom,shape=inner_right,waterlogged=false]'})
        self.check('minecraft:oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]', {
            'LEFT_RIGHT': 'minecraft:oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]'})

    def test_rails(self):
        self.check('minecraft:rail[shape=north_east,waterlogged=false]', {
            'CLOCKWISE_90': 'minecraft:rail[shape=south_east,waterlogged=false]',
            'CLOCKWISE_180': 'minecraft:rail[shape=south_west,waterlogged=false]',
            'COUNTERCLOCKWISE_90': 'minecraft:rail[shape=north_west,waterlogged=false]',
            'LEFT_RIGHT': 'minecraft:rail[shape=south_east,waterlogged=false]',
            'FRONT_BACK': 'minecraft:rail[shape=north_west,waterlogged=false]'})
        self.check('minecraft:powered_rail[powered=false,shape=ascending_north,waterlogged=false]', {
            'CLOCKWISE_90': 'minecraft:powered_rail[powered=false,shape=ascending_east,waterlogged=false]',
            'LEFT_RIGHT': 'minecraft:powered_rail[powered=false,shape=ascending_south,waterlogged=false]',
            'FRONT_BACK': 'minecraft:powered_rail[powered=false,shape=ascending_north,waterlogged=false]'})
        self.check('minecraft:rail[shape=north_south,waterlogged=false]', {
            'CLOCKWISE_90': 'minecraft:rail[shape=east_west,waterlogged=false]',
            'CLOCKWISE_180': 'minecraft:rail[shape=north_south,waterlogged=false]'})

    def test_side_connections(self):
        self.check('minecraft:cobblestone_wall[east=low,north=tall,south=none,up=true,waterlogged=false,west=none]', {
            'CLOCKWISE_90': 'minecraft:cobblestone_wall[east=tall,north=none,south=low,up=true,waterlogged=false,west=none]',
            'LEFT_RIGHT': 'minecraft:cobblestone_wall[east=low,north=none,south=tall,up=true,waterlogged=false,west=none]',
            'FRONT_BACK': 'minecraft:cobblestone_wall[east=none,north=tall,south=none,up=true,waterlogged=false,west=low]'})
        self.check('minecraft:redstone_wire[east=side,north=up,power=0,south=none,west=none]', {
            'COUNTERCLOCKWISE_90': 'minecraft:redstone_wire[east=none,north=side,power=0,south=none,west=up]'})
        self.check('minecraft:glow_lichen[down=true,east=false,north=true,south=false,up=false,waterlogged=false,west=false]', {
            'CLOCKWISE_90': 'minecraft:glow_lichen[down=true,east=true,north=false,south=false,up=false,waterlogged=false,west=false]'})

    def test_door_hinge_and_chest_type(self):
        self.check('minecraft:oak_door[facing=north,half=upper,hinge=left,open=false,powered=false]', {
            'CLOCKWISE_90': 'minecraft:oak_door[facing=east,half=upper,hinge=left,open=false,powered=false]',
            'LEFT_RIGHT': 'minecraft:oak_door[facing=south,half=upper,hinge=right,open=false,powered=false]',
            'FRONT_BACK': 'minecraft:oak_door[facing=north,half=upper,hinge=right,open=false,powered=false]'})
        self.check('minecraft:trapped_chest[facing=east,type=left,waterlogged=false]', {
            'CLOCKWISE_90': 'minecraft:trapped_chest[facing=south,type=left,waterlogged=false]',
            'FRONT_BACK': 'minecraft:trapped_chest[facing=west,type=right,waterlogged=false]'})
        self.check('minecraft:oak_slab[type=top,waterlogged=false]', {op: 'minecraft:oak_slab[type=top,waterlogged=false]' for op in OPS})

    def test_orientation(self):
        self.check('minecraft:crafter[crafting=false,orientation=north_up,triggered=false]', {
            'CLOCKWISE_90': 'minecraft:crafter[crafting=false,orientation=east_up,triggered=false]'})
        self.check('minecraft:jigsaw[orientation=down_east]', {
            'CLOCKWISE_90': 'minecraft:jigsaw[orientation=down_south]', 'FRONT_BACK': 'minecraft:jigsaw[orientation=down_west]'})

    def test_untouched(self):
        for key in ('minecraft:stone', 'minecraft:white_bed[facing=north,occupied=false,part=head]',
                    'minecraft:bell[attachment=floor,facing=north,powered=false]'):
            self.assertEqual(st.place(key, 'NONE', 'NONE'), key)
        self.assertEqual('minecraft:white_bed[facing=south,occupied=false,part=head]',
                         st.rotate('minecraft:white_bed[facing=north,occupied=false,part=head]', 'CLOCKWISE_180'), 'part untouched')

    def test_place_is_mirror_then_rotate(self):
        k = 'minecraft:oak_stairs[facing=east,half=bottom,shape=outer_left,waterlogged=false]'
        self.assertEqual(st.rotate(st.mirror(k, 'LEFT_RIGHT'), 'CLOCKWISE_90'), st.place(k, 'CLOCKWISE_90', 'LEFT_RIGHT'))
        self.assertEqual('minecraft:oak_stairs[facing=south,half=bottom,shape=outer_right,waterlogged=false]',
                         st.place(k, 'CLOCKWISE_90', 'LEFT_RIGHT'))

    def test_bad_names_raise(self):
        with self.assertRaises(ValueError):
            st.rotate('minecraft:stone', 'CLOCKWISE_45')
        with self.assertRaises(ValueError):
            st.mirror('minecraft:stone', 'UP_DOWN')


class AllStatesTest(unittest.TestCase):
    """Every 26.3 block state, against vanilla's own BlockState.rotate / mirror."""

    @classmethod
    def setUpClass(cls):
        cls.v = vanilla()
        cls.keys = list(cls.v['changed'])

    def test_four_quarter_turns_and_two_mirrors_are_identity(self):
        for k in self.keys:
            r = k
            for _ in range(4):
                r = st.rotate(r, 'CLOCKWISE_90')
            self.assertEqual(k, r)
            self.assertEqual(st.rotate(st.rotate(k, 'CLOCKWISE_90'), 'CLOCKWISE_90'), st.rotate(k, 'CLOCKWISE_180'), k)
            self.assertEqual(st.rotate(st.rotate(k, 'CLOCKWISE_180'), 'CLOCKWISE_90'), st.rotate(k, 'COUNTERCLOCKWISE_90'), k)
            for m in ('LEFT_RIGHT', 'FRONT_BACK'):
                self.assertEqual(k, st.mirror(st.mirror(k, m), m), (k, m))

    def test_every_rotation_and_mirror_combination_round_trips(self):
        inverse = {'NONE': 'NONE', 'CLOCKWISE_90': 'COUNTERCLOCKWISE_90', 'CLOCKWISE_180': 'CLOCKWISE_180',
                   'COUNTERCLOCKWISE_90': 'CLOCKWISE_90'}
        for k in self.keys:
            for r in st.ROTATIONS:
                for m in st.MIRRORS:
                    placed = st.place(k, r, m)
                    self.assertEqual(k, st.mirror(st.rotate(placed, inverse[r]), m), (k, r, m))

    def test_matches_vanilla_except_the_documented_cases(self):
        changed = self.v['changed']
        self.assertEqual(35723, self.v['states'])
        deviations = 0
        for k in self.keys:
            for op in OPS:
                mine, van = apply(k, op), changed[k].get(op, k)
                if mine == van:
                    continue
                # Only stairs' shape and chests' type may differ, only under a mirror, only by a left/right swap.
                name, p_mine = st.parse(mine)
                _, p_van = st.parse(van)
                diff = {p for p in p_mine if p_mine[p] != p_van[p]}
                self.assertIn(op, ('LEFT_RIGHT', 'FRONT_BACK'), (k, op, mine, van))
                if name.endswith('_stairs'):
                    self.assertEqual({'shape'}, diff, (k, op, mine, van))
                    self.assertEqual(p_van['shape'].replace('left', 'X').replace('right', 'left').replace('X', 'right'), p_mine['shape'])
                else:
                    self.assertTrue(name.endswith('chest'), (k, op, mine, van))
                    self.assertEqual({'type'}, diff, (k, op, mine, van))
                deviations += 1
        self.assertGreater(deviations, 0)

    def test_states_vanilla_never_changes_stay_unchanged(self):
        # A few states not in the dump (no transform changes them) must come through untouched.
        for k in ('minecraft:stone', 'minecraft:oak_slab[type=bottom,waterlogged=false]',
                  'minecraft:oak_leaves[distance=7,persistent=false,waterlogged=false]'):
            self.assertNotIn(k, self.v['changed'])
            for op in OPS:
                self.assertEqual(k, apply(k, op))


class PositionTest(unittest.TestCase):

    def test_transform_pos_matches_litematica(self):
        # PositionUtils.getTransformedBlockPos, Litematica 26.3.
        self.assertEqual((-3, 2, 1), st.transform_pos(1, 2, 3, 'CLOCKWISE_90'))
        self.assertEqual((3, 2, -1), st.transform_pos(1, 2, 3, 'COUNTERCLOCKWISE_90'))
        self.assertEqual((-1, 2, -3), st.transform_pos(1, 2, 3, 'CLOCKWISE_180'))
        self.assertEqual((1, 2, -3), st.transform_pos(1, 2, 3, 'NONE', 'LEFT_RIGHT'))
        self.assertEqual((-1, 2, 3), st.transform_pos(1, 2, 3, 'NONE', 'FRONT_BACK'))
        self.assertEqual((3, 2, 1), st.transform_pos(1, 2, 3, 'CLOCKWISE_90', 'LEFT_RIGHT'), 'mirror first, then rotate')


if __name__ == '__main__':
    unittest.main()
