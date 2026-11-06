# Pact: miriyoku's ally shield (2026-11-06)

**Branch `dev`, code commit `b59fcbe`.** Dev server and the `Voxyris (1)` client profile only. Nothing on `main` or the
live server. Nothing merged or pushed.

## Status: DEPLOYED ON DEV. TESTS 1-10 PASSED IN-GAME (2026-11-06); TABLET CHECK (11) LEFT FOR LIVE

Nothing here counts as working until Kyle plays it. "Checked" below means a test, the build or the boot log.

| Part | Built | Checked without playing | Seen in-game |
|---|---|---|---|
| Pact math (share, pool, floor, Umbra, range, causes) | ✅ | 21 unit tests | ❓ |
| Ally damage really drops by the spared amount, with armour | ✅ | 5 tests through Paper's real damage event (no armour, iron, full netherite + Protection + Resistance, absorption hearts) | ❓ |
| Her share, Umbra gain, auto-transform | ✅ | Unit tests for the numbers only | ❓ |
| Bind saved in her player data | ✅ | Round-trip test | ❓ relog not tried |
| `/hel weapon pact` | ✅ | Answers over RCON (usage text) | ❓ |
| Bedrock ally menu (sneak + tap) | ✅ | Build only | ❓ |
| Link cubes, Bedrock | ✅ | Pack validator; 24 entities registered on boot | ❓ |
| Link cubes, Java (client mod 0.2.2) | ✅ | Build only; mod never launched | ❓ |
| Absorb pulse, both platforms | ✅ | Build + pack validator | ❓ |

**Builds:** the root build is green with 0 failures (Builder 333, Blueprint 56, Weapons 53, Travel 29, Core 12, plus the
holoprint tool tests). `HEL-WeaponsExt` (5 tests) and `HEL-BlueprintExt` (12) are green. The client mod builds.
**Boot:** the dev server restarted at 18:40 with 0 players (checked over RCON). There are 0 ERROR lines and no
HEL-Weapons warnings. The log says `2 skill(s) ... Pact 25% / Eclipse pool 50% within 32 blocks` and
`Registered 24 custom entities (hel_weapons:slash_*, smear_*, pact_link_*)`.

## What was built

### The mechanic (as Kyle decided, all numbers in config)
- **Skill:** `pact`, tag SUPPORT, on the Eclipse Scythe next to `reaping_arc`.
- **Who is covered:**
  - Normal form: the one bound ally gets 25% off.
  - While she holds the Eclipse form, every other real player in range shares a 50% pool, split evenly.
  - "In range" means the same dimension and within 32 blocks.
  - Never herself, Citizens NPCs or non-players.
  - Single-ally Pact works with the scythe anywhere in her inventory. The pool needs the Eclipse form in her hand.
  - She must be online and alive.
- **Damage:**
  - Spared = the ally's final damage (after armour, enchantments, Resistance and blocking, before absorption hearts) x
    their share.
  - The ally's final damage drops by the whole spared amount. Their own absorption hearts still take their normal part
    of what's left.
  - She takes spared x 0.5, straight to absorption then health. There is no damage event, armour, knockback or death
    from it, and Pact and weapon logic don't run again. She gets the hurt flash and sound.
  - She never goes below 4 HP (2 hearts) from Pact. Near the floor she takes only the room left; spared shrinks to
    room / 0.5 and the ally takes the rest.
  - Cancelled hits are skipped, and so are VOID, KILL, SUICIDE, STARVATION and WORLD_BORDER.
  - One Pact per hit.
- **How it hooks in:** the ally's damage is lowered at HIGHEST priority. Her share, the Umbra and the pulse are applied
  at MONITOR, and only if nothing cancelled the hit in between.
- **Umbra:**
  - It comes from the full spared amount: x 4 in Normal, x 4 x 1/3 in Eclipse.
  - It uses the existing meter and form rules, so reaching 100 while holding Normal auto-transforms.
  - Umbra earned while the scythe is put away still counts. The form check runs the moment she takes the scythe out.
    This is the only change to how forms switch.
- **Bind:**
  - Saved as the ally's UUID in her player data (`hel_weapons:pact_ally`), so it survives relogs and restarts.
  - An offline or out-of-range ally keeps the bind; it just does nothing until they're back.

### Bedrock ally menu
- A Bedrock player holding the scythe who sneaks and taps gets a Floodgate form instead of a Reaping Arc swing.
- **Double opens:** the existing tap debounce (250 ms) still applies. On top of that, `pact.menu-cooldown-ms` (1000)
  and a "menu already open" flag stop a second menu.
- **The form:**
  - Title "Pact" and a short explanation.
  - The current ally, marked "(offline)" if they're away.
  - In Eclipse Form, a line saying everyone in range is covered right now.
  - One button per other online real player, sorted by name, plus "Remove Pact" when bound.
  - With nobody else online it says so and shows "Close".
- **Messages:**
  - She gets a chat line ("Pact bound to X." / "Pact removed.").
  - The ally gets "miriyoku's Pact shields you." once when bound, and "... no longer shields you." when removed or
    replaced. All texts are in config.
- Java holders' sneak + click is unchanged.

### Effects (Style Guide palette, crisp pixels only)
- **Link marker:** six chunky 3D void cubes on two counter-turning, tilted rings around the covered player.
  - Size and motion: 1/4-block cubes at 0.75 blocks out, each tumbling and bobbing a little. They stay on while the
    player is covered.
  - Colours: Normal is white-hot, crimson and near-black. Eclipse is near-black crimson with violet flecks.
  - Both platforms use the same 16x4 texture, made by `tools/weapons/make_pact_textures.py`.
  - Full-bright (like the slashes), so they read at night.
  - At most 6 covered players get cubes (`max-players`), nearest to her first.
  - **Bedrock:** a hidden text_display on the existing carrier route, swapped by HEL-WeaponsExt for
    `hel_weapons:pact_link_<cubes>[e]` (real 3D cube geometry, spun by a pack animation). It is moved to the player every
    tick.
    - **Why it doesn't ride the player:** on this Paper build a player with any passenger can't be teleported to another
      world. `CraftPlayer#teleport0` returns false; I checked the server jar. Riding would have silently broken waystone
      and cross-world teleports for covered players.
    - **The cost:** the Bedrock client smooths the cubes' movement a little differently from the player's, so they may
      trail slightly when the player runs. Test 2 should check this.
  - **Java:** op 4 on `houseofel:weapon`, drawn by the client mod in the EclipseAura cube style, following the player
    every frame. It is re-sent every second; the mod drops a link not refreshed for 3 s. Your own cubes are hidden in
    first person so they don't block your view.
- **Absorb pulse:** each redirect sends pixels from the ally's chest to hers along the live path.
  - It has a white-hot head (violet in Eclipse) and a crimson trail crumbling to near-black in 3 hard steps. The trip
    takes 0.2 s and the pixels last 0.10–0.16 s, so it's gone in about 1/3 s.
  - Limits: at most once per 250 ms per ally. It counts in the shared effect cap against the ally, so pulses never
    starve miriyoku's own slash effects; the server-wide cap still applies.
  - **Bedrock:** pack particles `hel_weapons:pact_head` / `pact_trail` (`_e` for Eclipse) placed along the path, tick by
    tick.
  - **Java:** op 5, drawn by the mod with the existing transform-pixel system.
- **Old client mods:** 0.2.1 skips unknown ops whole (`skipBytes`, checked in its source), so they ignore ops 4 and 5
  without errors.

## Config keys (`plugins/HEL-Weapons/config.yml`, all new)

| Key | Default | Meaning |
|---|---|---|
| `pact.single-share` | 0.25 | Normal: the bound ally's share |
| `pact.eclipse-pool` | 0.50 | Eclipse: total pool, split evenly |
| `pact.range` | 32 | blocks, same dimension; 0 = no limit |
| `pact.damage-taken-share` | 0.5 | her part of what's spared |
| `pact.min-health` | 4.0 | her floor from Pact (2 hearts) |
| `pact.umbra-per-hp` | 4 | Umbra per point spared |
| `pact.eclipse-refill-fraction` | 1/3 | Eclipse multiplier on that Umbra (text `1/3` or a number) |
| `pact.require-held` | false | true = single-ally Pact only with the scythe in hand |
| `pact.excluded-causes` | VOID, KILL, SUICIDE, STARVATION, WORLD_BORDER | never redirected |
| `pact.menu-cooldown-ms` | 1000 | Bedrock menu |
| `pact.pulse-min-ms` | 250 | per ally |
| `pact.messages.ally-bound` / `ally-removed` / `holder-bound` / `holder-removed` | see config | `{holder}` / `{ally}` |
| `effects.pact-marker.enabled` | true | |
| `effects.pact-marker.cubes` | 6 | 1..6 per player |
| `effects.pact-marker.max-players` | 6 | tablet-safe cap |
| `effects.pact-marker.height` | 1.0 | Bedrock orbit centre above the feet |
| `effects.pact-marker.show-to-self` | true | covered player sees their own cubes |
| `effects.pact-pulse.enabled` | true | |
| `effects.pact-pulse.travel-ticks` | 4 | head travel time |
| `effects.pact-pulse.spacing` | 1.0 | Bedrock: blocks between bursts |
| `effects.pact-pulse.max-points` | 24 | Bedrock: bursts per pulse |

## Identifiers
- **Skill:** `pact` [SUPPORT].
- **PDC:** `hel_weapons:pact_ally` (the ally's UUID as text, on the holder).
- **Command:** `/hel weapon pact <holder> <player|none>`. It is TEST ONLY and needs `houseofel.weapons.admin`, like the
  other weapon admin commands. The ally may be offline if the server has seen them before.
- **Bedrock entities:** `hel_weapons:pact_link_{1..6}` and `hel_weapons:pact_link_{1..6}e`.
  - geometry `geometry.hel_weapons.pact_link_{1..6}`;
  - animation `animation.hel_weapons.pact_link`;
  - render controller `controller.render.hel_weapons.pact_link`;
  - textures `textures/entity/hel_weapons/pact/pact[_e]`.
- **Bedrock particles:** `hel_weapons:pact_head`, `pact_trail`, `pact_head_e`, `pact_trail_e`.
- **Channel `houseofel:weapon`:**
  - op 4 PACT_LINK: VarInt entity id, byte cubes (0 = remove), byte form;
  - op 5 PACT_PULSE: VarInt from id, VarInt to id, byte form, byte travel ticks.
- **Java textures:** `houseofel:textures/fx/pact.png`, `pact_e.png`.
- **Scoreboard tag on Bedrock carriers:** `hel_weapons_pact_link`. Leftovers are removed on boot.

## Files changed (commit `b59fcbe`)
- **HEL-Weapons, new:**
  - `engine/PactRules.java`, `engine/PactBinding.java`;
  - `PactService.java`, `PactDamage.java`, `PactMenu.java`;
  - `fx/PactFx.java`;
  - tests `engine/PactTest.java`, `PactDamageTest.java`.
- **HEL-Weapons, changed:**
  - `HELWeapons` (wiring, shared EffectCap, per-tick follow, hold-to-transform check);
  - `CombatListener` (Bedrock sneak + tap opens the menu);
  - `ReapingArc` (takes the shared EffectCap; no behaviour change);
  - `WeaponCommand` (`pact`, and Pact shown in `info`);
  - `engine/WeaponSettings`, `fx/ClientChannel` (ops 4/5);
  - `config.yml`, `plugin.yml` (permission description);
  - `ClientChannelTest`.
- **HEL-WeaponsExt:** `FxMessage` (12 new entities), `HelWeaponsExtension` (log text), `FxMessageTest`.
- **fabric:**
  - new `weapons/PactLinks.java`, `textures/fx/pact.png`, `pact_e.png`;
  - changed `WeaponClient` (ops 4/5), `EclipseTransform` (pulse pixels);
  - `build.gradle` version 0.2.2.
- **tools:** new `weapons/make_pact_textures.py`; `weapons/port_spike_packs.py` (`pact_fx`, `BEDROCK_VERSION` 1.0.9).

## Dev server and client changes
Backups are in `Local Dev Server 26.1.2/plugin-backups/pact-20261106/`.

| File | Before | After |
|---|---|---|
| `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` | `61ca529b...` | `a700ef28...` |
| `plugins/HEL-Weapons/config.yml` | `c2d4c9a6...` (backup: `HEL-Weapons-config.yml`) | `a02bfdaf...`: only the `pact:` block and the two `effects.pact-*` blocks added; dev values (public-host etc.) untouched |
| `plugins/Geyser-Spigot/packs/HEL-Weapons.mcpack` | 1.0.8 `1b44813f...` | **1.0.9** `09d6ab5f...` |
| `plugins/Geyser-Spigot/extensions/HEL-WeaponsExt-0.1.0-SNAPSHOT.jar` | `bbb6b6ab...` | `c1a16544...` |
| `Voxyris (1)/mods/HoEL-Client-0.2.1.jar` | `f6fc76f9...` | removed (backup: `client-Voxyris(1)/`) |
| `Voxyris (1)/mods/HoEL-Client-0.2.2.jar` | | new, `dc734ba0...` |

- **Not changed:** the Java weapon pack (still `5dcc1fce...`), the Geyser item mapping (`c9699428...`), HEL-Core and
  LuckPerms.
- **Client profile:** no duplicate mod ids in `Voxyris (1)`. The main `Voxyris` profile was not touched.
- **Restart:** a clean RCON stop and start with 0 players online.

**Rollback (server empty, or with Kyle's OK):**
1. Stop the server: `python rcon.py stop`.
2. Copy the four server files back from `plugin-backups/pact-20261106/`:
   - the HEL-Weapons jar to `plugins/`;
   - `HEL-Weapons-config.yml` to `plugins/HEL-Weapons/config.yml`;
   - the mcpack to `plugins/Geyser-Spigot/packs/`;
   - the WeaponsExt jar to `plugins/Geyser-Spigot/extensions/`.
3. Run `start-headless.ps1`.
4. Client: delete `HoEL-Client-0.2.2.jar` from `Voxyris (1)/mods` and copy back `client-Voxyris(1)/HoEL-Client-0.2.1.jar`.
5. A saved bind (`hel_weapons:pact_ally`) is harmless to the old jar, which never reads it.

## What the modpack session and the live bundle will need later (not done here)
- **Modpack:**
  - The House of EL mod is now **0.2.2** (`fabric/build/libs/HEL-GUI-0.2.2.jar`, installed as `HoEL-Client-0.2.2.jar`).
  - `overrides/mods/` needs that jar instead of 0.2.1, then a rebuilt `.mrpack`.
  - No other mod changed, and `modpack.lock.json` needs no new entries.
- **Live bundle:**
  - the new `HEL-Weapons` jar;
  - the new `HEL-WeaponsExt` jar;
  - Bedrock pack **1.0.9**;
  - the config with the new `pact` and `effects.pact-*` blocks (or rely on the built-in defaults, which match).
  - The Java weapon pack and the Geyser mapping are unchanged.

## Notes and open items
1. **Bedrock cubes follow rather than ride** (see Effects). If they trail too much when running, the fallback is a
   client-only mount sent by HEL-WeaponsExt. That's more work and untested, so I didn't build it blind.
2. **Bedrock cube height** is a guess (1.0 block above the feet). Adjust `effects.pact-marker.height` after seeing it;
   it needs a restart, not a new pack.
3. **Pact x Chop (for later):** Chop must count the ally's damage from **before** Pact's reduction. Pact lowers the
   damage at HIGHEST priority, and `PactDamage.finalBeforeAbsorption` read before that is the number Chop needs. Chop
   should read it at an earlier priority, or Pact can hand over the pre-Pact amount when Chop is built.
4. **Not built, as asked:** the Eclipse sustain ceiling, Exhale, threat, other skills, and the Pact x Chop synergy.
   Reaping Arc, Umbra hit gain and the Eclipse drain are unchanged.
5. **Several scythe holders:** if two players each had a scythe and both covered the same person, only one Pact applies
   per hit (the first found).
6. **Java first person:** you don't see your own cubes in first person; others still see them on you.

## Test round 1 (2026-11-06, Kyle on the dev server; Bedrock = miriyoku, Java = ally)

**Passed in-game:** tests 1, 2, 4, 5, 6, 7, 8, 9 and 10. That covers the menu, the bind messages, the cubes from both
views, armour, the 2-heart floor, range and dimension, the scythe kept in the inventory, relog, removal, and Eclipse
Form with the no-cap / +2 Umbra change.
**Not run yet:** test 11 (tablet). Kyle will check it on the live server.

**Problem found in test 3:** the ally lost less health, but the scythe holder lost health with no hurt effect.
- **Cause:** Pact takes her share straight from her health, so there's no real hit, and it showed the flash with Paper's
  `playHurtAnimation`. That sends a Java-only packet. The Geyser jar has no translator for it, so Bedrock players never
  saw it. Geyser shows a real hit's flash with a Bedrock `EntityEventPacket` (HURT), in `JavaDamageEventTranslator`.
- **Fix:**
  - HEL-Weapons fires a new `WeaponFxEvent` type `hurt` (target UUID) for her.
  - HEL-WeaponsExt sends that same HURT packet to every Bedrock client that sees her, her own screen included.
  - Java viewers keep `playHurtAnimation`, and the hurt sound is unchanged.
  - Still no real damage, armour pass, knockback or death.
- **Checks:** builds green (HEL-Weapons 53 tests, HEL-WeaponsExt 5, with a new parse check for `hurt`). Deployed with
  0 players; the boot at 19:43 has 0 ERROR lines.
- **Passed in-game (Kyle, retest of test 3):** miriyoku now gets the hurt flash when Pact takes her health.

| File | Before | After |
|---|---|---|
| `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` | `a700ef28...` (backup `.v1`) | `35c5fd4c...` |
| `plugins/Geyser-Spigot/extensions/HEL-WeaponsExt-0.1.0-SNAPSHOT.jar` | `c1a16544...` (backup `.v1`) | `e2c32d1a...` |

There is no pack or client change, so pack 1.0.9 and client 0.2.2 stay. To roll back only this fix, put the two `.v1`
jars back. The full rollback above is unchanged.
