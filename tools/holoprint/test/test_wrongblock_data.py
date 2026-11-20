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
