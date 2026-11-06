# Port: miriyoku's normal attack + the weapon engine (2026-11-04)

**Branch `dev`, code commit `2b76c89`.** Dev server and Kyle's dev client profile only. Nothing on `main` or the live
server, and no merge.

## Status: BUILT, DEPLOYED ON DEV, NOT YET SEEN IN-GAME

| | Built | Tests | Loaded on dev (log-checked) | Seen in-game |
|---|---|---|---|---|
| HEL-Weapons plugin (engine + Reaping Arc) | ✅ | ✅ 18 | ✅ "2-hit Reaping Arc" | ❓ |
| `/hel weapon` via HEL-Core | ✅ | — | ✅ console usage/errors answered over RCON | ❓ give/form not run (nobody online) |
| HEL-WeaponsExt (Bedrock drawing) | ✅ | ✅ 3 | ✅ 12 entities registered, hooked to HEL-Weapons | ❓ |
| Bedrock pack HEL-Weapons.mcpack 1.0.0 | ✅ | ✅ port validation | ✅ Geyser 26 → 28 custom items | ❓ |
| Java pack HEL-Weapons-Java.zip | ✅ | ✅ port validation | ✅ served on :8767 (HTTP 200, sha1 matches) | ❓ |
| House of EL client mod 0.2.0 (merged) | ✅ | build only | ✅ in `Voxyris (1)` | ❓ never launched |
| `.mrpack` | ✅ | — | — | ❓ not imported |

Full build is green: 422 tests passed (HEL-Weapons 18, HEL-WeaponsExt 3, Builder 318, Blueprint 56, Core 12,
BlueprintExt 12) plus the 9 holoprint pack-tool tests. No ERROR lines in the dev server boot log.

## What was built

### 1. Weapon engine: `HEL-Weapons` (new root module)
- **Registries:** `WeaponRegistry` holds id, owner, forms and skills. `SkillRegistry` holds skills tagged with `SkillTag` DAMAGE / UTILITY / SUPPORT / CONTROL / TANK. Reaping Arc is skill `reaping_arc` [DAMAGE].
- **Weapon items** (`WeaponItems`):
  - Identified only by PDC keys `hel_weapons:weapon_id` and `hel_weapons:form`, never by name or lore.
  - The base item is a netherite hoe with item_model `hel_weapons:miriyoku_scythe_normal` or `_eclipse`.
  - Hover text "Eclipse Scythe" and a placeholder tagline, both set in config. The item is unbreakable and its attributes are hidden.
- **Command:** `/hel weapon give <player> <weapon_id>` (console or admin). `/hel weapon form <normal|eclipse> [player]` is TEST ONLY. `/hel weapon info [player]`.
  - Permission: `houseofel.weapons.admin` (default false), on top of `houseofel.hel.use` for players.
  - `/hel` stays HEL-Core's command. The new `HELCore#registerSubcommand` lets HEL-Weapons own the `weapon` sub-command, with tab completion.
- **Per-player state** (`PlayerWeaponState`), all held in Java; Denizen stores no weapon state:
  - the swing queue and combo step (`SwingClock`);
  - click debounce;
  - skill cooldowns (`Cooldowns`, ready for the next skill);
  - Umbra (`UmbraMeter`). Umbra shows on the action bar once a second while the weapon is held, and is saved in the player's data (`hel_weapons:umbra`).
- **Shared target filter** (`Sweep` + `TargetKind`):
  - Hits hostile mobs (Bukkit `Enemy`) and the neutral mobs listed in config.
  - Never hits players, tamed pets (anyone's), villagers, wandering traders, armor stands, Citizens NPCs (`hasMetadata("NPC")`, which covers Helper NPCs), or anything tagged `hel_weapons_protected`.
  - Passive mobs are off by default.
  - Damage goes through `LivingEntity#damage`, so WorldGuard and region rules still apply.
- **Timing, input and limits:**
  - Hit timing is set separately for Java and Bedrock attackers (`HitTiming`).
  - Bedrock double-tap debounce, plus "a swing right after a right-click or long-press is not an attack" (`ClickDebouncer`).
  - Effect cap per player and server-wide (`EffectCap`).
- **Modpack check** (`ModpackCheck`):
  - 8 s after a non-Floodgate player joins, if their client has not registered `houseofel:weapon`, they get a gold chat message saying where to get the pack.
  - It never kicks.
  - The old spike mod (`hel:tp`) alone does not count as having the pack.
- **Java weapon pack** (`JavaPackService`): sent on join to Java players only, stacked on top of the server pack (`Player#addResourcePack`). It is served from `java-pack.url`, or by a built-in mini web server (dev: `http://192.168.1.52:8767/HEL-Weapons-Java.zip`).

### 2. The normal attack: Reaping Arc (`ReapingArc`)
- **Input and combo:**
  - Java left click or Bedrock tap swings, with or without a target (arm-swing event).
  - Hit 1 is the right horizontal slash, hit 2 the left. The combo resets to hit 1 after 1.5 s idle, measured from the end of the last swing.
  - A click during a swing queues one more swing. Further clicks are dropped. A swing lasts 1.5 s on Java and 0.69 s on Bedrock.
- **Damage:**
  - 7 for hit 1, 9 for hit 2, flat; not scaled by attack charge, unlike the spike.
  - Hits everything valid within 3.5 blocks in a 180° arc in front.
  - Vanilla hoe melee and sweep damage are cancelled, and so are tilling and block breaking.
- **Hit 2:** the wind gust. Knockback of 0.52 / 0.35 velocity, about 4 blocks (a simulation in the tests checks this), plus the wind-burst sound and a vanilla gust puff.
- **Umbra:** +4 per swing that hits at least one target, capped at 100.
- **Eclipse form:** uses the bigger Eclipse slash art. Damage and reach are the same as Normal by default (both in config).
- **`/hel weapon form eclipse|normal`:** swaps the held item's form and plays the approved transform:
  - Bedrock gets the `tf_*` particles. Java gets the client mod's pull-in, burst and ring.
  - At the release (tick 41), four big Eclipse slashes fire at 90° steps on both platforms, plus a **360° AOE at 5 damage within 9.2 blocks**, using the same filter.
- **Third-person animation state machine** (`ThirdPerson`), same behaviour as the spike:
  - unsheathe → ready → swing → (6 s calm) → sheathe → relaxed → off.
  - Bedrock viewers get Kyle's clips; Java viewers get the clip name over `houseofel:weapon`.

### 3. Visuals (new identifiers; every spike file untouched)
- **Packs** come from `tools/weapons/port_spike_packs.py`:
  - It reads the approved spike packs (Bedrock 1.0.77 `a25054c5…`, Java `1d5218d2…`; both hashes checked).
  - It copies only the files the approved scythes, slashes, smear, clips and transform particles actually reference, and renames every identifier.
  - It fails if any spike identifier or a dangling geometry, animation, render-controller or texture reference is left.
  - The art is byte-identical to the spike's.
- **Hit sparks (new, crisp style).** The spike's soft dots are not ported.
  - Bedrock: `hel_weapons:hit_spark` (Normal: white-hot → crimson → near-black) and `hit_spark_e` (violet-white → deep crimson-violet → near-black). Both are built on the approved transform-burst pixel: hard pixels that shrink in 3 steps, fall, and are gone in about 0.3 s.
  - Java: the client mod draws the same ramps.
- **Slash directions per viewer platform:**
  - Java viewers see Better Combat's `two_handed_slash_horizontal_right` (its own description: "right to left") then `_left` ("left to right"). They get slash pose 1 (forehand) then pose 2 (backhand).
  - Bedrock viewers see Kyle's clips. **Only one third-person swing clip exists** (`Miriyoku-ThirdPerson-Swing.bbmodel`: idle_relaxed, unsheathe, idle_ready, swing, sheathe; there is no left/right pair and no 3-direction set). Both hits therefore play `swing`, which goes right → left, and both use the forehand slash so the slash matches the swing.
  - The first-person `Eclipse-FirstPerson-Swing.bbmodel` does have forehand and backhand, but it is first-person only and custom first-person is off. It is not used.
- **Java ribbon/smear placement:** ported as-is (`SlashFx`):
  - item_display at the player's feet, client-interpolated turn-in, one texture stage per tick;
  - 1.3× reach scale, pose table from the spike.
- **Bedrock** (`HEL-WeaponsExt`): a hidden text_display carrier is swapped for `hel_weapons:slash_N[e]` / `smear_N[e]`. Kyle's clips are sent with AnimateEntityPacket and pack particles with SpawnParticleEffectPacket.
  - Both packets go through the internal `GeyserSession#sendUpstreamPacket`, checked with `javap` against **Geyser-Spigot 2.12.1-b1276**. The dev and live servers run the identical jar (sha1 `4cea2e92f5ef302160c90ef09a7633c607e2f1d4`), and the extension compiles against it.
  - The spawn swap uses the parent-class methods `definition` / `preSpawnConsumer`, as HEL-BlueprintExt does.
  - Contract with HEL-Weapons: the in-process Bukkit `WeaponFxEvent`. The extension looks the class up by name and reads only a `Map` of plain JDK values. No shared code, and it reacts in the same tick.
- **Java client mod.** The spike's hel_tp 0.3.2 was **merged into the existing `fabric/` House of EL mod** (mod id `houseofel-gui`, now named "House of EL", version 0.2.0), so the family installs one House of EL mod. It keeps:
  - the PAL / Better Combat mapping (the server now picks right or left per combo step);
  - the per-frame hand-to-hand grip, with Kyle's tuned values as the defaults (`config/houseofel_grip.json`);
  - back carry when relaxed;
  - the Eclipse aura and the transform drawing;
  - plus the new hit sparks.

  It still understands the spike's `hel:tp` and the `hel_miriyoku:*` models, so the old `/spike` scythes keep animating on the dev server. The client command is now `/hoel` (style, grip).
  - **Cost of merging:** the House of EL mod now *requires* Player Animation Library. Nobody can run it alone any more; they need the modpack. That's fine because the pack is mandatory for Java players anyway.

### 4. Java modpack file
- **File:** `build/modpack/House-of-EL-0.2.0.mrpack` (sha1 `c6860c1df81a1ed139e0c2cc9efdb3a5f0e96bda`). It is built only and has not been sent to anyone. It is under `build/`, so it is not committed; rebuild it with `python tools/weapons/build_mrpack.py`.
- **Pinned in `tools/weapons/modpack.lock.json`:**
  - Minecraft 26.1.2, Fabric loader 0.19.3.
  - Every mod below is a Modrinth CDN download with its sha1 and sha512. Hashes were checked against the Modrinth API on 2026-11-04 and match Kyle's dev profile files exactly.
  - Fabric API 0.154.0+26.1.2.
  - Player Animation Library 1.2.8+mc.26.1.
  - Entity Player Compat 2.2.3. It **requires EMF**, so EMF 3.2.4 and ETF 7.1 are in the pack too.
  - Better Combat 3.2.2+26.1.2. It is a **download reference only, never included**. It requires Cloth Config, so Cloth Config 26.1.154 is in the pack too.
- The House of EL mod itself is in `overrides/mods/HoEL-Client-0.2.0.jar`.
- Fresh Animations and FA+Player are Kyle's own resource packs and are not part of the modpack.

## Identifiers
- **Items:** `hel_weapons:miriyoku_scythe_normal` and `hel_weapons:miriyoku_scythe_eclipse`. The same id is used for the Java item_model, the Bedrock item, the attachable and the icon `hel_weapons.miriyoku_scythe_*`.
- **PDC:** `hel_weapons:weapon_id`, `hel_weapons:form`, `hel_weapons:umbra`.
- **Bedrock:**
  - entities `hel_weapons:slash_{1,2,3}{,e}` and `hel_weapons:smear_{1,2,3}{,e}`;
  - geometry `geometry.hel_weapons.{miriyoku.*,slash_*,smear_*}`;
  - animations `animation.hel_weapons.{tp.*,miriyoku.*,slash_*,smear_*}`;
  - render controllers `controller.render.hel_weapons.{eclipse.scythe,eclipse.aura,slash,smear}`;
  - particles `hel_weapons:{tf_implode,tf_streaks,tf_burst,tf_ring,tf_fade,hit_spark,hit_spark_e}`.
  - Pack uuid `3f6c2a94-8d1e-4b7a-9c55-1e0b7d4a6f10` / `…6f11`.
- **Java:** `hel_weapons:fx/{slash,smear}_{arc,wide}_{n,e}_<stage>`; models under `hel_weapons:item/{miriyoku,fx}/…`.
- **Channel:** `houseofel:weapon` (op 1 = animation clip, op 2 = spark). PAL layer `houseofel:weapon`. House clips `houseofel:<clip>`.

## Files
- `HEL-Core/.../HELCore.java`: the sub-command registry.
- `HEL-Weapons/`:
  - `engine/`: pure logic, unit-tested;
  - Bukkit side: `HELWeapons`, `WeaponItems`, `WeaponCommand`, `ReapingArc`, `Sweep`, `ThirdPerson`, `EclipseTransform`, `CombatListener`, `ModpackCheck`, `JavaPackService`, `PlatformService`;
  - `fx/`: `SlashFx`, `BedrockFx`, `ClientChannel`, `WeaponFxEvent`;
  - `config.yml`, `plugin.yml`.
- `HEL-WeaponsExt/`: `HelWeaponsExtension`, `FxMessage`. It is a separate build: `gradlew -p HEL-WeaponsExt build`.
- `fabric/`:
  - `weapons/` (`WeaponClient`, `Grip`, `EclipseAura`, `Aura`, `EclipseTransform`, `WeaponModels`);
  - `mixin/` (`ItemInHandLayerMixin`, `AvatarRendererMixin`);
  - `houseofel.mixins.json`, `assets/houseofel/…`;
  - `libs/README.md`: PAL compile jars are local only and not committed, because mochafloats has no stated license.
- `tools/weapons/`: `port_spike_packs.py`, `build_mrpack.py`, `modpack.lock.json`.
- `CLAUDE.md`: module list and build lines.

## Config keys (`plugins/HEL-Weapons/config.yml`, defaults)
- `weapons.miriyoku_scythe`: `owner` miriyoku, `display-name` "Eclipse Scythe", `tagline` "Darkness that shelters.", `base-item` NETHERITE_HOE.
- `reaping-arc.hits`, one entry per hit:
  - hit 1: `{damage 7, knockback false, java-clip swing_right, bedrock-clip swing, java-slash 1, bedrock-slash 1}`
  - hit 2: `{damage 9, knockback true, java-clip swing_left, bedrock-clip swing, java-slash 2, bedrock-slash 1}`
- Other `reaping-arc` keys:

  | Key | Default |
  |---|---|
  | `combo-reset-ms` | 1500 |
  | `reach.normal` / `reach.eclipse` | 3.5 / 3.5 |
  | `arc-degrees` | 180 |
  | `height-below-eye` | 2.6 |
  | `height-above-eye` | 1.8 |
  | `hug-distance` | 0.8 |
  | `eclipse-damage-multiplier` | 1.0 |
  | `knockback.horizontal` | 0.52 |
  | `knockback.vertical` | 0.35 |

- `umbra`: `per-landed-swing` 4, `max` 100, `action-bar` true.
- `targets`:
  - `include-passive` false;
  - `neutral-types` BEE, WOLF, LLAMA, TRADER_LLAMA, PANDA, POLAR_BEAR, DOLPHIN, GOAT, ENDERMAN, ZOMBIFIED_PIGLIN, PIGLIN, SPIDER, CAVE_SPIDER;
  - `protected-tag` hel_weapons_protected.
- `swing-length-ms`: java 1500, bedrock 690.
- `input`: `swing-dedupe-ms.java` 150, `swing-dedupe-ms.bedrock` 250, `ignore-swing-after-use-ms` 250.
- `timing`, in ms after the swing starts:

  | Attacker | damage | sound | Java viewers' slash | Bedrock viewers' slash |
  |---|---|---|---|---|
  | `java-attacker` | 500 | 500 | 500 | 300 |
  | `bedrock-attacker` | 400 | 300 | 0 | 300 |

- `effects`: `max-per-player` 3, `max-server` 24, `view-range` 48, `java-slash-reach-scale` 1.3, `ribbon-after-smear-ticks` 1, `hit-sparks` true.
- `eclipse-transform`: `aoe-damage` 5, `aoe-radius` 9.2, `release-ticks` 41.
- `third-person`: `draw-ms` 900, `sheathe-ms` 900, `calm-ms` 6000, `resend-ms` 2000.
- `modpack-check`: `enabled` true, `delay-seconds` 8, `download-url` "" (empty means the message says "ask Kyle for it"), `message`.
- `java-pack`: `enabled` true, `file` packs/HEL-Weapons-Java.zip, `url` "", `self-host.enabled` true, `self-host.port` 8767, `self-host.public-host` "" (**dev copy: 192.168.1.52**), `prompt` "", `required` false.

## Dev server changes (backups: `Local Dev Server 26.1.2/plugin-backups/weapons-port-20261104/`)

| File | Change |
|---|---|
| `plugins/HEL-Core-0.1.0-SNAPSHOT.jar` | replaced (sub-command registry). sha1 `361c203b…` → `953b725e…`; the old jar is backed up |
| `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` | new, `d059a640…` |
| `plugins/HEL-Weapons/config.yml` | new (shipped config with `public-host: "192.168.1.52"`) |
| `plugins/HEL-Weapons/packs/HEL-Weapons-Java.zip` | new, `5dcc1fce0a40b02951e78d3ad1bccf6ec42037f8` |
| `plugins/Geyser-Spigot/packs/HEL-Weapons.mcpack` | new, 1.0.0, `20c4d843e56fb4298f7ce3b33afdf30b561109bc` |
| `plugins/Geyser-Spigot/custom_mappings/hel_weapons.json` | new, `c9699428…` |
| `plugins/Geyser-Spigot/extensions/HEL-WeaponsExt-0.1.0-SNAPSHOT.jar` | new, `1e6bce02…` |
| LuckPerms (H2) | `houseofel.weapons.admin` and `houseofel.hel.use` set true on BigBlue0527 and on .KyleEL9084 (by UUID `00000000-0000-0000-0009-01f8b543efcf`) |

- **Restart:** the server restarted at 22:10 while RCON showed 0 players (both accounts had left by 21:11). Boot was clean: no ERROR lines.
- **Spike untouched:** the spike extension, bm-bridge, Denizen scripts and HEL-Spike.mcpack load as before.
- **Bedrock download size:** Bedrock players on dev now download both packs (HEL-Spike 29 MB and HEL-Weapons 21 MB).

**Client, `D:\ModrinthData\profiles\Voxyris (1)\mods`:**
- Removed `hel_tp-0.3.2.jar` (`a2bb16e9…`). The brief expected 0.3.1, but the profile already had 0.3.2, installed at 21:57.
- Removed `HoEL-GUI-0.1.0-SNAPSHOT.jar` (`78e850b4…`).
- Added `HoEL-Client-0.2.0.jar`.
- Both removed jars are backed up in `…/weapons-port-20261104/client-Voxyris(1)/`.
- There are no duplicate mod ids in the profile.
- The main `Voxyris` profile was not touched. It was running at the time and still has the old HoEL-GUI plus hel_tp 0.3.2.

**Rollback (server must be empty, or with Kyle's OK):**
1. Server files:
   - Copy the backed-up `HEL-Core-0.1.0-SNAPSHOT.jar` back into `plugins/`.
   - Delete `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` and `plugins/HEL-Weapons/`.
   - Delete `Geyser-Spigot/packs/HEL-Weapons.mcpack`, `custom_mappings/hel_weapons.json` and `extensions/HEL-WeaponsExt-0.1.0-SNAPSHOT.jar`.
2. Restart with `start-headless.ps1`.
3. Optional: `lp user <name|uuid> permission unset houseofel.weapons.admin`.
4. Client: delete `HoEL-Client-0.2.0.jar` and copy the two backed-up jars back into `Voxyris (1)/mods`.

## Versions
- Paper 26.1.2-74; Geyser-Spigot 2.12.1-b1276 (dev = live, same jar); Floodgate 2.2.5 b140; Citizens 2.0.43 b4231; Denizen 1.3.3-b7299; LuckPerms 5.5.65; JDK 25.0.4.
- Client: Fabric loader 0.19.3, Fabric API 0.154.0, plus the mods in the modpack list above.
- Builds: Loom 1.17-SNAPSHOT (`fabric/`); Gradle offline.

## Open issues / decisions to check with Kyle
1. **Bedrock hit 2 has no left-swing clip.** Bedrock viewers see the same right → left `swing` twice, with the forehand slash both times so the slash matches the swing. The spike drew a backhand ribbon on Bedrock hit 2; the rule "slash matches what that platform's viewers see" made me change it.
   - To restore the spike look, set `bedrock-slash: 2` on hit 2.
   - Better: Kyle makes a left-horizontal clip in Blockbench. Then set `bedrock-clip` and `bedrock-slash: 2`.
2. **What "Bedrock instant" means.** I kept the spike's approved Bedrock timing so the feel is unchanged: Bedrock viewers' slash and sound at 0.3 s, damage at 0.4 s (the blade cut of Kyle's 0.69 s clip). Java viewers see a Bedrock attacker's slash at once.
   - For truly instant, set `timing.bedrock-attacker.damage-ms` (and `sound-ms`) to 0.
3. **The cross-platform timing gap is still open** (as the brief says): Java attackers hit at 0.5 s, and Bedrock viewers see a Java attacker's swing clip end before the damage lands. It is configurable.
4. **Nothing has been seen in-game.**
   - The client mod has never been launched. Its mixins are the same code and targets as hel_tp 0.3.2, which ran in-game, but this jar was built by Loom instead of plain javac.
   - The hit sparks are new art.
5. **Damage is flat 7 / 9.** The spike scaled damage by attack charge.
6. **Eclipse reach is 3.5** (spike: 9.2), so the bigger Eclipse slash art reaches further than it hits. Real Eclipse Form rules come later.
7. **Excluded from the neutral list:** iron golems, snow golems and passive animals, as "friendly". The list is in config.
8. **`modpack-check.download-url` is empty.** Kyle decides where the .mrpack lives; the message says "ask Kyle for it" until then.
9. **Live server:** the self-hosted Java pack on port 8767 will likely need `java-pack.url` (an external host) on UltraServers.
10. **Not done, carried over from the spike:**
    - first-person aura and motes;
    - the Bedrock smear is not attached to the blade;
    - the Normal form has no aura;
    - the claw slash style was not ported (only the approved default, "single").
11. **Internal Geyser API.** `GeyserSession#sendUpstreamPacket` is internal. Re-check it with `javap` after any Geyser update.

## Test round 1 (2026-11-05, Kyle on the dev server)

**Kyle's results:**
- **Passed:**
  - Test 3: Bedrock taps.
  - Test 5: the Eclipse transform and back.
  - Test 8: the old spike commands.
- **Not run yet:** tests 2 (the full Java combo) and 6 (cross-view).
- **Skipped:** test 7 (joining without the mod).

**Three problems found and fixed, commit `1414d3b`:**
1. **The Java scythe showed as the magenta/black missing texture.** The weapons pack did load on join. Kyle then ran `/spike pack`, which uses `setResourcePack` and replaces every server pack, so the weapons pack was dropped.
   - Fix: when the client reports the weapons pack as DISCARDED, HEL-Weapons sends it again 2 s later.
2. **Helper NPCs took damage when aimed at directly.** The swings and the AOE already skipped them.
   - The Helpers wear BetterModel models: a click lands on the model's hitbox, and BetterModel forwards the hurt to the NPC.
   - Fix: any damage traced to a weapon holder, either as the direct attacker or as the damage source's causing entity, is cancelled for everything the filter protects.
   - **Confirmed by Kyle:** no Helper gets hit. The log shows 5 hits on Helper NPCs (VILLAGER / NPC), all CANCELLED.
3. **Mobs one block down in a hole could not be hit.** The sweep used a fixed band around the eye and measured to the mob's centre.
   - Fix: any part of the mob's body counts, and the band stretches with the player's pitch (+ sin(pitch) × reach below when looking down, above when looking up). The transform AOE stays level.
   - **Confirmed by Kyle:** mobs below now get hit.

**Also seen in the logs:**
- The scythe's own damage lands on zombies, endermen and creepers: 6.9 for hit 1 and 8.9 for hit 2 on a zombie (its armour takes a little off).
- Every plain vanilla click hit was cancelled.
- The modpack check reported HAS_MOD for BigBlue0527.

**Temporary:** the `[hit-debug]` log lines are still in. Remove them after the test round.

**Dev server:** HEL-Weapons was replaced twice, with the server empty both times. The previous jars are in `plugin-backups/weapons-port-20261104/` (`.v1` = the original port, `.v2` = with the pack re-send only).

## Round 2 (open items, 2026-11-06)

**Commits on `dev`:** `820e3c0` (left swing, sparks, Umbra cap), `1a9bf49` (crash-safe saves), plus the docs commit that
adds this section. Not merged or pushed. `main` and the live server were not touched.

### Seen in-game vs only built
**Nothing in this round has been seen in-game yet.** The dev server has had 0 players since the deploy.

| Change | Checked without playing | Seen in-game |
|---|---|---|
| Bedrock left swing | Tool comparison plus wireframe pictures. Through the cut (0.30 to 0.45 s) the blade is an exact mirror of Kyle's and moves left to right. The bake path reproduces the existing `swing` clip with a largest difference of 0.0 | ❓ |
| Bigger Bedrock sparks | The particles are in the pack, and tests confirm the config picks the right ids | ❓ |
| Umbra cap | Unit tests | ❓ |
| Crash-safe saves | 15 new tests, plus the real dev boot: all 11 broken files were quarantined with a warning, and the server started with no ERROR lines | Boot log only |

**Build:** root build green, 454 tests with 0 failures (Builder 333, Blueprint 56, Travel 29, Weapons 24, Core 12).
`HEL-WeaponsExt` and `HEL-BlueprintExt` builds are up to date and green. Neither extension's code changed.

### 1. Bedrock left swing (draft for Kyle's approval)
- **New file:** `spikes/weapon-visuals/scythe-textured-v5/Miriyoku-ThirdPerson-Swing-LEFT-DRAFT.bbmodel`, clip
  `animation.miriyoku.tp.swing_left`. Kyle's original file was not edited. The tool that made the draft is
  `tools/weapons/make_swing_left.py`, and it refuses to overwrite the draft without `--force`.
- **How it's mirrored:** body and arms are mirrored with left and right arm swapped. The scythe's flat plane is also
  flipped, so the blade leads the swing instead of trailing it.
- **Start and end:** the clip starts and ends on the real ready pose, so hit 1 and hit 2 chain without a jump. The moves
  into and out of the cut are new, not mirrored: the scythe takes the shortest turn, so it lifts higher on the way into
  the wind-up and on the way back than a strict mirror would. Check these two moments first.
- **Timing:** unchanged, 0.69 s long with the same cut.
- **To tweak it:** open the draft file in Blockbench, edit `swing_left`, and save. Then run
  `python tools/weapons/port_spike_packs.py`, bump `BEDROCK_VERSION`, copy the pack to the dev server and restart. There
  is no separate export; the tool bakes the clip from the file. Kyle can also just save and ask Claude to do the rest.

### 2. Bedrock hit sparks
The original spark stays in the pack as `small`, and the new default is `large`. Colours are unchanged, and Java is
unchanged.

| Setting | Pixel size | Life (s) | Pixels (Normal / Eclipse) |
|---|---|---|---|
| `small` | 0.09 | 0.18 to 0.32 | 16 / 20 |
| `medium` | 0.13 | 0.22 to 0.36 | 18 / 22 |
| `large` (default) | 0.17 | 0.24 to 0.40 | 20 / 24 |

- **Style Guide:** `large` runs slightly past the guide's "about a third of a second", because Kyle asked for
  slightly longer-lived sparks. They still crumble in hard steps. `medium` stays closer to the guide.
- **Limit:** config picks one of these three sizes. The exact numbers are baked into the Bedrock pack (`SPARK_SIZES` in
  `port_spike_packs.py`), so changing them means a new pack version. Passing live numbers from config would need an
  untested packet feature, so I left it out.

### 3. Umbra cap (removed after Kyle's test, see below)
As first built: at most 3 mobs count per swing in both forms: Normal gains at most +12, Eclipse at most +1.5. The 2/s Eclipse drain is
unchanged.

### 4. Cofferdam save files
- **Cause (confirmed):** Windows logged an unexpected shutdown (events 41 and 6008) right after the files were written
  at 20:10:48 on 2026-11-05. The old code already swapped files safely, but never forced the data onto the disk first.
  The 11 files kept their size and lost their content.
- **Why all 11:** the old code rewrote every watch every 10 seconds.
- **What was lost:** the watches for 11 test dams, built by Horace for BigBlue0527 on the dev server. The dams are still
  in the world, and no in-progress job was lost (`jobs/` is empty). Only their automatic repair and draining stopped,
  plus any Helper credit those watches hadn't paid out yet. **Nothing needs restarting.**
- **How they were identified:** the logs show exactly 11 finished dams with a watch, and the largest file matches the
  largest dam. The files themselves are unreadable, so this is a strong match rather than a direct read.

| Finished | Blocks | Region |
|---|---|---|
| 09-30 15:46 | 131 | (8, 64, -225) to (3, 61, -221) |
| 09-30 16:11 | 95 | (8, 63, -227) to (3, 59, -233) |
| 10-01 10:23 | 242 | (14, 63, -253) to (7, 56, -242) |
| 10-01 11:01 | 371 | (18, 62, -267) to (6, 55, -256) |
| 10-01 11:34 | 137 | (15, 62, -274) to (9, 55, -271) |
| 10-01 11:45 | 79 | (20, 61, -279) to (16, 56, -282) |
| 10-01 11:48 | 77 | (26, 59, -274) to (29, 56, -278) |
| 10-01 12:51 | 53 | (-1, 60, -218) to (-2, 58, -214) |
| 10-01 13:03 | 151 | (-2, 59, -226) to (-9, 55, -221) |
| 10-01 13:15 | 226 | (6, 61, -251) to (-4, 55, -237) |
| 10-01 20:03 | 106 | (-24, 61, -238) to (-17, 56, -231) |

- **The fix (`SafeFiles`):** write a temp file, force it to disk, keep the last good save as `.bak`, then swap. A damaged
  file never replaces a good backup. On load, a damaged file falls back to the `.bak` with a clear warning. If there's no
  usable backup, it moves to `quarantine/` and the other saves still load.
- **Also covered:** job saves (`jobs/`) and the offline message queue. Helper levels and Toil are in SQLite and were not
  changed.
- **Less disk work:** the 10-second pass now only writes a watch when something other than its scan position changed.
  Shutdown still saves everything.
- **Broken files:** all 11 are kept in `plugins/HEL-Builder/cofferdam-watches/quarantine/`.

### 5. Live prerequisites (prepared only)
See `docs/LIVE-WEAPONS-READINESS.md`; the files are in `Live Backups/deploy-bundle/weapons-20261106/`.
- **Java weapon pack:** a second pack on GitHub Releases, not merged into the main pack.
- **Modpack:** a GitHub release, with `modpack-check.download-url` set in the bundle's config.
- **Geyser `enable-integrated-pack`:** `true` in the live backup from 2026-10-29.

### Config keys added (`plugins/HEL-Weapons/config.yml`)
| Key | Default | Meaning |
|---|---|---|
| `reaping-arc.bedrock-left-swing` | `true` | `false` puts Bedrock hit 2 back on the old single clip |
| `umbra.max-mobs-per-swing` | `0` (first built as `3`) | Mobs counted per swing, both forms; `0` = no cap |
| `effects.bedrock-hit-spark-size` | `large` | `small`, `medium` or `large` |

Hit 2's `bedrock-clip` is now `swing_left`.

### Dev server changes
**Backups:** `Local Dev Server 26.1.2/plugin-backups/weapons-round2-20261106/`

| File | Change |
|---|---|
| `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` | `ad63d623...` to `1c610942...` |
| `plugins/HEL-Builder-0.1.0-SNAPSHOT.jar` | `79f35d87...` to `82dafa46...` |
| `plugins/Geyser-Spigot/packs/HEL-Weapons.mcpack` | 1.0.7 `272014c5...` to 1.0.8 `1b44813f...` |
| `plugins/HEL-Weapons/config.yml` | Hit 2 clip plus the three keys above; the old copy is `HEL-Weapons-config.yml` in the backups |
| `plugins/HEL-Builder/cofferdam-watches/` | 11 broken files moved to `quarantine/` by the new code |

- **Restart:** the server was already down, so nobody was disconnected. Its log stops at 11:57 with no clean stop, and
  the PC did not reboot then, so the cause is unknown. It started at 16:07.
- **Not changed:** no client mods, and the Java pack is the same file (`5dcc1fce...`). `Voxyris (1)` needs nothing new.

**Rollback (server empty):** copy the three backed-up files and the config back to their places, then restart with
`start-headless.ps1`. The old HEL-Builder ignores the `quarantine` folder.

### Kyle's test results and changes after them (2026-11-06 evening)
- **Passed in-game:** the Bedrock left swing, the Bedrock hit sparks, and cross-view (each account watching the other).
- **Skipped by Kyle:** joining without the mod.
- **Umbra cap removed, this replaces section 3:** Kyle does not want a cap, so `umbra.max-mobs-per-swing` is now `0`. The
  setting and its code stay in case a cap is wanted later.
- **Eclipse refill raised:** `umbra.eclipse.per-mob` goes from 0.5 to 2, half of Normal's +4. The 2/s drain is unchanged.
- **Effect to check:** in Eclipse, one mob per swing now refills about 2.9 Umbra/s on Bedrock (0.69 s swing) against the
  2/s drain, so she stays in Eclipse while she keeps hitting anything. On Java (1.5 s swing), one mob gives about 1.3/s
  and two mobs are enough to hold it. This replaces the 0.5 from 2026-11-05. It does not change the planned Pact refill (1/3 of
  damage absorbed), which is a separate, unbuilt source of Umbra.

### Open issues
1. **Watches that never end (low priority, Kyle 2026-11-06).** The 11 watches were five weeks old, far past their 7
   in-game days, and the logs never show one ending. A watch can only end once its pending credit is paid out, and that
   needs its Helper to exist and still be a Groundworker, so this is the likely cause. It's unproven because the files
   are gone. Kyle's call: not an issue for now, since a dam that keeps staying dry does no harm. It may be worth a look
   at some point for other players.
2. **Spark numbers need a new pack to change** (see section 2).
3. **The new HEL-Core with live's older HEL-Builder is untested** (see the readiness doc).
4. **Why the dev server was down at 11:57 is unknown.** There was no reboot and no clean stop.
