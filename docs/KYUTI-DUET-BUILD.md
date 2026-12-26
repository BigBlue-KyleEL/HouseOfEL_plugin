# KyutiCorgi's wind healing staff, Kit 1 "Steady Breeze": the Duet build (2026-12-14)

**Branch `kyuti-duet`**, stacked on `threat-duet` (→ hadal → ducky → miriyoku → narashi). Worktree
`D:\Projects\House of EL\Plugin-Source-Kyuti`. Not merged, not pushed.
**Merge order:** narashi → miriyoku → ducky → hadal → threat → kyuti.
⚠️ The dev server runs **`narashi-round2`** (pack 1.0.33), which is `threat-duet` + 24 commits (Narashi rounds 5-7,
miriyoku round 4, ducky round 2, items off STICK, client mod op 6). Deploying this branch as it is would take those off
dev; see "Dev server" below.

## Status: BUILT + UNIT-TESTED ON A PLACEHOLDER STAFF. NOT DEPLOYED, NOTHING SEEN IN-GAME
All names are working names; every number is a starting value in `config.yml → kyuti:`.
Build green: HEL-Weapons **112 tests** (9 new in `KyutiRulesTest`), HEL-WeaponsExt 9, every other module green
(Blueprint 113, Builder 356, Core 18, Quests 23, Travel 29), 0 failures; pack build + validation green. `fabric` was
not built (see Shared files). Dev deploy + headless boot + `/hel weapon kyuti-test all` wait for Kyle's OK (the Ducky
session was using the dev server).

## What was built (one commit each)
| Commit | Piece |
|---|---|
| `a6f0d2d` | Staff item (breeze rod, hold-to-use) + input + shared filter + healing; effects kit (art, particles, 3D entities, Java models, Geyser mapping, pack **1.0.34**); Gusts; `kyuti-test` |
| `644b3ca` | Breeze |
| `ef85957` | Skill buttons (slots 7/8/9, Bedrock pack + Java hotbar keys), Wind Gauge HUD, Clearing Wind |
| `996f7ec` | Whirl |
| `9905c32` | Pinwheel Post |
| `2be528c` | Wind Gauge fill (heals on others + moving) + Java client-mod bar source |
| `6faecf1` | Eye of the Storm |
| `21820d5` `ce2cd88` `34ff5c5` `2b0ea96` | Hidden: Shepherd's Breeze, Sniffer Snack Wind, Garden Breath, Sunset Kite |
| `c1949c6` | Self-check fix (test floor) |

## How it works (item `/hel weapon give .CutieCorgi0210 kyuti_staff`)
- **Controls (phone first).** Tap = **Gusts** (Bedrock tap on sky / mob, tap on a block in reach; Java left click or a
  short right click). Hold ≥ 250 ms = **Breeze** (Bedrock long-press on sky: the hold-to-use item reports press and
  release; long-press on a block: repeated block hits, 350 ms gaps allowed; Java: hold right click). Skill buttons:
  Bedrock pack buttons select slots **7 / 8 / 9** (cancelled, staff stays in hand); Java: hotbar keys 7 / 8 / 9 with
  the staff in hand. The staff is moved out of slots 7-9. Full walk speed + sprint while holding; no block breaking.
- **Filter.** Enemies = the shared weapon filter, never passive mobs for skills. Her taps never hurt passive mobs or
  pets (`tap-hurts-passive: false`): a gust only pushes them and wakes the hidden features. Allies = players.
- **Gusts.** Wind bolt 12 blocks at 1.5 b/t, small aim help; first enemy: 2 damage + small push. Allies it passes
  within 1 block: +1 HP (once per ally per second). 300 ms fire-rate cap.
- **Breeze.** 6-block, 60° cone: allies +1 HP a second, enemies Slowness I (refreshed every 5 ticks while inside).
- **Clearing Wind (slot 7).** Radius 6, 12 s: allies incl. her lose fire / poison / wither / slowness and heal 6;
  FIRE / SOUL_FIRE within 2 of each ally go out; no other block changes.
- **Whirl (slot 8).** 3 nearest enemies within 8: held on their own spot (falling allowed), turning, 3 s, 1 damage every
  0.5 s; no pull / pin. Bosses: damage only. 10 s cooldown, only if something was caught.
- **Pinwheel Post (slot 9).** Planted up to 5 where she looks (else at her feet), never a block. Radius 4, +1 HP every
  2 s, 15 s, one at a time, 20 s cooldown; removed when she logs out.
- **Wind Gauge.** 0-100: +1 per HP healed on others, +1 per 5 blocks moved with the staff in hand. Saved on her.
- **Eye of the Storm.** At 100, staff in hand, **and a fight on** (enemy within 16 targeting a player) → 8 s, radius 5,
  moves with her: allies inside +1 HP every 0.5 s + no knockback; enemies within radius + 1.5 spin in place, 1.5 every
  0.5 s; end: enemies within 7 thrown into one heap 4 blocks in front (+4). Bosses never held / moved. No fill while it
  runs. Without a fight it waits at 100.
- **Threat tags.** Support: Breeze (per healing pulse), Clearing Wind, Pinwheel Post (per healing pulse), Eye (start).
  Control: Whirl. Gust heals and damage: none.
- **Hidden.** **Shepherd's Breeze**: staff in hand, sheep within 12 walk to her, stop at 2 (leashed left alone); her
  tap shears a shearable sheep (vanilla) + 1 extra wool of its colour. **Sniffer Snack Wind**: tap on a Sniffer that can
  dig where it stands → it digs now and turns up one vanilla sniffer find after 6 s; 60 s per Sniffer. **Garden
  Breath**: walking with the staff, self-growing plants within 3 get 8 %/s of an extra vanilla growth tick; never crops;
  potted plants: leaf puff only. **Sunset Kite**: once per sunset (12000-13000), staff in hand, a kite above her 10 s.

## Effects (art `tools/weapons/make_wind_fx.py`, packs `port_spike_packs.py` → `kyuti_fx`, `kyuti_hud`)
Rule-2 wind palette: near-white edge `#F0FFFC`, teal `#6ED6CE` / mint `#96ECBE` body, slate `#3E567A` / deep
`#24304A` depths. Crisp pixels, no glow.
- **Bedrock** (pack 1.0.34): `hel_weapons:wind_bolt` (spinning pinwheel-blade shard; gusts re-sent per tick, Breeze
  streaks once with a life), `wind_ring` (Clearing Wind, Post pulse, Eye end), `kite`, chunks `pop_wind` / `pop_mint`
  (heals, rising) / `pop_leaf`; 3D custom entities through HEL-WeaponsExt: `wind_cubes` (9 big cubes on 3 tilted,
  counter-turning rings widening upward: the tornado at scale 5, Whirl at ~1) and `pinwheel` (pole + spinning blades).
  HUD: Wind Gauge bar (hidden tip `helwind:`, Umbra format, mint in Eye) above the hunger bar, buttons (`helkw7/8/9:`
  cooldown digits, max 9) in the scythe's layout, slot 7-9 covers.
- **Java**: crisp dust (bolts, streaks, rings, heals), item crumbs for chunks, item_displays `fx/kyuti_wind_cubes`,
  `kyuti_post` + `kyuti_blades` (spinning), `kyuti_kite` (billboard). Bar: client mod op 7 (source only) + action-bar
  text (gauge + seconds left on each skill).
- Caps: 4 gusts a player / 40 a server; 3 Breeze streaks a pulse; 9 tornado cubes; one post a player.

## Config (`kyuti:`; full block with comments in `config.yml`)
| Key | Default |
|---|---|
| `controls.hold-ms` / `hold-gap-ms` | 250 / 350 |
| `tap-hurts-passive` / `passive-push` | false / 0.35 |
| `wind-gauge.max` / `per-hp-healed` / `blocks-per-point` / `fight-range` | 100 / 1 / 5 / 16 |
| `gusts.range` / `speed` / `damage` / `knockback` / `min-tap-interval-ms` | 12 / 1.5 / 2 / 0.35 / 300 |
| `gusts.ally-heal` / `ally-radius` / `ally-heal-interval-ms` / `aim-assist` | 1 / 1 / 1000 / 10° turn 0.15 |
| `breeze.range` / `angle` / `heal-per-second` / `slowness-level` / `pulse-ticks` | 6 / 60 / 1 / 1 / 5 |
| `skill-bar.*-slot` / `hud.java-text-fallback` | 7 / 8 / 9, true |
| `clearing-wind.radius` / `cooldown-seconds` / `heal` / `extinguish-radius` | 6 / 12 / 6 / 2 |
| `whirl.radius` / `max-targets` / `seconds` / `damage` / `damage-interval-ms` / `cooldown-seconds` | 8 / 3 / 3 / 1 / 500 / 10 |
| `pinwheel-post.range` / `radius` / `heal` / `heal-interval-seconds` / `seconds` / `cooldown-seconds` | 5 / 4 / 1 / 2 / 15 / 20 |
| `eye-of-the-storm.seconds` / `radius` / `heal` / `heal-interval-ms` / `edge-band` / `edge-damage` | 8 / 5 / 1 / 500 / 1.5 / 1.5 |
| `eye-of-the-storm.toss-range` / `toss-distance` / `toss-damage` | 7 / 4 / 4 |
| `shepherds-breeze.herding-mode` / `radius` / `stop-distance` / `extra-wool` | always / 12 / 2 / 1 |
| `sniffer-snack-wind.cooldown-seconds` / `dig-ticks` | 60 / 120 |
| `garden-breath.radius` / `chance-per-second` / `potted-puff-chance` | 3 / 0.08 / 0.25 |
| `sunset-kite.from-time` / `to-time` / `seconds` | 12000 / 13000 / 10 |

## Shared files touched
- `HELWeapons.java` (registration), `WeaponCommand.java` (`kyuti-test`, `kyuti-gauge <player> <0-100>` to set her
  gauge for testing), `NarashiTest.java` (prefix filter for
  `kyuti-test`; `duet-test all` runs everything incl. kyuti), `config.yml` (`weapons.kyuti_staff` + `kyuti:`).
- `ScytheNoMining` set + `KYUTI_STAFF` (one line in HELWeapons). Uses `CombatListener.ROUTES` (no change to it).
- `tools/weapons/make_bubble_fx.py` (wind / mint / leaf chunk sheets), `port_spike_packs.py` (`kyuti_fx`, `kyuti_hud`,
  `kyuti_mapping`, BEDROCK_VERSION 1.0.34). New Geyser mapping `kyuti_staff.json` (breeze rod).
- HEL-WeaponsExt `FxMessage.ENTITIES` + log line (+ test count 31 → 33).
- `fabric`: `WindHud.java`, op 7 in `WeaponClient`, wind icons. **Not compiled** (no PAL jars in this worktree) and
  **not shipped**: the client mod Kyle runs is built from the main checkout's uncommitted 26.3 port, and
  `narashi-round2` already uses op 6. Until a mod with op 7 is built, Java shows the action-bar text.
- New: `Kyuti`, `KyutiGusts`, `KyutiBreeze`, `KyutiSkillBar`, `KyutiHud`, `KyutiClearingWind`, `KyutiWhirl`,
  `KyutiPost`, `KyutiGauge`, `KyutiEye`, `KyutiShepherd`, `KyutiSniffer`, `KyutiGarden`, `KyutiKite`, `KyutiChecks`,
  `fx/KyutiFx`, `engine/KyutiRules` (+ test), `make_wind_fx.py`.

## Dev server
**Not deployed yet** (waiting for Kyle: is the Ducky session done with the dev server?). Needs: HEL-Weapons jar,
HEL-WeaponsExt jar, Bedrock pack (next free version: 1.0.34, since dev has 1.0.33), Java pack,
`custom_mappings/kyuti_staff.json`, the `weapons.kyuti_staff` + `kyuti:` config blocks. Because dev runs
`narashi-round2`, the deploy build should be this branch rebased onto (or merged with) `narashi-round2`; the expected
conflicts are `HELWeapons.java` registration, `config.yml`, `port_spike_packs.py` (version line + main()), the Ext
entity list and `WeaponClient` (op 6 vs 7).

## Decisions Claude Code made (37)
1. Placeholder: breeze rod on Java, a generated 16 x 16 pinwheel-on-a-stick icon on Bedrock.
2. Tap vs hold split at 250 ms; a block-held press tolerates 350 ms gaps between block hits; a plain "use" ends when
   the hand drops.
3. A Bedrock tap on a block in reach (a "use") that ends before 250 ms fires one gust; a swing during the Breeze is not a gust.
4. Gust speed 1.5 b/t (12 blocks in 8 ticks), hit radius 0.4, aim help 10°.
5. Gust ally heal: any part of the ally's body within 1 block of the gust's path that tick; allies never stop it.
6. A gust stops at the first enemy, passive mob or pet it reaches; villagers, NPCs and armor stands are flown through.
7. Gust heals give no threat (spec tags only Breeze / Clearing / Post / Eye as Support).
8. Breeze heals once a second (1 HP), slows every 5 ticks (Slowness lasts 15 ticks, so it ends ~0.75 s after leaving).
9. Breeze threat: Support once per healing pulse that healed someone (once a second at most); Post the same per 2 s.
10. Skills never target passive mobs (`tap-hurts-passive` only changes taps).
11. Java skill input: hotbar keys 7 / 8 / 9 with the staff in hand (the scythe's buttons are Bedrock-only; this is the
    same slot mechanism).
12. The staff is moved out of slots 7-9 on both platforms (so the keys / buttons always work).
13. Cooldowns start only when the skill did something (Whirl with no enemy near: no cooldown, a message).
14. Cooldown digit on the buttons shows at most 9 (same single-digit rule as the scythe's buttons).
15. Clearing Wind always fires (even with nobody hurt); "fire near them" = FIRE and SOUL_FIRE blocks within 2 of each
    ally; campfires, candles and everything else stay lit / untouched.
16. Whirl "spin in place" = kept on its own x / z spot, turned 36° a tick, may still fall; it can still swing at
    whoever is next to it.
17. Boss list (Whirl, Eye): Wither, Ender Dragon, Warden, Elder Guardian.
18. Pinwheel Post: placed on the ground under the aimed spot (dropping up to 4 blocks), blades face her; removed if
    she logs out or its chunk unloads.
19. Wind Gauge fills from movement only with the staff in hand; climbing counts a quarter; steps > 8 blocks in half a
    second don't count.
20. **Eye of the Storm waits at 100 until a fight is on** (Kyle's spec; logged as asked): a fight = an enemy (shared
    filter) within 16 of her whose target is a player. She must also be holding the staff.
21. Nothing fills the gauge while the Eye runs; it resets to 0 when the Eye starts.
22. Eye "edge" = within radius + 1.5 (anything inside the tornado counts as at its wall); held on their own spot like
    Whirl, let go when she walks away from them.
23. Eye heap = 4 blocks in front of where she faces at the end; tossed on a ballistic arc (~0.75 s), +4 damage first.
24. Eye knockback immunity = Paper's knockback event cancelled for allies inside the radius.
25. Shepherd's Breeze: leashed sheep and sheep in vehicles are left alone; herding steps twice a second.
26. "Fight on" for `herding-mode: out-of-combat` = the same fight check as the Eye.
27. Sniffer Snack Wind: there is no server API for a Sniffer's dig wait, so her tap starts a dig directly (where vanilla
    says it can dig), with one find from the vanilla `sniffer_digging` loot table after 6 s; can't dig = a sniff, no
    cooldown used.
28. **Garden Breath on potted plants: a small leaf puff only** (vanilla potted plants can't grow; logged for Kyle).
29. Garden Breath = an 8 %/s chance per plant of one extra vanilla random tick while she walks (≥ 0.6 blocks a second)
    with the staff in hand; mushrooms, dripleaf, chorus flower and pale hanging moss count as self-growing plants.
30. Sunset Kite: world time 12000-13000, overworld only, once per in-game day per player; above and a little behind her.
31. Heals use a real regain event (other plugins see them); overheal is not counted for the gauge.
32. Effects palette (rule-2 structure in wind colours) and pinwheel-blade shards; heal chunks rise for 0.5 s (heals are
    not hits).
33. Tornado = 9 big 3D cubes on three rings (Bedrock custom entity, Java item_display), plus 2 streaks every 6 ticks.
34. Bedrock HUD reuses the Umbra bar / scythe button machinery on her own tip prefixes; bar in the same spot as the
    Umbra bar (only one weapon is ever held).
35. Java bar: client mod op 7 (6 is taken on `narashi-round2`); action-bar text on until that mod is installed.
36. Self-tests use villagers tagged `hel_kyuti_test_ally` as stand-in allies (no players headless).
37. Pack version 1.0.34 (dev has 1.0.33 from `narashi-round2`; recheck at deploy).

## Unsure about (Style Guide carve-out still open with Kyle)
- The "whimsical" look: kept fully in style (hard pixels, no flowers / stars / cute pops); the pinwheel and kite are the
  only playful shapes. Her palette (teal / mint / slate) is my pick on the rule-2 structure.
- Mint heal chunks live 0.5 s (rule 4 is for hits; heals felt like they need a beat longer).
- Bedrock Breeze streaks live ~0.5 s (a lasting effect while held).
- The Bedrock button art (wind swooshes, spiral, pinwheel) on deep slate with a teal border.

## Not built / known gaps
- **Nothing seen in-game.** Feel, looks, phone readability, sizes: Kyle.
- A Bedrock long-press **on a mob** is an "interact", not a hold: Breeze may not start with the finger on a mob.
- Sniffer digs started by the API (state DIGGING) are untested against the Sniffer's own AI.
- Client mod with the wind bar not built / not installed. `fabric` not compiled.
- Not rebased onto `narashi-round2` (what dev runs).
- Real pinwheel-staff model, animations, item rules, synergies (no shared system): out of scope.

## Merged + deployed (2026-12-16)
Merged into `narashi-round2` (pack **1.0.38**); her client-mod bar moved from op 7 to **op 8** (7 is the camera kick) and
is in client mod 0.3.6 (branch `fabric-chop-camera`). Dev backup `plugin-backups/kyuti-20261216/`.

## 2026-12-26 - Wind Staff V2 (branch `kyuti-v2`, pack 1.0.69, mod 0.5.5)
New staff, 24 body clips, all effects anew, five rule changes (Kyle 2026-12-24). How it is made, commands and what to watch:
`tools/weapons/kyuti_v2/PROGRESS.md`. Rules: Whirl is ONE whirlwind 5 blocks in front that stays; the Eye carries enemies round her; Clearing Wind works
4 ticks after the press; Garden Breath only saplings and planted crops; the kite high in front of her on a line. Without the client mod: plain staff, same effects.
