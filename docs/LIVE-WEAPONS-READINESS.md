# Live weapons readiness (prepared 2026-11-06, nothing deployed)

**Status:** files are prepared, but nothing has been uploaded, published or merged. Going live is Kyle's call. Kyle's dev
tests passed on 2026-11-06, and he chose to skip the join-without-the-mod test, so it is not a requirement.

**Bundle:** `D:\Projects\House of EL\Live Backups\deploy-bundle\weapons-20261106\`. These jars were built from `dev`
with Kyle's no-cap and +2 Eclipse refill change. If `dev` changes before go-live, rebuild the bundle.

## Decisions

### Java weapon pack: host it as a second pack on GitHub Releases
- **Why not merge it into the main pack:**
  - The main pack is required for everyone, so a weapon change would mean a new required release and a new SHA-1 in
    `server.properties`.
  - A bad merge could break GUI and Helper art that already works on live.
- **Why a second pack is simpler:**
  - HEL-Weapons already stacks its pack on top of the server pack, and only for Java players.
  - The dev server already runs this stacking, with the pack served from a different address.
  - No port has to be opened on the host.
  - The pack can be updated or removed without touching the main pack.
- **Release:** tag `weapons-pack-v1.0.0`, file `HEL-Weapons-Java-1.0.0.zip`, SHA-1
  `5dcc1fce0a40b02951e78d3ad1bccf6ec42037f8`.
- **Config, already set in the bundle:** `java-pack.url` points at that release file and `java-pack.self-host.enabled`
  is `false`.
- **Keep a local copy too:** the plugin works out the SHA-1 from `plugins/HEL-Weapons/packs/HEL-Weapons-Java.zip`, so
  that file must be identical to the published one. Any new pack version needs a new release, the same new file on the
  server, and a matching `java-pack.url`.

### Modpack link: the same GitHub repo, as its own release
- **Release:** tag `client-modpack-v0.2.1`, file `House-of-EL-0.2.1.mrpack`, SHA-1
  `e5ce0e645664f7ff2ea88272c3a1607661eff7b4`.
- **Config, already set in the bundle:**
  `modpack-check.download-url: https://github.com/BigBlue-KyleEL/HouseOfEL_plugin/releases/download/client-modpack-v0.2.1/House-of-EL-0.2.1.mrpack`
- The client mod inside it is byte-identical to the one in `Voxyris (1)` (SHA-1 `f6fc76f9...`).
- The repo is public, so nobody needs a GitHub account to download it.

### Geyser `enable-integrated-pack`: already `true`, no change
Read from `deploy-bundle\geyser-2026-10-29\geyser-config.current.yml` and its `rollback\geyser-config.yml`. That backup
is from 2026-10-29, so confirm the value when downloading the rollback copies in step 4.

## Checked before go-live
- The live Geyser backup and the dev Geyser jar are the same file (SHA-1 `4cea2e92...`), so the extension's internal
  Geyser call was built against the right version. Check again if live's Geyser has changed since 2026-10-29.
- `main` has nothing that `dev` lacks (`dev..main` = 0 commits). `dev` is 49 commits ahead.

## Risks to decide or watch
1. **The merge is big.** `dev` to `main` brings 49 commits, not only the weapons.
2. **HEL-Core is shared.** `/hel weapon` needs the newer HEL-Core, and that build also has Pathfinder changes. **The
   mix of new HEL-Core and live's older HEL-Builder has not been tested.** Check the boot log and try the Helper menus
   in step 7, or deploy the matching HEL-Builder too.
3. **HEL-Builder is not in this bundle.** The crash-safe saves reach live only when HEL-Builder is next deployed.
4. **Bedrock download.** Every Bedrock player downloads a 21 MB pack on their next join, so warn anyone on mobile data.
5. **Java players need the modpack.** Without it they get the friendly message and the "Umbra x / 100" text, not a kick,
   but no weapon animations.

## Steps, in order

1. **Merge and rebuild (Kyle's go-ahead first).** Merge `dev` into `main`, build, and refresh the bundle's jars if
   anything changed.
2. **Publish the two GitHub releases**, from the bundle's `github-releases` folder:
   ```
   gh release create weapons-pack-v1.0.0 HEL-Weapons-Java-1.0.0.zip -R BigBlue-KyleEL/HouseOfEL_plugin --title "Weapons Java pack v1.0.0"
   gh release create client-modpack-v0.2.1 House-of-EL-0.2.1.mrpack -R BigBlue-KyleEL/HouseOfEL_plugin --title "House of EL client modpack v0.2.1"
   ```
   Both releases will show as newer than the resource pack release. The `server.properties` link names its tag directly,
   so the live pack is unaffected. Add `--latest=false` to keep `Resource Pack v0.5.0` marked as latest.
3. **Check the links.** Download both from the public URLs and confirm the SHA-1s above.
4. **Stop live with nobody online, then download rollback copies:** the current `plugins/HEL-Core-0.1.0-SNAPSHOT.jar`
   and `plugins/Geyser-Spigot/config.yml`.
5. **Upload the bundle's `plugins` folder**, keeping its paths:
   | File | Change |
   |---|---|
   | `plugins/HEL-Core-0.1.0-SNAPSHOT.jar` | replaces the live one |
   | `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` | new |
   | `plugins/HEL-Weapons/config.yml` | new, with the live links |
   | `plugins/HEL-Weapons/packs/HEL-Weapons-Java.zip` | new |
   | `plugins/Geyser-Spigot/packs/HEL-Weapons.mcpack` | new (1.0.8) |
   | `plugins/Geyser-Spigot/custom_mappings/hel_weapons.json` | new |
   | `plugins/Geyser-Spigot/extensions/HEL-WeaponsExt-0.1.0-SNAPSHOT.jar` | new |
6. **Start live and read the boot log.** Look for:
   - no ERROR lines
   - `HEL-Weapons enabled: 1 weapon(s), 1 skill(s), 2-hit Reaping Arc.`
   - `[pack] Java weapon pack 5dcc1fce... at https://github.com/...`
   - `Registered 12 custom entities` and `Listening to HEL-Weapons effects`
   - Geyser's custom item count going up by 2
7. **Test with Kyle's accounts before anyone else joins:**
   - Grant the admin permission:
     `lp user <name or uuid> permission set houseofel.weapons.admin true` and
     `lp user <name or uuid> permission set houseofel.hel.use true`
   - Run `/hel weapon give <player> miriyoku_scythe` from the console, then test on Java and Bedrock.
   - Open the Helper menus and start a small Helper job, because of risk 2.
8. **Hand the modpack link to Java players.** The handover moment for miriyoku is a separate decision.

## Rollback (server stopped)
1. Put the old `HEL-Core-0.1.0-SNAPSHOT.jar` back in `plugins/`.
2. Delete `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` and `plugins/HEL-Weapons/`.
3. Delete `plugins/Geyser-Spigot/packs/HEL-Weapons.mcpack`,
   `plugins/Geyser-Spigot/custom_mappings/hel_weapons.json` and
   `plugins/Geyser-Spigot/extensions/HEL-WeaponsExt-0.1.0-SNAPSHOT.jar`.
4. Start the server. `server.properties` and the main pack were never changed.
5. Optional: remove the LuckPerms permissions, and delete the two GitHub releases
   (`gh release delete <tag> -R BigBlue-KyleEL/HouseOfEL_plugin --cleanup-tag`).

A weapon item already handed out becomes a plain netherite hoe while HEL-Weapons is gone, so take it back first if
possible.
