# HEL-BlueprintExt

Geyser extension half of the blueprint bridge. The Paper half is `../HEL-Blueprint`.
The two share no code; `plugins/HEL-Blueprint/active.json` and `views.json` are the whole contract.

Build (from the repo root): `.\gradlew.bat -p HEL-BlueprintExt build`
→ `HEL-BlueprintExt/build/libs/HEL-BlueprintExt-0.1.0-SNAPSHOT.jar`.
It compiles against the live Geyser jar (2.12.1-b1276 since 2026-10-29); pass `-PgeyserJar=<path>` if that moves.

## Install layout on a server

```
plugins/HEL-Blueprint-0.1.0-SNAPSHOT.jar
plugins/HEL-Blueprint/tiles.json                  (written on first start; edit per tile)
plugins/Geyser-Spigot/extensions/HEL-BlueprintExt-0.1.0-SNAPSHOT.jar
plugins/Geyser-Spigot/extensions/helblueprint/packs/<TileId>.blueprint.mcpack
plugins/Geyser-Spigot/extensions/helblueprint/slot-packs/                 (made by the extension, full and slim; safe to delete)
```

Do **not** put the blueprint packs in Geyser's global `packs/` folder: this extension adds the packs of
the active tiles (and only those) to each Bedrock session when it loads its packs.

Optional `extensions/helblueprint/config.properties`:
- `active-file=<absolute path>` if `plugins/HEL-Blueprint/active.json` can't be found by walking up from the extension's folder;
- `slot-pool-size=<n>` (default 32, read at startup): how many blueprint entities to register. Keep it equal to
  `slot-pool-size` in HEL-Blueprint's `config.yml`;
- `skip-devices=<names>` (default `Switch`): devices that get no blueprint packs or holograms, comma separated, as
  Geyser `BedrockPlatform` names or their display names (`NX`/`Switch`, `GOOGLE`/`Android`, `IOS`, `UWP`/`Windows`,
  `XBOX`, `PS4`, ...). Empty = nobody. Keep it equal to `skip-devices` in HEL-Blueprint's `config.yml`, which hides the
  carriers, markers, wrong-block outlines and controls from the same players;
- `skip-players=<names>` (default empty, for testing): Bedrock names that are always skipped, whatever the device. Also
  set it in HEL-Blueprint's `config.yml`;
- `skip-allow-tiles=<ids>` (default empty): the blueprints skipped players do get while they're active, always as slim
  packs (nothing at all if the slim copy can't be made). Tile ids separated by `|`, because ids are build names and can
  hold spaces, commas and apostrophes: `skip-allow-tiles=NightShade Spore|Witch's Reach`. No quotes; capitals don't
  matter; save the file as UTF-8. Also set it in HEL-Blueprint's `config.yml` (a list there);
- `slim-devices=<names>` (default `NX`): devices that get slim packs, if they aren't skipped. Empty = nobody;
- `slim-players=<names>` (default empty, for testing): Bedrock names that always get slim packs, whatever the device.

All of it is read at startup only.

## Slim packs

Used for `skip-allow-tiles`, and for `slim-devices` / `slim-players` that aren't skipped; with the default settings
nobody gets them. A slim pack is a slot copy with 3 hologram opacity textures instead of 7 and without the layer
diagrams (`SlimPack`), which only HoloPrint's own info screen in the pause menu shows; that screen keeps the rest. The render controller's 7-entry
texture array stays 7 long but repeats the kept textures, so `houseofel:opacity` 0..6 still works: 0-2 draw 50%,
3-5 draw 80% (the default, 4) and 6 draws 100%. The server, the menus and `views.json` don't know about it. Slim copies
have their own UUIDs and are cached in `slot-packs/` as `<pack>.slim<slot>.<hash>.mcpack`. A pack wired differently
isn't slimmed; those players get the full copy and the log says so.

## Flow

1. Kyle shares tiles (e.g. `SnowyIsland_A2_T01` and `_T02`) in Litematica → SyncmaticaPaper writes `placements.json`.
2. HEL-Blueprint (2 s poll) matches each `display_name` to a tile in `tiles.json`. **Every** shared tile is
   active at once (duplicates of a tile count as one): each gets its own hidden, non-persistent `text_display`
   (tag `hel_blueprint_carrier`) at its centre, listed in `active.json`
   (`{"tiles": [{"tile", "pack", "packUuid", "carrierUuid", "since", "slot"}, ...]}`), shown to Bedrock players only.
   Each tile gets a **slot** (the lowest free one, kept while it stays active and across restarts). When all
   `slot-pool-size` slots are taken, admins are warned and the extra tile isn't shown until one frees up.
   Online Bedrock players who don't have that pack yet are told once: "New blueprint: <name> — rejoin to see it."
3. On rejoin, `SessionLoadResourcePacksEvent` adds every active tile's pack **as its slot's copy**, and
   `ServerSpawnEntityEvent` turns each carrier into `houseofel:blueprint_<slot>`. Each pack's hologram is
   coordinate-locked to its tile origin. The total pack size sent is logged per session.

   Why slots: every blueprint pack defines the same client entity and the same HoloPrint ids, and Bedrock keeps
   only one pack's definition of each, so with two packs every carrier drew one tile's hologram (2026-11-20).
   Geyser only registers entities at startup, so the extension registers a fixed pool
   `houseofel:blueprint_0 .. _<n-1>` (plus plain `houseofel:blueprint` for an older plugin without slots) and
   rewrites each pack per slot (`PackRewriter`): the entity becomes `houseofel:blueprint_<slot>`; every defined
   `geometry.holoprint.*`, `animation.holoprint.*`, `controller.animation.holoprint.*`,
   `controller.render.holoprint.*` and `holoprint:*` particle gets `_s<slot>`; the per-structure textures
   (`textures/holoprint/entity/*`) move to `textures/holoprint/entity/s<slot>/`; files that define renamed ids get
   `_s<slot>` in their path; every reference is updated; the manifest gets UUIDs derived from (pack UUID, slot).
   Shared ids stay as they are (`animation.armor_stand.*`, `controller.render.player.*`, materials,
   `geometry.houseofel.blueprint_empty`). Copies are cached in `slot-packs/`, keyed by pack file + mtime + size +
   slot, and built a few seconds after a tile becomes active. A session that doesn't have a tile's copy in that
   slot (the tile came after they joined) keeps the invisible stand-in until they rejoin, instead of drawing
   another tile's hologram.

   Check a pack: `.\gradlew.bat -p HEL-BlueprintExt test --tests *realPack* -PrealPack=<path to .mcpack>`.
4. Unshare a tile (its last placement) → its carrier is removed and it leaves `active.json`; Bedrock players are told.
5. `tiles.json` is re-read whenever its modified time changes (same 2 s poll), so a tile the share-sync watcher
   adds activates by itself if it's already shared. `/blueprint reload` and `/blueprint status` also work from
   the console.

The old single-tile `active.json` (`{"tile": ..., "pack": ...}` at the top level) is still read by both halves.

## Hologram controls (Bedrock, per player)

The pack's HoloPrint script is rewritten by `tools/holoprint/flatten-pack.py` (default `--controls server`) to
read four entity properties this extension registers on every blueprint entity (each slot, and the plain one):
`houseofel:layer` (0..383, from the tile's bottom), `houseofel:layer_mode` (0 all, 1 only this layer,
2 this layer and below), `houseofel:opacity` (0..6 = 40%..100%) and `houseofel:visible`.

HEL-Blueprint writes each Bedrock player's choice (from `/blueprint`, its tap menu or the control items) to
`plugins/HEL-Blueprint/views.json`. A control acts on the tile the player is inside, else the nearest active tile
in their world, and layers are clamped to that tile. Per-tile views sit under `"tiles"` in the player's entry; the
top-level fields are their base view for tiles they haven't touched (and the whole view from before multi-tile).
This extension polls the file every 250 ms and updates only that player's own copy of each carrier, so every
builder has their own view of each tile. A copy that (re)spawns gets the player's view straight away.
Packs built with `--controls holoprint` keep HoloPrint's own (hit-the-entity) controls, which never fire on our hitbox-less carrier.

