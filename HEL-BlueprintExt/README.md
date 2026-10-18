# HEL-BlueprintExt

Geyser extension half of the blueprint bridge. The Paper half is `../HEL-Blueprint`.
The two share no code; `plugins/HEL-Blueprint/active.json` is the whole contract.

Build (from the repo root): `.\gradlew.bat -p HEL-BlueprintExt build`
→ `HEL-BlueprintExt/build/libs/HEL-BlueprintExt-0.1.0-SNAPSHOT.jar`.
It compiles against the live Geyser jar (2.11.3-b1247); pass `-PgeyserJar=<path>` if that moves.

## Install layout on a server

```
plugins/HEL-Blueprint-0.1.0-SNAPSHOT.jar
plugins/HEL-Blueprint/tiles.json                  (written on first start; edit per tile)
plugins/Geyser-Spigot/extensions/HEL-BlueprintExt-0.1.0-SNAPSHOT.jar
plugins/Geyser-Spigot/extensions/helblueprint/packs/<TileId>.blueprint.mcpack
```

Do **not** put the blueprint packs in Geyser's global `packs/` folder: this extension adds only the
active tile's pack to each Bedrock session when it loads its packs.

Optional `extensions/helblueprint/config.properties` with `active-file=<absolute path>` if
`plugins/HEL-Blueprint/active.json` can't be found by walking up from the extension's folder.

## Flow

1. Kyle shares `SnowyIsland_A2_T01` in Litematica → SyncmaticaPaper writes `placements.json`.
2. HEL-Blueprint (2 s poll) matches `display_name` to a tile in `tiles.json`, spawns a hidden,
   non-persistent `text_display` (tag `hel_blueprint_carrier`) at the tile centre, writes
   `active.json`, then shows the carrier to Bedrock players only and tells them to rejoin.
3. On rejoin, `SessionLoadResourcePacksEvent` adds the tile's pack; `ServerSpawnEntityEvent`
   turns the carrier into `houseofel:blueprint`. The pack's hologram is coordinate-locked to the tile origin.
4. Unshare → carrier removed, `active.json` nulls, Bedrock players told it was taken down.
