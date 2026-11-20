# Block-state rotate / mirror for placing a Litematica schematic with rotation + mirror (share-diff.py).
#
# Keys are "id[prop=value,...]" with props sorted by name (make-litematic.state_key's format).
# Names follow Minecraft: Rotation NONE / CLOCKWISE_90 / CLOCKWISE_180 / COUNTERCLOCKWISE_90 (clockwise seen from
# above: north -> east -> south -> west), Mirror NONE / LEFT_RIGHT (flips z: north <-> south) / FRONT_BACK
# (flips x: east <-> west). A placement applies the mirror first, then the rotation (Litematica's
# SchematicPlacingUtils.placeBlocksWithinChunk: state.mirror(mirror) then state.rotate(rotation)).
#
# THE PROPERTY TABLE (everything that changes; any other property is left as it is):
#
#   property                    values                          rotate                       mirror
#   --------------------------  ------------------------------  ---------------------------  ---------------------------
#   facing                      north/east/south/west/up/down   horizontal turn; up/down     flip along the mirror axis
#                               (stairs, doors, logs-likes...)  stay
#   north/east/south/west       any (fences, panes, walls       the four values move with    swap the two sides on the
#                               none/low/tall, redstone wire    their side                   mirror axis
#                               none/side/up, mushroom blocks,
#                               vines, glow lichen, sculk vein)
#   rotation                    0..15 (signs, banners, skulls)  + 4 per quarter turn         LEFT_RIGHT 8 - r,
#                                                                                            FRONT_BACK 16 - r (mod 16)
#   axis                        x/y/z (logs, pillars, portal)   x <-> z on 90 / 270          -
#   orientation                 <front>_<top> (crafter, jigsaw) both directions turn         both directions flip
#   shape (rails)               north_south, ascending_east,    each named direction turns   each named direction flips
#                               south_east, ...                 (north_east -> south_east)
#   shape (stairs)              straight/inner_*/outer_*        -                            left <-> right   (*)
#   hinge                       left/right (doors)              -                            left <-> right
#   type (chests)               single/left/right               -                            left <-> right   (*)
#   half, part, type (slabs), attachment, face, ...             -                            -
#
# Vanilla exceptions kept as vanilla has them:
#   anvil, chipped_anvil, damaged_anvil    rotate only; mirror leaves them as they are (AnvilBlock has no mirror)
#   fire, chorus_plant                     north/east/south/west never move (no rotate/mirror override)
#
# (*) Where this differs from vanilla 26.3 on purpose. Vanilla StairBlock.mirror only swaps the shape when the
#     stair faces along the mirror axis, and keeps inner_left/inner_right under FRONT_BACK; ChestBlock never swaps
#     left/right (Litematica only swaps the two halves' inventories). In the world, a player-placed stair's shape and
#     a double chest's halves come out the geometric way, and share-diff compares the design with the live world, so
#     the vanilla results would show correctly built stairs/chests as still to place. Every other state matches
#     vanilla exactly: test_state_transform.py checks all 35723 states against vanilla's own rotate/mirror
#     (vanilla-transform/transforms-26.3.json.gz, made by vanilla-transform/run_dump.py).

ROTATIONS = ('NONE', 'CLOCKWISE_90', 'CLOCKWISE_180', 'COUNTERCLOCKWISE_90')
MIRRORS = ('NONE', 'LEFT_RIGHT', 'FRONT_BACK')

HORIZONTAL = ('north', 'east', 'south', 'west')     # clockwise order
SIDES = set(HORIZONTAL)
_QUARTERS = {r: i for i, r in enumerate(ROTATIONS)}
_MIRROR_DIR = {'LEFT_RIGHT': {'north': 'south', 'south': 'north'}, 'FRONT_BACK': {'east': 'west', 'west': 'east'}}
_LR = {'left': 'right', 'right': 'left'}
NO_MIRROR = {'minecraft:anvil', 'minecraft:chipped_anvil', 'minecraft:damaged_anvil'}
FIXED_SIDES = {'minecraft:fire', 'minecraft:chorus_plant'}


def rotate_dir(d, rotation):
    if d not in SIDES:
        return d
    return HORIZONTAL[(HORIZONTAL.index(d) + _QUARTERS[rotation]) % 4]


def mirror_dir(d, mirror):
    return _MIRROR_DIR.get(mirror, {}).get(d, d)


def _rail_shape(shape, f):
    """Rail shapes name one or two directions: north_south, ascending_east, south_east, ..."""
    if shape.startswith('ascending_'):
        return 'ascending_' + f(shape[len('ascending_'):])
    a, _, b = shape.partition('_')
    if a in SIDES and b in SIDES:
        a, b = f(a), f(b)
        if {a, b} == {'north', 'south'}:
            return 'north_south'
        if {a, b} == {'east', 'west'}:
            return 'east_west'
        # Curves are named north/south first: north_east, north_west, south_east, south_west.
        ns = a if a in ('north', 'south') else b
        ew = b if ns == a else a
        return ns + '_' + ew
    return shape


def _is_rail_shape(v):
    return v.startswith('ascending_') or v in ('north_south', 'east_west', 'north_east', 'north_west', 'south_east', 'south_west')


def _transform_props(name, props, f, rotation=None, mirror=None):
    """props: dict. f: direction map. Exactly one of rotation / mirror is set."""
    out = dict(props)
    if mirror and name in NO_MIRROR:
        return out
    if 'facing' in props:
        out['facing'] = f(props['facing'])
    if SIDES <= props.keys() and name not in FIXED_SIDES:
        for side in HORIZONTAL:
            out[f(side)] = props[side]
    if 'rotation' in props and props['rotation'].isdigit():
        r = int(props['rotation'])
        if rotation:
            r = r + 4 * _QUARTERS[rotation]
        elif mirror == 'LEFT_RIGHT':
            r = 8 - r
        elif mirror == 'FRONT_BACK':
            r = 16 - r
        out['rotation'] = str(r % 16)
    if rotation in ('CLOCKWISE_90', 'COUNTERCLOCKWISE_90') and props.get('axis') in ('x', 'z'):
        out['axis'] = 'z' if props['axis'] == 'x' else 'x'
    if 'orientation' in props and '_' in props['orientation']:
        front, top = props['orientation'].split('_', 1)
        out['orientation'] = f(front) + '_' + f(top)
    shape = props.get('shape')
    if shape is not None:
        if _is_rail_shape(shape):
            out['shape'] = _rail_shape(shape, f)
        elif mirror and ('_left' in shape or '_right' in shape):     # stairs (geometric, see (*) above)
            out['shape'] = shape.replace('_left', '_RIGHT').replace('_right', '_left').replace('_RIGHT', '_right')
    if mirror and props.get('hinge') in _LR:
        out['hinge'] = _LR[props['hinge']]
    if mirror and props.get('type') in _LR:                        # chests (geometric, see (*) above)
        out['type'] = _LR[props['type']]
    return out


def parse(key):
    name, _, rest = key.partition('[')
    props = dict(p.split('=', 1) for p in rest.rstrip(']').split(',') if p) if rest else {}
    return name, props


def unparse(name, props):
    return name + ('[' + ','.join(f'{k}={props[k]}' for k in sorted(props)) + ']' if props else '')


def rotate(key, rotation):
    if rotation == 'NONE':
        return key
    if rotation not in ROTATIONS:
        raise ValueError('unknown rotation ' + rotation)
    name, props = parse(key)
    return unparse(name, _transform_props(name, props, lambda d: rotate_dir(d, rotation), rotation=rotation)) if props else key


def mirror(key, mirror_):
    if mirror_ == 'NONE':
        return key
    if mirror_ not in MIRRORS:
        raise ValueError('unknown mirror ' + mirror_)
    name, props = parse(key)
    return unparse(name, _transform_props(name, props, lambda d: mirror_dir(d, mirror_), mirror=mirror_)) if props else key


def place(key, rotation='NONE', mirror_='NONE'):
    """What Litematica places for this schematic state: mirror first, then rotate."""
    return rotate(mirror(key, mirror_), rotation)


# ---------------------------------------------------------------- positions (Litematica PositionUtils)

def transform_pos(x, y, z, rotation='NONE', mirror_='NONE'):
    """PositionUtils.getTransformedBlockPos: mirror, then rotate, around (0, 0, 0)."""
    if mirror_ == 'LEFT_RIGHT':
        z = -z
    elif mirror_ == 'FRONT_BACK':
        x = -x
    if rotation == 'CLOCKWISE_90':
        return -z, y, x
    if rotation == 'COUNTERCLOCKWISE_90':
        return z, y, -x
    if rotation == 'CLOCKWISE_180':
        return -x, y, -z
    return x, y, z
