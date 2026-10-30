# Flatten a HoloPrint pack for server delivery (Geyser can't pick subpacks) and optionally re-label it.
# Usage:
#   python -E -P flatten-pack.py <in.holoprint.mcpack> <variant> <out.mcpack> [--controls server|holoprint]
# Variants:
#   leashknot  - promote subpacks/leash_knot_mode (hologram on a leash knot; proven to coexist with Actions & Stuff)
#   blueprint  - hologram on the custom client entity "houseofel:blueprint" (HoloPrint track step F/G); vanilla
#                armour stands and leash knots are left untouched
# Controls (blueprint only):
#   server     - default. The hologram's layer, layer mode, opacity and visibility follow the entity properties
#                houseofel:layer/layer_mode/opacity/visible, which HEL-BlueprintExt sets per Bedrock player
#                (HoloPrint track step J). The carrier has no hitbox, so HoloPrint's own item controls never fire.
#   holoprint  - the old behaviour: HoloPrint's own controls only.
#
# Moved here from tools/holoprint-headless/ on 2026-10-30 so it is versioned; build-tile.ps1 / build-area.ps1 call it here.
import sys, json, uuid, zipfile

ENTITY_ID = 'houseofel:blueprint'

# Appended as its own pre_animation entry, so HoloPrint's script (which can `return` early) never skips it.
# Runs every frame and overwrites HoloPrint's state, so the server always wins.
#   visible    bool  -> v.hologram.rendering
#   opacity    0..6  -> v.hologram.texture_index (HoloPrint's 7 opacity textures, 40%..100%)
#   layer_mode 0 all | 1 only this layer | 2 this layer and below -> v.hologram.layer / layer_mode
#   layer      0..   -> v.hologram.layer, Y relative to the structure's bottom; clamped to the structure height
# q.has_property keeps the pack working (HoloPrint defaults) if the extension never registered the properties.
SERVER_CONTROLS = (
    "q.has_property('houseofel:visible')?{"
    "v.hologram.rendering=q.property('houseofel:visible');"
    "v.hologram.texture_index=math.clamp(q.property('houseofel:opacity'),0,6);"
    "t.hel_mode=q.property('houseofel:layer_mode');"
    "t.hel_mode==0?{v.hologram.layer=-1;v.hologram.layer_mode=0;}:{"
    "v.hologram.layer_mode=t.hel_mode==2?1:0;"
    "v.hologram.layer=math.clamp(q.property('houseofel:layer'),0,v.hologram.structure_h-1-v.hologram.layer_mode);"
    "};"
    "};"
)


def add_server_controls(entity):
    """Adds the server-controls entry to a HoloPrint client entity (in place). Returns the entity."""
    desc = entity['minecraft:client_entity']['description']
    scripts = desc.setdefault('scripts', {})
    pre = scripts.get('pre_animation', [])
    if isinstance(pre, str):
        pre = [pre]
    if not any('houseofel:' in p for p in pre):
        pre.append(SERVER_CONTROLS)
    scripts['pre_animation'] = pre
    return entity


def flatten(files, variant, controls='server', new_uuid=lambda: str(uuid.uuid4())):
    """files: {zip path: bytes} of a HoloPrint pack. Returns the flattened {path: bytes}."""
    if controls not in ('server', 'holoprint'):
        raise ValueError('unknown controls ' + controls)
    out = {n: b for n, b in files.items() if not n.startswith('subpacks/')}
    if variant == 'leashknot':
        pre = 'subpacks/leash_knot_mode/'
        for n, b in files.items():
            if n.startswith(pre) and not n.endswith('/'):
                out[n[len(pre):]] = b
    elif variant == 'blueprint':
        ent = json.loads(files['subpacks/default/entity/armor_stand.entity.json'])
        desc = ent['minecraft:client_entity']['description']
        assert desc['identifier'] == 'minecraft:armor_stand', desc['identifier']
        desc['identifier'] = ENTITY_ID
        if controls == 'server':
            add_server_controls(ent)
        out['entity/houseofel_blueprint.entity.json'] = json.dumps(ent, separators=(',', ':')).encode()
    else:
        raise ValueError('unknown variant ' + variant)

    m = json.loads(out['manifest.json'])
    m.pop('subpacks', None)
    m['header']['uuid'] = new_uuid()
    for mod in m['modules']: mod['uuid'] = new_uuid()
    m['header']['name'] = f"{m['header']['name']} ({variant})"
    out['manifest.json'] = json.dumps(m, indent=1).encode()

    # every JSON file must still parse (HoloPrint emits plain JSON)
    bad = []
    for n, b in out.items():
        if n.endswith('.json'):
            try: json.loads(b)
            except Exception as e: bad.append((n, str(e)[:80]))
    if bad: raise ValueError(f'invalid JSON: {bad[:3]}')
    return out


def main():
    args = sys.argv[1:]
    controls = 'server'
    if '--controls' in args:
        i = args.index('--controls')
        controls = args[i + 1]
        del args[i:i + 2]
    if len(args) != 3:
        raise SystemExit('usage: flatten-pack.py <in.mcpack> <leashknot|blueprint> <out.mcpack> [--controls server|holoprint]')
    src, variant, dst = args
    zin = zipfile.ZipFile(src)
    files = {n: zin.read(n) for n in zin.namelist()}
    try:
        out = flatten(files, variant, controls)
    except ValueError as e:
        raise SystemExit(str(e))

    with zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=6) as z:
        for n in sorted(out): z.writestr(n, out[n])
    ents = sorted(n for n in out if n.startswith('entity/'))
    header = json.loads(out['manifest.json'])['header']['uuid']
    extra = f', controls {controls}' if variant == 'blueprint' else ''
    print(f'OK {dst}: {len(out)} files, entity files {ents}, header uuid {header}{extra}')

if __name__ == '__main__':
    main()
