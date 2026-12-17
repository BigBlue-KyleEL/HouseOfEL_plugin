# Moving the weapons to live (plan 2026-12-17)

Kyle 2026-12-17: test on the live server from now on, so the members see him online, can try things and give feedback
directly. Dev stays a quick gate (build + self-test + a 5-minute look) before each live update. This replaces the
2026-11-06 readiness plan, which was never carried out.

**Bundle:** `D:\Projects\House of EL\Live Backups\deploy-bundle\weapons-all-20261217\` (built from `narashi-round2`
`55ca598`: all five weapons, pack 1.0.44). `manifest.csv` = every file with its SHA-256.

## Checked on live 2026-12-17 (read-only SFTP, nothing changed)
- Paper 26.3 #249, the same `server.jar` as dev. Citizens, LuckPerms, FAWE, WorldGuard, BetterModel, Geyser,
  Floodgate: the same versions as dev, except Geyser (below).
- **HEL-Core on live already has the sub-command hook** `/hel weapon` needs (`registerSubcommand`, built 2026-11-20
  from the weapons commit). HEL-Core, HEL-Builder, HEL-Blueprint and the rest stay as they are.
- **Geyser:** live b1332 (2026-12-10), dev b1333. The Bedrock effects extension was built against live's own jar:
  it compiles. Geyser is not touched.
- **Nothing of HEL-Weapons is on live yet**, so every file in the bundle is NEW; nothing on live is replaced.
- Main resource pack stays (`resource-pack-v0.6.0`, required). The weapons' Java pack is a second pack on top, Java only.
- `allow-flight=true` on live (needed by Hadal Knell's ride and Narashi's lift anyway).
- Recent players: BigBlue0527 + .KyleEL9084 (Kyle), .miriyokuu, .Narashi12, .CutieCorgi0210, WastedVirus, .FalapaDieu.

## Live settings (in the bundle's `plugins/HEL-Weapons/config.yml`)
| Setting | Live | Why |
|---|---|---|
| `java-pack.url` | GitHub release `weapons-pack-v1.0.44` (SHA-1 `2d694c85...`) | no port opened on the host |
| `java-pack.self-host.enabled` | false | |
| `debug.self-tests` | false | the self-tests spawn mobs and place blocks above spawn |
| `threat.enabled` | false | changes how every mob picks targets; not tested yet (checklist part t) |
| everything else | as on dev | |

## Steps
1. **Kyle:** decide the open points.
2. **Claude, with Kyle's go:** publish the Java pack as GitHub release `weapons-pack-v1.0.44` (`--latest=false`, so
   the resource pack stays "latest"), download it from the public link, check the SHA-1.
3. **Claude:** upload the bundle (`upload.winscp`, new files only) while live keeps running: plugins load at start, so
   nothing changes until the restart. Then `readback.winscp` and compare every SHA-256 with `manifest.csv`.
4. **Kyle:** restart live from the UltraServers panel when nobody is mid-build (warn the members first). Bedrock
   players download a 21 MB pack on their next join (warn anyone on mobile data).
5. **Claude:** read the boot log over SFTP: no ERROR from HEL-Weapons, `Registered 80 custom entities`,
   `[pack] Java weapon pack 2d694c85... at https://github.com/...`, Geyser's custom item count up.
6. **Kyle, panel console:** `lp user BigBlue0527 permission set houseofel.weapons.admin true` (and the same for
   `.KyleEL9084` if wanted), then give the weapons:
   `hel weapon give .miriyokuu miriyoku_scythe` · `hel weapon give .Narashi12 narashi_staff` ·
   `hel weapon give <ducky> ducky_leek` · `hel weapon give BigBlue0527 hadal_knell` ·
   `hel weapon give .CutieCorgi0210 kyuti_staff`
7. **Everyone plays.** Notes keep going into the checklist page (Kyle), or to Kyle directly (members).

## Later live updates (the new routine)
Build -> dev self-test -> Kyle's 5-minute look on dev -> upload the changed files (jar / packs) -> restart at a quiet
moment -> boot-log check. One update a day at most, except for fixes of something broken.

## Rollback (anytime, then restart)
`rollback.winscp` moves every added file (list: `added-files.txt`) and the HEL-Weapons data folder to
`/plugins/_rolled-back-weapons/` (kept, not deleted). Nothing else on live was changed, so that is all. Weapon items
already handed out turn into their plain base items (netherite hoe, blaze rod, ...) while HEL-Weapons is gone, and come
back as weapons if it returns. Narashi's lift rafts are barrier blocks that HEL-Weapons clears itself: roll back when
no lift is up.

## Not in this move
- **Quests + Story (HEL-Quests):** the quest givers are Citizens NPCs that must first be made on live, and the
  checklist's quest part hasn't been played yet. A separate step.
- **Client mod 0.3.7 for Java members:** the weapons work without it (fewer animations, no Hadal hold-to-spin,
  no Eclipse aura on Java). Kyle has it. The members' modpack is a later step.
- Merging `narashi-round2` into `dev` / `main`: unchanged decision, Kyle's call; live runs the tested branch build.
