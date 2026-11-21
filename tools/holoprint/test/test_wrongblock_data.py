# share-diff's side of HEL-Blueprint's live wrong-block outlines: the design file, and the normalisation the Java
# port (StateNorm.java) must match. Run: python -E -P -m unittest discover -s tools/holoprint/test
import json, os, tempfile, unittest
from pathlib import Path

import test_share_diff as tsd

HERE = Path(__file__).resolve().parent
PARITY = HERE / 'fixture' / 'norm-parity.json'


@unittest.skipUnless(tsd.HAVE, 'needs numpy and Live Backups/analysis (make-litematic.py, tile-diff.py)')
class NormParityTest(unittest.TestCase):

    def test_tile_diff_norm_matches_the_shared_fixture(self):
        # HEL-Blueprint's NormParityTest checks StateNorm.java against the same file.
        for case in json.loads(PARITY.read_text(encoding='utf-8')):
            self.assertEqual(case['out'], tsd.sd.td.norm(case['in']), case['in'])
            self.assertEqual(case['shape'], tsd.sd.shape_norm(case['out']), case['in'])

    def test_shape_only_differences_compare_equal(self):
        sn = lambda k: tsd.sd.shape_norm(tsd.sd.td.norm(k))
        same = [
            ('minecraft:oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]',
             'minecraft:oak_stairs[facing=east,half=bottom,shape=outer_left,waterlogged=false]'),
            ('minecraft:oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]',
             'minecraft:oak_fence[east=true,north=false,south=true,waterlogged=false,west=false]'),
            ('minecraft:cobblestone_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]',
             'minecraft:cobblestone_wall[east=tall,north=low,south=none,up=false,waterlogged=false,west=none]'),
            ('minecraft:glass_pane[east=false,north=false,south=false,waterlogged=false,west=false]',
             'minecraft:glass_pane[east=true,north=false,south=false,waterlogged=false,west=true]'),
            ('minecraft:pointed_dripstone[thickness=tip,vertical_direction=down,waterlogged=false]',
             'minecraft:pointed_dripstone[thickness=frustum,vertical_direction=down,waterlogged=false]'),
            ('minecraft:brown_mushroom_block[down=true,east=true,north=true,south=true,up=true,west=true]',
             'minecraft:brown_mushroom_block[down=false,east=true,north=false,south=true,up=true,west=false]'),
            ('minecraft:chest[facing=north,type=single,waterlogged=false]', 'minecraft:chest[facing=north,type=right,waterlogged=false]'),
            ('minecraft:cave_vines[age=5,berries=false]', 'minecraft:cave_vines_plant[berries=false]'),
            ('minecraft:bell[attachment=single_wall,facing=north,powered=false]',
             'minecraft:bell[attachment=double_wall,facing=north,powered=false]'),
        ]
        for a, b in same:
            self.assertEqual(sn(a), sn(b), (a, b))
        different = [
            ('minecraft:oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]',
             'minecraft:oak_stairs[facing=west,half=bottom,shape=straight,waterlogged=false]'),     # facing: the player's
            ('minecraft:oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]',
             'minecraft:oak_stairs[facing=east,half=top,shape=straight,waterlogged=false]'),        # half: the player's
            ('minecraft:chest[facing=north,type=single,waterlogged=false]', 'minecraft:chest[facing=east,type=single,waterlogged=false]'),
            ('minecraft:bell[attachment=floor,facing=north,powered=false]', 'minecraft:bell[attachment=ceiling,facing=north,powered=false]'),
            ('minecraft:oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]',
             'minecraft:spruce_fence[east=false,north=false,south=false,waterlogged=false,west=false]'),
            ('minecraft:cave_vines[age=5,berries=false]', 'minecraft:cave_vines_plant[berries=true]'),
            ('minecraft:snow[layers=1]', 'minecraft:snow[layers=2]'),                                 # the player's
        ]
        for a, b in different:
            self.assertNotEqual(sn(a), sn(b), (a, b))

    def test_shape_props_cover_what_was_asked_for(self):
        rules = tsd.sd.shape_rules()
        for block, prop in [('minecraft:oak_stairs', 'shape'), ('minecraft:oak_fence', 'north'),
                            ('minecraft:oak_fence_gate', 'in_wall'), ('minecraft:cobblestone_wall', 'up'),
                            ('minecraft:glass_pane', 'east'), ('minecraft:iron_bars', 'west'),
                            ('minecraft:redstone_wire', 'south'), ('minecraft:pointed_dripstone', 'thickness'),
                            ('minecraft:red_mushroom_block', 'down'), ('minecraft:chest', 'type'),
                            ('minecraft:trapped_chest', 'type'), ('minecraft:copper_chest', 'type'),
                            ('minecraft:vine', 'up'), ('minecraft:glow_lichen', 'north'), ('minecraft:sculk_vein', 'east'),
                            ('minecraft:tripwire', 'west')]:
            self.assertIn(prop, rules['drop'][block], block)
        for block, prop in [('minecraft:oak_stairs', 'facing'), ('minecraft:oak_stairs', 'half'),
                            ('minecraft:oak_fence_gate', 'open'), ('minecraft:chest', 'facing')]:
            self.assertNotIn(prop, rules['drop'][block], (block, prop))
        self.assertNotIn('minecraft:snow', rules['drop'], 'snow layers are chosen by the player')
        self.assertNotIn('minecraft:big_dripleaf_stem', rules['drop'], 'its updateShape only handles water')


@unittest.skipUnless(tsd.HAVE, 'needs numpy and Live Backups/analysis (make-litematic.py, tile-diff.py)')
class DefaultFillTest(unittest.TestCase):
    # 26.3 chunk palettes leave out properties at their default value; tile-diff fills them back in.

    def test_26_3_palette_entry_missing_default_properties(self):
        td, ml = tsd.sd.td, tsd.sd.ml
        defaults = td.default_props()
        # 26.3 shapes: a plain string, {'': name}, or {'id': name, 'properties': {non-default ones only}}
        self.assertEqual('minecraft:stripped_oak_log[axis=y]', td.fill_defaults(ml.state_key('minecraft:stripped_oak_log'), defaults))
        self.assertEqual('minecraft:stripped_oak_log[axis=y]',
                         td.fill_defaults(ml.state_key({'': (8, 'minecraft:stripped_oak_log')}), defaults))
        stairs = {'id': (8, 'minecraft:oak_stairs'), 'properties': (10, {'facing': (8, 'east')})}
        self.assertEqual('minecraft:oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]',
                         td.fill_defaults(ml.state_key(stairs), defaults), 'given values win, the rest are defaults')
        full = 'minecraft:oak_stairs[facing=west,half=top,shape=inner_left,waterlogged=true]'
        self.assertEqual(full, td.fill_defaults(full, defaults), 'a full key (older chunks, litematics) is unchanged')
        self.assertEqual('minecraft:stone', td.fill_defaults('minecraft:stone', defaults), 'no properties at all')
        self.assertEqual('minecraft:not_a_block', td.fill_defaults('minecraft:not_a_block', defaults))

    def test_filled_default_matches_the_design_key(self):
        # The 2026-11-21 false ghost: design stripped_oak_log[axis=y] vs a 26.3 live palette's plain stripped_oak_log.
        td = tsd.sd.td
        live = td.fill_defaults('minecraft:stripped_oak_log', td.default_props())
        self.assertEqual(tsd.sd.shape_norm(td.norm('minecraft:stripped_oak_log[axis=y]')), tsd.sd.shape_norm(td.norm(live)))


@unittest.skipUnless(tsd.HAVE, 'needs numpy and Live Backups/analysis (make-litematic.py, tile-diff.py)')
class DesignFileTest(unittest.TestCase):

    def test_round_trip_with_outside_cells_and_normalised_states(self):
        np = tsd.np
        sd = tsd.sd
        dkeys = ['minecraft:air', 'minecraft:grass_block[snowy=true]', 'minecraft:cave_air', 'minecraft:stone']
        dv = np.array([[[0, 1], [2, 3]], [[3, 3], [0, -1]]], np.int32)      # [y][z][x], -1 = outside every region
        inside = dv >= 0
        doc = sd.design_doc('T', (5, 60, -7), (2, 2, 2), dkeys, np.where(inside, dv, 0), inside)
        self.assertEqual([None, 'minecraft:air', 'minecraft:grass_block', 'minecraft:stone'], doc['palette'],
                         'normalised (snowy dropped, cave_air -> air) and de-duplicated')
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, 'T.design.json.gz')
            sd.write_design(path, doc)
            back, cells = sd.read_design(path)
        self.assertEqual(doc['palette'], back['palette'])
        self.assertEqual((5, 60, -7), tuple(back['origin']))
        self.assertEqual([[[1, 2], [1, 3]], [[3, 3], [1, 0]]], cells.tolist())

    def test_rotation_fixture_design_holds_the_placed_blocks(self):
        # The design is written after rotation, so it is world-aligned (the same file HEL-Blueprint's tests read).
        doc, cells = tsd.sd.read_design(str(HERE.parent.parent.parent / 'HEL-Blueprint' / 'src' / 'test' / 'resources'
                                             / 'rotation-fixture-cw180.design.json.gz'))
        x0, y0, z0 = doc['origin']
        got = {}
        for (y, z, x), i in tsd.np.ndenumerate(cells):
            if doc['palette'][i] not in (None, 'minecraft:air'):
                got[(x0 + x, y0 + y, z0 + z)] = doc['palette'][i]
        want = {p: tsd.sd.td.norm(k) for p, k in tsd.EXPECTED[('CLOCKWISE_180', 'NONE')].items()}
        self.assertEqual(want, got)


if __name__ == '__main__':
    unittest.main()
