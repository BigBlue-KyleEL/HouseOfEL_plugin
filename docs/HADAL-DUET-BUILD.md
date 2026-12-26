# Kyle's Hadal Knell: the Duet build (2026-12-12)

**Branch `hadal-duet`**, stacked on `ducky-duet` → `miriyoku-duet` → `narashi-duet`, so dev runs all four untested
builds. Worktree `D:\Projects\House of EL\Plugin-Source-Hadal`. Not merged, not pushed; dev server only.
**Merge order:** narashi → miriyoku → ducky → hadal.

## Status: BUILT ON A PLACEHOLDER ANCHOR + HEADLESS-CHECKED. NOTHING SEEN IN-GAME
No code or asset existed before; everything is new on a **placeholder 16x16 pixel anchor**. Build green (HEL-Weapons
100 tests, 0 failures); dev restarted headless after each piece with nobody online; boot clean (usual MythicMobs /
Denizen / FAWE-update lines); `/hel weapon duet-test all`: **110 checks across all four weapons, 0 failures**. The
throw / pull feel (arcs, ramp, slingshot, drags, wrapping) can only be judged by playing.

## What was built (one commit each)
| Commit | Piece |
|---|---|
| `ae8c92c` | Throw & Pull core: item, throw / charge, pull ramp, stuck → snare → tension → rip free, sneak-pull haul, hook (normal / heavy), chain wrapping, drags, safety, snap-back; pack **1.0.28** |
| `dfa647c` | Team chain: Mooring Line, catch / pick up, one throw, tug-of-war |
| `fa43b0c` | Heavy Bash / Wrecking Swing (left click) + Ballast |
| `e36bc89` | Breakwater / Ship's Bell (F) |
| `fe11e41` | Pressure meter + Kraken's Maw (sneak + F) |
| `6fa1308` `1b848ac` `91a8372` `2d77673` | Hidden: Drowned Fear, Tide Call, Skipping Stone, Anchor Boat |
| `8113f84` | duet-test fix |

## How it works (config `hadal:`; item `/hel weapon give BigBlue0527 hadal_knell`)
- **Right click.** Anchor in hand: tap (< 0.25 s) = short throw (0.8 b/t); hold + release = charged (up to 1.8 b/t at 1 s),
  pearl-style arc (gravity 0.05). Anchor out: hold = pull, 0.3 → 1.6 b/t over 1.5 s, always toward where he is now
  (step aside = slingshot), along the chain's bends.
- **Stuck** (any solid block, no damage to it): normal pull → **snare** (everything within 0.9 of any chain segment:
  rooted + 4 damage) → 1.5 s **tension** (1.5 crush damage twice a second, nudged toward the anchor) → rips free and
  flies back as a **Return Strike** (2 → 9 damage with speed, once per mob per pass). **Sneak-pull** = haul him to it.
- **Hooked:** normal mobs are dragged to him (unhooked within 2.5); **heavy** list (Ravager, Iron Golem, Warden, Elder
  Guardian, Wither, Ender Dragon) = a moving stuck anchor (snare / tension / tear, or sneak-pull haul). A **boat** is
  hooked and towed like a mob.
- **Impact** on landing / hitting: 3 + 4 × charge + 0.4 × blocks fallen, capped at 9, within 1.5.
- **Chain:** 16 blocks; bend points where a block cuts the line (max 6), removed when the line is clear again; pulled
  anchors come back around them; snares test every segment. **Momentum + chain out = drag** (him + holders) unless he
  is pulling; a fleeing heavy drags him too; he stops at a wall (the anchor drops there).
- **Safety:** no fall damage for 3 s after any drag / haul / tug; the chain snaps and the anchor recalls before a drag
  toward lava or the void; it snaps home on logout, death, world change, a teleport > 24 blocks, or its chunk unloading.
- **Team chain:** a teammate sneaking within 1.3 of the chain holds on and moves with him when he's dragged / hauled
  (a normal pull doesn't reel them: Lifeline), no fall damage; a sneaking teammate catches it mid-flight or picks it up
  off the ground; their right click throws it once; Kyle pulling while they carry it yanks them to him.
- **Left click:** in hand = **Heavy Bash** (9 in a 120° 3.5-block front, knockback, 1.2 s); out = **Wrecking Swing**
  (yanked to a 5-block radius, one full circle in 0.6 s, 7 + knockback outward, rips a stuck anchor free; 2.5 s).
- **Ballast:** anchor in hand = knockback immunity + 15% less damage, no slowdown.
- **F:** in hand = **Breakwater** (anchor slammed into the ground at his feet and left planted; 4-block dome 8 s:
  players inside take 30% less, mob projectiles entering stop dead; 15 s); out = **Ship's Bell** (every mob within 12
  targets him 5 s; 10 s).
- **Pressure + Kraken's Maw:** Pressure 0–100 from snares (10 a mob), crush ticks (2), hooks (5), the Bell (5) and damage
  soaked behind Breakwater; drains 2/s after 15 s without a feed; Java boss bar. Full → **sneak + F**: 8 s whirlpool,
  radius 7, at the anchor (or planted at his feet): swirling undertow + Slowness II on enemies, players inside take 30%
  less; ends with a crash: 9 within 4.5 + knockback.
- **Hidden:** **Drowned Fear** (Drowned within 10 back off and can't target him while he carries it) · **Tide Call**
  (thunderstorm: lightning *effect* on the held anchor, 3%/s, harmless; max-charge landing calls one down + 2 damage) ·
  **Skipping Stone** (low tap throws within 20° of level skip on water up to 4 times) · **Anchor Boat** (a thrown anchor
  landing in water floats; jump on it to ride, W / S sail where he looks, sneak off).

## Effects (placeholder art `tools/weapons/make_anchor_fx.py`)
Deep-sea palette on the Style Guide structure (sea-foam highlight, iron + abyss-blue body, near-black depths), crisp
pixels. Bedrock viewers: `hel_weapons:anchor` (anchor sprite re-sent each tick), `anchor_chain` (textured chain-link
quads per ≤ 2-block segment), `maw_swirl`, `breakwater`, shared `pop_abyss` chunks. Java: the anchor as an item_display,
dust chains / domes / spirals, item-crumb chunks.

## Shared files touched
`HELWeapons.java` (weapon + skill registration), `config.yml` (`hadal:`), `tools/weapons/port_spike_packs.py`
(`hadal_fx`, `hadal_mapping`, BEDROCK_VERSION **1.0.28**), `tools/weapons/make_bubble_fx.py` (abyss chunk sheet).
New Geyser mapping `custom_mappings/hadal_knell.json`. Uses ducky's `CombatListener.ROUTES` hook (no further change).

## Dev server (backups `plugin-backups/hadal-duet-20261212/`)
| File | Before (ducky build) | After |
|---|---|---|
| `HEL-Weapons-0.1.0-SNAPSHOT.jar` | `6bb5c66eac82` | `9ce34597d5ef` |
| `HEL-Weapons.mcpack` | 1.0.27 `89e6a7d7b9b0` | **1.0.28** `6b806493a585` |
| `HEL-Weapons-Java.zip` | `6e666b13aafc` | `ca6bbe29072f` |
| `custom_mappings/hadal_knell.json` | — | new |
| `HEL-Weapons/config.yml` | `HEL-Weapons-config.before-hadal-block.yml` | `hadal:` block appended |

## Decisions Duet made (24)
1. Placeholder 16x16 pixel anchor on a stick base until the real model exists.
2. Tap = held < 0.25 s; full charge at 1 s; throw speeds 0.8 / 1.8 b/t; gravity 0.05.
3. Pull ramp 0.3 → 1.6 b/t over 1.5 s.
4. Impact 3 + 4 × charge + 0.4 per block fallen; Return Strike 2 → 9 with speed; both capped at 9 (Narashi's top: 10).
5. Snare 4 damage + root; crush 1.5 twice a second; snare reach 0.9 from the chain.
6. A pulled anchor meeting a wall drops there (LYING).
7. Boats are hooked and towed like mobs (first step of "Tow Line"; a boat someone steers is moved by their client).
8. Chain wrapping: up to 6 bend points, straight line between them; no physics rope.
9. Drag speed = 80% of the anchor's speed (0.5 for a fleeing heavy); the anchor loses 15% a tick while dragging.
10. No fall damage for 3 s after any chain movement.
11. Lava / void check 5 blocks ahead of a drag or haul.
12. Teleports farther than 24 blocks snap the anchor home.
13. Mooring Line reach 1.3 blocks; catch / pick-up reach 1.3; carrier's throw 1.2 b/t; tug-of-war 0.8 b/t.
14. Heavy Bash 9 / 3.5 / 120° / 1.2 s; Wrecking Swing radius 5, 0.6 s, 7 damage, 2.5 s.
15. Ballast 15% damage reduction.
16. Breakwater: radius 4, 8 s, 30% reduction, stops mob (not player) projectiles, 15 s cooldown; plants the anchor.
17. Ship's Bell: 12 blocks, 5 s forced target, 10 s cooldown.
18. Pressure: max 100; snare 10 / crush 2 / hook 5 / bell 5 / soaked damage 1:1; drains 2/s after 15 s idle.
19. Pressure shown as a boss bar (Kyle is on Java).
20. Kraken's Maw: 8 s, radius 7, undertow 0.14 with a swirl, Slowness II, 30% ally reduction, crash 9 within 4.5.
21. Drowned Fear radius 10.
22. Tide Call: 3% a second for the held-anchor strike (only under open sky); landing trickle 2 damage within 2.
23. Skipping Stone: low = within 20° of level, ≥ 0.5 b/t horizontal, up to 4 skips.
24. Anchor Boat: invisible armor-stand seat, 0.25 b/t, W / S only (where he looks), stays on water.

## Not built / known gaps
- **Coil trap** (a full loop of chain around mobs) — not built (needs the swept-angle tracking; logged for later).
- **Threat tags** (Control / Tank raise threat) — no shared threat system yet; the Bell's taunt is built directly.
- **Slack chain look** (lying loose on the ground) — the chain is always drawn straight between points.
- **Pendulum swing** (parked by Kyle) — not built.
- The chain wraps on blocks only, not trees as special shapes; at most 6 bends.
- A boat that someone is steering ignores the tow (its driver's client moves it).
- Anchor Boat: until pack 1.0.62 the seat was an item display, which Bedrock doesn't know: nobody was really seated there (see the last section).
- Real anchor model, animations, item rules: out of scope.

## Round 1 (2026-12-15, Kyle's ideas of 2026-12-14 + 2 reference images) - pack 1.0.35, client mod 0.3.5
| Kyle asked | Done |
|---|---|
| Rusted, not flat, chunky at the bottom | `tools/weapons/make_anchor3d.py`: a sculpted voxel anchor (3264 voxels, 1099 faces): ring, pointed stock, tapering shank, deep V crown, thick curved arms, arrowhead flukes, chain wound round the shank; dark pitted iron with rust patches. Icon = its front view. |
| As big as the character, dragged along the side | Held on edge by the ring, crown trailing 2 blocks behind, one fluke on the ground. Java: item model display (works without the mod); mod 0.3.5 keeps the arm still while walking. Bedrock: attachable (third person; first person is a guess, unseen). Scraping sound, rust flakes and ground dust while he walks. |
| Throws and attacks slow, because heavy | Charge 1.0 -> 1.8 s heaved overhead at 45% less speed; letting go = 8 ticks of wind-up, aimed at release; throw 0.65..1.3 (was 0.8..1.8), gravity 0.07; pull ramps over 2.5 s to 1.15 (was 1.5 s, 1.6); 0.7 s to recover after a catch. Arm swing 26 ticks (normal 6). Heavy Bash lands 9 ticks after the click, 2.2 s apart, shakes the ground. Wrecking Swing 26 ticks, eased. |
| (with it) | Anchor out = only a loop of chain in his hand (form `out`). Thrown anchor is the same 3D model, crown first, biting into what it hits; Java's chain is real links. Impacts throw dirt and rust and kick nearby cameras (Bedrock shake, mod op 7). |

Not changed: damage numbers and caps; walking speed while carrying it (Ballast, "no slowdown", Kyle 2026-10-13).

## Round 2 (2026-12-16, Kyle's 14 test notes of 2026-12-15) - pack 1.0.37
| # | Kyle's note | Done |
|---|---|---|
| 1 | The throw is delayed after letting go | No wind-up any more: it leaves his hand the tick he lets go. |
| 2 | Three hold stages, the third farther; being dragged is anti-climactic | Light (tap, 0.65), Medium (0.7 s, 1.3 = the old maximum), Far (1.8 s, 2.1; about 35+ blocks at 45 degrees). Marks on the action bar and a click per stage. A thrown anchor takes up to 64 blocks of chain and never drags him; slingshots and fleeing heavies still do (past 16). |
| 3 | Sticks flat on a wall like a sticker | Keeps its flight direction and bites in 0.85 deep (was 0.45). Bedrock: one entity per 30 degrees of pitch (`anchor3d_p0..p6`), it only had "level" and "down". |
| 4 | Stand on the anchor after a sneak-pull | `HadalPerch`: he is put on top; an invisible shulker on a display holds him, gone when the anchor moves or he leaves. |
| 5 | Chain wraps nothing | Blocks: the corner is now found between the last clear line and the cut one (the old bend point sat in front of the wall and the next piece ran through it). Mobs: any enemy the line touches is looped (up to 8): the chain runs round it, with a ring of chain drawn on it, and slows it a little. |
| 6 | Bedrock chain lies crosswise | Real 3D links: `chain3d_0..6` (2 blocks each, every 15 degrees) instead of the textured particle. |
| 7, 8 | Right click does nothing on a stuck anchor; the flow he wants | 1.3 s pulling taut (slack visibly goes, rising creaks) -> snap: 4 damage + root to every looped mob -> 1 s straining (crush) -> tears loose and shoots back by itself at 1.5 b/t through everything it held. Right clicks on a block in reach count as pulling too. Coming back, blocks no longer stop it. |
| 9 | Full-speed pull + step aside | Close and fast it can only turn 2.5 degrees a tick: step aside and it flies past him and drags him when the chain runs out. |
| 10 | Anchor in wall, zombies between | Medium and far throws go through normal mobs (they used to hook the first one, so the anchor never reached the wall). Light throws still hook. |
| 11 | Clicks that animate without a hit | `minimum_attack_charge` + attack speed per form: the game doesn't start a swing until it can hit. Heavy Bash every 1.5 s (was 2.2). |
| 12 | Anchor hangs in the air after the swing | Leftover spin: it keeps circling, sinks, scrapes along the ground to a stop (half damage to mobs it hadn't hit). |
| 13 | Breakwater +250 % range, proper effect | Radius 4 -> 14. `make_dome3d.py` + `fx/SeaDome`: a dome of dithered dark water with light crawling over it and foam at the foot, dripping, and a leviathan silhouette with a glowing lure swimming round inside the wall. |
| 14 | Pressure barely rises | It only filled from snares (10 a mob), hooks, the Bell and soaked damage; hits gave nothing. Now every mob hit feeds it: Bash / Swing 5, landing / through-throw / way back 4; soaked damage counts double. |

Headless: `HadalSim` plays him with a Citizens stand-in through the real tick loop (pull, slingshot, wrap, perch, far throw, swing).
Dev backup: `plugin-backups/hadal-r2-20261216/`. Rollback = copy those five files back.

## Round 3 (2026-12-16 evening, Kyle's 8 notes) - pack 1.0.40, client mod 0.3.7
| # | Kyle's note | Done |
|---|---|---|
| 1 | Charge marks: chain, chain, anchor, see-through until they fill | `HadalCharge` + icon font `hel_weapons:hadal` (`hadal_charge_font`): fill left to right, flash bright when full. Bedrock: squares (no such font there). |
| 2 | Far throw capped at 50 blocks | `throw-chain-length: 50`. |
| 3 | Hold left click with the anchor out: spin until full, then it goes toward the cursor ~100 blocks; drags after ~20 so others can grab on | Client mod 0.3.7 tells the server left click is held (`houseofel:weapon_input`; without the mod, clicking on does it). 3 s to fill; leaves where the swing lines up with the cursor; 20 blocks at 0.95 b/t free, then 1.9 b/t with him behind, until he reaches it. Crouch = he lets go; right click = reels it in. Holders: crouch by the chain or within 3 blocks of him; they stay on while crouched. |
| 4 | The swing starts floating | Starts where the anchor lies, scraping over the ground, rises as it gets fast. |
| 5 | Slingshot: fine to remove | Removed; a returning anchor always finds him. |
| 6 | Chain could bend better | Looks: the chain has weight (hangs by its spare length, lies on the ground, lags and swings). Line: any bend is freed when its neighbours see each other; with no clear line to start from it finds the shortest way over / round. |
| 7 | Stuck on blocks while hauled | `tug`: aims past each bend with room for his body, and goes along the ground, up and over, or round the side when blocked. Used for haul, ride, fleeing heavies and holders. |
| 8 | Fast left clicks still attack early | Clicks on a block, or half way through a swing, restarted the arm swing on the client. Mod 0.3.7 ignores left clicks until the next hit is due. |

New simulations: `hadal-tow` (spin, launch, 20 free blocks, drag), `hadal-climb` (over a 3-high wall). Dev backup `plugin-backups/hadal-r3-20261216/`.

## Round 2026-12-19 (Kyle's 3 notes) - pack 1.0.46
| # | Kyle's note | Done |
|---|---|---|
| H1 | F with the anchor out: chained enemies should be stuck in place | Ship's Bell locks everything on the chain for 5 s (`lock-seconds`): no walking, flying, jumping, teleporting; shoves are undone. The taunt (12 blocks round the anchor) stays alongside. |
| H2 | A chained mob is set free when he isn't in line with the anchor | The 4.5-block release is gone. Held mobs are fixed points of the chain in order from the anchor (`Held.slot`); corners bend from the last one. Freed only by death, the anchor coming out, or the rip. |
| H3 | Maw effects: water circling in, tentacles rising at the edge at different heights and times, all whipping in with the damage, sticky goo, about 10 blocks | `make_maw3d.py` (art), `KrakenPose` (motion, same formula baked into the Bedrock entities), `MawFx`. Radius and crash radius 10. |

New simulation: `hadal-hold`. The lash is baked at 8 s: changing `krakens-maw.seconds` needs a new pack.

## Second round 2026-12-19 - pack 1.0.47
| Kyle's note | Done |
|---|---|
| Maw water lower, about 60% transparent | Height a third of before; texture alpha 40% (`make_bell3d.alpha`). |
| Taunt: big see-through rusted wreck's bell, deep, rings a while; 100 blocks; mobs come 50% faster; damage reduction and projectile protection still apply | `GhostBell` (16 s, 8 tolls) + `HadalTaunt` (hostile mobs only, nearest 80; far ones are walked in 12-block stretches). Breakwater's protection covers him and the bell while it tolls. Cooldown 10 -> 30 s. |

Self-test `hadal-bell` reaches across the whole test area, so `all` skips it: run it by name.
The anchor's and chain's held geometry files still say format 1.12.0, so Bedrock ignores their hand binding like it did the staff's; left alone because Kyle said it looks okay.

## Third round 2026-12-19 - pack 1.0.48
| Kyle's note | Done |
|---|---|
| Bedrock: anchor stuck on his head | Anchor and chain geometry now format 1.16.0 (hand binding) + first-person copy. |
| Boat stutters; anchor should point where he looks; rides again by itself after sneaking off | Seat = display with 3-tick glide, gathers way; `a.face` = his look; no remount until he was 2 blocks away. |
| Maw slam heavier | Longer rear-back, faster lash (`KrakenPose` + `make_maw3d`), ground thrown up (falling blocks), wave, deep sounds, long shake to 40 blocks with a second jolt. |
| F = only the rusted bell, in hand too (planted first); mobs go to the anchor, not him | Breakwater dome removed from F (`SeaDome` + its art still in the repo); `HadalTaunt` walks them to the bell, no targets meanwhile. |

## Fourth round 2026-12-19 - pack 1.0.49
| Kyle's note | Done |
|---|---|
| Java: the bell's beam flickers | Bell, beam and clapper were see-through displays in the very same spot, with no order to draw them in: each stands at its own height now (`GhostBell.STANDS`); straps no longer cut into the bell. |
| F: an actual wave instead of an expanding ring | `WaveFx`: 24 curling crests (`make_bell3d.crest`), one Bedrock entity `wave_ring`. Also used by the Maw's slam. |
| Flying ground blocks too much; cracks or a splash | Gone. Water bursts + the game's own break cracks for 3 s + a big wave. |

## Fifth round 2026-12-19 - pack 1.0.50
| Kyle's note | Done |
|---|---|
| Bell's wave lower and a bit transparent | Half as high (`TALL_BELL` / `WaveFx.BELL`), alpha 190 -> 115. The Maw slam keeps its high wave (`wave_ring_big`), same alpha. |
| No maximum of chained mobs | `max-loops` is gone. Self-test `hadal-many`: 20 at once. |

## Control only, 2026-12-22 (Kyle's note of 2026-12-19) - pack 1.0.51
"I want to be fully control only type. No damage." Nothing of the weapon calls damage any more (throw, landing, return, taut,
Heavy Bash, Wrecking Swing, great throw, Maw slam, Tide Call); the old damage settings are gone from the config.

| Kyle's note | Done |
|---|---|
| Chained mobs 50% slower | `chained-slow` (attribute, replaces Slowness II). |
| Holding right click locks them 5 s at once, then the anchor returns | `grip()` / `tension()`; runs on when he lets go. Nothing on the chain: 2.3 s of holding, as before. |
| Mobs the returning anchor hits come about 3 blocks toward him | `HadalForce.drag`: measured 3.0 in `hadal-pull`. |
| F the same | Unchanged. |
| Maw: the sticky fluid out of the anchor, pulling mobs in | `maw_goo` creeps out over the ground, a strand (`goo_strand` / `goo3d_*`) sticks to each of the nearest 14; undertow 0.14 -> 0.2. |
| Slam: no damage, everyone airborne 2 s | `HadalForce.airborne`: 3 blocks up, lands without fall damage. |

Pressure fills from the same moments as before (hits still count, they just don't hurt); a taut chain counts at most 8 mobs.

## Maw goo as arms, 2026-12-22 - pack 1.0.52
| Kyle's note | Done |
|---|---|
| The goo looks like an image on the ground; it should be actual strands that grab the enemies in range and pull them in, recognizable as black sticky goo | The flat web and thin strands are gone. `HadalGoo` (hold + haul) and `GooFx` (look): a boiling heap at the anchor, thick wet arms with lumps, drops on threads and teal glints, coils round each mob. No limit on mobs. Hauled at 1.25 blocks a second in heaves, held at 1.8 blocks. |
| No chaining inside the Maw while it lasts | `HadalKnell.taken`: the chain lets go of what is in there and can't catch, hook or drag it. |

Bedrock draws one entity an arm (`goo_arm_2..10` = blocks at which the mob is caught) that hauls by itself with the server's
formula (`GooFx.pulled` = `make_maw3d.goo_arm`): change both together.

## Maw twice as wide, 2026-12-22 - pack 1.0.53
| Kyle's note | Done |
|---|---|
| The Maw starts at the anchor, but the anchor comes back to him at once | `HadalKnell.recall`; in hand it isn't planted any more, the Maw opens at his feet. |
| Area +100%, not by stretching the picture | Radius 10 -> 20 (8 blocks up and down, so caves below are left alone). More parts at the same detail: whirl of 8 arms (`maw_quarter` x 4) with the old one as its inner whirl, 6 long outer tentacles of 10 pieces, goo arms to 20 blocks with up to 12 pieces. Slam and airborne cover all of it. |
| Goo pull 50% slower | 1.25 -> 0.625 blocks a second, heaves every 1.6 s. In 8 s that is about 4.6 blocks. |

Java draws item displays turned round (180 degrees): `MawFx.FRONT` turns models with a front back (tentacles, wave crests,
goo coils). `krakens-maw` and `hadal-maw-recall` reach across the test area: `all` skips them, run them by name.

## 2026-12-22, evening - pack 1.0.54
| Kyle's note | Done |
|---|---|
| Too many tentacles: 8 in all, spread evenly | 4 nearer + 4 long ones, alternating, one every 45 degrees. |
| Goo pull at 3/4 of the original speed | 0.9375 blocks a second (first 1.25, then 0.625); about 6.9 blocks in 8 s. |

## 2026-12-22, night - pack 1.0.55
Since 1.0.53 the Kraken's tentacles did not whip down on Bedrock: a typo in `make_maw3d.py` (`/ 0/ 0.2`) in the slam's
Molang. Fixed; Java was right all along.

## Heavy Bash as a body clip + landing beside the anchor, 2026-12-24 - pack 1.0.58, client mod 0.4.2
Pack 1.0.57 is the scythe V2 branch's number. Whichever of the two goes live second must contain the other and take a higher one.

| What | How |
|---|---|
| Heavy Bash, whole body (`hadal_heavy_bash`) and with his own legs (`hadal_heavy_bash_walk`) | 30 ticks, hit at tick 9 = `windup-ticks`. `HadalMelee.bash` -> `HadalClip.play` in the same tick. `_walk` when he holds a movement key, really moved in the last 2 ticks, sneaks or rides. No clip while swimming, gliding or asleep. |
| It ends | After 30 ticks, or at once on: throw charge, F, item switch, anchor out of his hand, death, teleport, world change, quit. Each player has one entry with its own clock, so an old "off" can't cut a newer clip. The client lets go by itself after 45 ticks. |
| Java | `hadal_knell.json` in the client mod, started without a fade. `HadalHold` does nothing while a `hadal_` clip is on. The server says `hadal_ready` once after joining; then the mod leaves out its old local heave (`HadalHold.calm`). Mod 0.4.1 and no mod look as before. |
| Bedrock | `tools/weapons/clips/hadal_*.bedrock.animation.json`, merged by `body_clips()`. `rest_short()` rewrites the end's angles (180/180/180 -> 0/0/0, same pose), so the anchor can't whirl round while the game fades the clip out. |
| Landing (`HadalLanding`) | Only after 6 ticks at least 2 blocks off the ground. 1.5 blocks left of the anchor seen from the flight, else right, else as before. 7-13 ticks, by velocity, path checked against blocks, lava and the void. |

Self-tests: `hadal-clip`, `hadal-beside` (in `all`), `hadal-land` (by name: throws up to 150 blocks). Run them with nobody online and
not on peaceful, or the mob and ride parts fail.

Known: starting to walk during a standing bash slides his planted feet until it ends. Bedrock's `[0, 90, 0]` on the held anchor has the
same sign as animation rotations (Blockbench's source), so `rightItem` needed no correction.

## All the moves, 2026-12-24 - pack 1.0.61, client mod 0.4.5
Carry, throw and catch, pull and haul, Wrecking Swing and great throw, Ship's Bell, Kraken's Maw, boat, skipping stone, lightning, friends: 53 clips.
Contains the scythe fixes (pack 1.0.60, mod 0.4.4). Rules, range, timing, controls and effects are unchanged; first person is unchanged.

| What | How |
|---|---|
| Poses | `tools/weapons/hadal_clips/poses.npz` (from the film) -> `build.py` writes `hadal_clips.txt` (server), `hadal_clips.bin` (client mod) and `clips/hadal_moves.bedrock.animation.json`. Rebuild the mod and the packs after it. `check.py` = the Bedrock file against the poses (worst 0.27 px). |
| Server | `HadalClip` holds one entry a player. Skills call `play` (once) or `keep` (every tick while it lasts). `HadalMoves.THEN` = which clip follows by itself; the client has the same list (`HadalAnim`). `HadalRide` picks the flight clips from speed and height. |
| Client mod 0.4.5 | Registers `houseofel:hadal_v2` and gets `hadal_<clip>[@way[,tilt]]`; it does the carrying by his own steps. Older mods get the Heavy Bash only, no mod gets nothing: both look as before. |
| Bedrock | Clips by `BedrockFx.tpClip`, direction by a number on the player (`BedrockFx.mark`). |
| It ends | Item switch, throw charge, F, death, teleport, world change, quit. The anchor boat moves its seat by small teleports: those do not count. Standing clips are sent again every 2 s, so joiners get them. |
| Also changed | The chain is drawn taut within 8 ticks of a pull; its loose end hangs from his fist; the anchor no longer vanishes for a tick when caught; the bell's anchor is drawn on his right if there is room (the real one is at his feet as before). |

Self-tests: `hadal-moves` (by name). Known: for onlookers the chain ends 1-1.5 blocks ahead of his fist while he flies (as before).
A friend can catch the anchor in the air or lift it when it lies loose, not when it sticks in the ground. Throwing it on needs
something in the friend's hand (the game sends no right click on air with an empty one).
Left out, Kyle has not decided: Tolly, the bigger held anchor, moving the real bell anchor, the Maw opening ahead of him, a darker sky.

## The anchor boat ridden anew, 2026-12-24/25 - pack 1.0.62, client mod 0.4.6
Kyle: "I'm not fond of the animation when I'm riding the Anchor, his legs are too wide open". Film: `Skill 8b - Anchor Boat ride V2.mp4`.
Branches `hadal-ride` / `fabric-hadal-ride`, from what is live (`e9f182f` / `2fb243f`). Controls, speed, first person and sneak are unchanged.

| What | How |
|---|---|
| Poses | `tools/weapons/hadal_clips/boat_poses.npz` replaces every `boat_*` key; `take.py` merges it, so the old ones can't come back. 55 clips. |
| Which clip | `AnchorBoat.Sitting`: `boat_land` for 20 ticks, then by the boat's real speed `boat_sail` / `boat_back` / `boat_rest`. Starts above 0.05 blocks a tick, stops below 0.025, and only after 3 ticks. Fades 5 ticks. At the shore he rests, even with W held. |
| Direction | Always the anchor's (`a.face`), up to 70 degrees a tick, so body and anchor turn together. |
| Long loops | The client mod drops a loop after 100 ticks without word; `boat_rest` is 120 long. Loops are repeated to Java every 40 ticks. |
| Seat | A **text display** (was: item display, unknown to Geyser: no Bedrock rider was ever seated). On Bedrock it is `hel_weapons:ride_bubble` with variant 1 = drawn as nothing. |
| Height | Java: feet 0.65 under the anchor's middle. Bedrock seats a player 0.25 higher (`SEAT_OFFSET` 1.27 = 0.35 under the seat + 1.62): `build.py` lowers the four sitting clips by that (`SINK`). |
| In step | The seat goes where the anchor is drawn this tick; before, he sat 0.25 blocks ahead at full speed. For a Bedrock rider it is moved by `setPos`: a teleport reaches his own screen twice and Geyser adds the two up. |
| Getting off | Bedrock's own "leave" button works too (`HELWeapons.bedrockLeave`). |

Everyone needs mod 0.4.6: 0.4.5 doesn't know `boat_rest` and `boat_back`. The hint on Bedrock is now "Sneak to get off", for Narashi's bubble too
(same entity). Measured on a test server with two Java clients and a scripted Bedrock client (Geyser's own protocol library): height and
place exact on every tick, on the rider's and an onlooker's screen. How a phone draws it was not seen.

## In his own view, 2026-12-26 - pack 1.0.70, client mod 0.5.6
Kyle: "On first person, this is still how I hold Hadal Knell. Hmmm". Branches `hadal-first-person` / `fabric-hadal-first-person`, from what is
live (`caf718d` / `3508e96`), with the Bubbler's jitter fix (1.0.68 / 0.5.4) merged in. Kyuti V2 is 1.0.69 / 0.5.5: whichever goes live second must contain the other.

| What | How |
|---|---|
| Poses | `tools/weapons/hadal_clips/build_first.py`: 51 clips for both hands, anchor and chain, in eye space. Writes `hadal_first.bin` (client mod); `bedrock_first.py` makes the Bedrock files from the same poses; `check_first.py <mcpack>` compares the two at every tick. |
| Java | `HadalFirst`: his own arms and skin, the anchor low on the right, heavy sway, a dip on landing. Links of the world's chain nearer than 2.7 blocks are drawn from his fist instead. A friend who holds it keeps the game's own view. |
| Bedrock | Second geometry on the held item, bound to the body. A pack cannot reach his skin: everybody gets diver's gloves with a brass cuff and dark oilskin sleeves. The clip on the body tells the hands which move it is (`v.fp_melee_spear_*`). The world's chain still ends at his body's fist. |
| No mod | Better fixed hold only (`make_anchor3d.py`), the place the mod calls "ready". That is why the Java pack changes. |
| Rust flakes of the heave | Now fall behind him; above his eyes one fell through his own view as a big square. |

## Bell Brawl, 2026-12-26 - same version
Kyle: "When a friend holds the anchor and I use Ship's Bell, all taunted mobs would immediately attack the one holding the anchor."

| What | How |
|---|---|
| Who | `HadalTaunt.Goal.holder`: a friend who carries it while the bell rings, also when picked up later. Not creative, not spectator. Wither, Warden and Dragon come but never hit. Mobs on Kyle's chain stay there and hit only in reach. |
| The hit | Ours, never the game's: target stays null, about once a second, starts spread. `ships-bell.min-hit-damage: 3`, `hit-seconds: 1`; the mob's own attack damage if higher. Inside the half second of immunity after a hit they only swing, or the Chop would count hits that do nothing. |
| No shove | Our hits do not push whoever carries the anchor: 80 mobs walked a friend forty blocks away. |
| Creepers | Cannot be lit or blow up while called (`onIgnite`, `onPrime`). One that was swelling remembers its victim without a target: `HadalTaunt.calm` turns the swelling round for six ticks. Afterwards a creeper is a creeper. |
| Bell and protection | Follow the friend (`HadalShield.follow`, `GhostBell.moveTo`). The zone round Kyle stays. |
| Ducky's click | Aura leek in hand while it tolls = Chop, he keeps the anchor. Otherwise the click throws it, and never does both. |
| A click on a mob | Throws too (`onCarrierThrowAt`). Before, a friend with empty hands and a mob in front of him could not throw. Empty hands towards open air still send nothing. |
| In the Chop | The anchor stands crown down beside his left foot, then goes back in his arms. If the bell still rings: one deep toll and one big ring (`GhostBell.crash`). Return to 39 s Ago drops the anchor where he was. |

Self-test `hadal-brawl` (by name). Trap when testing by hand: the bell has 30 s cooldown; without a "rings the Ship's Bell" line in the log
you are watching ordinary mobs.

Not tested: a Bedrock player carrying the anchor in the brawl, or anything of this on a Bedrock screen; mobs on Kyle's chain with a friend in their
reach, and Return to 39 s Ago in the middle of a Chop, only by self-test and never with a real client.
