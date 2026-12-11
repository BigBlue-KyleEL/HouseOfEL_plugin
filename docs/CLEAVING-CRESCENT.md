# Cleaving Crescent: miriyoku's thrown crescent (2026-12-09)

**Branch `dev`.** Dev server only (`Local Dev Server 26.3`). Nothing on `main` or live, nothing merged or pushed. No
client mod change.

## Status: ROUND 3 (pack 1.0.24) DEPLOYED ON DEV. NOT CONFIRMED YET

### Round 3b (2026-12-11)
Kyle: the wave, its trail and the hook chain are approved ("Crescent wave is perfect, the trail is okay. The chain is
also perfect"); Void Coil works. One fix: the wave seemed "stuck" on the floor or a wall. It hung at the stop point
through Void Coil (Eclipse, 0.5 s + shards); now it crumbles the moment it stops, in both forms.

### Round 3 (2026-12-11)
Kyle on round 2: the hotbar is correct now; the flying crescent "looks way too much like the normal attack. I just want
the same style not the exact one. Let's make it bigger and messier. Add trail effects"; the hook "is still the particle
effects only. Not the standard style we have"; and "remove cooldowns as of now" while the skills are worked on.
- **Cooldowns off on dev only:** `veil-step.cooldown-ms`, `reapers-hook.cooldown-ms` + `miss-cooldown-ms` and
  `cleaving-crescent.cooldown-ms` set to 0 in the dev server's config (each line marked `TESTING 2026-12-11 ... was N`).
  Code defaults and the repo's config.yml are unchanged; put the numbers back before anything ships.
- **Crescent wave art:** its own texture set (`tools/weapons/make_blood_fx.py`, built on the slash generator's palette,
  noise, hatching and droplets): a ragged crescent with its horns swept up, a jagged white-hot edge, a torn underside
  with hanging streaks, a second echo cut and splatter. Still wrapped on the slash geometry, now at `ribbon-scale` 0.85
  (about 3.7 blocks across, Eclipse about 6). Stages r1 r2 (forms from the middle out), full, d1-d3 (horns crumble
  first) and t1-t3 for the trail.
- **Trail:** every tick of the flight an afterimage stays behind (Bedrock `hel_weapons:crescent_trail[_e]`, Java a
  wave display on t1-t3), already eroded and darker, gone in 3 ticks: a crumbling wake.
- **Shard marks:** a small (0.35) copy of the wave crumbling where each shard lands (was the normal slash).
- **Reaper's Hook chain:** textured blood-pixel chain links (face-on rings, edge-on bars, flecks) instead of streaks.
  Bedrock: `hel_weapons:hook_chain[_e]` is one textured quad per segment laid along it, re-sent every tick, each copy
  crumbling over 4 ticks (flipbook), so a moving chain leaves crumbling links behind. Java: `fx/ChainFx`, one
  chain-link item_display per segment turned along it, gliding with the chain, crumbling when the hook ends. Segment
  length capped at 2 blocks (the art tiles 2 blocks). The hook tip is unchanged (pixel burst).
- Builds: HEL-Weapons 86 tests, HEL-WeaponsExt 8 tests, 0 failures. Dev restarted 19:41 at 0 players: "Registered 30
  custom entities", Java pack `096067b4...`, Bedrock pack 1.0.24 `c3275d82...`; same 3 startup errors as always.
  Backups: `plugin-backups/crescent-wave-hookchain-20261211/` (jar, extension, both packs, config before the cooldown
  change). Geyser on dev was also updated 2.12.1 -> 2.12.2-b1333 for Bedrock 26.70 (backup
  `plugin-backups/geyser-update-20261211/`); live still runs the old Geyser.

### Round 2

Round 1 was played by Kyle on 2026-12-09: all three skills work, the crescent works. His two notes, both fixed in
round 2 (below): "the hotbar on bedrock is messed up", and the crescent's effects were "not the same as our standard
style", the style of the normal attacks.

| Part | Built | Checked without playing | Seen in-game |
|---|---|---|---|
| Third skill button (slot 9), left of Reaper's Hook | ✅ | Pack built, layout inspected | ❓ |
| Slot 9 cover (both hotbar layouts) | ✅ | Pack built | ❓ |
| Scythe kept out of slots 7-9 | ✅ | `SkillSlotRelocateTest` | ❓ |
| Flight, stop rules, 8 damage | ✅ | `CrescentRulesTest` (range/stop) | ❓ |
| Shards: circle, ground finding, 3 damage | ✅ | `CrescentRulesTest` (circle, ground, hit radius) | ❓ |
| Umbra once per mob per throw | ✅ | `CrescentRulesTest` (Hits) | ❓ |
| Eclipse Void Coil (radius, bosses, never upward) | ✅ | `CrescentRulesTest` (coil) | ❓ |
| 7 s cooldown + countdown on the button | ✅ | `CrescentRulesTest` (digit) | ❓ |
| Effects: round 1 particles / dust | ✅ | | ❌ Kyle: not the standard style |
| Effects round 2: the slash ribbon itself | ✅ | `CrescentFxTest`, pack built | ❓ |
| Classic hotbar not widened by the cover (1.0.23) | ✅ | Pack built, frame cover 0 wide | ❓ |

Round 2: HEL-Weapons 85 tests, HEL-WeaponsExt 9 tests, 0 failures; dev restarted 22:08 with 0 players, extension
"Registered 28 custom entities", same startup errors as before. Round 1: HEL-Weapons: 83 tests, 0 failures. Root build and HEL-WeaponsExt build green. Dev server restarted 16:39 with 0 players:
"6 skill(s)", HEL-WeaponsExt enabled; the only ERROR lines are the same 4 as the previous boot (oshi performance
counters, MythicMobs, Denizen x2 on 26.3).

## How it works (`CleavingCrescent`, `engine/CrescentRules`)
- **Input:** the third skill button selects reserved slot 9; `SkillBar` cancels the switch and calls
  `CleavingCrescent.press`. Bedrock only. The real slot 9 is covered while the scythe is held, so the button is the only
  trigger (same as 7 and 8).
- **Scythe out of 7-9:** if a Bedrock player holds the scythe in slot 7, 8 or 9, it moves to the first empty slot
  among 1-6. **If slots 1-6 are all full**, it swaps with slot 6: slot 6's item goes into the reserved slot the scythe
  came from. Nothing is dropped or lost (`SkillSlot.relocateTarget`). She gets a chat line saying where it went.
- **Flight:** straight where she looks (camera direction), 1.2 blocks a tick (20 blocks = 0.85 s), path width 0.4.
  It stops at the first valid target, the first solid block, or 20 blocks. Non-targets (villagers, pets, NPCs) are
  ignored by the ray, so they don't stop it.
- **Crescent hit:** 8 damage to the target it stopped on.
- **Split:** 5 shards land on a 3-block circle around the stop point: evenly spread from a random start angle, each
  nudged by up to 30% of the gap, landing one by one over 6 ticks (0.3 s). Each falls 3 ticks from just above the
  split. Each deals 3 damage to every valid target within 1 block (horizontally, edge of the mob's box) of where it lands.
  A target can take several shards, the crescent's own target too.
- **Ground:** each shard lands on its own column's ground: the highest solid block (with free space above) from the
  stop point's block down to 6 below. None: it fades without hitting. So a mid-air stop at the end of range drops the
  shards to the ground below, or they fade if it's more than 6 blocks down.
- **Eclipse, Void Coil:** at the stop, every valid target within 5 blocks (sphere) is pulled to the stop point over 10
  ticks (0.5 s): horizontal only, at most 0.8 b/t, arriving within 0.8 b. Never thrown up (vertical speed capped at 0;
  in water it drifts toward the stop point's height at most 0.15 b/t). A target on the ground isn't pulled over a drop
  deeper than 3 blocks (cliff-safe). Wither, Ender Dragon, Warden, Elder Guardian aren't pulled but still take damage.
  Then the shards fall. Damage x `eclipse-damage-multiplier` (1.0).
- **Targets:** the shared weapon filter (`Sweep.hittable`: no players, tamed pets, villagers, wandering traders, armor
  stands, Citizens / Helper NPCs). Damage through `Sweep.damage` -> `LivingEntity#damage`, so WorldGuard applies. No
  block breaking, no fire.
- **Umbra:** at the end of the throw, one gain exactly like one Reaping Arc swing, `settings.umbraGain(mobs, eclipse)`,
  where `mobs` counts each mob once however many times it was hit. Then the usual full-Umbra -> Eclipse check.
- **Cooldown:** 7 s from the throw. Pressing during it: a soft click and a log line.
- **Button countdown:** hidden tip `helcres:c<digit>`, heartbeat on tick 15 (Umbra 0, Reaper's Hook 5, Veil Step 10).

## Effects (round 2, pack 1.0.23: the normal attacks' slash style)
Kyle 2026-12-09 on round 1's particle arc: "not the same as our standard style, which is the style of the normal
attacks". The standard is the approved slash ribbon (`SlashFx`), so the crescent now IS that ribbon (`fx/CrescentFx`):
- **Flying crescent:** the forehand slash ribbon (slash_1 geometry and blood-pixel textures, Eclipse slash_1e), at
  `effects.ribbon-scale` 0.5 of a normal slash (about 2.2 blocks across, Eclipse about 3.7), grows in (r1, r2) and
  holds the full ribbon while it flies, moved every tick along the throw, facing her aim. The ribbon is a band curved
  around a point behind it, so its entity stands that radius behind the crescent. Bedrock: hidden text_display carrier
  -> pack entity `hel_weapons:crescent[_e]`, its size sent with the carrier (HEL-WeaponsExt now accepts a `scale`).
  Java: item_display with the slash ribbon model, teleported each tick with a 1-tick glide.
- **Stop / split:** the ribbon crumbles where it stopped in the slash's own decay (full, d1, d2, d3, one stage a tick):
  Bedrock `hel_weapons:crescent_fade[_e]`, Java the same item stages. The standard hit sparks (Bedrock spark particle,
  client-mod sparks for Java) at the stop point when it didn't stop on a target (a target already sparks). Eclipse:
  the ribbon hangs at the stop point through Void Coil and crumbles when the shards fall.
- **Shard landing:** a small forehand slash (`effects.shard-mark-scale` 0.3, full r1..d3 like a normal slash) cut at
  a random angle where it lands, plus the standard hit sparks. Falling shards keep the Bedrock streaks
  `crescent_shard[_e]` (the hook chain's streak style); Java sees no falling streak.
- **Void Coil:** Bedrock `crescent_coil` void streaks, as round 1.
- Gone: round 1's `crescent_edge/body/split/land` particles and all Java dust.
- **Effect cap / sounds:** as round 1.

## Hotbar fix (pack 1.0.23)
Kyle 2026-12-09: "the hotbar on bedrock is messed up" (screenshot: items, slot frames and the "..." drifted apart, the
dim squares half a slot off). Cause: in the classic hotbar (`hotbar_panel` -> `hotbar_grid_frame`), the frame is
`"100%c"` wide, which is the SUM of its children's widths. Round 1 made the slot cover 60 wide (slots 7-9), so the frame
grew by 3 slots. Vanilla's own `hotbar_slots_renderer` is 0 wide for exactly this reason. Now the cover panel is 0 wide
and draws its 60 x 22 cells (offset 120) outside itself. (1.0.21's 40-wide cover had the same flaw, 2 slots.)

## Button placement (pack 1.0.22)
Right column, as before: Veil Step (bottom, 26% of screen height up) and Reaper's Hook above it. The Crescent sits on
Reaper's Hook's row, one button + gap (11.25% of screen height) to the LEFT, toward the screen centre: a thumb arc
going up and inward. Same size (9.75% of screen height). Everything is sized from screen height like the other two, so
it keeps its place on phone and tablet. In Kyle's phone screenshot (2026-12-07) that spot is above and to the right of
the jump button, clear of the hotbar, hearts, hunger, the Umbra bar (bottom centre) and the pause/chat buttons (top).
Not seen on a tablet yet.

## Config (`cleaving-crescent:` in `plugins/HEL-Weapons/config.yml`, plus `skill-bar.cleaving-crescent-slot: 9`)
| Key | Default | Meaning |
|---|---|---|
| `enabled` | true | false = the button only shows a "pressed" chat line |
| `range` / `speed` / `hit-size` | 20 / 1.2 / 0.4 | blocks, blocks per tick, path width |
| `damage` | 8 | to the target it stops on |
| `cooldown-ms` | 7000 | from the throw |
| `eclipse-damage-multiplier` | 1.0 | crescent + shards in Eclipse |
| `shards.count` / `radius` / `jitter` | 5 / 3.0 / 0.3 | |
| `shards.window-ticks` / `fall-ticks` / `drop-height` | 6 / 3 / 2.0 | all land within 0.3 s |
| `shards.damage` / `hit-radius` | 3 / 1.0 | per shard, every target in range |
| `shards.ground-max-down` | 6 | none = the shard fades |
| `void-coil.radius` / `ticks` / `max-speed` / `arrive` | 5.0 / 10 / 0.8 / 0.8 | |
| `void-coil.cliff-drop` | 3 | not pulled over a deeper drop |
| `void-coil.not-pulled` | WITHER, ENDER_DRAGON, WARDEN, ELDER_GUARDIAN | still damaged |
| `effects.ribbon-scale` / `shard-mark-scale` | 0.5 / 0.3 | flying ribbon / shard landing slash, 1 = a normal slash |
| `deny-sound` / `bedrock-cooldown-on-button` | true / true | |

## Identifiers
Skill `cleaving_crescent` (tag DAMAGE). Pack entities `hel_weapons:crescent`, `crescent_fade` (each with `_e`); pack
particles `crescent_shard[_e]`, `crescent_coil`; shard marks reuse `hel_weapons:slash_1[e]`. Button textures `textures/ui/hel_weapons/
skill_crescent[_pressed].png`. HUD tip prefix `helcres:`. Log prefix `[cleaving_crescent]`.

## Files changed (commit 6399289)
- New: `CleavingCrescent.java`, `engine/CrescentRules.java`, tests `CrescentRulesTest`, `SkillSlotRelocateTest`.
- Changed: `HELWeapons` (register + bind slot 9), `SkillBar` (relocation via `SkillSlot.relocateTarget`),
  `engine/SkillSlot`, `engine/WeaponSettings`, `config.yml`, `tools/weapons/make_skill_button.py` (crescent icon),
  `tools/weapons/port_spike_packs.py` (button, cover, particles, BEDROCK_VERSION 1.0.22; the 26.3 JAVA_MAX_FORMAT lines
  left uncommitted).
- Not changed: Reaping Arc, Pact, Veil Step, Reaper's Hook, Umbra, the Eclipse drain, HEL-WeaponsExt, the Geyser
  mapping, the Java pack, client mods.

## Round 2 files and server changes
- Code: new `fx/CrescentFx.java` + `CrescentFxTest`; `CleavingCrescent` (ribbon, sparks, marks; no dust),
  `HELWeapons` (passes the client channel), `engine/WeaponSettings` + `config.yml` (`effects.ribbon-scale`,
  `shard-mark-scale` replace `arc-radius`, `arc-points`); HEL-WeaponsExt `FxMessage` (4 entities, carrier `scale`) +
  `HelWeaponsExtension` (applies it) + test; `port_spike_packs.py` (`crescent_ribbon_fx`, frame cover 0 wide, old
  crescent particles removed, BEDROCK_VERSION 1.0.23).
- Backups: `plugin-backups/crescent-ribbon-20261209/`.

| File | Before | After |
|---|---|---|
| `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` | `751aa32f23c4...` | `2e97137d8519...` |
| `plugins/Geyser-Spigot/extensions/HEL-WeaponsExt-0.1.0-SNAPSHOT.jar` | `bbf70c9506d7...` | `f4b02a69e062...` |
| `plugins/Geyser-Spigot/packs/HEL-Weapons.mcpack` | 1.0.22 `e38e19c97459...` | **1.0.23** `acd14e3b9068...` |
| `plugins/HEL-Weapons/config.yml` | backup `HEL-Weapons-config.yml` | `effects.arc-radius/arc-points` -> `ribbon-scale/shard-mark-scale` |

Rollback of round 2: `rcon.py stop`, copy the four backups back (extension into `plugins/Geyser-Spigot/extensions/`),
start hidden.

## Round 1 dev server changes (backups: `plugin-backups/cleaving-crescent-20261209/`)
| File | Before | After |
|---|---|---|
| `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` | `d5999f75e4a6...` | `751aa32f23c4...` |
| `plugins/Geyser-Spigot/packs/HEL-Weapons.mcpack` | 1.0.21 `96bd2637212a...` | **1.0.22** `e38e19c97459...` |
| `plugins/HEL-Weapons/config.yml` | backup `HEL-Weapons-config.yml` | `cleaving-crescent:` block + `skill-bar.cleaving-crescent-slot` added |

**Rollback (server empty):** `rcon.py stop`, copy the three backups back (the mcpack as `HEL-Weapons.mcpack`, the config
as `plugins/HEL-Weapons/config.yml`), start the server hidden. Or set `cleaving-crescent.enabled: false` and restart
(the button then only shows a chat line; the slot 9 cover and the scythe move-out stay).

## Unknowns to watch in testing
- The ribbon's size (0.5) and its fixed level tilt: it doesn't pitch with steep throws (it stays a level, slightly
  tilted slash flying up or down).
- Bedrock smoothness of a moving carrier at 1.2 b/t (the Pact links ride players; this one is teleported each tick).
- Void Coil on Bedrock: server velocity each tick, like the hook's drag.
- The button's spot on a tablet.
