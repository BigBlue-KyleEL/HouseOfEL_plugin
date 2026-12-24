"""Port the APPROVED weapon-visuals spike assets into the real House of EL weapon packs (new identifiers).

Reads (never writes) the spike's approved, installed packs:
  * Bedrock: spikes/weapon-visuals/build/tf-streaks/HEL-Spike.mcpack  (1.0.77, sha1 a25054c5...)
  * Java:    spikes/weapon-visuals/build/HoEL-Dev-Spike.zip            (sha1 1d5218d2..., slimmed v3 scythe models)
and writes, under build/weapons-packs/ (or --out):
  * HEL-Weapons.mcpack        Bedrock: miriyoku scythes (+ Eclipse 3D aura), slash/smear entities, Kyle's third-person
                              clips, transform particles, NEW crisp hit sparks, NEW Umbra HUD bar
  * HEL-Weapons-Java.zip      Java: slim scythe models, slash ribbons, smear
  * hel_weapons.json          Geyser custom item mapping (item_model -> Bedrock item)
  * port-validation.json      what was copied, renamed and checked

Only the closure of files the approved items/entities actually reference is copied; every spike identifier
(hel_miriyoku, hel_slash, hel_eclipse_fx, hel:, animation.hel.) is renamed and the result is checked for leftovers
and dangling references. The art itself is byte-identical. Run:  python tools/weapons/port_spike_packs.py
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import math
import re
import sys
import zipfile
from pathlib import Path

SPIKE = Path(r"D:/Projects/House of EL/spikes/weapon-visuals/build")
APPROVED = {"HEL-Spike.mcpack": "a25054c50420c81becc4530f34dcd6c37d26f85d",
            "HoEL-Dev-Spike.zip": "1d5218d251d9fd6ae024ca2d9590583a7a539140"}
FIXED_TIME = (2026, 11, 4, 0, 0, 0)
BEDROCK_VERSION = [1, 0, 61]   # 1.0.61 (Kyle 2026-12-24): ducky's leek V2 as a real 3D leek with Quaver, body clips and new effects (1.0.60 is Hadal Knell's); 1.0.59 (Kyle 2026-12-24; 1.0.57 only ever ran on dev): miriyoku's scythe V2, all six skills and the one-two; 1.0.58 (Kyle 2026-12-24): Hadal Knell Heavy Bash as a real body clip; 1.0.56: the "how to get off" text on the ride bubble; 1.0.55 (Kyle 2026-12-22): Narashi's ride bubble; the Kraken's whip lands on Bedrock again; 1.0.54 (Kyle 2026-12-22): Kraken's Maw with 8 tentacles spread evenly, goo hauls at 3/4 of its first speed; 1.0.53 (Kyle 2026-12-22): Kraken's Maw twice as wide, built from more (whirl of 8 arms, 6 long outer tentacles, longer goo arms), slower haul; 1.0.52 (Kyle 2026-12-22): Kraken's Maw goo as 3D arms that grab and haul every mob, the flat goo is gone; 1.0.51 (Kyle 2026-12-19, for 12-22): Kraken's Maw goo creeping out of the anchor + strands on every enemy; 1.0.50 (Kyle 2026-12-19, fifth round): all of miriyoku's cooldowns as potion effects, the bell's wave half as high and more see-through; 1.0.49 (Kyle 2026-12-19, fourth round): scythe swings back to Kyle's own clips on Bedrock, Veil Step cooldown as a potion effect (Oozing redrawn), breaking waves; 1.0.48 (Kyle 2026-12-19, third round): our arm poses replace the game's own instead of adding to them, Veil Step icon inside the skill bar panel, anchor + chain bound to the hand, Sunset Bubbler held lower, heavier Maw slam; 1.0.47 (Kyle 2026-12-19, second round): Sunset Bubbler really bound to the hand (geometry format 1.16.0), steady scythe clips, first person = the same cleave, Veil Step cooldown icon top right, ghost Ship's Bell, lower see-through Maw water, Bubble Lift light lines, Big Bubble water waves; 1.0.46 (Kyle 2026-12-19): Kraken tentacles + swirl, Eclipse souls + void ring, Veil Step button gone (double tap), own scythe cleave both ways, Sunset Bubbler held across the body / pointed forward, one staff model only; 1.0.45: Sunset Bubbler + Hadal Knell: other players' held weapons no longer drawn as first person (Kyle 2026-12-18); 1.0.44: Sunset Bubbler head cleaned up (Kyle 2026-12-17); 1.0.43: Sunset Bubbler first person bound to the body like the scythe's; 1.0.42: Sunset Bubbler icon 64 px (56 px kept it from showing on Bedrock?), Java model inside its size limit; 1.0.41: Narashi's Sunset Bubbler as a chunky voxel staff (make_staff3d.py; Kyle 2026-12-17); 1.0.40: no Bedrock change but the number (Java: Hadal Knell charge marks font); 1.0.39: miriyoku's scythe also as a chunky voxel model (miriyoku_scythe_*_v, make_scythe3d.py; Kyle 2026-12-16); 1.0.38: + KyutiCorgi's wind staff (her branch called it 1.0.34): pinwheel icon, gust / ring / kite particles, wind_cubes + pinwheel entities, wind / mint / leaf chunks, Wind Gauge bar + her skill buttons; 1.0.37: Hadal Knell round 2 (Kyle 2026-12-15): Breakwater dome + leviathan, 3D chain pieces by angle (the flat particle chain lay crosswise), chain loops, thrown anchor at any angle; 1.0.36: Chop leek upright on Bedrock, fuller chop_ring for the wider impact (Kyle 2026-12-15); 1.0.35: Hadal Knell as a real 3D rusted anchor (held: attachable; thrown: anchor3d_* entities; rusted chain; rust chunks) + ducky's giant Chop leek for Bedrock (leek_rise / leek_slam) (Kyle 2026-12-14/15); 1.0.34: ducky aura rings flatter (foot to waist, Kyle 2026-12-14); 1.0.33: ducky round 2 (Kyle 2026-12-14): Aura Mode aura (ducky_aura: 3D notes + cubes on spinning rings), electric teal bolts (ducky_bolt_0..5), animated Aura leek; 1.0.32: Veil Step bolts longer, stay twice as long (Kyle 2026-12-13); 1.0.31: miriyoku round 3: Veil Step zigzag void bolts (void_bolt_0..5), slash/smear/crescent drawn cut-out (didn't clear water), skill buttons as see-through as the game's own; Narashi round 4: white foam bubbles on Java's lift; 1.0.30: miriyoku round 2 (Kyle 2026-12-13): Veil Step void streaks + Twin Rifts diamond tear as 3D entities (void_streak*, rift_tear*); Narashi round 3: gold glitter on Sunset Shimmer bubbles; 1.0.29: Narashi round 2 (Kyle 2026-12-13): 3D pixel bubbles (bubble3d_* / orb3d_* entities, gold glitter full feed), wand water droplets, Bubble Lift wind, bigger foam; 1.0.28: Kyle's Hadal Knell placeholder anchor icon + anchor / chain / maw / breakwater particles + abyss chunks (Claude Duet); 1.0.27: ducky's leek icons (placeholder) + note bullet / chop ring particles + teal chunks (Claude Duet); 1.0.26: miriyoku Twin Rifts ring / core particles (Claude Duet); 1.0.25: Narashi's Sunset Bubbler effects (stream / Big Bubble / purple bubble sheen sheets, chunk pops, foam, lift, fizz, shimmer sparks, gold_dust entity); 1.0.24: Cleaving Crescent's own wave art (bigger, messier) + crumbling trail; Reaper's Hook chain as textured blood chain links; 1.0.23: Cleaving Crescent drawn as the normal attacks' slash ribbon (crescent / crescent_fade entities) + classic hotbar cover made 0 wide (it widened the hotbar); 1.0.22: Cleaving Crescent button (slot 9, left of Reaper's Hook) + countdown + slot 9 cover + crescent particles; 1.0.21: slot covers fixed (replace takes one control) + classic hotbar covered too; 1.0.20: slot 7-8 covers live inside the game's own touch hotbar (were half a slot too high); 1.0.19: Reaper's Hook chain in the slash style (streak bursts per segment, Molang direction); 1.0.18: real hotbar slots 7-8 covered while the scythe is held (only the drawn buttons trigger skills); 1.0.17: skill buttons in a stack panel with per-instance collection_index (both selected slot 1 in 1.0.16); 1.0.16: Reaper's Hook button (above Veil Step, slot 7) + its countdown + chain particles, countdown readout removed; 1.0.15: Veil Step first-person streaks + temporary countdown readout; 1.0.14: skill button selects the slot like a real hotbar slot (hotbar_select); 1.0.13: Veil Step dash particles + cooldown digit on the button; 1.0.12: Narashi's staff placeholder icon (hold-to-use custom item); 1.0.1: + Umbra HUD bar; 1.0.2: bar reads a hidden tip (Geyser's method); 1.0.3: static shard pictures; 1.0.8: swing_left clip + bigger spark sizes; 1.0.9: Pact link cubes + absorb pulse; 1.0.10: Veil Step skill button (preview); 1.0.11: button size fix (1.0.10 drew it 0 px tall)
BEDROCK_HEADER_UUID = "3f6c2a94-8d1e-4b7a-9c55-1e0b7d4a6f10"
BEDROCK_MODULE_UUID = "3f6c2a94-8d1e-4b7a-9c55-1e0b7d4a6f11"

# Identifier / path renames, applied in order to every copied text file and every copied path.
RENAMES = [
    # miriyoku scythes
    ("hel_miriyoku:normal_scythe", "hel_weapons:miriyoku_scythe_normal"),
    ("hel_miriyoku:eclipse_scythe", "hel_weapons:miriyoku_scythe_eclipse"),
    ("geometry.hel_miriyoku.", "geometry.hel_weapons.miriyoku."),
    ("animation.hel_miriyoku.", "animation.hel_weapons.miriyoku."),
    ("controller.render.hel_eclipse_fx.", "controller.render.hel_weapons.eclipse."),
    ("render_controllers/hel_eclipse_fx.", "render_controllers/hel_weapons_eclipse."),
    ("textures/entity/hel_miriyoku/", "textures/entity/hel_weapons/miriyoku/"),
    ("textures/items/hel_miriyoku/", "textures/items/hel_weapons/miriyoku/"),
    ("models/entity/hel_miriyoku/", "models/entity/hel_weapons/miriyoku/"),
    ("attachables/hel_miriyoku/", "attachables/hel_weapons/miriyoku/"),
    ("animations/hel_miriyoku/", "animations/hel_weapons/miriyoku/"),
    # slash ribbon ("single" style) + smear
    ("hel:slash_one_", "hel_weapons:slash_"),
    ("hel:slash_smear_", "hel_weapons:smear_"),
    ("geometry.hel_slash.one_", "geometry.hel_weapons.slash_"),
    ("geometry.hel_slash.smear_", "geometry.hel_weapons.smear_"),
    ("animation.hel_slash.one_", "animation.hel_weapons.slash_"),
    ("animation.hel_slash.smear_", "animation.hel_weapons.smear_"),
    ("controller.render.hel_slash.single", "controller.render.hel_weapons.slash"),
    ("controller.render.hel_slash.smear", "controller.render.hel_weapons.smear"),
    ("render_controllers/hel_slash_single.", "render_controllers/hel_weapons_slash."),
    ("render_controllers/hel_slash_smear.", "render_controllers/hel_weapons_smear."),
    ("textures/entity/hel_slash/one_", "textures/entity/hel_weapons/slash/slash_"),
    ("textures/entity/hel_slash/smr_", "textures/entity/hel_weapons/slash/smear_"),
    ("models/entity/hel_slash/one_", "models/entity/hel_weapons/slash/slash_"),
    ("models/entity/hel_slash/smear_", "models/entity/hel_weapons/slash/smear_"),
    ("entity/hel_slash_one_", "entity/hel_weapons/slash_"),
    ("entity/hel_slash_smear_", "entity/hel_weapons/smear_"),
    ("animations/hel_slash.animation.json", "animations/hel_weapons_slash.animation.json"),
    # Kyle's third-person clips
    ("animation.hel.tp.", "animation.hel_weapons.tp."),
    ("animations/hel_tp_scythe.animation.json", "animations/hel_weapons_tp.animation.json"),
    # transform particles
    ("hel_eclipse_fx:srv_tf_", "hel_weapons:tf_"),
    ("particles/hel_eclipse_fx/srv_tf_", "particles/hel_weapons/tf_"),
    ("textures/particle/hel_eclipse_fx_", "textures/particle/hel_weapons_"),
]
LEFTOVER = re.compile(r"hel_miriyoku|hel_slash|hel_eclipse_fx|hel_spike|hel:|animation\.hel\.|srv_")

BEDROCK_ROOTS = (["attachables/hel_miriyoku/normal_scythe.json", "attachables/hel_miriyoku/eclipse_scythe.json",
                  "animations/hel_tp_scythe.animation.json"]
                 + [f"entity/hel_slash_{k}_{h}{e}.entity.json" for k in ("one", "smear") for h in (1, 2, 3) for e in ("", "e")]
                 + [f"particles/hel_eclipse_fx/srv_tf_{n}.particle.json" for n in ("implode", "streaks", "burst", "ring", "fade")])

# Java resource format the weapon pack must accept: 97 = Minecraft 26.3 (pack_version.resource_major in its version.json).
JAVA_MAX_FORMAT = 97

JAVA_ITEMS = {"assets/hel_miriyoku/items/normal_scythe.json": "assets/hel_weapons/items/miriyoku_scythe_normal.json",
              "assets/hel_miriyoku/items/eclipse_scythe.json": "assets/hel_weapons/items/miriyoku_scythe_eclipse.json"}
JAVA_RENAMES = [("hel_miriyoku:item/", "hel_weapons:item/miriyoku/"),
                ("hel_slash:item/one_", "hel_weapons:item/fx/slash_"),
                ("hel_slash:item/smr_", "hel_weapons:item/fx/smear_"),
                ("assets/hel_miriyoku/models/item/", "assets/hel_weapons/models/item/miriyoku/"),
                ("assets/hel_miriyoku/textures/item/", "assets/hel_weapons/textures/item/miriyoku/"),
                ("assets/hel_slash/items/one_", "assets/hel_weapons/items/fx/slash_"),
                ("assets/hel_slash/items/smr_", "assets/hel_weapons/items/fx/smear_"),
                ("assets/hel_slash/models/item/one_", "assets/hel_weapons/models/item/fx/slash_"),
                ("assets/hel_slash/models/item/smr_", "assets/hel_weapons/models/item/fx/smear_"),
                ("assets/hel_slash/textures/item/one_", "assets/hel_weapons/textures/item/fx/slash_"),
                ("assets/hel_slash/textures/item/smr_", "assets/hel_weapons/textures/item/fx/smear_")]

# New crisp hit sparks (Style Guide: hard-edged pixels, white-hot -> saturated body -> near-black, gone in ~0.3 s,
# chunky step shrink, nothing soft). Normal = blood crimson; Eclipse = near-black crimson with violet flecks.
SPARK_RAMPS = {
    "hit_spark": {"0.0": [1, 0.93, 0.9, 1], "0.25": [0.86, 0.1, 0.16, 1], "0.6": [0.5, 0.02, 0.08, 1], "1.0": [0.16, 0.0, 0.03, 1]},
    "hit_spark_e": {"0.0": [0.93, 0.85, 1, 1], "0.25": [0.55, 0.06, 0.22, 1], "0.6": [0.32, 0.05, 0.36, 1], "1.0": [0.07, 0.0, 0.07, 1]},
}
# Spark sizes the server's effects.bedrock-hit-spark-size picks from (Kyle 2026-11-06: Bedrock sparks went unnoticed).
# id suffix: pixel size, shortest + longest life in seconds, pixels for Normal + Eclipse. "" is the original spark.
SPARK_SIZES = {"": (0.09, 0.18, 0.32, 16, 20), "_m": (0.13, 0.22, 0.36, 18, 22), "_l": (0.17, 0.24, 0.40, 20, 24)}

# Kyle's Blockbench swing mirrored for hit 2 (tools/weapons/make_swing_left.py); Kyle may tweak this file by hand.
SWING_LEFT_BB = SPIKE.parent / "scythe-textured-v5" / "Miriyoku-ThirdPerson-Swing-LEFT-DRAFT.bbmodel"
SWING_LEFT_CLIP = "animation.miriyoku.tp.swing_left"


def sha1(b: bytes) -> str:
    return hashlib.sha1(b).hexdigest()


def rename(s: str, table=RENAMES) -> str:
    for a, b in table:
        s = s.replace(a, b)
    return s


def strip_comments(t: str) -> str:
    return re.sub(r"^\s*//.*$", "", t, flags=re.M)


def load_json(b: bytes):
    return json.loads(strip_comments(b.decode("utf-8")))


def dumps(d) -> bytes:
    return json.dumps(d, separators=(",", ":"), ensure_ascii=False).encode("utf-8")


def write_zip(path: Path, files: dict[str, bytes]):
    path.parent.mkdir(parents=True, exist_ok=True)
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
        for name in sorted(files):
            info = zipfile.ZipInfo(name, FIXED_TIME)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            z.writestr(info, files[name])
    path.write_bytes(buf.getvalue())
    return sha1(buf.getvalue())


# ------------------------------------------------------------------ Bedrock

def index_bedrock(z: zipfile.ZipFile):
    """identifier -> (file, kind) for geometries, animations and render controllers."""
    geo, anim, rc = {}, {}, {}
    for n in z.namelist():
        if not n.endswith(".json"):
            continue
        if n.startswith("models/"):
            for g in load_json(z.read(n)).get("minecraft:geometry", []):
                geo[g["description"]["identifier"]] = n
        elif n.startswith("animations/"):
            for k in load_json(z.read(n)).get("animations", {}):
                anim[k] = n
        elif n.startswith("render_controllers/"):
            for k in load_json(z.read(n)).get("render_controllers", {}):
                rc[k] = n
    return geo, anim, rc


def port_bedrock(src: Path):
    z = zipfile.ZipFile(src)
    names = set(z.namelist())
    geo, anim, rc = index_bedrock(z)
    want_geo, want_anim, want_rc, want_tex = set(), set(), set(), set()
    files: dict[str, bytes] = {}

    def scan(text: str):
        want_geo.update(i for i in re.findall(r'"(geometry\.[\w.]+)"', text) if i in geo)
        want_anim.update(i for i in re.findall(r'"(animation\.[\w.]+)"', text) if i in anim)
        want_rc.update(i for i in re.findall(r'"(controller\.render\.[\w.]+)"', text) if i in rc)
        want_tex.update(re.findall(r'"(textures/[\w/.-]+)"', text))

    for root in BEDROCK_ROOTS:
        if root not in names:
            raise SystemExit(f"approved file missing from the spike pack: {root}")
        t = z.read(root).decode("utf-8")
        scan(t)
        if not root.startswith("animations/"):
            files[root] = t.encode("utf-8")
    # whole tp clip file is a root (all clips are used); geometry / render controllers pulled in by reference
    for gid in sorted(want_geo):
        d = load_json(z.read(geo[gid]))
        d["minecraft:geometry"] = [g for g in d["minecraft:geometry"] if g["description"]["identifier"] in want_geo]
        files[geo[gid]] = dumps(d)
    for rid in sorted(want_rc):
        d = load_json(z.read(rc[rid]))
        d["render_controllers"] = {k: v for k, v in d["render_controllers"].items() if k in want_rc}
        scan(json.dumps(d))
        files[rc[rid]] = dumps(d)
    by_file: dict[str, set] = {}
    for aid in want_anim:
        by_file.setdefault(anim[aid], set()).add(aid)
    for f, ids in by_file.items():
        d = load_json(z.read(f))
        d["animations"] = {k: v for k, v in d["animations"].items() if k in ids}
        files[f] = dumps(d)
    textures = {}
    for t in sorted(want_tex):
        for ext in (".png", ".tga"):
            if t + ext in names:
                textures[t + ext] = z.read(t + ext)
                break
        else:
            if not t.startswith("textures/misc/"):   # vanilla textures (enchant glint) live in the game
                raise SystemExit(f"texture not found in the spike pack: {t}")
    # inventory icons
    for form in ("normal", "eclipse"):
        p = f"textures/items/hel_miriyoku/{form}_scythe.png"
        textures[p] = z.read(p)

    out: dict[str, bytes] = {}
    for p, b in files.items():
        out[rename(p)] = rename(b.decode("utf-8")).encode("utf-8")
    for p, b in textures.items():
        out[rename(p)] = b
    out["textures/item_texture.json"] = dumps({"resource_pack_name": "hel_weapons", "texture_name": "atlas.items",
        "texture_data": {f"hel_weapons.miriyoku_scythe_{f}": {"textures": f"textures/items/hel_weapons/miriyoku/{f}_scythe"}
                         for f in ("normal", "eclipse")}})
    # new crisp hit sparks, built on the approved transform burst (same pixel texture, same crisp step shrink)
    burst = load_json(z.read("particles/hel_eclipse_fx/srv_tf_burst.particle.json"))
    for base, ramp in SPARK_RAMPS.items():
        for suffix, (pixel, life_min, life_max, normal_count, eclipse_count) in SPARK_SIZES.items():
            sid = base + suffix
            d = json.loads(json.dumps(burst))
            pe = d["particle_effect"]
            pe["description"]["identifier"] = f"hel_weapons:{sid}"
            pe["description"]["basic_render_parameters"]["texture"] = "textures/particle/hel_weapons_pix"
            c = pe["components"]
            c["minecraft:emitter_rate_instant"] = {"num_particles": normal_count if base == "hit_spark" else eclipse_count}
            c["minecraft:emitter_shape_sphere"] = {"radius": 0.15, "surface_only": True, "direction": "outwards"}
            c["minecraft:particle_lifetime_expression"] = {"max_lifetime": f"math.random({life_min},{life_max})"}
            c["minecraft:particle_initial_speed"] = "math.random(3.5,6.5)"
            c["minecraft:particle_motion_dynamic"] = {"linear_acceleration": [0, -6, 0], "linear_drag_coefficient": 6}
            size = f"{pixel}*(1-math.floor(v.particle_age/v.particle_lifetime*3)/3)"
            c["minecraft:particle_appearance_billboard"]["size"] = [size, size]
            c["minecraft:particle_appearance_tinting"]["color"]["gradient"] = ramp
            out[f"particles/hel_weapons/{sid}.particle.json"] = dumps(d)
    out["manifest.json"] = dumps({"format_version": 2, "header": {
        "name": "House of EL - Weapons", "description": "House of EL personal weapons (miriyoku's Eclipse Scythe)",
        "uuid": BEDROCK_HEADER_UUID, "version": BEDROCK_VERSION, "min_engine_version": [1, 21, 0]},
        "modules": [{"type": "resources", "uuid": BEDROCK_MODULE_UUID, "version": BEDROCK_VERSION}]})
    if "pack_icon.png" in names:
        out["pack_icon.png"] = z.read("pack_icon.png")
    return out


def add_swing_left(out: dict[str, bytes], path: Path = SWING_LEFT_BB):
    """Bake Kyle's left-swing clip from its .bbmodel the same way the spike baked the approved clips (arm x item =
    body x scythe, sampled every 0.05 s, first person off), so a Blockbench tweak only needs this tool run again."""
    if not path.is_file():
        raise SystemExit(f"{path} is missing: run python tools/weapons/make_swing_left.py first")
    sys.path.insert(0, str(SPIKE.parent / "tools"))
    import bb_swing_tp as bb
    import tp_pose as tp
    model, bones = tp.load(path)
    clip = next((a for a in model["animations"] if a["name"] == SWING_LEFT_CLIP), None)
    if clip is None:
        raise SystemExit(f"{path.name} has no clip named {SWING_LEFT_CLIP}")
    length = float(clip["length"])
    channels = {an["name"]: {c: bb._keys(an, c) for c in ("rotation", "position")}
                for an in clip["animators"].values() if an.get("keyframes")}
    bone_data = {}
    for bone, chans in bb.bake(bones, length, channels).items():
        entry = {}
        for channel, keys in chans.items():
            if any(max(abs(float(x)) for x in v) >= 1e-3 for _, v in keys):
                entry[channel] = {f"{t:.2f}": [bb._expr(x) for x in v] for t, v in keys}
        if entry:
            bone_data[bone] = entry
    file = "animations/hel_weapons_tp.animation.json"
    d = json.loads(out[file])
    d["animations"]["animation.hel_weapons.tp.swing_left"] = {"loop": "hold_on_last_frame", "animation_length": length,
                                                              "bones": bone_data}
    out[file] = dumps(d)


UMBRA_DEBUG = False  # debug text above the Bedrock bar (pack 1.0.5); set False and rebuild to remove
UMBRA_ICONS = Path(__file__).resolve().parents[2] / "fabric/src/client/resources/assets/houseofel/textures/gui/umbra"


def umbra_hud(out: dict[str, bytes]):
    """Bedrock Umbra bar (Kyle 2026-11-05): ten void shards one row above the hunger bar (the air-bubble row, level with
    the armor bar), in both the desktop and touch HUD layouts. Same icons as the Java bar.

    Data path = Geyser's own attack-cooldown indicator (its integrated pack, ui/attack_indicator/ui.json): HEL-WeaponsExt
    sends the player a "tip" text "helumbra:" + code (UmbraCode: v/x, 10 shard chars f/h/e with shard 0 rightmost, form
    n/e). Geyser's integrated pack hides every tip pop-up; our data control keeps the last "helumbra:" tip
    (#preserved_text, updated when its visibility flips) and each shard reads its character from it.
    (A first try read #hud_title_text_string: Bedrock showed the code as a title and the HUD never saw it.)"""
    update = "helumbra:"
    data = {"type": "panel", "size": [0, 0], "bindings": [
        {"binding_name": "#tip_text", "binding_condition": "always"},
        {"binding_name": "#tip_text", "binding_name_override": "#preserved_text", "binding_condition": "visibility_changed"},
        {"binding_type": "view", "target_property_name": "#visible",
         "source_property_name": f"(not (#tip_text = #preserved_text) and not ((#tip_text - '{update}') = #tip_text))"}]}

    def char(i):
        """i-th character (0-based) of #code = (first i+1) minus (first i). Bedrock only slices with single-digit
        lengths and its subtraction removes EVERY copy of the piece, so the piece must start with a unique character:
        'v' (index 0) for indexes 1..8; past that the first 9 are cut off and the rest starts with the unique 'z'
        marker (UmbraCode). 1.0.3 used '%.11s' / '%.12s' and only the empty shards showed."""
        if i < 9:
            return "('%.1s' * #code)" if i == 0 else f"(('%.{i + 1}s' * #code) - ('%.{i}s' * #code))"
        rest = "(#code - ('%.9s' * #code))"     # "z" + shard 8 + shard 9 + form
        j = i - 9
        return f"('%.1s' * {rest})" if j == 0 else f"(('%.{j + 1}s' * {rest}) - ('%.{j}s' * {rest}))"

    def shard_char(k):
        return char(1 + k) if k < 8 else char(2 + k)   # skip the 'z' at index 9

    form_char = char(12)

    # Each shard = five fixed pictures, only the matching one visible. (1.0.2 built the texture path in a binding;
    # Bedrock drew the missing-texture checkerboard for every shard, so the pictures are static now, like Geyser's.)
    pictures = [("fn", "f", "n"), ("hn", "h", "n"), ("fe", "f", "e"), ("he", "h", "e"), ("en", "e", None)]
    controls = [{"hel_data@hel_umbra.data_control": {}}]
    for k in range(10):
        for name, fill, form in pictures:
            cond = f"(('%.1s' * #code) = 'v') and ({shard_char(k)} = '{fill}')"
            if form:
                cond += f" and ({form_char} = '{form}')"
            controls.append({f"shard_{k}_{name}": {
                "type": "image", "size": [9, 9], "layer": 30, "anchor_from": "top_right", "anchor_to": "top_right",
                "offset": [-(k * 8), 0], "texture": f"textures/ui/hel_weapons/umbra_{name}",
                "bindings": [
                    {"binding_type": "view", "source_control_name": "hel_data", "resolve_sibling_scope": True,
                     "source_property_name": f"(#preserved_text - '{update}')", "target_property_name": "#code"},
                    {"binding_type": "view", "source_property_name": f"({cond})", "target_property_name": "#visible"}]}})
    if UMBRA_DEBUG:   # temporary (2026-11-06): print what the bar reads, to chase the "fills up off-scythe" bug
        for i, (label, binding) in enumerate((
                ("kept", {"binding_type": "view", "source_control_name": "hel_data", "resolve_sibling_scope": True,
                          "source_property_name": "('kept=' + #preserved_text)", "target_property_name": "#text"}),
                ("tip", {"binding_type": "view", "source_property_name": "('tip=' + #tip_text)",
                         "target_property_name": "#text"}))):
            bindings = [binding] if label == "kept" else [{"binding_name": "#tip_text", "binding_condition": "always"}, binding]
            controls.append({f"debug_{label}": {
                "type": "label", "text": "#text", "layer": 31, "color": [1, 1, 1], "shadow": True,
                "font_scale_factor": 0.6, "anchor_from": "top_right", "anchor_to": "bottom_right",
                "offset": [0, -1 - 7 * i], "bindings": bindings}})
    # The whole set of shards sits in one panel that is hidden by a plain equality check on the kept text.
    # (Kyle 2026-11-06, debug screenshots: with the hidden code "helumbra:x" kept, Bedrock still lit most shards -
    # its per-shard slicing misbehaves on a one-letter code - so the shards no longer decide "hidden" themselves.)
    shards = [c for c in controls if not list(c)[0].startswith("debug_")]
    debug = [c for c in controls if list(c)[0].startswith("debug_")]
    shown = f"(not (#preserved_text = '{update}x') and not (#preserved_text = ''))"
    bar_controls = [{"hel_vis@hel_umbra.data_control": {}},
                    {"shards": {"type": "panel", "size": [81, 9], "layer": 30, "controls": shards,
                                "bindings": [{"binding_type": "view", "source_control_name": "hel_vis",
                                              "resolve_sibling_scope": True, "source_property_name": shown,
                                              "target_property_name": "#visible"}]}}] + debug
    ui = {"namespace": "hel_umbra",
          "data_control": data,
          "bar": {"type": "panel", "size": [81, 9], "layer": 30, "anchor_from": "bottom_left", "anchor_to": "top_right",
                  "controls": bar_controls}}
    out["ui/hel_weapons/umbra.json"] = dumps(ui)
    out["ui/_ui_defs.json"] = dumps({"ui_defs": ["ui/hel_weapons/umbra.json"]})
    hud = {"namespace": "hud"}
    for panel, width in (("centered_gui_elements_at_bottom_middle", 180), ("centered_gui_elements_at_bottom_middle_touch", 200)):
        hud[panel] = {"modifications": [{"array_name": "controls", "operation": "insert_back",
                                         "value": [{"hel_umbra@hel_umbra.bar": {"offset": [width, -50]}}]}]}
    out["ui/hud_screen.json"] = dumps(hud)
    for form, suffix in (("n", ""), ("e", "_e")):
        out[f"textures/ui/hel_weapons/umbra_f{form}.png"] = (UMBRA_ICONS / f"full{suffix}.png").read_bytes()
        out[f"textures/ui/hel_weapons/umbra_h{form}.png"] = (UMBRA_ICONS / f"half{suffix}.png").read_bytes()
        out[f"textures/ui/hel_weapons/umbra_e{form}.png"] = (UMBRA_ICONS / "empty.png").read_bytes()


PACT_TEXTURES = Path(__file__).resolve().parents[2] / "fabric/src/client/resources/assets/houseofel/textures/fx"
# Pact link marker (Kyle 2026-11-06): chunky 3D void cubes orbiting a covered player (tablet-readable: 4 px = 1/4 block
# cubes, not specks). Two counter-turning tilted rings; every cube also tumbles. One entry per cube: (angle deg, height px)
PACT_CUBES = [(0, 2), (60, -3), (120, 4), (180, -2), (240, 1), (300, -4)]
PACT_RADIUS, PACT_SIZE = 12, 4
PACT_FACES = ("north", "south", "east", "west", "up", "down")
# absorb pulse pixels: id -> (pixels, pixel size, shortest + longest life (s), colour ramp). White-hot head (Normal),
# crimson trail crumbling to near-black; Eclipse = near-black crimson with violet, no white-hot.
PACT_PULSE = {
    "pact_head": (5, 0.15, 0.10, 0.16, {"0.0": [1, 0.93, 0.9, 1], "0.35": [0.86, 0.1, 0.16, 1], "0.7": [0.5, 0.02, 0.08, 1], "1.0": [0.16, 0.0, 0.03, 1]}),
    "pact_trail": (4, 0.12, 0.10, 0.16, {"0.0": [0.8, 0.09, 0.2, 1], "0.5": [0.45, 0.02, 0.08, 1], "1.0": [0.1, 0.0, 0.03, 1]}),
    "pact_head_e": (5, 0.15, 0.10, 0.16, {"0.0": [0.55, 0.24, 0.78, 1], "0.35": [0.45, 0.04, 0.2, 1], "0.7": [0.25, 0.02, 0.2, 1], "1.0": [0.07, 0.0, 0.07, 1]}),
    "pact_trail_e": (4, 0.12, 0.10, 0.16, {"0.0": [0.4, 0.04, 0.16, 1], "0.5": [0.22, 0.03, 0.25, 1], "1.0": [0.06, 0.0, 0.05, 1]}),
}


def pact_fx(out: dict[str, bytes]):
    """Pact effects for Bedrock: entities hel_weapons:pact_link_<1..6>[e] (drawn on a text_display that rides the covered
    player; HEL-WeaponsExt swaps it) and the absorb-pulse particles hel_weapons:pact_head / pact_trail [_e]."""
    import math
    for suffix in ("", "_e"):
        out[f"textures/entity/hel_weapons/pact/pact{suffix}.png"] = (PACT_TEXTURES / f"pact{suffix}.png").read_bytes()
    for count in range(1, 7):
        bones = [{"name": "root", "pivot": [0, 0, 0]},
                 {"name": "ring_a", "parent": "root", "pivot": [0, 0, 0], "rotation": [10, 0, 0]},
                 {"name": "ring_b", "parent": "root", "pivot": [0, 0, 0], "rotation": [-14, 0, 0]}]
        for k, (angle, y) in enumerate(PACT_CUBES):
            a = math.radians(angle)
            cx, cz = round(PACT_RADIUS * math.cos(a), 3), round(PACT_RADIUS * math.sin(a), 3)
            bone = {"name": f"c{k}", "parent": "ring_a" if k % 2 == 0 else "ring_b", "pivot": [cx, y, cz]}
            if k < count:   # fewer cubes = the same rings with cubes left out (every bone stays for the animation)
                h = PACT_SIZE / 2
                bone["cubes"] = [{"origin": [cx - h, y - h, cz - h], "size": [PACT_SIZE] * 3,
                                  "uv": {f: {"uv": [(k % 4) * 4, 0], "uv_size": [4, 4]} for f in PACT_FACES}}]
            bones.append(bone)
        out[f"models/entity/hel_weapons/pact/pact_link_{count}.geo.json"] = dumps({"format_version": "1.12.0",
            "minecraft:geometry": [{"description": {"identifier": f"geometry.hel_weapons.pact_link_{count}",
                                                    "texture_width": 16, "texture_height": 4, "visible_bounds_width": 3,
                                                    "visible_bounds_height": 3, "visible_bounds_offset": [0, 0, 0]},
                                    "bones": bones}]})
        for suffix, tag in (("", ""), ("_e", "e")):
            out[f"entity/hel_weapons/pact_link_{count}{tag}.entity.json"] = dumps({
                "format_version": "1.10.0", "minecraft:client_entity": {"description": {
                    "identifier": f"hel_weapons:pact_link_{count}{tag}", "materials": {"default": "entity_alphatest"},
                    "textures": {"default": f"textures/entity/hel_weapons/pact/pact{suffix}"},
                    "geometry": {"default": f"geometry.hel_weapons.pact_link_{count}"},
                    "animations": {"spin": "animation.hel_weapons.pact_link"}, "scripts": {"animate": ["spin"]},
                    "render_controllers": ["controller.render.hel_weapons.pact_link"]}}})
    spin = {"ring_a": {"rotation": [0, "q.life_time * 95", 0]}, "ring_b": {"rotation": [0, "-q.life_time * 70", 0]}}
    for k in range(6):
        spin[f"c{k}"] = {"rotation": [f"q.life_time * 80 + {k * 40}", f"q.life_time * 120 + {k * 25}", 0],
                         "position": [0, f"math.sin(q.life_time * 140 + {k * 60}) * 1.0", 0]}
    out["animations/hel_weapons_pact.animation.json"] = dumps({"format_version": "1.8.0", "animations": {
        "animation.hel_weapons.pact_link": {"loop": True, "bones": spin}}})
    out["render_controllers/hel_weapons_pact.render_controllers.json"] = dumps({"format_version": "1.8.0",
        "render_controllers": {"controller.render.hel_weapons.pact_link": {
            "geometry": "Geometry.default", "materials": [{"*": "Material.default"}], "textures": ["Texture.default"],
            "ignore_lighting": True}}})
    for pid, (n, size, life_min, life_max, ramp) in PACT_PULSE.items():
        sz = f"{size}*(1-math.floor(v.particle_age/v.particle_lifetime*3)/3)"
        out[f"particles/hel_weapons/{pid}.particle.json"] = dumps({"format_version": "1.10.0", "particle_effect": {
            "description": {"identifier": f"hel_weapons:{pid}", "basic_render_parameters": {
                "material": "particles_alpha", "texture": "textures/particle/hel_weapons_pix"}},
            "components": {
                "minecraft:emitter_local_space": {"position": False, "rotation": False},
                "minecraft:emitter_rate_instant": {"num_particles": n},
                "minecraft:emitter_lifetime_once": {"active_time": 0.05},
                "minecraft:emitter_shape_sphere": {"radius": 0.12, "surface_only": False, "direction": "outwards"},
                "minecraft:particle_lifetime_expression": {"max_lifetime": f"math.random({life_min},{life_max})"},
                "minecraft:particle_initial_speed": "math.random(0.3,0.9)",
                "minecraft:particle_motion_dynamic": {"linear_acceleration": [0, -2, 0], "linear_drag_coefficient": 4},
                "minecraft:particle_appearance_billboard": {"size": [sz, sz], "facing_camera_mode": "rotate_xyz",
                                                            "uv": {"texture_width": 4, "texture_height": 4, "uv": [0, 0], "uv_size": [4, 4]}},
                "minecraft:particle_appearance_tinting": {"color": {"interpolant": "v.particle_age/v.particle_lifetime",
                                                                    "gradient": ramp}}}}})


# Veil Step dash pixels (Kyle 2026-11-08): id -> (pixels, pixel size, shortest + longest life (s), speed range, spawn
# radius, colour ramp). Crisp pixels only, no glow (Weapon Effects Style Guide): a white-hot burst crumbling to crimson
# and near-black at both ends of the dash, crimson trail pixels along it. Eclipse = void violet / near-black crimson.
VEIL_FX = {
    "veil_burst": (14, 0.15, 0.15, 0.30, (1.5, 3.2), 0.35, {"0.0": [1, 0.95, 0.93, 1], "0.3": [0.86, 0.1, 0.16, 1], "0.65": [0.45, 0.02, 0.08, 1], "1.0": [0.08, 0.03, 0.05, 1]}),
    "veil_trail": (5, 0.12, 0.12, 0.24, (0.1, 0.5), 0.3, {"0.0": [0.78, 0.06, 0.18, 1], "0.5": [0.45, 0.02, 0.08, 1], "1.0": [0.08, 0.03, 0.05, 1]}),
    "veil_burst_e": (16, 0.16, 0.18, 0.34, (1.5, 3.4), 0.4, {"0.0": [0.55, 0.24, 0.78, 1], "0.3": [0.45, 0.04, 0.2, 1], "0.65": [0.25, 0.02, 0.2, 1], "1.0": [0.07, 0.0, 0.07, 1]}),
    "veil_trail_e": (6, 0.13, 0.14, 0.26, (0.1, 0.5), 0.35, {"0.0": [0.45, 0.04, 0.2, 1], "0.5": [0.22, 0.03, 0.25, 1], "1.0": [0.06, 0.0, 0.05, 1]}),
    # first person (Kyle 2026-11-09): a few small pixels per point of a ring around her view; only she sees them
    "veil_streak": (3, 0.06, 0.10, 0.18, (0.0, 0.2), 0.08, {"0.0": [1, 0.95, 0.93, 1], "0.4": [0.86, 0.1, 0.16, 1], "1.0": [0.3, 0.02, 0.06, 1]}),
    "veil_streak_e": (3, 0.065, 0.10, 0.18, (0.0, 0.2), 0.08, {"0.0": [0.55, 0.24, 0.78, 1], "0.4": [0.45, 0.04, 0.2, 1], "1.0": [0.1, 0.0, 0.08, 1]}),
    # Reaper's Hook tip (Kyle 2026-11-21); the chain itself is HOOK_CHAIN below
    "hook_tip": (3, 0.11, 0.09, 0.11, (0.0, 0.1), 0.05, {"0.0": [1, 0.95, 0.93, 1], "0.6": [0.86, 0.1, 0.16, 1], "1.0": [0.45, 0.02, 0.08, 1]}),
    "hook_tip_e": (3, 0.115, 0.09, 0.11, (0.0, 0.1), 0.05, {"0.0": [0.55, 0.24, 0.78, 1], "0.6": [0.45, 0.04, 0.2, 1], "1.0": [0.07, 0.0, 0.07, 1]}),
    # (Cleaving Crescent's arc / split / land bursts of 1.0.22 are gone in 1.0.23: it is drawn as the slash ribbon now)
}

# The temporary countdown readout (SKILL_DEBUG, 1.0.15) is gone in 1.0.16: Kyle confirmed the countdown works (2026-11-21).


# Reaper's Hook chain in the slash style (Kyle 2026-11-22: "same to the style we have for our slash effect"). HEL-Weapons
# sends one burst per ~2-block segment every tick, with the segment's unit direction (variable.dx/dy/dz) and length
# (variable.len) as Molang variables (HEL-WeaponsExt). Each burst shoots crisp streaks along the segment from its start;
# heavy drag stops each at a random point inside it, so they fill it. Streaks face along the chain, mix white-hot /
# crimson / near-black and darken as they age; about 1 in 5 is a blood pixel that drops and crumbles away in ~0.3 s.
HOOK_CHAIN = {
    "hook_chain": {"0.0": [1, 0.95, 0.93, 1], "0.3": [0.86, 0.1, 0.16, 1], "0.65": [0.5, 0.02, 0.08, 1], "1.0": [0.16, 0.0, 0.03, 1]},
    "hook_chain_e": {"0.0": [0.55, 0.24, 0.78, 1], "0.3": [0.45, 0.04, 0.2, 1], "0.65": [0.22, 0.03, 0.25, 1], "1.0": [0.07, 0.0, 0.07, 1]},
}
HOOK_STREAKS_PER_BLOCK = 4   # (1.0.18-1.0.23 streak chain; unused since 1.0.24)


# 1.0.24 (Kyle 2026-12-11: the hook was "still the particle effects only. Not the standard style we have"): the chain is
# now textured blood-style chain links (tools/weapons/make_blood_fx.py), one quad per segment laid along it
# (lookat_direction on the segment's direction), 16 px per block like the slash art. Re-sent every tick and each copy
# lives 4 ticks crumbling (full, d1, d2, d3 flipbook), so while the chain moves the older copies crumble behind it.
def hook_chain_fx(out: dict[str, bytes]):
    import make_blood_fx as blood
    cols = len(blood.CHAIN_STAGES)
    for pid, form in (("hook_chain", "n"), ("hook_chain_e", "e")):
        tex = f"textures/particle/hel_weapons_chain_{form}"
        out[tex + ".png"] = blood.png(blood.chain_sheet(form))
        out[f"particles/hel_weapons/{pid}.particle.json"] = dumps({"format_version": "1.10.0", "particle_effect": {
            "description": {"identifier": f"hel_weapons:{pid}", "basic_render_parameters": {
                "material": "particles_alpha", "texture": tex}},
            "components": {
                "minecraft:emitter_local_space": {"position": False, "rotation": False},
                "minecraft:emitter_rate_instant": {"num_particles": 1},
                "minecraft:emitter_lifetime_once": {"active_time": 0.05},
                # the emitter sits at the segment's start; the quad's centre is half a segment along it
                "minecraft:emitter_shape_point": {
                    "offset": ["variable.dx*variable.len*0.5", "variable.dy*variable.len*0.5", "variable.dz*variable.len*0.5"],
                    "direction": ["variable.dx", "variable.dy", "variable.dz"]},
                "minecraft:particle_lifetime_expression": {"max_lifetime": 0.2},
                "minecraft:particle_initial_speed": 0.0,
                "minecraft:particle_motion_dynamic": {},
                "minecraft:particle_appearance_billboard": {
                    "size": [0.16, "variable.len*0.5"],
                    "facing_camera_mode": "lookat_direction",
                    "direction": {"mode": "custom", "custom_direction": ["variable.dx", "variable.dy", "variable.dz"]},
                    "uv": {"texture_width": blood.CHAIN_W * cols, "texture_height": blood.CHAIN_H,
                           "uv": [f"math.min({cols - 1}, math.floor(v.particle_age/v.particle_lifetime*{cols}))*{blood.CHAIN_W}", 0],
                           "uv_size": [blood.CHAIN_W, f"math.min({blood.CHAIN_H}, variable.len*16)"]}}}}})

# Cleaving Crescent streaks, aimed with Molang variables like the hook chain (variable.dx/dy/dz = direction,
# variable.len = length). crescent_shard: a falling shard blade with a short streak, redrawn every tick while it falls
# (each lives just over a tick, so nothing hangs in the air). crescent_coil: Void Coil's void streaks shooting in from
# the coil's edge to the stop point in ~0.25 s (the Eclipse transform's pull-in style).
CRESCENT_STREAKS = {
    # id: (particles, width, length, lifetime, travels (False = stays put), ramp)
    "crescent_shard": (1, 0.1, 0.45, 0.07, False, {"0.0": [1, 0.95, 0.93, 1], "0.5": [0.86, 0.1, 0.16, 1], "1.0": [0.45, 0.02, 0.08, 1]}),
    "crescent_shard_e": (1, 0.1, 0.45, 0.07, False, {"0.0": [0.55, 0.24, 0.78, 1], "0.5": [0.35, 0.03, 0.12, 1], "1.0": [0.16, 0.01, 0.07, 1]}),
    "crescent_coil": (2, 0.08, 0.55, 0.25, True, {"0.0": [0.55, 0.24, 0.78, 1], "0.4": [0.3, 0.03, 0.25, 1], "1.0": [0.06, 0.0, 0.06, 1]}),
}


def crescent_streak_fx(out: dict[str, bytes]):
    for pid, (n, width, length, life, travels, ramp) in CRESCENT_STREAKS.items():
        shrink = "(1-math.floor(v.particle_age/v.particle_lifetime*3)/3)"
        comps = {
            "minecraft:emitter_local_space": {"position": False, "rotation": False},
            "minecraft:emitter_rate_instant": {"num_particles": n},
            "minecraft:emitter_lifetime_once": {"active_time": 0.05},
            "minecraft:emitter_shape_point": {"direction": ["variable.dx", "variable.dy", "variable.dz"]},
            "minecraft:particle_lifetime_expression": {"max_lifetime": life},
            # travelling streaks cover variable.len in their lifetime (a little spread between the two)
            "minecraft:particle_initial_speed": f"variable.len / {life} * math.random(0.8, 1.0)" if travels else 0.0,
            "minecraft:particle_motion_dynamic": {},
            "minecraft:particle_appearance_billboard": {
                "size": [f"{width}*{shrink}", f"{length}*{shrink}"],
                "facing_camera_mode": "lookat_direction",
                "direction": {"mode": "custom", "custom_direction": ["variable.dx", "variable.dy", "variable.dz"]},
                "uv": {"texture_width": 4, "texture_height": 4, "uv": [0, 0], "uv_size": [4, 4]}},
            "minecraft:particle_appearance_tinting": {"color": {
                "interpolant": "v.particle_age/v.particle_lifetime", "gradient": ramp}}}
        out[f"particles/hel_weapons/{pid}.particle.json"] = dumps({"format_version": "1.10.0", "particle_effect": {
            "description": {"identifier": f"hel_weapons:{pid}", "basic_render_parameters": {
                "material": "particles_alpha", "texture": "textures/particle/hel_weapons_pix"}},
            "components": comps}})


# Cleaving Crescent's wave (pack 1.0.24; 1.0.23 used the normal slash's own textures and Kyle 2026-12-11 found it "way
# too much like the normal attack. I just want the same style not the exact one. Let's make it bigger and messier. Add
# trail effects"). Its own blood-style art (tools/weapons/make_blood_fx.py: a ragged crescent, horns up, torn underside,
# echo cut, splatter) wrapped on the slash_1[e] geometry, drawn on a carrier HEL-Weapons moves along the flight (the
# extension sets its size). hel_weapons:crescent[_e] forms from the middle out (r1, r2) and holds the full wave;
# crescent_fade[_e] crumbles it at the stop (full, d1, d2, d3); crescent_trail[_e] is the afterimage it leaves every
# tick (t1, t2, t3: eroded, darker, gone in 3 ticks), so a crumbling trail follows it.
CRESCENT_RIBBON = {
    # id: (geometry source slash entity, form, texture stages in order)
    "crescent": ("slash_1", "n", ("r1", "r2", "full")),
    "crescent_e": ("slash_1e", "e", ("r1", "r2", "full")),
    "crescent_fade": ("slash_1", "n", ("full", "d1", "d2", "d3")),
    "crescent_fade_e": ("slash_1e", "e", ("full", "d1", "d2", "d3")),
    "crescent_trail": ("slash_1", "n", ("t1", "t2", "t3")),
    "crescent_trail_e": ("slash_1e", "e", ("t1", "t2", "t3")),
}


def crescent_ribbon_fx(out: dict[str, bytes]):
    import make_blood_fx as blood
    for form in ("n", "e"):
        for stage in blood.WAVE_STAGES:
            out[f"textures/entity/hel_weapons/crescent/wave_{form}_{stage}.png"] = blood.png(blood.wave(form, stage))
    for eid, (src, form, stages) in CRESCENT_RIBBON.items():
        base = json.loads(out[f"entity/hel_weapons/{src}.entity.json"])["minecraft:client_entity"]["description"]
        rc = f"controller.render.hel_weapons.{eid}"
        # stage index = ticks alive, held on the last stage
        index = " + ".join(f"(math.floor(q.life_time * 20) >= {k})" for k in range(1, len(stages)))
        out[f"render_controllers/hel_weapons_{eid}.render_controllers.json"] = dumps({
            "format_version": "1.8.0", "render_controllers": {rc: {
                "arrays": {"textures": {"Array.stages": [f"Texture.{st}" for st in stages]}},
                "geometry": "Geometry.default", "materials": [{"*": "Material.default"}],
                "textures": [f"Array.stages[{index}]"], "ignore_lighting": True}}})
        out[f"entity/hel_weapons/{eid}.entity.json"] = dumps({"format_version": "1.10.0", "minecraft:client_entity": {
            "description": {"identifier": f"hel_weapons:{eid}", "materials": base["materials"],
                            "textures": {st: f"textures/entity/hel_weapons/crescent/wave_{form}_{st}" for st in stages},
                            "geometry": base["geometry"], "render_controllers": [rc]}}})


def java_blood_fx(java: dict[str, bytes]):
    """Java models for the crescent wave (every stage, the slash ribbon's own 5-panel element layout) and the hook chain
    (two crossed 8 x 32 planes along +Y, so it reads from every side; HEL-Weapons turns it along the chain)."""
    import make_blood_fx as blood
    arc = json.loads(java["assets/hel_weapons/models/item/fx/slash_arc_n_full.json"])

    def add(name: str, model: dict, image):
        java[f"assets/hel_weapons/textures/item/fx/{name}.png"] = blood.png(image)
        java[f"assets/hel_weapons/models/item/fx/{name}.json"] = dumps(model)
        java[f"assets/hel_weapons/items/fx/{name}.json"] = dumps(
            {"model": {"type": "minecraft:model", "model": f"hel_weapons:item/fx/{name}"}})

    for form in ("n", "e"):
        for stage in blood.WAVE_STAGES:
            name = f"crescent_wave_{form}_{stage}"
            model = json.loads(json.dumps(arc))
            model["textures"] = {"arc": f"hel_weapons:item/fx/{name}", "particle": f"hel_weapons:item/fx/{name}"}
            add(name, model, blood.wave(form, stage))
        for stage in blood.CHAIN_STAGES:
            name = f"hook_chain_{form}_{stage}"
            tex = f"hel_weapons:item/fx/{name}"
            faces = lambda a, b: {a: {"uv": [0, 0, 16, 16], "texture": "#c"}, b: {"uv": [16, 0, 0, 16], "texture": "#c"}}
            model = {"textures": {"c": tex, "particle": tex}, "elements": [
                {"from": [4, -8, 8], "to": [12, 24, 8], "shade": False, "faces": faces("north", "south")},
                {"from": [8, -8, 4], "to": [8, 24, 12], "shade": False, "faces": faces("east", "west")}]}
            add(name, model, blood.chain(form, stage))


def veil_fx(out: dict[str, bytes]):
    """Veil Step particles hel_weapons:veil_burst / veil_trail [_e], placed by HEL-Weapons (VeilStep) through the
    extension's particle event. Same pixel texture and stepped shrink as the Pact pulse."""
    for pid, (n, size, life_min, life_max, (v_min, v_max), radius, ramp) in VEIL_FX.items():
        sz = f"{size}*(1-math.floor(v.particle_age/v.particle_lifetime*3)/3)"
        out[f"particles/hel_weapons/{pid}.particle.json"] = dumps({"format_version": "1.10.0", "particle_effect": {
            "description": {"identifier": f"hel_weapons:{pid}", "basic_render_parameters": {
                "material": "particles_alpha", "texture": "textures/particle/hel_weapons_pix"}},
            "components": {
                "minecraft:emitter_local_space": {"position": False, "rotation": False},
                "minecraft:emitter_rate_instant": {"num_particles": n},
                "minecraft:emitter_lifetime_once": {"active_time": 0.05},
                "minecraft:emitter_shape_sphere": {"radius": radius, "surface_only": False, "direction": "outwards"},
                "minecraft:particle_lifetime_expression": {"max_lifetime": f"math.random({life_min},{life_max})"},
                "minecraft:particle_initial_speed": f"math.random({v_min},{v_max})",
                "minecraft:particle_motion_dynamic": {"linear_acceleration": [0, -2, 0], "linear_drag_coefficient": 5},
                "minecraft:particle_appearance_billboard": {"size": [sz, sz], "facing_camera_mode": "rotate_xyz",
                                                            "uv": {"texture_width": 4, "texture_height": 4, "uv": [0, 0], "uv_size": [4, 4]}},
                "minecraft:particle_appearance_tinting": {"color": {"interpolant": "v.particle_age/v.particle_lifetime",
                                                                    "gradient": ramp}}}}})


# Veil Step skill button, PREVIEW (Kyle 2026-11-06). Its spot is baked into the pack (moving it = a new pack version):
# a column SKILL_COLUMN_W wide (share of screen HEIGHT, so it scales with the touch controls, which follow screen
# height) on the right edge; the button is centred in it, its bottom SKILL_LIFT of the screen height up, and it is
# SKILL_SIZE of the screen height square (80 px on a 1180 x 820 tablet). The jump button is drawn by the game itself, so
# "above jump" is this estimate, not attached to it. The button selects hotbar slot 8 (SKILL_SLOT_BUTTON).
# "%y" means a share of the control's OWN height, so it only works in a width (vanilla: ["100%y", "100%"]). 1.0.10 used
# "9.75%y" for the button's height too, which pointed at itself and drew the button 0 px tall (Kyle 2026-11-07).
SKILL_SIZE, SKILL_COLUMN_W, SKILL_LIFT = "9.75%", "22%y", "-26%"
# How the button selects the slot (Kyle 2026-11-08: the button did nothing; no press ever reached the server with
# 1.0.10-1.0.13, which mapped it to button.slot_8 - that is the keyboard "8" key's global mapping, not something a HUD
# button can send). The game's own touch hotbar slots (vanilla ui.brarchive: hud gui_hotbar_slot_button_prototype) map
# menu_select -> button.hotbar_select inside the "hotbar_items" collection, and the slot is the item's collection index.
# The button does exactly that: collection "hotbar_items", index SKILL_SLOT_INDEX (0-based: 7 = slot 8).
SKILL_SLOT_BUTTON = "button.hotbar_select"
SKILL_SLOT_INDEX = 7   # the scythe's Veil Step button until 1.0.45; KyutiCorgi's Whirl still uses it
# Reaper's Hook (Kyle 2026-11-21: "Above Veil Step"): same size, stacked over it with a small gap; slot 7 (index 6).
HOOK_SLOT_INDEX = 6
# Cleaving Crescent (Kyle 2026-12-09): third button, slot 9 (index 8), in the thumb arc LEFT of Reaper's Hook, same
# row and size: right column = Veil Step (bottom) + Reaper's Hook (above it); Crescent one button + gap further left,
# toward the screen centre, so it stays above the jump button. Its column's x offset is a share of the skill bar's
# width (SKILL_COLUMN_W = 22% of the screen height): -(9.75% + 1.5%) / 22% = -51.1%.
CRESCENT_SLOT_INDEX = 8
CRESCENT_COLUMN_OFFSET = "-51.1%"
SKILL_GAP = "1.5%"
SKILL_BUTTON_ALPHA = 0.6   # Kyle 2026-12-13: as see-through as the game's own touch buttons   # between the two buttons (share of screen height)


def skill_button(out: dict[str, bytes]):
    """Skill buttons on the Bedrock HUD: Veil Step selects hotbar slot 8, Reaper's Hook (above it) slot 7; HEL-Weapons cancels that switch while the
    scythe is held and treats it as the skill press. Added to the HUD root panel by a modification (nothing replaced),
    shown only while the Umbra bar is (scythe held), using the same hidden-tip data control."""
    sys.path.insert(0, str(Path(__file__).resolve().parent))
    import make_skill_button
    for name, data in make_skill_button.build().items():
        if name.startswith("skill_veil"):
            continue
        out[f"textures/ui/hel_weapons/{name}"] = data
    shown = "(not (#preserved_text = 'helumbra:x') and not (#preserved_text = ''))"   # same rule as the Umbra bar
    # Cooldown (Kyle 2026-11-08): HEL-Weapons sends a hidden tip "helskill:v<digit>" (VeilStepRules: seconds left,
    # 0 = ready). A second data control, the Umbra one's twin with its own prefix, keeps the last one; while the digit
    # isn't 0 the button is dimmed and shows it. Drawn over the button (no input of its own), so taps still reach it.
    out["textures/ui/hel_weapons/skill_dim.png"] = make_skill_button.png([[make_skill_button.COLORS["K"]] * 4] * 4)
    ui = {"namespace": "hel_skill"}

    def cooldown_overlay(name: str, upd: str, letter: str, lift: str) -> dict:
        """A dimmed square with the seconds left, over a skill button. Its own data control (the Umbra one's twin)
        keeps the last hidden tip starting with `upd`; the code is `letter` + digit, 0 = ready."""
        data = {"type": "panel", "size": [0, 0], "bindings": [
            {"binding_name": "#tip_text", "binding_condition": "always"},
            {"binding_name": "#tip_text", "binding_name_override": "#preserved_text", "binding_condition": "visibility_changed"},
            {"binding_type": "view", "target_property_name": "#visible",
             "source_property_name": f"(not (#tip_text = #preserved_text) and not ((#tip_text - '{upd}') = #tip_text))"}]}
        digit = "(('%.2s' * #code) - ('%.1s' * #code))"        # "v3" -> "3" (no digit is ever a letter)
        cooling = f"((('%.1s' * #code) = '{letter}') and not ({digit} = '0'))"
        read_code = {"binding_type": "view", "source_control_name": "hel_cd", "resolve_sibling_scope": True,
                     "source_property_name": f"(#preserved_text - '{upd}')", "target_property_name": "#code"}
        ui[name + "_data"] = data
        return {"type": "panel", "size": ["100%", SKILL_SIZE], "layer": 45,
                "controls": [
                    {f"hel_cd@hel_skill.{name}_data": {}},
                    {"dim": {"type": "image", "texture": "textures/ui/hel_weapons/skill_dim", "size": ["100%", "100%"],
                             "alpha": 0.72, "layer": 46,
                             "bindings": [read_code, {"binding_type": "view", "source_property_name": cooling,
                                                      "target_property_name": "#visible"}]}},
                    {"seconds": {"type": "label", "text": "#text", "layer": 47, "color": [1.0, 0.953, 0.933],
                                 "shadow": True, "font_scale_factor": 2.5, "anchor_from": "center", "anchor_to": "center",
                                 "bindings": [read_code,
                                              {"binding_type": "view", "source_property_name": digit,
                                               "target_property_name": "#text"},
                                              {"binding_type": "view", "source_property_name": cooling,
                                               "target_property_name": "#visible"}]}}]}

    # Kyle 2026-12-13: "make the opacity same with the official Minecraft buttons" (the game's touch buttons are see-
    # through; matched by eye from his tablet: about 60%). Pressed stays a little stronger, like the game's own.
    picture = lambda tex, alpha=SKILL_BUTTON_ALPHA: {"type": "image", "texture": f"textures/ui/hel_weapons/{tex}",
                                                     "size": ["100%", "100%"], "layer": 1, "alpha": alpha}
    def skill_button_control(tex: str, index: int) -> dict:
        return {"type": "button", "size": ["100%", SKILL_SIZE], "layer": 40,
                "default_control": "default", "hover_control": "hover", "pressed_control": "pressed",
                "focus_enabled": False, "prevent_touch_input": True,
                "collection_index": index,
                "button_mappings": [
                    {"from_button_id": "button.menu_select", "to_button_id": SKILL_SLOT_BUTTON, "mapping_type": "pressed",
                     "button_up_right_of_first_refusal": True},
                    {"to_button_id": "button.slot_pressed", "mapping_type": "pressed"}],
                "bindings": [{"binding_collection_name": "hotbar_items", "binding_type": "collection_details"}],
                "controls": [{"default": picture(tex)}, {"hover": picture(tex)}, {"pressed": picture(tex + "_pressed", 0.85)}]}

    # Veil Step has no button since 1.0.46 (Kyle 2026-12-19: double tap an arrow); its place stays empty so the others
    # keep their spot. Reaper's Hook: hidden tip "helhook:h<digit>" (ReapersHookRules)
    ui["hook_cooldown"] = cooldown_overlay("hook_cd", "helhook:", "h", SKILL_LIFT)
    ui["hook_button"] = skill_button_control("skill_hook", HOOK_SLOT_INDEX)
    # Cleaving Crescent: hidden tip "helcres:c<digit>" (CrescentRules)
    ui["crescent_cooldown"] = cooldown_overlay("crescent_cd", "helcres:", "c", SKILL_LIFT)
    ui["crescent_button"] = skill_button_control("skill_crescent", CRESCENT_SLOT_INDEX)

    # 1.0.17 (Kyle 2026-11-21: "both skill buttons just select the 1st item in my hotbar"): the buttons sat loose in a
    # plain panel with collection_index set in their template, so the game took index 0 (slot 1) for both, and only the
    # real slot 8 ever dashed. Now laid out like the game's own fixed-slot buttons (vanilla realms slot picker): direct
    # children of a STACK PANEL that names the collection, with collection_index set on each instance. The column is
    # one button wide (SKILL_SIZE of the screen height, as a share of its own full height), centred where the single
    # button was: filler, Reaper's Hook, a gap, Veil Step, then SKILL_LIFT of space below.
    def column(children: list, collection: bool) -> dict:
        col = {"type": "stack_panel", "orientation": "vertical", "size": [SKILL_SIZE + "y", "100%"],
               "anchor_from": "bottom_middle", "anchor_to": "bottom_middle", "layer": 40 if collection else 45,
               "controls": [{"top_fill": {"type": "panel", "size": ["100%", "fill"]}}] + children[:1]
                           + [{"gap": {"type": "panel", "size": ["100%", SKILL_GAP]}}] + children[1:]
                           + [{"bottom_space": {"type": "panel", "size": ["100%", SKILL_LIFT.lstrip("-")]}}]}
        if collection:
            col["collection_name"] = "hotbar_items"
        return col

    def left_column(child: dict, collection: bool) -> dict:
        """The Crescent's column: one button on the Reaper's Hook row, one button + gap left of the right column."""
        below = f"{float(SKILL_LIFT.strip('-%')) + float(SKILL_SIZE.rstrip('%')) + float(SKILL_GAP.rstrip('%')):.2f}%"
        col = {"type": "stack_panel", "orientation": "vertical", "size": [SKILL_SIZE + "y", "100%"],
               "anchor_from": "bottom_middle", "anchor_to": "bottom_middle", "offset": [CRESCENT_COLUMN_OFFSET, 0],
               "layer": 40 if collection else 45,
               "controls": [{"top_fill": {"type": "panel", "size": ["100%", "fill"]}}, child,
                            {"bottom_space": {"type": "panel", "size": ["100%", below]}}]}
        if collection:
            col["collection_name"] = "hotbar_items"
        return col
    ui["skill_bar"] = {
        "type": "panel", "size": [SKILL_COLUMN_W, "100%"], "anchor_from": "bottom_right",
        "anchor_to": "bottom_right", "layer": 40,
        "controls": [
            {"hel_vis@hel_umbra.data_control": {}},
            {"buttons": {"type": "panel", "size": ["100%", "100%"], "layer": 40,
                         "controls": [
                             {"press_col": column([{"hook@hel_skill.hook_button": {"collection_index": HOOK_SLOT_INDEX}},
                                                   {"veil_space": {"type": "panel", "size": ["100%", SKILL_SIZE]}}],
                                                  True)},
                             {"cd_col": column([{"hook_cd@hel_skill.hook_cooldown": {}},
                                                {"veil_space": {"type": "panel", "size": ["100%", SKILL_SIZE]}}], False)},
                             {"press_col_left": left_column(
                                 {"crescent@hel_skill.crescent_button": {"collection_index": CRESCENT_SLOT_INDEX}}, True)},
                             {"cd_col_left": left_column({"crescent_cd@hel_skill.crescent_cooldown": {}}, False)}],
                         "bindings": [{"binding_type": "view", "source_control_name": "hel_vis",
                                       "resolve_sibling_scope": True, "source_property_name": shown,
                                       "target_property_name": "#visible"}]}}]}
    # 1.0.18 (Kyle 2026-11-21: "make the skill button the only trigger"): the server can't tell a drawn button from a
    # tap on the real hotbar slot (both send the same slot select), so while the scythe is held the real slots 7 and 8
    # get a dim cover that takes the tap and does nothing. It copies the touch hotbar's own frame (vanilla hud
    # hotbar_panel_pocket: anchored at #hotbar_offset_x/y, sized #hotbar_size_x/y, 1 px cap, 10% ellipsis on the left
    # when shown, then the 9 slots in 90%), so it lands on slots 7 and 8 wherever the game puts the hotbar.
    def cover_cell(name: str, width: str = "11.111%") -> dict:
        return {name: {"type": "button", "size": [width, "100%"], "layer": 1,
                       "default_control": "default", "hover_control": "default", "pressed_control": "default",
                       "focus_enabled": False,
                       "button_mappings": [{"from_button_id": "button.menu_select", "to_button_id": "button.hel_reserved_slot",
                                            "mapping_type": "pressed", "button_up_right_of_first_refusal": True}],
                       "controls": [{"default": {"type": "image", "texture": "textures/ui/hel_weapons/skill_dim",
                                                 "size": ["100%", "100%"], "alpha": 0.55}}]}}
    # 1.0.20 (Kyle 2026-12-07: the covers sat about half a slot too high; "place it dynamically rather than eye
    # balling it", for tablets too): the cover now lives INSIDE the game's own touch hotbar. The pack replaces the
    # slot grid in vanilla hud hotbar_panel_pocket with a panel of the same size holding the original grid plus the
    # cover row (first 6 slots empty, slots 7 and 8 covered), so it moves and scales with the real slots on any
    # screen, HUD layout or hotbar position.
    ui["hotbar_cover"] = {
        "type": "stack_panel", "orientation": "horizontal", "size": ["100%", "100%"], "layer": 60,
        "controls": [{"first_six": {"type": "panel", "size": ["66.667%", "100%"]}},
                     cover_cell("slot_7"), {"slot_8": {"type": "panel", "size": ["11.111%", "100%"]}}, cover_cell("slot_9")],
        "bindings": [{"binding_type": "view", "source_control_name": "hel_vis_cover", "resolve_sibling_scope": True,
                      "source_property_name": shown, "target_property_name": "#visible"}]}
    # what replaces the pocket hotbar's grid: same size as before (90% of the hotbar, after the ellipsis)
    pocket_grid = {"hotbar_grid_with_cover": {
        "type": "panel", "size": ["90%", "100%"],
        "controls": [{"hotbar_grid@hud.hotbar_grid": {"size": ["100%", "100%"],
                                                      "grid_item_template": "hud.gui_hotbar_grid_item_pocket"}},
                     {"hel_vis_cover@hel_umbra.data_control": {}},
                     {"hel_cover@hel_skill.hotbar_cover": {}}]}}
    # 1.0.21 (Kyle 2026-12-07: "the dim squares are now missing"): 1.0.20 gave the replace modification a LIST as its
    # value, which the game ignores (replace takes one control), so nothing changed. Now one control. The classic
    # hotbar (hud hotbar_panel -> hotbar_grid_frame, used when the touch HUD isn't the customizable one) gets the
    # cover too: its slots are a fixed 20 x 22 units each, so slots 7 and 8 are x 120..160 of the grid.
    # 1.0.23 (Kyle 2026-12-09: "the hotbar on bedrock is messed up"): hotbar_grid_frame is "100%c" wide, which is the
    # SUM of its children's widths, so a 60-wide cover made the frame 3 slots wider (items, frame and ellipsis drifted
    # apart). Like vanilla's own hotbar_slots_renderer the cover is now 0 wide and draws its cells outside itself.
    ui["hotbar_cover_frame"] = {
        "type": "panel", "size": [0, 22], "anchor_from": "top_left", "anchor_to": "top_left",
        "layer": 60,
        "controls": [{"hel_vis_cover@hel_umbra.data_control": {}},
                     {"cells": {"type": "stack_panel", "orientation": "horizontal", "size": [60, 22],
                                "anchor_from": "top_left", "anchor_to": "top_left", "offset": [120, 0],
                                "controls": [cover_cell("slot_7", "33.333%"), {"slot_8": {"type": "panel", "size": ["33.333%", "100%"]}},
                                             cover_cell("slot_9", "33.334%")],
                                "bindings": [{"binding_type": "view", "source_control_name": "hel_vis_cover",
                                              "resolve_sibling_scope": True, "source_property_name": shown,
                                              "target_property_name": "#visible"}]}}]}
    out["ui/hel_weapons/skill_bar.json"] = dumps(ui)
    defs = json.loads(out["ui/_ui_defs.json"])
    defs["ui_defs"].append("ui/hel_weapons/skill_bar.json")
    out["ui/_ui_defs.json"] = dumps(defs)
    hud = json.loads(out["ui/hud_screen.json"])
    hud["root_panel"] = {"modifications": [{"array_name": "controls", "operation": "insert_back",
                                            "value": [{"hel_skill_bar@hel_skill.skill_bar": {}}]}]}
    hud["hotbar_panel_pocket"] = {"modifications": [{"array_name": "controls", "operation": "replace",
                                                     "control_name": "hotbar_grid", "value": pocket_grid}]}
    hud["hotbar_grid_frame"] = {"modifications": [{"array_name": "controls", "operation": "insert_back",
                                                   "value": [{"hel_cover_frame@hel_skill.hotbar_cover_frame": {}}]}]}
    out["ui/hud_screen.json"] = dumps(hud)


def validate_bedrock(out: dict[str, bytes]):
    problems = []
    defined = {"geometry": set(), "animation": set(), "controller.render": set()}
    texts = {p: b.decode("utf-8") for p, b in out.items() if p.endswith(".json")}
    for p, t in texts.items():
        d = json.loads(t)
        if isinstance(d, list):                          # texts/languages.json
            continue
        for g in d.get("minecraft:geometry", []):
            defined["geometry"].add(g["description"]["identifier"])
        defined["animation"].update(d.get("animations", {}).keys())
        defined["controller.render"].update(d.get("render_controllers", {}).keys())
        m = LEFTOVER.search(t)
        if m:
            problems.append(f"{p}: spike identifier left: {m.group(0)}")
        if LEFTOVER.search(p):
            problems.append(f"path still spike-named: {p}")
    for p, t in texts.items():
        for g in re.findall(r'"(geometry\.[\w.]+)"', t):
            if g not in defined["geometry"]:
                problems.append(f"{p}: missing geometry {g}")
        for a in re.findall(r'"(animation\.[\w.]+)"', t):
            if a not in defined["animation"]:
                problems.append(f"{p}: missing animation {a}")
        for r in re.findall(r'"(controller\.render\.[\w.]+)"', t):
            if r not in defined["controller.render"] and not r.startswith("controller.render.item_default"):
                problems.append(f"{p}: missing render controller {r}")
        for tex in re.findall(r'"(textures/[\w/.-]+)"', t):
            if tex.startswith("textures/misc/") or tex == "textures/item_texture":
                continue
            if tex + ".png" not in out and tex + ".tga" not in out:
                problems.append(f"{p}: missing texture {tex}")
    return problems, {k: sorted(v) for k, v in defined.items()}


# ------------------------------------------------------------------ Java

def port_java(src: Path):
    z = zipfile.ZipFile(src)
    names = set(z.namelist())
    out: dict[str, bytes] = {}

    def add_model(model_id: str):
        ns, path = model_id.split(":", 1)
        mp = f"assets/{ns}/models/{path}.json"
        d = load_json(z.read(mp))
        out[rename(mp, JAVA_RENAMES)] = rename(z.read(mp).decode("utf-8"), JAVA_RENAMES).encode("utf-8")
        for tex in set(d.get("textures", {}).values()):
            tns, tpath = tex.split(":", 1)
            tp = f"assets/{tns}/textures/{tpath}.png"
            out[rename(tp, JAVA_RENAMES)] = z.read(tp)
            if tp + ".mcmeta" in names:
                out[rename(tp + ".mcmeta", JAVA_RENAMES)] = z.read(tp + ".mcmeta")

    for src_item, dst_item in JAVA_ITEMS.items():
        t = z.read(src_item).decode("utf-8")
        out[dst_item] = rename(t, JAVA_RENAMES).encode("utf-8")
        add_model(json.loads(t)["model"]["model"])
    for n in sorted(names):
        if n.startswith("assets/hel_slash/items/") and (n.split("/")[-1].startswith(("one_", "smr_"))):
            t = z.read(n).decode("utf-8")
            out[rename(n, JAVA_RENAMES)] = rename(t, JAVA_RENAMES).encode("utf-8")
            add_model(json.loads(t)["model"]["model"])
    meta = load_json(z.read("pack.mcmeta"))
    meta["pack"]["description"] = "House of EL - Weapons"
    meta.pop("overlays", None)
    # 26.3 (2026-11-17): resource format 97. The item/model JSON this pack uses is unchanged from 84, so just widen the
    # accepted range (pack_format stays for older clients).
    meta["pack"]["max_format"] = max(int(meta["pack"].get("max_format", 0)), JAVA_MAX_FORMAT)
    meta["pack"]["supported_formats"] = [meta["pack"].get("min_format", 46), meta["pack"]["max_format"]]
    out["pack.mcmeta"] = dumps(meta)
    if "pack.png" in names:
        out["pack.png"] = z.read("pack.png")
    return out


def validate_java(out: dict[str, bytes]):
    problems = []
    for p, b in out.items():
        if not p.endswith(".json") and not p.endswith(".mcmeta"):
            continue
        t = b.decode("utf-8")
        if re.search(r"hel_miriyoku|hel_slash|hel_spike", t + p):
            problems.append(f"spike identifier left in {p}")
        for ref in re.findall(r'"(hel_weapons:[\w/]+)"', t):
            ns, path = ref.split(":", 1)
            if p.startswith("assets/hel_weapons/items/"):
                if f"assets/{ns}/models/{path}.json" not in out:
                    problems.append(f"{p}: missing model {ref}")
            elif p.startswith("assets/hel_weapons/models/"):
                if f"assets/{ns}/textures/{path}.png" not in out:
                    problems.append(f"{p}: missing texture {ref}")
    return problems


# miriyoku's Twin Rifts (pack 1.0.26, Claude Duet 2026-12-11): a round rift of crisp void / crimson pixels swirling in
# toward its middle, drawn on the plane HEL-Weapons gives (variable.nx/ny/nz = the rift's facing, variable.r = radius),
# re-sent every 2 ticks while it is open (it may stay on screen: Style Guide rule 4 names Twin Rifts). rift_core = a few
# near-black pixels drifting in the middle. Colours step (floor) instead of blending.
RIFT_FX = {
    # id: (pixels, size, life, surface, speed, ramp)
    "rift_ring": (7, 0.09, 0.3, True, 1.6, {"0.0": [1, 0.93, 0.9, 1], "0.34": [0.86, 0.1, 0.16, 1], "0.67": [0.5, 0.02, 0.08, 1], "1.0": [0.16, 0.0, 0.03, 1]}),
    "rift_ring_e": (7, 0.09, 0.3, True, 1.6, {"0.0": [0.55, 0.24, 0.78, 1], "0.34": [0.45, 0.04, 0.2, 1], "0.67": [0.22, 0.03, 0.25, 1], "1.0": [0.07, 0.0, 0.07, 1]}),
    "rift_core": (4, 0.12, 0.5, False, 0.3, {"0.0": [0.12, 0.0, 0.05, 1], "0.5": [0.06, 0.0, 0.03, 1], "1.0": [0.02, 0.0, 0.01, 1]}),
}


def rift_fx(out: dict[str, bytes]):
    for pid, (n, size, life, surface, speed, ramp) in RIFT_FX.items():
        step = "math.floor(v.particle_age/v.particle_lifetime*3)/3"
        out[f"particles/hel_weapons/{pid}.particle.json"] = dumps({"format_version": "1.10.0", "particle_effect": {
            "description": {"identifier": f"hel_weapons:{pid}", "basic_render_parameters": {
                "material": "particles_alpha", "texture": "textures/particle/hel_weapons_pix"}},
            "components": {
                "minecraft:emitter_local_space": {"position": False, "rotation": False},
                "minecraft:emitter_rate_instant": {"num_particles": n},
                "minecraft:emitter_lifetime_once": {"active_time": 0.05},
                "minecraft:emitter_shape_disc": {"radius": "variable.r" if surface else "variable.r*0.5",
                                                 "plane_normal": ["variable.nx", "variable.ny", "variable.nz"],
                                                 "surface_only": surface, "direction": "inwards"},
                "minecraft:particle_lifetime_expression": {"max_lifetime": f"{life}*math.random(0.8,1.0)"},
                "minecraft:particle_initial_speed": f"{speed}*math.random(0.6,1.0)",
                "minecraft:particle_motion_dynamic": {"linear_drag_coefficient": 2},
                "minecraft:particle_appearance_billboard": {"size": [f"{size}*(1-{step}*0.6)", f"{size}*(1-{step}*0.6)"],
                                                            "facing_camera_mode": "rotate_xyz",
                                                            "uv": {"texture_width": 4, "texture_height": 4, "uv": [0, 0], "uv_size": [4, 4]}},
                "minecraft:particle_appearance_tinting": {"color": {"interpolant": step, "gradient": ramp}}}}})


# ------------------------------------------------------------------ Narashi: Sunset Bubbler effects (pack 1.0.25)
# Art: tools/weapons/make_bubble_fx.py (Style Guide -> Narashi: hard sheen bands on the outline, clear inside, plum edge,
# pale-gold highlight, cute shine; pops crumble in hard chunks; gold dust = 3D gold cubes). HEL-Weapons (fx/BubbleFx)
# places every particle through HEL-WeaponsExt's particle event and ALWAYS sends every Molang variable a particle reads
# (a missing variable reads as 0). Bubbles are billboards re-sent each tick by the server simulation (no entity per
# bubble); each copy moves with the bubble's own velocity (variable.dx/dy/dz + spd) for its short life, so copies line up.
# Particle sizes are HALF sizes (Bedrock billboard convention, see hook_chain).
BUBBLE_PX = {"bubble": 10, "big": 32}
BUBBLE_HALF = 0.35        # stream bubble: 10 px across 0.7 blocks
NARASHI_POP_SHEETS = ("n", "s", "p", "steam", "gold", "foam", "teal", "abyss", "rust", "wind", "mint", "leaf", "goo")   # teal = ducky (shared chunk particle)


def _bb_particle(pid: str, texture: str, comps: dict) -> bytes:
    return dumps({"format_version": "1.10.0", "particle_effect": {
        "description": {"identifier": f"hel_weapons:{pid}", "basic_render_parameters": {
            "material": "particles_alpha", "texture": texture}},
        "components": {"minecraft:emitter_local_space": {"position": False, "rotation": False}, **comps}}})


def narashi_fx(out: dict[str, bytes]):
    import make_bubble_fx as art
    sheets = art.all_sheets()
    for name, im in sheets.items():
        out[f"textures/particle/hel_weapons_narashi_{name}.png"] = art.png(im)
    moving = {
        "minecraft:emitter_rate_instant": {"num_particles": 1},
        "minecraft:emitter_lifetime_once": {"active_time": 0.05},
        "minecraft:emitter_shape_point": {"direction": ["variable.dx", "variable.dy", "variable.dz"]},
        "minecraft:particle_initial_speed": "variable.spd",
        "minecraft:particle_motion_dynamic": {},
    }
    # stream bubble (and Barrage drops): bubble_<n|s|p>, frame = sheen step (variable.frame)
    for pal in ("n", "s", "p"):
        px = BUBBLE_PX["bubble"]
        out[f"particles/hel_weapons/narashi_bubble_{pal}.particle.json"] = _bb_particle(
            f"bubble_{pal}", f"textures/particle/hel_weapons_narashi_bubble_{pal}", {**moving,
                "minecraft:particle_lifetime_expression": {"max_lifetime": 0.075},
                "minecraft:particle_appearance_billboard": {"size": [BUBBLE_HALF, BUBBLE_HALF], "facing_camera_mode": "rotate_xyz",
                    "uv": {"texture_width": px * 4, "texture_height": px,
                           "uv": [f"math.mod(math.floor(variable.frame), 4) * {px}", 0], "uv_size": [px, px]}}})
        # Big Bubble / shield + carry shell: big_<n|s|p>, radius variable.size
        px = BUBBLE_PX["big"]
        out[f"particles/hel_weapons/narashi_big_{pal}.particle.json"] = _bb_particle(
            f"big_{pal}", f"textures/particle/hel_weapons_narashi_big_{pal}", {**moving,
                "minecraft:particle_lifetime_expression": {"max_lifetime": 0.1},
                "minecraft:particle_appearance_billboard": {"size": ["variable.size", "variable.size"], "facing_camera_mode": "rotate_xyz",
                    "uv": {"texture_width": px * 4, "texture_height": px,
                           "uv": [f"math.mod(math.floor(variable.frame), 4) * {px}", 0], "uv_size": [px, px]}}})
    # pops: hard chunks crumbling in 3 steps (full, eroded, one pixel), one chunk shape/colour per particle.
    # vars: n (count), r (shell radius), spd (outward speed), px (half size), life (s), g (gravity, negative = falls)
    for sheet in NARASHI_POP_SHEETS:
        out[f"particles/hel_weapons/narashi_pop_{sheet}.particle.json"] = _bb_particle(
            f"pop_{sheet}", f"textures/particle/hel_weapons_narashi_chunks_{sheet}", {
                "minecraft:emitter_rate_instant": {"num_particles": "variable.n"},
                "minecraft:emitter_lifetime_once": {"active_time": 0.05},
                "minecraft:emitter_shape_sphere": {"radius": "variable.r", "surface_only": True, "direction": "outwards"},
                "minecraft:particle_lifetime_expression": {"max_lifetime": "variable.life * math.random(0.75, 1.0)"},
                "minecraft:particle_initial_speed": "variable.spd * math.random(0.6, 1.0)",
                "minecraft:particle_motion_dynamic": {"linear_acceleration": [0, "variable.g", 0], "linear_drag_coefficient": 2.5},
                "minecraft:particle_appearance_billboard": {"size": ["variable.px", "variable.px"], "facing_camera_mode": "rotate_xyz",
                    "uv": {"texture_width": 16, "texture_height": 12,
                           "uv": ["math.floor(variable.particle_random_1 * 3.999) * 4",
                                  "math.min(2, math.floor(variable.particle_age / variable.particle_lifetime * 3)) * 4"],
                           "uv_size": [4, 4]}}})
    # small foam bubbles: soap marker (clinging, rising a little), Bubble Lift column (rising), Deep Breath.
    # vars: n, r (disc radius), spd (up), g, life. Whole for the first half of its life, then crumbles in two steps.
    out["particles/hel_weapons/narashi_mini.particle.json"] = _bb_particle(
        "mini", "textures/particle/hel_weapons_narashi_mini", {
            "minecraft:emitter_rate_instant": {"num_particles": "variable.n"},
            "minecraft:emitter_lifetime_once": {"active_time": 0.05},
            "minecraft:emitter_shape_disc": {"radius": "variable.r", "plane_normal": [0, 1, 0], "surface_only": False,
                                             "direction": [0, 1, 0]},
            "minecraft:particle_lifetime_expression": {"max_lifetime": "variable.life * math.random(0.8, 1.0)"},
            "minecraft:particle_initial_speed": "variable.spd * math.random(0.7, 1.0)",
            "minecraft:particle_motion_dynamic": {"linear_acceleration": [0, "variable.g", 0]},
            "minecraft:particle_appearance_billboard": {"size": ["variable.sz", "variable.sz"], "facing_camera_mode": "rotate_xyz",
                "uv": {"texture_width": 18, "texture_height": 6,
                       "uv": ["math.clamp(math.floor((variable.particle_age / variable.particle_lifetime - 0.5) * 4) + 1, 0, 2) * 6", 0],
                       "uv_size": [6, 6]}}})
    # Sunset Shimmer: a few sparks blinking on / off around the bubble's edge (no glow). vars: n, r
    out["particles/hel_weapons/narashi_spark.particle.json"] = _bb_particle(
        "spark", "textures/particle/hel_weapons_narashi_spark", {
            "minecraft:emitter_rate_instant": {"num_particles": "variable.n"},
            "minecraft:emitter_lifetime_once": {"active_time": 0.05},
            "minecraft:emitter_shape_sphere": {"radius": "variable.r", "surface_only": True, "direction": "outwards"},
            "minecraft:particle_lifetime_expression": {"max_lifetime": 0.4},
            "minecraft:particle_initial_speed": 0.0,
            "minecraft:particle_motion_dynamic": {},
            "minecraft:particle_appearance_billboard": {"size": [0.16, 0.16], "facing_camera_mode": "rotate_xyz",
                "uv": {"texture_width": 16, "texture_height": 4,
                       "uv": ["math.min(3, math.floor(variable.particle_age / variable.particle_lifetime * 4)) * 4", 0],
                       "uv_size": [4, 4]}}})
    # gold dust: 6 chunky 3D gold cubes on two counter-turning tilted rings (Pact link recipe), drawn on a carrier that
    # follows the purple bubble; the carrier's scale = ring radius in blocks (1 = 16 px ring, 4 px = 1/4-block cubes)
    out["textures/entity/hel_weapons/narashi/gold_cube.png"] = art.png(sheets["gold_cube"])
    import math
    bones = [{"name": "root", "pivot": [0, 0, 0]},
             {"name": "ring_a", "parent": "root", "pivot": [0, 0, 0], "rotation": [16, 0, 0]},
             {"name": "ring_b", "parent": "root", "pivot": [0, 0, 0], "rotation": [-22, 0, 0]}]
    faces = {"north": 1, "south": 2, "east": 1, "west": 2, "up": 0, "down": 3}
    for k in range(6):
        a = math.radians(k * 60 + (15 if k % 2 else 0))
        cx, cz, y, h = round(16 * math.cos(a), 3), round(16 * math.sin(a), 3), (2, -3, 4, -2, 1, -4)[k], 2
        bones.append({"name": f"c{k}", "parent": "ring_a" if k % 2 == 0 else "ring_b", "pivot": [cx, y, cz],
                      "cubes": [{"origin": [cx - h, y - h, cz - h], "size": [4, 4, 4],
                                 "uv": {f: {"uv": [i * 4, 0], "uv_size": [4, 4]} for f, i in faces.items()}}]})
    out["models/entity/hel_weapons/narashi/gold_dust.geo.json"] = dumps({"format_version": "1.12.0",
        "minecraft:geometry": [{"description": {"identifier": "geometry.hel_weapons.gold_dust", "texture_width": 16,
                                                "texture_height": 4, "visible_bounds_width": 6, "visible_bounds_height": 6,
                                                "visible_bounds_offset": [0, 0, 0]}, "bones": bones}]})
    spin = {"ring_a": {"rotation": [0, "q.life_time * 110", 0]}, "ring_b": {"rotation": [0, "-q.life_time * 85", 0]}}
    for k in range(6):
        spin[f"c{k}"] = {"rotation": [f"q.life_time * 90 + {k * 40}", f"q.life_time * 130 + {k * 25}", 0],
                         "position": [0, f"math.sin(q.life_time * 160 + {k * 60}) * 1.5", 0]}
    out["animations/hel_weapons_gold_dust.animation.json"] = dumps({"format_version": "1.8.0", "animations": {
        "animation.hel_weapons.gold_dust": {"loop": True, "bones": spin}}})
    out["render_controllers/hel_weapons_gold_dust.render_controllers.json"] = dumps({"format_version": "1.8.0",
        "render_controllers": {"controller.render.hel_weapons.gold_dust": {
            "geometry": "Geometry.default", "materials": [{"*": "Material.default"}], "textures": ["Texture.default"],
            "ignore_lighting": True}}})
    out["entity/hel_weapons/gold_dust.entity.json"] = dumps({"format_version": "1.10.0", "minecraft:client_entity": {
        "description": {"identifier": "hel_weapons:gold_dust", "materials": {"default": "entity_alphatest"},
                        "textures": {"default": "textures/entity/hel_weapons/narashi/gold_cube"},
                        "geometry": {"default": "geometry.hel_weapons.gold_dust"},
                        "animations": {"spin": "animation.hel_weapons.gold_dust"}, "scripts": {"animate": ["spin"]},
                        "render_controllers": ["controller.render.hel_weapons.gold_dust"]}}})


def narashi_java_fx(java: dict[str, bytes]):
    """Java side of the same art (HEL-Weapons fx/BubbleFx): billboard item_displays for the Big Bubble and the shield /
    carry shells (one flat quad, both faces, the 4 sheen frames as an animated texture stepping every 4 ticks), a ring
    of six 3D gold cubes for the gold dust, and chunk items whose texture Java's item-crumb particle samples (pops)."""
    import make_bubble_fx as art
    from PIL import Image

    def add(name: str, model: dict, image, mcmeta: dict | None = None):
        java[f"assets/hel_weapons/textures/item/fx/{name}.png"] = art.png(image)
        if mcmeta:
            java[f"assets/hel_weapons/textures/item/fx/{name}.png.mcmeta"] = dumps(mcmeta)
        java[f"assets/hel_weapons/models/item/fx/{name}.json"] = dumps(model)
        java[f"assets/hel_weapons/items/fx/{name}.json"] = dumps(
            {"model": {"type": "minecraft:model", "model": f"hel_weapons:item/fx/{name}"}})

    for pal in ("n", "s", "p"):
        sheet = art.big(pal)
        strip = Image.new("RGBA", (32, 32 * 4), (0, 0, 0, 0))      # Java animations are vertical strips
        for f in range(4):
            strip.paste(sheet.crop((f * 32, 0, f * 32 + 32, 32)), (0, f * 32))
        tex = f"hel_weapons:item/fx/narashi_big_{pal}"
        add(f"narashi_big_{pal}", {"textures": {"b": tex, "particle": tex}, "elements": [
            {"from": [0, 0, 8], "to": [16, 16, 8], "shade": False,
             "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#b"}, "north": {"uv": [16, 0, 0, 16], "texture": "#b"}}}]},
            strip, {"animation": {"frametime": 4}})
    # gold dust: 16 x 16 texture, the four swatches tiled in rows (top highlight, sides, bottom)
    cube = art.gold_cube()
    gold = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for i in range(4):
        for j in range(4):
            gold.paste(cube.crop((i * 4, 0, i * 4 + 4, 4)), (j * 4, i * 4))
    import math
    els = []
    for k in range(6):
        a = math.radians(k * 60)
        cx, cz, y = 8 + 7.5 * math.cos(a), 8 + 7.5 * math.sin(a), 8 + (1, -1.5, 2, -1, 0.5, -2)[k]
        uv = lambda row: {"uv": [0, row * 4, 4, row * 4 + 4], "texture": "#g"}
        els.append({"from": [round(cx - 1.5, 3), round(y - 1.5, 3), round(cz - 1.5, 3)],
                    "to": [round(cx + 1.5, 3), round(y + 1.5, 3), round(cz + 1.5, 3)], "shade": False,
                    "faces": {"up": uv(0), "north": uv(1), "south": uv(2), "east": uv(1), "west": uv(2), "down": uv(3)}})
    add("narashi_gold_dust", {"textures": {"g": "hel_weapons:item/fx/narashi_gold_dust",
                                           "particle": "hel_weapons:item/fx/narashi_gold_dust"}, "elements": els}, gold)
    # chunk items: 16 x 16 of 4 x 4 solid blocks in the sheet's colours (each crumb Java draws is one hard block)
    for sheet in NARASHI_POP_SHEETS:
        src = art.all_sheets()[f"chunks_{sheet}"]
        cols = [src.getpixel((i * 4 + 1, 1)) for i in range(4)]
        im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for i in range(4):
            for j in range(4):
                c = cols[(i + j * 3) % 4]
                for x in range(4):
                    for y in range(4):
                        im.putpixel((i * 4 + x, j * 4 + y), c)
        tex = f"hel_weapons:item/fx/narashi_chunk_{sheet}"
        add(f"narashi_chunk_{sheet}", {"parent": "minecraft:item/generated", "textures": {"layer0": tex}}, im)


# Narashi round 2 (Kyle 2026-12-13, test notes): every bubble is a 3D pixel ball (make_bubble3d.py), drawn on Bedrock as
# pack entities on HEL-WeaponsExt carriers (scale = diameter in blocks) and on Java as item_display models. mote = stream
# bubble / Barrage drop (6 voxels), orb = Big Bubble / shells (12 voxels); n = normal, s = Sunset Shimmer, g = gold (full
# feed). Bands flow one step every 4 ticks (Bedrock: 4 textures picked by life time; Java: an animated texture).
NARASHI_3D = {"bubble3d": "mote", "orb3d": "orb"}


def narashi3d_fx(bedrock: dict[str, bytes], java: dict[str, bytes]):
    import make_bubble3d as b3
    for eid, size in NARASHI_3D.items():
        d = b3.SIZES[size]
        geo = f"geometry.hel_weapons.narashi_{eid}"
        bedrock[f"models/entity/hel_weapons/narashi/{eid}.geo.json"] = dumps(b3.bedrock_geometry(d, geo))
        rc = f"controller.render.hel_weapons.narashi_{eid}"
        bedrock[f"render_controllers/hel_weapons_narashi_{eid}.render_controllers.json"] = dumps({
            "format_version": "1.8.0", "render_controllers": {rc: {
                "arrays": {"textures": {"Array.frames": [f"Texture.f{f}" for f in range(b3.FRAMES)]}},
                "geometry": "Geometry.default", "materials": [{"*": "Material.default"}],
                "textures": [f"Array.frames[math.mod(math.floor(q.life_time * 5), {b3.FRAMES})]"],
                "ignore_lighting": True}}})
        for pal in b3.PALS:
            name = f"narashi_{size}_{pal}"
            tex = f"hel_weapons:item/fx/{name}"
            java[f"assets/hel_weapons/textures/item/fx/{name}.png"] = b3.png(b3.strip(d, pal))
            java[f"assets/hel_weapons/textures/item/fx/{name}.png.mcmeta"] = dumps({"animation": {"frametime": 4}})
            java[f"assets/hel_weapons/models/item/fx/{name}.json"] = dumps(
                {"textures": {"b": tex, "particle": tex}, "elements": b3.java_elements(d)})
            java[f"assets/hel_weapons/items/fx/{name}.json"] = dumps(
                {"model": {"type": "minecraft:model", "model": f"hel_weapons:item/fx/{name}"}})
            if pal == "w":
                continue   # foam white: Java's lift bubbles only (Bedrock draws its foam as particles)
            for f in range(b3.FRAMES):
                bedrock[f"textures/entity/hel_weapons/narashi/{eid}_{pal}_{f}.png"] = b3.png(b3.atlas(d, pal, f))
            bedrock[f"entity/hel_weapons/{eid}_{pal}.entity.json"] = dumps({"format_version": "1.10.0",
                "minecraft:client_entity": {"description": {
                    "identifier": f"hel_weapons:{eid}_{pal}", "materials": {"default": "entity_alphablend"},
                    "textures": {f"f{f}": f"textures/entity/hel_weapons/narashi/{eid}_{pal}_{f}" for f in range(b3.FRAMES)},
                    "geometry": {"default": geo}, "render_controllers": [rc]}}})

    from PIL import Image
    # wand water droplets: 3 little drops (4 x 4 each), crisp. vars: dx, dy, dz (aim), n
    drop = Image.new("RGBA", (12, 4), (0, 0, 0, 0))
    for k, (body, hi) in enumerate([((120, 196, 250), (236, 248, 255)), ((86, 160, 236), (200, 232, 255)),
                                    ((160, 214, 250), (255, 255, 255))]):
        for x, y in ((1, 0), (1, 1), (2, 1), (0, 2), (1, 2), (2, 2), (1, 3), (2, 3)):
            drop.putpixel((k * 4 + x, y), body + (240,))
        drop.putpixel((k * 4 + 1, 1), hi + (255,))
    bedrock["textures/particle/hel_weapons_narashi_droplet.png"] = b3.png(drop)
    bedrock["particles/hel_weapons/narashi_droplet.particle.json"] = _bb_particle(
        "droplet", "textures/particle/hel_weapons_narashi_droplet", {
            "minecraft:emitter_rate_instant": {"num_particles": "variable.n"},
            "minecraft:emitter_lifetime_once": {"active_time": 0.05},
            "minecraft:emitter_shape_point": {"direction": ["variable.dx + math.random(-0.4, 0.4)",
                                                            "variable.dy + math.random(-0.15, 0.45)",
                                                            "variable.dz + math.random(-0.4, 0.4)"]},
            "minecraft:particle_lifetime_expression": {"max_lifetime": "math.random(0.35, 0.6)"},
            "minecraft:particle_initial_speed": "math.random(2.5, 5.5)",
            "minecraft:particle_motion_dynamic": {"linear_acceleration": [0, -16, 0], "linear_drag_coefficient": 1.5},
            "minecraft:particle_appearance_billboard": {"size": [0.06, 0.06], "facing_camera_mode": "rotate_xyz",
                "uv": {"texture_width": 12, "texture_height": 4,
                       "uv": ["math.floor(variable.particle_random_1 * 2.999) * 4", 0], "uv_size": [4, 4]}}})
    # Bubble Lift wind: pale streaks spiralling up the column (crisp, 3 crumble steps). vars: n, r, spd, life
    wind = Image.new("RGBA", (6, 8), (0, 0, 0, 0))
    for st in range(3):
        for y in range(8 - st * 3):
            wind.putpixel((st * 2, y + st), ((240, 246, 255) if y % 3 else (206, 222, 240)) + (230,))
    bedrock["textures/particle/hel_weapons_narashi_wind.png"] = b3.png(wind)
    bedrock["particles/hel_weapons/narashi_wind.particle.json"] = _bb_particle(
        "wind", "textures/particle/hel_weapons_narashi_wind", {
            "minecraft:emitter_rate_instant": {"num_particles": "variable.n"},
            "minecraft:emitter_lifetime_once": {"active_time": 0.05},
            "minecraft:emitter_shape_point": {},
            "minecraft:particle_lifetime_expression": {"max_lifetime": "variable.life * math.random(0.8, 1.0)"},
            "minecraft:particle_motion_parametric": {"relative_position": [
                "math.cos(variable.particle_age * 300 + variable.particle_random_1 * 360) * variable.r * (0.6 + variable.particle_random_2 * 0.4)",
                "variable.particle_age * variable.spd",
                "math.sin(variable.particle_age * 300 + variable.particle_random_1 * 360) * variable.r * (0.6 + variable.particle_random_2 * 0.4)"]},
            "minecraft:particle_appearance_billboard": {"size": [0.05, 0.2], "facing_camera_mode": "lookat_y",
                "uv": {"texture_width": 6, "texture_height": 8,
                       "uv": ["math.min(2, math.floor(variable.particle_age / variable.particle_lifetime * 3)) * 2", 0],
                       "uv_size": [2, 8]}}})


# miriyoku round 2/3 (Kyle 2026-12-13): Veil Step = 3D zigzag void bolts crumbling (full, d1, d2, d3; 2 ticks a stage), Twin
# Rifts = a ragged diamond tear in 3 depth layers jittering through 4 frames (3 ticks a frame). Art: make_void_fx.py.
def void_fx(bedrock: dict[str, bytes], java: dict[str, bytes]):
    import make_void_fx as vf
    for form, sfx in (("n", ""), ("e", "_e")):
        # bolts (round 3: zigzag void lightning, 6 shapes; the code picks one at random)
        if "models/entity/hel_weapons/void/rift_tear.geo.json" not in bedrock:
            bedrock["models/entity/hel_weapons/void/rift_tear.geo.json"] = dumps(vf.tear_geometry("geometry.hel_weapons.rift_tear"))
            for v in range(vf.BOLT_VARIANTS):
                bedrock[f"models/entity/hel_weapons/void/void_bolt_{v}.geo.json"] = dumps(
                    vf.bolt_geometry(v, f"geometry.hel_weapons.void_bolt_{v}"))
        for st in vf.STAGES:
            im = vf.bolt_texture(form, st)
            bedrock[f"textures/entity/hel_weapons/void/bolt_{form}_{st}.png"] = vf.png(im)
            java[f"assets/hel_weapons/textures/item/fx/void_bolt_{form}_{st}.png"] = vf.png(im)
            for v in range(vf.BOLT_VARIANTS):
                name = f"void_bolt_{v}_{form}_{st}"
                tex = f"hel_weapons:item/fx/void_bolt_{form}_{st}"
                java[f"assets/hel_weapons/models/item/fx/{name}.json"] = dumps(
                    {"textures": {"s": tex, "particle": tex}, "elements": vf.bolt_java_elements(v)})
                java[f"assets/hel_weapons/items/fx/{name}.json"] = dumps(
                    {"model": {"type": "minecraft:model", "model": f"hel_weapons:item/fx/{name}"}})
        rc = f"controller.render.hel_weapons.void_bolt{sfx}"
        bedrock[f"render_controllers/hel_weapons_void_bolt{sfx}.render_controllers.json"] = dumps({
            "format_version": "1.8.0", "render_controllers": {rc: {
                "arrays": {"textures": {"Array.stages": [f"Texture.{st}" for st in vf.STAGES]}},
                "geometry": "Geometry.default", "materials": [{"*": "Material.default"}],
                "textures": ["Array.stages[math.min(3, math.floor(q.life_time * 10))]"], "ignore_lighting": True}}})   # 4 ticks a stage
        for v in range(vf.BOLT_VARIANTS):
            bedrock[f"entity/hel_weapons/void_bolt_{v}{sfx}.entity.json"] = dumps({"format_version": "1.10.0",
                "minecraft:client_entity": {"description": {
                    "identifier": f"hel_weapons:void_bolt_{v}{sfx}", "materials": {"default": "entity_alphatest"},
                    "textures": {st: f"textures/entity/hel_weapons/void/bolt_{form}_{st}" for st in vf.STAGES},
                    "geometry": {"default": f"geometry.hel_weapons.void_bolt_{v}"}, "render_controllers": [rc]}}})
        # tear
        for f in range(vf.FRAMES):
            bedrock[f"textures/entity/hel_weapons/void/tear_{form}_{f}.png"] = vf.png(vf.tear_frame(form, f))
        rc = f"controller.render.hel_weapons.rift_tear{sfx}"
        bedrock[f"render_controllers/hel_weapons_rift_tear{sfx}.render_controllers.json"] = dumps({
            "format_version": "1.8.0", "render_controllers": {rc: {
                "arrays": {"textures": {"Array.frames": [f"Texture.f{f}" for f in range(vf.FRAMES)]}},
                "geometry": "Geometry.default", "materials": [{"*": "Material.default"}],
                "textures": [f"Array.frames[math.mod(math.floor(q.life_time * 20 / 3), {vf.FRAMES})]"],
                "ignore_lighting": True}}})
        bedrock[f"entity/hel_weapons/rift_tear{sfx}.entity.json"] = dumps({"format_version": "1.10.0",
            "minecraft:client_entity": {"description": {
                "identifier": f"hel_weapons:rift_tear{sfx}", "materials": {"default": "entity_alphatest"},
                "textures": {f"f{f}": f"textures/entity/hel_weapons/void/tear_{form}_{f}" for f in range(vf.FRAMES)},
                "geometry": {"default": "geometry.hel_weapons.rift_tear"}, "render_controllers": [rc]}}})
        name = f"rift_tear_{form}"
        tex = f"hel_weapons:item/fx/{name}"
        java[f"assets/hel_weapons/textures/item/fx/{name}.png"] = vf.png(vf.tear_strip(form))
        java[f"assets/hel_weapons/textures/item/fx/{name}.png.mcmeta"] = dumps({"animation": {"frametime": 3}})
        java[f"assets/hel_weapons/models/item/fx/{name}.json"] = dumps(
            {"textures": {"t": tex, "particle": tex}, "elements": vf.tear_java_elements()})
        java[f"assets/hel_weapons/items/fx/{name}.json"] = dumps(
            {"model": {"type": "minecraft:model", "model": f"hel_weapons:item/fx/{name}"}})



# Kyle 2026-12-13 (photos): over water, the slash "kind of visually clears the water" around it. entity_alphablend
# writes depth for its whole quad, see-through pixels included, so water behind it isn't drawn. Every hard-pixel
# effect (slash, smear, Cleaving Crescent: alpha is only ever 0 or 255) draws with entity_alphatest instead, which
# throws see-through pixels away: same look, water stays. Narashi's 3D bubbles keep alphablend (their film is
# half see-through on purpose).
CUTOUT_KEEP_BLEND = ("bubble3d_", "orb3d_")


def cutout_effect_entities(bedrock: dict[str, bytes]):
    for path in [p for p in bedrock if p.startswith("entity/")]:
        d = json.loads(bedrock[path])
        desc = d["minecraft:client_entity"]["description"]
        ident = desc["identifier"].split(":")[-1]
        mats = desc.get("materials", {})
        if any(ident.startswith(k) for k in CUTOUT_KEEP_BLEND) or "entity_alphablend" not in mats.values():
            continue
        desc["materials"] = {k: ("entity_alphatest" if v == "entity_alphablend" else v) for k, v in mats.items()}
        bedrock[path] = dumps(d)


# ducky round 2 (Kyle 2026-12-14): Aura Mode's aura and electric bolts in the standard style (make_ducky_fx.py).
def ducky3d_fx(bedrock: dict[str, bytes], java: dict[str, bytes]):
    import make_ducky_fx as dfx
    import make_void_fx as vf
    bedrock["textures/entity/hel_weapons/ducky/aura.png"] = dfx.png(dfx.aura_texture())
    bedrock["models/entity/hel_weapons/ducky/aura.geo.json"] = dumps(dfx.aura_geometry("geometry.hel_weapons.ducky_aura"))
    bedrock["animations/hel_weapons_ducky_aura.animation.json"] = dumps({"format_version": "1.8.0", "animations": {
        "animation.hel_weapons.ducky_aura": dfx.aura_animation()}})
    bedrock["render_controllers/hel_weapons_ducky_aura.render_controllers.json"] = dumps({"format_version": "1.8.0",
        "render_controllers": {"controller.render.hel_weapons.ducky_aura": {
            "geometry": "Geometry.default", "materials": [{"*": "Material.default"}], "textures": ["Texture.default"],
            "ignore_lighting": True}}})
    bedrock["entity/hel_weapons/ducky_aura.entity.json"] = dumps({"format_version": "1.10.0", "minecraft:client_entity": {
        "description": {"identifier": "hel_weapons:ducky_aura", "materials": {"default": "entity_alphatest"},
                        "textures": {"default": "textures/entity/hel_weapons/ducky/aura"},
                        "geometry": {"default": "geometry.hel_weapons.ducky_aura"},
                        "animations": {"spin": "animation.hel_weapons.ducky_aura"}, "scripts": {"animate": ["spin"]},
                        "render_controllers": ["controller.render.hel_weapons.ducky_aura"]}}})
    java["assets/hel_weapons/textures/item/fx/ducky_aura.png"] = dfx.png(dfx.aura_texture())
    java["assets/hel_weapons/models/item/fx/ducky_aura.json"] = dumps(
        {"textures": {"a": "hel_weapons:item/fx/ducky_aura", "particle": "hel_weapons:item/fx/ducky_aura"},
         "elements": dfx.aura_java_elements()})
    java["assets/hel_weapons/items/fx/ducky_aura.json"] = dumps(
        {"model": {"type": "minecraft:model", "model": "hel_weapons:item/fx/ducky_aura"}})
    # bolts: the void bolt shapes (their geometry is already in the pack) with teal textures; 2 ticks a crumble stage
    rc = "controller.render.hel_weapons.ducky_bolt"
    bedrock["render_controllers/hel_weapons_ducky_bolt.render_controllers.json"] = dumps({"format_version": "1.8.0",
        "render_controllers": {rc: {
            "arrays": {"textures": {"Array.stages": [f"Texture.{st}" for st in vf.STAGES]}},
            "geometry": "Geometry.default", "materials": [{"*": "Material.default"}],
            "textures": ["Array.stages[math.min(3, math.floor(q.life_time * 10))]"], "ignore_lighting": True}}})
    for st in vf.STAGES:
        im = dfx.png(dfx.bolt_texture(st))
        bedrock[f"textures/entity/hel_weapons/ducky/bolt_{st}.png"] = im
        java[f"assets/hel_weapons/textures/item/fx/ducky_bolt_{st}.png"] = im
    for v in range(vf.BOLT_VARIANTS):
        bedrock[f"entity/hel_weapons/ducky_bolt_{v}.entity.json"] = dumps({"format_version": "1.10.0",
            "minecraft:client_entity": {"description": {
                "identifier": f"hel_weapons:ducky_bolt_{v}", "materials": {"default": "entity_alphatest"},
                "textures": {st: f"textures/entity/hel_weapons/ducky/bolt_{st}" for st in vf.STAGES},
                "geometry": {"default": f"geometry.hel_weapons.void_bolt_{v}"}, "render_controllers": [rc]}}})
        for st in vf.STAGES:
            name = f"ducky_bolt_{v}_{st}"
            tex = f"hel_weapons:item/fx/ducky_bolt_{st}"
            java[f"assets/hel_weapons/models/item/fx/{name}.json"] = dumps(
                {"textures": {"s": tex, "particle": tex}, "elements": vf.bolt_java_elements(v)})
            java[f"assets/hel_weapons/items/fx/{name}.json"] = dumps(
                {"model": {"type": "minecraft:model", "model": f"hel_weapons:item/fx/{name}"}})


# ducky's Electric Angel's Blessing (pack 1.0.27, Claude Duet 2026-12-11). PLACEHOLDER leek art (make_leek_fx.py) until a
# real model exists: a 16 x 16 icon on Bedrock and Java (Leek Mode / Aura Mode), the Note Bullet sprite (Bedrock
# particle hel_weapons:note, moving like the bubbles, size = variable.size), the All Might Chop shockwave ring
# (hel_weapons:chop_ring, teal pixels racing outward on the ground, variable.r) and, Java only, the Glowing Elytra
# equipment asset (wings texture swapped while Aura Mode is on).
DUCKY_FORMS = ("leek", "aura")


def ducky_fx(bedrock: dict[str, bytes], java: dict[str, bytes]):
    import make_leek_fx as art
    it = json.loads(bedrock["textures/item_texture.json"])
    for form in DUCKY_FORMS:
        icon = art.png(art.leek(form == "aura"))
        bedrock[f"textures/items/hel_weapons/ducky/{form}.png"] = icon
        it["texture_data"][f"hel_weapons.ducky_{form}"] = {"textures": f"textures/items/hel_weapons/ducky/{form}"}
        java[f"assets/hel_weapons/textures/item/ducky/{form}.png"] = icon
        java[f"assets/hel_weapons/models/item/ducky/{form}.json"] = dumps(
            {"parent": "minecraft:item/handheld", "textures": {"layer0": f"hel_weapons:item/ducky/{form}"}})
        java[f"assets/hel_weapons/items/ducky_{form}.json"] = dumps(
            {"model": {"type": "minecraft:model", "model": f"hel_weapons:item/ducky/{form}"}})
    bedrock["textures/item_texture.json"] = dumps(it)
    bedrock["textures/particle/hel_weapons_note.png"] = art.png(art.note())
    bedrock["particles/hel_weapons/note.particle.json"] = _bb_particle("note", "textures/particle/hel_weapons_note", {
        "minecraft:emitter_rate_instant": {"num_particles": 1},
        "minecraft:emitter_lifetime_once": {"active_time": 0.05},
        "minecraft:emitter_shape_point": {"direction": ["variable.dx", "variable.dy", "variable.dz"]},
        "minecraft:particle_initial_speed": "variable.spd",
        "minecraft:particle_motion_dynamic": {},
        "minecraft:particle_lifetime_expression": {"max_lifetime": "math.max(0.075, variable.life)"},
        "minecraft:particle_appearance_billboard": {"size": ["variable.size", "variable.size"], "facing_camera_mode": "rotate_xyz",
            "uv": {"texture_width": 8, "texture_height": 8, "uv": [0, 0], "uv_size": [8, 8]}}})
    step = "math.floor(v.particle_age/v.particle_lifetime*3)/3"
    bedrock["particles/hel_weapons/chop_ring.particle.json"] = _bb_particle("chop_ring", "textures/particle/hel_weapons_pix", {
        "minecraft:emitter_rate_instant": {"num_particles": "math.clamp(variable.r * 10, 36, 96)"},
        "minecraft:emitter_lifetime_once": {"active_time": 0.05},
        "minecraft:emitter_shape_disc": {"radius": 0.4, "plane_normal": [0, 1, 0], "surface_only": True, "direction": "outwards"},
        "minecraft:particle_lifetime_expression": {"max_lifetime": 0.35},
        "minecraft:particle_initial_speed": "variable.r / 0.35",
        "minecraft:particle_motion_dynamic": {},
        "minecraft:particle_appearance_billboard": {"size": [f"(0.1+variable.r*0.016)*(1-{step}*0.5)", f"(0.1+variable.r*0.016)*(1-{step}*0.5)"], "facing_camera_mode": "rotate_xyz",
            "uv": {"texture_width": 4, "texture_height": 4, "uv": [0, 0], "uv_size": [4, 4]}},
        "minecraft:particle_appearance_tinting": {"color": {"interpolant": step, "gradient": {
            "0.0": [0.98, 1, 1, 1], "0.34": [0.53, 0.93, 0.89, 1], "0.67": [0.22, 0.77, 0.73, 1], "1.0": [0.07, 0.47, 0.47, 1]}}}})
    # round 2 (Kyle 2026-12-14: the Aura Mode leek "looks bland, just a white border"): an animated Aura leek on Java
    # (electric pixels crawl round it, sparkles, glowing leaves); Bedrock's icon is its first frame
    import make_ducky_fx as dfx
    frames = dfx.aura_leek_frames()
    bedrock["textures/items/hel_weapons/ducky/aura.png"] = art.png(frames[0])
    java["assets/hel_weapons/textures/item/ducky/aura.png"] = art.png(dfx.aura_leek_strip())
    java["assets/hel_weapons/textures/item/ducky/aura.png.mcmeta"] = dumps({"animation": {"frametime": 2}})
    java["assets/hel_weapons/textures/entity/equipment/wings/glowing_elytra.png"] = art.png(art.wings())
    java["assets/hel_weapons/equipment/glowing_elytra.json"] = dumps({"layers": {"wings": [{"texture": "hel_weapons:glowing_elytra"}]}})


def ducky_mapping():
    # base item: amethyst shard (Kyle 2026-12-13: on a stick, Litematica's tool overlay took every click)
    return {"format_version": 2, "items": {"minecraft:amethyst_shard": [
        {"type": "definition", "model": f"hel_weapons:ducky_{f}", "bedrock_identifier": f"hel_weapons:ducky_{f}",
         "display_name": "Electric Angel's Blessing",
         "bedrock_options": {"icon": f"hel_weapons.ducky_{f}", "display_handheld": True, "allow_offhand": False},
         "components": {"minecraft:consumable": {"consume_seconds": 3600, "animation": "none"},
                        "minecraft:use_effects": {"speed_multiplier": 1.0}, "minecraft:max_stack_size": 1}}
        for f in ("leek", "aura", "leek_v2", "aura_v2")]}}   # the first two: leeks that lie in a chest since before 1.0.61


# Kyle's Hadal Knell (pack 1.0.28, Claude Duet 2026-12-12). PLACEHOLDER anchor art (make_anchor_fx.py) until a real model
# exists. Bedrock: the anchor drawn as a sprite re-sent each tick (hel_weapons:anchor, variable.size), the chain as one
# textured quad per segment laid along it (hel_weapons:anchor_chain, like the hook chain: variable.dx/dy/dz + len),
# Kraken's Maw's inward swirl (maw_swirl, variable.r) and Breakwater's wall of rising sea pixels (breakwater, variable.r).
# Bedrock attachables: first person means this viewer is in first person AND the item is their own (c.is_first_person is
# true for every player's item while the viewer is in first person; Kyle 2026-12-18)
FP = "(c.is_first_person && c.owning_entity->q.is_local_player)"


def hadal3d_fx(bedrock: dict[str, bytes], java: dict[str, bytes]):
    """The rusted 3D anchor (make_anchor3d.py): Java item models (held on edge and dragged, heaved overhead while he holds
    right click, a chain loop in his hand while it is out), Java display models for the thrown anchor and its chain,
    Bedrock attachables (what others see in his hand) and entities for the thrown anchor."""
    import make_anchor3d as a3

    def jmodel(path: str, body: dict):
        java[f"assets/hel_weapons/models/item/{path}.json"] = dumps(body)

    def jitem(path: str, model: dict):
        java[f"assets/hel_weapons/items/{path}.json"] = dumps({"model": model})

    ref = lambda m: {"type": "minecraft:model", "model": f"hel_weapons:item/{m}"}
    for shape in ("anchor", "chain", "grip", "ring"):   # not every shape other scripts register in a3.SHAPES
        java[f"assets/hel_weapons/textures/item/hadal/{shape}3d.png"] = a3.png(a3.texture(shape))
        tex = f"hel_weapons:item/hadal/{shape}3d"
        body = {"textures": {"a": tex, "particle": tex}, "elements": a3.java_elements(shape)}
        if shape in a3.DISPLAY:
            body["display"] = a3.display(shape)
        jmodel(f"hadal/{shape}3d", body)
        jitem(f"fx/hadal_{shape}", ref(f"hadal/{shape}3d"))
    jmodel("hadal/heave", {"parent": "hel_weapons:item/hadal/anchor3d", "display": a3.display("heave")})
    for shape in ("anchor", "grip"):
        java[f"assets/hel_weapons/textures/item/hadal/{shape}_icon.png"] = a3.png(a3.icon(shape))
        jmodel(f"hadal/{shape}_icon", {"parent": "minecraft:item/generated", "textures": {"layer0": f"hel_weapons:item/hadal/{shape}_icon"}})
    flat = lambda icon, held: {"type": "minecraft:select", "property": "minecraft:display_context",
                               "cases": [{"when": ["gui", "on_shelf"], "model": ref(icon)}], "fallback": held}
    jitem("hadal_knell", flat("hadal/anchor_icon", {"type": "minecraft:condition", "property": "minecraft:using_item",
                                                     "on_true": ref("hadal/heave"), "on_false": ref("hadal/anchor3d")}))
    jitem("hadal_chain", flat("hadal/grip_icon", ref("hadal/grip3d")))

    # Bedrock: in his hand. Arm frame: +y up the arm, -z forward; x rotation 90 lays the ring forward, crown behind.
    poses = {"hadal_knell": ("anchor", {"grip": 14, "out": 2.5}, 113, a3.HOLD_SCALE), "hadal_chain": ("grip", {"grip": 1, "out": 0}, 20, 0.75)}
    for item, (shape, hand, tilt, scale) in poses.items():
        geo, anim = f"geometry.hel_weapons.{item}_held", f"animation.hel_weapons.{item}"
        bedrock[f"textures/entity/hel_weapons/hadal/{shape}.png"] = a3.png(a3.texture(shape))
        # format 1.16.0, or Bedrock ignores the hand binding and draws it at his head (Kyle 2026-12-19). First person: a
        # second copy on the body at miriyoku's scythe's spot, like the Sunset Bubbler's, turned round: crown up front
        g = a3.bedrock_geometry(shape, geo, hand=hand)
        g["format_version"] = "1.16.0"
        G, spot, k = g["minecraft:geometry"][0], [16.3844, 13.5879, 15.8289], 0.45 if shape == "anchor" else 0.6
        G["bones"] += [{"name": "fp", "pivot": [0, 24, 0], "binding": "'body'"},
                       {"name": "fp_model", "parent": "fp", "pivot": spot,
                        "rotation": [180.0, -60.3783, 170.0] if shape == "anchor" else [0.0, 60.3783, -10.0],
                        "cubes": [{"origin": [round(spot[i] + (c["origin"][i] - (24 if i == 1 else 0)) * k, 4) for i in range(3)],
                                   "size": [round(q * k, 4) for q in c["size"]], "uv": c["uv"]} for c in G["bones"][1]["cubes"]]}]
        bedrock[f"models/entity/hel_weapons/hadal/{item}_held.geo.json"] = dumps(g)
        bedrock[f"animations/hel_weapons_{item}.animation.json"] = dumps({"format_version": "1.8.0", "animations": {
            f"{anim}.third": {"loop": True, "bones": {"hand": {"rotation": [tilt, 0, 0], "scale": scale}, "fp": {"scale": 0}}},
            f"{anim}.first": {"loop": True, "bones": {"hand": {"scale": 0}, "fp": {"position": [4, 0, 6]}}}}})
        bedrock[f"attachables/hel_weapons/hadal/{item}.json"] = dumps({"format_version": "1.10.0", "minecraft:attachable": {
            "description": {"identifier": f"hel_weapons:{item}",
                            "materials": {"default": "entity_alphatest", "enchanted": "entity_alphatest_glint"},
                            "textures": {"default": f"textures/entity/hel_weapons/hadal/{shape}", "enchanted": "textures/misc/enchanted_item_glint"},
                            "geometry": {"default": geo}, "animations": {"third": f"{anim}.third", "first": f"{anim}.first"},
                            "scripts": {"animate": [{"third": f"!{FP}"}, {"first": FP}]},
                            "render_controllers": ["controller.render.item_default"]}}})

    # Bedrock: the thrown anchor. An entity only turns by yaw, so each 30 degrees of pitch is its own entity:
    # anchor3d_p0 = crown straight down ... p3 = level ... p6 = straight up; lie = flat on the ground
    bedrock["models/entity/hel_weapons/hadal/anchor3d.geo.json"] = dumps(a3.bedrock_geometry("anchor", "geometry.hel_weapons.anchor3d"))
    bedrock["render_controllers/hel_weapons_solid.render_controllers.json"] = dumps({"format_version": "1.8.0",
        "render_controllers": {"controller.render.hel_weapons.solid": {
            "geometry": "Geometry.default", "materials": [{"*": "Material.default"}], "textures": ["Texture.default"]}}})
    tilts = {**{f"p{i}": [-30 * i, 0, 0] for i in range(7)}, "lie": [-90, 0, 0]}
    bedrock["animations/hel_weapons_anchor3d.animation.json"] = dumps({"format_version": "1.8.0", "animations": {
        f"animation.hel_weapons.anchor3d.{k}": {"loop": True, "bones": {"anchor": {"rotation": r}}} for k, r in tilts.items()}})
    for k in tilts:
        bedrock[f"entity/hel_weapons/anchor3d_{k}.entity.json"] = dumps({"format_version": "1.10.0", "minecraft:client_entity": {
            "description": {"identifier": f"hel_weapons:anchor3d_{k}", "materials": {"default": "entity_alphatest"},
                            "textures": {"default": "textures/entity/hel_weapons/hadal/anchor"},
                            "geometry": {"default": "geometry.hel_weapons.anchor3d"},
                            "animations": {"pose": f"animation.hel_weapons.anchor3d.{k}"}, "scripts": {"animate": ["pose"]},
                            "render_controllers": ["controller.render.hel_weapons.solid"]}}})

    def entity(name: str, geo: str, texture, anims: dict, controller: str = "solid"):
        bedrock[f"animations/hel_weapons_{name}.animation.json"] = dumps({"format_version": "1.8.0", "animations": {
            f"animation.hel_weapons.{name}": {"loop": True, "bones": anims}}})
        bedrock[f"entity/hel_weapons/{name}.entity.json"] = dumps({"format_version": "1.10.0", "minecraft:client_entity": {
            "description": {"identifier": f"hel_weapons:{name}", "materials": {"default": "entity_alphatest"},
                            "textures": texture if isinstance(texture, dict) else {"default": texture},
                            "geometry": {"default": geo}, "animations": {"move": f"animation.hel_weapons.{name}"},
                            "scripts": {"animate": ["move"]}, "render_controllers": [f"controller.render.hel_weapons.{controller}"]}}})

    # the chain on Bedrock: 2 blocks of 3D links a piece, one entity per 15 degrees (chain3d_0 level .. chain3d_6 upright;
    # a chain looks the same both ways round, so yaw does the rest); chain3d_ring = the loop round a caught mob
    geo = a3.bedrock_geometry("chain", "geometry.hel_weapons.chain3d", bone="chain")
    bone = geo["minecraft:geometry"][0]["bones"][0]
    bone["cubes"] = [{**c, "origin": [c["origin"][0], c["origin"][1] + dy, c["origin"][2]]} for dy in (-8, 8) for c in bone["cubes"]]
    bedrock["models/entity/hel_weapons/hadal/chain3d.geo.json"] = dumps(geo)
    bedrock["models/entity/hel_weapons/hadal/chain3d_ring.geo.json"] = dumps(a3.bedrock_geometry("ring", "geometry.hel_weapons.chain3d_ring", bone="chain"))
    for shape in ("chain", "ring"):
        bedrock[f"textures/entity/hel_weapons/hadal/{shape}.png"] = a3.png(a3.texture(shape))
    for i in range(7):
        entity(f"chain3d_{i}", "geometry.hel_weapons.chain3d", "textures/entity/hel_weapons/hadal/chain",
               {"chain": {"rotation": [90 - 15 * i, 0, 0]}})
    entity("chain3d_ring", "geometry.hel_weapons.chain3d_ring", "textures/entity/hel_weapons/hadal/ring", {"chain": {"rotation": [0, 0, 4]}})

    # Breakwater's dome and what swims in its wall (make_dome3d.py)
    import make_dome3d as d3
    t = "hel_weapons:item/hadal/breakwater"
    java["assets/hel_weapons/textures/item/hadal/breakwater.png"] = a3.png(d3.java_texture())
    java["assets/hel_weapons/textures/item/hadal/breakwater.png.mcmeta"] = dumps({"animation": {"frametime": 4}})
    jmodel("hadal/breakwater", {"textures": {"a": t, "particle": t}, "elements": d3.java_elements()})
    jitem("fx/breakwater", ref("hadal/breakwater"))
    t = "hel_weapons:item/hadal/leviathan"
    java["assets/hel_weapons/textures/item/hadal/leviathan.png"] = a3.png(a3.texture("leviathan"))
    jmodel("hadal/leviathan", {"textures": {"a": t, "particle": t}, "elements": d3.leviathan_java()})
    jitem("fx/leviathan", ref("hadal/leviathan"))
    frames = {}
    for k in range(d3.FRAMES):
        frames[f"f{k}"] = f"textures/entity/hel_weapons/hadal/breakwater_{k}"
        bedrock[frames[f"f{k}"] + ".png"] = a3.png(d3.frame(k))
    bedrock["textures/entity/hel_weapons/hadal/leviathan.png"] = a3.png(a3.texture("leviathan"))
    bedrock["models/entity/hel_weapons/hadal/breakwater3d.geo.json"] = dumps(d3.bedrock_geometry("geometry.hel_weapons.breakwater3d"))
    bedrock["models/entity/hel_weapons/hadal/leviathan3d.geo.json"] = dumps(d3.leviathan_bedrock("geometry.hel_weapons.leviathan3d"))
    bedrock["render_controllers/hel_weapons_breakwater.render_controllers.json"] = dumps({"format_version": "1.8.0",
        "render_controllers": {"controller.render.hel_weapons.breakwater": {
            "arrays": {"textures": {"Array.frames": [f"Texture.f{k}" for k in range(d3.FRAMES)]}},
            "geometry": "Geometry.default", "materials": [{"*": "Material.default"}],
            "textures": [f"Array.frames[math.mod(math.floor(q.life_time * 5), {d3.FRAMES})]"]}}})
    # twice the model (a carrier's own scale stops at 8); it rises out of the ground in half a second
    up = "math.sin(90 * math.clamp(q.life_time / 0.5, 0, 1))"
    entity("breakwater3d", "geometry.hel_weapons.breakwater3d", frames, {"dome": {"scale": [f"2 * {up}", f"0.1 + 1.9 * {up}", f"2 * {up}"]}}, "breakwater")
    entity("leviathan3d", "geometry.hel_weapons.leviathan3d", "textures/entity/hel_weapons/hadal/leviathan",
           {"body": {"rotation": [0, "q.life_time * 40", 0], "position": [0, "3 + 1.5 * math.sin(q.life_time * 70)", 0], "scale": f"2 * {up}"}})


def leek_giant_fx(bedrock: dict[str, bytes]):
    """ducky's All Might Chop for Bedrock viewers (Java sees the item display HEL-Weapons drives, the same timing:
    engine/ChopSwing). leek_rise grows upright over the stance; leek_slam rears back, hangs, crashes down forward, bounces."""
    import make_leek_fx as art
    import make_ducky_fx as dfx
    im = dfx.aura_leek_frames()[0]
    bedrock["textures/entity/hel_weapons/ducky/leek.png"] = art.png(im)
    # the sprite's diagonal turned upright (-45: +45 lay flat on Kyle's tablet, 2026-12-15), bulb end at the entity's origin, 1.5 px thick
    half = 16 * math.sqrt(2) / 2
    uv = {"uv": [0, 0], "uv_size": [16, 16]}
    bedrock["models/entity/hel_weapons/ducky/leek.geo.json"] = dumps({"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry.hel_weapons.ducky_leek", "texture_width": 16, "texture_height": 16,
                        "visible_bounds_width": 20, "visible_bounds_height": 20, "visible_bounds_offset": [0, 4, 0]},
        "bones": [{"name": "leek", "pivot": [0, 0, 0]},
                  {"name": "blade", "parent": "leek", "pivot": [0, half - 2, 0],
                   "rotation": [0, 0, -45], "cubes": [
                      {"origin": [-8, half - 10, z], "size": [16, 16, 0], "uv": {"north": uv, "south": {"uv": [16, 0], "uv_size": [-16, 16]}}}
                      for z in (-0.75, -0.25, 0.25, 0.75)]}]}]})
    t = "q.life_time * 20"
    back, hold, down, rest = CHOP_SWING
    k = lambda a, b: f"math.clamp(({t} - {a}) / {b - a}, 0, 1)"
    ang = (f"{-CHOP_BACK} * math.sin(90 * {k(0, back)}) + {CHOP_BACK + CHOP_DOWN} * math.pow({k(back + hold, back + hold + down)}, 3)"
           f" - 9 * math.sin(180 * {k(back + hold + down, back + hold + down + 6)})")
    anims = {"rise": {"leek": {"scale": f"2 + 4 * math.min(1, q.life_time / 3.9)"}},
             # Bedrock: positive x rotation tips the top forward (+y -> -z)
             "slam": {"leek": {"rotation": [ang, 0, 0], "scale": f"1 - {k(back + hold + down + rest, back + hold + down + rest + 5)}"}}}
    bedrock["animations/hel_weapons_ducky_leek.animation.json"] = dumps({"format_version": "1.8.0", "animations": {
        f"animation.hel_weapons.leek_{n}": {"loop": True, "bones": b} for n, b in anims.items()}})
    for n in anims:
        bedrock[f"entity/hel_weapons/leek_{n}.entity.json"] = dumps({"format_version": "1.10.0", "minecraft:client_entity": {
            "description": {"identifier": f"hel_weapons:leek_{n}", "materials": {"default": "entity_alphatest"},
                            "textures": {"default": "textures/entity/hel_weapons/ducky/leek"},
                            "geometry": {"default": "geometry.hel_weapons.ducky_leek"},
                            "animations": {"move": f"animation.hel_weapons.leek_{n}"}, "scripts": {"animate": ["move"]},
                            "render_controllers": ["controller.render.hel_weapons.solid"]}}})


# Must match engine/ChopSwing.java: ticks to rear back, hang, crash down, rest; degrees back and down.
CHOP_SWING = (10, 4, 5, 12)
CHOP_BACK, CHOP_DOWN = 42, 88


def hadal_fx(bedrock: dict[str, bytes], java: dict[str, bytes]):
    import make_anchor_fx as art
    import make_anchor3d as a3
    icon = art.png(a3.icon())
    it = json.loads(bedrock["textures/item_texture.json"])
    for item, shape in (("hadal_knell", "anchor"), ("hadal_chain", "grip")):
        bedrock[f"textures/items/hel_weapons/hadal/{shape}.png"] = art.png(a3.icon(shape))
        it["texture_data"][f"hel_weapons.{item}"] = {"textures": f"textures/items/hel_weapons/hadal/{shape}"}
    bedrock["textures/item_texture.json"] = dumps(it)
    hadal3d_fx(bedrock, java)
    bedrock["textures/particle/hel_weapons_anchor.png"] = icon
    bedrock["particles/hel_weapons/anchor.particle.json"] = _bb_particle("anchor", "textures/particle/hel_weapons_anchor", {
        "minecraft:emitter_rate_instant": {"num_particles": 1},
        "minecraft:emitter_lifetime_once": {"active_time": 0.05},
        "minecraft:emitter_shape_point": {"direction": ["variable.dx", "variable.dy", "variable.dz"]},
        "minecraft:particle_initial_speed": "variable.spd",
        "minecraft:particle_motion_dynamic": {},
        "minecraft:particle_lifetime_expression": {"max_lifetime": 0.075},
        "minecraft:particle_appearance_billboard": {"size": ["variable.size", "variable.size"], "facing_camera_mode": "rotate_xyz",
            "uv": {"texture_width": 32, "texture_height": 32, "uv": [0, 0], "uv_size": [32, 32]}}})
    bedrock["textures/particle/hel_weapons_anchor_chain.png"] = art.png(art.chain(rusted=True))
    bedrock["particles/hel_weapons/anchor_chain.particle.json"] = _bb_particle("anchor_chain", "textures/particle/hel_weapons_anchor_chain", {
        "minecraft:emitter_rate_instant": {"num_particles": 1},
        "minecraft:emitter_lifetime_once": {"active_time": 0.05},
        "minecraft:emitter_shape_point": {
            "offset": ["variable.dx*variable.len*0.5", "variable.dy*variable.len*0.5", "variable.dz*variable.len*0.5"],
            "direction": ["variable.dx", "variable.dy", "variable.dz"]},
        "minecraft:particle_lifetime_expression": {"max_lifetime": 0.12},
        "minecraft:particle_initial_speed": 0.0,
        "minecraft:particle_motion_dynamic": {},
        "minecraft:particle_appearance_billboard": {"size": [0.14, "variable.len*0.5"], "facing_camera_mode": "lookat_direction",
            "direction": {"mode": "custom", "custom_direction": ["variable.dx", "variable.dy", "variable.dz"]},
            "uv": {"texture_width": 8, "texture_height": 32, "uv": [0, 0], "uv_size": [8, "math.min(32, variable.len*16)"]}}})
    step = "math.floor(v.particle_age/v.particle_lifetime*3)/3"
    abyss = {"0.0": [0.84, 0.94, 0.93, 1], "0.34": [0.27, 0.59, 0.86, 1], "0.67": [0.09, 0.27, 0.55, 1], "1.0": [0.04, 0.05, 0.1, 1]}
    for pid, comps in {
        "maw_swirl": {"minecraft:emitter_rate_instant": {"num_particles": 14},
                      "minecraft:emitter_shape_disc": {"radius": "variable.r", "plane_normal": [0, 1, 0], "surface_only": True, "direction": "inwards"},
                      "minecraft:particle_lifetime_expression": {"max_lifetime": 0.6},
                      "minecraft:particle_initial_speed": "variable.r * 1.4",
                      "minecraft:particle_motion_dynamic": {"linear_drag_coefficient": 1.5, "linear_acceleration": [0, 1.5, 0]}},
        "breakwater": {"minecraft:emitter_rate_instant": {"num_particles": 18},
                       "minecraft:emitter_shape_sphere": {"radius": "variable.r", "surface_only": True, "direction": [0, 1, 0]},
                       "minecraft:particle_lifetime_expression": {"max_lifetime": 0.5},
                       "minecraft:particle_initial_speed": 0.6,
                       "minecraft:particle_motion_dynamic": {}},
    }.items():
        bedrock[f"particles/hel_weapons/{pid}.particle.json"] = _bb_particle(pid, "textures/particle/hel_weapons_pix", {
            "minecraft:emitter_lifetime_once": {"active_time": 0.05}, **comps,
            "minecraft:particle_appearance_billboard": {"size": [f"0.11*(1-{step}*0.5)", f"0.11*(1-{step}*0.5)"], "facing_camera_mode": "rotate_xyz",
                "uv": {"texture_width": 4, "texture_height": 4, "uv": [0, 0], "uv_size": [4, 4]}},
            "minecraft:particle_appearance_tinting": {"color": {"interpolant": step, "gradient": abyss}}})


HADAL_FILL = 8   # must match HadalCharge.FILL


def hadal_charge_font(java: dict[str, bytes]):
    """Kyle 2026-12-16: the charge marks above the hotbar, chain chain anchor, see-through until they fill from the left.
    Font hel_weapons:hadal: U+E100 + n = chain, U+E120 + n = anchor, n = 0..8 filled eighths, 9 = all full (bright)."""
    import make_anchor3d as a3
    from PIL import Image
    chain = ["................", "................", "................", "................",
             "..HHHHH...HHHHH.", ".HMMMMMHHHMMMMMH", "HMD...DMMMD...DM", "MM....DMMMMMMMMM",
             "MM....DDDDDDDDDD", "DMD...DMDDD...DM", ".DMMMMMD.DMMMMMD", "..DDDDD...DDDDD.",
             "................", "................", "................", "................"]
    tone = {"H": a3.CHAIN[3], "M": a3.CHAIN[2], "D": a3.CHAIN[1]}
    c = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(chain):
        for x, ch in enumerate(row):
            if ch in tone:
                c.putpixel((x, y), tone[ch] + (255,))
    import make_anchor_fx as art
    anchor = art.anchor()                                # drawn by hand at this size; rusted from the arms down
    rust = {art.IRON: a3.RUST[2], art.IRON_HI: a3.RUST[4], art.IRON_DK: a3.RUST[1]}
    for x in range(16):
        for y in range(9, 16):
            q = anchor.getpixel((x, y))
            if q[3] and q[:3] in rust:
                anchor.putpixel((x, y), rust[q[:3]] + (255,))
    icons = [c, anchor]
    sheet = Image.new("RGBA", (16 * (HADAL_FILL + 2), 32), (0, 0, 0, 0))
    for r, im in enumerate(icons):
        for n in range(HADAL_FILL + 2):
            for x in range(16):
                for y in range(16):
                    q = im.getpixel((x, y))
                    if q[3] < 128:
                        continue
                    if n == HADAL_FILL + 1:
                        q = tuple(min(255, int(v * 1.25 + 40)) for v in q[:3]) + (255,)
                    elif x >= 16 * n / HADAL_FILL:
                        q = q[:3] + (80,)
                    else:
                        q = tuple(min(255, int(v * 1.1 + 12)) for v in q[:3]) + (255,)
                    sheet.putpixel((n * 16 + x, r * 16 + y), q)
    java["assets/hel_weapons/textures/font/hadal_charge.png"] = a3.png(sheet)
    row = lambda first: "".join(chr(first + n) for n in range(HADAL_FILL + 2))
    java["assets/hel_weapons/font/hadal.json"] = json.dumps({"providers": [{"type": "bitmap", "file": "hel_weapons:font/hadal_charge.png",
        "height": 16, "ascent": 13, "chars": [row(0xE100), row(0xE120)]}]}).encode()


def hadal_mapping():
    # base item: prismarine shard (not a stick: Litematica's tool item); hadal_chain = the chain in his hand, anchor out
    return {"format_version": 2, "items": {"minecraft:prismarine_shard": [
        {"type": "definition", "model": f"hel_weapons:{m}", "bedrock_identifier": f"hel_weapons:{m}",
         "display_name": "Hadal Knell",
         "bedrock_options": {"icon": f"hel_weapons.{m}", "display_handheld": True, "allow_offhand": False},
         "components": {"minecraft:consumable": {"consume_seconds": 3600, "animation": "none"},
                        "minecraft:use_effects": {"speed_multiplier": 1.0}, "minecraft:max_stack_size": 1}}
        for m in ("hadal_knell", "hadal_chain")]}}


# KyutiCorgi's wind healing staff, Kit 1 "Steady Breeze" (pack 1.0.34, Claude Code 2026-12-14). PLACEHOLDER art
# (make_wind_fx.py) until the real pinwheel-staff model exists: a 16 x 16 pinwheel icon on Bedrock (the vanilla breeze
# rod on Java). Bedrock: hel_weapons:wind_bolt (a spinning blade shard moving like the bubbles: variable.dx/dy/dz, spd,
# size, frame, life; gusts re-send it each tick, Breeze streaks send it once with a longer life), wind_ring (Clearing Wind: pixels racing out to variable.r), kite (Sunset Kite sprite, variable.frame);
# 3D custom entities on a HEL-WeaponsExt carrier: wind_cubes (big 3D wind cubes on three tilted, counter-turning rings
# that widen upward: the Eye's tornado at scale = its radius, Whirl at ~1) and pinwheel (Pinwheel Post: a pole 1 block
# tall at scale 1 with four spinning blades). Java: the same cubes / pinwheel / kite as item_display models.
KYUTI_HOLD_SECONDS = 3600
# (ring radius px, height px, cubes, tilt) per tier: a funnel, a few big cubes (phone budget)
KYUTI_TORNADO = [(10, 1, 3, 10), (13, 9, 3, -14), (16, 17, 3, 18)]


def kyuti_fx(bedrock: dict[str, bytes], java: dict[str, bytes]):
    import make_wind_fx as art
    import math
    icon = art.png(art.icon())
    it = json.loads(bedrock["textures/item_texture.json"])
    bedrock["textures/items/hel_weapons/kyuti/staff.png"] = icon
    it["texture_data"]["hel_weapons.kyuti_staff"] = {"textures": "textures/items/hel_weapons/kyuti/staff"}
    bedrock["textures/item_texture.json"] = dumps(it)
    java["assets/hel_weapons/items/kyuti_staff.json"] = dumps(
        {"model": {"type": "minecraft:model", "model": "minecraft:item/breeze_rod"}})
    # --- particles
    bedrock["textures/particle/hel_weapons_wind_bolt.png"] = art.png(art.bolt_sheet())
    bedrock["particles/hel_weapons/wind_bolt.particle.json"] = _bb_particle("wind_bolt", "textures/particle/hel_weapons_wind_bolt", {
        "minecraft:emitter_rate_instant": {"num_particles": 1},
        "minecraft:emitter_lifetime_once": {"active_time": 0.05},
        "minecraft:emitter_shape_point": {"direction": ["variable.dx", "variable.dy", "variable.dz"]},
        "minecraft:particle_initial_speed": "variable.spd",
        "minecraft:particle_motion_dynamic": {},
        "minecraft:particle_lifetime_expression": {"max_lifetime": "math.max(0.075, variable.life)"},
        "minecraft:particle_appearance_billboard": {"size": ["variable.size", "variable.size"], "facing_camera_mode": "rotate_xyz",
            "uv": {"texture_width": 32, "texture_height": 8,
                   "uv": ["math.mod(math.floor(variable.frame), 4) * 8", 0], "uv_size": [8, 8]}}})
    step = "math.floor(v.particle_age/v.particle_lifetime*3)/3"
    wind = {"0.0": [0.94, 1, 0.99, 1], "0.34": [0.43, 0.84, 0.81, 1], "0.67": [0.59, 0.93, 0.75, 1], "1.0": [0.24, 0.34, 0.48, 1]}
    bedrock["particles/hel_weapons/wind_ring.particle.json"] = _bb_particle("wind_ring", "textures/particle/hel_weapons_pix", {
        "minecraft:emitter_rate_instant": {"num_particles": 32},
        "minecraft:emitter_lifetime_once": {"active_time": 0.05},
        "minecraft:emitter_shape_disc": {"radius": 0.5, "plane_normal": [0, 1, 0], "surface_only": True, "direction": "outwards"},
        "minecraft:particle_lifetime_expression": {"max_lifetime": 0.35},
        "minecraft:particle_initial_speed": "variable.r / 0.35",
        "minecraft:particle_motion_dynamic": {},
        "minecraft:particle_appearance_billboard": {"size": [f"0.17*(1-{step}*0.5)", f"0.17*(1-{step}*0.5)"], "facing_camera_mode": "rotate_xyz",
            "uv": {"texture_width": 4, "texture_height": 4, "uv": [0, 0], "uv_size": [4, 4]}},
        "minecraft:particle_appearance_tinting": {"color": {"interpolant": step, "gradient": wind}}})
    bedrock["textures/particle/hel_weapons_kite.png"] = art.png(art.kite_sheet())
    bedrock["particles/hel_weapons/kite.particle.json"] = _bb_particle("kite", "textures/particle/hel_weapons_kite", {
        "minecraft:emitter_rate_instant": {"num_particles": 1},
        "minecraft:emitter_lifetime_once": {"active_time": 0.05},
        "minecraft:emitter_shape_point": {},
        "minecraft:particle_lifetime_expression": {"max_lifetime": 0.15},
        "minecraft:particle_appearance_billboard": {"size": [0.45, 0.45], "facing_camera_mode": "rotate_y",
            "uv": {"texture_width": 32, "texture_height": 16,
                   "uv": ["math.mod(math.floor(variable.frame), 2) * 16", 0], "uv_size": [16, 16]}}})
    # --- 3D entities (carrier route, like Narashi's gold dust)
    faces = {"north": 1, "south": 2, "east": 1, "west": 2, "up": 0, "down": 3}
    bedrock["textures/entity/hel_weapons/kyuti/wind_cube.png"] = art.png(art.cube_swatches())
    bones = [{"name": "root", "pivot": [0, 0, 0]}]
    spin = {}
    k = 0
    for t, (r, y, n, tilt) in enumerate(KYUTI_TORNADO):
        ring = f"ring_{t}"
        bones.append({"name": ring, "parent": "root", "pivot": [0, y, 0], "rotation": [tilt, 0, 0]})
        spin[ring] = {"rotation": [0, f"q.life_time * {150 + t * 40} * {1 if t % 2 == 0 else -1}", 0]}
        for i in range(n):
            a = math.radians(i * 360 / n + t * 40)
            cx, cz, h = round(r * math.cos(a), 3), round(r * math.sin(a), 3), 2
            bones.append({"name": f"c{k}", "parent": ring, "pivot": [cx, y, cz],
                          "cubes": [{"origin": [cx - h, y - h, cz - h], "size": [4, 4, 4],
                                     "uv": {f: {"uv": [i2 * 4, 0], "uv_size": [4, 4]} for f, i2 in faces.items()}}]})
            spin[f"c{k}"] = {"rotation": [f"q.life_time * 120 + {k * 40}", f"q.life_time * 90 + {k * 25}", 0]}
            k += 1
    bedrock["models/entity/hel_weapons/kyuti/wind_cubes.geo.json"] = dumps({"format_version": "1.12.0",
        "minecraft:geometry": [{"description": {"identifier": "geometry.hel_weapons.wind_cubes", "texture_width": 16,
                                                "texture_height": 4, "visible_bounds_width": 6, "visible_bounds_height": 6,
                                                "visible_bounds_offset": [0, 1, 0]}, "bones": bones}]})
    # the pinwheel: a 1 x 16 x 1 px pole (centred on the carrier, like the Java item_display) and four 0.5 px thin
    # blades on a hub bone at its top that spins around its facing axis
    pole_uv = {f: {"uv": [0, 4], "uv_size": [1, 4]} for f in faces}
    pin_bones = [{"name": "root", "pivot": [0, 0, 0]},
                 {"name": "pole", "parent": "root", "pivot": [0, 0, 0],
                  "cubes": [{"origin": [-0.5, -8, -0.5], "size": [1, 16, 1], "uv": pole_uv}]},
                 {"name": "hub", "parent": "root", "pivot": [0, 8, -1]}]
    for b in range(4):
        # each blade: a 5 x 5 square with one corner on the hub, turned 90 degrees around the axle
        pin_bones.append({"name": f"blade{b}", "parent": "hub", "pivot": [0, 8, -1], "rotation": [0, 0, b * 90],
                          "cubes": [{"origin": [0, 8, -1.25], "size": [5, 5, 0.5],
                                     "uv": {f: {"uv": [(b % 2) * 4, 0], "uv_size": [4, 4]} for f in faces}}]})
    pin_bones.append({"name": "cap", "parent": "hub", "pivot": [0, 8, -1],
                      "cubes": [{"origin": [-1, 7, -1.75], "size": [2, 2, 1], "uv": {f: {"uv": [12, 0], "uv_size": [4, 4]} for f in faces}}]})
    bedrock["textures/entity/hel_weapons/kyuti/pinwheel.png"] = art.png(art.pinwheel_texture())
    bedrock["models/entity/hel_weapons/kyuti/pinwheel.geo.json"] = dumps({"format_version": "1.12.0",
        "minecraft:geometry": [{"description": {"identifier": "geometry.hel_weapons.pinwheel", "texture_width": 16,
                                                "texture_height": 16, "visible_bounds_width": 3, "visible_bounds_height": 3,
                                                "visible_bounds_offset": [0, 0.5, 0]}, "bones": pin_bones}]})
    bedrock["animations/hel_weapons_kyuti.animation.json"] = dumps({"format_version": "1.8.0", "animations": {
        "animation.hel_weapons.wind_cubes": {"loop": True, "bones": spin},
        "animation.hel_weapons.pinwheel": {"loop": True, "bones": {"hub": {"rotation": [0, 0, "q.life_time * 540"]}}}}})
    for name, tex in (("wind_cubes", "wind_cube"), ("pinwheel", "pinwheel")):
        bedrock[f"render_controllers/hel_weapons_{name}.render_controllers.json"] = dumps({"format_version": "1.8.0",
            "render_controllers": {f"controller.render.hel_weapons.{name}": {
                "geometry": "Geometry.default", "materials": [{"*": "Material.default"}], "textures": ["Texture.default"],
                "ignore_lighting": True}}})
        bedrock[f"entity/hel_weapons/{name}.entity.json"] = dumps({"format_version": "1.10.0", "minecraft:client_entity": {
            "description": {"identifier": f"hel_weapons:{name}", "materials": {"default": "entity_alphatest"},
                            "textures": {"default": f"textures/entity/hel_weapons/kyuti/{tex}"},
                            "geometry": {"default": f"geometry.hel_weapons.{name}"},
                            "animations": {"spin": f"animation.hel_weapons.{name}"}, "scripts": {"animate": ["spin"]},
                            "render_controllers": [f"controller.render.hel_weapons.{name}"]}}})
    # --- Java item_display models (hel_weapons:fx/kyuti_*), 16 px = 1 block at scale 1, centred on (8, 8, 8)
    def add(name: str, model: dict, image):
        java[f"assets/hel_weapons/textures/item/fx/{name}.png"] = art.png(image)
        java[f"assets/hel_weapons/models/item/fx/{name}.json"] = dumps(model)
        java[f"assets/hel_weapons/items/fx/{name}.json"] = dumps(
            {"model": {"type": "minecraft:model", "model": f"hel_weapons:item/fx/{name}"}})
    from PIL import Image
    sw = art.cube_swatches()
    cube_tex = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for i in range(4):
        for j in range(4):
            cube_tex.paste(sw.crop((i * 4, 0, i * 4 + 4, 4)), (j * 4, i * 4))
    uv = lambda row: {"uv": [0, row * 4, 4, row * 4 + 4], "texture": "#c"}
    els = []
    # same sizes as the Bedrock geometry (16 px = 1 block at scale 1; the display's origin = the model's centre (8, 8, 8),
    # the entity's origin = its feet, so the Java tiers sit 8 px higher in the model)
    for t, (r, y, n, tilt) in enumerate(KYUTI_TORNADO):
        for i in range(n):
            a = math.radians(i * 360 / n + t * 40)
            cx, cz, cy = 8 + r * math.cos(a), 8 + r * math.sin(a), 8 + y
            els.append({"from": [round(cx - 2, 3), round(cy - 2, 3), round(cz - 2, 3)],
                        "to": [round(cx + 2, 3), round(cy + 2, 3), round(cz + 2, 3)], "shade": False,
                        "faces": {"up": uv(0), "north": uv(1), "south": uv(2), "east": uv(1), "west": uv(2), "down": uv(3)}})
    add("kyuti_wind_cubes", {"textures": {"c": "hel_weapons:item/fx/kyuti_wind_cubes", "particle": "hel_weapons:item/fx/kyuti_wind_cubes"},
                             "elements": els}, cube_tex)
    pin = art.pinwheel_texture()
    add("kyuti_post", {"textures": {"p": "hel_weapons:item/fx/kyuti_post", "particle": "hel_weapons:item/fx/kyuti_post"},
                       "elements": [{"from": [7.5, 0, 7.5], "to": [8.5, 16, 8.5], "shade": False,
                                     "faces": {f: {"uv": [0, 4, 1, 8], "texture": "#p"} for f in ("north", "south", "east", "west", "up", "down")}}]},
        pin)
    add("kyuti_blades", {"textures": {"b": "hel_weapons:item/fx/kyuti_blades", "particle": "hel_weapons:item/fx/kyuti_blades"},
                         "elements": [{"from": [0, 0, 8], "to": [16, 16, 8], "shade": False,
                                       "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#b"},
                                                 "north": {"uv": [16, 0, 0, 16], "texture": "#b"}}}]},
        art.blades_picture())
    kite = art.kite_sheet().crop((0, 0, 16, 16))
    add("kyuti_kite", {"textures": {"k": "hel_weapons:item/fx/kyuti_kite", "particle": "hel_weapons:item/fx/kyuti_kite"},
                       "elements": [{"from": [0, 0, 8], "to": [16, 16, 8], "shade": False,
                                     "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#k"},
                                               "north": {"uv": [16, 0, 0, 16], "texture": "#k"}}}]},
        kite)


def kyuti_hud(out: dict[str, bytes]):
    """KyutiCorgi's Bedrock HUD (pack 1.0.34): the Wind Gauge bar and her three skill buttons, shown only while she
    holds the staff. Same machinery as the scythe's (umbra_hud / skill_button), on its own hidden-tip prefixes so the
    two never mix: HEL-Weapons (KyutiHud) sends "helwind:" + the bar code (UmbraCode format: v/x, 10 shards f/h/e,
    form n / e = Eye of the Storm running) and "helkw7:a<d>", "helkw8:b<d>", "helkw9:c<d>" (seconds left on Clearing
    Wind / Whirl / Pinwheel Post, 0 = ready). Buttons select hotbar slots 7 / 8 / 9 like the scythe's (Clearing Wind on
    slot 7 above Whirl on slot 8 in the right column, Pinwheel Post on slot 9 to their left); the real slots 7-9 get the
    same dim covers while she holds the staff."""
    import copy
    import make_wind_fx as art
    upd = "helwind:"
    shown = f"(not (#preserved_text = '{upd}x') and not (#preserved_text = ''))"
    ui = {"namespace": "hel_kyuti"}
    ui["data_control"] = {"type": "panel", "size": [0, 0], "bindings": [
        {"binding_name": "#tip_text", "binding_condition": "always"},
        {"binding_name": "#tip_text", "binding_name_override": "#preserved_text", "binding_condition": "visibility_changed"},
        {"binding_type": "view", "target_property_name": "#visible",
         "source_property_name": f"(not (#tip_text = #preserved_text) and not ((#tip_text - '{upd}') = #tip_text))"}]}

    # --- the Wind Gauge bar: the Umbra bar's shard reader (see umbra_hud for why it slices this way)
    def char(i):
        if i < 9:
            return "('%.1s' * #code)" if i == 0 else f"(('%.{i + 1}s' * #code) - ('%.{i}s' * #code))"
        rest = "(#code - ('%.9s' * #code))"
        j = i - 9
        return f"('%.1s' * {rest})" if j == 0 else f"(('%.{j + 1}s' * {rest}) - ('%.{j}s' * {rest}))"

    shard_char = lambda k: char(1 + k) if k < 8 else char(2 + k)
    form_char = char(12)
    shards = []
    for k in range(10):
        for fill in ("f", "h", "e"):
            for form in ("n", "e"):
                cond = f"(('%.1s' * #code) = 'v') and ({shard_char(k)} = '{fill}') and ({form_char} = '{form}')"
                shards.append({f"shard_{k}_{fill}{form}": {
                    "type": "image", "size": [9, 9], "layer": 30, "anchor_from": "top_right", "anchor_to": "top_right",
                    "offset": [-(k * 8), 0], "texture": f"textures/ui/hel_weapons/wind_{fill}{form}",
                    "bindings": [
                        {"binding_type": "view", "source_control_name": "hel_data", "resolve_sibling_scope": True,
                         "source_property_name": f"(#preserved_text - '{upd}')", "target_property_name": "#code"},
                        {"binding_type": "view", "source_property_name": f"({cond})", "target_property_name": "#visible"}]}})
    ui["bar"] = {"type": "panel", "size": [81, 9], "layer": 30, "anchor_from": "bottom_left", "anchor_to": "top_right",
                 "controls": [{"hel_vis@hel_kyuti.data_control": {}},
                              {"shards": {"type": "panel", "size": [81, 9], "layer": 30,
                                          "controls": [{"hel_data@hel_kyuti.data_control": {}}] + shards,
                                          "bindings": [{"binding_type": "view", "source_control_name": "hel_vis",
                                                        "resolve_sibling_scope": True, "source_property_name": shown,
                                                        "target_property_name": "#visible"}]}}]}
    for name, im in art.gauge_icons().items():
        out[f"textures/ui/hel_weapons/wind_{name}.png"] = art.png(im)

    # --- skill buttons (the scythe's layout and button recipe, her pictures)
    for name, data in art.skill_buttons().items():
        out[f"textures/ui/hel_weapons/{name}"] = data

    def cooldown_overlay(name: str, prefix: str, letter: str) -> dict:
        ui[name + "_data"] = {"type": "panel", "size": [0, 0], "bindings": [
            {"binding_name": "#tip_text", "binding_condition": "always"},
            {"binding_name": "#tip_text", "binding_name_override": "#preserved_text", "binding_condition": "visibility_changed"},
            {"binding_type": "view", "target_property_name": "#visible",
             "source_property_name": f"(not (#tip_text = #preserved_text) and not ((#tip_text - '{prefix}') = #tip_text))"}]}
        digit = "(('%.2s' * #code) - ('%.1s' * #code))"
        cooling = f"((('%.1s' * #code) = '{letter}') and not ({digit} = '0'))"
        read_code = {"binding_type": "view", "source_control_name": "hel_cd", "resolve_sibling_scope": True,
                     "source_property_name": f"(#preserved_text - '{prefix}')", "target_property_name": "#code"}
        return {"type": "panel", "size": ["100%", SKILL_SIZE], "layer": 45, "controls": [
            {f"hel_cd@hel_kyuti.{name}_data": {}},
            {"dim": {"type": "image", "texture": "textures/ui/hel_weapons/skill_dim", "size": ["100%", "100%"],
                     "alpha": 0.72, "layer": 46,
                     "bindings": [read_code, {"binding_type": "view", "source_property_name": cooling,
                                              "target_property_name": "#visible"}]}},
            {"seconds": {"type": "label", "text": "#text", "layer": 47, "color": [0.94, 1.0, 0.99], "shadow": True,
                         "font_scale_factor": 2.5, "anchor_from": "center", "anchor_to": "center",
                         "bindings": [read_code,
                                      {"binding_type": "view", "source_property_name": digit, "target_property_name": "#text"},
                                      {"binding_type": "view", "source_property_name": cooling, "target_property_name": "#visible"}]}}]}

    picture = lambda tex: {"type": "image", "texture": f"textures/ui/hel_weapons/{tex}", "size": ["100%", "100%"], "layer": 1}

    def button(tex: str, index: int) -> dict:
        return {"type": "button", "size": ["100%", SKILL_SIZE], "layer": 40,
                "default_control": "default", "hover_control": "hover", "pressed_control": "pressed",
                "focus_enabled": False, "prevent_touch_input": True, "collection_index": index,
                "button_mappings": [
                    {"from_button_id": "button.menu_select", "to_button_id": SKILL_SLOT_BUTTON, "mapping_type": "pressed",
                     "button_up_right_of_first_refusal": True},
                    {"to_button_id": "button.slot_pressed", "mapping_type": "pressed"}],
                "bindings": [{"binding_collection_name": "hotbar_items", "binding_type": "collection_details"}],
                "controls": [{"default": picture(tex)}, {"hover": picture(tex)}, {"pressed": picture(tex + "_pressed")}]}

    ui["clear_cooldown"] = cooldown_overlay("clear_cd", "helkw7:", "a")
    ui["whirl_cooldown"] = cooldown_overlay("whirl_cd", "helkw8:", "b")
    ui["post_cooldown"] = cooldown_overlay("post_cd", "helkw9:", "c")
    ui["clear_button"] = button("skill_kyuti_clear", HOOK_SLOT_INDEX)        # slot 7
    ui["whirl_button"] = button("skill_kyuti_whirl", SKILL_SLOT_INDEX)       # slot 8
    ui["post_button"] = button("skill_kyuti_post", CRESCENT_SLOT_INDEX)      # slot 9

    def column(children: list, collection: bool) -> dict:
        col = {"type": "stack_panel", "orientation": "vertical", "size": [SKILL_SIZE + "y", "100%"],
               "anchor_from": "bottom_middle", "anchor_to": "bottom_middle", "layer": 40 if collection else 45,
               "controls": [{"top_fill": {"type": "panel", "size": ["100%", "fill"]}}] + children[:1]
                           + [{"gap": {"type": "panel", "size": ["100%", SKILL_GAP]}}] + children[1:]
                           + [{"bottom_space": {"type": "panel", "size": ["100%", SKILL_LIFT.lstrip("-")]}}]}
        if collection:
            col["collection_name"] = "hotbar_items"
        return col

    def left_column(child: dict, collection: bool) -> dict:
        below = f"{float(SKILL_LIFT.strip('-%')) + float(SKILL_SIZE.rstrip('%')) + float(SKILL_GAP.rstrip('%')):.2f}%"
        col = {"type": "stack_panel", "orientation": "vertical", "size": [SKILL_SIZE + "y", "100%"],
               "anchor_from": "bottom_middle", "anchor_to": "bottom_middle", "offset": [CRESCENT_COLUMN_OFFSET, 0],
               "layer": 40 if collection else 45,
               "controls": [{"top_fill": {"type": "panel", "size": ["100%", "fill"]}}, child,
                            {"bottom_space": {"type": "panel", "size": ["100%", below]}}]}
        if collection:
            col["collection_name"] = "hotbar_items"
        return col

    ui["skill_bar"] = {
        "type": "panel", "size": [SKILL_COLUMN_W, "100%"], "anchor_from": "bottom_right", "anchor_to": "bottom_right",
        "layer": 40,
        "controls": [
            {"hel_vis@hel_kyuti.data_control": {}},
            {"buttons": {"type": "panel", "size": ["100%", "100%"], "layer": 40, "controls": [
                {"press_col": column([{"clear@hel_kyuti.clear_button": {"collection_index": HOOK_SLOT_INDEX}},
                                      {"whirl@hel_kyuti.whirl_button": {"collection_index": SKILL_SLOT_INDEX}}], True)},
                {"cd_col": column([{"clear_cd@hel_kyuti.clear_cooldown": {}}, {"whirl_cd@hel_kyuti.whirl_cooldown": {}}], False)},
                {"press_col_left": left_column({"post@hel_kyuti.post_button": {"collection_index": CRESCENT_SLOT_INDEX}}, True)},
                {"cd_col_left": left_column({"post_cd@hel_kyuti.post_cooldown": {}}, False)}],
                "bindings": [{"binding_type": "view", "source_control_name": "hel_vis", "resolve_sibling_scope": True,
                              "source_property_name": shown, "target_property_name": "#visible"}]}}]}

    # --- the real hotbar slots 7-9 covered while she holds the staff (copies of the scythe's covers, her visibility)
    skill = json.loads(out["ui/hel_weapons/skill_bar.json"])
    cover = copy.deepcopy(skill["hotbar_cover"])
    cover["bindings"][0]["source_control_name"] = "hel_vis_cover_k"
    cover["bindings"][0]["source_property_name"] = shown
    ui["hotbar_cover"] = cover
    frame = copy.deepcopy(skill["hotbar_cover_frame"])
    frame["controls"][0] = {"hel_vis_cover@hel_kyuti.data_control": {}}
    frame["controls"][1]["cells"]["bindings"][0]["source_property_name"] = shown
    ui["hotbar_cover_frame"] = frame
    out["ui/hel_weapons/kyuti_hud.json"] = dumps(ui)
    defs = json.loads(out["ui/_ui_defs.json"])
    defs["ui_defs"].append("ui/hel_weapons/kyuti_hud.json")
    out["ui/_ui_defs.json"] = dumps(defs)

    hud = json.loads(out["ui/hud_screen.json"])
    for panel, width in (("centered_gui_elements_at_bottom_middle", 180), ("centered_gui_elements_at_bottom_middle_touch", 200)):
        hud[panel]["modifications"].append({"array_name": "controls", "operation": "insert_back",
                                            "value": [{"hel_wind@hel_kyuti.bar": {"offset": [width, -50]}}]})
    hud["root_panel"]["modifications"].append({"array_name": "controls", "operation": "insert_back",
                                               "value": [{"hel_kyuti_bar@hel_kyuti.skill_bar": {}}]})
    grid = hud["hotbar_panel_pocket"]["modifications"][0]["value"]["hotbar_grid_with_cover"]["controls"]
    grid += [{"hel_vis_cover_k@hel_kyuti.data_control": {}}, {"hel_cover_k@hel_kyuti.hotbar_cover": {}}]
    hud["hotbar_grid_frame"]["modifications"][0]["value"].append({"hel_cover_frame_k@hel_kyuti.hotbar_cover_frame": {}})
    out["ui/hud_screen.json"] = dumps(hud)


def kyuti_mapping():
    return {"format_version": 2, "items": {"minecraft:breeze_rod": [
        {"type": "definition", "model": "hel_weapons:kyuti_staff", "bedrock_identifier": "hel_weapons:kyuti_staff",
         "display_name": "Wind Healing Staff",
         "bedrock_options": {"icon": "hel_weapons.kyuti_staff", "display_handheld": True, "allow_offhand": False},
         # hold-to-use like Narashi's staff: a phone hold on empty sky reports press AND release (Kyuti / BubbleStream#holdToUse)
         "components": {"minecraft:consumable": {"consume_seconds": KYUTI_HOLD_SECONDS, "animation": "none"},
                        "minecraft:use_effects": {"speed_multiplier": 1.0}, "minecraft:max_stack_size": 1}}]}}


# Narashi's Sunset Bubbler, PLACEHOLDER item (2026-11-07): a pixel staff icon on Bedrock, the vanilla blaze rod model on
# Java, until the real staff model is ported. The mapping declares the staff's hold-to-use component so Bedrock touch
# reports press AND release (HEL-Weapons BubbleStream#holdToUse; consume_seconds must match HOLD_SECONDS there).
NARASHI_HOLD_SECONDS = 3600


def narashi_icon() -> bytes:
    """16x16 placeholder staff icon: plum shaft, gold ring, purple bubble (pixel art, generated)."""
    from PIL import Image
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    plum, gold, dgold, bub, hi = (92, 30, 66, 255), (214, 170, 72, 255), (150, 110, 40, 255), (150, 80, 200, 255), (245, 225, 255, 255)
    for i in range(10):                      # diagonal shaft, bottom-left to the ring
        px[1 + i, 14 - i] = plum
        px[2 + i, 14 - i] = plum if i % 3 else gold
    ring = [(10, 1), (11, 1), (12, 1), (13, 2), (14, 3), (14, 4), (14, 5), (13, 6), (12, 7), (11, 7), (10, 7), (9, 6), (8, 5), (8, 4), (8, 3), (9, 2)]
    for x, y in ring:
        px[x, y] = gold
    for x, y in ((10, 7), (11, 7), (12, 7)):
        px[x, y] = dgold
    for x, y in ((10, 3), (11, 3), (12, 3), (10, 4), (11, 4), (12, 4), (10, 5), (11, 5), (12, 5), (11, 2), (11, 6)):
        px[x, y] = bub
    px[10, 3] = hi
    b = io.BytesIO()
    im.save(b, "PNG")
    return b.getvalue()


def narashi_staff(bedrock: dict[str, bytes], java: dict[str, bytes]):
    """Narashi's Sunset Bubbler as a chunky voxel staff (make_staff3d.py, Kyle 2026-12-17), shaped after the approved
    Sunset Seedburst concept: Java item model (3D in hand, its front view in the inventory), Bedrock attachable."""
    import make_anchor3d as a3
    import make_staff3d as st3
    icon = st3.icon()
    bedrock["textures/items/hel_weapons/narashi/staff.png"] = a3.png(icon)
    it = json.loads(bedrock["textures/item_texture.json"])
    it["texture_data"]["hel_weapons.narashi_staff"] = {"textures": "textures/items/hel_weapons/narashi/staff"}
    bedrock["textures/item_texture.json"] = dumps(it)
    atlas = a3.png(a3.texture("staff"))
    tex = "hel_weapons:item/narashi/staff3d"
    java["assets/hel_weapons/textures/item/narashi/staff3d.png"] = atlas
    java["assets/hel_weapons/textures/item/narashi/staff_icon.png"] = a3.png(icon)
    java["assets/hel_weapons/models/item/narashi/staff3d.json"] = dumps(
        {"textures": {"a": tex, "particle": tex}, "display": st3.display(), "elements": st3.java_elements()})
    java["assets/hel_weapons/models/item/narashi/staff_icon.json"] = dumps(
        {"parent": "minecraft:item/generated", "textures": {"layer0": "hel_weapons:item/narashi/staff_icon"}})
    ref = lambda mdl: {"type": "minecraft:model", "model": f"hel_weapons:item/narashi/{mdl}"}
    java["assets/hel_weapons/items/narashi_staff.json"] = dumps({"model": {"type": "minecraft:select", "property": "minecraft:display_context",
        "cases": [{"when": ["gui", "on_shelf"], "model": ref("staff_icon")}], "fallback": ref("staff3d")}})
    geo, anim = "geometry.hel_weapons.narashi_staff_held", "animation.hel_weapons.narashi_staff"
    b = st3.BEDROCK
    bedrock["textures/entity/hel_weapons/narashi/staff3d.png"] = atlas
    g = a3.bedrock_geometry("staff", geo, hand={"grip": st3.GRIP, "out": 0.4})
    # 1.0.47 (Kyle 2026-12-19: stuck in her body through her head, doesn't follow the arms, not visible in first person):
    # the file said format_version 1.12.0, where Bedrock ignores a bone's "binding" altogether, so the staff was drawn at
    # her neck in every version so far. Bindings need 1.16.0 (the scythe's file has it). Third person: bound to the hand.
    # First person: a second copy on the body at the scythe's first-person spot; each view hides the other.
    g["format_version"] = "1.16.0"
    G = g["minecraft:geometry"][0]
    spot, k = b["first"]["spot"], b["first"]["scale"]
    fp = [{"origin": [round(spot[i] + (c["origin"][i] - (24 if i == 1 else 0)) * k, 4) for i in range(3)],
           "size": [round(q * k, 4) for q in c["size"]], "uv": c["uv"]} for c in G["bones"][1]["cubes"]]
    G["bones"] += [{"name": "fp", "pivot": [0, 24, 0], "binding": "'body'"},
                   {"name": "fp_model", "parent": "fp", "pivot": spot, "rotation": b["first"]["rotation"], "cubes": fp}]
    bedrock["models/entity/hel_weapons/narashi/staff_held.geo.json"] = dumps(g)
    bedrock["animations/hel_weapons_narashi_staff.animation.json"] = dumps({"format_version": "1.8.0", "animations": {
        f"{anim}.third": {"loop": True, "bones": {"hand": {"rotation": [b["tilt"], 0, 0], "scale": b["scale"]}, "fp": {"scale": 0}}},
        f"{anim}.first": {"loop": True, "bones": {"hand": {"scale": 0}, "fp": {"position": b["first"]["position"]}}}}})
    bedrock["attachables/hel_weapons/narashi/narashi_staff.json"] = dumps({"format_version": "1.10.0", "minecraft:attachable": {
        "description": {"identifier": "hel_weapons:narashi_staff",
                        "materials": {"default": "entity_alphatest", "enchanted": "entity_alphatest_glint"},
                        "textures": {"default": "textures/entity/hel_weapons/narashi/staff3d", "enchanted": "textures/misc/enchanted_item_glint"},
                        "geometry": {"default": geo}, "animations": {"third": f"{anim}.third", "first": f"{anim}.first"},
                        "scripts": {"animate": [{"third": f"!{FP}"}, {"first": FP}]},
                        "render_controllers": ["controller.render.item_default"]}}})


def narashi_mapping():
    return {"format_version": 2, "items": {"minecraft:blaze_rod": [
        {"type": "definition", "model": "hel_weapons:narashi_staff", "bedrock_identifier": "hel_weapons:narashi_staff",
         "display_name": "Sunset Bubbler",
         "bedrock_options": {"icon": "hel_weapons.narashi_staff", "display_handheld": True, "allow_offhand": False},
         "components": {"minecraft:consumable": {"consume_seconds": NARASHI_HOLD_SECONDS, "animation": "none"},
                        "minecraft:use_effects": {"speed_multiplier": 1.0},   # full walk speed while holding (Kyle 2026-11-08)
                        "minecraft:max_stack_size": 1}}]}}


def body_clips(out: dict[str, bytes]):
    """The Sunset Bubbler held across her body / pointed forward (make_cleave.py, Kyle 2026-12-19)."""
    import make_cleave as mc
    file = "animations/hel_weapons_tp.animation.json"
    d = json.loads(out[file])
    d["animations"].update(mc.bedrock_clips())
    # Kyle's Hadal Knell (2026-12-24): the finished clips, whole body and _walk (no legs), every pose exactly as it was
    # made (rest_short only writes the end's angles the short way); the held anchor's motion is in them (rightItem). Source: MC 3D Assets/Members/BigBlue/Hadal Knell Animations V1/Game-ready
    for clip in sorted((Path(__file__).parent / "clips").glob("hadal_*.bedrock.animation.json")):
        new = json.loads(clip.read_text(encoding="utf-8"))["animations"]
        assert not set(new) & set(d["animations"]) and all(n.startswith("animation.hel_weapons.tp.hadal_") for n in new), clip
        for a in new.values():
            for bone in a["bones"].values():
                rest_short(bone.get("rotation", {}))
        d["animations"].update(new)
    out[file] = dumps(d)


def rest_short(keys: dict):
    """A turn that ends at rest but is written 180 / 180 / 180 (the same pose as 0 / 0 / 0): the game fades a stopped clip
    out by scaling its angles, so the part would whirl round once on the way to 0. From the first key where the other
    spelling of the same turn (x+180, 180-y, z+180) is the smaller one for good, use that; the key in between has both."""
    number = re.compile(r"(-?[\d.]+(?:e-?\d+)?)(?= - this|$)")
    val = lambda v: float(v) if not isinstance(v, str) else float(number.search(v)[1])
    names = list(keys)
    if not names or max(abs(val(v)) for v in keys[names[-1]]) < 90:
        return
    turn = lambda a: (a + 180) % 360 - 180
    short = {n: [turn(val(k[0]) + 180), turn(180 - val(k[1])), turn(val(k[2]) + 180)] for n, k in keys.items()}
    big = lambda e: max(map(abs, e))
    seam = len(names) - 1
    while seam > 1 and big(short[names[seam - 1]]) < big([val(v) for v in keys[names[seam - 1]]]) \
            and big([a - b for a, b in zip(short[names[seam - 1]], short[names[seam]])]) < 170:
        seam -= 1
    assert big(short[names[-1]]) < 0.5 and big([a - b for a, b in zip(short[names[-2]], short[names[-1]])]) < 60, short
    write = lambda v, new: number.sub(repr(round(new, 3)), v) if isinstance(v, str) else round(new, 3)
    for i in range(seam, len(names)):
        old = keys[names[i]]
        new = [write(v, e) for v, e in zip(old, short[names[i]])]
        keys[names[i]] = {"pre": old, "post": new} if i == seam else new


def ghost_fx(bedrock: dict[str, bytes], java: dict[str, bytes], entity):
    """See-through art (make_bell3d.py, Kyle 2026-12-19 second round): the Maw's water at 40% (60% see-through), the ghost
    Ship's Bell, the waves, the Bubble Lift's light lines; and the Java side of the Veil Step cooldown icon."""
    import make_anchor3d as a3
    import make_bell3d as b3
    import make_skill_button as sb
    from PIL import Image
    blend = "entity_alphablend"
    for shape, name in (("maw_quarter", "maw_swirl"), ("maw_swirl", "maw_core")):
        java[f"assets/hel_weapons/textures/item/maw/{shape}.png"] = a3.png(b3.alpha(shape))
        bedrock[f"textures/entity/hel_weapons/maw/{shape}.png"] = a3.png(b3.alpha(shape))
        d = json.loads(bedrock[f"entity/hel_weapons/{name}.entity.json"])
        d["minecraft:client_entity"]["description"]["materials"]["default"] = blend
        bedrock[f"entity/hel_weapons/{name}.entity.json"] = dumps(d)
    for shape in ("ship_bell", "bell_yoke", "bell_clapper", "wave_crest", "wave_water", "lift_line"):
        tex = f"hel_weapons:item/maw/{shape}"
        java[f"assets/hel_weapons/textures/item/maw/{shape}.png"] = a3.png(b3.alpha(shape))
        java[f"assets/hel_weapons/models/item/maw/{shape}.json"] = dumps({"textures": {"a": tex, "particle": tex}, "elements": a3.java_elements(shape)})
        java[f"assets/hel_weapons/items/fx/{shape}.json"] = dumps({"model": {"type": "minecraft:model", "model": f"hel_weapons:item/maw/{shape}"}})
    geo, atlas = b3.bell_geometry("geometry.hel_weapons.ship_bell")
    bedrock["models/entity/hel_weapons/maw/ship_bell.geo.json"] = dumps(geo)
    bedrock["textures/entity/hel_weapons/maw/ship_bell.png"] = a3.png(atlas)
    entity("ship_bell", "geometry.hel_weapons.ship_bell", "ship_bell", b3.bell_animation(), blend)
    geo = b3.wave_ring("geometry.hel_weapons.wave_ring")[0]
    bedrock["models/entity/hel_weapons/maw/wave_ring.geo.json"] = dumps(geo)
    bedrock["textures/entity/hel_weapons/maw/wave_ring.png"] = a3.png(b3.alpha("wave_crest"))
    for name, high in (("wave_ring", b3.TALL_BELL), ("wave_ring_big", b3.TALL_SLAM)):   # the bell's, the Maw slam's
        entity(name, "geometry.hel_weapons.wave_ring", "wave_ring", b3.wave_ring("x", high)[1], blend)
        d = json.loads(bedrock[f"animations/hel_weapons_{name}.animation.json"])
        d["animations"][f"animation.hel_weapons.{name}"].update(loop="hold_on_last_frame", animation_length=b3.WAVE_SECONDS)
        bedrock[f"animations/hel_weapons_{name}.animation.json"] = dumps(d)
    t = "q.life_time"
    k = f"math.clamp({t} / 1.1, 0, 1)"                   # = FlowFx.WAVE_TICKS
    up = f"math.clamp({t} / 2.4, 0, 1)"                  # = FlowFx.LINE_TICKS; 12 blocks of lift and a little above
    for name, shape, bones in (
            ("ground_wave", "wave_water", {"scale": [f"0.15 + 1.75 * {k}", f"0.8 - 0.7 * {k}", f"0.15 + 1.75 * {k}"]}),
            ("lift_line", "lift_line", {"position": [0, f"16 + 208 * {up}", 0], "rotation": [0, f"{t} * 110", 0],
                                        "scale": f"math.min(1, 5 * {up}) * math.min(1, 4 * (1 - {up}))"})):
        g = a3.bedrock_geometry(shape, f"geometry.hel_weapons.{name}", bone="body")
        g["minecraft:geometry"][0]["description"].update(visible_bounds_width=10, visible_bounds_height=34, visible_bounds_offset=[0, 8, 0])
        bedrock[f"models/entity/hel_weapons/maw/{name}.geo.json"] = dumps(g)
        bedrock[f"textures/entity/hel_weapons/maw/{name}.png"] = a3.png(b3.alpha(shape))
        entity(name, f"geometry.hel_weapons.{name}", name, {"body": bones}, blend)
    # water drawn into a growing Big Bubble: r = from how far out
    bedrock["particles/hel_weapons/gather_drop.particle.json"] = _bb_particle("gather_drop", "textures/particle/hel_weapons_pix", {
        "minecraft:emitter_rate_instant": {"num_particles": 5},
        "minecraft:emitter_lifetime_once": {"active_time": 0.05},
        "minecraft:emitter_shape_sphere": {"radius": "variable.r", "surface_only": True, "direction": "inwards"},
        "minecraft:particle_lifetime_expression": {"max_lifetime": 0.55},
        "minecraft:particle_initial_speed": "variable.r * 1.7",
        "minecraft:particle_motion_dynamic": {},
        "minecraft:particle_appearance_billboard": {"size": ["0.03 + 0.03 * v.particle_random_1", "0.03 + 0.03 * v.particle_random_1"],
            "facing_camera_mode": "rotate_xyz", "uv": {"texture_width": 4, "texture_height": 4, "uv": [0, 0], "uv_size": [4, 4]}},
        "minecraft:particle_appearance_tinting": {"color": {"interpolant": "v.particle_random_2",
            "gradient": {"0.0": [0.55, 0.78, 1, 1], "0.5": [0.78, 0.9, 1, 1], "1.0": [0.74, 0.62, 0.98, 1]}}}})
    # miriyoku's cooldowns as potion effects (Kyle 2026-12-19), on both platforms: effects she is only ever SHOWN (= the
    # plugin's CooldownIcon; no real effect), with the skill's icon and name
    lang, texts = {}, bedrock.get("texts/en_US.lang", b"").decode("utf-8").rstrip("\n")
    for effect, skill, grid in (("oozing", "Veil Step", sb.VEIL_STEP), ("weaving", "Reaper's Hook", sb.REAPERS_HOOK),
                                ("infested", "Cleaving Crescent", sb.CLEAVING_CRESCENT), ("wind_charged", "Twin Rifts", sb.TWIN_RIFTS)):
        im = Image.new("RGBA", (18, 18))
        for y in range(18):
            for x in range(18):
                im.putpixel((x, y), tuple(sb.COLORS[grid[y + 1][x + 1]]) + (255,))
        java[f"assets/minecraft/textures/mob_effect/{effect}.png"] = a3.png(im)
        bedrock[f"textures/ui/{effect}_effect.png"] = a3.png(im)
        lang[f"effect.minecraft.{effect}"] = f"{skill} (cooling down)"
        texts += f"\neffect.{effect}={skill} (cooling down)"
    bedrock["texts/en_US.lang"] = (texts.lstrip("\n") + "\n").encode("utf-8")
    bedrock.setdefault("texts/languages.json", dumps(["en_US"]))
    java["assets/minecraft/lang/en_us.json"] = dumps(lang)


def ride_fx(bedrock: dict[str, bytes], java: dict[str, bytes], entity):
    """Narashi's ride bubble (make_ride3d.py, her note 2026-12-22)."""
    import make_anchor3d as a3
    import make_ride3d as r3
    for shape in r3.SHAPES:
        tex = f"hel_weapons:item/maw/{shape}"
        java[f"assets/hel_weapons/textures/item/maw/{shape}.png"] = a3.png(r3.texture(shape))
        java[f"assets/hel_weapons/models/item/maw/{shape}.json"] = dumps({"textures": {"a": tex, "particle": tex}, "elements": a3.java_elements(shape)})
        java[f"assets/hel_weapons/items/fx/{shape}.json"] = dumps({"model": {"type": "minecraft:model", "model": f"hel_weapons:item/maw/{shape}"}})
    geo, atlas = r3.geometry("geometry.hel_weapons.ride_bubble")
    bedrock["models/entity/hel_weapons/maw/ride_bubble.geo.json"] = dumps(geo)
    bedrock["textures/entity/hel_weapons/maw/ride_bubble.png"] = a3.png(atlas)
    entity("ride_bubble", "geometry.hel_weapons.ride_bubble", "ride_bubble", r3.animation(), "entity_alphablend")
    # what Bedrock writes when she sits down (without it: the raw key); one per kind of controls
    texts = bedrock.get("texts/en_US.lang", b"").decode("utf-8")
    for scheme in ("", "console.", "scheme."):
        texts += f"action.hint.exit.{scheme}hel_weapons:ride_bubble=Sneak to pop the bubble\n"
    texts += "entity.hel_weapons:ride_bubble.name=Ride Bubble\n"
    bedrock["texts/en_US.lang"] = texts.encode("utf-8")
    bedrock.setdefault("texts/languages.json", dumps(["en_US"]))


def maw_fx(bedrock: dict[str, bytes], java: dict[str, bytes]):
    """Kraken's Maw (swirl, six tentacles with goo) and the Eclipse aura (souls, void ring): make_maw3d.py, Kyle 2026-12-19.
    Java: one item model a piece, moved by MawFx / EclipseVeil. Bedrock: entities that move by themselves."""
    import make_anchor3d as a3
    import make_maw3d as m3
    for shape in m3.NAMES + m3.NAMES_L + ["kraken_goo", "maw_swirl", "maw_quarter", "goo_piece_0", "goo_piece_1", "goo_grip", "goo_heart", "soul", "eclipse_ring"]:
        tex = f"hel_weapons:item/maw/{shape}"
        java[f"assets/hel_weapons/textures/item/maw/{shape}.png"] = a3.png(a3.texture(shape))
        java[f"assets/hel_weapons/models/item/maw/{shape}.json"] = dumps({"textures": {"a": tex, "particle": tex}, "elements": a3.java_elements(shape)})
        java[f"assets/hel_weapons/items/fx/{shape}.json"] = dumps({"model": {"type": "minecraft:model", "model": f"hel_weapons:item/maw/{shape}"}})

    def entity(name: str, geo: str, texture: str, bones: dict, material: str = "entity_alphatest"):
        bedrock[f"animations/hel_weapons_{name}.animation.json"] = dumps({"format_version": "1.8.0", "animations": {
            f"animation.hel_weapons.{name}": {"loop": True, "bones": bones}}})
        bedrock[f"entity/hel_weapons/{name}.entity.json"] = dumps({"format_version": "1.10.0", "minecraft:client_entity": {
            "description": {"identifier": f"hel_weapons:{name}", "materials": {"default": material},
                            "textures": {"default": f"textures/entity/hel_weapons/maw/{texture}"},
                            "geometry": {"default": geo}, "animations": {"move": f"animation.hel_weapons.{name}"},
                            "scripts": {"animate": ["move"]}, "render_controllers": ["controller.render.hel_weapons.solid"]}}})
    geo, atlas = m3.kraken_geometry("geometry.hel_weapons.kraken")
    bedrock["models/entity/hel_weapons/maw/kraken.geo.json"] = dumps(geo)
    bedrock["textures/entity/hel_weapons/maw/kraken.png"] = a3.png(atlas)
    geo, atlas = m3.kraken_geometry("geometry.hel_weapons.kraken_long", True)
    bedrock["models/entity/hel_weapons/maw/kraken_long.geo.json"] = dumps(geo)
    bedrock["textures/entity/hel_weapons/maw/kraken_long.png"] = a3.png(atlas)
    for n in range(len(m3.TENTACLES)):
        kind = "kraken" if n < m3.SHORT else "kraken_long"
        entity(f"kraken_{n}", f"geometry.hel_weapons.{kind}", kind, m3.kraken_bones(n))
    # the big whirl: its quarter four times round; Java shows the quarter off the middle by its "fixed" display
    g = a3.bedrock_geometry("maw_quarter", "geometry.hel_weapons.maw_quarter", bone="body")
    d = g["minecraft:geometry"][0]
    d["description"].update(visible_bounds_width=50, visible_bounds_height=8)
    cubes = [{**c, "origin": [c["origin"][0] - 23, c["origin"][1], c["origin"][2] + 23]} for c in d["bones"][0]["cubes"]]
    d["bones"] = [{"name": "body", "pivot": [0, 0, 0]}] + [{"name": f"q{i}", "parent": "body", "pivot": [0, 0, 0], "rotation": [0, 90 * i, 0], "cubes": cubes}
                                                          for i in range(4)]
    bedrock["models/entity/hel_weapons/maw/maw_quarter.geo.json"] = dumps(g)
    path = "assets/hel_weapons/models/item/maw/maw_quarter.json"
    m = json.loads(java[path])
    m["display"] = {"fixed": {"translation": [23, 0, 23], "scale": [1, 1, 1]}}
    java[path] = dumps(m)
    for shape in ("maw_swirl", "goo_heart", "soul", "eclipse_ring"):
        g = a3.bedrock_geometry(shape, f"geometry.hel_weapons.{shape}", bone="body")
        g["minecraft:geometry"][0]["description"].update(visible_bounds_width=30, visible_bounds_height=8)
        bedrock[f"models/entity/hel_weapons/maw/{shape}.geo.json"] = dumps(g)
        bedrock[f"textures/entity/hel_weapons/maw/{shape}.png"] = a3.png(a3.texture(shape))
    t = "q.life_time"
    size = f"math.sin(90 * math.clamp({t} / 1.2, 0, 1)) * (1 - math.clamp(({t} - {m3.MAW_SECONDS}) / 0.7, 0, 1))"
    # twice as wide turns half as fast, or its rim would race; the inner whirl over it is the pull at the middle
    entity("maw_swirl", "geometry.hel_weapons.maw_quarter", "maw_quarter", {"body": {"rotation": [0, f"-{t} * 35", 0], "scale": [size, f"0.2 * {size}", size]}})
    entity("maw_core", "geometry.hel_weapons.maw_swirl", "maw_swirl", {"body": {"rotation": [0, f"-{t} * 70", 0], "scale": [size, f"0.2 * {size}", size]}})
    ghost_fx(bedrock, java, entity)
    ride_fx(bedrock, java, entity)
    # the goo: a boiling heap, and an arm for every distance a mob can be caught at (it hauls by itself)
    boil = lambda k: f"math.clamp({t} / 0.8, 0, 1) * (1 + {k} * math.sin({t} * 450))"
    entity("goo_heart", "geometry.hel_weapons.goo_heart", "goo_heart", {"body": {"scale": [boil(-.1), boil(.12), boil(-.1)]}})
    for pieces in (6, 12):
        geo, atlas = m3.goo_arm_geometry(f"geometry.hel_weapons.goo_arm_{pieces}", pieces)
        bedrock[f"models/entity/hel_weapons/maw/goo_arm_{pieces}.geo.json"] = dumps(geo)
    bedrock["textures/entity/hel_weapons/maw/goo_arm.png"] = a3.png(atlas)
    for blocks in m3.ARM_BLOCKS:
        entity(f"goo_arm_{blocks}", f"geometry.hel_weapons.goo_arm_{m3.arm_pieces(blocks)}", "goo_arm", m3.goo_arm(blocks))
    # a soul: out of the ground 2.4 blocks off, in toward her (-z), gone at waist height (= EclipseVeil.SOUL_TICKS, 1.6 s)
    k = f"math.clamp({t} / 1.6, 0, 1)"
    entity("soul", "geometry.hel_weapons.soul", "soul", {"body": {
        "position": [f"3 * math.sin({t} * 300)", f"-9 + 24 * {k}", f"-32 * {k} * {k}"],
        "scale": f"0.75 * math.min(1, {t} / 0.3) * (1 - math.pow({k}, 4))"}})
    entity("eclipse_ring", "geometry.hel_weapons.eclipse_ring", "eclipse_ring", {"body": {
        "rotation": [f"3 * math.sin({t} * 60)", f"-{t} * 80", f"3 * math.cos({t} * 60)"]}})


def scythe3d(bedrock: dict[str, bytes], java: dict[str, bytes]):
    """miriyoku's scythe in the Hadal Knell's chunky voxel style (make_scythe3d.py), as a second look beside the approved
    one: the same items with "_v" at the end. Display, poses, swings and aura are the approved model's."""
    import copy
    import make_anchor3d as a3
    import make_scythe3d as s3
    it = json.loads(bedrock["textures/item_texture.json"])
    for form, shape in s3.FORMS.items():
        atlas = a3.png(a3.texture(shape))
        tex = f"hel_weapons:item/miriyoku/{form}_scythe_v"
        old = json.loads(java[f"assets/hel_weapons/models/item/miriyoku/{form}_scythe.json"])
        java[f"assets/hel_weapons/textures/item/miriyoku/{form}_scythe_v.png"] = atlas
        java[f"assets/hel_weapons/models/item/miriyoku/{form}_scythe_v.json"] = dumps(
            {"textures": {"0": tex, "particle": tex}, "display": old["display"], "elements": s3.java_elements(form)})
        java[f"assets/hel_weapons/items/miriyoku_scythe_{form}_v.json"] = dumps(
            {"model": {"type": "minecraft:model", "model": tex}})

        at = json.loads(bedrock[f"attachables/hel_weapons/miriyoku/{form}_scythe.json"])
        d = at["minecraft:attachable"]["description"]
        geo_id = d["geometry"]["default"] + "_v"
        d["identifier"] += "_v"
        d["geometry"]["default"] = geo_id
        d["textures"]["default"] = f"textures/entity/hel_weapons/miriyoku/{form}_scythe_v"
        geo = s3.bedrock_bones(copy.deepcopy(json.loads(bedrock[f"models/entity/hel_weapons/miriyoku/{form}_scythe_fp.geo.json"])), form)
        geo["minecraft:geometry"][0]["description"]["identifier"] = geo_id
        bedrock[f"attachables/hel_weapons/miriyoku/{form}_scythe_v.json"] = dumps(at)
        bedrock[f"models/entity/hel_weapons/miriyoku/{form}_scythe_v.geo.json"] = dumps(geo)
        bedrock[d["textures"]["default"] + ".png"] = atlas
        bedrock[f"textures/items/hel_weapons/miriyoku/{form}_scythe_v.png"] = a3.png(s3.icon(form))
        it["texture_data"][f"hel_weapons.miriyoku_scythe_{form}_v"] = {"textures": f"textures/items/hel_weapons/miriyoku/{form}_scythe_v"}
    bedrock["textures/item_texture.json"] = dumps(it)


# must match ScytheHold.HOLD_SECONDS in HEL-Weapons
SCYTHE_HOLD_SECONDS = 3600


def geyser_mapping(display_name: str):
    return {"format_version": 2, "items": {"minecraft:netherite_hoe": [
        {"type": "definition", "model": f"hel_weapons:miriyoku_scythe_{f}",
         "bedrock_identifier": f"hel_weapons:miriyoku_scythe_{f}", "display_name": display_name,
         "bedrock_options": {"icon": f"hel_weapons.miriyoku_scythe_{f}", "display_handheld": True, "allow_offhand": False,
                             "tags": ["minecraft:is_hoe", "minecraft:is_tool", "minecraft:netherite_tier"]},
         # hold-to-use (Kyle 2026-11-08): a Bedrock touch hold on empty air keeps attacking (HEL-Weapons ScytheHold)
         "components": {"minecraft:consumable": {"consume_seconds": SCYTHE_HOLD_SECONDS, "animation": "none"},
                        "minecraft:use_effects": {"speed_multiplier": 1.0},   # full walk speed while holding
                        "minecraft:max_stack_size": 1}}
        for f in ("normal", "eclipse", "normal_v", "eclipse_v")]}}


def scythe_v2(bedrock: dict[str, bytes], java: dict[str, bytes], cache: Path):
    """miriyoku's scythe V2 (Kyle 2026-12-23/24, scythe_v2/): the held scythe, body clips and every effect. The old look goes."""
    sys.path.insert(0, str(Path(__file__).resolve().parent / "scythe_v2"))
    import scythe_build
    old = re.compile(r"hel_weapons[./](?:(?:slash|smear)_\d|crescent(?:_|\.)|crescent$|rift_tear|rift_core|rift_ring|hook_chain|hook_tip|tf_|slash/|crescent/)")
    scythe_build.build(bedrock)
    for p in [p for p in bedrock if "/v2" not in p and old.search(p) or re.search(r"hel_weapons_(?:slash|smear|crescent|rift_tear)", p)]:
        del bedrock[p]
    problems = scythe_build.check(bedrock)
    if problems:
        raise SystemExit("scythe V2: " + "; ".join(problems[:20]))
    # what the plugin and the Geyser extension must agree with (their unit tests read it)
    for module in ("HEL-Weapons", "HEL-WeaponsExt"):
        f = Path(__file__).resolve().parents[2] / module / "src" / "test" / "resources" / "scythe_fx.txt"
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_text("".join(f"{n} {'-' if t is None else format(t, 'g')}\n" for n, t in sorted(scythe_build.LIFE.items())), encoding="utf-8", newline="\n")
    clips = json.loads(bedrock["animations/hel_weapons_tp.animation.json"])["animations"]
    f = Path(__file__).resolve().parents[2] / "HEL-Weapons" / "src" / "test" / "resources" / "scythe_skills.txt"
    f.write_text("".join(f"{i} {n} {last} {free} {'up' if f'animation.hel_weapons.tp.v2_{n}_up' in clips else '-'}\n"
                         for i, (n, last, _, free) in scythe_build.held.SKILLS.items()), encoding="utf-8", newline="\n")
    # Java: the same effects as item models, one per tick (a minute's work, so kept while nothing it is made from changes)
    import pickle
    import java_bake
    gone = re.compile(r"/fx/(?:slash|smear|crescent_wave|hook_chain|rift_tear)_")
    for p in [p for p in java if gone.search(p)]:
        del java[p]
    here = Path(java_bake.__file__).parent
    key = sha1(b"".join(p.encode() + b for p, b in sorted(bedrock.items()) if "v2" in p or "miriyoku" in p)
               + b"".join((here / f).read_bytes() for f in ("java_bake.py", "view.py", "view_rig.py", "molang.py", "core.py")))
    kept = cache / "scythe-java.pickle"                        # our own build folder, never anyone else's file
    baked = pickle.loads(kept.read_bytes()) if kept.exists() else None
    if not baked or baked[0] != key:
        baked = (key, *java_bake.build(bedrock, scythe_build.LIFE)[:2])
        cache.mkdir(parents=True, exist_ok=True)
        kept.write_bytes(pickle.dumps(baked))
    java.update(baked[1])
    f = Path(__file__).resolve().parents[2] / "HEL-Weapons" / "src" / "main" / "resources" / "scythe_java.json"
    f.write_text(json.dumps(baked[2], separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")


def leek_v2(bedrock: dict[str, bytes], java: dict[str, bytes], cache: Path):
    """ducky's leek V2 (Kyle + ducky 2026-12-24, leek_v2/): held leek, Quaver, hologram, body clips and effects. Both halves are
    built in processes of their own (their modules have the scythe's names) and kept while nothing they are made from changes."""
    import pickle
    import subprocess
    root = Path(__file__).resolve().parents[2]
    here, scythe = Path(__file__).resolve().parent / "leek_v2", Path(__file__).resolve().parent / "scythe_v2"
    cache.mkdir(parents=True, exist_ok=True)

    def kept(name, script, args, sources):
        key, f, mark = sha1(b"".join(p.read_bytes() for p in sources)), cache / f"{name}.pickle", cache / f"{name}.key"
        if not (f.exists() and mark.exists() and mark.read_text() == key):
            mark.unlink(missing_ok=True)
            subprocess.run([sys.executable, str(here / script), *map(str, args), str(f)], check=True)
            mark.write_text(key)
        return f
    made_of = sorted(p for p in here.rglob("*") if p.is_file() and "__pycache__" not in p.parts and p.suffix in (".py", ".json", ".csv", ".png", ".bbmodel")
                     and p.name not in ("leek_java.py", "leek_hand.py", "client_data.py", "look.py"))
    b = kept("leek-v2", "leek_build.py", [], made_of)
    j = kept("leek-java", "leek_java.py", [b], [b, here / "leek_java.py", here / "leek_hand.py", *(scythe / f for f in ("java_bake.py", "view.py", "view_rig.py", "molang.py", "core.py"))])
    made = pickle.loads(b.read_bytes())
    for p, body in made["bedrock"].items():
        if p in bedrock:                                         # the shared list of body clips
            d = json.loads(bedrock[p])
            d["animations"].update(json.loads(body)["animations"])
            body = dumps(d)
        bedrock[p] = body
    it = json.loads(bedrock["textures/item_texture.json"])
    for f in ("leek", "aura"):
        for name in (f, f + "_v2"):
            it["texture_data"][f"hel_weapons.ducky_{name}"] = {"textures": f"textures/items/hel_weapons/ducky/{f}_v2"}
        del bedrock[f"textures/items/hel_weapons/ducky/{f}.png"]
        for p in [p for p in java if p.startswith((f"assets/hel_weapons/textures/item/ducky/{f}.", f"assets/hel_weapons/models/item/ducky/{f}."))]:
            del java[p]
    bedrock["textures/item_texture.json"] = dumps(it)
    files, table, _ = pickle.loads(j.read_bytes())
    java.update(files)
    for f in ("leek", "aura"):
        java[f"assets/hel_weapons/items/ducky_{f}.json"] = java[f"assets/hel_weapons/items/ducky_{f}_v2.json"]
    f = root / "HEL-Weapons" / "src" / "main" / "resources" / "leek_java.json"
    f.write_text(json.dumps(table, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")
    for module in ("HEL-Weapons", "HEL-WeaponsExt"):
        f = root / module / "src" / "test" / "resources" / "leek_fx.txt"
        f.write_text("".join(f"{n} {'-' if t is None else format(t, 'g')}\n" for n, t in sorted(made["life"].items())), encoding="utf-8", newline="\n")
    f = root / "HEL-Weapons" / "src" / "test" / "resources" / "leek_clips.txt"
    f.write_text("".join(" ".join(map(str, c)) + "\n" for c in made["clips"]), encoding="utf-8", newline="\n")


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--bedrock-src", type=Path, default=SPIKE / "tf-streaks" / "HEL-Spike.mcpack")
    ap.add_argument("--java-src", type=Path, default=SPIKE / "HoEL-Dev-Spike.zip")
    ap.add_argument("--out", type=Path, default=Path(__file__).resolve().parents[2] / "build" / "weapons-packs")
    ap.add_argument("--display-name", default="Eclipse Scythe")
    a = ap.parse_args(argv)

    report = {"sources": {}}
    for p in (a.bedrock_src, a.java_src):
        h = sha1(p.read_bytes())
        report["sources"][str(p)] = {"sha1": h, "approved": APPROVED.get(p.name) == h}
        if APPROVED.get(p.name) != h:
            print(f"WARNING: {p.name} is not the approved spike build ({h})", file=sys.stderr)

    bedrock = port_bedrock(a.bedrock_src)
    umbra_hud(bedrock)
    add_swing_left(bedrock)
    pact_fx(bedrock)
    skill_button(bedrock)
    veil_fx(bedrock)
    hook_chain_fx(bedrock)
    crescent_streak_fx(bedrock)
    crescent_ribbon_fx(bedrock)
    java = port_java(a.java_src)
    java_blood_fx(java)
    narashi_staff(bedrock, java)
    narashi_fx(bedrock)
    narashi_java_fx(java)
    narashi3d_fx(bedrock, java)
    void_fx(bedrock, java)
    rift_fx(bedrock)
    ducky_fx(bedrock, java)
    ducky3d_fx(bedrock, java)
    hadal_fx(bedrock, java)
    leek_giant_fx(bedrock)
    cutout_effect_entities(bedrock)
    kyuti_fx(bedrock, java)
    kyuti_hud(bedrock)
    scythe3d(bedrock, java)
    maw_fx(bedrock, java)
    body_clips(bedrock)
    scythe_v2(bedrock, java, a.out)
    leek_v2(bedrock, java, a.out)
    hadal_charge_font(java)
    b_problems, defined = validate_bedrock(bedrock)
    j_problems = validate_java(java)
    problems = b_problems + j_problems
    if problems:
        print("\n".join(problems), file=sys.stderr)
        raise SystemExit(f"{len(problems)} problem(s); nothing written")

    a.out.mkdir(parents=True, exist_ok=True)
    report["bedrock"] = {"file": "HEL-Weapons.mcpack", "sha1": write_zip(a.out / "HEL-Weapons.mcpack", bedrock),
                         "version": BEDROCK_VERSION, "files": len(bedrock), "defined": defined,
                         "entities": sorted(json.loads(b)["minecraft:client_entity"]["description"]["identifier"]
                                            for p, b in bedrock.items() if p.startswith("entity/")),
                         "particles": sorted(p for p in bedrock if p.startswith("particles/"))}
    report["java"] = {"file": "HEL-Weapons-Java.zip", "sha1": write_zip(a.out / "HEL-Weapons-Java.zip", java),
                      "files": len(java), "items": sorted(p for p in java if p.startswith("assets/hel_weapons/items/"))}
    (a.out / "hel_weapons.json").write_text(json.dumps(geyser_mapping(a.display_name), indent=1), encoding="utf-8")
    (a.out / "hadal_knell.json").write_text(json.dumps(hadal_mapping(), indent=1), encoding="utf-8")
    (a.out / "ducky_leek.json").write_text(json.dumps(ducky_mapping(), indent=1), encoding="utf-8")
    (a.out / "kyuti_staff.json").write_text(json.dumps(kyuti_mapping(), indent=1), encoding="utf-8")
    (a.out / "narashi_staff.json").write_text(json.dumps(narashi_mapping(), indent=1), encoding="utf-8")
    (a.out / "port-validation.json").write_text(json.dumps(report, indent=1), encoding="utf-8")
    print(f"Bedrock {report['bedrock']['sha1']} ({len(bedrock)} files), Java {report['java']['sha1']} ({len(java)} files) -> {a.out}")


if __name__ == "__main__":
    main()
