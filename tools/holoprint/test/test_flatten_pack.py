# Golden-file tests for flatten-pack.py on a tiny HoloPrint-shaped pack (test/fixture/tiny-pack).
# Run: python -E -P -m unittest discover -s tools/holoprint/test   (also run by `gradlew build`, task checkPackTools)
# After an intended change to the output, regenerate with HEL_UPDATE_GOLDEN=1 and review the diff before committing.
import importlib.util, itertools, json, os, unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location('flatten_pack', HERE.parent / 'flatten-pack.py')
fp = importlib.util.module_from_spec(spec)
spec.loader.exec_module(fp)

FIXTURE = HERE / 'fixture' / 'tiny-pack'
GOLDEN = HERE / 'golden'
CASES = [('blueprint', 'server'), ('blueprint', 'holoprint'), ('leashknot', 'server')]


def fixture_files():
    return {p.relative_to(FIXTURE).as_posix(): p.read_bytes() for p in sorted(FIXTURE.rglob('*')) if p.is_file()}


def run(variant, controls):
    counter = itertools.count(1)
    return fp.flatten(fixture_files(), variant, controls, new_uuid=lambda: f'11111111-1111-4111-8111-{next(counter):012d}')


def entity(out):
    return json.loads(out['entity/houseofel_blueprint.entity.json'])['minecraft:client_entity']['description']


class GoldenTest(unittest.TestCase):

    def test_matches_golden(self):
        update = os.environ.get('HEL_UPDATE_GOLDEN') == '1'
        for variant, controls in CASES:
            with self.subTest(variant=variant, controls=controls):
                out = run(variant, controls)
                case = GOLDEN / f'{variant}-{controls}'
                if update:
                    for n, b in out.items():
                        (case / n).parent.mkdir(parents=True, exist_ok=True)
                        (case / n).write_bytes(b)
                expected = {p.relative_to(case).as_posix(): p.read_bytes() for p in sorted(case.rglob('*')) if p.is_file()}
                self.assertEqual(sorted(expected), sorted(out), 'file list')
                for n in expected:
                    self.assertEqual(expected[n], out[n], n)


class RewriteTest(unittest.TestCase):

    def test_server_controls_appended_as_own_entry(self):
        pre = entity(run('blueprint', 'server'))['scripts']['pre_animation']
        self.assertEqual(2, len(pre))
        self.assertEqual('!v.hologram_activated?{return 0;};', pre[0], "HoloPrint's own script is untouched")
        self.assertEqual(fp.SERVER_CONTROLS, pre[1])

    def test_structure_geometry_gets_wide_visible_bounds(self):
        files = fixture_files()
        files['models/entity/holoprint.hologram.geo.json'] = json.dumps({'minecraft:geometry': [
            {'description': {'identifier': 'geometry.holoprint.hologram.wrong_block_overlay'}, 'bones': []},
            {'description': {'identifier': 'geometry.holoprint.hologram_0', 'texture_width': 16}, 'bones': []}]}).encode()
        out = fp.flatten(files, 'blueprint', 'server')
        geos = json.loads(out['models/entity/holoprint.hologram.geo.json'])['minecraft:geometry']
        self.assertNotIn('visible_bounds_width', geos[0]['description'], 'overlays untouched')
        d = geos[1]['description']
        self.assertEqual((fp.VISIBLE_BOUNDS, fp.VISIBLE_BOUNDS, [0, 0, 0]),
                         (d['visible_bounds_width'], d['visible_bounds_height'], d['visible_bounds_offset']))
        self.assertEqual(16, d['texture_width'])

    def test_holoprint_controls_leave_script_alone(self):
        desc = entity(run('blueprint', 'holoprint'))
        self.assertEqual(['!v.hologram_activated?{return 0;};'], desc['scripts']['pre_animation'])
        self.assertEqual('houseofel:blueprint', desc['identifier'])

    def test_rewrite_is_idempotent(self):
        ent = json.loads((FIXTURE / 'subpacks/default/entity/armor_stand.entity.json').read_text())
        fp.add_server_controls(fp.add_server_controls(ent))
        self.assertEqual(2, len(ent['minecraft:client_entity']['description']['scripts']['pre_animation']))

    def test_string_pre_animation_becomes_list(self):
        ent = {'minecraft:client_entity': {'description': {'scripts': {'pre_animation': 'v.a=1;'}}}}
        fp.add_server_controls(ent)
        self.assertEqual(['v.a=1;', fp.SERVER_CONTROLS], ent['minecraft:client_entity']['description']['scripts']['pre_animation'])

    def test_script_reads_all_four_properties_and_writes_holoprint_state(self):
        s = fp.SERVER_CONTROLS
        for prop in ('visible', 'opacity', 'layer_mode', 'layer'):
            self.assertIn(f"q.property('houseofel:{prop}')", s)
        for var in ('v.hologram.rendering=', 'v.hologram.texture_index=', 'v.hologram.layer=', 'v.hologram.layer_mode='):
            self.assertIn(var, s)
        self.assertTrue(s.startswith("q.has_property('houseofel:visible')?"), 'guarded when properties are missing')
        self.assertEqual(s.count('{'), s.count('}'))
        self.assertEqual(s.count('('), s.count(')'))

    def test_leashknot_ignores_controls(self):
        out = run('leashknot', 'server')
        self.assertNotIn('entity/houseofel_blueprint.entity.json', out)
        self.assertIn('entity/leash_knot.entity.json', out)
        self.assertNotIn(b'houseofel:', b''.join(out.values()))

    def test_manifest_flattened(self):
        m = json.loads(run('blueprint', 'server')['manifest.json'])
        self.assertNotIn('subpacks', m)
        self.assertEqual('Tiny (blueprint)', m['header']['name'])
        self.assertNotEqual('00000000-0000-4000-8000-000000000001', m['header']['uuid'])

    def test_unknown_controls_rejected(self):
        with self.assertRaises(ValueError):
            fp.flatten(fixture_files(), 'blueprint', 'nope')


if __name__ == '__main__':
    unittest.main()
