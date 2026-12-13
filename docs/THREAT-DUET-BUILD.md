# Shared threat / aggro system: the Duet build (2026-12-12/13)

Branch `threat-duet`, stacked on `hadal-duet` (→ ducky → miriyoku → narashi), worktree
`D:\Projects\House of EL\Plugin-Source-Threat`, commit `3171fb0`. Not merged, not pushed; dev server only.
**Merge order:** narashi → miriyoku → ducky → hadal → threat.

## Status: BUILT + UNIT-TESTED. NOT SEEN IN-GAME
HEL-Weapons 103 tests (3 new threat-rule tests), 0 failures. Dev restarted headless with nobody online, boot clean;
`/hel weapon duet-test all` still 110 checks / 0 failures. Threat only acts on real players in a real fight, so the
targeting itself is on the checklist below.

## How it works (Masterfile Section 3.A, confirmed 2026-10-12/13)
- **Threat-raising actions** add 1 to that player's counter for that tag: **Utility, Support, Control, Tank**. Damage
  doesn't.
- **A fight** is a player's combat window: it ends, and counters go back to 0, after **30 s** with no damage dealt or
  taken. No decay inside a fight.
- Twice a second, every **hostile mob already fighting a player** (within 24 blocks of a player with threat) switches
  to the player the rules pick: only players whose total crossed the **threshold (3)** count; **the highest wins**.
- **Archetypes:** `holder` mobs weigh Control + Tank (they stay on tanks), `diver` mobs weigh Support + Utility (they
  dive for supports), everyone else weighs all. If nobody of a holder / diver's kind is past the threshold, they fall
  back to the highest total.
- **Ship's Bell** forces its target for its taunt time (5 s), whatever the counters say, then counters resume.
- Crossing the threshold shows "Enemies have noticed you" on the action bar. `/hel weapon threat [player]` shows the
  counters.

## What raises threat (hooks)
| Weapon | Action | Tag |
|---|---|---|
| miriyoku | Veil Step, Reaper's Hook throw, each Twin Rift opened | Utility |
| miriyoku | each hit Pact takes off an ally | Support |
| Narashi | a new Bubble Shield on an ally, each Barrage heal | Support |
| Narashi | Bubble Lift, Bubble Carry | Utility |
| Narashi | Bubble Trap | Control |
| Kyle | anchor hooks a mob, each snare (not each crush tick), Kraken's Maw | Control |
| Kyle | Breakwater, Ship's Bell (+ the forced 5 s) | Tank |
| ducky | nothing (his kit is damage + self-only; Skirmisher) | — |

## Config (`threat:` in `plugins/HEL-Weapons/config.yml`; also appended to dev)
| Key | Default |
|---|---|
| `enabled` / `threshold` / `idle-reset-seconds` / `range` / `announce` | true / 3 / 30 / 24 / true |
| `archetypes.holder` | ZOMBIE, HUSK, DROWNED, VINDICATOR, PIGLIN_BRUTE, RAVAGER, WARDEN, ZOGLIN, HOGLIN |
| `archetypes.diver` | SPIDER, CAVE_SPIDER, PHANTOM, VEX, WITCH, BLAZE, BREEZE |

## Decisions Duet made (7)
1. "Scoped to the current encounter" = a player's own combat window, ended by 30 s without damage (no encounter
   system exists yet; Phase 4 / MythicMobs can replace this scope later).
2. Each action is +1; the threshold stays the Masterfile's example, 3.
3. Only mobs already fighting a player are re-targeted (it never pulls idle mobs from across the area).
4. Support, Utility, Control and Tank all raise threat (Masterfile lists Utility first, then Control / Tank for Kyle;
   Support added because Pact, shields and heals are the "healer" the spec describes).
5. Archetype lists above (spiders / flyers / casters dive; zombies / brutes / big mobs hold).
6. Snare counts once per snare, not per crush tick; Pact counts each hit it takes off an ally.
7. The action-bar warning when you cross the threshold (off with `announce: false`).

## Shared files touched
`HELWeapons.java` (registers it), `WeaponCommand.java` (`threat` sub-command), `config.yml` (`threat:`), and one line
each in `VeilStep`, `ReapersHook`, `TwinRifts`, `PactService`, `BubbleShield`, `BubbleLift`, `BubbleCarry`,
`BubbleFeeding`, `HadalKnell`, `HadalShield` (+ the Bell's force), `KrakensMaw`. New: `ThreatService`,
`engine/ThreatRules` + test.

## Dev server
HEL-Weapons jar `eeebbe69bb93` (backups `plugin-backups/threat-duet-20261212/`; config before the block:
`HEL-Weapons-config.before-threat-block.yml`). Turn it off without a rollback: `threat.enabled: false` + restart.

## In-game test (Kyle, best with 2 accounts)
- [ ] Java player fights 3 zombies; Bedrock player uses 3 support / utility actions (e.g. Narashi shields the Java
      player 3 times, or miriyoku Veil Steps 3 times) → "Enemies have noticed you" and the zombies turn to them
- [ ] `/hel weapon threat` shows both players' counters
- [ ] Kyle: Breakwater + 2 hooks (Tank + Control) → zombies (holders) go to Kyle even if the support has more threat;
      spiders (divers) still go for the support
- [ ] Ship's Bell → everything nearby on Kyle for ~5 s, then back to the counters
- [ ] Stop fighting 30 s → `/hel weapon threat` back to 0
