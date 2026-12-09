# Cleaving Crescent: miriyoku's thrown crescent (2026-12-09)

**Branch `dev`.** Dev server only (`Local Dev Server 26.3`). Nothing on `main` or live, nothing merged or pushed. No
client mod change.

## Status: BUILT AND DEPLOYED ON DEV. NOT SEEN IN-GAME YET

Nothing here counts as seen until Kyle plays it.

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
| Effects (Bedrock particles, Java dust) | ✅ | Pack built (13 files) | ❓ |

HEL-Weapons: 83 tests, 0 failures. Root build and HEL-WeaponsExt build green. Dev server restarted 16:39 with 0 players:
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

## Effects (Weapon Effects Style Guide)
- **Flying crescent: particles, not a custom entity.** Each tick the server draws the crescent as an arc of 9 chunky
  pixel bursts lying across her aim and bulging forward (radius 0.9): the middle third `crescent_edge` (white-hot ->
  crimson -> near-black), the ends `crescent_body` (crimson -> near-black). They darken as they age, so the arc leaves
  a short near-black tail. Why particles: the arc can turn to face any throw direction (including straight up or
  down) with no new model or animation, uses the proven particle path, and stops cleanly the tick the crescent stops,
  where a custom entity would need a new geometry, a rotation per throw and a carrier lifecycle.
  Eclipse `_e`: near-black crimson, the leading edge flecked void violet.
- **Split:** `crescent_split[_e]`, a hard pixel burst crumbling in 3 steps (~0.3 s).
- **Shards:** `crescent_shard[_e]`, a blade with a short streak, aimed along its fall with Molang variables
  (`variable.dx/dy/dz/len`, like the hook chain), redrawn each tick, living just over a tick, so nothing hangs.
- **Landing (a hit):** `crescent_land[_e]`, a small burst crumbling in hard chunks, gone in ~1/3 s.
- **Void Coil:** `crescent_coil`, void streaks shooting in from the coil's edge to the stop point every other tick
  (the Eclipse transform's pull-in style).
- **Java viewers:** crimson dust (dark wine in Eclipse) on the arc, split, shards and landings. Hit sparks as usual.
- **Effect cap:** each throw takes one slot of the shared effect cap; without one, the throw still works without its
  particles (and a log line).
- **Sounds:** throw sweep + trident throw; split respawn-anchor deplete + crit; landings pointed-dripstone land;
  coil illusioner cast.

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
| `effects.arc-radius` / `arc-points` | 0.9 / 9 | |
| `deny-sound` / `bedrock-cooldown-on-button` | true / true | |

## Identifiers
Skill `cleaving_crescent` (tag DAMAGE). Pack particles `hel_weapons:crescent_edge`, `crescent_body`, `crescent_split`,
`crescent_land`, `crescent_shard` (each with `_e`), `crescent_coil`. Button textures `textures/ui/hel_weapons/
skill_crescent[_pressed].png`. HUD tip prefix `helcres:`. Log prefix `[cleaving_crescent]`.

## Files changed (commit 6399289)
- New: `CleavingCrescent.java`, `engine/CrescentRules.java`, tests `CrescentRulesTest`, `SkillSlotRelocateTest`.
- Changed: `HELWeapons` (register + bind slot 9), `SkillBar` (relocation via `SkillSlot.relocateTarget`),
  `engine/SkillSlot`, `engine/WeaponSettings`, `config.yml`, `tools/weapons/make_skill_button.py` (crescent icon),
  `tools/weapons/port_spike_packs.py` (button, cover, particles, BEDROCK_VERSION 1.0.22; the 26.3 JAVA_MAX_FORMAT lines
  left uncommitted).
- Not changed: Reaping Arc, Pact, Veil Step, Reaper's Hook, Umbra, the Eclipse drain, HEL-WeaponsExt, the Geyser
  mapping, the Java pack, client mods.

## Dev server changes (backups: `plugin-backups/cleaving-crescent-20261209/`)
| File | Before | After |
|---|---|---|
| `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` | `d5999f75e4a6...` | `751aa32f23c4...` |
| `plugins/Geyser-Spigot/packs/HEL-Weapons.mcpack` | 1.0.21 `96bd2637212a...` | **1.0.22** `e38e19c97459...` |
| `plugins/HEL-Weapons/config.yml` | backup `HEL-Weapons-config.yml` | `cleaving-crescent:` block + `skill-bar.cleaving-crescent-slot` added |

**Rollback (server empty):** `rcon.py stop`, copy the three backups back (the mcpack as `HEL-Weapons.mcpack`, the config
as `plugins/HEL-Weapons/config.yml`), start the server hidden. Or set `cleaving-crescent.enabled: false` and restart
(the button then only shows a chat line; the slot 9 cover and the scythe move-out stay).

## Unknowns to watch in testing
- The arc's look at 1.2 b/t: 9 bursts a tick may read as a dotted arc rather than a solid blade.
- Void Coil on Bedrock: server velocity each tick, like the hook's drag.
- The button's spot on a tablet.
