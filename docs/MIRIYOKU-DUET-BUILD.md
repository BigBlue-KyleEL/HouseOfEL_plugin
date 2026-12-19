# miriyoku's Eclipse Scythe: the Duet build (2026-12-11)

**Branch `miriyoku-duet`**, stacked on `narashi-duet` (so the dev server can keep Narashi's untested build while this one
is deployed; a branch from plain `dev` would have wiped Narashi off dev). Worktree `D:\Projects\House of EL\Plugin-Source-Miriyoku`.
Not merged, not pushed. Dev server only. Kyle's request 2026-12-11: "Once Narashi's Sunset Bubbler work is done and all
that's left is testing, proceed on Miriyoku."

**Merge order:** `narashi-duet` first, then `miriyoku-duet` (it contains Narashi's commits underneath). To take
miriyoku alone, cherry-pick its 7 commits onto dev.

## Status: BUILT + HEADLESS-CHECKED. NOTHING SEEN IN-GAME YET
Build green (HEL-Weapons 94 tests + HEL-WeaponsExt, 0 failures); dev restarted headless with nobody online after each
piece, boot clean (usual MythicMobs / Denizen / FAWE-update-check lines only); `/hel weapon duet-test all` on the final
build: **73 checks (Narashi's + miriyoku's), 0 failures**.

## What was built (one commit each)
| Commit | Piece |
|---|---|
| `be2ed09` | Twin Rifts (+ Bedrock pack **1.0.26**: rift particles) |
| `af2c282` | Exhale |
| `279fdbc` | Hidden: Gale Harvest |
| `669e551` | Hidden: Shadow Stroll |
| `9f035da` | Hidden: Reaper's Tally |
| `86fa1cc` + `f0e0d2c` | Hidden: Axolotl Friend (+ fix: axolotls bite, brain AI ignores setTarget) |

## How it works (config `miriyoku:` in `plugins/HEL-Weapons/config.yml`)
- **Twin Rifts** (`TwinRifts`): **sneak + long-press in the air** (Java: sneak + right click). Press 1 opens rift A on the
  first block she aims at within 24 (else 24 out), standing on the ground if near it; press 2 within 30 s opens rift B.
  Linked 20 s: players, tamed pets, passive animals and dropped items touching one (radius 1.1) come out 1.3 blocks in
  front of the other, facing out (2 s before the same one goes again). Hostiles, NPCs and anything riding / ridden never
  pass. Same world, B at most 160 from A. Cooldown 60 s after it closes (8 s if A was never linked); pressing during it
  shows the seconds left. Player teleports use PlayerTeleportEvent (PLUGIN), so protection can refuse. Look: Bedrock
  `hel_weapons:rift_ring[_e]` (crisp crimson / void pixels on the rift's plane, swirling inward; Eclipse violet) +
  `rift_core` (near-black pixels in the middle), re-sent every 2 ticks; Veil Step bursts on open / pass / close. Java:
  a stepped dust ring in the same colours.
- **Exhale** (`Exhale`): whenever a held scythe leaves Eclipse Form (Umbra ran out, or `/hel weapon form normal`), an
  Eclipse scythe is planted at her feet; void pulls in for 15 ticks (Bedrock `tf_implode`; Java: the planted Eclipse
  scythe model, blade down), then it detonates: 8 damage + knockback to every enemy within 5, no blocks, players never
  hurt (Bedrock `tf_burst` + `tf_ring`, Java void dust).
- **Gale Harvest** (`GaleHarvest`, hidden): a scythe swing (not sneaking) cuts every ripe wheat / carrot / potato /
  beetroot / nether wart in the 3.5-block half-circle in front, max 12: drops fall, one seed replants it. Discovery: it
  just happens. Crimson pixel puff + wind sound.
- **Shadow Stroll** (`ShadowStroll`, hidden): night (13000-23000) + sneaking + scythe anywhere in her inventory: hostile
  mobs can't target her and drop her within 24 blocks, except a mob she hit in the last 6 s; Wither / Dragon / Warden /
  Elder Guardian still see her.
- **Reaper's Tally** (`ReapersTally`, hidden): a hostile she kills at night with the scythe in hand drops +50% XP (at
  least +1) and a small crimson burst.
- **Axolotl Friend** (`AxolotlFriend`, hidden): in water with the scythe in her inventory, axolotls within 16 follow her
  (keeping 3 blocks) and, for 6 s after she hits a mob that is in water, swim at it and bite (2 a second within 2).
  Leashed axolotls are left alone.

| Key | Default |
|---|---|
| `twin-rifts.enabled` / `aim-range` / `link-window-seconds` / `open-seconds` | true / 24 / 30 / 20 |
| `twin-rifts.cooldown-ms` / `unlinked-cooldown-ms` / `max-link-distance` / `radius` / `reentry-ms` | 60000 / 8000 / 160 / 1.1 / 2000 |
| `exhale.enabled` / `plant-ticks` / `radius` / `damage` / `knockback` | true / 15 / 5 / 8 / 0.7 |
| `gale-harvest.enabled` / `reach` / `max-per-swing` / `crops` | true / 3.5 / 12 / WHEAT, CARROTS, POTATOES, BEETROOTS, NETHER_WART |
| `shadow-stroll.enabled` / `night-from` / `night-to` / `broken-seconds` / `radius` | true / 13000 / 23000 / 6 / 24 |
| `reapers-tally.enabled` / `bonus` / `night-from` / `night-to` | true / 0.5 / 13000 / 23000 |
| `axolotl-friend.enabled` / `radius` / `keep-distance` / `speed` / `help-seconds` / `bite` / `bite-range` | true / 16 / 3 / 1.3 / 6 / 2 / 2 |

**Dev config:** the block is appended with `twin-rifts.cooldown-ms: 0` marked `TESTING 2026-12-11 ... was 60000`
(Kyle's "no cooldowns while we work on the skills"); put it back with the other TESTING lines before shipping.

## Shared files touched
`HELWeapons.java` (registration), `FormService.java` (new `onExitEclipse` listener, fired after a switch to Normal),
`WeaponCommand.java` (`duet-test` alias), `config.yml` (`miriyoku:` block), `tools/weapons/port_spike_packs.py`
(`rift_fx`, BEDROCK_VERSION **1.0.26**). Not touched: CombatListener (Twin Rifts listens on its own at LOWEST and never
cancels), ScytheHold, SkillBar / skill buttons, Reaping Arc, Pact, Veil Step, Hook, Crescent, HEL-WeaponsExt, client mods.

## Dev server (backups `plugin-backups/miriyoku-duet-20261211/`)
| File | Before (Narashi build) | After |
|---|---|---|
| `HEL-Weapons-0.1.0-SNAPSHOT.jar` | `30eb2b096d7b` | `ac3edac69677` |
| `Geyser-Spigot/packs/HEL-Weapons.mcpack` | 1.0.25 `ddf5e2cf9b79` | **1.0.26** `116e35b11ec8` |
| Java pack, HEL-WeaponsExt | unchanged | unchanged |
| `HEL-Weapons/config.yml` | `HEL-Weapons-config.before-miriyoku-block.yml` | `miriyoku:` block appended |

## Decisions Duet made (17)
1. Twin Rifts input = sneak + long-press in the air (no new skill button / slot; sneak + tap stays the Pact menu).
2. Rift A then rift B by two presses; 30 s to place the twin.
3. A rift opens on the first block she aims at within 24 blocks (else 24 out) and stands on the ground when near it.
4. Linked pair open 20 s; 60 s cooldown after it closes; 8 s if never linked.
5. Who passes: players, tamed pets, passive animals, dropped items; never hostiles, NPCs, riders / mounts.
6. Same world only; max 160 blocks between the rifts; no Eclipse change (kit: "no-cooldown Rifts" was cut).
7. 2 s re-entry pause per thing; out 1.3 blocks in front of the other rift, facing out.
8. Claims: player teleports go through PlayerTeleportEvent so a protection plugin can refuse (no claim system yet).
9. Rift look: round (not oval) pixel ring on the shared pixel texture, inward swirl, core pixels; Veil Step burst reused.
10. Exhale fires on every Eclipse -> Normal switch of the held scythe (also the test command).
11. Exhale: 0.75 s plant, 8 damage, 5 blocks, knockback 0.7, enemies only; reuses the approved transform particles.
12. Gale Harvest discovery: it just happens on a swing at ripe crops (no lore hint); 3.5 reach, max 12, replants with
    one of its own seeds.
13. Shadow Stroll: night 13000-23000, scythe anywhere in the inventory, a mob she hit in the last 6 s still sees her,
    bosses always see her.
14. Reaper's Tally: +50% XP (at least +1), hostile mobs only, scythe in hand.
15. Axolotl Friend: radius 16, follow at 3 blocks; they help for 6 s after she hits a mob in water.
16. Axolotls bite for 2 a second within 2 blocks themselves (their brain AI ignores setTarget).
17. Dev config Twin Rifts cooldown 0 (TESTING, per Kyle's 2026-12-11 "no cooldowns" for skills in progress).

## Not built
- **First-person motes** and **the Bedrock smear attached to the blade** (Effects list): need client-mod / scythe-model
  work; the fabric module has another session's uncommitted changes and the model is out of scope.
- **Threat tags** and **Pact × Chop**: no shared threat system; Chop is ducky's (his weapon doesn't exist yet).
- Item rules, ship, tablet performance: out of scope.

## Known gaps / risks
- Nothing seen in-game. Feel, looks, tablet readability: Kyle.
- Twin Rifts relies on Bedrock sending one "use" for a long-press on empty air while crouched (the same signal as the
  hold-to-use scythe, input trace 2026-11-07). A crouched long-press while aiming at a block in reach may not trigger.
- A rift opened at the edge of an unloaded area: teleports into it load the chunk (normal teleport behaviour).
- Shadow Stroll / Reaper's Tally / Axolotl Friend were checked as rules and with test mobs, not with a real player.

## Round 2 (2026-12-13, Kyle's test notes) - branch `narashi-round2` (stacked on `threat-duet`)
| Note | Done |
|---|---|
| 1: Veil Step was particles only | **Void streaks** in the standard style (`tools/weapons/make_void_fx.py`, the slash palette): each tick of the dash leaves a 3D cluster of thin streak bars (white-hot middles, near-black ends) along the path at body height, crumbling full / d1 / d2 / d3 (2 ticks a stage). End bursts unchanged. Bedrock `hel_weapons:void_streak[_e]`, Java `fx/void_streak_*`. |
| 2: Twin Rifts as a messy distorted diamond tear | **Rift tear**: a ragged diamond in 3 depth layers (void at the back, torn white-hot / crimson rim with hanging fibres, shards and sparks in front), jittering through 4 frames (3 ticks each), sized to the rift (~2.5 blocks tall). Open as long as the rift; the core swirl particles stay. Bedrock `rift_tear[_e]`, Java `fx/rift_tear_*`. Eclipse = violet ramp. |
| 3: underwater taps on open water don't attack | Not reproducible headless. **Fallback**: a Bedrock scythe holder in water whose tap arrives as a left click / block damage instead of a swing attacks (a tick later, only if no real swing came; normal dedupe). **Trace**: `debug.trace-bedrock-input: true` on dev logs every input (`[input-trace]` in logs/latest.log) - one underwater try shows what the tablet sends; if it's nothing at all, it needs a Geyser-side fix. |

Pack 1.0.30. Dev backups: `plugin-backups/narashi-round3-miri2-20261213/`. Turn the trace off when done.

## Round 3 (2026-12-13, Kyle's round 2 notes + photos) - pack 1.0.31
| Note | Done |
|---|---|
| 1: streaks like random thunder, random spots, spaced | Six **zigzag bolt** shapes (stair-stepped pixel lightning with forks, white-hot middle, crumbling ends first); two per tick of the dash at random spots around her body, a random shape and tilt each, never within **0.7 blocks** of another bolt of the same dash (`VeilStep` BOLT_SPACING). Bedrock `hel_weapons:void_bolt_0..5[_e]`, Java `fx/void_bolt_<v>_<n|e>_<stage>`. The straight streaks are gone. |
| 2: buttons as see-through as the game's own | Skill buttons drawn at 60% (pressed 85%), matched by eye from his tablet photo (no vanilla UI files on this PC to copy the exact value). |
| 3: single taps underwater still don't attack | The trace shows **why**: underwater, a single tap on open water reaches the server as nothing at all (a hold arrives as a "use" and works; taps near the seabed arrive as a block use + swing and work). The fallback can't act on an input that never arrives. Next: Geyser debug logging on for one test, to see whether the tablet sends a packet Geyser drops (fixable in our Geyser extension) or nothing (a Bedrock client limit). |
| 4: over water, effects clear the water around them | The slash / smear / Crescent entities drew with `entity_alphablend`, which writes depth for the whole quad (see-through pixels too), so water behind them wasn't drawn. All hard-pixel effect entities now draw **cut-out** (`entity_alphatest`): same look, water stays. Narashi's 3D bubbles keep blending (half see-through film), so they may still clear water behind them: watch for it. |

## Round 4 (2026-12-13) - pack 1.0.32
- Veil Step bolts longer (38-48 px, the Java model limit) and stay twice as long (4 ticks a crumble stage).
- Underwater single taps: the plugin trace showed fully-underwater taps reach Paper as nothing (surface taps arrive
  as swings and work; holds arrive as a "use" and work). Geyser's debug mode doesn't log incoming packets, so
  HEL-WeaponsExt got an **input tap** (`InputTap`): with `plugins/Geyser-Spigot/extensions/helweapons/input-tap`
  present it logs the raw Bedrock input packets (`[input-tap]` in logs/latest.log) before Geyser handles them. One
  underwater test shows whether the tap is sent and dropped (fixable in the extension) or never sent (a client
  limit). Delete the file (and set `debug.trace-bedrock-input: false`) when done.

### Underwater single taps: answered (2026-12-13 19:49 test, input tap)
While fully underwater, a single tap on open water makes the Bedrock client send **nothing**: every packet in the
test window is a plain movement update (no swing, no missed-swing, no item use, no block action). By contrast a hold
sends START_USING_ITEM (and attacks), surface taps send swings, button presses send a hotbar switch. So it is a
Bedrock touch-input limit; neither Paper nor Geyser ever sees the tap. Workaround: hold to attack underwater (works).
Possibly worth trying on the tablet: Bedrock's touch control scheme with a crosshair + attack button
(Settings -> Touch) - untested. The underwater fallback in CombatListener stays (harmless). Trace + input tap are off.

## Voxel scythe (2026-12-16, Kyle: "a version of her weapon in the style same as the Sunset Bubbler, the leek, and Hadal Knell") - pack 1.0.39, client mod 0.3.6
- `tools/weapons/make_scythe3d.py`: both forms sculpted over the approved model's measured outline (same size, grips, orb
  place, blade side), 1 voxel = 1 px in her hand: wedge blades with a gold cutting edge, round banded shaft with purple
  wraps, a ball orb cradled by a gold crescent, the shield charm. Normal 1685 voxels / 774 faces, Eclipse 2655 / 1376
  (the approved ones: 3310 / 8541 elements and up to 2048 px atlases; these use 64 px).
- It is a second look, not a replacement: items `hel_weapons:miriyoku_scythe_{normal,eclipse}_v` beside the approved ones.
  `weapons.miriyoku_scythe.style: voxel | classic` in config.yml; live switch `/hel weapon scythe-style <voxel|classic>`.
  Hold, swings (Bedrock first person too), back-carry, Eclipse aura: the approved model's, unchanged.
- Java needs mod 0.3.6 for the Eclipse aura on the new model (`WeaponModels` knows the new ids).

## Round 2026-12-19 (Kyle's 3 notes) - pack 1.0.46, client mod 0.4.0
| # | Kyle's note | Done |
|---|---|---|
| M1 | Attack animation janky: make your own, left to right and back, synced with the slash | `make_cleave.py`: forehand ends carried on her left, the backhand starts there. Arms solved onto the shaft. Bedrock third + first person, Java through the mod (`_slow` clips for Java attackers, whose slash comes at 0.5 s). Better Combat's slashes only with `/hoel style bettercombat`. |
| M2 | Veil Step without a button: double tap an arrow | `DoubleTap` on PlayerInputEvent (350 ms), dash the way of that arrow, sprint on while held. Slot 8 is free. Chime when ready. |
| M3 | Eclipse aura: souls from the ground, void-like, view clear | `EclipseVeil`: void ribbons foot to waist + souls that climb out 2.4 blocks away and fade at her waist. |

## Second round 2026-12-19 - pack 1.0.47 (client mod unchanged)
| Kyle's note | Done |
|---|---|
| Bedrock third person: movement spikes | Three causes: the solver jumped from one side of her body to the other in mid-cut (`smooth`), Bedrock's angle blending near the pole, and clips ending a full turn away from the next one (`steady`, `check_clips`). |
| First person flies side to side; show what Java shows | `seen()`: the third-person cleave's own angles, turning round her hands. |
| Cooldown icon top right | Bedrock: HUD icon (`veil_icon`, tip `helskill:`). Java: the Bad Luck effect redrawn and renamed. |

## Third round 2026-12-19 - pack 1.0.48
| Kyle's note | Done |
|---|---|
| Attacks on Bedrock still the same | Bedrock ADDS our clips to its own attack and item-holding poses (`animation.player.attack.rotations` jumps 30 degrees at the click). Arms, weapon and body turn now end in "- this": ours alone. |
| Veil Step icon not displayed | Moved from the HUD root into the skill bar panel, where the other countdowns work. Why it didn't show at the root isn't known. |

## Fourth round 2026-12-19 - pack 1.0.49
| Kyle's note | Done |
|---|---|
| Java keeps the cleave, Bedrock back to the original attack | Bedrock's scythe files are the 1.0.45 ones again, byte for byte (Kyle's Blockbench clips + first person). `make_cleave.py` makes the Java clips only. |
| Cooldown like a real potion effect (still nothing shown) | The HUD icon is gone. HEL-WeaponsExt sends her client an Oozing effect (display only) with our icon and name. |

## Fifth round 2026-12-19 - pack 1.0.50
| Kyle's note | Done |
|---|---|
| The potion-effect cooldown for all her skills | `CooldownIcon`: Veil Step (Oozing), Reaper's Hook (Weaving), Cleaving Crescent (Infested), Twin Rifts (Wind Charged), shown to her client only, Bedrock and Java. Bad Luck is no longer used. A real one of those potions would carry the skill's icon and name. |
