# Any shared .litematic -> Bedrock .mcstructure (diff against a live copy), for the auto-sync watcher.
# Reuses tile-diff.py's live reader, Geyser mapping and .mcstructure writer.
#
# Usage:
#   python -E -P share-diff.py <litematic> <ox> <oy> <oz> <live copy dir> <geyser jar> <blocks.json> <out dir> <id>
#   python -E -P share-diff.py --box <litematic> <ox> <oy> <oz>      (prints the world box + region files needed)
# Both take --rotation <NONE|CLOCKWISE_90|CLOCKWISE_180|COUNTERCLOCKWISE_90> and --mirror <NONE|LEFT_RIGHT|FRONT_BACK>
# (placements.json "rotation" / "mirror"; default NONE). The placement is baked into the design the way Litematica
# places it (SchematicPlacingUtils / PositionUtils, sakura-ryoko/litematica 26.3): every block's schematic-relative
# position is mirrored, then rotated, around the placement origin, and its state goes through
# state_transform.place (mirror, then rotate). Syncmatica shares carry no sub-region overrides, so each region sits
# at its stored Position with no rotation/mirror of its own. The world box, region-file list and reported
# origin/size all come from the transformed blocks, so nothing downstream needs to know about the rotation.
#
# Output: <out>/<id>.diff.mcstructure + <id>.diff.json  (same shape as tile-diff.py's report)
#         <out>/<id>.design.json.gz  the whole design box for HEL-Blueprint's live wrong-block outlines (see write_design)
# Lives in Plugin-Source/tools/holoprint since 2026-11-20 (a stub at tools/holoprint-headless/share-diff.py runs it).
import os, sys, json, gzip, base64, collections, importlib.util
import numpy as np

an = r"D:\Projects\House of EL\Live Backups\analysis"
def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m); return m
ml = load('ml', os.path.join(an, 'make-litematic.py'))
td = load('td', os.path.join(an, 'holoprint', 'tile-diff.py'))
st = load('state_transform', os.path.join(os.path.dirname(os.path.abspath(__file__)), 'state_transform.py'))

# Neighbour-computed properties (stair shape, fence/wall/pane sides, dripstone thickness, chest type, ...): one list,
# made by make_shape_props.py from vanilla 26.3 and shared with HEL-Blueprint's StateNorm.compareKey.
SHAPE_PROPS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'HEL-Blueprint', 'src', 'main',
                           'resources', 'shape-props.json')
_shape = None

def shape_rules():
    global _shape
    if _shape is None:
        with open(SHAPE_PROPS, encoding='utf-8') as f:
            _shape = json.load(f)
    return _shape

def shape_norm(key):
    """A td.norm()'d key as it is compared with the live world: neighbour-computed properties dropped (or merged),
    growing-plant body blocks as their head block. Only for "is this block right?"; ghosts keep the full state."""
    rules = shape_rules()
    name, _, rest = key.partition('[')
    name = rules['same_block'].get(name, name)
    if not rest:
        return name
    drop = set(rules['drop'].get(name, ()))
    merge = rules['merge'].get(name, {})
    props = []
    for p in rest.rstrip(']').split(','):
        k, _, v = p.partition('=')
        if k in drop:
            continue
        props.append(f'{k}={merge.get(k, {}).get(v, v)}')
    return name + ('[' + ','.join(props) + ']' if props else '')

def unpack_all(longs, bits, n):
    u = np.asarray(longs).astype(np.int64).view(np.uint64)
    bi = np.arange(n, dtype=np.uint64) * np.uint64(bits)
    li = (bi >> np.uint64(6)).astype(np.int64); off = bi & np.uint64(63)
    val = u[li] >> off
    m = (off + np.uint64(bits)) > np.uint64(64)
    if m.any():
        val[m] |= u[li[m] + 1] << (np.uint64(64) - off[m])
    return (val & np.uint64((1 << bits) - 1)).astype(np.int64)

def orient(vol, rotation='NONE', mirror='NONE'):
    """vol[y][z][x] in schematic orientation -> the same blocks laid out in world orientation (mirror, then rotate;
    matches state_transform.transform_pos on every index, see test_share_diff.py)."""
    if mirror == 'LEFT_RIGHT':
        vol = vol[:, ::-1, :]                       # z -> -z
    elif mirror == 'FRONT_BACK':
        vol = vol[:, :, ::-1]                       # x -> -x
    if rotation == 'CLOCKWISE_90':                  # (x, z) -> (-z, x)
        vol = vol.transpose(0, 2, 1)[:, :, ::-1]
    elif rotation == 'COUNTERCLOCKWISE_90':         # (x, z) -> (z, -x)
        vol = vol.transpose(0, 2, 1)[:, ::-1, :]
    elif rotation == 'CLOCKWISE_180':               # (x, z) -> (-x, -z)
        vol = vol[:, ::-1, ::-1]
    return np.ascontiguousarray(vol)

def region_min_rel(pos, siz):
    """Litematica: a region's block container starts at min(Position, Position + relEnd(Size)); Size may be negative."""
    return [min(p, p + (s - 1 if s >= 0 else s + 1)) for p, s in zip(pos, siz)]

def place_region(pos, siz, keys, vol, origin, rotation='NONE', mirror='NONE'):
    """One schematic region -> (wmin, size, keys, vol) in world space for this placement."""
    lo = region_min_rel(pos, siz)
    hi = [l + abs(s) - 1 for l, s in zip(lo, siz)]
    corners = [st.transform_pos(x, y, z, rotation, mirror) for x in (lo[0], hi[0]) for y in (lo[1], hi[1]) for z in (lo[2], hi[2])]
    wmin = [o + min(c[i] for c in corners) for i, o in enumerate(origin)]
    v = orient(vol, rotation, mirror)
    sy, sz, sx = v.shape
    return wmin, (sx, sy, sz), [st.place(k, rotation, mirror) for k in keys], v

def read_litematic(path, ox, oy, oz, rotation='NONE', mirror='NONE'):
    """Returns the regions placed in the world: (wmin(x,y,z), size(sx,sy,sz), keys[list], vol[y][z][x] int32 index into keys)."""
    with open(path, 'rb') as f:
        root = ml.read_root(gzip.decompress(f.read()))
    regions = []
    for name, (_, reg) in root['Regions'][1].items():
        pos = [reg['Position'][1][a][1] for a in 'xyz']
        siz = [reg['Size'][1][a][1] for a in 'xyz']
        sx, sy, sz = (abs(s) for s in siz)
        pal = reg['BlockStatePalette'][1][1]
        keys = [ml.state_key(c) for c in pal]
        bits = max(2, (len(keys) - 1).bit_length())
        n = sx * sy * sz
        flat = unpack_all(reg['BlockStates'][1], bits, n)
        vol = flat.reshape(sy, sz, sx).astype(np.int32)       # index = (y*sz + z)*sx + x
        regions.append(place_region(pos, siz, keys, vol, (ox, oy, oz), rotation, mirror))
    return regions

# Block ids renamed in newer Minecraft versions (schematics saved earlier keep the old name).
RENAMES = {'minecraft:chain': 'minecraft:iron_chain'}

def resolve_key(key, java_ids, report):
    """Map a schematic block-state key onto a state that exists in this Minecraft version:
    apply renames, and fill properties the schematic doesn't have (added in newer versions) from the default state."""
    if key in java_ids: return key
    name, _, rest = key.partition('[')
    name = RENAMES.get(name, name)
    given = dict(p.split('=', 1) for p in rest.rstrip(']').split(',') if p) if rest else {}
    states = report.get(name, {}).get('states', [])
    ok = [s for s in states if all(s.get('properties', {}).get(k) == v for k, v in given.items())]
    if not ok: return key
    pick = next((s for s in ok if s.get('default')), ok[0])
    props = pick.get('properties')
    return name + ('[' + ','.join(f'{p}={props[p]}' for p in sorted(props)) + ']' if props else '')

DESIGN_FORMAT = 1

def design_doc(tid, origin, size, dkeys, dv, inside):
    """The design for HEL-Blueprint (WrongBlocks.java reads it):
    {"format": 1, "tile": id, "origin": [x, y, z], "size": [sx, sy, sz],
     "palette": [null, "<normalised state>", ...],  index 0 = not part of any region (never compared),
     "encoding": "u16le" | "u32le", "indices": base64 of one index per cell, order y, then z, then x
                                                (index = (y * sz + z) * sx + x, like the diff)}
    States are normalised with td.norm (the same rules the diff compares with), after rotation/mirror."""
    pal = [None]; pidx = {}
    lut = np.zeros(len(dkeys), np.int64)
    for i, k in enumerate(dkeys):
        n = td.norm(k)
        if n not in pidx:
            pidx[n] = len(pal); pal.append(n)
        lut[i] = pidx[n]
    cells = np.where(inside, lut[dv], 0)
    enc = 'u16le' if len(pal) <= 0xFFFF else 'u32le'
    raw = cells.astype('<u2' if enc == 'u16le' else '<u4').tobytes()
    return {'format': DESIGN_FORMAT, 'tile': tid, 'origin': list(origin), 'size': list(size), 'palette': pal,
            'encoding': enc, 'indices': base64.b64encode(raw).decode('ascii')}

def write_design(path, doc):
    with gzip.open(path, 'wt', encoding='utf-8', compresslevel=9) as f:
        json.dump(doc, f, separators=(',', ':'))

def read_design(path):
    """The palette and an int array [y][z][x] of a design file (for tests and checks)."""
    with gzip.open(path, 'rt', encoding='utf-8') as f:
        doc = json.load(f)
    sx, sy, sz = doc['size']
    cells = np.frombuffer(base64.b64decode(doc['indices']), '<u2' if doc['encoding'] == 'u16le' else '<u4')
    return doc, cells.reshape(sy, sz, sx)

def world_box(regions):
    lo = [min(r[0][i] for r in regions) for i in range(3)]
    hi = [max(r[0][i] + r[1][i] - 1 for r in regions) for i in range(3)]
    return lo, hi

def region_files(lo, hi):
    return sorted({f'r.{cx >> 5}.{cz >> 5}.mca' for cx in range(lo[0] >> 4, (hi[0] >> 4) + 1)
                   for cz in range(lo[2] >> 4, (hi[2] >> 4) + 1)})

def split_args(argv):
    """Pulls --rotation / --mirror (anywhere) out of argv; returns (positional, rotation, mirror)."""
    rest, opts = [], {'--rotation': 'NONE', '--mirror': 'NONE'}
    it = iter(argv)
    for a in it:
        if a in opts:
            opts[a] = next(it, 'NONE').upper() or 'NONE'
        else:
            rest.append(a)
    if opts['--rotation'] not in st.ROTATIONS: sys.exit('unknown --rotation ' + opts['--rotation'])
    if opts['--mirror'] not in st.MIRRORS: sys.exit('unknown --mirror ' + opts['--mirror'])
    return rest, opts['--rotation'], opts['--mirror']

def main():
    argv, rot, mir = split_args(sys.argv[1:])
    if argv[0] == '--box':
        lit, ox, oy, oz = argv[1], *map(int, argv[2:5])
        lo, hi = world_box(read_litematic(lit, ox, oy, oz, rot, mir))
        print(json.dumps({'min': lo, 'max': hi, 'regions': region_files(lo, hi), 'rotation': rot, 'mirror': mir}))
        return

    lit, ox, oy, oz = argv[0], *map(int, argv[1:4])
    live, jar, blocks_json, outdir, tid = argv[4:9]
    regs = read_litematic(lit, ox, oy, oz, rot, mir)
    # Like the live keys (td.read_box): a schematic saved before a property existed gets that property's default,
    # so design and live keys both list every property of the block.
    defaults = td.default_props(blocks_json)
    regs = [(w, s, [td.fill_defaults(k, defaults) for k in keys], vol) for w, s, keys, vol in regs]
    (x0, y0, z0), (x1, y1, z1) = world_box(regs)
    sx, sy, sz = x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1
    print(f'{tid}: X {x0}..{x1} Y {y0}..{y1} Z {z0}..{z1} ({sx}x{sy}x{sz}), {len(regs)} region(s)'
          + ('' if (rot, mir) == ('NONE', 'NONE') else f', placed {rot}/{mir}'), flush=True)

    # design volume over the union box; -1 = outside every region (not compared)
    dkeys = ['minecraft:air']; kidx = {'minecraft:air': 0}
    dv = np.full((sy, sz, sx), -1, np.int32)
    for (wx, wy, wz), (rx, ry, rz), keys, vol in regs:
        for k in keys:
            if k not in kidx: kidx[k] = len(dkeys); dkeys.append(k)
        lut = np.array([kidx[k] for k in keys], np.int32)
        dv[wy - y0:wy - y0 + ry, wz - z0:wz - z0 + rz, wx - x0:wx - x0 + rx] = lut[vol]
    inside = dv >= 0
    dv = np.where(inside, dv, 0)
    os.makedirs(outdir, exist_ok=True)
    design = os.path.join(outdir, f'{tid}.design.json.gz')
    write_design(design, design_doc(tid, (x0, y0, z0), (sx, sy, sz), dkeys, dv, inside))
    print('wrote', design, f'({os.path.getsize(design):,} bytes)', flush=True)

    lv, lkeys, lmiss = td.read_box(live, x0, y0, z0, x1, y1, z1, blocks_json)
    if lmiss: print(f'note: {len(lmiss)} live chunk(s) never generated - treated as air', flush=True)

    vocab = {}
    # A shape-only difference (a stair still "straight" until its neighbour is placed) is not a difference: no ghost.
    def remap(keys): return np.array([vocab.setdefault(shape_norm(td.norm(k)), len(vocab)) for k in keys], np.int32)
    dn = remap(dkeys)[dv]; ln = remap(lkeys)[lv]
    air = vocab.setdefault('minecraft:air', len(vocab))
    differs = inside & (dn != ln)
    place = differs & (dn != air)
    remove = differs & (dn == air)
    print(f'place {int(place.sum()):,}  remove {int(remove.sum()):,}  (design non-air {int((inside & (dn != air)).sum()):,})', flush=True)

    java_ids = td.load_java_ids(blocks_json)
    maps, bnames, bversion, palname = td.load_geyser(jar)
    # Geyser's mapping table is indexed by Java block-state id. A table from another Java version shifts every id
    # (2026-11-09: snow -> signs, packed ice -> dragon heads), so refuse a pair whose state counts differ.
    if len(maps) != len(java_ids):
        sys.exit(f'Geyser jar maps {len(maps)} Java block states but {os.path.basename(blocks_json)} has '
                 f'{len(java_ids)}: they are from different Minecraft versions. Use a matching jar/blocks pair.')
    bpal = []; bidx = {}; unmapped = collections.Counter()
    def bindex(entry):
        ident, state = entry
        key = ident + json.dumps({k: v[1] for k, v in sorted(state.items())})
        if key not in bidx: bidx[key] = len(bpal); bpal.append((ident, state))
        return bidx[key]
    dkey_to_b = np.full(len(dkeys), -1, np.int32)
    used = np.unique(dv[place])
    report = json.load(open(blocks_json, encoding='utf-8'))
    for di in used:
        b = td.to_bedrock(resolve_key(dkeys[di], java_ids, report), java_ids, maps)
        if b is None: unmapped[dkeys[di]] += int((dv[place] == di).sum()); continue
        dkey_to_b[di] = bindex(b)
    rm = bindex(td.REMOVE_MARKER)

    grid = np.full((sy, sz, sx), -1, np.int32)
    grid[place] = dkey_to_b[dv[place]]
    grid[remove] = rm
    indices = np.ascontiguousarray(grid.transpose(2, 0, 1)).reshape(-1)
    os.makedirs(outdir, exist_ok=True)
    out = os.path.join(outdir, f'{tid}.diff.mcstructure')
    td.write_mcstructure(out, (sx, sy, sz), (x0, y0, z0), indices, bpal, bversion)
    report = {'tile': tid, 'origin': [x0, y0, z0], 'size': [sx, sy, sz], 'rotation': rot, 'mirror': mir,
              'place': int(place.sum()), 'remove': int(remove.sum()),
              'unmapped_java_states': unmapped.most_common(), 'file_bytes': os.path.getsize(out),
              'design': os.path.basename(design), 'design_bytes': os.path.getsize(design)}
    json.dump(report, open(os.path.join(outdir, f'{tid}.diff.json'), 'w', encoding='utf-8'), indent=2)
    if unmapped: print('UNMAPPED:', unmapped.most_common(10))
    print('wrote', out, flush=True)

if __name__ == '__main__':
    main()
