# The ONE list of neighbour-computed ("shape") block-state properties, shared by HEL-Blueprint's wrong-block outlines
# (StateNorm.java) and share-diff's design-vs-live diff (shape_norm in share-diff.py).
#
# A correctly placed block can carry a different value for these until its neighbours exist (a stair is "straight"
# until the next stair goes down, a fence has no connections until the next post, a dripstone is a "tip" until the
# next piece goes under it). The design holds the finished value, so comparing them would call a correct block wrong.
# For COMPARISON only, these properties are dropped (or their neighbour-driven values merged). Everything a player
# chooses when placing (facing, half, type of slabs, axis, rotation, open, hinge, floor/ceiling attachment, ...) stays.
#
# Each rule names the vanilla 26.3 block class whose updateShape (BlockState.updateShape -> Block.updateShape) sets
# those properties from neighbours; checked against the 26.3 server's bytecode (javap of every updateShape override,
# 2026-11-21). Blocks are matched by class or any superclass, using vanilla-transform/block-classes-26.3.json.
#
#   python -E -P tools/holoprint/make_shape_props.py     -> HEL-Blueprint/src/main/resources/shape-props.json
import json, sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
CLASSES = HERE / 'vanilla-transform' / 'block-classes-26.3.json'
OUT = HERE.parent.parent / 'HEL-Blueprint' / 'src' / 'main' / 'resources' / 'shape-props.json'
NESW = ['north', 'east', 'south', 'west']

# (vanilla class, properties dropped for comparison, why)
DROP = [
    ('StairBlock', ['shape'],
     'StairBlock.updateShape -> getStairsShape: straight / inner / outer follows the stairs beside it'),
    ('FenceBlock', NESW,
     'FenceBlock.updateShape -> connectsTo: a side connects only once the next fence/wall/solid block is there'),
    ('IronBarsBlock', NESW,
     'IronBarsBlock (glass panes, iron and copper bars) .updateShape: sides follow the neighbours'),
    ('WallBlock', NESW + ['up'],
     'WallBlock.updateShape: none/low/tall per side and the centre post follow the neighbours'),
    ('FenceGateBlock', ['in_wall'],
     'FenceGateBlock.updateShape: in_wall (lowered gate) is set when a wall is beside it'),
    ('RedstoneWireBlock', NESW,
     'RedstoneWireBlock.updateShape -> getConnectionState: none/side/up follows the wire and blocks around it'),
    ('TripWireBlock', NESW + ['attached'],
     'TripWireBlock.updateShape -> shouldConnectTo: sides follow the neighbours; attached is set by the hooks'),
    ('TripWireHookBlock', ['attached'],
     'TripWireHookBlock: attached is set once a complete tripwire line reaches another hook'),
    ('VineBlock', NESW + ['up'],
     'VineBlock.updateShape -> getUpdatedState: faces drop when what they hang on is gone, up follows the block above'),
    ('MultifaceBlock', NESW + ['up', 'down'],
     'MultifaceBlock (glow lichen, sculk vein, resin clump) .updateShape: faces drop without support'),
    ('HugeMushroomBlock', NESW + ['up', 'down'],
     'HugeMushroomBlock.updateShape: a face turns off where another mushroom block touches it'),
    ('ChorusPlantBlock', NESW + ['up', 'down'],
     'ChorusPlantBlock (PipeBlock) .updateShape: arms connect to the plant pieces around it'),
    ('MossyCarpetBlock', NESW + ['bottom'],
     'MossyCarpetBlock (pale moss carpet) .updateShape -> getUpdatedState: side walls and bottom follow the neighbours'),
    ('ChestBlock', ['type'],
     'ChestBlock (chests, trapped and copper chests) .updateShape: single/left/right follows the chest beside it'),
    ('SpeleothemBlock', ['thickness'],
     'SpeleothemBlock (pointed dripstone) .updateShape -> calculateSpeleothemThickness: tip/frustum/middle/base '
     'follows the pieces above and below (found live 2026-11-21: want frustum, have tip)'),
    ('HangingMossBlock', ['tip'],
     'HangingMossBlock (pale hanging moss) .updateShape: tip is set when nothing hangs below'),
    ('RepeaterBlock', ['locked'],
     'RepeaterBlock.updateShape: locked follows a powered repeater/comparator pointing into its side'),
]

# (vanilla class, property, {neighbour-driven value: the value it's compared as}, why)
MERGE = [
    ('BellBlock', 'attachment', {'double_wall': 'single_wall'},
     'BellBlock.updateShape: a wall bell flips between single_wall and double_wall with the block behind it; '
     'floor / ceiling stay (the player chose them)'),
]

# (block id, compared as, why): growing plants swap between head and body blocks by themselves
# (GrowingPlantBodyBlock / GrowingPlantHeadBlock.updateShape).
SAME_BLOCK = [
    ('minecraft:cave_vines_plant', 'minecraft:cave_vines', 'the lowest piece is always the head'),
    ('minecraft:weeping_vines_plant', 'minecraft:weeping_vines', 'the lowest piece is always the head'),
    ('minecraft:twisting_vines_plant', 'minecraft:twisting_vines', 'the top piece is always the head'),
    ('minecraft:kelp_plant', 'minecraft:kelp', 'the top piece is always the head'),
]


def build():
    blocks = json.loads(CLASSES.read_text(encoding='utf-8'))['blocks']
    drop, merge = {}, {}
    rules = []
    for cls, props, why in DROP:
        ids = sorted(b for b, info in blocks.items() if cls in info['classes'])
        if not ids:
            sys.exit(f'no 26.3 block has class {cls}')
        for b in ids:
            missing = [p for p in props if p not in blocks[b]['properties']]
            if missing:
                sys.exit(f'{b} ({cls}) has no {missing}')
            drop.setdefault(b, set()).update(props)
        rules.append({'class': cls, 'drop': props, 'why': why, 'blocks': ids})
    for cls, prop, values, why in MERGE:
        ids = sorted(b for b, info in blocks.items() if cls in info['classes'])
        if not ids or any(prop not in blocks[b]['properties'] for b in ids):
            sys.exit(f'{cls}: {prop} missing')
        for b in ids:
            merge.setdefault(b, {})[prop] = values
        rules.append({'class': cls, 'merge': {prop: values}, 'why': why, 'blocks': ids})
    same = {}
    for a, b, why in SAME_BLOCK:
        if a not in blocks or b not in blocks:
            sys.exit(f'{a} / {b} not in 26.3')
        same[a] = b
        rules.append({'same_block': [a, b], 'why': why})
    return {
        '_comment': 'Generated by tools/holoprint/make_shape_props.py from vanilla 26.3 classes; do not edit by hand. '
                    'Neighbour-computed block-state properties, ignored when comparing a design with the live world '
                    '(HEL-Blueprint StateNorm.compareKey, share-diff shape_norm).',
        'version': '26.3',
        'drop': {b: sorted(p) for b, p in sorted(drop.items())},
        'merge': {b: m for b, m in sorted(merge.items())},
        'same_block': same,
        'rules': rules,
    }


if __name__ == '__main__':
    doc = build()
    OUT.write_text(json.dumps(doc, indent=1) + '\n', encoding='utf-8', newline='\n')
    print(f'{len(doc["drop"])} blocks with dropped properties, {len(doc["merge"])} merged, '
          f'{len(doc["same_block"])} same-block pairs -> {OUT}')
